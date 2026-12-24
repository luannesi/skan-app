package br.luan.scancam

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import br.luan.scancam.visao.Filtros
import br.luan.scancam.visao.Geometria
import br.luan.scancam.visao.Texto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeoutException
import kotlin.math.max
import kotlin.math.min

/**
 * Fila única do trabalho pesado: importa a foto, acha os cantos e gera a página pronta. Uma página por vez, porque
 * cada uma ocupa dezenas de megabytes. Continua mesmo se a tela fechar.
 */
class Motor private constructor(private val contexto: Context) {
    private val biblioteca = Biblioteca.de(contexto)
    private val fila = Executors.newSingleThreadExecutor { Thread(it, "motor") }.asCoroutineDispatcher()
    private val escopo = CoroutineScope(SupervisorJob() + fila)
    private val pendentes = mutableSetOf<String>()

    private val contagem = MutableStateFlow(0)

    /** Muda a cada página preparada: hora de as telas conferirem os arquivos de novo. */
    val prontas: StateFlow<Int> = contagem.asStateFlow()

    // Ler o texto demora, e ninguém está esperando por ele: fica em outra fila, que dá a vez ao preparo das páginas.
    private val leitura =
        CoroutineScope(SupervisorJob() + Executors.newSingleThreadExecutor { Thread(it, "leitura") }.asCoroutineDispatcher())
    private val lidos = MutableStateFlow(emptyMap<String, String>())

    /** Texto das páginas já lidas. Vazio: a página não tem texto. */
    val textos: StateFlow<Map<String, String>> = lidos.asStateFlow()

    /** Texto do documento inteiro, ou nulo enquanto falta ler alguma página. */
    fun textoDo(d: Doc, textos: Map<String, String> = lidos.value): String? {
        val paginas = d.paginas.filterNot { it.erro }.map { textos[chave(it)] ?: return null }
        return paginas.filter { it.isNotBlank() }.joinToString("\n\n")
    }

    fun chave(p: Pagina) = "${p.id}_${p.versao}"

    fun lerFaltantes(doc: String): Job =
        leitura.launch {
            for (p in biblioteca.doc(doc)?.paginas.orEmpty()) {
                if (p.erro || chave(p) in lidos.value || !biblioteca.pronta(doc, p).exists()) continue
                while (synchronized(pendentes) { pendentes.isNotEmpty() }) delay(200)
                try {
                    lerPagina(doc, p)
                } catch (e: IOException) {
                    naoLeu(e)
                } catch (e: OutOfMemoryError) {
                    naoLeu(e)
                } catch (e: ExecutionException) {
                    naoLeu(e)
                } catch (e: TimeoutException) {
                    naoLeu(e)
                } catch (e: RuntimeException) {
                    naoLeu(e)
                }
            }
        }

    /** Fica para a próxima vez que o app abrir. */
    private fun naoLeu(e: Throwable) = Log.w("Skan", "texto da página", e)

    private fun lerPagina(doc: String, p: Pagina) {
        val gravado = biblioteca.texto(doc, p)
        if (!gravado.exists()) {
            val b = Fotos.abrir(biblioteca.pronta(doc, p), LADO_LEITURA)
            val texto =
                try {
                    Leitor.ler(b)
                } finally {
                    b.recycle()
                }
            val novo = File(gravado.path + ".tmp")
            novo.writeText(texto.gravar())
            if (!novo.renameTo(gravado)) throw IOException("renomear")
        }
        val texto = Texto.ler(gravado.readText()).corrido
        lidos.update { it + (chave(p) to texto) }
    }

    /** Espera o texto das páginas, para o PDF já sair pesquisável. Se demorar demais, sai sem ele. */
    suspend fun esperarTexto(doc: String) {
        naFila {}
        val lendo = lerFaltantes(doc)
        withTimeoutOrNull(ESPERA_LEITURA) { lendo.join() }
    }

    val pastaVarios: File get() = File(contexto.cacheDir, "varios").apply { mkdirs() }

    /** Roda na fila e, por isso, depois das páginas que já estavam nela. */
    suspend fun <T> naFila(bloco: () -> T): T = withContext(fila) { bloco() }

    fun pedir(doc: String, pag: String) {
        val chave = "$doc/$pag"
        synchronized(pendentes) { if (!pendentes.add(chave)) return }
        escopo.launch {
            synchronized(pendentes) { pendentes.remove(chave) }
            try {
                preparar(doc, pag)
            } catch (e: IOException) {
                falhou(doc, pag, e)
            } catch (e: OutOfMemoryError) {
                falhou(doc, pag, e)
            } catch (e: RuntimeException) {
                falhou(doc, pag, e)
            }
            contagem.update { it + 1 }
            lerFaltantes(doc)
        }
    }

    private fun falhou(doc: String, pag: String, e: Throwable) {
        Log.e("Skan", "Falha na página $doc/$pag", e)
        biblioteca.importada(doc, pag, null, erro = true)
    }

    fun pedirFaltantes(doc: String) {
        for (p in biblioteca.doc(doc)?.paginas.orEmpty()) {
            if (!p.erro && !biblioteca.pronta(doc, p).exists()) pedir(doc, p.id)
        }
        lerFaltantes(doc)
    }

    private fun preparar(doc: String, pag: String) {
        val original = biblioteca.original(doc, pag)
        val bruta = biblioteca.bruta(doc, pag)
        if (biblioteca.pagina(doc, pag) == null) return
        var foto: Bitmap? = null
        if (!original.exists()) {
            foto = Fotos.abrir(bruta).also { Fotos.gravar(it, original, 93) }
            biblioteca.importada(doc, pag, Fotos.detectar(foto) ?: Geometria.INTEIRA, erro = false)
            bruta.delete()
        }
        val p = biblioteca.pagina(doc, pag) ?: return
        val pronta = biblioteca.pronta(doc, p)
        if (pronta.exists()) return
        val b = foto ?: Fotos.abrir(original)
        val cantos = p.cantos ?: (Fotos.detectar(b) ?: Geometria.INTEIRA).also { biblioteca.importada(doc, pag, it, erro = false) }
        val r = Fotos.corrigir(b, cantos, p.giro)
        b.recycle()
        Fotos.filtrar(r, p.filtro)
        Fotos.gravar(r, pronta, 88)
        r.recycle()
        biblioteca
            .pasta(doc)
            .listFiles()
            .orEmpty()
            .filter { it.name.startsWith(pag + "_") && it != pronta && !it.name.endsWith("_o.jpg") && !it.name.endsWith("_c.jpg") }
            .forEach { it.delete() }
    }

    /** Guarda a foto da câmera como nova página. */
    fun guardar(doc: String, jpeg: ByteArray) {
        val p = Pagina()
        biblioteca.pasta(doc).mkdirs()
        biblioteca.bruta(doc, p.id).writeBytes(jpeg)
        biblioteca.incluir(doc, p)
        pedir(doc, p.id)
    }

    /**
     * Junta várias fotos da mesma folha em uma página sem reflexo. A página já entra no documento com a primeira foto: se
     * as outras não combinarem, é ela que fica. [aoAcabar] recebe quantas fotos foram usadas, ou zero.
     */
    fun juntar(fotos: List<File>, doc: String, aoAcabar: (Int) -> Unit) {
        val p = Pagina()
        biblioteca.pasta(doc).mkdirs()
        fotos.first().copyTo(biblioteca.bruta(doc, p.id), overwrite = true)
        escopo.launch {
            val usadas =
                try {
                    juntarNaPagina(fotos, doc, p.id)
                } catch (e: IOException) {
                    naoJuntou(e)
                } catch (e: OutOfMemoryError) {
                    naoJuntou(e)
                } catch (e: RuntimeException) {
                    naoJuntou(e)
                }
            fotos.forEach { it.delete() }
            withContext(Dispatchers.Main) { aoAcabar(usadas) }
        }
        // Depois do trabalho acima na fila: o preparo já encontra a foto juntada.
        biblioteca.incluir(doc, p)
        pedir(doc, p.id)
    }

    private fun naoJuntou(e: Throwable): Int {
        Log.e("Skan", "juntar", e)
        return 0
    }

    private fun juntarNaPagina(fotos: List<File>, doc: String, pag: String): Int {
        val r = Fotos.juntar(fotos) ?: return 0
        val filtro = if (ehFotografia(r.imagem, r.cantos)) Filtros.ORIGINAL else Filtros.COR
        Fotos.gravar(r.imagem, biblioteca.original(doc, pag), 95)
        r.imagem.recycle()
        biblioteca.juntada(doc, pag, r.cantos, filtro)
        biblioteca.bruta(doc, pag).delete()
        return r.usadas
    }

    /** Copia as imagens da galeria para o documento, na ordem escolhida. Devolve quantas falharam. */
    suspend fun importar(uris: List<Uri>, doc: String): Int =
        naFila {
            uris.count { uri ->
                val p = Pagina()
                biblioteca.pasta(doc).mkdirs()
                val ok = copiar(uri, biblioteca.bruta(doc, p.id))
                if (ok) {
                    biblioteca.incluir(doc, p)
                    pedir(doc, p.id)
                }
                !ok
            }
        }

    /** Copia fotos de mesas para a área temporária, para separar os itens. */
    suspend fun copiarVarios(uris: List<Uri>): List<String> =
        naFila { uris.mapNotNull { uri -> novaFotoVarios().takeIf { copiar(uri, it) }?.path } }

    fun novaFotoVarios() = File(pastaVarios, "${UUID.randomUUID()}.jpg")

    private fun copiar(uri: Uri, destino: File): Boolean =
        try {
            val entrada = contexto.contentResolver.openInputStream(uri) ?: throw IOException("sem conteúdo")
            entrada.use { e -> destino.outputStream().use { e.copyTo(it) } }
            true
        } catch (e: IOException) {
            naoCopiou(destino, e)
        } catch (e: SecurityException) {
            naoCopiou(destino, e)
        }

    private fun naoCopiou(destino: File, e: Exception): Boolean {
        Log.w("Skan", "importar", e)
        destino.delete()
        return false
    }

    /**
     * Corta cada item da foto grande como um original próprio, com folga em volta para permitir reajuste. Com [doc] ou
     * [juntos], todos viram páginas de um documento, que é devolvido; senão, cada item vira o seu.
     */
    suspend fun separar(foto: File, itens: List<FloatArray>, doc: String?, juntos: Boolean): String? =
        naFila {
            val b = Fotos.abrir(foto, Fotos.LADO_VARIOS)
            var unico = doc
            val momento = System.currentTimeMillis()
            try {
                itens.forEachIndexed { i, q ->
                    val (recorte, cantos) = recortar(b, q) ?: return@forEachIndexed
                    val ehFoto = ehFotografia(recorte, cantos)
                    val alvo =
                        unico ?: biblioteca.criar(
                            tipo = if (juntos || !ehFoto) "Documento" else "Foto",
                            numero = if (juntos) 0 else i + 1,
                            foto = !juntos && ehFoto,
                            momento = momento,
                        )
                    if (juntos) unico = alvo
                    val p = Pagina(cantos = cantos, filtro = if (ehFoto) Filtros.ORIGINAL else Filtros.COR)
                    biblioteca.pasta(alvo).mkdirs()
                    Fotos.gravar(recorte, biblioteca.original(alvo, p.id), 95)
                    if (recorte !== b) recorte.recycle()
                    biblioteca.incluir(alvo, p)
                    pedir(alvo, p.id)
                }
            } finally {
                b.recycle()
            }
            unico
        }

    private fun recortar(b: Bitmap, q: FloatArray): Pair<Bitmap, FloatArray>? {
        val xs = q.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = q.filterIndexed { i, _ -> i % 2 == 1 }
        val fx = (xs.max() - xs.min()) * .05f
        val fy = (ys.max() - ys.min()) * .05f
        val l = max(0, ((xs.min() - fx) * b.width).toInt())
        val t = max(0, ((ys.min() - fy) * b.height).toInt())
        val w = min(b.width, ((xs.max() + fx) * b.width).toInt() + 1) - l
        val h = min(b.height, ((ys.max() + fy) * b.height).toInt() + 1) - t
        if (w < 16 || h < 16) return null
        val cantos =
            FloatArray(8) {
                (if (it % 2 == 0) (q[it] * b.width - l) / w else (q[it] * b.height - t) / h).coerceIn(0f, 1f)
            }
        return Bitmap.createBitmap(b, l, t, w, h) to cantos
    }

    private fun ehFotografia(recorte: Bitmap, cantos: FloatArray): Boolean =
        Fotos.comReduzida(recorte, 400) { m ->
            val dentro =
                Fotos.pixels(m).filterIndexed { i, _ ->
                    Geometria.contem(cantos, (i % m.width + .5f) / m.width, (i / m.width + .5f) / m.height)
                }
            dentro.isNotEmpty() && Filtros.pareceFoto(dentro.toIntArray())
        }

    companion object {
        /** Letra miúda em uma folha A4 ainda fica com uns 16 pontos de altura, o mínimo que o reconhecedor pede. */
        private const val LADO_LEITURA = 2600
        private const val ESPERA_LEITURA = 30_000L

        @Volatile private var unico: Motor? = null

        fun de(contexto: Context): Motor =
            unico ?: synchronized(this) { unico ?: Motor(contexto.applicationContext).also { unico = it } }
    }
}
