package br.luan.scancam.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import kotlin.math.abs

/**
 * Câmera traseira: prévia em uma [TextureView] e foto em JPEG. Tudo é chamado e respondido na tela principal, menos a
 * leitura da foto.
 */
class Camera(contexto: Context, private val ouvinte: Ouvinte) {
    interface Ouvinte {
        /** Lado maior dividido pelo menor, para a prévia mostrar exatamente o que será fotografado. */
        fun aoAbrir(proporcao: Float, temLuz: Boolean)

        fun aoFotografar(jpeg: ByteArray)

        fun aoFalharFoto()

        fun aoFalhar(motivo: String)
    }

    private val gerente = contexto.getSystemService(CameraManager::class.java)
    private val principal = Handler(Looper.getMainLooper())
    private var textura: TextureView? = null
    private var fio: HandlerThread? = null
    private var mao: Handler? = null
    private var aparelho: CameraDevice? = null
    private var sessao: CameraCaptureSession? = null
    private var previa: CaptureRequest.Builder? = null
    private var leitor: ImageReader? = null
    private var tamanhoPrevia = Size(1, 1)
    private var orientacao = 90
    private var temLuz = false
    private var luz = false
    private var ativa = false
    private var abrindo = false

    @Volatile var focada = true
        private set

    val pronta: Boolean get() = sessao != null

    fun ligarTextura(tv: TextureView) {
        textura = tv
        tv.surfaceTextureListener =
            object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) = abrir()

                override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) = Unit

                override fun onSurfaceTextureDestroyed(t: SurfaceTexture) = true

                override fun onSurfaceTextureUpdated(t: SurfaceTexture) = Unit
            }
    }

    /** Copia o quadro atual da prévia, reduzido, para procurar a folha. */
    fun quadro(lado: Int): Bitmap? {
        val tv = textura?.takeIf { pronta && it.isAvailable && it.height > 0 } ?: return null
        val largura = maxOf(120, Math.round(lado * tv.width / tv.height.toFloat()))
        return tv.getBitmap(largura, lado)
    }

    fun iniciar() {
        if (ativa) return
        ativa = true
        fio = HandlerThread("camera").apply { start() }.also { mao = Handler(it.looper) }
        abrir()
    }

    fun parar() {
        ativa = false
        fechar()
        fio?.quitSafely()
        fio = null
        mao = null
    }

    private fun fechar() {
        try {
            sessao?.close()
        } catch (e: IllegalStateException) {
            Log.w(TAG, e)
        }
        aparelho?.close()
        leitor?.close()
        sessao = null
        aparelho = null
        leitor = null
        previa = null
        abrindo = false
    }

    private fun falhar(motivo: String, e: Exception? = null) {
        if (e != null) Log.e(TAG, motivo, e)
        fechar()
        ouvinte.aoFalhar(motivo)
    }

    // A tela só inicia a câmera depois de a permissão ser dada.
    @SuppressLint("MissingPermission")
    private fun abrir() {
        if (!ativa || aparelho != null || abrindo || textura?.isAvailable != true) return
        try {
            val id = gerente.cameraIdList.firstOrNull { lente(it) == CameraCharacteristics.LENS_FACING_BACK }
            if (id == null) return ouvinte.aoFalhar("Não encontrei a câmera traseira")
            val dados = gerente.getCameraCharacteristics(id)
            val mapa = dados.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            if (mapa == null) return ouvinte.aoFalhar("Não consegui abrir a câmera.")
            orientacao = dados.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            temLuz = dados.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val foto = escolher(mapa.getOutputSizes(ImageFormat.JPEG), LADO_FOTO)
            tamanhoPrevia = escolher(mapa.getOutputSizes(SurfaceTexture::class.java), LADO_PREVIA)
            ouvinte.aoAbrir(foto.width / foto.height.toFloat(), temLuz)
            leitor =
                ImageReader.newInstance(foto.width, foto.height, ImageFormat.JPEG, 2).apply {
                    setOnImageAvailableListener(::receber, mao)
                }
            abrindo = true
            gerente.openCamera(id, aoMudarAparelho, principal)
        } catch (e: CameraAccessException) {
            falhar("A câmera está em uso ou bloqueada.", e)
        } catch (e: SecurityException) {
            falhar("O Skan precisa da câmera para digitalizar", e)
        } catch (e: IllegalArgumentException) {
            falhar("Não consegui abrir a câmera.", e)
        }
    }

    private fun lente(id: String) = gerente.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)

    private val aoMudarAparelho =
        object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                abrindo = false
                if (!ativa) return camera.close()
                aparelho = camera
                comecarSessao(camera)
            }

            override fun onDisconnected(camera: CameraDevice) {
                camera.close()
                abrindo = false
                if (aparelho === camera) falhar("A câmera foi usada por outro app. Feche e abra de novo.")
            }

            override fun onError(camera: CameraDevice, error: Int) {
                camera.close()
                abrindo = false
                if (ativa) falhar("Não consegui abrir a câmera. Feche e abra de novo.")
            }
        }

    private fun comecarSessao(camera: CameraDevice) {
        val superficie = textura?.surfaceTexture ?: return
        val foto = leitor?.surface ?: return
        try {
            superficie.setDefaultBufferSize(tamanhoPrevia.width, tamanhoPrevia.height)
            val tela = Surface(superficie)
            previa = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(tela) }
            @Suppress("DEPRECATION") // a versão nova exige um Executor e não muda nada aqui
            camera.createCaptureSession(
                listOf(tela, foto),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (aparelho !== camera || !ativa) return session.close()
                        sessao = session
                        repetir()
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        if (aparelho === camera) falhar("Não consegui iniciar a câmera.")
                    }
                },
                principal,
            )
        } catch (e: CameraAccessException) {
            falhar("Não consegui iniciar a câmera.", e)
        } catch (e: IllegalStateException) {
            falhar("Não consegui iniciar a câmera.", e)
        }
    }

    private fun ajustar(b: CaptureRequest.Builder) {
        b.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
        b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
        b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
        if (temLuz) b.set(CaptureRequest.FLASH_MODE, if (luz) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF)
    }

    private fun repetir() {
        val s = sessao ?: return
        val b = previa ?: return
        try {
            ajustar(b)
            s.setRepeatingRequest(b.build(), aoVerQuadro, mao)
        } catch (e: CameraAccessException) {
            Log.e(TAG, "prévia", e)
        } catch (e: IllegalStateException) {
            Log.e(TAG, "prévia", e)
        }
    }

    private val aoVerQuadro =
        object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                val foco = result.get(CaptureResult.CONTROL_AF_STATE)
                focada =
                    foco != CaptureResult.CONTROL_AF_STATE_PASSIVE_SCAN && foco != CaptureResult.CONTROL_AF_STATE_ACTIVE_SCAN
            }
        }

    fun luz(ligada: Boolean) {
        luz = ligada
        repetir()
    }

    /** Pede uma foto. Devolve falso se a câmera ainda não está pronta. */
    fun fotografar(): Boolean {
        val s = sessao ?: return false
        val destino = leitor?.surface ?: return false
        try {
            val b = s.device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            b.addTarget(destino)
            ajustar(b)
            b.set(CaptureRequest.JPEG_ORIENTATION, orientacao)
            b.set(CaptureRequest.JPEG_QUALITY, 95.toByte())
            s.capture(b.build(), aoFalharFoto, mao)
            return true
        } catch (e: CameraAccessException) {
            Log.e(TAG, "foto", e)
        } catch (e: IllegalStateException) {
            Log.e(TAG, "foto", e)
        }
        return false
    }

    private val aoFalharFoto =
        object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) {
                principal.post { ouvinte.aoFalharFoto() }
            }
        }

    private fun receber(r: ImageReader) {
        val jpeg =
            try {
                r.acquireNextImage()?.use { imagem ->
                    val b = imagem.planes[0].buffer
                    ByteArray(b.remaining()).also(b::get)
                }
            } catch (e: IllegalStateException) {
                Log.w(TAG, e)
                null
            }
        if (jpeg != null) principal.post { ouvinte.aoFotografar(jpeg) }
    }

    private companion object {
        const val TAG = "Skan"
        const val LADO_FOTO = 4700
        const val LADO_PREVIA = 1440

        /** Maior tamanho 4:3 com o lado maior até o limite; se não houver, o maior de qualquer proporção. */
        fun escolher(tamanhos: Array<Size>, limite: Int): Size {
            val cabem = tamanhos.filter { it.width in it.height..limite }
            val quatroPorTres = cabem.filter { abs(it.width / it.height.toFloat() - 4 / 3f) < .03f }
            return quatroPorTres.ifEmpty { cabem }.maxByOrNull { it.width.toLong() * it.height } ?: tamanhos[0]
        }
    }
}
