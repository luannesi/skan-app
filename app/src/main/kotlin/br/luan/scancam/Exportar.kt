package br.luan.scancam

import android.content.Context
import androidx.compose.foundation.layout.size
import br.luan.scancam.visao.Pdf
import br.luan.scancam.visao.Texto
import java.io.File
import java.io.IOException
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Gera PDF ou JPG a partir das páginas prontas. Chamar sempre fora da tela principal. */
object Exportar {
    private val DATA = Regex("\\d{2}/\\d{2}/\\d{4}")
    private val ACENTOS = Regex("\\p{M}")
    private val SEPARADORES = Regex("[^a-z0-9]+")

    /** "Contrato de Locação" vira "contrato-de-locacao": até 5 palavras, sem acento. A data já vai no começo do nome. */
    internal fun descricao(titulo: String): String {
        val limpo = titulo.replace(DATA, " ").replace(":", "")
        val semAcento = Normalizer.normalize(limpo, Normalizer.Form.NFD).replace(ACENTOS, "").lowercase(Locale.ROOT)
        val palavras =
            semAcento
                .split(SEPARADORES)
                .filter { it.isNotEmpty() }
                .take(5)
                .map { it.take(24) }
        return when (palavras.size) {
            0 -> "documento-digitalizado"
            1 -> "documento-" + palavras[0]
            else -> palavras.joinToString("-")
        }
    }

    /**
     * Nome pelo guia de nomenclatura (docs/adr/familia/0012), com a data em que o documento foi criado:
     * `2026-12-23_contrato-de-locacao_v01.pdf`. Em uma série, entram o app e o número:
     * `2026-12-23_SKAN_001_contrato-de-locacao_v01.jpg`.
     */
    internal fun nome(d: Doc, versao: Int, extensao: String, numero: Int = 0): String {
        val data = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(d.criado))
        val serie = if (numero == 0) "" else String.format(Locale.US, "SKAN_%03d_", numero)
        return "${data}_$serie${descricao(d.titulo)}_v${String.format(Locale.US, "%02d", versao)}.$extensao"
    }

    /** Nome sugerido ao salvar o PDF em uma pasta do celular. */
    fun nomeDoPdf(contexto: Context, d: Doc): String = nome(d, Biblioteca.de(contexto).versaoParaSair(d.id), "pdf")

    fun novaPasta(contexto: Context) = File(Provedor.pasta(contexto), UUID.randomUUID().toString()).apply { mkdirs() }

    /** Com [avulso], o nome não importa, e a saída não conta como uma versão do documento. */
    fun gerar(contexto: Context, doc: String, pdf: Boolean, destino: File, avulso: Boolean = false): List<File> {
        val biblioteca = Biblioteca.de(contexto)
        val d = biblioteca.doc(doc) ?: throw IOException("documento não existe")
        if (d.paginas.isEmpty()) throw IOException("sem páginas")
        val prontas = d.paginas.map { biblioteca.pronta(doc, it) }
        if (prontas.any { !it.exists() }) throw IOException("página não preparada")
        val versao = if (avulso) 1 else biblioteca.versaoParaSair(doc)
        if (pdf) {
            val paginas =
                d.paginas.zip(prontas) { p, pronta ->
                    val (w, h) = Fotos.medida(pronta)
                    val texto = biblioteca.texto(doc, p).takeIf { it.exists() }?.let { Texto.ler(it.readText()) }
                    Pdf.Pagina(pronta, w, h, texto)
                }
            val f = File(destino, nome(d, versao, "pdf"))
            f.outputStream().use { Pdf.escrever(it, paginas, d.titulo) }
            return listOf(f)
        }
        return prontas.mapIndexed { i, pronta ->
            val numero = if (prontas.size == 1) 0 else i + 1
            pronta.copyTo(File(destino, nome(d, versao, "jpg", numero)), overwrite = true)
        }
    }
}
