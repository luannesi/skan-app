package br.luan.scancam.visao

import br.luan.scancam.visao.Estabilidade.Situacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EstabilidadeTest {
    private val folha = floatArrayOf(.2f, .2f, .8f, .2f, .8f, .8f, .2f, .8f)

    private fun movida(d: Float) = FloatArray(8) { folha[it] + d }

    private fun Estabilidade.firmar(q: FloatArray) = (1..7).map { avaliar(q) }.last()

    @Test fun folhaParadaFicaPronta() {
        val e = Estabilidade()
        assertEquals(Situacao.ACHOU, e.avaliar(folha))
        assertEquals(Situacao.PRONTA, e.firmar(folha))
        assertEquals(1f, e.progresso)
    }

    @Test fun folhaEmMovimentoNaoFicaPronta() {
        val e = Estabilidade()
        repeat(20) { assertEquals(Situacao.ACHOU, e.avaliar(movida(it * .005f + if (it % 2 == 0) .02f else 0f))) }
    }

    @Test fun mesmaPaginaNaoRepete() {
        val e = Estabilidade()
        e.firmar(folha)
        e.fotografou()
        assertEquals(Situacao.JA_FOTOGRAFADA, e.firmar(folha))
        assertEquals("outra página, em outro lugar", Situacao.PRONTA, e.firmar(movida(.1f)))
    }

    @Test fun tirarAFolhaDaVistaLiberaAProxima() {
        val e = Estabilidade()
        e.firmar(folha)
        e.fotografou()
        repeat(2) { e.avaliar(null) }
        assertNotNull("dois quadros perdidos não apagam o contorno", e.contorno)
        assertEquals(Situacao.PROCURANDO, e.avaliar(null))
        assertNull(e.contorno)
        assertEquals(Situacao.PRONTA, e.firmar(folha))
    }
}
