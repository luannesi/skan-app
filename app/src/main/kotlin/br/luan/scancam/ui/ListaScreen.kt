package br.luan.scancam.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.luan.familia.ActionRow
import br.luan.familia.AppFilterChip
import br.luan.familia.AppIcons
import br.luan.familia.EmptyState
import br.luan.familia.Familia
import br.luan.familia.HomeAction
import br.luan.familia.IconAction
import br.luan.familia.LineIcon
import br.luan.familia.ListPage
import br.luan.familia.MainScreen
import br.luan.familia.SectionLabel
import br.luan.familia.Space
import br.luan.familia.ThinDivider
import br.luan.familia.ZenFocus
import br.luan.familia.ZenHome
import br.luan.familia.dayLabel
import br.luan.familia.excerpt
import br.luan.scancam.Biblioteca
import br.luan.scancam.Doc
import br.luan.scancam.Filtro
import br.luan.scancam.Modelo
import br.luan.scancam.filtrar
import br.luan.scancam.pastas
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date

/** Documentos agrupados por dia. A ação principal é digitalizar. */
@Composable
fun ListaScreen(modelo: Modelo, onAbrir: (Rota) -> Unit) {
    val ui by modelo.ui.collectAsStateWithLifecycle()
    val docs by modelo.biblioteca.docs.collectAsStateWithLifecycle()
    val prontas by modelo.motor.prontas.collectAsStateWithLifecycle()
    val lidos by modelo.motor.textos.collectAsStateWithLifecycle()
    val todos = remember(docs) { modelo.biblioteca.lista().filterNot { it.vazio } }
    val visiveis = remember(todos, ui.termo, ui.filtro, lidos) { filtrar(todos, ui.termo, ui.filtro) { textoLido(modelo, it, lidos) } }
    var importando by rememberSaveable { mutableStateOf(false) }
    var comMenu by rememberSaveable { mutableStateOf<String?>(null) }
    val abrirDoc = { id: String -> onAbrir(Rota(Tela.DOCUMENTO, id)) }

    // No Zen, a lista é uma segunda tela, aberta pelo link.
    var abertos by rememberSaveable { mutableStateOf(false) }
    val zen = ui.modo.isUltra
    val digitalizar = HomeAction("Digitalizar", AppIcons.Scan) { onAbrir(Rota(Tela.CAMERA)) }
    val lista = @Composable { espaco: Modifier ->
        LazyColumn(espaco.fillMaxWidth()) {
            if (visiveis.isEmpty()) {
                item {
                    if (todos.isEmpty()) {
                        EmptyState("Nenhum documento ainda", "Digitalize uma folha ou fotografe vários itens de uma vez sobre a mesa.")
                    } else {
                        EmptyState("Nada encontrado", "Tente outra palavra ou tire os filtros.")
                    }
                }
            }
            itemsIndexed(visiveis, key = { _, d -> d.id }) { i, d ->
                val dia = dayLabel(d.criado)
                val primeiro = i == 0 || dayLabel(visiveis[i - 1].criado) != dia
                if (primeiro) SectionLabel(dia) else ThinDivider(Modifier.padding(horizontal = Space.screen))
                // Na busca, mostra onde a palavra aparece, se não for no nome.
                val achado =
                    if (ui.termo.isBlank() || filtrar(listOf(d), ui.termo, Filtro.Todos).isNotEmpty()) {
                        null
                    } else {
                        excerpt(textoLido(modelo, d, lidos), ui.termo)
                    }
                Linha(modelo, d, prontas, achado, { abrirDoc(d.id) }, { comMenu = d.id })
            }
        }
    }

    when {
        zen && !abertos -> ZenInicio(modelo, todos, prontas, onAbrir, digitalizar) { abertos = true }
        zen -> ListPage("Documentos", { abertos = false }) { lista(Modifier.weight(1f)) }
        else ->
            MainScreen(
                title = "Skan",
                mode = ui.modo,
                onSettings = { onAbrir(Rota(Tela.AJUSTES)) },
                term = ui.termo,
                onSearch = modelo::buscar,
                primary = digitalizar,
                secondary = HomeAction("Vários itens", AppIcons.LayoutGrid) { onAbrir(Rota(Tela.CAMERA, varios = true)) },
                actions = { IconAction(AppIcons.Images, "Importar da galeria", { importando = true }) },
                filters = { Filtros(todos, ui.filtro, modelo::filtrar) },
            ) { lista(Modifier.weight(1f)) }
    }
    if (importando) JanelaImportar(modelo, null, onAbrir) { importando = false }
    comMenu?.let { id ->
        val d = docs[id]
        if (d == null) {
            comMenu = null
        } else {
            Janela(d.titulo, { comMenu = null }) {
                if (ui.modo.isFull) {
                    ActionRow(if (d.favorito) "Tirar dos favoritos" else "Favoritar", {
                        comMenu = null
                        modelo.biblioteca.favoritar(id, !d.favorito)
                    }, icon = AppIcons.Star, inset = 0.dp)
                }
                ActionRow("Mover para a lixeira", {
                    comMenu = null
                    modelo.excluir(id)
                }, icon = AppIcons.Trash2, inset = 0.dp, danger = true)
            }
        }
    }
}

/** Zen: o último documento à vista e um botão para digitalizar. */
@Composable
private fun ZenInicio(
    modelo: Modelo,
    docs: List<Doc>,
    prontas: Int,
    onAbrir: (Rota) -> Unit,
    digitalizar: HomeAction,
    onTodos: () -> Unit,
) {
    val d = docs.firstOrNull()
    ZenHome(
        onSettings = { onAbrir(Rota(Tela.AJUSTES)) },
        link = if (docs.size > 1) "Ver os ${docs.size} documentos" else null,
        onLink = onTodos,
        action = digitalizar,
    ) {
        if (d == null) {
            ZenFocus("Aponte para uma folha", support = "O Skan acha as bordas e fotografa sozinho.")
            return@ZenHome
        }
        val abrir = { onAbrir(Rota(Tela.DOCUMENTO, d.id)) }
        val capa by imagem(modelo.biblioteca.pronta(d.id, d.paginas.first()), 900, prontas)
        capa?.let {
            Image(
                it.asImageBitmap(),
                "Abrir ${d.titulo}",
                Modifier
                    .padding(horizontal = Space.screen)
                    .heightIn(max = 280.dp)
                    .clip(MaterialTheme.shapes.small)
                    .border(1.dp, Familia.tokens.border, MaterialTheme.shapes.small)
                    .clickable(onClick = abrir),
            )
        }
        ZenFocus(
            d.titulo,
            label = "Último documento",
            support = "${paginas(d.paginas.size)}, ${dayLabel(d.criado).lowercase()}",
            onClick = abrir,
        )
    }
}

@Composable
private fun Filtros(docs: List<Doc>, atual: Filtro, onMudar: (Filtro) -> Unit) {
    val pastas = remember(docs) { pastas(docs) }
    val existe =
        when (atual) {
            Filtro.Todos, Filtro.Favoritos -> true
            is Filtro.Pasta -> pastas.any { it.equals(atual.nome, ignoreCase = true) }
        }
    // A pasta pode ter ficado vazia enquanto estava escolhida.
    LaunchedEffect(existe) { if (!existe) onMudar(Filtro.Todos) }
    AppFilterChip(atual == Filtro.Todos, "Todos", { onMudar(Filtro.Todos) })
    AppFilterChip(atual == Filtro.Favoritos, "Favoritos", { onMudar(Filtro.Favoritos) })
    pastas.forEach { p -> AppFilterChip(atual == Filtro.Pasta(p), p, { onMudar(Filtro.Pasta(p)) }) }
}

@Composable
private fun Linha(modelo: Modelo, d: Doc, prontas: Int, achado: String?, onAbrir: () -> Unit, onMenu: () -> Unit) {
    val capa by imagem(modelo.biblioteca.pronta(d.id, d.paginas.first()), 200, prontas)
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onAbrir, onLongClick = onMenu, onLongClickLabel = "Opções")
            .padding(horizontal = Space.screen, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(MaterialTheme.shapes.small).background(Familia.tokens.surface2)) {
            capa?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Column(Modifier.weight(1f).padding(start = Space.l)) {
            Text(d.titulo, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(
                    paginas(d.paginas.size),
                    hora(d.criado)
                        .takeIf {
                            it !in d.titulo
                        }.orEmpty(),
                    d.grupo,
                ).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = Familia.tokens.text2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (achado != null) {
                Text(
                    achado,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Familia.tokens.text2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (d.favorito) LineIcon(AppIcons.Star, "Favorito", Modifier.padding(start = Space.s))
    }
}

/** O que já foi lido do documento, mesmo que falte alguma página. */
private fun textoLido(modelo: Modelo, d: Doc, lidos: Map<String, String>) =
    d.paginas.mapNotNull { lidos[modelo.motor.chave(it)] }.joinToString("\n\n")

/** Escolhe imagens da galeria: cada uma vira uma página ou é uma mesa com vários itens. */
@Composable
internal fun JanelaImportar(modelo: Modelo, doc: String?, onAbrir: (Rota) -> Unit, onFechar: () -> Unit) {
    val abrirDoc = { id: String -> if (doc == null) onAbrir(Rota(Tela.DOCUMENTO, id)) }
    val paginas =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            onFechar()
            modelo.importar(it, doc, abrirDoc)
        }
    val mesas =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            onFechar()
            modelo.separarDaGaleria(it) { fotos -> onAbrir(Rota(Tela.REVISAO, doc, fotos = fotos)) }
        }
    val mesma =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            onFechar()
            modelo.juntarDaGaleria(it, doc, abrirDoc)
        }
    Janela("Importar da galeria", onFechar) {
        ActionRow("Cada imagem é uma página", { paginas.launch(IMAGENS) }, icon = AppIcons.FileText, inset = 0.dp)
        ActionRow("Juntar fotos da mesma folha", { mesma.launch(IMAGENS) }, icon = AppIcons.Layers, inset = 0.dp, summary = "Tira reflexos")
        ActionRow("Separar vários itens de cada imagem", { mesas.launch(IMAGENS) }, icon = AppIcons.LayoutGrid, inset = 0.dp)
    }
}

internal val IMAGENS = arrayOf("image/*")

private fun hora(ms: Long) = SimpleDateFormat("HH:mm", Biblioteca.BRASIL).format(Date(ms))
