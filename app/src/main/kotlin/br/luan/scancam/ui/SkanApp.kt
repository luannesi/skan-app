package br.luan.scancam.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.luan.familia.Familia
import br.luan.familia.FamiliaTheme
import br.luan.familia.QuietButton
import br.luan.familia.RepoCopyPage
import br.luan.familia.Size
import br.luan.familia.Space
import br.luan.scancam.Aviso
import br.luan.scancam.Modelo

enum class Tela { LISTA, CAMERA, REVISAO, DOCUMENTO, PAGINA, RECORTE, AJUSTES, DRIVE, GITHUB, LIXEIRA }

/** Uma tela aberta. [fotos] são as mesas a revisar; [varios] abre a câmera para mais de um item por foto. */
data class Rota(
    val tela: Tela,
    val doc: String? = null,
    val pag: String? = null,
    val varios: Boolean = false,
    val fotos: List<String> = emptyList(),
)

/** Telas abertas, da primeira à atual. Sobrevive ao encerramento pelo sistema. */
class Pilha(private val rotas: MutableList<Rota>) {
    val atual: Rota get() = rotas.last()
    val podeVoltar: Boolean get() = rotas.size > 1

    /** Identifica a tela atual, mesmo que ela apareça mais de uma vez na pilha. */
    val chave: String get() = "${rotas.size}/${atual.tela}/${atual.doc}/${atual.pag}"

    fun abrir(r: Rota) {
        rotas += r
    }

    fun voltar() {
        if (podeVoltar) rotas.removeAt(rotas.lastIndex)
    }

    /** Fecha a tela atual e abre outra no lugar. */
    fun trocar(r: Rota) {
        rotas[rotas.lastIndex] = r
        // Vindo do próprio documento, volta para ele em vez de abrir outra vez.
        if (rotas.size > 1 && rotas[rotas.lastIndex - 1] == r) rotas.removeAt(rotas.lastIndex)
    }

    companion object {
        val Saver =
            listSaver<Pilha, String>(
                save = { p ->
                    p.rotas.map { r ->
                        (listOf(r.tela.name, r.doc.orEmpty(), r.pag.orEmpty(), r.varios.toString()) + r.fotos).joinToString("\n")
                    }
                },
                restore = { l ->
                    Pilha(
                        l
                            .map {
                                val c = it.split("\n")
                                Rota(Tela.valueOf(c[0]), c[1].ifEmpty { null }, c[2].ifEmpty { null }, c[3].toBoolean(), c.drop(4))
                            }.toMutableStateList(),
                    )
                },
            )
    }
}

@Composable
fun SkanApp(modelo: Modelo) {
    val pilha = rememberSaveable(saver = Pilha.Saver) { Pilha(listOf(Rota(Tela.LISTA)).toMutableStateList()) }
    val ui by modelo.ui.collectAsStateWithLifecycle()
    val rota = pilha.atual
    // Guarda a rolagem de cada tela aberta e esquece a das que foram fechadas.
    val guardado = rememberSaveableStateHolder()
    val voltar = {
        modelo.fecharAviso()
        guardado.removeState(pilha.chave)
        pilha.voltar()
    }
    val trocar = { r: Rota ->
        guardado.removeState(pilha.chave)
        pilha.trocar(r)
    }
    BackHandler(pilha.podeVoltar) { voltar() }
    val cameraPedida by modelo.cameraPedida.collectAsStateWithLifecycle()
    LaunchedEffect(cameraPedida) {
        if (!cameraPedida) return@LaunchedEffect
        modelo.pedirCamera(false)
        // Na câmera ou na revisão, a pessoa já está digitalizando: não perde o que fotografou.
        if (pilha.atual.tela != Tela.CAMERA && pilha.atual.tela != Tela.REVISAO) pilha.abrir(Rota(Tela.CAMERA))
    }
    val recebidas by modelo.recebidas.collectAsStateWithLifecycle()
    LaunchedEffect(recebidas) {
        if (recebidas.isEmpty()) return@LaunchedEffect
        val imagens = recebidas
        modelo.receber(emptyList())
        modelo.importar(imagens, null) { pilha.abrir(Rota(Tela.DOCUMENTO, it)) }
    }
    Box(Modifier.fillMaxSize()) {
        guardado.SaveableStateProvider(pilha.chave) {
            when (rota.tela) {
                Tela.LISTA -> ListaScreen(modelo, pilha::abrir)
                Tela.CAMERA ->
                    FamiliaTheme(dark = true) {
                        Surface(color = Color.Black, contentColor = Familia.tokens.text) { CameraScreen(modelo, rota, trocar, voltar) }
                    }
                Tela.REVISAO -> RevisaoScreen(modelo, rota, trocar, voltar)
                Tela.DOCUMENTO -> DocumentoScreen(modelo, rota.doc.orEmpty(), pilha::abrir, voltar)
                Tela.PAGINA -> PaginaScreen(modelo, rota.doc.orEmpty(), rota.pag.orEmpty(), pilha::abrir, voltar)
                Tela.RECORTE -> RecorteScreen(modelo, rota.doc.orEmpty(), rota.pag.orEmpty(), voltar)
                Tela.AJUSTES -> AjustesScreen(modelo, pilha::abrir, voltar)
                Tela.DRIVE -> DriveScreen(modelo, voltar)
                Tela.GITHUB ->
                    RepoCopyPage(
                        copy = modelo.copia.copia,
                        name = "skan-data",
                        what = "Cada documento vai como PDF, ou JPG se for uma foto, para um repositório privado seu.",
                        onBack = voltar,
                        copyNow = { modelo.copia.enviar() },
                    )
                Tela.LIXEIRA -> LixeiraScreen(modelo, voltar)
            }
        }
        ui.aviso?.let { Faixa(it, modelo::desfazer, Modifier.align(Alignment.BottomCenter)) }
    }
}

/** Frase passageira. Flutua acima dos botões do rodapé. */
@Composable
private fun Faixa(aviso: Aviso, onDesfazer: () -> Unit, modifier: Modifier) {
    val t = Familia.tokens
    val forma = MaterialTheme.shapes.small
    Row(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = Space.screen)
            .padding(bottom = RODAPE)
            .fillMaxWidth()
            .shadow(8.dp, forma)
            .clip(forma)
            .background(t.surface)
            .border(1.dp, t.borderStrong, forma)
            .heightIn(min = Size.touch)
            .padding(start = Space.l, end = Space.s)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(aviso.texto, Modifier.weight(1f).padding(vertical = Space.m), color = t.text, style = MaterialTheme.typography.bodyLarge)
        if (aviso.desfazer != null) QuietButton("Desfazer", onDesfazer)
    }
}

/** Altura dos botões fixos no fim das telas, com as margens. */
internal val RODAPE = 88.dp
