package br.luan.scancam

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.size
import br.luan.scancam.visao.Filtros
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private fun novoId() = UUID.randomUUID().toString().substring(0, 13)

/** Uma página. [cantos] vão de 0 a 1 na foto original; [versao] muda quando a imagem pronta precisa ser refeita. */
class Pagina(
    val id: String = novoId(),
    val cantos: FloatArray? = null,
    val giro: Int = 0,
    val filtro: Int = Filtros.COR,
    val versao: Int = 1,
    val erro: Boolean = false,
) {
    fun com(
        cantos: FloatArray? = this.cantos,
        giro: Int = this.giro,
        filtro: Int = this.filtro,
        versao: Int = this.versao,
        erro: Boolean = this.erro,
    ) = Pagina(id, cantos, giro, filtro, versao, erro)
}

data class Doc(
    val id: String = novoId(),
    val titulo: String,
    val criado: Long,
    val grupo: String = "",
    val etiquetas: String = "",
    /** Conteúdo que já está no Drive; vazio se nunca foi enviado. */
    val enviado: String = "",
    /** Identificador do arquivo no Drive. */
    val remoto: String = "",
    /** Quando foi para a lixeira; 0 se não foi. */
    val lixo: Long = 0,
    val favorito: Boolean = false,
    val foto: Boolean = false,
    /** Páginas da última saída (PDF, JPG ou cópia) e o número da versão que ela levou no nome do arquivo. */
    val saida: String = "",
    val versaoDaSaida: Int = 0,
    val paginas: List<Pagina> = emptyList(),
) {
    /** Muda sempre que o conteúdo ou o nome muda; diz se a cópia no Drive está em dia. */
    val estado: String
        get() {
            val s = titulo + paginas.joinToString("") { "|${it.id}.${it.versao}" }
            return Integer.toHexString(s.hashCode()) + "-" + paginas.size
        }

    /** Só as páginas: renomear o documento não cria uma versão nova do arquivo. */
    val conteudo: String get() = paginas.joinToString("|") { "${it.id}.${it.versao}" }

    val naCopia: Boolean get() = estado == enviado
}

/**
 * Os documentos: uma pasta por documento, com `doc.json`, as fotos originais (`_o.jpg`), as páginas prontas
 * (`_versão.jpg`) e o texto delas (`_versão.txt`). O formato é o mesmo desde a versão 0.1 (docs/adr/app/0002).
 */
class Biblioteca private constructor(private val raiz: File) {
    private val estado = MutableStateFlow(ler())

    /** Todos os documentos, inclusive os da lixeira. */
    val docs: StateFlow<Map<String, Doc>> = estado.asStateFlow()

    fun pasta(doc: String) = File(raiz, doc)

    /** Foto como veio da câmera ou da galeria, antes de preparar. */
    fun bruta(doc: String, pag: String) = File(pasta(doc), pag + "_c.jpg")

    fun original(doc: String, pag: String) = File(pasta(doc), pag + "_o.jpg")

    fun pronta(doc: String, p: Pagina) = File(pasta(doc), "${p.id}_${p.versao}.jpg")

    /** O texto reconhecido na página pronta: vale só para a versão dela. */
    fun texto(doc: String, p: Pagina) = File(pasta(doc), "${p.id}_${p.versao}.txt")

    fun doc(id: String): Doc? = estado.value[id]

    fun pagina(doc: String, pag: String): Pagina? = doc(doc)?.paginas?.firstOrNull { it.id == pag }

    /** Os que não estão na lixeira, do mais novo ao mais antigo. */
    fun lista(): List<Doc> =
        estado.value.values
            .filter { it.lixo == 0L }
            .sortedByDescending { it.criado }

    private fun ler(): Map<String, Doc> =
        raiz
            .listFiles()
            .orEmpty()
            .mapNotNull { pasta ->
                val json = File(pasta, "doc.json").takeIf(File::exists) ?: return@mapNotNull null
                runCatching { paraDoc(pasta.name, JSONObject(json.readText())) }
                    .onFailure { Log.w(TAG, "Documento ilegível: ${pasta.name}", it) }
                    .getOrNull()
            }.associateBy { it.id }

    private fun gravar(d: Doc) {
        val pasta = pasta(d.id).apply { mkdirs() }
        val novo = File(pasta, "doc.tmp")
        try {
            novo.outputStream().use {
                it.write(paraJson(d).toString().toByteArray())
                it.fd.sync()
            }
            if (!novo.renameTo(File(pasta, "doc.json"))) throw IOException("renomear")
        } catch (e: IOException) {
            Log.e(TAG, "Falha ao salvar", e)
        }
    }

    @Synchronized
    private fun mudar(id: String, muda: (Doc) -> Doc) {
        val antes = estado.value[id] ?: return
        val depois = muda(antes)
        if (depois == antes) return
        estado.value += id to depois
        gravar(depois)
    }

    private fun mudarPagina(doc: String, pag: String, muda: (Pagina) -> Pagina) =
        mudar(doc) { d -> d.copy(paginas = d.paginas.map { if (it.id == pag) muda(it) else it }) }

    /** [numero] distingue documentos do mesmo [momento] e mantém a ordem deles na lista. */
    @Synchronized
    fun criar(tipo: String = "Documento", numero: Int = 0, foto: Boolean = false, momento: Long = System.currentTimeMillis()): String {
        val quando = momento - numero
        val data = SimpleDateFormat("dd/MM/yyyy HH:mm", BRASIL).format(Date(quando))
        val d = Doc(titulo = "$tipo $data" + if (numero > 0) " ($numero)" else "", criado = quando, foto = foto)
        estado.value += d.id to d
        gravar(d)
        return d.id
    }

    fun renomear(doc: String, titulo: String) {
        if (titulo.isNotBlank()) mudar(doc) { it.copy(titulo = titulo.trim()) }
    }

    fun organizar(doc: String, grupo: String, etiquetas: String) =
        mudar(doc) { it.copy(grupo = grupo.trim(), etiquetas = etiquetas.trim()) }

    fun favoritar(doc: String, sim: Boolean) = mudar(doc) { it.copy(favorito = sim) }

    fun lixeira(doc: String, sim: Boolean) = mudar(doc) { it.copy(lixo = if (sim) System.currentTimeMillis() else 0) }

    fun enviado(doc: String, conteudo: String, remoto: String) = mudar(doc) { it.copy(enviado = conteudo, remoto = remoto) }

    /** Número da versão no nome do arquivo que vai sair: sobe quando as páginas mudaram desde a última saída. */
    fun versaoParaSair(doc: String): Int {
        mudar(doc) { if (it.saida == it.conteudo) it else it.copy(saida = it.conteudo, versaoDaSaida = it.versaoDaSaida + 1) }
        return doc(doc)?.versaoDaSaida ?: 1
    }

    fun esquecerEnvios() = estado.value.keys.forEach { id -> mudar(id) { it.copy(enviado = "", remoto = "") } }

    fun incluir(doc: String, p: Pagina, em: Int = Int.MAX_VALUE) =
        mudar(doc) { d -> d.copy(paginas = d.paginas.toMutableList().apply { add(em.coerceIn(0, size), p) }) }

    /** Grava os ajustes da página. Só pede uma nova imagem se algo mudou. */
    fun ajustar(doc: String, pag: String, cantos: FloatArray?, giro: Int, filtro: Int) =
        mudarPagina(doc, pag) { p ->
            val igual = p.cantos.contentEquals(cantos) && p.giro == giro && p.filtro == filtro
            if (igual) p else p.com(cantos = cantos, giro = giro, filtro = filtro, versao = p.versao + 1)
        }

    /** Resultado da importação: os cantos achados ou o erro. Não cria versão nova. */
    fun importada(doc: String, pag: String, cantos: FloatArray?, erro: Boolean) =
        mudarPagina(doc, pag) { it.com(cantos = cantos ?: it.cantos, erro = erro) }

    /** Resultado de várias fotos da mesma folha. Não cria versão nova: a página ainda não tinha sido preparada. */
    fun juntada(doc: String, pag: String, cantos: FloatArray, filtro: Int) =
        mudarPagina(doc, pag) { it.com(cantos = cantos, filtro = filtro, erro = false) }

    fun mover(doc: String, de: Int, para: Int) =
        mudar(doc) { d ->
            if (de == para || de !in d.paginas.indices || para !in d.paginas.indices) return@mudar d
            d.copy(paginas = d.paginas.toMutableList().apply { add(para, removeAt(de)) })
        }

    /** Tira a página da lista sem apagar os arquivos, para poder desfazer. Devolve a posição. */
    fun retirar(doc: String, pag: String): Int {
        val em = doc(doc)?.paginas?.indexOfFirst { it.id == pag } ?: -1
        if (em >= 0) mudar(doc) { d -> d.copy(paginas = d.paginas.filter { it.id != pag }) }
        return em
    }

    fun apagarArquivos(doc: String, pag: String) =
        pasta(doc)
            .listFiles()
            .orEmpty()
            .filter { it.name.startsWith(pag + "_") }
            .forEach { it.delete() }

    @Synchronized
    fun apagar(doc: String) {
        estado.value -= doc
        pasta(doc).deleteRecursively()
    }

    /** Remove o que venceu na lixeira, documentos vazios e sobras de páginas excluídas. Só ao abrir o app. */
    fun limpar(agora: Long = System.currentTimeMillis()) {
        for (d in estado.value.values) {
            if (d.paginas.isEmpty() || (d.lixo > 0 && agora - d.lixo > PRAZO_LIXEIRA)) {
                apagar(d.id)
                continue
            }
            val validos =
                d.paginas
                    .flatMap {
                        listOf("${it.id}_o.jpg", "${it.id}_c.jpg", "${it.id}_${it.versao}.jpg", "${it.id}_${it.versao}.txt")
                    }.toSet()
            pasta(d.id)
                .listFiles()
                .orEmpty()
                .filter { '_' in it.name && it.name !in validos }
                .forEach { it.delete() }
        }
    }

    companion object {
        const val DIA = 86_400_000L
        const val PRAZO_LIXEIRA = 30 * DIA
        val BRASIL: Locale = Locale.forLanguageTag("pt-BR")
        private const val TAG = "Skan"

        @Volatile private var unica: Biblioteca? = null

        fun de(contexto: Context): Biblioteca =
            unica ?: synchronized(this) {
                unica ?: Biblioteca(File(contexto.applicationContext.filesDir, "docs")).also { unica = it }
            }

        internal fun em(raiz: File) = Biblioteca(raiz)

        private fun paraDoc(id: String, o: JSONObject): Doc {
            val paginas = o.getJSONArray("paginas")
            return Doc(
                id = id,
                titulo = o.getString("titulo"),
                criado = o.getLong("criado"),
                grupo = o.optString("grupo"),
                etiquetas = o.optString("etiquetas"),
                enviado = o.optString("enviado"),
                remoto = o.optString("remoto"),
                lixo = o.optLong("lixo"),
                favorito = o.optBoolean("favorito"),
                foto = o.optBoolean("foto"),
                saida = o.optString("saida"),
                versaoDaSaida = o.optInt("versaoDaSaida"),
                paginas = List(paginas.length()) { paraPagina(paginas.getJSONObject(it)) },
            )
        }

        private fun paraPagina(o: JSONObject): Pagina {
            val cantos = o.optJSONArray("cantos")?.takeIf { it.length() == 8 }
            return Pagina(
                id = o.getString("id"),
                cantos = cantos?.let { FloatArray(8) { i -> it.getDouble(i).toFloat() } },
                giro = o.optInt("giro"),
                filtro = o.optInt("filtro", Filtros.COR),
                versao = o.optInt("versao", 1),
                erro = o.optBoolean("erro"),
            )
        }

        private fun paraJson(d: Doc): JSONObject {
            val paginas = JSONArray()
            for (p in d.paginas) {
                val o =
                    JSONObject()
                        .put("id", p.id)
                        .put("giro", p.giro)
                        .put("filtro", p.filtro)
                        .put("versao", p.versao)
                        .put("erro", p.erro)
                if (p.cantos != null) o.put("cantos", JSONArray().apply { p.cantos.forEach { put(it.toDouble()) } })
                paginas.put(o)
            }
            return JSONObject()
                .put("titulo", d.titulo)
                .put("criado", d.criado)
                .put("grupo", d.grupo)
                .put("etiquetas", d.etiquetas)
                .put("enviado", d.enviado)
                .put("remoto", d.remoto)
                .put("lixo", d.lixo)
                .put("favorito", d.favorito)
                .put("foto", d.foto)
                .put("saida", d.saida)
                .put("versaoDaSaida", d.versaoDaSaida)
                .put("paginas", paginas)
        }
    }
}
