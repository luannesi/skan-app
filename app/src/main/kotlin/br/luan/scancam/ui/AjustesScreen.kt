package br.luan.scancam.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.luan.familia.ActionRow
import br.luan.familia.AppIcons
import br.luan.familia.AppRow
import br.luan.familia.AppTopBar
import br.luan.familia.EmptyState
import br.luan.familia.IconAction
import br.luan.familia.ModeSection
import br.luan.familia.QuietButton
import br.luan.familia.SectionLabel
import br.luan.familia.SettingsNote
import br.luan.familia.SettingsPage
import br.luan.familia.ThemeSection
import br.luan.familia.summary
import br.luan.scancam.Biblioteca
import br.luan.scancam.Doc
import br.luan.scancam.Modelo
import br.luan.scancam.resumo

@Composable
fun AjustesScreen(modelo: Modelo, onAbrir: (Rota) -> Unit, onVoltar: () -> Unit) {
    val ui by modelo.ui.collectAsStateWithLifecycle()
    val docs by modelo.biblioteca.docs.collectAsStateWithLifecycle()
    SettingsPage(onVoltar) {
        ModeSection(ui.modo, modelo::modo) { it.resumo }
        ThemeSection(ui.tema, modelo::tema)
        SectionLabel("Documentos")
        // Uma cópia já ligada continua à vista em qualquer modo.
        if (ui.modo.isFull || modelo.nuvem.ligada) {
            ActionRow(
                "Cópia no Google Drive",
                { onAbrir(Rota(Tela.DRIVE)) },
                summary = if (modelo.nuvem.ligada) "Ligada, em ${modelo.nuvem.nomeDaPasta}" else "Desligada",
                icon = AppIcons.Cloud,
            )
        }
        val copia by modelo.copia.copia.state
            .collectAsStateWithLifecycle()
        if (!ui.modo.isUltra || copia.connected) {
            ActionRow("Cópia no GitHub", { onAbrir(Rota(Tela.GITHUB)) }, summary = copia.summary, icon = AppIcons.Cloud)
        }
        val n = docs.values.count { it.lixo > 0 }
        ActionRow(
            "Lixeira",
            { onAbrir(Rota(Tela.LIXEIRA)) },
            summary = if (n == 0) "Vazia" else documentos(n),
            icon = AppIcons.Trash2,
        )
        SectionLabel("Privacidade")
        SettingsNote(
            "Os documentos ficam só neste celular. Nada sai daqui sem você compartilhar ou ligar uma cópia, no GitHub ou no Google Drive.",
        )
    }
}

/** Documentos excluídos, guardados por 30 dias. */
@Composable
fun LixeiraScreen(modelo: Modelo, onVoltar: () -> Unit) {
    val docs by modelo.biblioteca.docs.collectAsStateWithLifecycle()
    val lixo = docs.values.filter { it.lixo > 0 }.sortedByDescending { it.lixo }
    var apagar by rememberSaveable { mutableStateOf(emptyList<String>()) }
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Lixeira", onBack = onVoltar) {
            if (lixo.isNotEmpty()) QuietButton("Esvaziar", { apagar = lixo.map { it.id } }, danger = true)
        }
        if (lixo.isEmpty()) {
            EmptyState("A lixeira está vazia", "O que você excluir fica aqui por 30 dias.")
        } else {
            SettingsNote("Apagados para sempre após 30 dias.")
        }
        LazyColumn(Modifier.weight(1f)) {
            items(lixo, key = { it.id }) { d ->
                AppRow(d.titulo, summary = prazo(d)) {
                    IconAction(AppIcons.Undo2, "Restaurar", { modelo.biblioteca.lixeira(d.id, false) })
                    IconAction(AppIcons.Trash2, "Apagar para sempre", { apagar = listOf(d.id) })
                }
            }
        }
    }
    if (apagar.isNotEmpty()) {
        Confirmacao(
            "Apagar para sempre?",
            "${documentos(apagar.size)} e as fotos originais. Isso não tem volta.",
            "Apagar",
            { apagar = emptyList() },
            apagar.let { ids -> { ids.forEach(modelo.biblioteca::apagar) } },
        )
    }
}

private fun prazo(d: Doc): String {
    val dias = maxOf(1, 30 - (System.currentTimeMillis() - d.lixo) / Biblioteca.DIA)
    return if (dias == 1L) "Falta 1 dia" else "Faltam $dias dias"
}
