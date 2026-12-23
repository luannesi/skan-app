package br.luan.scancam.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.luan.familia.ActionRow
import br.luan.familia.AppDialog
import br.luan.familia.AppIcons
import br.luan.familia.AppTopBar
import br.luan.familia.BottomActions
import br.luan.familia.InlineNotice
import br.luan.familia.NoticeKind
import br.luan.familia.PrimaryButton
import br.luan.familia.SecondaryButton
import br.luan.familia.SettingsNote
import br.luan.familia.Space
import br.luan.familia.SwitchRow
import br.luan.scancam.Biblioteca
import br.luan.scancam.Modelo
import br.luan.scancam.Nuvem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date

private const val NOVO_PROJETO = "https://script.google.com/home/projects/create"

/** Configuração da cópia no Google Drive, em passos: conectar, escolher a pasta e acompanhar. */
@Composable
fun DriveScreen(modelo: Modelo, onVoltar: () -> Unit) {
    val nuvem = modelo.nuvem
    val escopo = rememberCoroutineScope()
    val enviando by nuvem.enviando.collectAsStateWithLifecycle()
    val docs by modelo.biblioteca.docs.collectAsStateWithLifecycle()

    // As preferências da cópia não são observáveis: cada mudança pede uma nova leitura.
    var leitura by remember { mutableIntStateOf(0) }
    var url by rememberSaveable { mutableStateOf("") }
    var ocupada by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var navegacao by remember { mutableStateOf<Navegacao?>(null) }
    var desconectando by rememberSaveable { mutableStateOf(false) }
    val etapa = remember(leitura, enviando, docs) { Etapa(nuvem) }

    fun pedir(acao: () -> Navegacao) {
        if (ocupada) return
        ocupada = true
        erro = null
        escopo.launch {
            try {
                navegacao = withContext(Dispatchers.IO) { acao() }
            } catch (e: Nuvem.Erro) {
                erro = e.message
            } catch (_: IOException) {
                erro = "Sem conexão. Verifique a internet e tente de novo."
            }
            ocupada = false
            leitura++
        }
    }

    fun navegar(id: String, trilha: List<String>) = pedir { Navegacao(nuvem.abrirPasta(nuvem.url, id), trilha) }

    val conectar = {
        val endereco = url.trim()
        if (Nuvem.enderecoValido(endereco)) {
            pedir {
                val raiz = nuvem.abrirPasta(endereco, "")
                nuvem.conectar(endereco)
                Navegacao(raiz, emptyList())
            }
        } else {
            erro = "Cole o endereço completo, que começa com https://script.google.com e termina em /exec."
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        AppTopBar("Cópia no Google Drive", onBack = onVoltar)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            erro?.let { InlineNotice(it, Modifier.padding(horizontal = Space.screen, vertical = Space.s), kind = NoticeKind.DANGER) }
            when {
                etapa.url.isEmpty() -> Conectar(nuvem, url, { url = it }, modelo::avisar)
                etapa.pasta.isEmpty() -> SettingsNote("Conectado. Agora escolha a pasta que vai receber as cópias.")
                else ->
                    Acompanhar(etapa, enviando, {
                        nuvem.ligar(it)
                        leitura++
                    }, {
                        nuvem.soWifi(it)
                        leitura++
                    })
            }
            if (etapa.url.isNotEmpty()) {
                if (etapa.pasta.isNotEmpty()) ActionRow("Trocar pasta", { navegar("", emptyList()) }, icon = AppIcons.Folder)
                ActionRow("Desconectar", { desconectando = true }, icon = AppIcons.X, danger = true)
            }
        }
        BottomActions {
            val (texto, acao) =
                when {
                    etapa.url.isEmpty() -> "Conectar" to conectar
                    etapa.pasta.isEmpty() -> "Escolher pasta" to { navegar("", emptyList()) }
                    else -> "Copiar agora" to { if (etapa.ligada) modelo.copiarAgora() else modelo.avisar("Ligue a cópia primeiro.") }
                }
            PrimaryButton(if (ocupada) "Aguarde" else texto, { acao() }, Modifier.weight(1f), enabled = !ocupada && !enviando)
        }
    }
    navegacao?.let { n ->
        EscolherPasta(
            n,
            onFechar = { navegacao = null },
            onAbrir = { id, trilha -> navegar(id, trilha) },
            onCriar = { nome ->
                pedir { Navegacao(nuvem.abrirPasta(nuvem.url, nuvem.criarPasta(n.pasta.id, nome)), n.trilha + n.pasta.id) }
            },
            onUsar = {
                nuvem.usarPasta(n.pasta.id, n.pasta.nome)
                navegacao = null
                leitura++
            },
        )
    }
    if (desconectando) {
        Confirmacao(
            "Desconectar do Google Drive?",
            "As cópias já feitas continuam no Drive. Para encerrar de vez, exclua também a implantação no Apps Script.",
            "Desconectar",
            { desconectando = false },
        ) {
            nuvem.desconectar()
            leitura++
        }
    }
}

/** Retrato da configuração em um momento. */
private class Etapa(n: Nuvem) {
    val url = n.url
    val pasta = n.nomeDaPasta
    val ligada = n.ligada
    val soWifi = n.soWifi
    val pendentes = n.pendentes
    val erro = n.ultimoErro
    val quando = n.ultimoEnvio
}

/** Pasta aberta e o caminho até ela. */
private class Navegacao(val pasta: Nuvem.Pasta, val trilha: List<String>)

@Composable
private fun Conectar(nuvem: Nuvem, url: String, onUrl: (String) -> Unit, avisar: (String) -> Unit) {
    val contexto = LocalContext.current
    SettingsNote(
        "Cada documento novo ou alterado é copiado para uma pasta sua, em subpastas por data. O envio passa só por um " +
            "script que roda na sua conta Google.",
    )
    val passos =
        listOf(
            "Copie o código e abra o Apps Script.",
            "Crie um projeto, apague o que estiver lá e cole o código. Salve.",
            "Toque em Implantar, Nova implantação, tipo App da Web. Em Executar como, escolha Eu. Em Quem pode acessar, " +
                "escolha Qualquer pessoa.",
            "Autorize e copie o endereço que termina em /exec.",
            "Cole o endereço aqui embaixo.",
        )
    Column(Modifier.padding(horizontal = Space.screen, vertical = Space.s), Arrangement.spacedBy(Space.m)) {
        passos.forEachIndexed { i, passo -> Text("${i + 1}. $passo", style = MaterialTheme.typography.bodyLarge) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.l)) {
            SecondaryButton("Copiar código", {
                contexto.copiarSecreto(nuvem.codigo())
                avisar("Código copiado")
            }, Modifier.weight(1f))
            SecondaryButton("Abrir o site", {
                try {
                    contexto.startActivity(Intent(Intent.ACTION_VIEW, NOVO_PROJETO.toUri()))
                } catch (_: ActivityNotFoundException) {
                    avisar("Nenhum navegador encontrado.")
                }
            }, Modifier.weight(1f))
        }
        Campo("Endereço do script", url, onUrl, dica = "https://script.google.com/macros/s/.../exec")
    }
    SettingsNote("O código contém uma chave secreta. Não compartilhe nem publique.")
}

@Composable
private fun Acompanhar(e: Etapa, enviando: Boolean, onLigar: (Boolean) -> Unit, onSoWifi: (Boolean) -> Unit) {
    SwitchRow("Copiar automaticamente", e.ligada, onLigar, summary = "Pasta ${e.pasta}")
    SwitchRow("Só no Wi-Fi", e.soWifi, onSoWifi)
    SettingsNote(
        when {
            enviando -> "Enviando"
            !e.ligada -> "Cópia desligada"
            e.pendentes > 0 -> "${documentos(e.pendentes)} na fila"
            e.quando > 0 -> "Tudo copiado em ${SimpleDateFormat("dd/MM HH:mm", Biblioteca.BRASIL).format(Date(e.quando))}"
            else -> "Tudo copiado"
        },
    )
    if (e.ligada && e.erro.isNotEmpty()) {
        InlineNotice(e.erro, Modifier.padding(horizontal = Space.screen, vertical = Space.s), kind = NoticeKind.WARNING)
    }
    SettingsNote("Excluir no app não apaga a cópia do Drive. Quem tiver acesso à pasta pode abrir os arquivos.")
}

/** Tocar entra na pasta; o botão usa a pasta aberta. */
@Composable
private fun EscolherPasta(
    n: Navegacao,
    onFechar: () -> Unit,
    onAbrir: (String, List<String>) -> Unit,
    onCriar: (String) -> Unit,
    onUsar: () -> Unit,
) {
    var nova by rememberSaveable { mutableStateOf<String?>(null) }
    val nome = nova
    if (nome != null) {
        AppDialog("Nova pasta", { nova = null }, "Criar", {
            nova = null
            onCriar(nome.trim())
        }, confirmEnabled = nome.isNotBlank()) { Campo("Nome da pasta", nome, { nova = it }) }
        return
    }
    AppDialog(n.pasta.nome, onFechar, "Usar esta pasta", onUsar) {
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            if (n.trilha.isNotEmpty()) {
                ActionRow("Pasta anterior", { onAbrir(n.trilha.last(), n.trilha.dropLast(1)) }, icon = AppIcons.ArrowLeft, inset = 0.dp)
            }
            n.pasta.dentro.forEach { p ->
                ActionRow(p.nome, { onAbrir(p.id, n.trilha + n.pasta.id) }, icon = AppIcons.Folder, inset = 0.dp)
            }
            ActionRow("Nova pasta", { nova = "Skan" }, icon = AppIcons.Plus, inset = 0.dp)
        }
    }
}

/** Copia sem mostrar o conteúdo na prévia da área de transferência. */
private fun Context.copiarSecreto(texto: String) {
    val clip = ClipData.newPlainText("Skan", texto)
    clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}
