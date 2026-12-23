package br.luan.scancam.ui

import android.content.Context
import android.os.SystemClock
import android.view.TextureView
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.luan.scancam.Fotos
import br.luan.scancam.camera.Camera
import br.luan.scancam.visao.Deteccao
import br.luan.scancam.visao.Estabilidade
import br.luan.scancam.visao.Estabilidade.Situacao
import br.luan.scancam.visao.Imagem
import br.luan.scancam.visao.VariosItens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Estado da câmera: olha a prévia algumas vezes por segundo, desenha o que achou e decide a hora da foto.
 * [aoFotografar] guarda a imagem e devolve a frase para mostrar.
 */
class Captura(
    contexto: Context,
    private val varios: Boolean,
    private val depois: () -> String,
    private val aoFotografar: (ByteArray) -> String,
) : Camera.Ouvinte {
    private val camera = Camera(contexto, this)
    private val estabilidade = Estabilidade()

    /** Enquanto um recado importante está na tela, as dicas comuns esperam. */
    private var caladaAte = 0L
    private var pedidaEm = 0L

    var automatico = true
    var dica by mutableStateOf("")
        private set
    var contornos by mutableStateOf(emptyList<FloatArray>())
        private set
    var progresso by mutableFloatStateOf(0f)
        private set
    var proporcao by mutableFloatStateOf(4 / 3f)
        private set
    var temLuz by mutableStateOf(false)
        private set
    var luz by mutableStateOf(false)
        private set
    var fotografando by mutableStateOf(false)
        private set

    fun ligarTextura(tv: TextureView) = camera.ligarTextura(tv)

    fun iniciar() = camera.iniciar()

    fun parar() {
        camera.parar()
        fotografando = false
        contornos = emptyList()
        progresso = 0f
        estabilidade.reiniciar()
    }

    fun mudarLuz(ligada: Boolean) {
        luz = ligada
        camera.luz(ligada)
    }

    fun fotografar() {
        if (fotografando || !camera.pronta) return
        fotografando = true
        pedidaEm = SystemClock.uptimeMillis()
        estabilidade.fotografou()
        progresso = 0f
        dica = "Fotografando, mantenha firme"
        if (!camera.fotografar()) aoFalharFoto()
    }

    /** Mostra uma explicação por alguns segundos, no lugar das dicas. */
    fun explicar(texto: String) = recado(texto)

    private fun recado(texto: String) {
        dica = texto
        caladaAte = SystemClock.uptimeMillis() + 2_500
    }

    override fun aoAbrir(proporcao: Float, temLuz: Boolean) {
        this.proporcao = proporcao
        this.temLuz = temLuz
    }

    override fun aoFotografar(jpeg: ByteArray) {
        fotografando = false
        recado(aoFotografar.invoke(jpeg))
    }

    override fun aoFalharFoto() {
        if (!fotografando) return
        fotografando = false
        estabilidade.rearmar()
        recado("A foto falhou. Tente de novo.")
    }

    override fun aoFalhar(motivo: String) {
        fotografando = false
        contornos = emptyList()
        dica = motivo
    }

    /** Roda enquanto a tela existe. */
    suspend fun observar() {
        while (true) {
            delay(INTERVALO)
            if (fotografando) {
                if (SystemClock.uptimeMillis() - pedidaEm > ESPERA_DA_FOTO) aoFalharFoto()
                continue
            }
            val quadro = camera.quadro(if (varios) 400 else 320) ?: continue
            val achados =
                withContext(Dispatchers.Default) {
                    val px = Fotos.pixels(quadro)
                    if (varios) {
                        VariosItens.detectar(px, quadro.width, quadro.height)
                    } else {
                        listOfNotNull(Deteccao.detectar(Imagem.cinza(px), quadro.width, quadro.height))
                    }
                }
            quadro.recycle()
            if (!camera.pronta || fotografando) continue
            if (varios) mostrarItens(achados) else avaliar(achados.firstOrNull())
        }
    }

    private val calada get() = SystemClock.uptimeMillis() < caladaAte

    private fun mostrarItens(itens: List<FloatArray>) {
        contornos = itens
        if (calada) return
        dica =
            when (itens.size) {
                0 -> "Espalhe os itens, sem encostar um no outro"
                1 -> "1 item encontrado. Toque para fotografar."
                else -> "${itens.size} itens encontrados. Toque para fotografar."
            }
    }

    private fun avaliar(q: FloatArray?) {
        val s = estabilidade.avaliar(q)
        contornos = listOfNotNull(estabilidade.contorno)
        progresso = if (automatico) estabilidade.progresso else 0f
        if (calada) return
        dica =
            when {
                s == Situacao.PROCURANDO -> "Procurando a folha"
                !automatico -> "Folha encontrada. Toque para fotografar."
                s == Situacao.JA_FOTOGRAFADA -> depois()
                s == Situacao.ACHOU -> "Folha encontrada"
                else -> "Mantenha firme"
            }
        if (automatico && s == Situacao.PRONTA && camera.focada) fotografar()
    }

    private companion object {
        const val INTERVALO = 130L
        const val ESPERA_DA_FOTO = 8_000L
    }
}
