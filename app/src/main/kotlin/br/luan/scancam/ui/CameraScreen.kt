package br.luan.scancam.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.luan.familia.AppFilterChip
import br.luan.familia.AppIcons
import br.luan.familia.AppTopBar
import br.luan.familia.Familia
import br.luan.familia.FilterRow
import br.luan.familia.IconAction
import br.luan.familia.PrimaryButton
import br.luan.familia.QuietButton
import br.luan.familia.Size
import br.luan.familia.Space
import br.luan.scancam.Modelo
import kotlinx.coroutines.launch

/**
 * Câmera. Uma folha: mostra a borda ao vivo e fotografa sozinha quando ela está parada, página após página. Vários
 * itens: cada foto é uma mesa, quantas forem precisas, e a revisão vem no fim.
 */
@Composable
fun CameraScreen(modelo: Modelo, rota: Rota, onTrocar: (Rota) -> Unit, onVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val ui by modelo.ui.collectAsStateWithLifecycle()
    var doc by rememberSaveable { mutableStateOf(rota.doc) }
    var salvas by rememberSaveable { mutableStateOf(0) }
    var mesas by rememberSaveable { mutableStateOf(emptyList<String>()) }

    // "Sem reflexo": as fotos se acumulam até a pessoa juntar, e viram uma página só.
    var semReflexo by rememberSaveable { mutableStateOf(false) }
    var mesma by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var permitida by remember { mutableStateOf(temPermissao(contexto)) }
    val escopo = rememberCoroutineScope()
    val clarao = remember { Animatable(0f) }
    val haptico = LocalHapticFeedback.current

    val captura =
        remember {
            Captura(
                contexto,
                rota.varios,
                depois = {
                    if (mesma.isEmpty()) "Vire para a próxima página ou conclua" else "Incline o celular para outra foto ou toque em Juntar"
                },
            ) { jpeg ->
                val ok =
                    runCatching {
                        if (rota.varios) {
                            val f = modelo.motor.novaFotoVarios()
                            f.writeBytes(jpeg)
                            mesas = mesas + f.path
                        } else if (semReflexo) {
                            val f = modelo.motor.novaFotoVarios()
                            f.writeBytes(jpeg)
                            mesma = mesma + f.path
                        } else {
                            val alvo = doc ?: modelo.biblioteca.criar().also { doc = it }
                            modelo.motor.guardar(alvo, jpeg)
                            salvas++
                        }
                    }.isSuccess
                if (ok) {
                    escopo.launch {
                        clarao.snapTo(.5f)
                        clarao.animateTo(0f)
                    }
                }
                val n = if (rota.varios) mesas.size else salvas
                when {
                    !ok -> "Sem espaço para salvar a foto"
                    semReflexo && mesma.size == 1 -> "Foto 1. Incline um pouco o celular e fotografe a mesma folha."
                    semReflexo -> "${mesma.size} fotos. Tire mais ou toque em Juntar."
                    rota.varios -> (if (n == 1) "1 foto" else "$n fotos") + ". Troque os itens e fotografe de novo, ou revise."
                    else -> (if (n == 1) "Página salva" else "$n páginas salvas") + ". Vire para a próxima ou conclua."
                }
            }
        }
    // No Pro a pessoa escolhe; nos outros modos a câmera é sempre automática.
    captura.automatico = !ui.modo.isFull || ui.automatico

    fun juntar() {
        if (mesma.isEmpty()) return
        val alvo = doc ?: modelo.biblioteca.criar().also { doc = it }
        modelo.juntar(mesma, alvo)
        mesma = emptyList()
        salvas++
    }

    val concluir = {
        if (!captura.fotografando) juntar()
        val alvo = doc
        when {
            captura.fotografando -> Unit
            rota.varios && mesas.isNotEmpty() -> onTrocar(Rota(Tela.REVISAO, rota.doc, fotos = mesas))
            !rota.varios && salvas > 0 && alvo != null -> onTrocar(Rota(Tela.DOCUMENTO, alvo))
            else -> onVoltar()
        }
    }
    BackHandler { concluir() }

    val pedir =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            modelo.pediuCamera = true
            permitida = it
        }
    val pedirCamera = { pedir.launch(Manifest.permission.CAMERA) }
    LaunchedEffect(Unit) { if (!permitida && !modelo.pediuCamera) pedirCamera() }
    // Depois de duas recusas o Android não pergunta mais: só as configurações resolvem.
    val abrirConfiguracoes = {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexto.packageName, null))
        contexto.startActivity(i)
    }

    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        modelo.disparador = captura::fotografar
        onDispose {
            view.keepScreenOn = false
            modelo.disparador = null
        }
    }
    LifecycleResumeEffect(permitida) {
        permitida = temPermissao(contexto)
        if (permitida) captura.iniciar()
        onPauseOrDispose { captura.parar() }
    }
    LaunchedEffect(captura) { captura.observar() }
    LaunchedEffect(captura.fotografando) { if (captura.fotografando) haptico.performHapticFeedback(HapticFeedbackType.LongPress) }

    val importar =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (rota.varios) {
                modelo.separarDaGaleria(uris) { onTrocar(Rota(Tela.REVISAO, rota.doc, fotos = mesas + it)) }
            } else if (semReflexo) {
                modelo.juntarDaGaleria(uris, doc) { onTrocar(Rota(Tela.DOCUMENTO, it)) }
            } else {
                modelo.importar(uris, doc) { onTrocar(Rota(Tela.DOCUMENTO, it)) }
            }
        }

    Column(Modifier.fillMaxSize().background(Color.Black), horizontalAlignment = Alignment.CenterHorizontally) {
        AppTopBar(if (rota.varios) "Vários itens" else "Digitalizar", onBack = concluir, backLabel = "Fechar a câmera") {
            if (captura.temLuz) {
                val ligada = captura.luz
                IconAction(
                    if (ligada) AppIcons.Zap else AppIcons.ZapOff,
                    if (ligada) "Desligar a luz" else "Ligar a luz",
                    { captura.mudarLuz(!ligada) },
                    tint = if (ligada) Familia.tokens.accent else Familia.tokens.text2,
                )
            }
        }
        if (!ui.modo.isUltra && !rota.varios) {
            FilterRow(Modifier.fillMaxWidth()) {
                AppFilterChip(semReflexo, "Sem reflexo", {
                    juntar()
                    semReflexo = !semReflexo
                    captura.explicar(
                        if (semReflexo) "Tire 3 ou mais fotos da mesma folha, mudando um pouco o ângulo" else "Procurando a folha",
                    )
                })
                if (ui.modo.isFull) AppFilterChip(ui.automatico, "Automática", { modelo.automatico(!ui.automatico) })
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (permitida) {
                Box(Modifier.aspectRatio(1 / captura.proporcao)) {
                    AndroidView({ TextureView(it).also(captura::ligarTextura) }, Modifier.fillMaxSize())
                    Contornos(captura.contornos, captura.progresso, clarao.value)
                }
            } else {
                Column(Modifier.padding(Space.screen), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "O Skan precisa da câmera para digitalizar.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Familia.tokens.text,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = Space.l),
                    )
                    PrimaryButton("Permitir câmera", if (modelo.pediuCamera) abrirConfiguracoes else pedirCamera)
                }
            }
        }
        Text(
            if (permitida) captura.dica else "",
            style = MaterialTheme.typography.bodyLarge,
            color = Familia.tokens.text,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .padding(horizontal = Space.screen, vertical = Space.s)
                    .semantics { liveRegion = LiveRegionMode.Polite },
        )
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = Space.l, end = Space.l, bottom = Space.xl),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (!ui.modo.isUltra) IconAction(AppIcons.Images, "Importar da galeria", { importar.launch(IMAGENS) })
            }
            Disparo(permitida && !captura.fotografando, captura::fotografar)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                when {
                    mesma.isNotEmpty() ->
                        QuietButton("Juntar (${mesma.size})", {
                            juntar()
                            captura.explicar("Juntando. Já pode passar para a próxima folha.")
                        })
                    mesas.isNotEmpty() -> QuietButton("Revisar (${mesas.size})", concluir)
                    salvas > 0 -> QuietButton("Concluir ($salvas)", concluir)
                }
            }
        }
    }
}

private fun temPermissao(contexto: android.content.Context) =
    ContextCompat.checkSelfPermission(contexto, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Bordas achadas. O preenchimento cresce até a foto automática. */
@Composable
private fun Contornos(itens: List<FloatArray>, progresso: Float, clarao: Float) {
    val cor = Familia.tokens.accent
    Canvas(Modifier.fillMaxSize()) {
        for (q in itens) {
            val p = Path()
            for (i in 0 until 4) {
                val x = q[2 * i] * size.width
                val y = q[2 * i + 1] * size.height
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, cor, alpha = .1f + .25f * progresso)
            drawPath(p, cor, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
        }
        if (clarao > 0) drawRect(Color.White, Offset.Zero, alpha = clarao)
    }
}

@Composable
private fun Disparo(ativo: Boolean, onClick: () -> Unit) {
    val toque = remember { MutableInteractionSource() }
    val apertado by toque.collectIsPressedAsState()
    val cor = if (ativo) Familia.tokens.text else Familia.tokens.borderStrong
    Box(
        Modifier
            .size(72.dp)
            .clip(CircleShape)
            .border(3.dp, cor, CircleShape)
            .clickable(toque, indication = null, enabled = ativo, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Fotografar" }
            .padding(if (apertado) Space.m else Space.s)
            .background(cor, CircleShape)
            .size(Size.touch),
    )
}
