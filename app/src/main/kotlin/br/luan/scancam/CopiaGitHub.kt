package br.luan.scancam

import android.content.Context
import br.luan.familia.CopyItem
import br.luan.familia.RepoCopy
import br.luan.familia.RepoCopyJob
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Leva os documentos prontos a um repositório do GitHub (docs/adr/app/0008). */
class CopiaGitHub private constructor(private val contexto: Context) {
    private val biblioteca = Biblioteca.de(contexto)
    val copia = RepoCopy(contexto, CopiaJob::class.java)

    /** Verdadeiro para tentar de novo depois. */
    fun enviar(): Boolean = copia.run(itens())

    internal fun itens(): List<CopyItem> {
        val docs = biblioteca.lista().filter { it.paginas.isNotEmpty() }
        return docs.map(::item) + indice(docs)
    }

    private fun ehPdf(d: Doc) = !d.foto || d.paginas.size > 1

    private fun caminho(d: Doc): String {
        val data = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(d.criado))
        return "documentos/${data}_${Exportar.descricao(d.titulo)}_${d.id.take(8)}.${if (ehPdf(d)) "pdf" else "jpg"}"
    }

    private fun item(d: Doc): CopyItem {
        val preparando = d.paginas.any { it.erro || !biblioteca.pronta(d.id, it).exists() }
        // O texto é lido depois da página pronta: quando chega, o PDF passa a ser pesquisável e vai de novo.
        val comTexto = d.paginas.count { biblioteca.texto(d.id, it).exists() }
        return CopyItem(d.id, caminho(d), "${d.estado}|$comTexto", preparando) { destino ->
            val pasta = Exportar.novaPasta(contexto)
            try {
                Exportar.gerar(contexto, d.id, ehPdf(d), pasta, avulso = true).first().copyTo(destino, overwrite = true)
            } finally {
                pasta.deleteRecursively()
            }
        }
    }

    /** Títulos, pastas e etiquetas, que não cabem no nome do arquivo. */
    private fun indice(docs: List<Doc>): List<CopyItem> {
        if (docs.isEmpty()) return emptyList()
        val lista = JSONArray()
        for (d in docs) {
            lista.put(
                JSONObject()
                    .put("titulo", d.titulo)
                    .put("criado", d.criado)
                    .put("pasta", d.grupo)
                    .put("etiquetas", d.etiquetas)
                    .put("favorito", d.favorito)
                    .put("arquivo", caminho(d)),
            )
        }
        val texto = JSONObject().put("versao", 1).put("documentos", lista).toString(1)
        return listOf(CopyItem("indice", "indice-documentos.json", texto.hashCode().toString(), write = { f: File -> f.writeText(texto) }))
    }

    companion object {
        @Volatile private var unica: CopiaGitHub? = null

        fun de(contexto: Context): CopiaGitHub =
            unica ?: synchronized(this) { unica ?: CopiaGitHub(contexto.applicationContext).also { unica = it } }
    }
}

class CopiaJob : RepoCopyJob() {
    override fun copy(): Boolean =
        try {
            CopiaGitHub.de(this).enviar()
        } catch (_: IOException) {
            true
        }
}
