package br.luan.scancam.visao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random

/** Fotos simuladas da mesma folha: cantos um pouco errados, luz diferente, ruído e um reflexo que muda de lugar. */
class ReflexoTest {
    private val w = 636
    private val h = 900

    private fun pagina(semente: Int): IntArray {
        val b = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = b.createGraphics()
        g.color = Color(225, 222, 214)
        g.fillRect(0, 0, w, h)
        val r = Random(semente)
        g.color = Color(40, 40, 46)
        for (linha in 0 until 34) {
            g.font = Font(Font.SANS_SERIF, Font.PLAIN, 13 + r.nextInt(4))
            g.drawString((1..9).joinToString(" ") { Integer.toString(r.nextInt(1_000_000), 36) }, 40, 60 + linha * 24)
        }
        g.color = Color(60, 110, 170)
        g.fillRect(400, 600, 150, 110)
        return b.getRGB(0, 0, w, h, null, 0, w)
    }

    /** [canto]: quanto cada canto da folha foi detectado fora do lugar, em pixels. */
    private fun foto(limpa: IntArray, semente: Int, canto: Double, brilho: Pair<Double, Double>?, luz: Double): IntArray {
        val r = Random(semente)
        val erro = FloatArray(8) { ((r.nextDouble() * 2 - 1) * canto / (if (it % 2 == 0) w else h)).toFloat() }
        val perspectiva = perspectiva(FloatArray(8) { Geometria.INTEIRA[it] + erro[it] })
        return IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val u = x / w.toDouble()
            val v = y / h.toDouble()
            val (px, py) = Reflexo.aplicar(perspectiva, u, v)
            val sx = (px * w).coerceIn(0.0, w - 1.001)
            val sy = (py * h).coerceIn(0.0, h - 1.001)
            val xi = sx.toInt()
            val yi = sy.toInt()
            val fx = sx - xi
            val fy = sy - yi
            var extra = 0.0
            if (brilho != null) {
                val bx = (u - brilho.first) / .16
                val by = (v - brilho.second) / .11
                extra = 260 * exp(-(bx * bx + by * by))
            }
            var c = 0xff shl 24
            for (s in intArrayOf(16, 8, 0)) {
                fun p(a: Int, b: Int) = (limpa[b * w + a] shr s and 255).toDouble()
                val m = (p(xi, yi) * (1 - fx) + p(xi + 1, yi) * fx) * (1 - fy) + (p(xi, yi + 1) * (1 - fx) + p(xi + 1, yi + 1) * fx) * fy
                c = c or ((m * luz + extra + r.nextInt(-3, 4)).toInt().coerceIn(0, 255) shl s)
            }
            c
        }
    }

    private fun cinza(c: Int) = (77 * (c shr 16 and 255) + 150 * (c shr 8 and 255) + 29 * (c and 255)) shr 8

    /** Junta como o app: endireita cada foto pelos cantos corrigidos e mistura na ordem do plano. */
    private fun juntar(fotos: List<IntArray>, plano: Reflexo.Plano): IntArray {
        val s = IntArray(w * h)
        for (p in plano.partes) {
            val f = fotos[p.foto]
            val perspectiva = perspectiva(p.folha)
            val endireitada =
                IntArray(w * h) { i ->
                    val (x, y) = Reflexo.aplicar(perspectiva, (i % w + .5) / w, (i / w + .5) / h)
                    val a = (x * w).toInt()
                    val b = (y * h).toInt()
                    if (a in 0 until w && b in 0 until h) f[b * w + a] else 0
                }
            Reflexo.misturar(s, endireitada, w, h, 0, h, plano, p)
        }
        return s
    }

    /** Leva o quadrado de 0 a 1 ao quadrilátero [q] (fórmula de Heckbert). */
    private fun perspectiva(q: FloatArray): DoubleArray {
        val (x0, y0, x1, y1) = q.map { it.toDouble() }
        val (x2, y2, x3, y3) = q.drop(4).map { it.toDouble() }
        val sx = x0 - x1 + x2 - x3
        val sy = y0 - y1 + y2 - y3
        val dx1 = x1 - x2
        val dx2 = x3 - x2
        val dy1 = y1 - y2
        val dy2 = y3 - y2
        val d = dx1 * dy2 - dx2 * dy1
        val g = (sx * dy2 - dx2 * sy) / d
        val hh = (dx1 * sy - sx * dy1) / d
        return doubleArrayOf(x1 - x0 + g * x1, x3 - x0 + hh * x3, x0, y1 - y0 + g * y1, y3 - y0 + hh * y3, y0, g, hh, 1.0)
    }

    /** Parte da folha com brilho bem diferente do da folha limpa, comparando médias de 7 x 7 pontos. */
    private fun estragado(r: IntArray, limpa: IntArray): Double {
        val a = Imagem.borrar(Imagem.cinza(r), w, h, 3)
        val b = Imagem.borrar(Imagem.cinza(limpa), w, h, 3)
        val pontos = (0 until w * h).filter { it % w in 20 until w - 20 && it / w in 20 until h - 20 }
        return pontos.count { abs(a[it] - b[it]) > 22 } / pontos.size.toDouble()
    }

    @Test fun tiraOReflexoComQualquerQuantidade() {
        val limpa = pagina(1)
        val lugares = listOf(.3 to .3, .7 to .35, .5 to .7, .25 to .75, .75 to .8, .5 to .15, .2 to .5)
        for (n in listOf(2, 3, 5, 7)) {
            val fotos = List(n) { foto(limpa, 10 + it, if (it == 0) 0.0 else 7.0, lugares[it], 1 - .03 * it) }
            val antes = fotos.minOf { estragado(it, limpa) }
            val plano = Reflexo.planejar(fotos, w, h)
            assertNotNull("$n fotos", plano)
            assertEquals(0, plano!!.descartadas)
            val depois = estragado(juntar(fotos, plano), limpa)
            println(
                "$n fotos: melhor foto sozinha ${"%.2f".format(
                    antes * 100,
                )}%, juntas ${"%.2f".format(depois * 100)}%, partes ${plano.partes.size}",
            )
            // Com duas fotos, os reflexos se cruzam no meio e ali nenhuma está limpa: de 0,8% a 1,6% conforme a fonte do texto.
            assertTrue("$n fotos: $depois", depois < if (n == 2) .02 else .004)
        }
    }

    @Test fun semReflexoUsaUmaFotoSo() {
        val limpa = pagina(2)
        val fotos = List(3) { foto(limpa, 30 + it, if (it == 0) 0.0 else 5.0, null, 1.0) }
        val plano = Reflexo.planejar(fotos, w, h)!!
        assertTrue("corrigido ${plano.corrigido}", plano.corrigido < .002f)
        assertTrue(estragado(juntar(fotos, plano), limpa) < .004)
    }

    @Test fun outraFolhaFicaDeFora() {
        val a = pagina(3)
        val b = pagina(4)
        assertNull(Reflexo.planejar(listOf(foto(a, 1, 0.0, .3 to .3, 1.0), foto(b, 2, 4.0, null, 1.0)), w, h))
        val plano =
            Reflexo.planejar(
                listOf(foto(a, 1, 0.0, .3 to .3, 1.0), foto(b, 2, 4.0, null, 1.0), foto(a, 3, 5.0, .7 to .7, 1.0)),
                w,
                h,
            )!!
        assertEquals(1, plano.descartadas)
        assertTrue(plano.partes.none { it.foto == 1 })
        assertNull(Reflexo.planejar(listOf(a), w, h))
    }
}
