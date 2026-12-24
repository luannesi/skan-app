package br.luan.scancam

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.layout.size
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.luan.familia.AppMode
import br.luan.familia.ThemeMode
import br.luan.familia.plainText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Filtro da lista: todos, favoritos ou uma pasta. */
sealed interface Filtro {
    data object Todos : Filtro

    data object Favoritos : Filtro

    data class Pasta(val nome: String) : Filtro
}

data class Ui(
    val modo: AppMode,
    val tema: ThemeMode,
    val automatico: Boolean,
    val juntos: Boolean,
    val termo: String = "",
    val filtro: Filtro = Filtro.Todos,
    val aviso: Aviso? = null,
)

/** Frase passageira no rodapé, com ou sem desfazer. */
data class Aviso(val texto: String, val desfazer: (() -> Unit)? = null, val confirmar: (() -> Unit)? = null)

class Modelo(app: Application) : AndroidViewModel(app) {
    val biblioteca = Biblioteca.de(app)
    val motor = Motor.de(app)
    val nuvem = Nuvem.de(app)
    val copia = CopiaGitHub.de(app)
    private val ajustes = Ajustes(app)

    private val estado = MutableStateFlow(Ui(ajustes.modo, ajustes.tema, ajustes.automatico, ajustes.juntos))
    val ui: StateFlow<Ui> = estado.asStateFlow()

    /** Definido enquanto a câmera está aberta. */
    var disparador: (() -> Unit)? = null

    var pediuCamera by ajustes::pediuCamera

    fun limpar() {
        biblioteca.limpar()
        viewModelScope.launch(Dispatchers.IO) {
            Provedor
                .pasta(getApplication())
                .listFiles()
                .orEmpty()
                .forEach { it.deleteRecursively() }
            motor.pastaVarios
                .listFiles()
                .orEmpty()
                .forEach { it.delete() }
        }
    }

    fun aoAbrir() {
        biblioteca.lista().forEach { motor.pedirFaltantes(it.id) }
        agendarCopias()
    }

    fun aoSair() = agendarCopias()

    fun agendarCopias() {
        nuvem.agendar()
        copia.copia.schedule()
    }

    // Ajustes
    fun modo(m: AppMode) {
        ajustes.modo = m
        // Um filtro que não aparece na tela não pode continuar escondendo documentos.
        estado.update {
            it.copy(
                modo = m,
                termo = if (m.isUltra) "" else it.termo,
                filtro = if (m.isFull) it.filtro else Filtro.Todos,
            )
        }
    }

    fun tema(t: ThemeMode) {
        ajustes.tema = t
        estado.update { it.copy(tema = t) }
    }

    fun automatico(sim: Boolean) {
        ajustes.automatico = sim
        estado.update { it.copy(automatico = sim) }
    }

    fun juntos(sim: Boolean) {
        ajustes.juntos = sim
        estado.update { it.copy(juntos = sim) }
    }

    private val chegaram = MutableStateFlow<List<Uri>>(emptyList())

    /** Imagens mandadas por outro app, que viram um documento novo. */
    val recebidas: StateFlow<List<Uri>> = chegaram.asStateFlow()

    fun receber(uris: List<Uri>) {
        chegaram.value = uris
    }

    private val camera = MutableStateFlow(false)

    /** Verdadeiro quando o widget pediu a câmera e ela ainda não abriu. */
    val cameraPedida: StateFlow<Boolean> = camera.asStateFlow()

    fun pedirCamera(sim: Boolean) {
        camera.value = sim
    }

    fun buscar(termo: String) = estado.update { it.copy(termo = termo) }

    fun filtrar(filtro: Filtro) = estado.update { it.copy(filtro = filtro) }

    // Avisos: a exclusão definitiva só acontece quando a frase some.
    private var espera: Job? = null

    fun avisar(texto: String, desfazer: (() -> Unit)? = null, confirmar: (() -> Unit)? = null) {
        fecharAviso()
        val novo = Aviso(texto, desfazer, confirmar)
        estado.update { it.copy(aviso = novo) }
        espera =
            viewModelScope.launch {
                delay(if (desfazer == null) 4_000L else 6_000L)
                fecharAviso()
            }
    }

    private fun tirarAviso(): Aviso? {
        espera?.cancel()
        return estado.value.aviso.also { estado.update { it.copy(aviso = null) } }
    }

    fun fecharAviso() {
        tirarAviso()?.confirmar?.invoke()
    }

    fun desfazer() {
        tirarAviso()?.desfazer?.invoke()
    }

    // Documentos
    fun excluir(doc: String) {
        biblioteca.lixeira(doc, true)
        avisar("Movido para a lixeira", desfazer = { biblioteca.lixeira(doc, false) })
    }

    fun excluirPagina(doc: String, pag: String) {
        val p = biblioteca.pagina(doc, pag) ?: return
        val em = biblioteca.retirar(doc, pag)
        avisar(
            "Página excluída",
            desfazer = {
                biblioteca.incluir(doc, p, em)
                motor.pedirFaltantes(doc)
            },
            confirmar = { biblioteca.apagarArquivos(doc, pag) },
        )
    }

    fun ajustar(doc: String, pag: String, muda: (Pagina) -> Pagina) {
        val p = biblioteca.pagina(doc, pag) ?: return
        if (p.cantos == null) return avisar("A página ainda está sendo preparada.")
        val n = muda(p)
        biblioteca.ajustar(doc, pag, n.cantos, n.giro, n.filtro)
        motor.pedir(doc, pag)
    }

    /** Põe as imagens em [doc] ou em um documento novo e chama [aoAcabar] com ele, se alguma entrou. */
    fun importar(uris: List<Uri>, doc: String?, aoAcabar: (String) -> Unit) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val alvo = doc ?: biblioteca.criar()
            val falhas = motor.importar(uris, alvo)
            if (falhas > 0) avisar(if (falhas == 1) "Não consegui abrir uma das imagens." else "Não consegui abrir $falhas imagens.")
            if (doc == null && falhas == uris.size) biblioteca.apagar(alvo) else aoAcabar(alvo)
        }
    }

    /** Junta [fotos] da mesma folha em uma página sem reflexo de [doc]. */
    fun juntar(fotos: List<String>, doc: String) {
        val total = fotos.size
        motor.juntar(fotos.map(::File), doc) { usadas ->
            if (total == 1) return@juntar
            avisar(
                when {
                    usadas == 0 -> "As fotos não combinam. Fiquei com a primeira."
                    usadas < total -> "Página pronta com $usadas das $total fotos"
                    else -> "$total fotos juntadas em uma página"
                },
            )
        }
    }

    /** O mesmo com fotos da galeria. Uma foto só entra como página comum. */
    fun juntarDaGaleria(uris: List<Uri>, doc: String?, aoAcabar: (String) -> Unit) {
        if (uris.size < 2) return importar(uris, doc, aoAcabar)
        viewModelScope.launch {
            val fotos = motor.copiarVarios(uris)
            if (fotos.isEmpty()) return@launch avisar("Não consegui abrir as imagens.")
            val alvo = doc ?: biblioteca.criar()
            juntar(fotos, alvo)
            aoAcabar(alvo)
        }
    }

    /** Copia fotos de mesas da galeria e chama [aoAcabar] com elas, para a revisão. */
    fun separarDaGaleria(uris: List<Uri>, aoAcabar: (List<String>) -> Unit) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val fotos = motor.copiarVarios(uris)
            if (fotos.size < uris.size) avisar("Não consegui abrir todas as imagens.")
            if (fotos.isNotEmpty()) aoAcabar(fotos)
        }
    }

    /** Gera o arquivo na mesma fila das páginas: espera as que ainda estão sendo preparadas. */
    suspend fun exportar(doc: String, pdf: Boolean): List<File>? {
        val d = biblioteca.doc(doc) ?: return null
        val problema =
            when {
                d.paginas.isEmpty() -> "Adicione uma página primeiro."
                d.paginas.any { it.erro } -> "Uma das fotos não pôde ser lida. Exclua essa página para continuar."
                else -> null
            }
        if (problema != null) {
            avisar(problema)
            return null
        }
        motor.pedirFaltantes(doc)
        val app = getApplication<Application>()
        return try {
            if (pdf) motor.esperarTexto(doc)
            motor.naFila { Exportar.gerar(app, doc, pdf, Exportar.novaPasta(app)) }
        } catch (_: IOException) {
            avisar("Não consegui gerar o arquivo. Verifique o espaço livre e tente de novo.")
            null
        }
    }

    suspend fun salvarEm(destino: Uri, f: File) {
        val ok =
            withContext(Dispatchers.IO) {
                try {
                    val saida = getApplication<Application>().contentResolver.openOutputStream(destino, "w")
                    saida?.use { o -> f.inputStream().use { it.copyTo(o) } } != null
                } catch (_: IOException) {
                    false
                }
            }
        avisar(if (ok) "PDF salvo" else "Não consegui salvar. Escolha outra pasta e tente de novo.")
    }

    fun copiarAgora() {
        nuvem.cancelar()
        viewModelScope.launch(Dispatchers.IO) { if (nuvem.enviar()) nuvem.agendar() }
    }
}

private val ESPACOS = Regex("\\s+")

/** Documentos que combinam com a busca e o filtro, também pelo que está escrito neles. Acentos e maiúsculas não fazem diferença. */
internal fun filtrar(docs: List<Doc>, termo: String, filtro: Filtro, texto: (Doc) -> String = { "" }): List<Doc> {
    val palavras = plainText(termo).split(ESPACOS).filter { it.isNotEmpty() }
    return docs.filter { d ->
        val tudo = if (palavras.isEmpty()) "" else plainText("${d.titulo} ${d.grupo} ${d.etiquetas} ${texto(d)}")
        val noFiltro =
            when (filtro) {
                Filtro.Todos -> true
                Filtro.Favoritos -> d.favorito
                is Filtro.Pasta -> d.grupo.equals(filtro.nome, ignoreCase = true)
            }
        noFiltro && palavras.all { it in tudo }
    }
}

internal fun pastas(docs: Collection<Doc>): List<String> =
    docs
        .map { it.grupo }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .sortedBy(::plainText)
