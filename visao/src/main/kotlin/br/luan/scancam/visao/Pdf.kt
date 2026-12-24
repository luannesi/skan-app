package br.luan.scancam.visao

import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.charset.Charset
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Gera um PDF com uma imagem JPEG por página, sem recomprimir, e o texto reconhecido por cima, invisível, para buscar e copiar. */
object Pdf {
    class Pagina(
        val jpg: File,
        val w: Int,
        val h: Int,
        val texto: Texto? = null,
    )

    /** Conta os bytes escritos: o PDF guarda a posição de cada objeto. */
    private class Contador(
        private val saida: OutputStream,
    ) {
        var n = 0L
            private set

        fun texto(s: String) = bytes(s.toByteArray(Charsets.ISO_8859_1))

        fun bytes(
            b: ByteArray,
            tamanho: Int = b.size,
        ) {
            saida.write(b, 0, tamanho)
            n += tamanho
        }
    }

    /** Tamanho da página em pontos: A4 quando a proporção é de A4; senão, o lado maior fica com 842 pontos. */
    internal fun pontos(
        w: Int,
        h: Int,
    ): Pair<Float, Float> {
        val r = max(w, h) / min(w, h).toFloat()
        val menor = if (abs(r / 1.41421f - 1) < .02f) 595.28f else 841.89f / r
        return if (w > h) 841.89f to menor else menor to 841.89f
    }

    /** Cada palavra no lugar dela, esticada para ter a mesma largura que tem na folha. O modo 3 não pinta nada. */
    private fun invisivel(
        texto: Texto,
        largura: Float,
        altura: Float,
    ): String =
        buildString {
            append("\nBT 3 Tr\n")
            for (linha in texto.paragrafos.flatten()) {
                for (w in linha) {
                    val bytes = w.texto.toByteArray(ANSI)
                    val dx = (w.x1 - w.x0) * largura
                    val dy = (w.y0 - w.y1) * altura
                    val comprimento = hypot(dx, dy)
                    val corpo = w.altura * altura
                    val natural = bytes.sumOf { largura(it.toInt() and 0xff) } / 1000f * corpo
                    if (comprimento < .5f || corpo < .5f || natural <= 0f) continue
                    val c = dx / comprimento
                    val s = dy / comprimento
                    // As letras com perna descem da linha de base: sobe um pouco a partir do canto de baixo.
                    val sobe = corpo * .2f
                    val x = w.x0 * largura - s * sobe
                    val y = (1 - w.y0) * altura + c * sobe
                    val hex = bytes.joinToString("") { "%02X".format(it) }
                    append(String.format(Locale.US, "/F %.2f Tf %.2f Tz ", corpo, 100 * comprimento / natural))
                    // O espaço no fim separa as palavras ao copiar.
                    append(String.format(Locale.US, "%.4f %.4f %.4f %.4f %.2f %.2f Tm <%s20> Tj\n", c, s, -s, c, x, y, hex))
                }
            }
            append("ET")
        }

    private val ANSI = Charset.forName("windows-1252")

    /** Larguras da Helvetica, do espaço ao til, em milésimos do corpo. */
    private val LARGURAS =
        intArrayOf(
            278,
            278,
            355,
            556,
            556,
            889,
            667,
            191,
            333,
            333,
            389,
            584,
            278,
            333,
            278,
            278,
            556,
            556,
            556,
            556,
            556,
            556,
            556,
            556,
            556,
            556,
            278,
            278,
            584,
            584,
            584,
            556,
            1015,
            667,
            667,
            722,
            722,
            667,
            611,
            778,
            722,
            278,
            500,
            667,
            556,
            833,
            722,
            778,
            667,
            778,
            722,
            667,
            611,
            722,
            667,
            944,
            667,
            667,
            611,
            278,
            278,
            278,
            469,
            556,
            333,
            556,
            556,
            500,
            556,
            556,
            278,
            556,
            556,
            222,
            222,
            500,
            222,
            833,
            556,
            556,
            556,
            556,
            333,
            500,
            278,
            556,
            500,
            722,
            500,
            500,
            500,
            334,
            260,
            334,
            584,
        )

    /** A letra acentuada tem a largura da letra sem acento. */
    private fun largura(codigo: Int): Int {
        val simples =
            if (codigo <
                128
            ) {
                codigo
            } else {
                Normalizer.normalize(String(byteArrayOf(codigo.toByte()), ANSI), Normalizer.Form.NFD)[0].code
            }
        return LARGURAS.getOrElse(simples - 32) { 556 }
    }

    fun escrever(
        saida: OutputStream,
        paginas: List<Pagina>,
        titulo: String,
    ) {
        val fluxo = BufferedOutputStream(saida, 65_536)
        val o = Contador(fluxo)
        val fonte = 4 + 3 * paginas.size
        val pos = LongArray(fonte + 1)

        fun objeto(
            numero: Int,
            corpo: String,
        ) {
            pos[numero] = o.n
            o.texto("$numero 0 obj\n$corpo")
        }
        o.texto("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n")
        objeto(1, "<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        val filhos = paginas.indices.joinToString("") { "${4 + 3 * it} 0 R " }
        objeto(2, "<< /Type /Pages /Count ${paginas.size} /Kids [ $filhos] >>\nendobj\n")
        val tituloHex = titulo.map { String.format(Locale.US, "%04X", it.code) }.joinToString("", prefix = "FEFF")
        objeto(3, "<< /Title <$tituloHex> /Producer (Skan) >>\nendobj\n")
        paginas.forEachIndexed { i, p ->
            val k = 4 + 3 * i
            val (largura, altura) = pontos(p.w, p.h)
            val lw = String.format(Locale.US, "%.2f", largura)
            val lh = String.format(Locale.US, "%.2f", altura)
            objeto(
                k,
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $lw $lh] /Resources << /XObject << /I ${k + 2} 0 R >> " +
                    "/Font << /F $fonte 0 R >> >> " +
                    "/Contents ${k + 1} 0 R >>\nendobj\n",
            )
            val desenho = "q $lw 0 0 $lh 0 0 cm /I Do Q" + p.texto?.let { invisivel(it, largura, altura) }.orEmpty()
            objeto(k + 1, "<< /Length ${desenho.length} >>\nstream\n$desenho\nendstream\nendobj\n")
            objeto(
                k + 2,
                "<< /Type /XObject /Subtype /Image /Width ${p.w} /Height ${p.h} /ColorSpace /DeviceRGB /BitsPerComponent 8 " +
                    "/Filter /DCTDecode /Length ${p.jpg.length()} >>\nstream\n",
            )
            val parte = ByteArray(65_536)
            p.jpg.inputStream().use { e ->
                while (true) {
                    val lidos = e.read(parte)
                    if (lidos <= 0) break
                    o.bytes(parte, lidos)
                }
            }
            o.texto("\nendstream\nendobj\n")
        }
        objeto(fonte, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n")
        val tabela = o.n
        o.texto("xref\n0 ${pos.size}\n0000000000 65535 f \n")
        for (i in 1 until pos.size) o.texto(String.format(Locale.US, "%010d 00000 n \n", pos[i]))
        o.texto("trailer\n<< /Size ${pos.size} /Root 1 0 R /Info 3 0 R >>\nstartxref\n$tabela\n%%EOF\n")
        fluxo.flush()
    }
}
