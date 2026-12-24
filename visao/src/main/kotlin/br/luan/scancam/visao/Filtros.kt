package br.luan.scancam.visao

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Clareia o papel e tira as sombras. O código de cada filtro é gravado nos documentos: não mudar. */
object Filtros {
    const val ORIGINAL = 0
    const val COR = 1
    const val CINZA = 2
    const val PB = 3

    private const val BLOCO = 10

    /** Mapa da iluminação do papel: por blocos, o tom claro local de cada canal. */
    class Luz internal constructor(
        internal val gw: Int,
        internal val gh: Int,
        internal val c: Array<FloatArray>,
    )

    /** Verdadeiro se a imagem parece fotografia, e não papel com texto: pouca área clara e sem cor. */
    fun pareceFoto(px: IntArray): Boolean {
        val hist = IntArray(256)
        for (c in px) hist[max(c shr 16 and 255, max(c shr 8 and 255, c and 255))]++
        val claro = tomClaro(hist, px.size / 10)
        var papel = 0
        for (c in px) {
            val r = c shr 16 and 255
            val g = c shr 8 and 255
            val b = c and 255
            val a = max(r, max(g, b))
            if (a > claro * .62f && a - min(r, min(g, b)) < a * .28f) papel++
        }
        return papel < px.size * .5f
    }

    /** Tom a partir do qual, contando do mais claro, há pelo menos [alvo] pontos. */
    private fun tomClaro(
        hist: IntArray,
        alvo: Int,
    ): Int {
        var s = 0
        var v = 255
        while (v > 0) {
            s += hist[v]
            if (s >= alvo) break
            v--
        }
        return v
    }

    /** Estima a luz a partir de uma versão reduzida da página (lado maior perto de 800 px). */
    fun luz(
        px: IntArray,
        w: Int,
        h: Int,
    ): Luz {
        val gw = max(2, (w + BLOCO - 1) / BLOCO)
        val gh = max(2, (h + BLOCO - 1) / BLOCO)
        val l = Luz(gw, gh, Array(3) { k -> tonsPorBloco(px, w, h, gw, gh, 16 - 8 * k) })
        completar(l, blocosDePapel(l))
        for (k in 0 until 3) {
            val m = media(media(l.c[k], gw, gh, 2), gw, gh, 2)
            for (i in m.indices) m[i] = max(m[i], 30f)
            l.c[k] = m
        }
        return l
    }

    private fun tonsPorBloco(
        px: IntArray,
        w: Int,
        h: Int,
        gw: Int,
        gh: Int,
        desloca: Int,
    ): FloatArray {
        val m = FloatArray(gw * gh)
        val hist = IntArray(256)
        for (gy in 0 until gh) {
            for (gx in 0 until gw) {
                hist.fill(0)
                var q = 0
                for (y in min(gy * BLOCO, h - 1) until min(h, gy * BLOCO + BLOCO)) {
                    for (x in min(gx * BLOCO, w - 1) until min(w, gx * BLOCO + BLOCO)) {
                        hist[px[y * w + x] shr desloca and 255]++
                        q++
                    }
                }
                m[gy * gw + gx] = tomClaro(hist, max(1, q * 15 / 100)).toFloat()
            }
        }
        return extremo(extremo(m, gw, gh, 2, true), gw, gh, 2, false)
    }

    /**
     * Só o papel informa a luz: ignora blocos bem mais escuros que a vizinhança (fotos, tarjas) e os de cor diferente
     * da do papel (figuras, áreas coloridas). Nulo quando quase não há papel.
     */
    private fun blocosDePapel(l: Luz): BooleanArray? {
        val n = l.gw * l.gh
        val y = FloatArray(n) { .3f * l.c[0][it] + .59f * l.c[1][it] + .11f * l.c[2][it] }
        val vizinhos = extremo(y, l.gw, l.gh, 10, true)
        val claro = y.sortedArray()[n * 9 / 10]
        val ok = BooleanArray(n) { y[it] > .56f * vizinhos[it] && y[it] > .3f * claro }
        var papel = ok.count { it }

        fun vermelho(i: Int) = l.c[0][i] / max(1f, y[i])

        fun azul(i: Int) = l.c[2][i] / max(1f, y[i])
        if (papel > 0) {
            val blocos = (0 until n).filter { ok[it] }
            val mr = blocos.map(::vermelho).sorted()[papel / 2]
            val mb = blocos.map(::azul).sorted()[papel / 2]
            for (i in blocos) {
                if (abs(vermelho(i) - mr) + abs(azul(i) - mb) > .35f) {
                    ok[i] = false
                    papel--
                }
            }
        }
        val semBeira = ok.clone()
        for (gy in 0 until l.gh) {
            for (gx in 0 until l.gw) {
                if (!ok[gy * l.gw + gx]) vizinhanca(l, gx, gy) { semBeira[it] = false }
            }
        }
        if (papel < n / 10) {
            for (k in 0 until 3) l.c[k].fill(claro)
            return null
        }
        return if (semBeira.count { it } > n / 10) semBeira else ok
    }

    private inline fun vizinhanca(
        l: Luz,
        gx: Int,
        gy: Int,
        acao: (Int) -> Unit,
    ) {
        for (j in max(0, gy - 1)..min(l.gh - 1, gy + 1)) {
            for (i in max(0, gx - 1)..min(l.gw - 1, gx + 1)) acao(j * l.gw + i)
        }
    }

    /** Preenche os blocos sem papel com a média dos vizinhos, de fora para dentro. */
    private fun completar(
        l: Luz,
        inicio: BooleanArray?,
    ) {
        var ok = inicio ?: return
        var falta = true
        while (falta) {
            falta = false
            val proximo = ok.clone()
            for (gy in 0 until l.gh) {
                for (gx in 0 until l.gw) {
                    val o = gy * l.gw + gx
                    if (ok[o]) continue
                    val q = FloatArray(3)
                    var c = 0
                    vizinhanca(l, gx, gy) { v ->
                        if (ok[v]) {
                            c++
                            for (k in 0 until 3) q[k] += l.c[k][v]
                        }
                    }
                    if (c == 0) {
                        falta = true
                    } else {
                        proximo[o] = true
                        for (k in 0 until 3) l.c[k][o] = q[k] / c
                    }
                }
            }
            ok = proximo
        }
    }

    /** Maior ou menor valor em uma janela quadrada. */
    private fun extremo(
        a: FloatArray,
        w: Int,
        h: Int,
        r: Int,
        maior: Boolean,
    ): FloatArray {
        fun escolher(
            u: Float,
            v: Float,
        ) = if (maior) max(u, v) else min(u, v)
        val t = FloatArray(a.size)
        val s = FloatArray(a.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var v = a[y * w + x]
                for (k in max(0, x - r)..min(w - 1, x + r)) v = escolher(v, a[y * w + k])
                t[y * w + x] = v
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var v = t[y * w + x]
                for (k in max(0, y - r)..min(h - 1, y + r)) v = escolher(v, t[k * w + x])
                s[y * w + x] = v
            }
        }
        return s
    }

    private fun media(
        a: FloatArray,
        w: Int,
        h: Int,
        r: Int,
    ): FloatArray {
        val s = FloatArray(a.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var q = 0f
                var n = 0
                for (j in max(0, y - r)..min(h - 1, y + r)) {
                    for (i in max(0, x - r)..min(w - 1, x + r)) {
                        q += a[j * w + i]
                        n++
                    }
                }
                s[y * w + x] = q / n
            }
        }
        return s
    }

    private val CURVA_COR = curva(.12f, .92f)
    private val CURVA_CINZA = curva(.15f, .90f)
    private val CURVA_PB = curva(.56f, .76f)

    /** Curva suave de 0 a 1023 (tom em relação ao papel) para 0 a 255. */
    private fun curva(
        a: Float,
        b: Float,
    ) = IntArray(1024) {
        var v = max(0f, min(1f, (it / 1023f - a) / (b - a)))
        if (b - a < .5f) v = v * v * (3 - 2 * v)
        (255 * v).roundToInt()
    }

    /** Aplica o filtro a [linhas] linhas, a partir de [y0], de uma página [w] x [h]. Altera [px] no lugar. */
    fun aplicar(
        px: IntArray,
        w: Int,
        h: Int,
        y0: Int,
        linhas: Int,
        l: Luz,
        filtro: Int,
    ) {
        if (filtro == ORIGINAL) return
        val ganho = Array(3) { FloatArray(w) }
        for (y in 0 until linhas) {
            val gy = max(0f, min(l.gh - 1.001f, (y0 + y + .5f) * l.gh / h - .5f))
            val j = gy.toInt()
            val fy = gy - j
            for (k in 0 until 3) {
                val c = l.c[k]
                for (x in 0 until w) {
                    val gx = max(0f, min(l.gw - 1.001f, (x + .5f) * l.gw / w - .5f))
                    val i = gx.toInt()
                    val fx = gx - i
                    val b = j * l.gw + i
                    ganho[k][x] =
                        1000f / ((c[b] * (1 - fx) + c[b + 1] * fx) * (1 - fy) + (c[b + l.gw] * (1 - fx) + c[b + l.gw + 1] * fx) * fy)
                }
            }
            for (x in 0 until w) {
                val o = y * w + x
                val c = px[o]
                val r = min(1023, ((c shr 16 and 255) * ganho[0][x]).toInt())
                val g = min(1023, ((c shr 8 and 255) * ganho[1][x]).toInt())
                val b = min(1023, ((c and 255) * ganho[2][x]).toInt())
                px[o] =
                    if (filtro == COR) {
                        OPACO or (CURVA_COR[r] shl 16) or (CURVA_COR[g] shl 8) or CURVA_COR[b]
                    } else {
                        val v = (if (filtro == PB) CURVA_PB else CURVA_CINZA)[(77 * r + 150 * g + 29 * b) shr 8]
                        OPACO or (v shl 16) or (v shl 8) or v
                    }
            }
        }
    }

    private const val OPACO = 0xff shl 24
}
