package br.luan.scancam.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.luan.familia.AppFilterChip
import br.luan.familia.AppIcons
import br.luan.familia.AppTopBar
import br.luan.familia.BottomActions
import br.luan.familia.Familia
import br.luan.familia.IconAction
import br.luan.familia.PrimaryButton
import br.luan.familia.Space
import br.luan.scancam.Fotos
import br.luan.scancam.Modelo
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/** Confere os itens achados em cada foto de mesa, uma foto por vez, e separa cada um em sua própria imagem. */
@Composable
fun RevisaoScreen(modelo: Modelo, rota: Rota, onTrocar: (Rota) -> Unit, onVoltar: () -> Unit) {
    val fotos = rota.fotos
    val ui by modelo.ui.collectAsStateWithLifecycle()
    var atual by rememberSaveable { mutableIntStateOf(0) }
    var total by rememberSaveable { mutableIntStateOf(0) }
    var unico by rememberSaveable { mutableStateOf(rota.doc) }
    var foto by remember { mutableStateOf<Bitmap?>(null) }
    var separando by remember { mutableStateOf(false) }
    val area = remember { EstadoArea() }
    val escopo = rememberCoroutineScope()

    var saindo by rememberSaveable { mutableStateOf(false) }

    fun terminar() {
        val alvo = unico
        if (alvo != null) onTrocar(Rota(Tela.DOCUMENTO, alvo)) else onVoltar()
        if (total > 0) modelo.avisar(if (total == 1) "1 item salvo" else "$total itens salvos")
    }

    fun proxima() {
        foto = null
        area.trocar(emptyList())
        atual++
        if (atual >= fotos.size) terminar()
    }

    LaunchedEffect(atual) {
        val f = fotos.getOrNull(atual)?.let(::File) ?: return@LaunchedEffect
        val aberta =
            modelo.motor.naFila {
                try {
                    val grande = Fotos.abrir(f, 2000)
                    val b = Fotos.reduzir(grande, 1600)
                    if (b !== grande) grande.recycle()
                    b to Fotos.detectarVarios(b)
                } catch (e: IOException) {
                    Log.w("Skan", "revisão", e)
                    null
                }
            }
        if (aberta == null) {
            modelo.avisar("Não consegui abrir uma das fotos.")
            proxima()
        } else {
            foto = aberta.first
            area.trocar(aberta.second)
        }
    }

    fun separar() {
        if (separando || foto == null) return
        val itens = area.itens.toList()
        // Uma foto sem itens é só pulada.
        if (itens.isEmpty()) return proxima()
        separando = true
        area.ativo = -1
        escopo.launch {
            val f = File(fotos[atual])
            try {
                val alvo = rota.doc ?: unico.takeIf { ui.juntos }
                val d = modelo.motor.separar(f, itens, alvo, ui.juntos)
                if (rota.doc == null) unico = d
                f.delete()
                total += itens.size
                proxima()
            } catch (e: IOException) {
                Log.e("Skan", "separar", e)
                modelo.avisar("Não consegui separar os itens. Verifique o espaço livre.")
            }
            separando = false
        }
    }

    val sair = { if (area.ativo >= 0) area.ativo = -1 else saindo = true }
    BackHandler { sair() }
    if (saindo) {
        val salvos = if (total > 0) " Os itens já separados continuam salvos." else ""
        Confirmacao(
            "Descartar as fotos?",
            "As fotos que faltam revisar serão apagadas.$salvos",
            "Descartar",
            { saindo = false },
            ::terminar,
        )
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        AppTopBar(if (fotos.size > 1) "Foto ${minOf(atual + 1, fotos.size)} de ${fotos.size}" else "Revisar", onBack = sair) {
            if (foto != null && !separando) {
                if (area.ativo >= 0) {
                    IconAction(AppIcons.Trash2, "Remover o item ${area.ativo + 1}", {
                        val i = area.ativo
                        area.ativo = -1
                        area.itens.removeAt(i)
                    }, tint = Familia.tokens.danger)
                } else {
                    IconAction(AppIcons.Plus, "Adicionar item", {
                        area.itens += floatArrayOf(.3f, .3f, .7f, .3f, .7f, .6f, .3f, .6f)
                        area.ativo = area.itens.lastIndex
                    })
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { foto?.let { Area(it, area, Modifier.fillMaxSize(), varios = true) } }
        Dica(
            when {
                separando -> "Separando os itens"
                foto == null -> "Procurando os itens"
                area.itens.isEmpty() -> "Nenhum item encontrado. Use o botão de mais para marcar um."
                area.ativo >= 0 -> "Arraste os cantos para ajustar"
                else -> "Toque em um item para ajustar ou remover"
            },
        )
        if (rota.doc == null) {
            Row(Modifier.padding(horizontal = Space.screen), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                AppFilterChip(!ui.juntos, "Itens separados", { modelo.juntos(false) })
                AppFilterChip(ui.juntos, "Um só documento", { modelo.juntos(true) })
            }
        }
        BottomActions {
            val n = area.itens.size
            PrimaryButton(
                when {
                    foto == null -> "Aguarde"
                    n == 0 -> "Pular esta foto"
                    n == 1 -> "Separar 1 item"
                    else -> "Separar $n itens"
                },
                ::separar,
                Modifier.weight(1f),
                enabled = foto != null && !separando,
            )
        }
    }
}
