package br.luan.scancam.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import br.luan.familia.AppDialog
import br.luan.familia.Familia

/** Lista de ações. Tocar fora ou em Fechar sai sem fazer nada. */
@Composable
internal fun Janela(titulo: String, onFechar: () -> Unit, conteudo: @Composable () -> Unit) {
    AppDialog(titulo, onFechar, "Fechar", onFechar, dismiss = null) { Column { conteudo() } }
}

/** Texto reconhecido, para selecionar ou copiar inteiro. Nulo enquanto ainda está sendo lido. */
@Composable
internal fun JanelaTexto(titulo: String, texto: String?, onFechar: () -> Unit) {
    val contexto = LocalContext.current
    AppDialog(titulo, onFechar, "Copiar", {
        contexto.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(titulo, texto))
        onFechar()
    }, dismiss = "Fechar", confirmEnabled = !texto.isNullOrBlank()) {
        SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                when {
                    texto == null -> "Lendo o texto…"
                    texto.isBlank() -> "Não encontrei texto aqui."
                    else -> texto
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (texto.isNullOrBlank()) Familia.tokens.text2 else Familia.tokens.text,
            )
        }
    }
}

/** Pergunta antes de algo que não tem volta. */
@Composable
internal fun Confirmacao(titulo: String, texto: String, acao: String, onFechar: () -> Unit, onConfirmar: () -> Unit) {
    AppDialog(titulo, onFechar, acao, {
        onFechar()
        onConfirmar()
    }, danger = true) { Text(texto, style = MaterialTheme.typography.bodyLarge, color = Familia.tokens.text2) }
}

@Composable
internal fun Campo(rotulo: String, valor: String, onMudar: (String) -> Unit, modifier: Modifier = Modifier, dica: String? = null) {
    OutlinedTextField(
        value = valor,
        onValueChange = onMudar,
        modifier = modifier.fillMaxWidth(),
        label = { Text(rotulo) },
        placeholder = dica?.let { { Text(it) } },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
    )
}
