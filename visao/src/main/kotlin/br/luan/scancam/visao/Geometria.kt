package br.luan.scancam.visao

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Quadriláteros em 8 valores: x e y dos cantos superior esquerdo, superior direito, inferior direito e inferior
 * esquerdo. Fora do módulo, as medidas vão de 0 a 1 em relação à foto; dentro dele, em geral, são pixels.
 */
object Geometria {
    private const val A4 = 1.41421f

    val INTEIRA: FloatArray get() = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)

    internal fun lim01(v: Float): Float =
        if (v < 0) {
            0f
        } else if (v > 1) {
            1f
        } else {
            v
        }

    internal fun paraPixels(
        q: FloatArray,
        w: Int,
        h: Int,
    ) = FloatArray(8) { k -> q[k] * (if (k % 2 == 0) w else h) - .5f }

    internal fun paraFracoes(
        p: FloatArray,
        w: Int,
        h: Int,
        destino: FloatArray = p,
    ): FloatArray {
        for (k in 0 until 8) destino[k] = lim01((p[k] + .5f) / (if (k % 2 == 0) w else h))
        return destino
    }

    internal fun area(p: FloatArray): Float {
        var s = 0f
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            s += p[2 * i] * p[2 * j + 1] - p[2 * j] * p[2 * i + 1]
        }
        return abs(s) / 2
    }

    /** Verdadeiro se os 4 pontos, nessa ordem, formam um quadrilátero convexo. */
    fun convexo(p: FloatArray): Boolean {
        var sinal = 0
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            val k = (i + 2) % 4
            val c =
                (p[2 * j] - p[2 * i]) * (p[2 * k + 1] - p[2 * j + 1]) - (p[2 * j + 1] - p[2 * i + 1]) * (p[2 * k] - p[2 * j])
            val s =
                if (c > 0) {
                    1
                } else if (c < 0) {
                    -1
                } else {
                    0
                }
            if (s == 0 || (sinal != 0 && s != sinal)) return false
            sinal = s
        }
        return true
    }

    private fun lado(
        p: FloatArray,
        i: Int,
        j: Int,
    ): Float = hypot((p[2 * i] - p[2 * j]).toDouble(), (p[2 * i + 1] - p[2 * j + 1]).toDouble()).toFloat()

    /** Descarta formas que uma folha vista de cima não teria: lados opostos muito diferentes ou cantos muito agudos. */
    internal fun proporcional(p: FloatArray): Boolean {
        val a = lado(p, 0, 1)
        val b = lado(p, 1, 2)
        val c = lado(p, 2, 3)
        val d = lado(p, 3, 0)
        if (min(a, c) < .4f * max(a, c) || min(b, d) < .4f * max(b, d)) return false
        if (min(a + c, b + d) < .18f * max(a + c, b + d)) return false
        for (i in 0 until 4) {
            val e = (i + 3) % 4
            val f = (i + 1) % 4
            val ux = p[2 * e] - p[2 * i]
            val uy = p[2 * e + 1] - p[2 * i + 1]
            val vx = p[2 * f] - p[2 * i]
            val vy = p[2 * f + 1] - p[2 * i + 1]
            val limite = .65f * hypot(ux.toDouble(), uy.toDouble()) * hypot(vx.toDouble(), vy.toDouble())
            if (abs(ux * vx + uy * vy) > limite) return false
        }
        return true
    }

    /** Põe os cantos em ordem: superior esquerdo, superior direito, inferior direito, inferior esquerdo. */
    fun ordenar(p: FloatArray) {
        val cx = (p[0] + p[2] + p[4] + p[6]) / 4
        val cy = (p[1] + p[3] + p[5] + p[7]) / 4
        val v =
            (0 until 4)
                .map { floatArrayOf(p[2 * it], p[2 * it + 1]) }
                .sortedBy { atan2((it[1] - cy).toDouble(), (it[0] - cx).toDouble()).toFloat() }
        var inicio = 0
        for (i in 1 until 4) if (v[i][0] + v[i][1] < v[inicio][0] + v[inicio][1]) inicio = i
        for (i in 0 until 4) {
            p[2 * i] = v[(inicio + i) % 4][0]
            p[2 * i + 1] = v[(inicio + i) % 4][1]
        }
    }

    /** Verdadeiro se o ponto está dentro do quadrilátero, com [folga] para fora. */
    fun contem(
        q: FloatArray,
        x: Float,
        y: Float,
        folga: Float = 0f,
    ): Boolean {
        val cx = (q[0] + q[2] + q[4] + q[6]) / 4
        val cy = (q[1] + q[3] + q[5] + q[7]) / 4
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            val dx = q[2 * j] - q[2 * i]
            val dy = q[2 * j + 1] - q[2 * i + 1]
            val c = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            val v = ((x - q[2 * i]) * dy - (y - q[2 * i + 1]) * dx) / c
            val centro = (cx - q[2 * i]) * dy - (cy - q[2 * i + 1]) * dx
            if ((if (centro > 0) v else -v) < -folga) return false
        }
        return true
    }

    /** Parte de [a] que está dentro de [b], de 0 a 1. */
    internal fun sobreposto(
        a: FloatArray,
        b: FloatArray,
    ): Float {
        var dentro = 0
        for (i in 0 until 12) {
            for (j in 0 until 12) {
                val u = (i + .5f) / 12
                val v = (j + .5f) / 12
                val x = (a[0] * (1 - u) + a[2] * u) * (1 - v) + (a[6] * (1 - u) + a[4] * u) * v
                val y = (a[1] * (1 - u) + a[3] * u) * (1 - v) + (a[7] * (1 - u) + a[5] * u) * v
                if (contem(b, x, y)) dentro++
            }
        }
        return dentro / 144f
    }

    /** Largura e altura da página corrigida, a partir dos cantos em pixels. Perto de A4, usa a proporção exata. */
    fun tamanho(
        p: FloatArray,
        maximo: Int,
    ): IntArray {
        var a = max(lado(p, 0, 1), lado(p, 3, 2))
        var b = max(lado(p, 0, 3), lado(p, 1, 2))
        val r = max(a, b) / max(1f, min(a, b))
        if (abs(r / A4 - 1) < .06f) {
            if (a > b) {
                b = a / A4
            } else {
                a = b / A4
            }
        }
        val e = min(1f, maximo / max(a, b))
        return intArrayOf(max(16, (a * e).roundToInt()), max(16, (b * e).roundToInt()))
    }
}
