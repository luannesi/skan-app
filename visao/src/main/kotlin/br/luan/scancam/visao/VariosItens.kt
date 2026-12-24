package br.luan.scancam.visao

import java.util.TreeMap
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Acha todas as folhas e fotos sobre uma mesa, na mesma foto. */
object VariosItens {
    /**
     * [px]: imagem colorida com lado maior perto de 480. Modela a cor da mesa (com variação suave de luz), separa o
     * que difere dela e ajusta um quadrilátero a cada item. O resultado vem em ordem de leitura.
     */
    fun detectar(
        px: IntArray,
        w: Int,
        h: Int,
    ): MutableList<FloatArray> {
        val g = Imagem.gradienteDeCor(px, w, h, 1)
        val n = w * h
        val dist = distanciaDaMesa(px, w, h)
        // Bordas só contam se forem bem mais fortes que a textura da própria mesa (veios da madeira, tecido).
        var textura = 0.0
        var nt = 0
        for (i in 0 until n) {
            if (dist[i] < .7f) {
                textura += g.modulo[i]
                nt++
            }
        }
        val forte = max(12.0, 4.5 * textura / max(1, nt)).toFloat()
        val achados = mutableListOf<FloatArray>()
        val comBordas = BooleanArray(n) { dist[it] > 1 || g.modulo[it] > forte }
        val emendada = Imagem.morfologia(Imagem.morfologia(comBordas, w, h, 2, true), w, h, 2, false)
        manchas(px, dist, emendada, 3, g, w, h, achados)
        // Segunda leitura, sem emendar vãos: separa itens próximos.
        val soCor = BooleanArray(n) { dist[it] > 1.15f }
        manchas(px, dist, soCor, 3, g, w, h, achados)
        manchas(px, dist, soCor, 5, g, w, h, achados)
        val itens = emOrdemDeLeitura(escolher(achados.sortedByDescending { Deteccao.nota(it, g, w, h, 5f) }), h * .12f)
        itens.forEach {
            Geometria.ordenar(it)
            Geometria.paraFracoes(it, w, h)
        }
        return itens
    }

    /** Reajusta os cantos numa versão maior da mesma foto. */
    fun refinar(
        itens: List<FloatArray>,
        px: IntArray,
        w: Int,
        h: Int,
    ) {
        val g = Imagem.gradienteDeCor(px, w, h, 1)
        for (q in itens) {
            val p = Deteccao.refinar(Geometria.paraPixels(q, w, h), g, w, h)
            Geometria.ordenar(p)
            Geometria.paraFracoes(p, w, h, destino = q)
        }
    }

    /** Linhas de cima para baixo; em cada uma, da esquerda para a direita. */
    private fun emOrdemDeLeitura(
        itens: List<FloatArray>,
        faixa: Float,
    ): MutableList<FloatArray> {
        val resta = itens.sortedBy { it[1] + it[3] + it[5] + it[7] }.toMutableList()
        val ordem = mutableListOf<FloatArray>()
        while (resta.isNotEmpty()) {
            val y0 = resta[0].let { (it[1] + it[3] + it[5] + it[7]) / 4 }
            val linha = resta.filter { (it[1] + it[3] + it[5] + it[7]) / 4 - y0 < faixa }
            resta.removeAll { q -> linha.any { it === q } }
            ordem += linha.sortedBy { it[0] + it[2] + it[4] + it[6] }
        }
        return ordem
    }

    private fun manchas(
        px: IntArray,
        dist: FloatArray,
        mascara: BooleanArray,
        abre: Int,
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
        saida: MutableList<FloatArray>,
    ) {
        val n = w * h
        val cheia = mascara.clone()
        Imagem.preencher(cheia, w, h)
        val m = Imagem.morfologia(Imagem.morfologia(cheia, w, h, abre, false), w, h, abre, true)
        val rotulo = IntArray(n)
        val fila = IntArray(n)
        val emendas = Emendas(g, dist, w, h, m)
        var id = 0
        for (inicio in 0 until n) {
            if (!m[inicio] || rotulo[inicio] != 0) continue
            id++
            var a = 0
            var b = 0

            fun visitar(i: Int) {
                if (m[i] && rotulo[i] == 0) {
                    rotulo[i] = id
                    fila[b++] = i
                }
            }
            visitar(inicio)
            while (a < b) {
                val i = fila[a++]
                val x = i % w
                if (x > 0) visitar(i - 1)
                if (x < w - 1) visitar(i + 1)
                if (i >= w) visitar(i - w)
                if (i < n - w) visitar(i + w)
            }
            if (b < n * .008f) continue
            // Itens encostados formam uma mancha só: corta nas emendas e ajusta cada pedaço.
            val pedacos = emendas.dividir(fila.copyOf(b), { p -> moldura(p, w) })
            if (pedacos.size > 1) {
                for (p in pedacos) pedaco(p, g, w, h)?.let { saida += it }
                continue
            }
            val q = quadrilatero(fila, b, w)
            val inteiro = if (q != null && b > .88f * Geometria.area(q)) aceitar(q, g, w, h) else null
            if (inteiro != null) saida += inteiro else separar(px, rotulo, id, fila, b, g, w, h, saida)
        }
    }

    /** Um item cortado de um bloco. Se as bordas não ajudarem no ajuste, valem os cortes, que já são bons. */
    private fun pedaco(
        pontos: IntArray,
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
    ): FloatArray? {
        if (pontos.size < w * h * .008f) return null
        val q = quadrilatero(pontos, pontos.size, w) ?: return null
        if (pontos.size < .8f * Geometria.area(q)) return null
        aceitar(q, g, w, h)?.let { return it }
        if (pontos.size < .9f * Geometria.area(q)) return null
        val fino = Deteccao.refinar(q, g, w, h)
        return listOf(fino, q).firstOrNull { Geometria.convexo(it) && Geometria.proporcional(it) }
    }

    /** O quadrilátero em volta de um bloco cheio; se ele tiver reentrâncias, o menor retângulo. */
    private fun moldura(
        pontos: IntArray,
        w: Int,
    ): FloatArray? {
        val q = quadrilatero(pontos, pontos.size, w)
        if (q != null && pontos.size > .88f * Geometria.area(q)) return q.also(Geometria::ordenar)
        return menorRetangulo(pontos, w)?.also(Geometria::ordenar)
    }

    /** Junta as leituras, da mais para a menos certa: descarta repetidos, itens dentro de outros e blocos que na verdade são vários itens. */
    private fun escolher(l: List<FloatArray>): List<FloatArray> {
        val s = Geometria::sobreposto
        val unicos = mutableListOf<FloatArray>()
        for (q in l) if (unicos.none { s(q, it) > .8f && s(it, q) > .8f }) unicos += q
        val semBlocos =
            unicos.filter { q ->
                var soma = 0f
                val dentro = mutableListOf<FloatArray>()
                for (o in unicos) {
                    if (o === q || Geometria.area(o) >= .8f * Geometria.area(q) || s(o, q) <= .85f) continue
                    if (dentro.none { s(o, it) > .15f || s(it, o) > .15f }) {
                        dentro += o
                        soma += Geometria.area(o)
                    }
                }
                dentro.size < 2 || soma < .7f * Geometria.area(q)
            }
        val r = mutableListOf<FloatArray>()
        for (q in semBlocos.sortedByDescending { Geometria.area(it) }) if (r.none { s(q, it) > .4f }) r += q
        return r
    }

    private fun aceitar(
        q0: FloatArray,
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
    ): FloatArray? {
        val q = Deteccao.refinar(Deteccao.refinar(q0, g, w, h), g, w, h)
        if (!Geometria.convexo(q) || !Geometria.proporcional(q)) return null
        return q.takeIf { Deteccao.nota(it, g, w, h, 5f) > .42f }
    }

    /** Itens encostados formam uma mancha só: procura um quadrilátero de cada vez dentro dela. */
    private fun separar(
        px: IntArray,
        rotulo: IntArray,
        id: Int,
        pontos: IntArray,
        np: Int,
        g: Imagem.Gradiente,
        w: Int,
        h: Int,
        saida: MutableList<FloatArray>,
    ) {
        var x0 = w
        var y0 = h
        var x1 = 0
        var y1 = 0
        for (k in 0 until np) {
            val x = pontos[k] % w
            val y = pontos[k] / w
            x0 = min(x0, x)
            x1 = max(x1, x)
            y0 = min(y0, y)
            y1 = max(y1, y)
        }
        x0 = max(0, x0 - 8)
        y0 = max(0, y0 - 8)
        x1 = min(w - 1, x1 + 8)
        y1 = min(h - 1, y1 + 8)
        val cw = x1 - x0 + 1
        val ch = y1 - y0 + 1
        if (cw < 24 || ch < 24) return
        val cor = IntArray(cw * ch)
        val livre = BooleanArray(cw * ch)
        var resta = np
        for (y in 0 until ch) {
            for (x in 0 until cw) {
                val i = (y + y0) * w + x + x0
                cor[y * cw + x] = px[i]
                livre[y * cw + x] = rotulo[i] == id
            }
        }
        val c = Imagem.cinza(cor)
        var volta = 0
        while (volta < 6 && resta > np * .12f) {
            volta++
            val t = Geometria.paraPixels(Deteccao.detectar(c, cw, ch) ?: return, cw, ch)
            var dentro = 0
            var bons = 0
            var soma = 0L
            var fora = 0
            for (y in 0 until ch) {
                for (x in 0 until cw) {
                    val i = y * cw + x
                    if (Geometria.contem(t, x.toFloat(), y.toFloat())) {
                        dentro++
                        if (livre[i]) bons++
                    } else if (!livre[i]) {
                        soma += c[i]
                        fora++
                    }
                }
            }
            if (dentro < w * h * .008f || bons < dentro * .7f) return
            val naFoto = FloatArray(8) { t[it] + (if (it % 2 == 0) x0 else y0) }
            aceitar(naFoto, g, w, h)?.let { saida += it }
            // Pinta o item achado com a cor da mesa, para a próxima volta achar o seguinte.
            val mesa = if (fora == 0) 128 else (soma / fora).toInt()
            for (y in 0 until ch) {
                for (x in 0 until cw) {
                    if (!Geometria.contem(t, x.toFloat(), y.toFloat(), 3f)) continue
                    val i = y * cw + x
                    c[i] = mesa
                    if (livre[i]) {
                        livre[i] = false
                        resta--
                    }
                }
            }
        }
    }

    /** Distância de cada ponto à cor esperada da mesa, em múltiplos do limiar (acima de 1 = provável item). */
    private fun distanciaDaMesa(
        px: IntArray,
        w: Int,
        h: Int,
    ): FloatArray {
        val n = w * h
        val b = max(3, min(w, h) / 40)
        val c = Array(3) { k -> Imagem.borrar(IntArray(n) { px[it] shr (16 - 8 * k) and 255 }, w, h, 1) }

        fun naBorda(
            x: Int,
            y: Int,
            m: Int,
        ) = x < m || y < m || x >= w - m || y >= h - m
        val cor = corDaBorda(c, w, h) { x, y -> naBorda(x, y, b) }
        val peso = FloatArray(n)
        for (i in 0 until n) {
            var e = 0f
            for (k in 0 until 3) e = max(e, abs(c[k][i] - cor[k]))
            peso[i] =
                if (e >= 45) {
                    0f
                } else if (naBorda(i % w, i / w, b * 2)) {
                    1f
                } else {
                    .35f
                }
        }
        val d = FloatArray(n)
        var limite = 0f
        repeat(6) {
            val modelo = ajustarMesa(c, peso, w, h)
            var soma = 0.0
            var np = 0.0
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val i = y * w + x
                    val u = x / w.toDouble() - .5
                    val v = y / h.toDouble() - .5
                    var e = 0f
                    for (k in 0 until 3) {
                        val q = modelo[k]
                        val esperado = q[0] + q[1] * u + q[2] * v + q[3] * u * u + q[4] * u * v + q[5] * v * v
                        e = max(e, abs(c[k][i] - esperado).toFloat())
                    }
                    d[i] = e
                    if (peso[i] > 0) {
                        soma += min(e, 30f)
                        np++
                    }
                }
            }
            limite = max(13.0, min(34.0, 3.2 * soma / max(1.0, np))).toFloat()
            for (i in 0 until n) peso[i] = if (d[i] < limite) 1f else 0f
        }
        for (i in 0 until n) d[i] /= limite
        return d
    }

    /** A cor mais comum na borda da foto é a da mesa. */
    private inline fun corDaBorda(
        c: Array<IntArray>,
        w: Int,
        h: Int,
        naBorda: (Int, Int) -> Boolean,
    ): FloatArray {
        val hist = IntArray(4096)
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (!naBorda(x, y)) continue
                val i = y * w + x
                hist[(c[0][i] shr 4) shl 8 or ((c[1][i] shr 4) shl 4) or (c[2][i] shr 4)]++
            }
        }
        var topo = 0
        var maior = vizinhos(hist, 0)
        for (i in 1 until 4096) {
            val v = vizinhos(hist, i)
            if (v > maior) {
                topo = i
                maior = v
            }
        }
        return floatArrayOf((topo shr 8) * 16f + 8, (topo shr 4 and 15) * 16f + 8, (topo and 15) * 16f + 8)
    }

    private fun vizinhos(
        hist: IntArray,
        i: Int,
    ): Int {
        val a = i shr 8
        val b = i shr 4 and 15
        val c = i and 15
        var s = 0
        for (x in max(0, a - 1)..min(15, a + 1)) {
            for (y in max(0, b - 1)..min(15, b + 1)) {
                for (z in max(0, c - 1)..min(15, c + 1)) s += hist[(x shl 8) or (y shl 4) or z]
            }
        }
        return s
    }

    /** Superfície de segundo grau que melhor descreve cada canal de cor da mesa. */
    private fun ajustarMesa(
        c: Array<IntArray>,
        peso: FloatArray,
        w: Int,
        h: Int,
    ): Array<DoubleArray> {
        val a = Array(6) { DoubleArray(6) }
        val b = Array(3) { DoubleArray(6) }
        for (y in 1 until h step 3) {
            for (x in 1 until w step 3) {
                val i = y * w + x
                if (peso[i] == 0f) continue
                val u = x / w.toDouble() - .5
                val v = y / h.toDouble() - .5
                val f = doubleArrayOf(1.0, u, v, u * u, u * v, v * v)
                for (r in 0 until 6) {
                    for (s in 0 until 6) a[r][s] += peso[i] * f[r] * f[s]
                    for (k in 0 until 3) b[k][r] += peso[i] * f[r] * c[k][i]
                }
            }
        }
        for (r in 0 until 6) a[r][r] += if (r == 0) 1e-3 else 3.0 // amortece extrapolações
        return Array(3) { resolver(a, b[it]) }
    }

    /** Sistema linear por eliminação de Gauss-Jordan. */
    private fun resolver(
        a0: Array<DoubleArray>,
        b0: DoubleArray,
    ): DoubleArray {
        val n = b0.size
        val a = Array(n) { a0[it].copyOf(n + 1).also { linha -> linha[n] = b0[it] } }
        for (i in 0 until n) {
            var p = i
            for (j in i + 1 until n) if (abs(a[j][i]) > abs(a[p][i])) p = j
            val t = a[i]
            a[i] = a[p]
            a[p] = t
            if (abs(a[i][i]) < 1e-12) continue
            for (j in 0 until n) {
                if (j == i) continue
                val f = a[j][i] / a[i][i]
                for (k in i..n) a[j][k] -= f * a[i][k]
            }
        }
        return DoubleArray(n) { if (abs(a[it][it]) < 1e-12) 0.0 else a[it][n] / a[it][it] }
    }

    /** Envoltória convexa da mancha, reduzida a 4 lados com o menor acréscimo de área. */
    private fun quadrilatero(
        pontos: IntArray,
        n: Int,
        w: Int,
    ): FloatArray? {
        val p = contorno(pontos, n, w) ?: return null
        while (p.size > 4) if (!tirarUmLado(p)) return null
        if (p.size != 4) return null
        val q = FloatArray(8) { p[it / 2][it % 2].toFloat() }
        return q.takeIf(Geometria::convexo)
    }

    private fun menorRetangulo(
        pontos: IntArray,
        w: Int,
    ): FloatArray? {
        val p = contorno(pontos, pontos.size, w) ?: return null
        var menor = Double.MAX_VALUE
        var r: FloatArray? = null
        for (i in p.indices) {
            val j = (i + 1) % p.size
            val c = hypot(p[j][0] - p[i][0], p[j][1] - p[i][1])
            if (c < 1e-6) continue
            val ux = (p[j][0] - p[i][0]) / c
            val uy = (p[j][1] - p[i][1]) / c
            val s = p.map { it[0] * ux + it[1] * uy }
            val t = p.map { it[1] * ux - it[0] * uy }
            val area = (s.max() - s.min()) * (t.max() - t.min())
            if (area >= menor) continue
            menor = area
            val cantos = listOf(s.min() to t.min(), s.max() to t.min(), s.max() to t.max(), s.min() to t.max())
            r = cantos.flatMap { (a, b) -> listOf((a * ux - b * uy).toFloat(), (a * uy + b * ux).toFloat()) }.toFloatArray()
        }
        return r
    }

    /** Envoltória convexa dos pontos. */
    private fun contorno(
        pontos: IntArray,
        n: Int,
        w: Int,
    ): MutableList<DoubleArray>? {
        val linhas = TreeMap<Int, IntArray>()
        for (k in 0 until n) {
            val x = pontos[k] % w
            val e = linhas.getOrPut(pontos[k] / w) { intArrayOf(x, x) }
            if (x < e[0]) e[0] = x
            if (x > e[1]) e[1] = x
        }
        val extremos = mutableListOf<DoubleArray>()
        for ((y, e) in linhas) {
            extremos += doubleArrayOf(e[0].toDouble(), y.toDouble())
            if (e[1] != e[0]) extremos += doubleArrayOf(e[1].toDouble(), y.toDouble())
        }
        if (extremos.size < 4) return null
        return envoltoria(extremos.sortedWith(compareBy({ it[0] }, { it[1] })))
    }

    /** Produto vetorial de ab e ac. */
    private fun vetorial(
        a: DoubleArray,
        b: DoubleArray,
        c: DoubleArray,
    ) = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])

    private fun envoltoria(v: List<DoubleArray>): MutableList<DoubleArray> {
        val casco = mutableListOf<DoubleArray>()

        fun por(
            ponto: DoubleArray,
            minimo: Int,
        ) {
            while (casco.size >= minimo &&
                vetorial(casco[casco.size - 2], casco[casco.size - 1], ponto) <= 0
            ) {
                casco.removeAt(casco.size - 1)
            }
            casco += ponto
        }
        for (ponto in v) por(ponto, 2)
        val minimo = casco.size + 1
        for (i in v.size - 2 downTo 0) por(v[i], minimo)
        casco.removeAt(casco.size - 1)
        return casco
    }

    /** Remove o lado cujos vizinhos, prolongados até se encontrarem, acrescentam menos área. */
    private fun tirarUmLado(p: MutableList<DoubleArray>): Boolean {
        val s = p.size
        var indice = -1
        var menor = 1e18
        var novo = p[0]
        for (i in 0 until s) {
            val a = p[(i + s - 1) % s]
            val b = p[i]
            val c = p[(i + 1) % s]
            val d = p[(i + 2) % s]
            val ux = b[0] - a[0]
            val uy = b[1] - a[1]
            val vx = c[0] - d[0]
            val vy = c[1] - d[1]
            val det = ux * vy - uy * vx
            if (det >= -1e-9) continue
            val t = ((c[0] - b[0]) * vy - (c[1] - b[1]) * vx) / det
            if (t < 0) continue
            val q = doubleArrayOf(b[0] + ux * t, b[1] + uy * t)
            val area = abs(vetorial(b, q, c)) / 2
            if (area < menor) {
                menor = area
                indice = i
                novo = q
            }
        }
        if (indice < 0) return false
        p[indice] = novo
        p.removeAt((indice + 1) % s)
        return true
    }
}
