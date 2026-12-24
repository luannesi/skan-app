package br.luan.scancam.visao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.math.hypot
import kotlin.math.max

/**
 * Fotos sintéticas com os cantos conhecidos (visao/ferramentas). Os mínimos ficam logo abaixo do que ela acerta hoje: uma
 * mudança que piore o resultado falha aqui.
 */
class DeteccaoTest {
    private class Caso(val nome: String, val foto: BufferedImage, val cantos: List<FloatArray>)

    private fun casos(pasta: String): List<Caso> =
        recurso("/$pasta/gabarito-cantos.txt").bufferedReader().readLines().filter { it.isNotBlank() }.map { linha ->
            val c = linha.split(" ")
            val valores =
                c
                    .drop(1)
                    .map { it.toFloat() }
                    .chunked(8)
                    .map { it.toFloatArray() }
            Caso(c[0], ImageIO.read(recurso("/$pasta/${c[0]}.jpg")), valores)
        }

    private fun recurso(nome: String) = checkNotNull(javaClass.getResourceAsStream(nome)) { nome }

    private fun reduzida(b: BufferedImage, lado: Int): BufferedImage {
        val e = lado / max(b.width, b.height).toDouble()
        if (e >= 1) return b
        // Pela metade de cada vez, como o app faz.
        val passo = if (e < .5) .5 else e
        val r = BufferedImage((b.width * passo).toInt(), (b.height * passo).toInt(), BufferedImage.TYPE_INT_RGB)
        r.createGraphics().run {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(b, 0, 0, r.width, r.height, null)
        }
        return reduzida(r, lado)
    }

    private fun pixels(b: BufferedImage) = b.getRGB(0, 0, b.width, b.height, null, 0, b.width)

    /** Maior distância entre os cantos, em relação à diagonal, na melhor das quatro voltas. */
    private fun erro(a: FloatArray, b: FloatArray, w: Int, h: Int): Double =
        (0 until 4).minOf { volta ->
            (0 until 4).maxOf { i ->
                val j = (i + volta) % 4
                hypot((a[2 * i] - b[2 * j]).toDouble() * w, (a[2 * i + 1] - b[2 * j + 1]).toDouble() * h)
            }
        } / hypot(w.toDouble(), h.toDouble())

    @Test fun achaAFolha() {
        val casos = casos("fotos")
        val certas =
            casos.count { c ->
                val p = reduzida(c.foto, 320)
                val g = reduzida(c.foto, 640)
                val q =
                    Deteccao.detectarFino(
                        Imagem.cinza(pixels(p)),
                        p.width,
                        p.height,
                        Imagem.cinza(pixels(g)),
                        g.width,
                        g.height,
                    )
                q != null && erro(q, c.cantos[0], c.foto.width, c.foto.height) < .01
            }
        println("folhas certas: $certas de ${casos.size}")
        assertTrue("folhas certas: $certas de ${casos.size}", certas >= MINIMO_FOLHAS)
    }

    @Test fun achaOsItensDaMesa() = medir("mesas", MINIMO_ITENS, MAXIMO_EXTRAS)

    /** De 4 a 12 fotos e folhas em fileiras, encostadas ou quase. */
    @Test fun separaItensEncostados() = medir("grades", MINIMO_ENCOSTADOS, MAXIMO_EXTRAS_ENCOSTADOS)

    private fun medir(pasta: String, minimo: Int, maximoExtras: Int) {
        var certos = 0
        var total = 0
        var extras = 0
        for (c in casos(pasta)) {
            val p = reduzida(c.foto, 480)
            val itens = VariosItens.detectar(pixels(p), p.width, p.height)
            VariosItens.refinar(itens, pixels(c.foto), c.foto.width, c.foto.height)
            val achados = c.cantos.count { q -> itens.any { erro(it, q, c.foto.width, c.foto.height) < .012 } }
            certos += achados
            total += c.cantos.size
            extras += itens.size - achados
        }
        println("$pasta: $certos de $total, extras $extras")
        assertTrue("$pasta: $certos de $total", certos >= minimo)
        assertTrue("$pasta, itens a mais: $extras", extras <= maximoExtras)
    }

    @Test fun mesaVaziaNaoTemFolha() {
        assertNull(Deteccao.detectar(IntArray(240 * 320) { 128 }, 240, 320))
        assertEquals(0, VariosItens.detectar(IntArray(360 * 480) { 0x808080 }, 360, 480).size)
    }

    private companion object {
        const val MINIMO_FOLHAS = 17
        const val MINIMO_ITENS = 42
        const val MAXIMO_EXTRAS = 4
        const val MINIMO_ENCOSTADOS = 80
        const val MAXIMO_EXTRAS_ENCOSTADOS = 26
    }
}
