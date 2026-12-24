package br.luan.scancam.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.print.PrintManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.luan.familia.ActionRow
import br.luan.familia.AppDialog
import br.luan.familia.AppFilterChip
import br.luan.familia.AppIcons
import br.luan.familia.AppMode
import br.luan.familia.AppTopBar
import br.luan.familia.BottomActions
import br.luan.familia.EmptyState
import br.luan.familia.Familia
import br.luan.familia.IconAction
import br.luan.familia.PrimaryButton
import br.luan.familia.SecondaryButton
import br.luan.familia.Space
import br.luan.scancam.Doc
import br.luan.scancam.Exportar
import br.luan.scancam.Impressao
import br.luan.scancam.Modelo
import br.luan.scancam.Pagina
import br.luan.scancam.Provedor
import br.luan.scancam.pastas
import kotlinx.coroutines.launch
import java.io.File

private enum class Aberta { OPCOES, RENOMEAR, ORGANIZAR, ADICIONAR, IMPORTAR, COMPARTILHAR, TEXTO }

/** Um documento: páginas em grade, com reordenação por arraste, e exportação. */
@Composable
fun DocumentoScreen(modelo: Modelo, doc: String, onAbrir: (Rota) -> Unit, onVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val ui by modelo.ui.collectAsStateWithLifecycle()
    val docs by modelo.biblioteca.docs.collectAsStateWithLifecycle()
    val prontas by modelo.motor.prontas.collectAsStateWithLifecycle()
    val d = docs[doc]
    var aberta by rememberSaveable { mutableStateOf<Aberta?>(null) }
    var gerando by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()
    LaunchedEffect(doc) { modelo.motor.pedirFaltantes(doc) }
    DisposableEffect(doc) { onDispose { modelo.nuvem.agendar() } }
    if (d == null) {
        LaunchedEffect(Unit) { onVoltar() }
        return
    }

    fun exportar(pdf: Boolean, uso: suspend (List<File>) -> Unit) {
        aberta = null
        if (gerando) return
        gerando = true
        escopo.launch {
            modelo.exportar(doc, pdf)?.let { uso(it) }
            gerando = false
        }
    }
    val salvar =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { destino ->
            if (destino != null) exportar(pdf = true) { modelo.salvarEm(destino, it.first()) }
        }
    val compartilharPdf = { exportar(pdf = true) { contexto.compartilhar(it, "application/pdf") } }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(d.titulo, onBack = onVoltar) { IconAction(AppIcons.EllipsisVertical, "Opções", { aberta = Aberta.OPCOES }) }
        val faltam = remember(d, prontas) { d.paginas.count { !it.erro && !modelo.biblioteca.pronta(doc, it).exists() } }
        Text(
            resumo(d, faltam, gerando),
            style = MaterialTheme.typography.bodyMedium,
            color = Familia.tokens.text2,
            modifier = Modifier.padding(horizontal = Space.screen).padding(bottom = Space.l),
        )
        if (d.vazio) {
            EmptyState("Sem páginas", "Toque em Adicionar para fotografar ou importar.", Modifier.weight(1f))
        } else {
            Grade(modelo, d, prontas, Modifier.weight(1f)) { onAbrir(Rota(Tela.PAGINA, doc, it.id)) }
        }
        BottomActions {
            SecondaryButton("Adicionar", {
                if (ui.modo.isUltra) onAbrir(Rota(Tela.CAMERA, doc)) else aberta = Aberta.ADICIONAR
            }, Modifier.weight(1f), AppIcons.Plus)
            PrimaryButton(
                "Compartilhar",
                { if (ui.modo.isUltra) compartilharPdf() else aberta = Aberta.COMPARTILHAR },
                Modifier.weight(1.2f),
                AppIcons.Share2,
            )
        }
    }

    val fechar = { aberta = null }
    when (aberta) {
        Aberta.OPCOES ->
            Opcoes(d, ui.modo, fechar, { aberta = it }, { modelo.biblioteca.favoritar(doc, !d.favorito) }) {
                onVoltar()
                modelo.excluir(doc)
            }
        Aberta.RENOMEAR -> Renomear(d.titulo, fechar) { modelo.biblioteca.renomear(doc, it) }
        Aberta.ORGANIZAR -> Organizar(d, pastas(docs.values), fechar) { p, e -> modelo.biblioteca.organizar(doc, p, e) }
        Aberta.ADICIONAR ->
            Janela("Adicionar páginas", fechar) {
                ActionRow("Digitalizar", {
                    fechar()
                    onAbrir(Rota(Tela.CAMERA, doc))
                }, icon = AppIcons.Scan, inset = 0.dp)
                ActionRow("Vários itens", {
                    fechar()
                    onAbrir(Rota(Tela.CAMERA, doc, varios = true))
                }, icon = AppIcons.LayoutGrid, inset = 0.dp)
                ActionRow("Importar da galeria", { aberta = Aberta.IMPORTAR }, icon = AppIcons.Images, inset = 0.dp)
            }
        Aberta.IMPORTAR -> JanelaImportar(modelo, doc, onAbrir, fechar)
        Aberta.COMPARTILHAR ->
            Janela("Compartilhar", fechar) {
                ActionRow("PDF", compartilharPdf, icon = AppIcons.FileText, inset = 0.dp, summary = "Dá para buscar e copiar o texto")
                ActionRow(if (d.paginas.size == 1) "Imagem JPG" else "Imagens JPG", {
                    exportar(pdf = false) { contexto.compartilhar(it, "image/jpeg") }
                }, icon = AppIcons.Image, inset = 0.dp)
                if (ui.modo.isFull) {
                    ActionRow("Salvar PDF no celular", {
                        fechar()
                        salvar.launch(Exportar.nomeDoPdf(contexto, d))
                    }, icon = AppIcons.Download, inset = 0.dp)
                    ActionRow("Imprimir", {
                        exportar(pdf = true) { contexto.imprimir(it.first(), d.paginas.size) }
                    }, icon = AppIcons.Printer, inset = 0.dp)
                }
            }
        Aberta.TEXTO -> {
            val lidos by modelo.motor.textos.collectAsStateWithLifecycle()
            JanelaTexto("Texto do documento", modelo.motor.textoDo(d, lidos), fechar)
        }
        null -> Unit
    }
}

private fun resumo(d: Doc, faltam: Int, gerando: Boolean): String {
    val n = paginas(d.paginas.size)
    return when {
        gerando -> "Gerando o arquivo"
        faltam > 0 -> "$n, preparando $faltam"
        d.paginas.size > 1 -> "$n. Segure e arraste para reordenar."
        else -> n
    }
}

@Composable
private fun Grade(modelo: Modelo, d: Doc, prontas: Int, modifier: Modifier, onPagina: (Pagina) -> Unit) {
    val grade = rememberLazyGridState()
    var de by remember { mutableIntStateOf(-1) }
    var para by remember { mutableIntStateOf(-1) }
    val mover by rememberUpdatedState { modelo.biblioteca.mover(d.id, de, para) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = grade,
        contentPadding = PaddingValues(horizontal = Space.screen),
        horizontalArrangement = Arrangement.spacedBy(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.l),
        modifier =
            modifier.fillMaxWidth().pointerInput(d.id) {
                var dedo = Offset.Zero
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        dedo = it
                        de = grade.itemEm(it)
                        para = de
                    },
                    onDrag = { m, passo ->
                        m.consume()
                        dedo += passo
                        grade.itemEm(dedo).let { if (it >= 0) para = it }
                    },
                    onDragEnd = {
                        if (de >= 0) mover()
                        de = -1
                        para = -1
                    },
                    onDragCancel = {
                        de = -1
                        para = -1
                    },
                )
            },
    ) {
        itemsIndexed(d.paginas, key = { _, p -> p.id }) { i, p ->
            Celula(modelo, d.id, p, i, prontas, alvo = para == i && de != i, arrastada = de == i) { onPagina(p) }
        }
    }
}

private fun LazyGridState.itemEm(p: Offset): Int {
    val achado =
        layoutInfo.visibleItemsInfo.firstOrNull {
            p.x >= it.offset.x && p.x <= it.offset.x + it.size.width && p.y >= it.offset.y && p.y <= it.offset.y + it.size.height
        }
    return achado?.index ?: -1
}

@Composable
private fun Celula(
    modelo: Modelo,
    doc: String,
    p: Pagina,
    i: Int,
    prontas: Int,
    alvo: Boolean,
    arrastada: Boolean,
    onClick: () -> Unit,
) {
    val t = Familia.tokens
    val forma = MaterialTheme.shapes.small
    val imagem by imagem(modelo.biblioteca.pronta(doc, p), 600, prontas)
    Column(Modifier.alpha(if (arrastada) .35f else 1f).clip(forma).clickable(onClickLabel = "Abrir a página", onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(212.dp)
                .clip(forma)
                .background(if (alvo) t.accentTint else t.surface)
                .border(1.dp, if (alvo) t.accent else t.border, forma)
                .padding(Space.s),
            contentAlignment = Alignment.Center,
        ) {
            val b = imagem
            if (b != null) {
                Image(b.asImageBitmap(), "Página ${i + 1}", Modifier.fillMaxSize())
            } else {
                Text(
                    if (p.erro) "Não consegui ler esta foto" else "Preparando",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (p.erro) t.danger else t.text2,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Text(
            "${i + 1}",
            style = MaterialTheme.typography.bodySmall,
            color = t.text2,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(Space.xs),
        )
    }
}

@Composable
private fun Opcoes(
    d: Doc,
    modo: AppMode,
    onFechar: () -> Unit,
    onAbrir: (Aberta) -> Unit,
    onFavoritar: () -> Unit,
    onExcluir: () -> Unit,
) {
    Janela("Opções", onFechar) {
        ActionRow("Renomear", { onAbrir(Aberta.RENOMEAR) }, icon = AppIcons.Pencil, inset = 0.dp)
        if (!modo.isUltra) ActionRow("Texto do documento", { onAbrir(Aberta.TEXTO) }, icon = AppIcons.ScanText, inset = 0.dp)
        if (modo.isFull) {
            ActionRow("Pasta e etiquetas", { onAbrir(Aberta.ORGANIZAR) }, icon = AppIcons.Folder, inset = 0.dp)
            ActionRow(if (d.favorito) "Tirar dos favoritos" else "Favoritar", {
                onFechar()
                onFavoritar()
            }, icon = AppIcons.Star, inset = 0.dp)
        }
        ActionRow("Mover para a lixeira", {
            onFechar()
            onExcluir()
        }, icon = AppIcons.Trash2, inset = 0.dp, danger = true)
    }
}

@Composable
private fun Renomear(titulo: String, onFechar: () -> Unit, onSalvar: (String) -> Unit) {
    var nome by rememberSaveable { mutableStateOf(titulo) }
    AppDialog("Renomear", onFechar, "Salvar", {
        onFechar()
        onSalvar(nome)
    }, confirmEnabled = nome.isNotBlank()) { Campo("Nome do documento", nome, { nome = it }) }
}

@Composable
private fun Organizar(d: Doc, pastas: List<String>, onFechar: () -> Unit, onSalvar: (String, String) -> Unit) {
    var pasta by rememberSaveable { mutableStateOf(d.grupo) }
    var etiquetas by rememberSaveable { mutableStateOf(d.etiquetas) }
    AppDialog("Pasta e etiquetas", onFechar, "Salvar", {
        onFechar()
        onSalvar(pasta, etiquetas)
    }) {
        Column {
            Campo("Pasta", pasta, { pasta = it }, dica = "Casa, trabalho")
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                pastas.take(3).forEach { p -> AppFilterChip(p == pasta, p, { pasta = p }) }
            }
            Campo("Etiquetas", etiquetas, { etiquetas = it }, Modifier.padding(top = Space.s), dica = "Separe por vírgulas")
        }
    }
}

private fun Context.compartilhar(arquivos: List<File>, tipo: String) {
    val uris = ArrayList<Uri>(arquivos.map { Provedor.uri(this, it) })
    val i =
        if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
    i.type = tipo
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    i.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    try {
        startActivity(Intent.createChooser(i, null))
    } catch (e: ActivityNotFoundException) {
        android.util.Log.w("Skan", "compartilhar", e)
    }
}

private fun Context.imprimir(f: File, paginas: Int) {
    getSystemService(PrintManager::class.java)?.print(f.name, Impressao(f, paginas), null)
}
