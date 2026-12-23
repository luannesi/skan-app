package br.luan.scancam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import br.luan.scancam.visao.Deteccao
import br.luan.scancam.visao.Filtros
import br.luan.scancam.visao.Geometria
import br.luan.scancam.visao.Imagem
import br.luan.scancam.visao.VariosItens
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Liga as imagens do Android às contas do módulo `visao`. */
object Fotos {
    /** Lado maior de uma página: A4 a 300 pontos por polegada. */
    const val LADO = 3508

    /** Lado maior da foto de uma mesa com vários itens, para cada um sair com boa definição. */
    const val LADO_VARIOS = 4700

    fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    /** Abre a foto em pé e com no máximo [lado] pixels no lado maior. */
    fun abrir(f: File, lado: Int = LADO): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        val maior = max(o.outWidth, o.outHeight)
        if (maior <= 0) throw IOException("foto ilegível")
        o.inJustDecodeBounds = false
        o.inSampleSize = 1
        while (maior / (o.inSampleSize * 2) >= lado) o.inSampleSize *= 2
        val b = BitmapFactory.decodeFile(f.path, o) ?: throw IOException("foto ilegível")
        val giro = giroDaFoto(f)
        val escala = min(1f, lado / max(b.width, b.height).toFloat())
        if (giro == 0 && escala == 1f && !b.hasAlpha()) return b
        val w = (b.width * escala).roundToInt()
        val h = (b.height * escala).roundToInt()
        val deitada = giro % 180 != 0
        val r = Bitmap.createBitmap(if (deitada) h else w, if (deitada) w else h, Bitmap.Config.ARGB_8888)
        val m = Matrix()
        m.postScale(escala, escala)
        m.postTranslate(-w / 2f, -h / 2f)
        m.postRotate(giro.toFloat())
        m.postTranslate(r.width / 2f, r.height / 2f)
        Canvas(r).run {
            drawColor(Color.WHITE)
            drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        b.recycle()
        return r
    }

    private fun giroDaFoto(f: File): Int =
        try {
            when (if (heif(f)) 1 else ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: IOException) {
            0
        }

    /** Em HEIF e AVIF o Android já entrega a imagem girada; aplicar o EXIF giraria duas vezes. */
    private fun heif(f: File): Boolean {
        val inicio = ByteArray(8)
        return f.inputStream().use { it.read(inicio) } == 8 && String(inicio, 4, 4, Charsets.ISO_8859_1) == "ftyp"
    }

    fun gravar(b: Bitmap, f: File, qualidade: Int) {
        val novo = File(f.path + ".tmp")
        val ok = novo.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, qualidade, it) }
        if (!ok || !novo.renameTo(f)) {
            novo.delete()
            throw IOException("sem espaço para gravar")
        }
    }

    /** Reduz pela metade várias vezes, para não perder linhas finas. Pode devolver a própria [b]. */
    fun reduzir(b: Bitmap, lado: Int): Bitmap {
        var a = b

        fun trocar(w: Int, h: Int) {
            val n = Bitmap.createScaledBitmap(a, max(1, w), max(1, h), true)
            if (a !== b && a !== n) a.recycle()
            a = n
        }
        while (max(a.width, a.height) >= lado * 2) trocar(a.width / 2, a.height / 2)
        val e = lado / max(a.width, a.height).toFloat()
        if (e < 1) trocar((a.width * e).roundToInt(), (a.height * e).roundToInt())
        return a
    }

    /** Usa uma versão reduzida e a descarta em seguida. */
    inline fun <T> comReduzida(b: Bitmap, lado: Int, uso: (Bitmap) -> T): T {
        val r = reduzir(b, lado)
        return try {
            uso(r)
        } finally {
            if (r !== b) r.recycle()
        }
    }

    fun detectar(b: Bitmap): FloatArray? =
        comReduzida(b, 640) { g ->
            comReduzida(g, 320) { p ->
                Deteccao.detectarFino(
                    Imagem.cinza(pixels(p)),
                    p.width,
                    p.height,
                    Imagem.cinza(pixels(g)),
                    g.width,
                    g.height,
                )
            }
        }

    /** Itens sobre a mesa: acha em 480 px e ajusta em até 1400 px. */
    fun detectarVarios(b: Bitmap): List<FloatArray> {
        val itens = comReduzida(b, 480) { VariosItens.detectar(pixels(it), it.width, it.height) }
        if (itens.isNotEmpty() && max(b.width, b.height) > 700) {
            comReduzida(b, 1400) { VariosItens.refinar(itens, pixels(it), it.width, it.height) }
        }
        return itens
    }

    /** Endireita o quadrilátero [q] e gira de 90 em 90 graus. */
    fun corrigir(b: Bitmap, q: FloatArray, giro: Int): Bitmap {
        val de = FloatArray(8) { q[it] * if (it % 2 == 0) b.width else b.height }
        val d = Geometria.tamanho(de, LADO)
        val voltas = (giro / 90).mod(4)
        val w = d[voltas % 2]
        val h = d[1 - voltas % 2]
        val cantos = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
        val para = FloatArray(8) { cantos[(it + 2 * voltas) % 8] }
        val m = Matrix()
        if (!m.setPolyToPoly(de, 0, para, 0, 4)) m.setScale(w / b.width.toFloat(), h / b.height.toFloat())
        val r = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(r).run {
            drawColor(Color.WHITE)
            drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        return r
    }

    /** Aplica o filtro em faixas, para caber na memória. */
    fun filtrar(b: Bitmap, filtro: Int) {
        if (filtro == Filtros.ORIGINAL) return
        val luz = comReduzida(b, 800) { Filtros.luz(pixels(it), it.width, it.height) }
        val faixa = 64
        val x = IntArray(b.width * faixa)
        for (y in 0 until b.height step faixa) {
            val n = min(faixa, b.height - y)
            b.getPixels(x, 0, b.width, 0, y, b.width, n)
            Filtros.aplicar(x, b.width, b.height, y, n, luz, filtro)
            b.setPixels(x, 0, b.width, 0, y, b.width, n)
        }
    }

    /** Lê só o tamanho necessário para mostrar. Nulo se não der para ler. */
    fun ler(f: File, lado: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) return null
        o.inJustDecodeBounds = false
        o.inSampleSize = 1
        while (max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= lado) o.inSampleSize *= 2
        return BitmapFactory.decodeFile(f.path, o)
    }

    fun medida(f: File): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        return o.outWidth to o.outHeight
    }
}
