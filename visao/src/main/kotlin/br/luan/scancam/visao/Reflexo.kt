package br.luan.scancam.visao

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Junta várias fotos da mesma folha para tirar reflexos. O brilho muda de lugar quando o celular muda de ângulo, então
 * cada ponto encoberto em uma foto costuma estar limpo em outra.
 *
 * O plano é feito em versões pequenas, já endireitadas pelos cantos: alinha as fotos pelo conteúdo, escolhe a mais
 * limpa como base e marca de qual outra vem cada região com brilho. A mistura final usa uma foto grande por vez, o que
 * permite juntar qualquer quantidade sem estourar a memória.
 */
object Reflexo {
    /** Lado maior das versões pequenas usadas em [planejar]. */
    const val LADO = 900

    /** Uma foto do plano, na ordem de mistura. */
    class Parte(
        val foto: Int,
        /** Cantos, em relação à folha desta foto, que correspondem aos da primeira foto. */
        val folha: FloatArray,
        /** Correção de brilho e cor por canal. */
        val ganho: FloatArray,
        /** Quanto desta foto entra sobre as anteriores, de 0 a 1, em uma grade [Plano.w] x [Plano.h]. */
        val peso: FloatArray,
    )

    class Plano(
        val w: Int,
        val h: Int,
        val partes: List<Parte>,
        /** Fotos que não pareciam da mesma folha ou não puderam ser alinhadas. */
        val descartadas: Int,
        /** Parte da folha que tinha reflexo na foto usada como base, de 0 a 1. */
        val corrigido: Float,
    )

    private class Alinhada(val foto: Int, val h: DoubleArray, val px: IntArray, val dentro: BooleanArray)

    /** [fotos]: a mesma folha endireitada em cada foto, todas com [w] x [h]. Nulo se não houver duas que combinem. */
    fun planejar(fotos: List<IntArray>, w: Int, h: Int): Plano? {
        if (fotos.size < 2) return null
        val base = Imagem.cinza(fotos[0])
        val alinhadas = mutableListOf(Alinhada(0, IDENTIDADE, fotos[0], BooleanArray(w * h) { true }))
        for (i in 1 until fotos.size) {
            val t = alinhar(base, Imagem.cinza(fotos[i]), w, h) ?: continue
            val dentro = BooleanArray(w * h)
            alinhadas += Alinhada(i, t, deformar(fotos[i], w, h, t, dentro), dentro)
        }
        if (alinhadas.size < 2) return null
        val ganhos = alinhadas.map { ganho(alinhadas[0].px, it) }
        val luz = alinhadas.mapIndexed { i, a -> brilho(a, ganhos[i], w, h) }
        val alvo = limpo(luz, alinhadas, w * h)
        val excesso = luz.map { l -> l.indices.sumOf { max(0, l[it] - alvo[it] - FOLGA).toDouble() } }
        val melhor = excesso.indices.minBy { excesso[it] + if (alinhadas[it].dentro.count { d -> d } < w * h * .97) 1e9 else 0.0 }
        return montar(alinhadas, ganhos, luz, alvo, melhor, w, h, fotos.size - alinhadas.size)
    }

    // ---- Alinhamento

    private val IDENTIDADE = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)

    /** Homografia que leva um ponto da [base] ao mesmo ponto de [outra], ou nulo se as duas não combinarem. */
    private fun alinhar(base: IntArray, outra: IntArray, w: Int, h: Int): DoubleArray? {
        // Primeiro na metade do tamanho, com busca larga; depois no tamanho cheio, com busca curta.
        val mw = w / 2
        val mh = h / 2
        val pequena = metade(base, w, h)
        val pequenaOutra = metade(outra, w, h)
        var t = IDENTIDADE
        for (busca in intArrayOf(14, 6)) {
            val pares = casar(pequena, pequenaOutra, mw, mh, escalar(t, .5), busca, 14) ?: return null
            t = escalar(ajustar(pares) ?: return null, 2.0)
        }
        val pares = casar(base, outra, w, h, t, 3, 18) ?: return null
        val fino = ajustar(pares) ?: return null
        // Quantos blocos concordam com o resultado: separa a mesma folha de uma folha parecida.
        val certos = pares.count { p -> aplicar(fino, p[0], p[1]).let { abs(it[0] - p[2]) < 2 && abs(it[1] - p[3]) < 2 } }
        return fino.takeIf { certos >= 8 && certos >= pares.size * .45 }
    }

    private fun metade(a: IntArray, w: Int, h: Int): IntArray {
        val mw = w / 2
        return IntArray(mw * (h / 2)) {
            val i = it / mw * 2 * w + it % mw * 2
            (a[i] + a[i + 1] + a[i + w] + a[i + w + 1]) / 4
        }
    }

    /** A mesma transformação em uma imagem [e] vezes maior. */
    private fun escalar(t: DoubleArray, e: Double) =
        doubleArrayOf(t[0], t[1], t[2] * e, t[3], t[4], t[5] * e, t[6] / e, t[7] / e, t[8])

    internal fun aplicar(t: DoubleArray, x: Double, y: Double): DoubleArray {
        val d = t[6] * x + t[7] * y + t[8]
        return doubleArrayOf((t[0] * x + t[1] * y + t[2]) / d, (t[3] * x + t[4] * y + t[5]) / d)
    }

    /**
     * Procura blocos da [base] em [outra], em volta de onde [t] diz que estão. Usa correlação normalizada, que ignora
     * diferenças de luz; blocos lisos ou encobertos por brilho não têm correlação e ficam de fora.
     */
    private fun casar(base: IntArray, outra: IntArray, w: Int, h: Int, t: DoubleArray, busca: Int, raio: Int): List<DoubleArray>? {
        val pares = mutableListOf<DoubleArray>()
        val nx = 11
        val ny = 14
        for (gy in 0 until ny) {
            for (gx in 0 until nx) {
                val cx = raio + 1 + (w - 2 * raio - 3) * gx / (nx - 1)
                val cy = raio + 1 + (h - 2 * raio - 3) * gy / (ny - 1)
                casarBloco(base, outra, w, h, t, cx, cy, busca, raio)?.let { pares += it }
            }
        }
        return pares.takeIf { it.size >= 8 }
    }

    private fun casarBloco(
        base: IntArray,
        outra: IntArray,
        w: Int,
        h: Int,
        t: DoubleArray,
        cx: Int,
        cy: Int,
        busca: Int,
        raio: Int,
    ): DoubleArray? {
        val passo = 2
        var n = 0
        var s = 0.0
        var s2 = 0.0
        for (y in -raio..raio step passo) {
            for (x in -raio..raio step passo) {
                val v = base[(cy + y) * w + cx + x]
                n++
                s += v
                s2 += v * v
            }
        }
        val variancia = s2 - s * s / n
        if (variancia < n * 36) return null
        val p = aplicar(t, cx.toDouble(), cy.toDouble())
        val ox = Math.round(p[0]).toInt()
        val oy = Math.round(p[1]).toInt()
        val lado = 2 * busca + 1
        val notas = DoubleArray(lado * lado) { -1.0 }
        var melhor = -1
        for (dy in -busca..busca) {
            for (dx in -busca..busca) {
                val x0 = ox + dx
                val y0 = oy + dy
                if (x0 < raio || y0 < raio || x0 >= w - raio || y0 >= h - raio) continue
                var u = 0.0
                var u2 = 0.0
                var c = 0.0
                for (y in -raio..raio step passo) {
                    val a = (cy + y) * w + cx
                    val b = (y0 + y) * w + x0
                    for (x in -raio..raio step passo) {
                        val v = outra[b + x]
                        u += v
                        u2 += v * v
                        c += v * base[a + x]
                    }
                }
                val vo = u2 - u * u / n
                if (vo < n * 9) continue
                val k = (dy + busca) * lado + dx + busca
                notas[k] = (c - u * s / n) / sqrt(vo * variancia)
                if (melhor < 0 || notas[k] > notas[melhor]) melhor = k
            }
        }
        if (melhor < 0 || notas[melhor] < .75) return null
        val mx = melhor % lado
        val my = melhor / lado
        // No limite da busca, o máximo verdadeiro pode estar fora.
        if (mx == 0 || my == 0 || mx == lado - 1 || my == lado - 1) return null

        fun pico(a: Double, m: Double, b: Double) = if (a < -.5 || b < -.5 || a - 2 * m + b > -1e-6) 0.0 else .5 * (a - b) / (a - 2 * m + b)
        val fx = pico(notas[melhor - 1], notas[melhor], notas[melhor + 1])
        val fy = pico(notas[melhor - lado], notas[melhor], notas[melhor + lado])
        return doubleArrayOf(cx.toDouble(), cy.toDouble(), ox + mx - busca + fx, oy + my - busca + fy)
    }

    /** Homografia por mínimos quadrados, repetindo com menos peso para os pares que destoam. */
    private fun ajustar(pares: List<DoubleArray>): DoubleArray? {
        val e = 1.0 / pares.maxOf { max(max(it[0], it[1]), max(it[2], it[3])) }
        val peso = DoubleArray(pares.size) { 1.0 }
        var t: DoubleArray? = null
        repeat(12) {
            val a = Array(8) { DoubleArray(9) }

            fun somar(l: DoubleArray, p: Double) {
                for (i in 0 until 8) for (j in 0 until 9) a[i][j] += p * l[i] * l[j]
            }
            pares.forEachIndexed { k, p ->
                val x = p[0] * e
                val y = p[1] * e
                val u = p[2] * e
                val v = p[3] * e
                somar(doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u), peso[k])
                somar(doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v), peso[k])
            }
            val r = resolver(a) ?: return null
            val n = escalar(r + 1.0, 1 / e)
            t = n
            val erros = pares.map { p -> aplicar(n, p[0], p[1]).let { max(abs(it[0] - p[2]), abs(it[1] - p[3])) } }
            val tipico = max(.3, erros.sorted()[erros.size / 2])
            for (k in peso.indices) peso[k] = 1 / (1 + (erros[k] / (1.5 * tipico)).let { it * it * it * it })
        }
        return t
    }

    private fun resolver(a: Array<DoubleArray>): DoubleArray? {
        val n = a.size
        for (i in 0 until n) {
            val p = (i until n).maxBy { abs(a[it][i]) }
            if (abs(a[p][i]) < 1e-12) return null
            val t = a[i]
            a[i] = a[p]
            a[p] = t
            for (j in 0 until n) {
                if (j == i) continue
                val f = a[j][i] / a[i][i]
                for (k in i..n) a[j][k] -= f * a[i][k]
            }
        }
        return DoubleArray(n) { a[it][n] / a[it][it] }
    }

    private fun deformar(px: IntArray, w: Int, h: Int, t: DoubleArray, dentro: BooleanArray): IntArray {
        val s = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val p = aplicar(t, x.toDouble(), y.toDouble())
                val x0 = Math.floor(p[0]).toInt()
                val y0 = Math.floor(p[1]).toInt()
                val o = y * w + x
                dentro[o] = x0 >= 0 && y0 >= 0 && x0 < w - 1 && y0 < h - 1
                val cx = x0.coerceIn(0, w - 2)
                val cy = y0.coerceIn(0, h - 2)
                val fx = (p[0] - cx).coerceIn(0.0, 1.0)
                val fy = (p[1] - cy).coerceIn(0.0, 1.0)
                val i = cy * w + cx
                var c = 0xff shl 24
                for (d in intArrayOf(16, 8, 0)) {
                    fun v(k: Int) = (px[k] shr d and 255).toDouble()
                    val m = (v(i) * (1 - fx) + v(i + 1) * fx) * (1 - fy) + (v(i + w) * (1 - fx) + v(i + w + 1) * fx) * fy
                    c = c or (Math.round(m).toInt().coerceIn(0, 255) shl d)
                }
                s[o] = c
            }
        }
        return s
    }

    // ---- Brilho

    /** Diferença de luz entre fotos que ainda não conta como reflexo. */
    private const val FOLGA = 6

    /** Quanto multiplicar cada canal para igualar à primeira foto: a mediana, que o reflexo não desloca. */
    private fun ganho(base: IntArray, a: Alinhada): FloatArray {
        if (a.px === base) return floatArrayOf(1f, 1f, 1f)
        return FloatArray(3) { k ->
            val d = 16 - 8 * k
            val r =
                (base.indices step 7).mapNotNull {
                    val u = base[it] shr d and 255
                    val v = a.px[it] shr d and 255
                    if (a.dentro[it] && u in 40..245 && v in 40..245) u / v.toFloat() else null
                }
            if (r.size < 200) 1f else r.sorted()[r.size / 2].coerceIn(.6f, 1.6f)
        }
    }

    private fun brilho(a: Alinhada, g: FloatArray, w: Int, h: Int): IntArray {
        val l =
            IntArray(a.px.size) {
                val c = a.px[it]
                ((77 * (c shr 16 and 255) * g[0] + 150 * (c shr 8 and 255) * g[1] + 29 * (c and 255) * g[2]) / 256).toInt()
            }
        return Imagem.borrar(l, w, h, 3)
    }

    /** Brilho esperado sem reflexo. Com muitas fotos, ignora também a mais escura, que pode ter a sombra da mão. */
    private fun limpo(luz: List<IntArray>, fotos: List<Alinhada>, n: Int): IntArray {
        val v = IntArray(luz.size)
        return IntArray(n) { i ->
            var q = 0
            for (k in luz.indices) if (fotos[k].dentro[i]) v[q++] = luz[k][i]
            v.sort(0, q)
            v[(q - 1) / 3]
        }
    }

    private fun montar(
        fotos: List<Alinhada>,
        ganhos: List<FloatArray>,
        luz: List<IntArray>,
        alvo: IntArray,
        melhor: Int,
        w: Int,
        h: Int,
        descartadas: Int,
    ): Plano {
        val n = w * h
        // De onde vem cada ponto com reflexo: a foto mais perto do brilho esperado ali.
        val falta = FloatArray(n) { ((luz[melhor][it] - alvo[it] - FOLGA) / 10f).coerceIn(0f, 1f) }
        val area = dilatar(falta, w, h, 8)
        val corrigido = falta.count { it > .5f } / n.toFloat()
        val origem =
            IntArray(n) { i ->
                if (area[i] <= 0f) return@IntArray melhor
                fotos.indices.filter { it != melhor && fotos[it].dentro[i] }.minByOrNull { abs(luz[it][i] - alvo[i]) } ?: melhor
            }
        val partes = mutableListOf<Parte>()
        val soma = FloatArray(n) { 1f }

        fun parte(k: Int, peso: FloatArray) =
            Parte(fotos[k].foto, folha(fotos[k].h, w, h), FloatArray(3) { ganhos[k][it] / ganhos[melhor][it] }, peso)
        partes += parte(melhor, FloatArray(n) { 1f })
        val cobertura = suavizar(area, w, h, 6)
        val pesos =
            fotos.indices.filter { it != melhor }.map { k ->
                k to suavizar(FloatArray(n) { if (origem[it] == k) 1f else 0f }, w, h, 6)
            }
        for (i in 0 until n) soma[i] = 1 - cobertura[i]
        val total = FloatArray(n) { i -> pesos.sumOf { it.second[i].toDouble() }.toFloat() }
        for ((k, p) in pesos) {
            if (p.none { it > .01f }) continue
            // Peso sobre o que já foi misturado, para o resultado final somar 1 em cada ponto.
            val sobre =
                FloatArray(n) { i ->
                    val meu = if (total[i] < 1e-3f) 0f else cobertura[i] * p[i] / total[i]
                    soma[i] += meu
                    if (soma[i] < 1e-3f) 0f else meu / soma[i]
                }
            partes += parte(k, sobre)
        }
        return Plano(w, h, partes, descartadas, corrigido)
    }

    /** Os cantos da folha da primeira foto, vistos na folha endireitada desta, de 0 a 1. */
    private fun folha(t: DoubleArray, w: Int, h: Int): FloatArray {
        val r = FloatArray(8)
        val cantos = Geometria.INTEIRA
        for (i in 0 until 4) {
            val p = aplicar(t, cantos[2 * i] * w - .5, cantos[2 * i + 1] * h - .5)
            r[2 * i] = ((p[0] + .5) / w).toFloat()
            r[2 * i + 1] = ((p[1] + .5) / h).toFloat()
        }
        return r
    }

    private fun dilatar(a: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val t = FloatArray(a.size)
        val s = FloatArray(a.size)
        for (y in 0 until h) for (x in 0 until w) for (k in max(0, x - r)..min(w - 1, x + r)) t[y * w + x] = max(t[y * w + x], a[y * w + k])
        for (y in 0 until h) for (x in 0 until w) for (k in max(0, y - r)..min(h - 1, y + r)) s[y * w + x] = max(s[y * w + x], t[k * w + x])
        return s
    }

    private fun suavizar(a: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val b = Imagem.borrar(IntArray(a.size) { (a[it] * 1000).toInt() }, w, h, r)
        return FloatArray(a.size) { b[it] / 1000f }
    }

    // ---- Mistura

    /**
     * Põe [linhas] linhas da foto grande de [parte], a partir de [y0], sobre [destino]. As duas têm largura [w]; a página
     * inteira tem [h] linhas. [margem] é a folga em volta da folha, em relação ao tamanho dela.
     */
    fun misturar(destino: IntArray, fonte: IntArray, w: Int, h: Int, y0: Int, linhas: Int, plano: Plano, parte: Parte, margem: Float = 0f) {
        val total = 1 + 2 * margem
        for (y in 0 until linhas) {
            val v = (((y0 + y + .5f) / h * total - margem) * plano.h - .5f).coerceIn(0f, plano.h - 1.001f)
            val j = v.toInt()
            val fy = v - j
            for (x in 0 until w) {
                val u = (((x + .5f) / w * total - margem) * plano.w - .5f).coerceIn(0f, plano.w - 1.001f)
                val i = u.toInt()
                val fx = u - i
                val o = j * plano.w + i
                val p = parte.peso
                val a = (p[o] * (1 - fx) + p[o + 1] * fx) * (1 - fy) + (p[o + plano.w] * (1 - fx) + p[o + plano.w + 1] * fx) * fy
                if (a < .004f) continue
                val k = y * w + x
                val f = fonte[k]
                if (f ushr 24 == 0) continue // fora da foto
                val d = destino[k]
                var c = 0xff shl 24
                for (n in 0 until 3) {
                    val s = 16 - 8 * n
                    val m = (d shr s and 255) * (1 - a) + min(255f, (f shr s and 255) * parte.ganho[n]) * a
                    c = c or ((m + .5f).toInt() shl s)
                }
                destino[k] = c
            }
        }
    }
}
