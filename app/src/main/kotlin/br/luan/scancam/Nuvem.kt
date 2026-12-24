package br.luan.scancam

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.compose.foundation.layout.size
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/** Cópia no Google Drive por um Apps Script do próprio usuário. Desligada por padrão (docs/adr/app/0004). */
class Nuvem private constructor(private val contexto: Context) {
    /** [definitivo]: não adianta tentar de novo sem alguém corrigir alguma coisa. */
    open class Erro(mensagem: String, val definitivo: Boolean) : IOException(mensagem)

    private class Grande(titulo: String) : Erro("\"$titulo\" passa do limite de envio do Google. Divida o documento.", true)

    private val p = contexto.getSharedPreferences("nuvem", Context.MODE_PRIVATE)
    private val biblioteca = Biblioteca.de(contexto)
    private val ocupada = AtomicBoolean()
    private val rodando = MutableStateFlow(false)

    /** Verdadeiro durante um envio. */
    val enviando: StateFlow<Boolean> = rodando.asStateFlow()

    private fun texto(nome: String) = p.getString(nome, null).orEmpty()

    val url: String get() = texto("url")
    val nomeDaPasta: String get() = texto("pastaNome")
    val ligada: Boolean get() = p.getBoolean("ligada", false) && url.isNotEmpty() && texto("pasta").isNotEmpty()
    val soWifi: Boolean get() = p.getBoolean("wifi", true)
    val ultimoErro: String get() = texto("erro")
    val ultimoEnvio: Long get() = p.getLong("quando", 0)
    val pendentes: Int get() = biblioteca.lista().count { !it.naCopia }

    /** Chave que o script exige em cada pedido. Nasce no celular e só sai dele dentro do código copiado. */
    val chave: String
        get() {
            val atual = texto("chave")
            if (atual.isNotEmpty()) return atual
            val b = ByteArray(24).also(SecureRandom()::nextBytes)
            val nova = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            p.edit { putString("chave", nova) }
            return nova
        }

    /** O código do Apps Script, já com a chave. */
    fun codigo(): String =
        contexto.assets
            .open("script-drive.gs")
            .use { it.readBytes() }
            .decodeToString()
            .replace("__CHAVE__", chave)

    fun conectar(endereco: String) = p.edit { putString("url", endereco) }

    fun usarPasta(id: String, nome: String) {
        if (id != texto("pasta")) {
            biblioteca.esquecerEnvios()
            p.edit { remove("indice") }
        }
        p.edit {
            putString("pasta", id)
            putString("pastaNome", nome)
            putBoolean("ligada", true)
            putString("erro", "")
        }
        agendar()
    }

    fun ligar(sim: Boolean) {
        p.edit { putBoolean("ligada", sim) }
        if (sim) agendar() else cancelar()
    }

    fun soWifi(sim: Boolean) {
        p.edit { putBoolean("wifi", sim) }
        agendar()
    }

    fun desconectar() {
        cancelar()
        p.edit { clear() }
        biblioteca.esquecerEnvios()
    }

    private val agenda get() = contexto.getSystemService(JobScheduler::class.java)

    /** Agenda o envio para dali a alguns segundos; chamadas seguidas apenas adiam. */
    fun agendar() {
        if (!ligada || rodando.value || pendentes == 0) return
        agenda.schedule(
            JobInfo
                .Builder(TRABALHO, ComponentName(contexto, NuvemJob::class.java))
                .setRequiredNetworkType(if (soWifi) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(15_000)
                .setBackoffCriteria(60_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build(),
        )
    }

    fun cancelar() = agenda.cancel(TRABALHO)

    /** Envia o que mudou, um envio por vez. Devolve verdadeiro se deve tentar de novo depois. */
    fun enviar(): Boolean {
        if (!ocupada.compareAndSet(false, true)) return false
        rodando.value = true
        return try {
            enviarPendentes()
        } finally {
            rodando.value = false
            ocupada.set(false)
        }
    }

    private fun enviarPendentes(): Boolean {
        var repetir = false
        var enviou = false
        var erro = ""
        for (d in biblioteca.lista()) {
            if (!ligada) return false
            if (d.naCopia || d.paginas.any { it.erro || !biblioteca.pronta(d.id, it).exists() }) continue
            val falha =
                try {
                    enviarDocumento(d)
                    enviou = true
                    continue
                } catch (e: Erro) {
                    e
                } catch (e: IOException) {
                    semConexao(e)
                } catch (e: JSONException) {
                    semConexao(e)
                }
            erro = falha.message.orEmpty()
            repetir = repetir || !falha.definitivo
            // Um documento grande demais não impede os outros.
            if (falha !is Grande) break
        }
        if (enviou) {
            try {
                enviarIndice()
            } catch (e: IOException) {
                Log.w(TAG, "índice", e)
            } catch (e: JSONException) {
                Log.w(TAG, "índice", e)
            }
        }
        p.edit {
            putString("erro", erro)
            if (erro.isEmpty()) putLong("quando", System.currentTimeMillis())
        }
        return repetir
    }

    private fun semConexao(e: Exception): Erro {
        Log.w(TAG, "envio", e)
        return Erro("Sem conexão com o Google Drive. Vou tentar de novo.", false)
    }

    private fun enviarDocumento(d: Doc) {
        val pasta = Exportar.novaPasta(contexto)
        try {
            val pdf = !d.foto || d.paginas.size > 1
            val f = Exportar.gerar(contexto, d.id, pdf, pasta).first()
            if (f.length() > MAXIMO) throw Grande(d.titulo)
            val pedido =
                pedido("enviar")
                    .put("data", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(d.criado)))
                    .put("nome", f.name)
                    .put("mime", if (pdf) "application/pdf" else "image/jpeg")
                    .put("anterior", d.remoto)
            val r = pedir(url, pedido, f)
            biblioteca.enviado(d.id, d.estado, r.getString("id"))
        } finally {
            pasta.deleteRecursively()
        }
    }

    /** Lista de documentos com pastas e etiquetas, para uma futura restauração. */
    private fun enviarIndice() {
        val lista = JSONArray()
        for (d in biblioteca.lista()) {
            lista.put(
                JSONObject()
                    .put("titulo", d.titulo)
                    .put("criado", d.criado)
                    .put("pasta", d.grupo)
                    .put("etiquetas", d.etiquetas)
                    .put("favorito", d.favorito)
                    .put("arquivo", d.remoto),
            )
        }
        val f = File.createTempFile("indice", ".json", contexto.cacheDir)
        try {
            f.writeText(JSONObject().put("versao", 1).put("documentos", lista).toString(1))
            // O nome é o das versões anteriores: assim o índice antigo é substituído, e não duplicado.
            val pedido =
                pedido("enviar")
                    .put("nome", "scancam-indice.json")
                    .put("mime", "application/json")
                    .put("anterior", texto("indice"))
            val id = pedir(url, pedido, f).getString("id")
            p.edit { putString("indice", id) }
        } finally {
            f.delete()
        }
    }

    private fun pedido(acao: String) = JSONObject().put("chave", chave).put("acao", acao).put("pasta", texto("pasta"))

    /** Uma pasta do Drive e as que estão dentro dela. */
    class Pasta(val id: String, val nome: String, val dentro: List<Pasta>)

    fun abrirPasta(endereco: String, id: String): Pasta {
        val r = pedir(endereco, pedido("pastas").put("pasta", id))
        return resposta {
            val a = r.getJSONArray("pastas")
            val dentro = List(a.length()) { a.getJSONObject(it).let { f -> Pasta(f.getString("id"), f.getString("nome"), emptyList()) } }
            r.getJSONObject("atual").let { Pasta(it.getString("id"), it.getString("nome"), dentro) }
        }
    }

    /** Devolve o identificador da pasta criada. */
    fun criarPasta(pai: String, nome: String): String {
        val r = pedir(url, pedido("criar").put("pasta", pai).put("nome", nome))
        return resposta { r.getString("id") }
    }

    private fun <T> resposta(ler: () -> T): T =
        try {
            ler()
        } catch (_: JSONException) {
            throw Erro("Resposta inesperada do script.", true)
        }

    companion object {
        private const val TAG = "Skan"
        private const val TRABALHO = 1
        private const val MAXIMO = 35L shl 20
        private const val MAX_RESPOSTA = 2 shl 20
        private val ENDERECO = Regex("https://script\\.google\\.com/(a/macros/[\\w.-]+|macros)/s/[\\w-]+/exec")

        @Volatile private var unica: Nuvem? = null

        fun de(contexto: Context): Nuvem =
            unica ?: synchronized(this) { unica ?: Nuvem(contexto.applicationContext).also { unica = it } }

        fun enderecoValido(url: String) = ENDERECO.matches(url)

        /**
         * Envia o JSON, com o arquivo em base64 no campo "dados", e lê a resposta. O Apps Script sempre responde por um
         * redirecionamento, que só é seguido dentro do Google.
         */
        internal fun pedir(url: String, dados: JSONObject, arquivo: File? = null): JSONObject {
            val texto = dados.toString()
            val inicio = (if (arquivo == null) texto else texto.dropLast(1) + ",\"dados\":\"").toByteArray()
            val fim = (if (arquivo == null) "" else "\"}").toByteArray()
            val tamanho = inicio.size + fim.size + if (arquivo == null) 0 else (arquivo.length() + 2) / 3 * 4
            var h = abrir(URL(url))
            try {
                h.requestMethod = "POST"
                h.doOutput = true
                h.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                h.setFixedLengthStreamingMode(tamanho)
                h.outputStream.buffered(65_536).use { o ->
                    o.write(inicio)
                    arquivo?.inputStream()?.buffered(65_536)?.use { e ->
                        val bloco = ByteArray(57 * 1024) // múltiplo de 3: o base64 não tem preenchimento no meio
                        while (true) {
                            val n = encher(e, bloco)
                            if (n <= 0) break
                            o.write(Base64.encode(bloco, 0, n, Base64.NO_WRAP))
                        }
                    }
                    o.write(fim)
                }
                var codigo = h.responseCode
                var voltas = 0
                while (voltas++ < 5 && codigo in setOf(301, 302, 303, 307)) {
                    val destino = h.getHeaderField("Location") ?: break
                    h.disconnect()
                    h = abrir(conferido(URL(URL(url), destino)))
                    codigo = h.responseCode
                }
                if (codigo in setOf(401, 403, 404)) {
                    throw Erro("O Google recusou o acesso. Confira o endereço e a implantação do script.", true)
                }
                if (codigo != 200) throw Erro("O Google respondeu com erro $codigo. Vou tentar de novo.", false)
                return interpretar(ler(h.inputStream))
            } finally {
                h.disconnect()
            }
        }

        private fun abrir(url: URL) =
            (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 120_000
            }

        private fun conferido(u: URL): URL {
            val doGoogle = u.host.endsWith(".google.com") || u.host.endsWith(".googleusercontent.com")
            if (u.protocol != "https" || !doGoogle) throw Erro("Resposta inesperada do Google.", true)
            if (u.host == "accounts.google.com") {
                throw Erro("O script pede login. Na implantação, escolha \"Qualquer pessoa\" em Quem pode acessar.", true)
            }
            return u
        }

        internal fun interpretar(texto: String): JSONObject {
            val r =
                try {
                    JSONObject(texto)
                } catch (_: JSONException) {
                    throw Erro("O endereço não respondeu como o script do Skan. Confira se o código foi colado e implantado.", true)
                }
            when (val erro = r.optString("erro")) {
                "" -> return r
                "chave" -> throw Erro("A chave do script é diferente. Copie o código de novo e reimplante.", true)
                else -> throw Erro("Google Drive: $erro", false)
            }
        }

        private fun ler(entrada: InputStream): String {
            val m = ByteArrayOutputStream()
            val b = ByteArray(8192)
            entrada.use {
                while (m.size() < MAX_RESPOSTA) {
                    val n = it.read(b)
                    if (n <= 0) break
                    m.write(b, 0, n)
                }
            }
            return m.toString("UTF-8")
        }

        private fun encher(e: InputStream, b: ByteArray): Int {
            var total = 0
            while (total < b.size) {
                val n = e.read(b, total, b.size - total)
                if (n <= 0) break
                total += n
            }
            return total
        }
    }
}
