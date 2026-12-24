package br.luan.scancam.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import br.luan.scancam.Doc
import br.luan.scancam.Fotos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val miniaturas =
    object : LruCache<String, Bitmap>(24 shl 20) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

/**
 * Imagem do arquivo no tamanho [lado], lida fora da tela principal. O nome do arquivo muda a cada versão da página,
 * então a memória nunca fica velha; [tentativa] muda quando o arquivo pode ter acabado de ficar pronto.
 */
@Composable
internal fun imagem(f: File, lado: Int, tentativa: Int): State<Bitmap?> {
    val chave = "${f.path}@$lado"
    return produceState(miniaturas[chave], chave, tentativa) {
        if (value == null || miniaturas[chave] == null) {
            value =
                withContext(Dispatchers.IO) { if (f.exists()) Fotos.ler(f, lado) else null }?.also { miniaturas.put(chave, it) } ?: value
        }
    }
}

internal fun paginas(n: Int) = if (n == 1) "1 página" else "$n páginas"

internal fun documentos(n: Int) = if (n == 1) "1 documento" else "$n documentos"

internal val Doc.vazio get() = paginas.isEmpty()
