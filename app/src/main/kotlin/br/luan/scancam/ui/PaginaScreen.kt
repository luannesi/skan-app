package br.luan.scancam.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.luan.familia.AppFilterChip
import br.luan.familia.AppIcons
import br.luan.familia.AppTopBar
import br.luan.familia.BottomActions
import br.luan.familia.Familia
import br.luan.familia.IconAction
import br.luan.familia.SecondaryButton
import br.luan.familia.Space
import br.luan.scancam.Modelo
import br.luan.scancam.visao.Filtros

private val FILTROS =
    listOf(
        Filtros.COR to "Cor",
        Filtros.CINZA to "Cinza",
        Filtros.PB to "Preto e branco",
        Filtros.ORIGINAL to "Original",
    )

/** Uma página: ampliar, filtro, recorte, giro e exclusão. */
@Composable
fun PaginaScreen(modelo: Modelo, doc: String, pag: String, onAbrir: (Rota) -> Unit, onVoltar: () -> Unit) {
    val ui by modelo.ui.collectAsStateWithLifecycle()
    val docs by modelo.biblioteca.docs.collectAsStateWithLifecycle()
    val prontas by modelo.motor.prontas.collectAsStateWithLifecycle()
    val d = docs[doc]
    val i = d?.paginas?.indexOfFirst { it.id == pag } ?: -1
    if (d == null || i < 0) {
        LaunchedEffect(Unit) { onVoltar() }
        return
    }
    val p = d.paginas[i]
    val arquivo = modelo.biblioteca.pronta(doc, p)
    val imagem by imagem(arquivo, 1700, prontas)
    // Durante um ajuste, a versão anterior continua na tela.
    var mostrada by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(imagem) { imagem?.let { mostrada = it.asImageBitmap() } }

    var comTexto by rememberSaveable { mutableStateOf(false) }
    if (comTexto) {
        val lidos by modelo.motor.textos.collectAsStateWithLifecycle()
        JanelaTexto("Texto da página", lidos[modelo.motor.chave(p)]) { comTexto = false }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Página ${i + 1} de ${d.paginas.size}", onBack = onVoltar) {
            if (ui.modo.isFull && d.paginas.size > 1) {
                IconAction(AppIcons.ChevronUp, "Mover para antes", { modelo.biblioteca.mover(doc, i, i - 1) }, enabled = i > 0)
                IconAction(
                    AppIcons.ChevronDown,
                    "Mover para depois",
                    { modelo.biblioteca.mover(doc, i, i + 1) },
                    enabled = i < d.paginas.lastIndex,
                )
            }
            if (!ui.modo.isUltra) IconAction(AppIcons.ScanText, "Texto da página", { comTexto = true })
            IconAction(AppIcons.Trash2, "Excluir a página", {
                onVoltar()
                modelo.excluirPagina(doc, pag)
            })
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = Space.screen)
                .clip(MaterialTheme.shapes.medium)
                .background(Familia.tokens.surface2),
            contentAlignment = Alignment.Center,
        ) {
            mostrada?.let { Ampliavel(it, "Página ${i + 1}") }
            val estado =
                if (p.erro) {
                    "Não consegui ler esta foto"
                } else if (imagem == null) {
                    "Preparando"
                } else {
                    null
                }
            if (estado != null) {
                Text(
                    estado,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (p.erro) Familia.tokens.danger else Familia.tokens.text2,
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(Space.l)
                            .clip(MaterialTheme.shapes.small)
                            .background(Familia.tokens.surface)
                            .padding(horizontal = Space.m, vertical = Space.xs),
                )
            }
        }
        if (!ui.modo.isUltra) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.screen).padding(top = Space.m),
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                FILTROS.forEach { (codigo, nome) ->
                    AppFilterChip(p.filtro == codigo, nome, { modelo.ajustar(doc, pag) { it.com(filtro = codigo) } })
                }
            }
        }
        BottomActions {
            SecondaryButton("Recortar", {
                if (modelo.biblioteca.original(doc, pag).exists()) {
                    onAbrir(Rota(Tela.RECORTE, doc, pag))
                } else {
                    modelo.avisar("A página ainda está sendo preparada.")
                }
            }, Modifier.weight(1f), AppIcons.Crop)
            SecondaryButton(
                "Girar",
                { modelo.ajustar(doc, pag) { it.com(giro = (it.giro + 90) % 360) } },
                Modifier.weight(1f),
                AppIcons.RotateCw,
            )
        }
    }
}

/** Pinça para ampliar, arrastar para mover e toque duplo para alternar. */
@Composable
private fun Ampliavel(imagem: ImageBitmap, descricao: String) {
    var escala by remember { mutableFloatStateOf(1f) }
    var desvio by remember { mutableStateOf(Offset.Zero) }
    var tela by remember { mutableStateOf(IntSize.Zero) }

    fun mudar(nova: Float, novo: Offset) {
        escala = nova.coerceIn(1f, 6f)
        val mx = tela.width * (escala - 1) / 2
        val my = tela.height * (escala - 1) / 2
        desvio = Offset(novo.x.coerceIn(-mx, mx), novo.y.coerceIn(-my, my))
    }
    val gesto = rememberTransformableState { zoom, pan, _ -> mudar(escala * zoom, desvio * zoom + pan) }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { tela = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { p ->
                    val centro = Offset(size.width / 2f, size.height / 2f)
                    if (escala > 1.05f) mudar(1f, Offset.Zero) else mudar(2.5f, (centro - p) * 1.5f)
                })
            }.transformable(gesto),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imagem,
            descricao,
            Modifier
                .fillMaxSize()
                .padding(Space.l)
                .graphicsLayer {
                    scaleX = escala
                    scaleY = escala
                    translationX = desvio.x
                    translationY = desvio.y
                },
        )
    }
}
