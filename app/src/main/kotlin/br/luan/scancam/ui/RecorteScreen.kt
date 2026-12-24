package br.luan.scancam.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import br.luan.familia.AppIcons
import br.luan.familia.AppTopBar
import br.luan.familia.BottomActions
import br.luan.familia.Familia
import br.luan.familia.IconAction
import br.luan.familia.PrimaryButton
import br.luan.familia.SecondaryButton
import br.luan.familia.Space
import br.luan.scancam.Fotos
import br.luan.scancam.Modelo
import br.luan.scancam.visao.Geometria
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ajuste manual dos quatro cantos de uma página. */
@Composable
fun RecorteScreen(modelo: Modelo, doc: String, pag: String, onVoltar: () -> Unit) {
    val area = remember { EstadoArea(listOf(modelo.biblioteca.pagina(doc, pag)?.cantos ?: Geometria.INTEIRA), ativo = 0) }
    var foto by remember { mutableStateOf<Bitmap?>(null) }
    val escopo = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        foto = withContext(Dispatchers.IO) { Fotos.ler(modelo.biblioteca.original(doc, pag), 1500) }
        if (foto == null) {
            onVoltar()
            modelo.avisar("Não consegui abrir a foto original.")
        }
    }
    val detectar = { b: Bitmap ->
        escopo.launch {
            val q = withContext(Dispatchers.Default) { Fotos.detectar(b) }
            if (q == null) modelo.avisar("Não achei as bordas. Ajuste os cantos com o dedo.") else area.itens[0] = q
        }
    }
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Recortar", onBack = onVoltar) {
            foto?.let { b -> IconAction(AppIcons.Scan, "Detectar as bordas", { detectar(b) }) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { foto?.let { Area(it, area, Modifier.fillMaxSize()) } }
        Dica("Arraste os cantos até as bordas da folha")
        BottomActions {
            SecondaryButton("Foto inteira", { area.itens[0] = Geometria.INTEIRA }, Modifier.weight(1f))
            PrimaryButton("Aplicar", {
                modelo.ajustar(doc, pag) { it.com(cantos = area.itens[0].clone()) }
                onVoltar()
            }, Modifier.weight(1f))
        }
    }
}

@Composable
internal fun Dica(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.bodyMedium,
        color = Familia.tokens.text2,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.s),
    )
}
