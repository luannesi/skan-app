package br.luan.scancam.visao

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Operações básicas sobre imagens em linhas (índice = y * largura + x). */
object Imagem {
    /** Sobel em x, em y e o módulo. */
    internal class Gradiente(
        val x: FloatArray,
        val y: FloatArray,
        val modulo: FloatArray,
    )

    fun cinza(px: IntArray): IntArray =
        IntArray(px.size) { i ->
            val c = px[i]
            (77 * (c shr 16 and 255) + 150 * (c shr 8 and 255) + 29 * (c and 255)) shr 8
        }

    private fun lim(
        v: Int,
        n: Int,
    ) = if (v < 0) {
        0
    } else if (v >= n) {
        n - 1
    } else {
        v
    }

    /** Média em janela quadrada de raio [r]. */
    internal fun borrar(
        a: IntArray,
        w: Int,
        h: Int,
        r: Int,
    ): IntArray {
        val t = IntArray(a.size)
        val s = IntArray(a.size)
        val d = 2 * r + 1
        for (y in 0 until h) {
            var q = 0
            val b = y * w
            for (k in -r..r) q += a[b + lim(k, w)]
            for (x in 0 until w) {
                t[b + x] = q
                q += a[b + lim(x + r + 1, w)] - a[b + lim(x - r, w)]
            }
        }
        for (x in 0 until w) {
            var q = 0
            for (k in -r..r) q += t[lim(k, h) * w + x]
            for (y in 0 until h) {
                s[y * w + x] = (q + d * d / 2) / (d * d)
                q += t[lim(y + r + 1, h) * w + x] - t[lim(y - r, h) * w + x]
            }
        }
        return s
    }

    internal fun sobel(
        g: IntArray,
        w: Int,
        h: Int,
    ): Gradiente {
        val r = Gradiente(FloatArray(w * h), FloatArray(w * h), FloatArray(w * h))
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val a = sobelX(g, i, w)
                val b = sobelY(g, i, w)
                r.x[i] = a
                r.y[i] = b
                r.modulo[i] = sqrt((a * a + b * b).toDouble()).toFloat()
            }
        }
        return r
    }

    private fun sobelX(
        g: IntArray,
        i: Int,
        w: Int,
    ) = (g[i - w + 1] + 2 * g[i + 1] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - 1] - g[i + w - 1]) / 4f

    private fun sobelY(
        g: IntArray,
        i: Int,
        w: Int,
    ) = (g[i + w - 1] + 2 * g[i + w] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - w] - g[i - w + 1]) / 4f

    /** Gradiente do canal de cor com mais contraste em cada ponto. */
    internal fun gradienteDeCor(
        px: IntArray,
        w: Int,
        h: Int,
        r: Int,
    ): Gradiente {
        val s = Gradiente(FloatArray(w * h), FloatArray(w * h), FloatArray(w * h))
        for (k in 0 until 3) {
            val canal = IntArray(px.size) { px[it] shr (16 - 8 * k) and 255 }
            val g = sobel(borrar(borrar(canal, w, h, r), w, h, 1), w, h)
            for (i in g.modulo.indices) {
                if (g.modulo[i] > s.modulo[i]) {
                    s.x[i] = g.x[i]
                    s.y[i] = g.y[i]
                    s.modulo[i] = g.modulo[i]
                }
            }
        }
        return s
    }

    /** Dilata ou contrai uma máscara. */
    internal fun morfologia(
        m: BooleanArray,
        w: Int,
        h: Int,
        r: Int,
        dilata: Boolean,
    ): BooleanArray {
        val t = BooleanArray(m.size)
        val s = BooleanArray(m.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var k = max(0, x - r)
                val fim = min(w - 1, x + r)
                while (k <= fim && m[y * w + k] != dilata) k++
                t[y * w + x] = if (k <= fim) dilata else !dilata
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var k = max(0, y - r)
                val fim = min(h - 1, y + r)
                while (k <= fim && t[k * w + x] != dilata) k++
                s[y * w + x] = if (k <= fim) dilata else !dilata
            }
        }
        return s
    }

    /** Preenche os buracos: o que não se alcança a partir da borda da imagem vira parte da máscara. */
    internal fun preencher(
        m: BooleanArray,
        w: Int,
        h: Int,
    ) {
        val n = w * h
        val fora = BooleanArray(n)
        val fila = IntArray(n)
        var fim = 0

        fun visitar(i: Int) {
            if (!m[i] && !fora[i]) {
                fora[i] = true
                fila[fim++] = i
            }
        }
        for (i in 0 until n) {
            val x = i % w
            if (x == 0 || x == w - 1 || i < w || i >= n - w) visitar(i)
        }
        var a = 0
        while (a < fim) {
            val i = fila[a++]
            val x = i % w
            if (x > 0) visitar(i - 1)
            if (x < w - 1) visitar(i + 1)
            if (i >= w) visitar(i - w)
            if (i < n - w) visitar(i + w)
        }
        for (i in 0 until n) if (!fora[i]) m[i] = true
    }
}
