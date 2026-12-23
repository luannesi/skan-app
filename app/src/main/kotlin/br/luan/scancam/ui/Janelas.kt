package br.luan.scancam.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import br.luan.familia.AppDialog
import br.luan.familia.Familia

/** Lista de ações. Tocar fora ou em Fechar sai sem fazer nada. */
@Composable
internal fun Janela(titulo: String, onFechar: () -> Unit, conteudo: @Composable () -> Unit) {
    AppDialog(titulo, onFechar, "Fechar", onFechar, dismiss = null) { Column { conteudo() } }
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
