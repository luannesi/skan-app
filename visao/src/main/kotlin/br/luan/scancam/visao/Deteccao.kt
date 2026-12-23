package br.luan.scancam.visao

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Acha uma folha na foto: retas mais fortes (transformada de Hough), melhor combinação de quatro e ajuste fino. */
object Deteccao {
    private const val ANGULOS = 180
    private const val MAX_RETAS = 28
    private const val NOTA_MINIMA = .42f
    private val COS = FloatArray(ANGULOS) { cos(Math.toRadians(it.toDouble())).toFloat() }
    private val SEN = FloatArray(ANGULOS) { sin(Math.toRadians(it.toDouble())).toFloat() }

    private class Retas(
        val angulo: IntArray,
        val raio: IntArray,
        val n: Int,
    )

    /** O quadrilátero do documento, de 0 a 1, ou nulo. [cinza]: imagem com lado maior perto de 320. */
    fun detectar(
        cinza: IntArray,
        w: Int,
        h: Int,
    ): FloatArray? {
        val g = Imagem.sobel(Imagem.borrar(Imagem.borrar(cinza, w, h, 2), w, h, 1), w, h)
        var soma = 0.0
        for (y in 1 until h - 1) for (x in 1 until w - 1) soma += g.modulo[y * w + x]
        val limiar = max(3.5, min(8.0, soma / (w * h) * 1.1)).toFloat()
        val q = melhorCombinacao(retas(g, w, h, limiar), g, w, h, limiar) ?: return null
        val fino = refinar(q, g, w, h)
        Geometria.ordenar(fino)
        return Geometria.paraFracoes(fino, w, h)
    }

    /** Para a foto final: acha a página na versão pequena (mais estável) e ajusta os lados na maior (mais precisa). */
    fun detectarFino(
        pequena: IntArray,
        w: Int,
        h: Int,
        grande: IntArray,
        gw: Int,
        gh: Int,
    ): FloatArray? {
        val q = detectar(pequena, w, h) ?: return detectar(grande, gw, gh)
        val g = Imagem.sobel(Imagem.borrar(grande, gw, gh, 1), gw, gh)
        val p = refinar(Geometria.paraPixels(q, gw, gh), g, gw, gh)
        Geometria.ordenar(p)
        return Geometria.paraFracoes(p, gw, gh)
    }

    private fun retas(
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
        limiar: Float,
    ): Retas {
        val diagonal = ceil(hypot(w.toDouble(), h.toDouble())).toInt() + 2
        val nr = 2 * diagonal
        val votos = FloatArray(ANGULOS * nr)
        val mag = g.modulo
        for (y in 2 until h - 2) {
            for (x in 2 until w - 2) {
                val i = y * w + x
                val m = mag[i]
                if (m < limiar) continue
                val p = if (abs(g.x[i]) > abs(g.y[i])) 1 else w
                if (m < mag[i - p] || m < mag[i + p]) continue
                val t0 = Math.round(Math.toDegrees(atan2(g.y[i].toDouble(), g.x[i].toDouble()))).toInt()
                val peso = min(m, 16f) / 32f + .5f
                for (d in -3..3) {
                    val t = ((t0 + d) % ANGULOS + ANGULOS) % ANGULOS
                    votos[t * nr + Math.round(x * COS[t] + y * SEN[t]) + diagonal] += peso
                }
            }
        }
        val angulo = IntArray(MAX_RETAS)
        val raio = IntArray(MAX_RETAS)
        var n = 0
        var primeiro = 0f
        while (n < MAX_RETAS) {
            var im = 0
            for (i in 1 until votos.size) if (votos[i] > votos[im]) im = i
            if (n == 0) primeiro = votos[im]
            if (votos[im] < max(min(w, h) * .08f, primeiro * .12f)) break
            val t = im / nr
            val r = im % nr
            angulo[n] = t
            raio[n] = r - diagonal
            n++
            // Apaga a vizinhança, para a mesma borda não contar duas vezes.
            for (d in -5..5) {
                for (k in -5..5) {
                    var tt = t + d
                    var rr = r + k
                    if (tt < 0 || tt >= ANGULOS) {
                        tt = (tt + ANGULOS) % ANGULOS
                        rr = nr - r + k
                    }
                    if (rr in 0 until nr) votos[tt * nr + rr] = 0f
                }
            }
        }
        return Retas(angulo, raio, n)
    }

    private fun difAng(
        a: Int,
        b: Int,
    ): Int {
        val d = abs(a - b) % ANGULOS
        return if (d > 90) ANGULOS - d else d
    }

    /** Grava em p[k], p[k+1] o encontro das retas [i] e [j]; falso se forem quase paralelas. */
    private fun cruzar(
        l: Retas,
        i: Int,
        j: Int,
        p: FloatArray,
        k: Int,
    ): Boolean {
        val t1 = l.angulo[i]
        val t2 = l.angulo[j]
        val r1 = l.raio[i]
        val r2 = l.raio[j]
        val det = COS[t1] * SEN[t2] - COS[t2] * SEN[t1]
        if (abs(det) < .3f) return false
        p[k] = (r1 * SEN[t2] - r2 * SEN[t1]) / det
        p[k + 1] = (COS[t1] * r2 - COS[t2] * r1) / det
        return true
    }

    private fun melhorCombinacao(
        l: Retas,
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
        limiar: Float,
    ): FloatArray? {
        var melhor = 0f
        var q: FloatArray? = null
        val p = FloatArray(8)
        val mx = w * .02f
        val my = h * .02f
        val t = l.angulo
        for (a in 0 until l.n) {
            for (b in a + 1 until l.n) {
                if (difAng(t[a], t[b]) > 35) continue
                for (c in 0 until l.n) {
                    if (c == a || c == b || difAng(t[a], t[c]) < 50) continue
                    for (d in c + 1 until l.n) {
                        if (d == a || d == b || difAng(t[c], t[d]) > 35 || difAng(t[b], t[d]) < 50) continue
                        if (!cruzar(l, a, c, p, 0) || !cruzar(l, a, d, p, 2) || !cruzar(l, b, d, p, 4) || !cruzar(l, b, c, p, 6)) continue
                        var dentro = true
                        for (k in 0 until 8 step 2) {
                            if (p[k] < -mx || p[k] > w + mx || p[k + 1] < -my || p[k + 1] > h + my) dentro = false
                        }
                        if (!dentro || !Geometria.convexo(p)) continue
                        val area = Geometria.area(p) / (w * h.toFloat())
                        if (area < .10f || !Geometria.proporcional(p)) continue
                        val nota = nota(p, g, w, h, limiar) * (.7f + .3f * sqrt(min(1f, area).toDouble()).toFloat())
                        if (nota > melhor) {
                            melhor = nota
                            q = p.clone()
                        }
                    }
                }
            }
        }
        return q.takeIf { melhor >= NOTA_MINIMA }
    }

    /** Quanto dos quatro lados é sustentado por bordas reais, com o mesmo sentido de contraste. */
    internal fun nota(
        p: FloatArray,
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
        limiar: Float,
    ): Float {
        val cx = (p[0] + p[2] + p[4] + p[6]) / 4
        val cy = (p[1] + p[3] + p[5] + p[7]) / 4
        var menor = 1f
        var total = 0f
        var alem = 0f
        var sentido = 0f
        val r = FloatArray(2)
        for (i in 0 until 4) {
            val j = (i + 1) % 4

            fun apoio(
                de: Float,
                ate: Float,
                n: Int,
            ) = apoio(p[2 * i], p[2 * i + 1], p[2 * j], p[2 * j + 1], de, ate, n, cx, cy, g, w, h, limiar, r)
            apoio(.04f, .96f, 36)
            if (r[0] < .4f) return 0f
            menor = min(menor, r[0])
            total += r[0] / 4
            sentido += r[1] / 4
            // Uma borda que continua além do canto não é lado de folha.
            apoio(-.14f, -.04f, 6)
            alem += r[0] / 8
            apoio(1.04f, 1.14f, 6)
            alem += r[0] / 8
        }
        return (.45f * menor + .55f * total) * (.6f + .4f * abs(sentido)) * (1 - .3f * alem)
    }

    private fun apoio(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        t0: Float,
        t1: Float,
        n: Int,
        cx: Float,
        cy: Float,
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
        limiar: Float,
        r: FloatArray,
    ) {
        val dx = bx - ax
        val dy = by - ay
        val c = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        var nx = -dy / c
        var ny = dx / c
        if ((cx - ax) * nx + (cy - ay) * ny < 0) {
            nx = -nx
            ny = -ny
        }
        var certos = 0
        var validos = 0
        var sentido = 0f
        for (k in 0 until n) {
            val t = t0 + (t1 - t0) * (k + .5f) / n
            val x = ax + dx * t
            val y = ay + dy * t
            var m = 0f
            var s = 0f
            var fora = true
            for (o in -2..2) {
                val xi = Math.round(x + nx * o)
                val yi = Math.round(y + ny * o)
                if (xi < 1 || yi < 1 || xi >= w - 1 || yi >= h - 1) continue
                fora = false
                val i = yi * w + xi
                val pr = g.x[i] * nx + g.y[i] * ny
                if (g.modulo[i] >= limiar && abs(pr) > .85f * g.modulo[i] && g.modulo[i] > m) {
                    m = g.modulo[i]
                    s = if (pr > 0) 1f else -1f
                }
            }
            if (fora) continue
            validos++
            if (m > 0) {
                certos++
                sentido += s
            }
        }
        r[0] = certos / n.toFloat()
        r[1] = if (validos == 0) 0f else sentido / n
    }

    /** Ajusta cada lado aos máximos do gradiente (mínimos quadrados com descarte) e recalcula os cantos. */
    internal fun refinar(
        p: FloatArray,
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
    ): FloatArray {
        val l = Array(4) { lado(p, it, g, w, h) }
        val q = FloatArray(8)
        for (i in 0 until 4) {
            val a = l[(i + 3) % 4]
            val b = l[i]
            val det = a[0] * b[1] - b[0] * a[1]
            if (abs(det) < 1e-6) return p
            q[2 * i] = ((a[1] * b[2] - b[1] * a[2]) / det).toFloat()
            q[2 * i + 1] = ((b[0] * a[2] - a[0] * b[2]) / det).toFloat()
            val desvio = hypot((q[2 * i] - p[2 * i]).toDouble(), (q[2 * i + 1] - p[2 * i + 1]).toDouble())
            if (desvio > max(w, h) * .04) return p
        }
        return if (Geometria.convexo(q)) q else p
    }

    /** Reta ajustada ao lado [i], na forma ax + by + c = 0. */
    private fun lado(
        p: FloatArray,
        i: Int,
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
    ): DoubleArray {
        val j = (i + 1) % 4
        val ax = p[2 * i]
        val ay = p[2 * i + 1]
        val dx = p[2 * j] - ax
        val dy = p[2 * j + 1] - ay
        val c = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val ux = dx / c
        val uy = dy / c
        val nx = -uy
        val ny = ux
        val total = 60
        val s = FloatArray(total)
        val o = FloatArray(total)
        var n = 0
        for (k in 0 until total) {
            val t = (.05f + .9f * (k + .5f) / total) * c
            val x = ax + ux * t
            val y = ay + uy * t
            var m = 0f
            var im = 9
            for (e in -4..4) {
                val v = projetado(x + nx * e, y + ny * e, nx, ny, g, w, h)
                if (v > m) {
                    m = v
                    im = e
                }
            }
            if (im == 9 || abs(im) == 4 || m < 4) continue
            val a = projetado(x + nx * (im - 1), y + ny * (im - 1), nx, ny, g, w, h)
            val b = projetado(x + nx * (im + 1), y + ny * (im + 1), nx, ny, g, w, h)
            val den = a - 2 * m + b
            s[n] = t
            o[n] = im + (if (den < -1e-3f) .5f * (a - b) / den else 0f)
            n++
        }
        var inicio = 0.0
        var inclinacao = 0.0
        val fora = BooleanArray(total)
        if (n >= 12) {
            for (volta in 0 until 4) {
                var q = 0.0
                var sx = 0.0
                var sy = 0.0
                var sxx = 0.0
                var sxy = 0.0
                for (k in 0 until n) {
                    if (fora[k]) continue
                    q++
                    sx += s[k]
                    sy += o[k]
                    sxx += s[k] * s[k]
                    sxy += s[k] * o[k]
                }
                val det = q * sxx - sx * sx
                if (q < 10 || abs(det) < 1e-6) break
                inclinacao = (q * sxy - sx * sy) / det
                inicio = (sy - inclinacao * sx) / q
                val limite =
                    if (volta == 0) {
                        2.0
                    } else if (volta == 1) {
                        1.2
                    } else {
                        .8
                    }
                for (k in 0 until n) fora[k] = abs(o[k] - inicio - inclinacao * s[k]) > limite
            }
        }
        val x1 = ax + nx * inicio
        val y1 = ay + ny * inicio
        val x2 = ax + ux * c + nx * (inicio + inclinacao * c)
        val y2 = ay + uy * c + ny * (inicio + inclinacao * c)
        return doubleArrayOf(y1 - y2, x2 - x1, x1 * y2 - x2 * y1)
    }

    /** Gradiente interpolado no ponto, na direção (nx, ny). */
    private fun projetado(
        x: Float,
        y: Float,
        nx: Float,
        ny: Float,
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
    ): Float {
        val x0 = floor(x.toDouble()).toInt()
        val y0 = floor(y.toDouble()).toInt()
        if (x0 < 0 || y0 < 0 || x0 >= w - 1 || y0 >= h - 1) return 0f
        val fx = x - x0
        val fy = y - y0
        val i = y0 * w + x0

        fun interpolar(v: FloatArray) = (v[i] * (1 - fx) + v[i + 1] * fx) * (1 - fy) + (v[i + w] * (1 - fx) + v[i + w + 1] * fx) * fy
        return abs(interpolar(g.x) * nx + interpolar(g.y) * ny)
    }
}
