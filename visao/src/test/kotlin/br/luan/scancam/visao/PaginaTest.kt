package br.luan.scancam.visao

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class PaginaTest {
    @get:Rule val pasta = TemporaryFolder()

    @Test fun ordenaOsCantos() {
        val p = floatArrayOf(90f, 80f, 10f, 85f, 12f, 5f, 88f, 9f)
        Geometria.ordenar(p)
        assertArrayEquals(floatArrayOf(12f, 5f, 88f, 9f, 90f, 80f, 10f, 85f), p, 0f)
        assertTrue(Geometria.convexo(p))
        assertFalse(Geometria.convexo(floatArrayOf(0f, 0f, 1f, 1f, 1f, 0f, 0f, 1f)))
        assertTrue(Geometria.contem(p, 50f, 50f))
        assertFalse(Geometria.contem(p, 5f, 50f))
    }

    @Test fun pertoDeA4UsaAProporcaoExata() {
        val t = Geometria.tamanho(floatArrayOf(0f, 0f, 1000f, 0f, 1000f, 1390f, 0f, 1390f), 3508)
        assertEquals(1.41421, t[1] / t[0].toDouble(), .002)
        assertArrayEquals(intArrayOf(600, 600), Geometria.tamanho(floatArrayOf(0f, 0f, 600f, 0f, 600f, 600f, 0f, 600f), 3508))
    }

    @Test fun filtroTiraASombra() {
        val w = 400
        val h = 560
        // Papel branco com metade na sombra e uma linha preta.
        val px =
            IntArray(w * h) {
                val v =
                    if (it / w in 270..290 && it % w in 50..350) {
                        20
                    } else if (it % w < w / 2) {
                        230
                    } else {
                        140
                    }
                0xff shl 24 or (v shl 16) or (v shl 8) or v
            }
        Filtros.aplicar(px, w, h, 0, h, Filtros.luz(px.clone(), w, h), Filtros.CINZA)
        assertTrue("claro", px[100 * w + 60] and 255 > 240)
        assertTrue("sombra", px[100 * w + 340] and 255 > 240)
        assertTrue("texto", px[280 * w + 60] and 255 < 40)
    }

    @Test fun pdfApontaParaCadaObjeto() {
        val jpg = pasta.newFile("a.jpg").apply { writeBytes(ByteArray(100) { it.toByte() }) }
        val saida = ByteArrayOutputStream()
        Pdf.escrever(saida, List(2) { Pdf.Pagina(jpg, 2480, 3508) }, "Ação")
        val s = saida.toString("ISO-8859-1")
        assertTrue(s.startsWith("%PDF-1.4") && s.endsWith("%%EOF\n"))
        assertTrue("A4", "/MediaBox [0 0 595.28 841.89]" in s)
        assertTrue("título com acento", "/Title <FEFF004100E700E3006F>" in s)
        val tabela = s.substringAfterLast("startxref\n").substringBefore("\n").toInt()
        val posicoes =
            s
                .substring(tabela)
                .lines()
                .filter { it.endsWith(" 00000 n ") }
                .map { it.take(10).toInt() }
        assertEquals(10, posicoes.size)
        posicoes.forEachIndexed { i, p -> assertTrue("objeto ${i + 1}", s.startsWith("${i + 1} 0 obj", p)) }
    }
}
