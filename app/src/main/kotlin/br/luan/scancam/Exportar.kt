package br.luan.scancam

import android.content.Context
import androidx.compose.foundation.layout.size
import br.luan.scancam.visao.Pdf
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

/** Gera PDF ou JPG a partir das páginas prontas. Chamar sempre fora da tela principal. */
object Exportar {
    private val PROIBIDOS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    fun nomeDeArquivo(titulo: String): String {
        val s =
            titulo
                .replace(PROIBIDOS, "-")
                .trim()
                .take(80)
                .trim()
        return if (s.isEmpty() || s.startsWith(".")) "Documento" else s
    }

    fun novaPasta(contexto: Context) = File(Provedor.pasta(contexto), UUID.randomUUID().toString()).apply { mkdirs() }

    fun gerar(contexto: Context, doc: String, pdf: Boolean, destino: File): List<File> {
        val biblioteca = Biblioteca.de(contexto)
        val d = biblioteca.doc(doc) ?: throw IOException("documento não existe")
        val nome = nomeDeArquivo(d.titulo)
        if (d.paginas.isEmpty()) throw IOException("sem páginas")
        val prontas = d.paginas.map { biblioteca.pronta(doc, it) }
        if (prontas.any { !it.exists() }) throw IOException("página não preparada")
        if (pdf) {
            val paginas =
                prontas.map {
                    val (w, h) = Fotos.medida(it)
                    Pdf.Pagina(it, w, h)
                }
            val f = File(destino, "$nome.pdf")
            f.outputStream().use { Pdf.escrever(it, paginas, d.titulo) }
            return listOf(f)
        }
        return prontas.mapIndexed { i, pronta ->
            val numero = if (prontas.size == 1) "" else String.format(Locale.US, " - %02d", i + 1)
            pronta.copyTo(File(destino, "$nome$numero.jpg"), overwrite = true)
        }
    }
}
