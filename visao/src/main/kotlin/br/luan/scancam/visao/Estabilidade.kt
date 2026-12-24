package br.luan.scancam.visao

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Acompanha a folha na prévia da câmera e diz quando ela está parada o bastante para fotografar. Depois de uma foto,
 * espera a folha mudar de lugar, para não repetir a mesma página.
 */
class Estabilidade {
    enum class Situacao { PROCURANDO, ACHOU, FIRMANDO, PRONTA, JA_FOTOGRAFADA }

    private var ultimo: FloatArray? = null
    private var fotografado: FloatArray? = null
    private var firmes = 0
    private var perdidos = 0
    private var armado = true

    var situacao = Situacao.PROCURANDO
        private set

    /** Contorno suavizado, para desenhar sem tremer. */
    var contorno: FloatArray? = null
        private set

    /** Quanto falta para a foto automática, de 0 a 1. */
    var progresso = 0f
        private set

    fun reiniciar() {
        ultimo = null
        contorno = null
        firmes = 0
        armado = true
        progresso = 0f
        situacao = Situacao.PROCURANDO
    }

    /** Uma foto começou: a mesma folha não conta de novo. */
    fun fotografou() {
        fotografado = contorno?.clone()
        armado = false
        firmes = 0
        progresso = 0f
    }

    /** A foto falhou ou a pessoa quer repetir. */
    fun rearmar() {
        armado = true
    }

    fun avaliar(q: FloatArray?): Situacao {
        situacao = calcular(q)
        progresso = if (armado && contorno != null) min(1f, firmes / QUADROS_FIRMES.toFloat()) else 0f
        return situacao
    }

    private fun calcular(q: FloatArray?): Situacao {
        if (q == null) {
            // Um quadro perdido no meio do caminho não apaga o contorno.
            if (++perdidos < 3) return situacao
            reiniciar()
            return Situacao.PROCURANDO
        }
        perdidos = 0
        val d = ultimo?.let { distancia(q, it) } ?: 1f
        ultimo = q
        val antes = contorno
        contorno = if (antes == null || d > .06f) q.clone() else FloatArray(8) { antes[it] + (q[it] - antes[it]) * .5f }
        firmes = if (d < .015f) firmes + 1 else 0
        if (!armado && fotografado?.let { distancia(q, it) > .07f } != false) armado = true
        return when {
            !armado -> Situacao.JA_FOTOGRAFADA
            firmes < 2 -> Situacao.ACHOU
            firmes < QUADROS_FIRMES -> Situacao.FIRMANDO
            else -> Situacao.PRONTA
        }
    }

    private fun distancia(a: FloatArray, b: FloatArray): Float {
        var m = 0f
        for (i in 0 until 8 step 2) m = max(m, hypot(a[i] - b[i], a[i + 1] - b[i + 1]))
        return m
    }

    private companion object {
        const val QUADROS_FIRMES = 6
    }
}
