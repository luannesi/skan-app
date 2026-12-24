package br.luan.scancam.visao

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Separa fotos e folhas encostadas. Uma emenda atravessa o bloco de ponta a ponta: é uma borda contínua ou um vão estreito
 * com a cor da mesa. O que está desenhado dentro de uma foto quase nunca faz isso.
 */
internal class Emendas(
    private val g: Imagem.Gradiente,
    private val dist: FloatArray,
    private val w: Int,
    private val h: Int,
    private val dentro: BooleanArray,
) {
    /** Corte entre as posições [a] e [b] dos dois lados opostos, de 0 a 1. */
    private class Corte(
        val emPe: Boolean,
        val a: Float,
        val b: Float,
        val nota: Float,
    )

    /** Divide os pontos nas emendas, um corte de cada vez, até não achar mais nenhum. */
    fun dividir(
        pontos: IntArray,
        moldura: (IntArray) -> FloatArray?,
        nivel: Int = 0,
    ): List<IntArray> {
        if (nivel >= MAX_NIVEL || pontos.size < w * h * AREA_MINIMA * 2) return listOf(pontos)
        val q = moldura(pontos) ?: return listOf(pontos)
        // Em papel claro sobre mesa clara só o texto se destaca, e o espaço entre as linhas parece vão: aí só valem bordas.
        val cheio = pontos.count { dist[it] >= 1 } > pontos.size * CHEIO
        val corte = listOfNotNull(melhor(q, true, cheio), melhor(q, false, cheio)).maxByOrNull { it.nota } ?: return listOf(pontos)
        val p = if (corte.emPe) ponto(q, corte.a, 0f) + ponto(q, corte.b, 1f) else ponto(q, 0f, corte.a) + ponto(q, 1f, corte.b)
        val (um, outro) = pontos.partition { (p[2] - p[0]) * (it / w - p[1]) - (p[3] - p[1]) * (it % w - p[0]) > 0 }
        if (min(um.size, outro.size) < w * h * AREA_MINIMA) return listOf(pontos)
        return dividir(um.toIntArray(), moldura, nivel + 1) + dividir(outro.toIntArray(), moldura, nivel + 1)
    }

    private fun ponto(
        q: FloatArray,
        u: Float,
        v: Float,
    ) = floatArrayOf(
        (q[0] * (1 - u) + q[2] * u) * (1 - v) + (q[6] * (1 - u) + q[4] * u) * v,
        (q[1] * (1 - u) + q[3] * u) * (1 - v) + (q[7] * (1 - u) + q[5] * u) * v,
    )

    /** A melhor emenda em pé ou deitada da moldura [q], ou nula. */
    private fun melhor(
        q: FloatArray,
        emPe: Boolean,
        cheio: Boolean,
    ): Corte? {
        // Medidas da moldura com a emenda sempre em pé: [largura] atravessa a emenda, [altura] a acompanha.
        val lado = { i: Int, j: Int -> hypot(q[2 * i] - q[2 * j], q[2 * i + 1] - q[2 * j + 1]) }
        val deitado = (lado(0, 1) + lado(3, 2)) / 2
        val empinado = (lado(0, 3) + lado(1, 2)) / 2
        val largura = (if (emPe) deitado else empinado).roundToInt()
        val altura = (if (emPe) empinado else deitado).roundToInt()
        if (largura < 2 * LADO_MINIMO || altura < LADO_MINIMO) return null
        val linhas = altura / PASSO
        // Para cada linha e posição: 1 borda clara-escura, -1 escura-clara, 2 vão com a cor da mesa, 0 nada, FORA do bloco.
        val prova = Array(linhas) { l -> provas(q, emPe, (l + .5f) / linhas, largura, cheio) }
        val margem = max(LADO_MINIMO, (largura * .08f).toInt())
        val desvio = max(3, (altura * INCLINACAO).toInt())
        var achado: Corte? = null
        for (a in margem until largura - margem) {
            for (b in max(margem, a - desvio)..min(largura - margem - 1, a + desvio)) {
                val nota = nota(prova, a, b)
                if (nota > (achado?.nota ?: NOTA_MINIMA)) achado = Corte(emPe, (a + .5f) / largura, (b + .5f) / largura, nota)
            }
        }
        return achado
    }

    private fun provas(
        q: FloatArray,
        emPe: Boolean,
        v: Float,
        largura: Int,
        cheio: Boolean,
    ): ByteArray {
        val a = if (emPe) ponto(q, 0f, v) else ponto(q, v, 0f)
        val b = if (emPe) ponto(q, 1f, v) else ponto(q, v, 1f)
        val ux = (b[0] - a[0]) / largura
        val uy = (b[1] - a[1]) / largura
        val cru = ByteArray(largura)
        val indice =
            IntArray(largura) { k ->
                val x = (a[0] + ux * (k + .5f)).roundToInt()
                val y = (a[1] + uy * (k + .5f)).roundToInt()
                if (x in 0 until w && y in 0 until h) y * w + x else -1
            }
        val forca = FloatArray(largura)
        for (k in 0 until largura) {
            val i = indice[k]
            if (i < 0 || !dentro[i]) {
                cru[k] = FORA
                continue
            }
            val antes = indice[max(0, k - VAO)]
            val depois = indice[min(largura - 1, k + VAO)]
            if (cheio && dist[i] < 1 && antes >= 0 && depois >= 0 && dist[antes] >= 1 && dist[depois] >= 1) {
                cru[k] = 2
                forca[k] = 99f
                continue
            }
            val p = g.x[i] * ux + g.y[i] * uy
            if (g.modulo[i] >= BORDA && abs(p) > ALINHADA * g.modulo[i]) {
                cru[k] = if (p > 0) 1 else -1
                forca[k] = abs(p)
            }
        }
        // A emenda nunca é uma reta perfeita: vale a prova mais forte até FOLGA pontos ao lado.
        return ByteArray(largura) { k ->
            if (cru[k] == FORA) return@ByteArray FORA
            var m = k
            for (j in max(0, k - FOLGA)..min(largura - 1, k + FOLGA)) if (forca[j] > forca[m]) m = j
            if (cru[m] == FORA) 0 else cru[m]
        }
    }

    private fun nota(
        prova: Array<ByteArray>,
        a: Int,
        b: Int,
    ): Float {
        var total = 0
        var certas = 0
        var sentido = 0
        var vaos = 0
        var falha = 0
        var degrau = 0
        var maiorFalha = 0
        for (l in prova.indices) {
            val x = (a + (b - a) * (l + .5f) / prova.size).toInt()
            val v = prova[l][x]
            if ((prova[l][max(0, x - VAO)] == FORA) != (prova[l][min(prova[l].size - 1, x + VAO)] == FORA)) degrau++
            if (v == FORA) continue
            total++
            if (v == 0.toByte()) {
                maiorFalha = max(maiorFalha, ++falha)
                continue
            }
            falha = 0
            certas++
            if (v == 2.toByte()) vaos++ else sentido += v
        }
        if (total < LADO_MINIMO / PASSO || maiorFalha > total * MAIOR_FALHA) return 0f
        // Um horizonte também atravessa a foto, mas é sempre claro de um lado e escuro do outro.
        val bordas = certas - vaos
        // A exceção é quando um lado é mais largo que o outro: aí são dois itens de tamanhos diferentes.
        if (vaos < certas * .4f && abs(sentido) > bordas * MESMO_SENTIDO && degrau < DEGRAU) return 0f
        return certas / total.toFloat()
    }

    private companion object {
        const val FORA: Byte = 9
        const val PASSO = 2
        const val LADO_MINIMO = 24
        const val AREA_MINIMA = .008f
        const val MAX_NIVEL = 7
        const val BORDA = 4f
        const val VAO = 7
        const val ALINHADA = .96f
        const val DEGRAU = 4
        const val CHEIO = .75f
        const val FOLGA = 1
        const val INCLINACAO = .05f
        const val MAIOR_FALHA = .06f
        const val MESMO_SENTIDO = .8f
        const val NOTA_MINIMA = .88f
    }
}
