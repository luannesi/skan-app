package br.luan.scancam

import android.content.Context
import android.content.Intent
import br.luan.familia.QuickWidget

/** Widget "Digitalizar": um toque abre a câmera, sem passar pela lista. */
class DigitalizarWidget : QuickWidget(R.drawable.widget_digitalizar) {
    override fun target(context: Context, widgetId: Int): Intent =
        Intent(context, Main::class.java)
            .setAction(Main.DIGITALIZAR)
            // Com o app já aberto, usa a mesma tela em vez de abrir outra por cima.
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    override fun description(context: Context, widgetId: Int): String = context.getString(R.string.digitalizar)
}
