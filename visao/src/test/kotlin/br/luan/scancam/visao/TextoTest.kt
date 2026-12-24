package br.luan.scancam.visao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

class TextoTest {
    private fun linha(y: Float, vararg palavras: String): List<Palavra> {
        var x = .1f
        return palavras.map { p ->
            val fim = x + p.length * .02f
            Palavra(p, x, y, fim, y, .02f).also { x = fim + .015f }
        }
    }

    private val texto =
        Texto(
            listOf(
                listOf(linha(.10f, "Contrato", "de", "locação")),
                listOf(linha(.20f, "O", "locatário", "pagará", "R$", "1.250,00"), linha(.23f, "até", "o", "dia", "5", "(cinco).")),
            ),
        )

    @Test fun textoCorrido() =
        assertEquals("Contrato de locação\n\nO locatário pagará R$ 1.250,00\naté o dia 5 (cinco).", texto.corrido)

    @Test fun idaEVolta() {
        val lido = Texto.ler(texto.gravar())
        assertEquals(texto.corrido, lido.corrido)
        assertEquals(.23f, lido.paragrafos[1][1][0].y0, 1e-4f)
        assertEquals("", Texto.ler("").corrido)
        assertEquals("arquivo estragado", "", Texto.ler("isto não é\numa página").corrido)
    }

    @Test fun pdfPesquisavel() {
        val jpg = File.createTempFile("pagina", ".jpg")
        ImageIO.write(BufferedImage(620, 877, BufferedImage.TYPE_INT_RGB), "jpg", jpg)
        val saida = ByteArrayOutputStream()
        val deitada = Texto(listOf(listOf(listOf(Palavra("Lateral", .5f, .8f, .5f, .5f, .02f)))))
        Pdf.escrever(
            saida,
            listOf(Pdf.Pagina(jpg, 620, 877, texto), Pdf.Pagina(jpg, 620, 877), Pdf.Pagina(jpg, 620, 877, deitada)),
            "Teste",
        )
        System.getenv("PDF_DE_TESTE")?.let { File(it).writeBytes(saida.toByteArray()) }
        val pdf = saida.toString(Charsets.ISO_8859_1.name())
        assertTrue("texto invisível", "3 Tr" in pdf)
        assertTrue("acento na codificação da fonte", "6C6F6361E7E36F20" in pdf)
        assertEquals("a página sem texto não leva a camada", 2, pdf.split("3 Tr").size - 1)
        assertFalse(pdf.contains("NaN"))
    }
}
