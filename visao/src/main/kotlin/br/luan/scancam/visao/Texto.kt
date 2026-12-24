package br.luan.scancam.visao

import java.util.Locale

/**
 * Uma palavra reconhecida na página. As medidas vão de 0 a 1, da página em pé: [x0], [y0] é o canto de baixo à esquerda da
 * palavra, [x1], [y1] o de baixo à direita e [altura] a altura das letras, em relação à altura da página.
 */
class Palavra(
    val texto: String,
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val altura: Float,
)

/** O texto de uma página: parágrafos, que têm linhas, que têm palavras. */
class Texto(
    val paragrafos: List<List<List<Palavra>>>,
) {
    /** Para ler e copiar: uma linha por linha da folha e uma linha vazia entre parágrafos. */
    val corrido: String
        get() = paragrafos.joinToString("\n\n") { p -> p.joinToString("\n") { l -> l.joinToString(" ") { it.texto } } }

    /** Uma linha por linha da folha, palavras separadas por tabulação, e uma linha vazia entre parágrafos. */
    fun gravar(): String =
        paragrafos.joinToString("\n\n") { p ->
            p.joinToString("\n") { l ->
                l.joinToString("\t") { w ->
                    val medidas = listOf(w.x0, w.y0, w.x1, w.y1, w.altura)
                    medidas.joinToString(" ") { String.format(Locale.US, "%.5f", it) } + " " + w.texto.replace(BRANCOS, "")
                }
            }
        }

    companion object {
        private val BRANCOS = Regex("\\s+")

        /** O contrário de [gravar]. Ignora o que não entender. */
        fun ler(gravado: String): Texto =
            Texto(
                gravado
                    .split("\n\n")
                    .map { p -> p.split("\n").map { l -> l.split("\t").mapNotNull(::palavra) }.filter { it.isNotEmpty() } }
                    .filter { it.isNotEmpty() },
            )

        private fun palavra(s: String): Palavra? {
            val partes = s.split(" ", limit = 6)
            val n = partes.take(5).mapNotNull { it.toFloatOrNull() }
            return if (partes.size == 6 && n.size == 5) Palavra(partes[5], n[0], n[1], n[2], n[3], n[4]) else null
        }
    }
}
