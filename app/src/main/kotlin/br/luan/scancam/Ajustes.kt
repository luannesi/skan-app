package br.luan.scancam

import android.content.Context
import androidx.core.content.edit
import br.luan.familia.AppMode
import br.luan.familia.ThemeMode

/** O que muda em cada modo, em uma frase. */
val AppMode.resumo: String
    get() =
        when (this) {
            AppMode.ULTRA -> "Digitalizar uma folha e compartilhar o PDF."
            AppMode.MINIMAL -> "Digitalizar, separar vários itens, ajustar e compartilhar."
            AppMode.FULL -> "Tudo: pastas, etiquetas, impressão, câmera manual e cópia no Drive."
        }

/** Preferências do app, no mesmo arquivo das versões anteriores. */
class Ajustes(private val contexto: Context) {
    private val p = contexto.applicationContext.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    /** Gravado na primeira leitura, para uma atualização futura não mudar o modo de ninguém. */
    var modo: AppMode
        get() = AppMode.parse(p.getString("modo", null)) ?: AppMode.initial(contexto).also { modo = it }
        set(v) = p.edit { putString("modo", v.name) }

    var tema: ThemeMode
        get() = ThemeMode.entries.firstOrNull { it.name == p.getString("tema", null) } ?: ThemeMode.SYSTEM
        set(v) = p.edit { putString("tema", v.name) }

    /** A câmera fotografa sozinha quando a folha está parada. */
    var automatico: Boolean
        get() = p.getBoolean("automatico", true)
        set(v) = p.edit { putBoolean("automatico", v) }

    /** Os itens de uma mesa viram páginas de um só documento. */
    var juntos: Boolean
        get() = p.getBoolean("juntos", false)
        set(v) = p.edit { putBoolean("juntos", v) }

    /** A permissão da câmera já foi pedida alguma vez. */
    var pediuCamera: Boolean
        get() = p.getBoolean("pediu", false)
        set(v) = p.edit { putBoolean("pediu", v) }
}
