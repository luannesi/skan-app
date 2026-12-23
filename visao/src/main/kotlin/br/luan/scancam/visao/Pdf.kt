package br.luan.scancam.visao

import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Gera um PDF com uma imagem JPEG por página, sem recomprimir (arquivos pequenos). */
object Pdf {
    class Pagina(
        val jpg: File,
        val w: Int,
        val h: Int,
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

    fun escrever(
        saida: OutputStream,
        paginas: List<Pagina>,
        titulo: String,
    ) {
        val fluxo = BufferedOutputStream(saida, 65_536)
        val o = Contador(fluxo)
        val pos = LongArray(4 + 3 * paginas.size)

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
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $lw $lh] /Resources << /XObject << /I ${k + 2} 0 R >> >> " +
                    "/Contents ${k + 1} 0 R >>\nendobj\n",
            )
            val desenho = "q $lw 0 0 $lh 0 0 cm /I Do Q"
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
        val tabela = o.n
        o.texto("xref\n0 ${pos.size}\n0000000000 65535 f \n")
        for (i in 1 until pos.size) o.texto(String.format(Locale.US, "%010d 00000 n \n", pos[i]))
        o.texto("trailer\n<< /Size ${pos.size} /Root 1 0 R /Info 3 0 R >>\nstartxref\n$tabela\n%%EOF\n")
        fluxo.flush()
    }
}
