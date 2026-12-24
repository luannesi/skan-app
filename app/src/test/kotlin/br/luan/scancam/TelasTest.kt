package br.luan.scancam

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import androidx.test.platform.app.InstrumentationRegistry
import br.luan.familia.AppMode
import br.luan.familia.ThemeMode
import br.luan.scancam.visao.Filtros
import br.luan.scancam.visao.Palavra
import br.luan.scancam.visao.Texto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

/** Abre o app de verdade, prepara fotos de teste nos três modos e salva imagens das telas para revisão. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xhdpi")
class TelasTest {
    @get:Rule val compose = createAndroidComposeRule<Main>()

    init {
        // O reconhecedor do Android não existe nos testes: responde sempre o mesmo contrato.
        Leitor.ler = {
            val y = .2f
            Texto(listOf(listOf(listOf(Palavra("Locação", .1f, y, .3f, y, .02f), Palavra("residencial", .32f, y, .6f, y, .02f)))))
        }
    }

    private val modelo get() = androidx.lifecycle.ViewModelProvider(compose.activity)[Modelo::class.java]

    private fun esperar(o: String, condicao: () -> Boolean) =
        try {
            compose.waitUntil(60_000, condicao)
        } catch (e: Throwable) {
            throw AssertionError("Não apareceu: $o\n" + compose.onAllNodes(isRoot()).printToString(maxDepth = 40), e)
        }

    private fun textos(t: String) = compose.onAllNodesWithText(t).fetchSemanticsNodes().size

    private fun icones(t: String) = compose.onAllNodesWithContentDescription(t).fetchSemanticsNodes().size

    private fun recurso(nome: String) = checkNotNull(javaClass.getResourceAsStream("/$nome")).readBytes()

    private fun voltar() = compose.onNodeWithContentDescription("Voltar").performClick()

    // Um teste só: a biblioteca é única no processo.
    @Test fun doisDocumentosNosTresModos() {
        esperar("lista vazia") { textos("Nenhum documento ainda") == 1 }
        val b = modelo.biblioteca

        // Uma folha, do JPEG da câmera à página pronta.
        val doc = b.criar()
        repeat(3) { modelo.motor.guardar(doc, recurso("folha-teste.jpg")) }
        b.renomear(doc, "Contrato de aluguel")

        fun prontas(id: String) = b.doc(id)!!.paginas.all { b.pronta(id, it).exists() }
        esperar("páginas prontas") { prontas(doc) }
        val p = b.doc(doc)!!.paginas.first()
        assertTrue("achou os cantos, em vez de usar a foto inteira", p.cantos!![0] > .01f)
        val (w, h) = Fotos.medida(b.pronta(doc, p))
        assertEquals("proporção de A4", 1.414, h / w.toDouble(), .02)

        // Uma mesa com quatro itens, cada um em seu documento.
        val mesa = modelo.motor.novaFotoVarios().apply { writeBytes(recurso("mesa-teste.jpg")) }
        val itens = Fotos.detectarVarios(Fotos.abrir(mesa, 1600))
        assertEquals(4, itens.size)
        runBlocking { modelo.motor.separar(mesa, itens, null, juntos = false) }
        assertEquals(listOf("(1)", "(2)", "(3)", "(4)"), b.lista().take(4).map { it.titulo.takeLast(3) })
        assertEquals(5, b.lista().size)
        esperar("itens prontos") { b.lista().all { prontas(it.id) } }

        esperar("lista") { textos("Contrato de aluguel") == 1 }
        assertEquals(1, textos("Vários itens"))
        foto("2_minimal")

        compose.onNodeWithContentDescription("Ajustes").performClick()
        esperar("ajustes") { textos("Modo de uso") == 1 }
        foto("4_ajustes")
        compose.onNodeWithText(AppMode.ULTRA.label).performClick()
        voltar()
        esperar("início do Zen") { textos("Último documento") == 1 }
        assertEquals("sem busca no Zen", 0, textos("Buscar"))
        assertEquals(0, textos("Vários itens"))
        foto("1_zen")

        compose.runOnUiThread {
            modelo.modo(AppMode.FULL)
            modelo.tema(ThemeMode.DARK)
            b.organizar(doc, "Casa", "aluguel")
            b.favoritar(doc, true)
        }
        esperar("filtros") { textos("Favoritos") == 1 }
        foto("3_pro_escuro")
        compose.runOnUiThread { modelo.tema(ThemeMode.LIGHT) }

        // Uma imagem mandada por outro app vira um documento, que já abre.
        val antes = b.lista().size
        val imagem = File(compose.activity.cacheDir, "recebida.jpg").apply { writeBytes(recurso("folha-teste.jpg")) }
        val envio = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, Uri.fromFile(imagem))
        compose.runOnUiThread { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, envio) }
        esperar("documento recebido") { b.lista().size == antes + 1 && icones("Página 1") == 1 }
        voltar()
        val recebido = b.lista().first { d -> d.id != doc && d.paginas.size == 1 && d.criado == b.lista().maxOf { it.criado } }
        esperar("página recebida") { prontas(recebido.id) }
        b.apagar(recebido.id)

        // O texto das páginas é lido sozinho, e a busca acha o que está escrito, sem diferenciar acento.
        esperar("texto lido") { modelo.motor.textoDo(b.doc(doc)!!) == List(3) { "Locação residencial" }.joinToString("\n\n") }
        // A cópia no GitHub leva o PDF pesquisável, com nome pelo guia, e um índice.
        val copia = modelo.copia.itens()
        val item = copia.first { it.id == doc }
        assertTrue(item.path, item.path.matches(Regex("documentos/\\d{4}-\\d\\d-\\d\\d_contrato-de-aluguel_.{8}\\.pdf")))
        val enviado = File(compose.activity.cacheDir, "copia.pdf").also(item.write)
        assertTrue("<4C6F6361E7E36F20>" in enviado.readText(Charsets.ISO_8859_1))
        assertEquals("indice-documentos.json", copia.last().path)
        modelo.buscar("locacao")
        esperar("achou pelo texto") { textos("Contrato de aluguel") == 1 && textos("Nada encontrado") == 0 }
        foto("10_busca_no_texto")
        modelo.buscar("")

        compose.onNodeWithText("Contrato de aluguel").performClick()
        esperar("documento") { icones("Página 3") == 1 }
        foto("5_documento")
        compose.onNodeWithText("Compartilhar").performClick()
        esperar("opções de saída") { textos("Imprimir") == 1 }
        compose.onNodeWithText("Fechar").performClick()

        compose.onNodeWithContentDescription("Página 1").performClick()
        esperar("página") { textos("1 de 3") == 1 && icones("Página 1") == 1 }
        compose.onNodeWithText("Preto e branco").performClick()
        esperar("filtro aplicado") {
            b
                .doc(doc)!!
                .paginas
                .first()
                .let { it.filtro == Filtros.PB && it.versao == 2 } && prontas(doc)
        }
        esperar("fim do preparo") { textos("Preparando") == 0 }
        foto("6_pagina")
        compose.onNodeWithText("Recortar").performClick()
        esperar("recorte") { icones("Detectar as bordas") == 1 }
        foto("7_recorte")
        voltar()

        val pdf = runBlocking { modelo.exportar(doc, pdf = true) }!!.single()
        assertTrue(pdf.name, Regex("\\d{4}-\\d{2}-\\d{2}_contrato-de-aluguel_v01\\.pdf").matches(pdf.name))
        assertTrue(pdf.length() > 100_000)
        assertTrue("PDF pesquisável, já com o texto da versão nova", "<4C6F6361E7E36F20>" in pdf.readText(Charsets.ISO_8859_1))
        compose.onNodeWithContentDescription("Texto da página").performClick()
        esperar("texto da página") { textos("Locação residencial") == 1 && textos("Copiar") == 1 }
        foto("11_texto_da_pagina", janela = true)
        compose.onNodeWithText("Fechar").performClick()

        compose.onNodeWithContentDescription("Excluir a página").performClick()
        esperar("desfazer") { textos("Desfazer") == 1 && b.doc(doc)!!.paginas.size == 2 }
        compose.onNodeWithText("Desfazer").performClick()
        esperar("página de volta") { b.doc(doc)!!.paginas.size == 3 }
        voltar()
        esperar("lista") { textos("Digitalizar") == 1 }
        compose.onNodeWithText("Digitalizar").performClick()
        esperar("câmera sem permissão") { textos("Permitir câmera") == 1 }
        assertEquals("fotos sem reflexo", 1, textos("Sem reflexo"))
        foto("8_camera")

        // Três fotos da mesma folha, cada uma com um reflexo em um lugar.
        val limpa = Fotos.abrir(modelo.motor.novaFotoVarios().apply { writeBytes(recurso("folha-teste.jpg")) })
        val fotos =
            listOf(.40f to .40f, .62f to .55f, .45f to .72f).map { (x, y) ->
                val com = limpa.copy(Bitmap.Config.ARGB_8888, true)
                val brilho = Paint().apply { color = 0xFFFFFFFF.toInt() }
                Canvas(com).drawCircle(x * com.width, y * com.height, com.width * .09f, brilho)
                modelo.motor.novaFotoVarios().also { Fotos.gravar(com, it, 95) }
            }
        val junta = checkNotNull(Fotos.juntar(fotos))
        assertEquals(3, junta.usadas)
        assertTrue("tirou o reflexo: ${junta.corrigido}", junta.corrigido > .01f)
        val alvo = b.criar()
        compose.runOnUiThread { modelo.juntar(fotos.map { it.path }, alvo) }
        esperar("página juntada") { textos("3 fotos juntadas em uma página") == 1 && prontas(alvo) }
        compose.onNodeWithContentDescription("Fechar a câmera").performClick()
        esperar("lista") { textos("Digitalizar") == 1 && icones("Fechar a câmera") == 0 }
        // O widget abre direto na câmera, mesmo com o app já aberto em outra tela.
        compose.runOnUiThread { modelo.pedirCamera(true) }
        esperar("câmera pelo widget") { icones("Fechar a câmera") == 1 && !modelo.cameraPedida.value }
        val pagina = b.pronta(alvo, b.doc(alvo)!!.paginas.single())
        File("build/screenshots/9_sem_reflexo.png").outputStream().use {
            Fotos.reduzir(Fotos.abrir(pagina), 850).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun foto(nome: String, janela: Boolean = false) {
        compose.waitForIdle()
        val tela = if (janela) checkNotNull(ShadowDialog.getLatestDialog().window).decorView else compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(tela.width, tela.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { tela.draw(Canvas(bitmap)) }
        val pasta = File("build/screenshots").apply { mkdirs() }
        File(pasta, "$nome.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
