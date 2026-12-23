package br.luan.scancam.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import br.luan.familia.Familia
import br.luan.scancam.visao.Geometria
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Quadriláteros sobre uma foto. O item [ativo] mostra os cantos. */
class EstadoArea(itens: List<FloatArray> = emptyList(), ativo: Int = -1) {
    val itens = mutableStateListOf<FloatArray>().apply { addAll(itens) }
    var ativo by mutableIntStateOf(ativo)

    fun trocar(novos: List<FloatArray>) {
        ativo = -1
        itens.clear()
        itens.addAll(novos)
    }
}

/** Onde a foto fica na tela, com margem para os cantos poderem ser tocados. */
private fun quadro(tela: Size, foto: Bitmap, margem: Float): Rect {
    val e = min((tela.width - 2 * margem) / foto.width, (tela.height - 2 * margem) / foto.height)
    val w = foto.width * e
    val h = foto.height * e
    return Rect(Offset((tela.width - w) / 2, (tela.height - h) / 2), Size(w, h))
}

private fun Rect.ponto(q: FloatArray, i: Int) = Offset(left + q[2 * i] * width, top + q[2 * i + 1] * height)

private fun Rect.caminho(q: FloatArray) =
    Path().apply {
        ponto(q, 0).let { moveTo(it.x, it.y) }
        for (i in 1 until 4) ponto(q, i).let { lineTo(it.x, it.y) }
        close()
    }

/**
 * Ajuste dos cantos com o dedo e lupa. Com [varios], os itens são numerados e tocar em um deles o escolhe.
 */
@Composable
fun Area(foto: Bitmap, estado: EstadoArea, modifier: Modifier = Modifier, varios: Boolean = false) {
    val imagem = remember(foto) { foto.asImageBitmap() }
    var preso by remember { mutableIntStateOf(-1) }
    val cor = Familia.tokens.accent
    val medidor = rememberTextMeasurer()
    val numero = MaterialTheme.typography.titleMedium.copy(color = Color.White)
    Canvas(
        modifier
            .systemGestureExclusion() // o gesto de voltar não rouba o arraste perto da borda
            .pointerInput(foto, varios) {
                awaitEachGesture {
                    val inicio = awaitFirstDown()
                    val r = quadro(Size(size.width.toFloat(), size.height.toFloat()), foto, MARGEM.toPx())
                    val item = estado.ativo
                    val q = estado.itens.getOrNull(item)
                    val alcance = (if (varios) 32.dp else 56.dp).toPx()
                    preso = q?.let { maisPerto(r, it, inicio.position, alcance) } ?: -1
                    val folga = if (q != null && preso >= 0) r.ponto(q, preso) - inicio.position else Offset.Zero
                    var arrastou = false
                    while (true) {
                        val m = awaitPointerEvent().changes.firstOrNull { it.id == inicio.id } ?: break
                        if (!m.pressed) break
                        if ((m.position - inicio.position).getDistance() > viewConfiguration.touchSlop / 2) arrastou = true
                        if (arrastou && preso >= 0) {
                            m.consume()
                            val p = m.position + folga
                            val n = estado.itens[item].clone()
                            n[2 * preso] = ((p.x - r.left) / r.width).coerceIn(0f, 1f)
                            n[2 * preso + 1] = ((p.y - r.top) / r.height).coerceIn(0f, 1f)
                            if (Geometria.convexo(n)) estado.itens[item] = n
                        }
                    }
                    if (varios && !arrastou && preso < 0) {
                        val x = (inicio.position.x - r.left) / r.width
                        val y = (inicio.position.y - r.top) / r.height
                        val tocado = estado.itens.indexOfLast { Geometria.contem(it, x, y) }
                        estado.ativo = if (tocado == estado.ativo) -1 else tocado
                    }
                    preso = -1
                }
            },
    ) {
        val r = quadro(size, foto, MARGEM.toPx())
        desenharFoto(imagem, r)
        desenharVeu(r, estado.itens)
        estado.itens.forEachIndexed { i, q ->
            val caminho = r.caminho(q)
            if (varios && i == estado.ativo) drawPath(caminho, cor, alpha = .24f)
            drawPath(caminho, cor, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
            if (varios) desenharNumero(r, q, i + 1, medidor, numero)
        }
        val q = estado.itens.getOrNull(estado.ativo) ?: return@Canvas
        for (i in 0 until 4) {
            drawCircle(Color.White, 9.dp.toPx(), r.ponto(q, i))
            drawCircle(cor, 9.dp.toPx(), r.ponto(q, i), style = Stroke(2.dp.toPx()))
        }
        if (preso >= 0) desenharLupa(imagem, r, q, preso, cor)
    }
}

private val MARGEM = 20.dp

private fun maisPerto(r: Rect, q: FloatArray, p: Offset, alcance: Float): Int {
    val i = (0 until 4).minBy { (r.ponto(q, it) - p).getDistance() }
    return if ((r.ponto(q, i) - p).getDistance() < alcance) i else -1
}

private fun DrawScope.desenharFoto(foto: ImageBitmap, r: Rect) =
    drawImage(
        foto,
        dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()),
        dstSize = IntSize(r.width.roundToInt(), r.height.roundToInt()),
    )

/** Escurece o que fica de fora. */
private fun DrawScope.desenharVeu(r: Rect, itens: List<FloatArray>) {
    val dentro = Path().apply { itens.forEach { addPath(r.caminho(it)) } }
    clipPath(dentro, ClipOp.Difference) { drawRect(Color.Black, r.topLeft, r.size, alpha = .5f) }
}

private fun DrawScope.desenharNumero(r: Rect, q: FloatArray, n: Int, medidor: TextMeasurer, estilo: TextStyle) {
    var centro = Offset.Zero
    for (i in 0 until 4) centro += r.ponto(q, i) / 4f
    drawCircle(Color(0xCC0B0B0B), 14.dp.toPx(), centro)
    val t = medidor.measure(n.toString(), estilo)
    drawText(t, topLeft = centro - Offset(t.size.width / 2f, t.size.height / 2f))
}

/** Lupa no canto oposto ao dedo, com a mira no canto que está sendo arrastado. */
private fun DrawScope.desenharLupa(foto: ImageBitmap, r: Rect, q: FloatArray, canto: Int, cor: Color) {
    val raio = 52.dp.toPx()
    val borda = raio + 4.dp.toPx()
    val alvo = r.ponto(q, canto)
    val centro = Offset(if (alvo.x < size.width / 2) size.width - borda else borda, borda)
    val aumento = max(r.width / foto.width * 2.5f, 1f)
    val circulo = Path().apply { addOval(Rect(centro, raio)) }
    val w = foto.width * aumento
    val h = foto.height * aumento
    val ampliado = Rect(Offset(centro.x - q[2 * canto] * w, centro.y - q[2 * canto + 1] * h), Size(w, h))
    clipPath(circulo) {
        drawRect(Color.Black)
        desenharFoto(foto, ampliado)
        for (vizinho in listOf((canto + 1) % 4, (canto + 3) % 4)) {
            drawLine(cor, centro, ampliado.ponto(q, vizinho), 2.dp.toPx())
        }
    }
    drawCircle(cor, raio, centro, style = Stroke(2.dp.toPx()))
}
