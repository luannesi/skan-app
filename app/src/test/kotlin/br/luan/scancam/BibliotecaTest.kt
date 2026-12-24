package br.luan.scancam

import androidx.compose.foundation.layout.size
import br.luan.scancam.visao.Filtros
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** O formato em disco é o das versões em Java: quem atualiza não perde nada. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BibliotecaTest {
    @get:Rule val temporaria = TemporaryFolder()

    private val raiz get() = File(temporaria.root, "docs")

    /** Gravado pela versão 0.2.1. */
    private val antigo =
        """{"titulo":"Contrato","criado":1766400000000,"grupo":"Casa","etiquetas":"aluguel","enviado":"ea49b9f2-2",
        "remoto":"1AbC","lixo":0,"favorito":true,"foto":false,"paginas":[
        {"id":"abc","giro":90,"filtro":3,"versao":2,"erro":false,
        "cantos":[0.1,0.1,0.8999999761581421,0.1,0.9,0.9,0.1,0.9]},
        {"id":"def","giro":0,"filtro":0,"versao":1,"erro":false}]}"""

    private fun gravarAntigo() =
        File(raiz, "11111111-2222").run {
            mkdirs()
            File(this, "doc.json").writeText(antigo)
            listOf("abc_o.jpg", "abc_2.jpg", "abc_1.jpg", "def_o.jpg", "fora_o.jpg").forEach { File(this, it).writeText("x") }
        }

    @Test fun leOsDocumentosDaVersaoEmJava() {
        gravarAntigo()
        val d = Biblioteca.em(raiz).lista().single()
        assertEquals("Contrato", d.titulo)
        assertEquals("Casa", d.grupo)
        assertTrue(d.favorito)
        assertEquals(listOf("abc", "def"), d.paginas.map { it.id })
        assertEquals(Filtros.PB, d.paginas[0].filtro)
        assertEquals(90, d.paginas[0].giro)
        assertArrayEquals(floatArrayOf(.1f, .1f, .9f, .1f, .9f, .9f, .1f, .9f), d.paginas[0].cantos, 1e-6f)
        assertNull(d.paginas[1].cantos)
        assertTrue("o que já está no Drive não é enviado de novo", d.naCopia)
    }

    @Test fun gravaNoMesmoFormato() {
        gravarAntigo()
        Biblioteca.em(raiz).renomear("11111111-2222", " Contrato novo ")
        val o = JSONObject(File(raiz, "11111111-2222/doc.json").readText())
        val antes = JSONObject(antigo)
        assertEquals("Contrato novo", o.getString("titulo"))
        assertEquals(antes.keys().asSequence().toSet() + setOf("saida", "versaoDaSaida"), o.keys().asSequence().toSet())
        assertEquals(
            antes
                .getJSONArray("paginas")
                .getJSONObject(0)
                .keys()
                .asSequence()
                .toSet(),
            o
                .getJSONArray("paginas")
                .getJSONObject(0)
                .keys()
                .asSequence()
                .toSet(),
        )
        assertFalse(
            Biblioteca
                .em(raiz)
                .lista()
                .single()
                .naCopia,
        )
    }

    @Test fun limpaSoAsSobras() {
        gravarAntigo()
        val b = Biblioteca.em(raiz)
        val vazio = b.criar()
        b.limpar()
        assertNull(b.doc(vazio))
        val restam = File(raiz, "11111111-2222").list().orEmpty().sorted()
        assertEquals(listOf("abc_2.jpg", "abc_o.jpg", "def_o.jpg", "doc.json"), restam)
    }

    @Test fun lixeiraVenceEmTrintaDias() {
        gravarAntigo()
        val b = Biblioteca.em(raiz)
        b.lixeira("11111111-2222", true)
        assertTrue(b.lista().isEmpty())
        val agora = System.currentTimeMillis()
        b.limpar(agora + 29 * Biblioteca.DIA)
        assertNotNull(b.doc("11111111-2222"))
        b.limpar(agora + 31 * Biblioteca.DIA)
        assertNull(b.doc("11111111-2222"))
        assertFalse(File(raiz, "11111111-2222").exists())
    }

    @Test fun ajustarSoCriaVersaoSeMudou() {
        gravarAntigo()
        val b = Biblioteca.em(raiz)
        val p = b.pagina("11111111-2222", "abc")!!
        b.ajustar("11111111-2222", "abc", p.cantos!!.clone(), 90, Filtros.PB)
        assertEquals(2, b.pagina("11111111-2222", "abc")!!.versao)
        b.ajustar("11111111-2222", "abc", p.cantos, 180, Filtros.PB)
        assertEquals(3, b.pagina("11111111-2222", "abc")!!.versao)
    }

    @Test fun moverERetirarComDesfazer() {
        gravarAntigo()
        val b = Biblioteca.em(raiz)

        fun ordem() = b.doc("11111111-2222")!!.paginas.map { it.id }
        b.mover("11111111-2222", 0, 1)
        assertEquals(listOf("def", "abc"), ordem())
        val p = b.pagina("11111111-2222", "def")!!
        val em = b.retirar("11111111-2222", "def")
        assertEquals(listOf("abc"), ordem())
        b.incluir("11111111-2222", p, em)
        assertEquals(listOf("def", "abc"), ordem())
    }

    @Test fun buscaIgnoraAcentosEMaiusculas() {
        val docs =
            listOf(
                Doc("1", "Relatório de março", 1, grupo = "Trabalho"),
                Doc("2", "Receita", 2, etiquetas = "saúde", favorito = true),
            )
        assertEquals(listOf("1"), filtrar(docs, "RELATORIO marco", Filtro.Todos).map { it.id })
        assertEquals(listOf("2"), filtrar(docs, "saude", Filtro.Favoritos).map { it.id })
        assertEquals(listOf("1"), filtrar(docs, "", Filtro.Pasta("trabalho")).map { it.id })
        assertEquals(2, filtrar(docs, "  ", Filtro.Todos).size)
    }

    @Test fun nomeDeArquivoPeloGuia() {
        val criado = java.util.GregorianCalendar(2026, 11, 23, 6, 13).timeInMillis
        val d = Doc("1", "Contrato de Locação: apartamento 12, bloco B", criado)
        assertEquals("2026-12-23_contrato-de-locacao-apartamento-12_v01.pdf", Exportar.nome(d, 1, "pdf"))
        assertEquals("2026-12-23_SKAN_002_contrato-de-locacao-apartamento-12_v03.jpg", Exportar.nome(d, 3, "jpg", 2))
        assertEquals("documento-0613-2", Exportar.descricao("Documento 23/12/2026 06:13 (2)"))
        assertEquals("documento-recibo", Exportar.descricao("Recibo"))
        assertEquals("documento-digitalizado", Exportar.descricao("..."))
    }

    @Test fun versaoDoArquivoSobeSoQuandoAsPaginasMudam() {
        gravarAntigo()
        val b = Biblioteca.em(raiz)
        val id = "11111111-2222"
        assertEquals(1, b.versaoParaSair(id))
        assertEquals(1, b.versaoParaSair(id))
        b.renomear(id, "Outro nome")
        assertEquals("renomear não conta", 1, b.versaoParaSair(id))
        b.mover(id, 0, 1)
        assertEquals(2, b.versaoParaSair(id))
        assertEquals("continua depois de reabrir", 2, Biblioteca.em(raiz).versaoParaSair(id))
    }

    @Test fun respostasDoScript() {
        assertTrue(Nuvem.enderecoValido("https://script.google.com/macros/s/AKfy_c-1/exec"))
        assertFalse(Nuvem.enderecoValido("https://script.google.com.outro.com/macros/s/AKfy/exec"))
        assertFalse(Nuvem.enderecoValido("http://script.google.com/macros/s/AKfy/exec"))
        assertEquals("x", Nuvem.interpretar("""{"id":"x"}""").getString("id"))
        assertTrue(erro("<html>").definitivo)
        assertTrue(erro("""{"erro":"chave"}""").definitivo)
        assertFalse(erro("""{"erro":"limite"}""").definitivo)
    }

    private fun erro(resposta: String): Nuvem.Erro =
        try {
            Nuvem.interpretar(resposta)
            throw AssertionError("deveria falhar")
        } catch (e: Nuvem.Erro) {
            e
        }
}
