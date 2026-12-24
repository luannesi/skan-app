package br.luan.scancam

import android.graphics.Bitmap
import android.graphics.Point
import br.luan.scancam.visao.Palavra
import br.luan.scancam.visao.Texto
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.TimeUnit
import kotlin.math.hypot

/** Lê o texto de uma página no próprio celular: a imagem não sai dele (docs/adr/app/0007). Chamar fora da tela principal. */
object Leitor {
    private val mlKit by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** Trocado nos testes, que não têm o reconhecedor do Android. */
    internal var ler: (Bitmap) -> Texto = { b ->
        val lido = Tasks.await(mlKit.process(InputImage.fromBitmap(b, 0)), 30, TimeUnit.SECONDS)
        converter(lido, b.width.toFloat(), b.height.toFloat())
    }

    private fun converter(lido: Text, w: Float, h: Float) =
        Texto(
            lido.textBlocks
                .map { bloco ->
                    bloco.lines
                        .map { linha -> linha.elements.mapNotNull { e -> e.cornerPoints?.let { palavra(e.text, it, w, h) } } }
                        .filter { it.isNotEmpty() }
                }.filter { it.isNotEmpty() },
        )

    /** Os cantos vêm em volta da palavra, a partir do de cima à esquerda de quem lê, mesmo com a folha torta. */
    private fun palavra(texto: String, c: Array<Point>, w: Float, h: Float): Palavra? {
        if (c.size != 4 || texto.isBlank()) return null
        val altura = hypot((c[3].x - c[0].x).toFloat(), (c[3].y - c[0].y).toFloat())
        return Palavra(texto, c[3].x / w, c[3].y / h, c[2].x / w, c[2].y / h, altura / h)
    }
}
