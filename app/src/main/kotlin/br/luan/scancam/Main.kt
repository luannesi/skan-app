package br.luan.scancam

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.luan.familia.Familia
import br.luan.familia.FamiliaTheme
import br.luan.familia.isDark
import br.luan.scancam.ui.SkanApp

class Main : ComponentActivity() {
    private val modelo: Modelo by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Voltando de um encerramento pelo sistema, as fotos em revisão ainda são necessárias.
        if (savedInstanceState == null) {
            modelo.limpar()
            lerPedido(intent)
        }
        setContent {
            val ui by modelo.ui.collectAsStateWithLifecycle()
            FamiliaTheme(dark = ui.tema.isDark()) {
                Surface(Modifier.fillMaxSize(), color = Familia.tokens.bg) { SkanApp(modelo) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        lerPedido(intent)
    }

    private fun lerPedido(pedido: Intent?) {
        when (pedido?.action) {
            DIGITALIZAR -> modelo.pedirCamera(true)
            Intent.ACTION_SEND ->
                modelo.receber(listOfNotNull(IntentCompat.getParcelableExtra(pedido, Intent.EXTRA_STREAM, Uri::class.java)))
            Intent.ACTION_SEND_MULTIPLE ->
                modelo.receber(IntentCompat.getParcelableArrayListExtra(pedido, Intent.EXTRA_STREAM, Uri::class.java).orEmpty())
        }
    }

    override fun onResume() {
        super.onResume()
        modelo.aoAbrir()
    }

    override fun onPause() {
        super.onPause()
        modelo.aoSair()
    }

    /** Na câmera, os botões de volume fotografam. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val disparar = modelo.disparador
        val volume = keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if (!volume || disparar == null) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) disparar()
        return true
    }

    companion object {
        /** Pedido do widget: abrir direto na câmera. */
        const val DIGITALIZAR = "br.luan.scancam.DIGITALIZAR"
    }
}
