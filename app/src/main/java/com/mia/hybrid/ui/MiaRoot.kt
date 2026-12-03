package com.mia.hybrid.ui

import android.app.ActivityManager
import android.app.DownloadManager
import android.os.Environment
import java.io.File
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mia.hybrid.BuildConfig
import com.mia.hybrid.data.ChatStore
import com.mia.hybrid.data.formatBytes
import com.mia.hybrid.data.LocalModel
import com.mia.hybrid.data.LocalModelStore
import com.mia.hybrid.data.StoredMessage
import com.mia.hybrid.runtime.LocalRuntimeFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

private enum class MiaTab(val label: String) {
    HOME("Início"), CHAT("Chat"), MODELS("Modelos"), LIBRARY("Biblioteca")
}

@Composable
fun MiaRoot(context: Context) {
    val prefs = remember { context.getSharedPreferences("mia_app", Context.MODE_PRIVATE) }
    var showIntro by remember { mutableStateOf(!prefs.getBoolean("intro_09_seen", false)) }
    var introVisible by remember { mutableStateOf(false) }
    var acceptedInitialTerms by remember { mutableStateOf(prefs.getBoolean("terms_v1", false)) }
    if (!acceptedInitialTerms) {
        InitialTermsScreen(onAccept = {
            prefs.edit().putBoolean("terms_v1", true).apply()
            acceptedInitialTerms = true
        })
        return
    }

    LaunchedEffect(showIntro) {
        if (showIntro) { introVisible = true; delay(2400); introVisible = false; delay(450); prefs.edit().putBoolean("intro_09_seen", true).apply(); showIntro = false }
    }
    val modelStore = remember { LocalModelStore(context) }
    val chatStore = remember { ChatStore(context) }
    val localRuntime = remember { LocalRuntimeFactory.create() }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(MiaTab.HOME) }
    var showSettings by remember { mutableStateOf(false) }
    var showExternalTerms by remember { mutableStateOf(false) }
    var showDownloadConsent by remember { mutableStateOf(false) }
    var pendingCatalogDownload by remember { mutableStateOf<CatalogEntry?>(null) }
    var showImportTerms by remember { mutableStateOf(false) }
    var externalUrl by remember { mutableStateOf("https://") }
    var pendingMessage by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var chatStatus by remember { mutableStateOf("Pronto para conversar") }
    var importedStatus by remember { mutableStateOf("") }
    var activeLocalModel by remember { mutableStateOf<LocalModel?>(null) }
    var loadingModelId by remember { mutableStateOf<String?>(null) }
    var models by remember { mutableStateOf(modelStore.all()) }
    var catalogDownloadId by remember { mutableStateOf<Long?>(null) }
    var catalogDownloadProgress by remember { mutableIntStateOf(0) }
    var catalogDownloadText by remember { mutableStateOf("") }
    var catalogDownloadActive by remember { mutableStateOf(false) }
    val messages = remember { mutableStateListOf<StoredMessage>().apply { addAll(chatStore.latest()) } }
    val keyboard = LocalSoftwareKeyboardController.current

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) pendingMessage = spoken
    }
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                importedStatus = "Importando e verificando arquivo..."
                try {
                    val imported = withContext(Dispatchers.IO) { modelStore.importModel(uri) }
                    try {
                        if (localRuntime.isAvailable) localRuntime.validateModel(imported.absolutePath)
                    } catch (validationError: Exception) {
                        modelStore.delete(imported)
                        throw validationError
                    }
                    models = modelStore.all()
                    importedStatus = if (localRuntime.isAvailable) {
                        "${imported.displayName}: estrutura GGUF reconhecida. Carregue o modelo na Biblioteca para testar a inferência offline."
                    } else {
                        "${imported.displayName}: GGUF importado. Este aparelho não oferece a arquitetura ARM64 necessária para executar o motor local."
                    }
                } catch (error: Exception) {
                    importedStatus = error.message ?: "Falha ao importar o arquivo."
                }
            }
        }
    }


    fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale com a MIA")
        }
        try {
            voiceLauncher.launch(intent)
        } catch (_: Exception) {
            chatStatus = "Reconhecimento de voz indisponível neste aparelho."
        }
    }

    fun sendMessage(text: String) {
        if (text.isBlank() || busy) return
        val clean = text.trim()
        pendingMessage = ""
        keyboard?.hide()
        chatStore.add("user", clean)
        messages += StoredMessage(id = System.currentTimeMillis() * 10, role = "user", content = clean, createdAt = System.currentTimeMillis())
        busy = true
        chatStatus = "Preparando execução local..."
        scope.launch {
            try {
                val localModel = activeLocalModel
                if (localModel != null && localRuntime.isAvailable) {
                    chatStatus = "Executando no aparelho • ${localModel.displayName}"
                    val assistantId = System.currentTimeMillis() * 10 + 1
                    messages += StoredMessage(id = assistantId, role = "assistant", content = "", createdAt = System.currentTimeMillis())
                    val priorContext = chatStore.latest().dropLast(1).takeLast(12).joinToString("\n") { message ->
                        val role = if (message.role == "user") "Usuário" else "Assistente"
                        "$role: ${message.content}"
                    }
                    val localPrompt = if (priorContext.isBlank()) clean else "Contexto da conversa anterior:\n$priorContext\n\nMensagem atual do usuário:\n$clean"
                    val response = StringBuilder()
                    localRuntime.sendUserPrompt(localPrompt).flowOn(Dispatchers.Default).collect { token ->
                        response.append(token)
                        val index = messages.indexOfFirst { it.id == assistantId }
                        if (index >= 0) messages[index] = messages[index].copy(content = response.toString())
                    }
                    chatStore.add("assistant", response.toString())
                    chatStatus = "Resposta local • offline"
                } else {
                    error(if (!localRuntime.isAvailable) "Este aparelho não oferece suporte ARM64 ao motor local desta versão." else "Nenhum modelo local está carregado. Abra Biblioteca e carregue um modelo GGUF compatível.")
                }
            } catch (error: Exception) {
                val textError = error.message ?: "Não foi possível concluir a geração local."
                chatStore.add("assistant", textError)
                messages += StoredMessage(id = System.currentTimeMillis() * 10 + 1, role = "assistant", content = textError, createdAt = System.currentTimeMillis())
                chatStatus = "Geração interrompida"
            } finally {
                busy = false
            }
        }
    }

    fun startCatalogDownload(entry: CatalogEntry) {
        if (catalogDownloadActive) return
        scope.launch {
            catalogDownloadActive = true
            catalogDownloadProgress = 0
            catalogDownloadText = "Preparando download de ${entry.name}..."
            try {
                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val fileName = entry.fileName
                val request = DownloadManager.Request(Uri.parse(entry.url))
                    .setTitle("MIA • ${entry.name}")
                    .setDescription("Baixando modelo GGUF")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setAllowedOverMetered(true)
                    .setAllowedOverRoaming(false)
                    .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                val id = manager.enqueue(request)
                catalogDownloadId = id
                catalogDownloadText = "Baixando ${entry.name}..."
                var finished = false
                var lastBytes = 0L
                var lastAt = System.currentTimeMillis()
                while (!finished && catalogDownloadId == id) {
                    val query = DownloadManager.Query().setFilterById(id)
                    manager.query(query)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                            val bytesIndex = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                            val totalIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                            val status = cursor.getInt(statusIndex)
                            val bytes = cursor.getLong(bytesIndex)
                            val total = cursor.getLong(totalIndex)
                            if (total > 0L) catalogDownloadProgress = ((bytes * 100L) / total).toInt().coerceIn(0, 100)
                            val now = System.currentTimeMillis()
                            val elapsed = ((now - lastAt).coerceAtLeast(1L)) / 1000.0
                            val speed = ((bytes - lastBytes).coerceAtLeast(0L) / elapsed).toLong()
                            val remaining = if (speed > 0L && total > bytes) (total - bytes) / speed else -1L
                            val eta = if (remaining >= 0L) " • faltam ${remaining / 60}m ${remaining % 60}s" else ""
                            val speedLabel = if (speed > 0L) " • ${formatBytes(speed)}/s" else ""
                            catalogDownloadText = if (total > 0L) "Baixando ${entry.name}: ${formatBytes(bytes)} / ${formatBytes(total)}$speedLabel$eta" else "Baixando ${entry.name}: ${formatBytes(bytes)}$speedLabel"
                            if (now - lastAt >= 900L) { lastBytes = bytes; lastAt = now }
                            when (status) {
                                DownloadManager.STATUS_SUCCESSFUL -> finished = true
                                DownloadManager.STATUS_FAILED -> error("O servidor ou a conexão interrompeu o download. Tente novamente.")
                                DownloadManager.STATUS_PAUSED -> catalogDownloadText = "Download pausado pelo Android. Aguardando retomada..."
                            }
                        } else error("O Android não encontrou o download.")
                    }
                    if (!finished) delay(700)
                }
                if (catalogDownloadId == id) {
                    val downloaded = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
                    require(downloaded.isFile && downloaded.length() > 0) { "O arquivo baixado não foi encontrado." }
                    catalogDownloadText = "Verificando GGUF e importando para a biblioteca..."
                    val imported = withContext(Dispatchers.IO) { modelStore.importDownloaded(downloaded) }
                    downloaded.delete()
                    models = modelStore.all()
                    importedStatus = "Modelo ${imported.displayName} baixado, validado e adicionado à Biblioteca."
                    catalogDownloadProgress = 100
                    catalogDownloadText = "Concluído: ${imported.displayName}"
                }
            } catch (error: Exception) {
                catalogDownloadText = error.message ?: "Falha no download."
            } finally {
                catalogDownloadActive = false
                catalogDownloadId = null
            }
        }
    }

    fun cancelCatalogDownload() {
        catalogDownloadId?.let { id ->
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.remove(id)
        }
        catalogDownloadId = null
        catalogDownloadActive = false
        catalogDownloadText = "Download cancelado."
    }

    fun acceptImportTerms() {
        showImportTerms = false
        modelPicker.launch(arrayOf("application/octet-stream", "application/zip", "application/x-zip-compressed", "*/*"))
    }

    Box(Modifier.fillMaxSize().background(MiaBackground)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            MiaTopBar(tab = tab, onSettings = { showSettings = true })
            Box(Modifier.weight(1f)) {
                when (tab) {
                    MiaTab.HOME -> HomeScreen(
                        modelCount = models.size,
                        onOpenChat = { tab = MiaTab.CHAT },
                        onOpenModels = { tab = MiaTab.MODELS },
                        onVoice = { startVoice() }
                    )
                    MiaTab.CHAT -> ChatScreen(
                        messages = messages,
                        input = pendingMessage,
                        onInput = { pendingMessage = it },
                        onSend = { sendMessage(pendingMessage) },
                        onVoice = { startVoice() },
                        busy = busy,
                        status = chatStatus,
                        importedModels = models,
                        activeModelName = activeLocalModel?.displayName
                    )
                    MiaTab.MODELS -> ModelsScreen(
                        models = models,
                        externalUrl = externalUrl,
                        onExternalUrl = { externalUrl = it },
                        onOpenExternal = { showExternalTerms = true },
                        onImport = { showImportTerms = true },
                        onLibrary = { tab = MiaTab.LIBRARY },
                        importedStatus = importedStatus,
                        downloadText = catalogDownloadText,
                        downloadProgress = catalogDownloadProgress,
                        downloading = catalogDownloadActive,
                        onDownload = { pendingCatalogDownload = it; showDownloadConsent = true },
                        onCancelDownload = { cancelCatalogDownload() }
                    )
                    MiaTab.LIBRARY -> LibraryScreen(
                        models = models,
                        importedStatus = importedStatus,
                        runtimeAvailable = localRuntime.isAvailable,
                        activeModelId = activeLocalModel?.id,
                        loadingModelId = loadingModelId,
                        onImport = { showImportTerms = true },
                        onLoadModel = { model ->
                            if (loadingModelId == null) scope.launch {
                                loadingModelId = model.id
                                importedStatus = "Verificando ${model.displayName}..."
                                chatStatus = "Preparando carregamento local..."
                                try {
                                    require(localRuntime.isAvailable) {
                                        "O motor local não está disponível para esta arquitetura Android. É necessário ARM64 (arm64-v8a)."
                                    }
                                    require(withContext(Dispatchers.IO) { modelStore.verifyIntegrity(model) }) {
                                        "A verificação SHA-256 falhou. O arquivo pode estar incompleto ou alterado. Remova e importe novamente."
                                    }
                                    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                                    val memoryInfo = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
                                    val modelBytes = model.sizeBytes
                                    val minimumFree = maxOf(384L * 1024L * 1024L, (modelBytes * 0.45).toLong())
                                    require(memoryInfo.availMem >= minimumFree) {
                                        "Pouca memória livre para carregar este modelo. Livre agora: ${memoryInfo.availMem / (1024L * 1024L)} MB. Feche outros aplicativos ou escolha um GGUF menor/mais quantizado."
                                    }
                                    chatStatus = "Carregando ${model.displayName} na memória..."
                                    importedStatus = "Carregando modelo. Isso pode levar alguns minutos; não feche a MIA."
                                    localRuntime.destroy()
                                    localRuntime.loadModel(model.absolutePath)
                                    activeLocalModel = model
                                    importedStatus = "Modelo carregado com sucesso. A inferência será executada neste aparelho."
                                    chatStatus = "Modelo local ativo: ${model.displayName}"
                                    tab = MiaTab.CHAT
                                } catch (error: Throwable) {
                                    val detail = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
                                    importedStatus = "Falha ao carregar ${model.displayName}: $detail"
                                    chatStatus = "Falha ao carregar modelo local"
                                } finally {
                                    loadingModelId = null
                                }
                            }
                        },
                        onDelete = { model ->
                            scope.launch {
                                if (activeLocalModel?.id == model.id) {
                                    runCatching { localRuntime.destroy() }
                                    activeLocalModel = null
                                }
                                modelStore.delete(model)
                                models = modelStore.all()
                                importedStatus = "Modelo removido do armazenamento da MIA."
                            }
                        }
                    )
                }
            }
            MiaBottomBar(selected = tab, onSelect = { tab = it })
        }

        if (showSettings) {
            SettingsDialog(
                context = context,
                onDismiss = { showSettings = false },
                onClearHistory = {
                    chatStore.clear()
                    messages.clear()
                }
            )
        }
        if (showDownloadConsent && pendingCatalogDownload != null) {
            CatalogDownloadConsentDialog(
                entry = pendingCatalogDownload!!,
                onDismiss = { showDownloadConsent = false; pendingCatalogDownload = null },
                onAccept = {
                    val selected = pendingCatalogDownload
                    showDownloadConsent = false
                    pendingCatalogDownload = null
                    if (selected != null) startCatalogDownload(selected)
                }
            )
        }
        if (showExternalTerms) {
            ExternalModelConsentDialog(
                url = externalUrl,
                onDismiss = { showExternalTerms = false },
                onAccept = {
                    showExternalTerms = false
                    try {
                        val parsed = Uri.parse(externalUrl.trim())
                        require(parsed.scheme == "https" && !parsed.host.isNullOrBlank()) { "Informe um endereço HTTPS válido do criador do modelo." }
                        context.startActivity(Intent(Intent.ACTION_VIEW, parsed))
                    } catch (error: Exception) {
                        importedStatus = error.message ?: "Não foi possível abrir o endereço."
                    }
                }
            )
        }
        if (showImportTerms) {
            ImportConsentDialog(
                onDismiss = { showImportTerms = false },
                runtimeAvailable = localRuntime.isAvailable,
                onAccept = { acceptImportTerms() }
            )
        }
        if (importedStatus.isNotBlank()) {
            // Status is also visible inline on the Models/Library screens; no transient Snackbar dependency.
        }
        AnimatedVisibility(visible = showIntro && introVisible, enter = fadeIn() + scaleIn(initialScale = 0.94f), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(MiaBackground), contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(id = com.mia.hybrid.R.drawable.mia_cover),
                    contentDescription = "MIA Hybrid Local AI • SM Web Solutions",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(10.dp).graphicsLayer { alpha = 0.98f }
                )
            }
        }
    }
}

@Composable
private fun MiaTopBar(tab: MiaTab, onSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Color(0xCC0B1424)).padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MiaLogo(Modifier.size(42.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("MIA Local", color = MiaText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(tab.label, color = MiaMuted, fontSize = 11.sp)
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Default.Settings, contentDescription = "Configurações", tint = MiaMuted)
        }
    }
}

@Composable
private fun MiaBottomBar(selected: MiaTab, onSelect: (MiaTab) -> Unit) {
    NavigationBar(containerColor = Color(0xCC111D30), contentColor = MiaText, tonalElevation = 12.dp) {
        val icons = listOf(Icons.Default.Home, Icons.Default.ChatBubbleOutline, Icons.Default.AutoAwesome, Icons.Default.FolderOpen)
        MiaTab.values().forEachIndexed { index, item ->
            NavigationBarItem(
                selected = selected == item,
                onClick = { onSelect(item) },
                icon = { Icon(icons[index], contentDescription = item.label) },
                label = { Text(item.label, fontSize = 10.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = MiaCyan,
                    indicatorColor = MiaBlue.copy(alpha = 0.24f),
                    unselectedIconColor = MiaMuted,
                    unselectedTextColor = MiaMuted
                )
            )
        }
    }
}

@Composable
private fun MiaLogo(modifier: Modifier = Modifier) {
    Box(modifier = modifier.clip(CircleShape).background(Brush.linearGradient(listOf(MiaBlue, Color(0xFF142B7B), Color(0xFF0A142A)))).padding(2.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            drawCircle(color = MiaCyan.copy(alpha = .78f), radius = size.minDimension * .32f, style = Stroke(width = size.minDimension * .045f))
            drawArc(
                brush = Brush.sweepGradient(listOf(Color.Transparent, MiaCyan, Color.White, Color.Transparent)),
                startAngle = -70f, sweepAngle = 245f, useCenter = false,
                topLeft = Offset(size.width * .14f, size.height * .14f),
                size = androidx.compose.ui.geometry.Size(size.width * .72f, size.height * .72f),
                style = Stroke(width = size.minDimension * .07f, cap = StrokeCap.Round)
            )
            drawCircle(color = Color.White.copy(alpha = .95f), radius = size.minDimension * .045f, center = c)
        }
    }
}

@Composable
private fun InitialTermsScreen(onAccept: () -> Unit) {
    val scroll = rememberScrollState()
    var confirmed by remember { mutableStateOf(false) }
    val atBottom = scroll.value >= scroll.maxValue
    Column(Modifier.fillMaxSize().background(MiaBackground).padding(22.dp)) {
        MiaLogo(Modifier.size(54.dp))
        Spacer(Modifier.height(22.dp))
        Text("Bem-vindo à MIA", color = MiaText, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("Antes de começar, leia os pontos essenciais.", color = MiaMuted, fontSize = 14.sp)
        Spacer(Modifier.height(18.dp))
        Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MiaSurface).padding(18.dp).verticalScroll(scroll)) {
            TermHeading("1. O que é a MIA")
            TermParagraph("A MIA é uma assistente de inteligência artificial local. Ela carrega modelos compatíveis no próprio aparelho e processa suas conversas sem enviar mensagens a servidores de IA.")
            TermHeading("2. Respostas de IA")
            TermParagraph("Respostas geradas por inteligência artificial podem conter erros, omissões ou informações desatualizadas. Confira informações importantes antes de tomar decisões.")
            TermHeading("3. Privacidade e processamento")
            TermParagraph("As mensagens, o histórico e os modelos importados permanecem no armazenamento privado do aparelho. A MIA não possui conexão com APIs de IA nem envia suas conversas para servidores de inferência.")
            TermHeading("4. Modelos externos")
            TermParagraph("Modelos importados de terceiros podem ter origem, licenças, desempenho e comportamento diferentes. Você deve verificar a procedência e a licença do arquivo. A MIA valida formatos suportados, mas não certifica a qualidade ou a procedência de modelos de terceiros.")
            TermHeading("5. Uso permitido")
            TermParagraph("Não utilize a plataforma para causar danos, ameaçar pessoas, violar direitos, praticar fraudes ou realizar atividades ilegais. Os recursos podem ser limitados ou suspensos diante de violações confirmadas.")
            TermHeading("6. Compras e disponibilidade")
            TermParagraph("A MIA não exige conta, assinatura ou pagamento para executar modelos locais. Downloads de modelos externos podem consumir internet e espaço de armazenamento.")
            TermHeading("7. Segurança")
            TermParagraph("Mantenha o aplicativo atualizado. Arquivos importados são tratados como conteúdo não confiável e passam por verificações de formato antes de serem armazenados.")
            Spacer(Modifier.height(18.dp))
            Text("A execução de modelos depende da arquitetura, da memória disponível, da quantização e da compatibilidade do arquivo. Respostas de IA podem conter erros; confira informações importantes.", color = MiaMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = confirmed, onCheckedChange = { if (atBottom) confirmed = it }, enabled = atBottom, colors = CheckboxDefaults.colors(checkedColor = MiaBlue, uncheckedColor = MiaMuted))
            Text("Li os pontos acima e concordo em continuar.", color = if (atBottom) MiaText else MiaMuted, fontSize = 12.sp)
        }
        Button(onClick = onAccept, enabled = atBottom && confirmed, modifier = Modifier.fillMaxWidth().height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = MiaBlue)) {
            Text("Aceitar e continuar", fontWeight = FontWeight.SemiBold)
        }
        if (!atBottom) Text("Role até o final do texto para habilitar a confirmação.", color = MiaMuted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center)
    }
}

@Composable
private fun HomeScreen(modelCount: Int, onOpenChat: () -> Unit, onOpenModels: () -> Unit, onVoice: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(17.dp)) {
        item {
            Surface(color = Color(0xB817263D), shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, MiaCyan.copy(alpha = 0.30f))) {
                Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF153FBD), Color(0xFF172B76), Color(0xFF101827)))).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("MIA LOCAL", color = Color(0xFFB8D7FF), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text("Sua inteligência.\nNo seu aparelho.", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp)
                        Text("Converse com modelos GGUF executados diretamente no celular.", color = Color(0xFFD4E3FF), fontSize = 11.sp, lineHeight = 15.sp)
                        Button(onClick = onOpenChat, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF16357E))) {
                            Icon(Icons.Default.ChatBubbleOutline, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Começar conversa", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Image(
                        painter = painterResource(id = com.mia.hybrid.R.drawable.mia_avatar),
                        contentDescription = "Avatar da assistente MIA",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(76.dp).clip(CircleShape).border(2.dp, MiaCyan, CircleShape)
                    )
                }
            }
        }
        if (modelCount == 0) {
            item {
                InfoPanel("Para começar, abra Modelos e baixe um GGUF pequeno. Em celulares com 4 GB de RAM, prefira inicialmente modelos de 1B a 2B parâmetros e quantização Q4 ou menor.")
            }
        }
        item { SectionHeader("Acesso rápido", "Suas ferramentas locais") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickActionCard("Chat", "Converse com seu modelo", Icons.Default.ChatBubbleOutline, Modifier.weight(1f), onOpenChat)
                QuickActionCard("Modelos", "$modelCount importado(s)", Icons.Default.Psychology, Modifier.weight(1f), onOpenModels)
            }
        }
        item { QuickActionCard("Ditado", "Use a voz para preencher o chat", Icons.Default.Mic, Modifier.fillMaxWidth(), onVoice) }
        item { SectionHeader("Seu espaço de modelos", "MIA Lab") }
        item {
            Surface(color = MiaSurface, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MiaBorder), modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenModels)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Storage, null, tint = MiaCyan, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Modelos GGUF locais", color = MiaText, fontWeight = FontWeight.SemiBold)
                        Text("Baixe ou importe modelos e carregue-os na memória do celular.", color = MiaMuted, fontSize = 12.sp)
                    }
                    Icon(Icons.Default.ArrowBack, null, tint = MiaMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
        item {
            Surface(color = Color(0xFF111B2D), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MiaBorder)) {
                Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, null, tint = MiaCyan)
                    Spacer(Modifier.width(10.dp))
                    Text("Processamento local: suas mensagens não são enviadas para APIs ou servidores de IA. A internet é usada somente para baixar modelos e consultar suas páginas de origem.", color = MiaMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun QuickActionCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Surface(modifier = modifier.clickable(onClick = onClick), color = MiaSurface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MiaBorder)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(icon, null, tint = MiaCyan, modifier = Modifier.size(23.dp))
            Text(title, color = MiaText, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = MiaMuted, fontSize = 11.sp, maxLines = 2)
        }
    }
}

@Composable
private fun ChatScreen(
    messages: List<StoredMessage>, input: String, onInput: (String) -> Unit, onSend: () -> Unit,
    onVoice: () -> Unit, busy: Boolean, status: String, importedModels: List<LocalModel>, activeModelName: String?
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = MiaSurfaceAlt, shape = RoundedCornerShape(30.dp), border = BorderStroke(1.dp, MiaBorder)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (busy) MiaCyan else MiaGreen))
                    Spacer(Modifier.width(7.dp))
                    Text(activeModelName?.let { "Local • $it" } ?: "Somente local", fontSize = 12.sp, color = MiaText, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.weight(1f))
            Text(status, color = MiaMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (messages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
                    MiaLogo(Modifier.size(82.dp))
                    Spacer(Modifier.height(18.dp))
                    Text("Olá. Eu sou a MIA.", color = MiaText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("O que vamos descobrir hoje?", color = MiaMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        SuggestionChip(onClick = { onInput("Me ajude a organizar minhas ideias.") }, label = { Text("Organizar ideias") })
                        SuggestionChip(onClick = { onInput("Explique um assunto de forma simples.") }, label = { Text("Aprender algo") })
                    }
                    if (importedModels.isNotEmpty()) {
                        Text("${importedModels.size} modelo(s) GGUF na biblioteca. Acesse Biblioteca para ativar um modelo compatível.", color = MiaMuted, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
                    }
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(messages, key = { it.id }) { message ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.role == "user") Arrangement.End else Arrangement.Start) {
                        Surface(
                            color = if (message.role == "user") Color(0xFF203A83) else MiaSurface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, if (message.role == "user") Color(0xFF355CC5) else MiaBorder),
                            modifier = Modifier.widthIn(max = 330.dp)
                        ) {
                            Text(message.content, Modifier.padding(14.dp), color = MiaText, fontSize = 14.sp)
                        }
                    }
                }
                if (busy) item { Text("MIA está pensando...", color = MiaCyan, fontSize = 12.sp) }
            }
        }
        Surface(color = Color(0xFF0C1220), shadowElevation = 10.dp) {
            Row(Modifier.fillMaxWidth().imePadding().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.Bottom) {
                IconButton(onClick = onVoice) { Icon(Icons.Default.Mic, "Ditado por voz", tint = MiaCyan) }
                OutlinedTextField(
                    value = input, onValueChange = onInput, modifier = Modifier.weight(1f),
                    placeholder = { Text("Escreva para a MIA...", color = MiaMuted) },
                    shape = RoundedCornerShape(22.dp), maxLines = 5,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MiaText, unfocusedTextColor = MiaText,
                        focusedBorderColor = MiaBlue, unfocusedBorderColor = MiaBorder,
                        cursorColor = MiaCyan, focusedContainerColor = MiaSurface, unfocusedContainerColor = MiaSurface
                    )
                )
                Spacer(Modifier.width(7.dp))
                FilledIconButton(onClick = onSend, enabled = input.isNotBlank() && !busy, colors = IconButtonDefaults.filledIconButtonColors(containerColor = MiaBlue)) {
                    Icon(Icons.Default.Send, "Enviar")
                }
            }
        }
    }
}

private data class CatalogEntry(
    val name: String, val family: String, val params: String, val quant: String,
    val size: String, val language: String, val profile: String, val behavior: String,
    val url: String, val fileName: String, val caution: String
)

private val miaCatalog = listOf(
    CatalogEntry(
        "Llama 3.2 3B Instruct Uncensored", "Llama", "3B nominal", "Q4_K_M", "2,24 GB",
        "Multilíngue, com foco forte em inglês", "Ajuste rotulado como uncensored",
        "O ajuste busca reduzir recusas e respostas excessivamente restritivas. Não significa ausência garantida de salvaguardas.",
        "https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-uncensored-GGUF/resolve/main/Llama-3.2-3B-Instruct-uncensored-Q4_K_M.gguf",
        "Llama-3.2-3B-Instruct-uncensored-Q4_K_M.gguf",
        "Modelo comunitário. Verifique a licença e teste a qualidade em português antes de uso importante."
    ),
    CatalogEntry(
        "Gemma 4 E2B Japanese", "Gemma 4", "2B", "Q4_K_M", "1,55 GB",
        "Japonês", "Especializado em japonês",
        "Não é anunciado como uncensored. O ajuste prioriza japonês e remove componentes de áudio e visão; não há promessa de ausência de filtros.",
        "https://huggingface.co/JMingo/gemma-4-E2B-it-Japanese-GGUF/resolve/main/gemma-4-E2B-it-Japanese-Q4_K_M.gguf",
        "gemma-4-E2B-it-Japanese-Q4_K_M.gguf",
        "Base Gemma. Consulte os termos da licença Gemma antes de redistribuir."
    ),
    CatalogEntry(
        "Japanese StableLM 3B Instruct", "StableLM", "3B", "Q4_K_M", "1,71 GB",
        "Japonês", "Instruct, focado em japonês",
        "Não há evidência de que seja uncensored. Não o descrevemos como sem filtros; é uma variante de instrução em japonês.",
        "https://huggingface.co/mmnga/japanese-stablelm-3b-4e1t-instruct-gguf/resolve/main/japanese-stablelm-3b-4e1t-instruct-q4_K_M.gguf",
        "japanese-stablelm-3b-4e1t-instruct-q4_K_M.gguf",
        "Modelo convertido para GGUF. O formato não garante compatibilidade com todo runtime."
    ),
    CatalogEntry(
        "Qwen2.5 3B Instruct Uncensored", "Qwen2.5", "3B", "Q4_K_M", "1,93 GB",
        "Multilíngue", "Ajuste rotulado como uncensored",
        "Ajuste descrito como uncensored, com tendência a menos recusas. Não é uma versão japonesa especializada nem garantia de resposta irrestrita.",
        "https://huggingface.co/mradermacher/Qwen2.5-3B-Instruct-Uncensored-GGUF/resolve/main/Qwen2.5-3B-Instruct-Uncensored.Q4_K_M.gguf",
        "Qwen2.5-3B-Instruct-Uncensored.Q4_K_M.gguf",
        "Modelo comunitário. A qualidade em português e a compatibilidade devem ser testadas no aparelho."
    ),
    CatalogEntry(
        "Qwen3 4B Uncensored", "Qwen3", "4B", "Q4_K_M", "2,50 GB",
        "Multilíngue; a ficha do repositório destaca inglês", "Ajuste rotulado como uncensored / abliterated",
        "O repositório descreve uma variante uncensored obtida por ajuste abliteration. Isso busca reduzir recusas, mas não garante ausência de todas as salvaguardas nem qualidade uniforme em português.",
        "https://huggingface.co/mradermacher/Qwen3-4B-Uncensored-GGUF/resolve/main/Qwen3-4B-Uncensored.Q4_K_M.gguf",
        "Qwen3-4B-Uncensored.Q4_K_M.gguf",
        "Modelo comunitário de 4B parâmetros. Requer mais memória que os modelos 2B/3B; teste compatibilidade e desempenho no aparelho."
    ),
    CatalogEntry(
        "Ministral 3B Instruct Uncensored", "Ministral", "3B", "Q4_K_M", "2,00 GB",
        "Inglês destacado na ficha; outras línguas precisam de teste", "Ajuste rotulado como uncensored",
        "A ficha descreve uma variante instruct uncensored. O ajuste busca reduzir recusas, mas não comprova ausência total de filtros ou salvaguardas.",
        "https://huggingface.co/mradermacher/Ministral-3b-instruct-uncensored-GGUF/resolve/main/Ministral-3b-instruct-uncensored.Q4_K_M.gguf",
        "Ministral-3b-instruct-uncensored.Q4_K_M.gguf",
        "Modelo comunitário. A ficha informa cerca de 2,0 GB para Q4_K_M; confira espaço, licença e desempenho no aparelho."
    )
)

@Composable
private fun ModelsScreen(
    models: List<LocalModel>, externalUrl: String, onExternalUrl: (String) -> Unit,
    onOpenExternal: () -> Unit, onImport: () -> Unit, onLibrary: () -> Unit, importedStatus: String,
    downloadText: String, downloadProgress: Int, downloading: Boolean,
    onDownload: (CatalogEntry) -> Unit, onCancelDownload: () -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("Catálogo de modelos", color = MiaText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("Baixe GGUFs diretamente no aplicativo e acompanhe o progresso.", color = MiaMuted, fontSize = 12.sp)
        }
        items(miaCatalog, key = { it.name }) { entry ->
            Surface(color = MiaSurface, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MiaBorder)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, color = MiaText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("${entry.params} parâmetros • ${entry.quant} • ${entry.size}", color = MiaCyan, fontSize = 11.sp)
                        }
                        Surface(color = MiaSurfaceAlt, shape = RoundedCornerShape(8.dp)) {
                            Text(entry.family, color = MiaText, fontSize = 9.sp, modifier = Modifier.padding(7.dp))
                        }
                    }
                    Text("Idioma: ${entry.language}", color = MiaText, fontSize = 11.sp)
                    Text("Perfil: ${entry.profile}", color = MiaCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(entry.behavior, color = MiaMuted, fontSize = 11.sp)
                    Text(entry.caution, color = MiaMuted, fontSize = 10.sp)
                    Button(onClick = { onDownload(entry) }, enabled = !downloading, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MiaBlue)) {
                        Icon(Icons.Default.Download, null)
                        Spacer(Modifier.width(7.dp))
                        Text("Baixar e adicionar à Biblioteca")
                    }
                    TextButton(onClick = { onExternalUrl(entry.url); onOpenExternal() }, modifier = Modifier.align(Alignment.End)) {
                        Text("Ver origem do modelo", color = MiaCyan, fontSize = 10.sp)
                    }
                }
            }
        }
        if (downloading || downloadText.isNotBlank()) {
            item {
                Surface(color = MiaSurface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MiaBorder)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Gerenciador de download", color = MiaText, fontWeight = FontWeight.SemiBold)
                        Text(downloadText, color = MiaMuted, fontSize = 11.sp)
                        LinearProgressIndicator(progress = downloadProgress / 100f, modifier = Modifier.fillMaxWidth(), color = MiaCyan)
                        Text("$downloadProgress%", color = MiaCyan, fontSize = 10.sp)
                        if (downloading) OutlinedButton(onClick = onCancelDownload, modifier = Modifier.fillMaxWidth()) { Text("Cancelar download") }
                        Text("O Android gerencia a transferência e as tentativas de retomada da conexão. A retomada depende do suporte do servidor.", color = MiaMuted, fontSize = 9.sp)
                    }
                }
            }
        }
        item {
            Text("Importação manual", color = MiaText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("Também é possível importar um GGUF ou ZIP que já esteja no aparelho.", color = MiaMuted, fontSize = 11.sp)
            OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.FolderOpen, null)
                Spacer(Modifier.width(8.dp))
                Text("Importar arquivo do aparelho")
            }
        }
        item { OutlinedButton(onClick = onLibrary, modifier = Modifier.fillMaxWidth()) { Text("Abrir biblioteca (${models.size})") } }
        if (importedStatus.isNotBlank()) item { InfoPanel(importedStatus) }
    }
}


@Composable
private fun LibraryScreen(
    models: List<LocalModel>, importedStatus: String, runtimeAvailable: Boolean, activeModelId: String?, loadingModelId: String?,
    onImport: () -> Unit, onLoadModel: (LocalModel) -> Unit, onDelete: (LocalModel) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item {
            Text("Biblioteca local", color = MiaText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("Arquivos armazenados dentro do espaço privado da MIA.", color = MiaMuted, fontSize = 12.sp)
        }
        item {
            Button(onClick = onImport, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MiaBlue)) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(7.dp))
                Text("Importar GGUF ou ZIP")
            }
        }
        if (models.isEmpty()) item { EmptyCard("Nenhum modelo importado", "Os modelos compatíveis que você importar aparecerão aqui.") }
        items(models, key = { it.id }) { model ->
            Surface(color = MiaSurface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MiaBorder)) {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Storage, null, tint = MiaCyan)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(model.displayName, color = MiaText, fontWeight = FontWeight.SemiBold)
                            Text(formatBytes(model.sizeBytes), color = MiaMuted, fontSize = 10.sp)
                        }
                        IconButton(onClick = { onDelete(model) }) { Icon(Icons.Default.DeleteOutline, "Remover modelo", tint = MiaRed) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, tint = MiaGreen, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Arquivo GGUF identificado", color = MiaGreen, fontSize = 10.sp)
                    }
                    Text(
                        if (runtimeAvailable) "Compatível com o motor local. O modelo será carregado na memória quando você ativá-lo. A geração usa CPU e pode demorar conforme o aparelho."
                        else "Este aparelho não oferece a arquitetura ARM64 necessária para executar modelos GGUF localmente.",
                        color = MiaMuted, fontSize = 10.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { onLoadModel(model) }, enabled = runtimeAvailable && loadingModelId == null && activeModelId != model.id, colors = ButtonDefaults.buttonColors(containerColor = MiaBlue)) {
                            Text(when {
                                loadingModelId == model.id -> "Carregando..."
                                activeModelId == model.id -> "Modelo ativo"
                                loadingModelId != null -> "Aguarde..."
                                else -> "Carregar modelo"
                            }, fontSize = 11.sp)
                        }
                        TextButton(onClick = { onDelete(model) }) { Text("Remover", color = MiaRed, fontSize = 11.sp) }
                    }
                    Text("SHA-256: ${model.sha256.take(20)}…", color = MiaMuted, fontSize = 9.sp)
                    Text("Origem do arquivo: ${model.sourceName}", color = MiaMuted, fontSize = 9.sp)
                }
            }
        }
        if (importedStatus.isNotBlank()) item { InfoPanel(importedStatus) }
    }
}

@Composable
private fun SettingsDialog(context: Context, onDismiss: () -> Unit, onClearHistory: () -> Unit) {
    val prefs = remember(context) { context.getSharedPreferences("mia_app", Context.MODE_PRIVATE) }
    var theme by remember { mutableStateOf(prefs.getString("theme_mode", "Escuro") ?: "Escuro") }
    var language by remember { mutableStateOf(prefs.getString("language", "Português") ?: "Português") }
    var diagnostics by remember { mutableStateOf(prefs.getBoolean("diagnostics_opt_in", false)) }
    var confirmClear by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = Color(0xF018263B),
        title = { Text("Configurações", color = MiaText, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text("APARÊNCIA", color = MiaCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text("Tema", color = MiaText, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Escuro", "Claro", "Sistema").forEach { option ->
                    FilterChip(selected = theme == option, onClick = { theme = option; prefs.edit().putString("theme_mode", option).apply() }, label = { Text(option, fontSize = 10.sp) })
                } }
                Text("A preferência fica salva neste aparelho. Esta versão mantém a interface no visual escuro azul; o tema claro ainda não foi aplicado integralmente.", color = MiaMuted, fontSize = 10.sp)
                Divider(color = MiaBorder)
                Text("IDIOMA", color = MiaCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Português", "English").forEach { option ->
                    FilterChip(selected = language == option, onClick = { language = option; prefs.edit().putString("language", option).apply() }, label = { Text(option, fontSize = 10.sp) })
                } }
                Text("Português é o idioma disponível nesta versão. A tradução integral para inglês ainda não está incluída.", color = MiaMuted, fontSize = 10.sp)
                Divider(color = MiaBorder)
                Text("PRIVACIDADE", color = MiaCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text("Conversas e modelos ficam no armazenamento privado do aplicativo. A inferência é local. A internet é usada para baixar modelos e abrir páginas de origem. O ditado pode usar o serviço de reconhecimento configurado no Android.", color = MiaMuted, fontSize = 10.sp)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = diagnostics, onCheckedChange = { diagnostics = it; prefs.edit().putBoolean("diagnostics_opt_in", it).apply() }); Text("Permitir registro local de diagnósticos", color = MiaText, fontSize = 11.sp) }
                Text("Registros técnicos permanecem no aparelho e não são enviados automaticamente.", color = MiaMuted, fontSize = 10.sp)
                TextButton(onClick = { confirmClear = true }) { Text("Limpar histórico de conversas", color = MiaRed) }
                Divider(color = MiaBorder)
                Text("SOBRE A MIA", color = MiaCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text("MIA Local 0.9 • Assistente de IA local", color = MiaText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Conceito e desenvolvimento: SM Web Solutions. Interface, integração e distribuição: SM Web Solutions. Modelos GGUF são projetos de terceiros, com autores e licenças próprios.", color = MiaMuted, fontSize = 10.sp)
                val apkBytes = remember(context) { runCatching { File(context.applicationInfo.sourceDir).length() }.getOrDefault(0L) }
                Text("Build ${BuildConfig.VERSION_CODE} • APK ${formatBytes(apkBytes)}", color = MiaMuted, fontSize = 9.sp)
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Concluir", color = MiaCyan) } })
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false }, title = { Text("Limpar histórico?", color = MiaText) },
        text = { Text("As conversas salvas serão apagadas. Os modelos baixados não serão removidos.", color = MiaMuted) },
        confirmButton = { TextButton(onClick = { onClearHistory(); confirmClear = false }) { Text("Apagar histórico", color = MiaRed) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } }, containerColor = MiaSurface)
}
@Composable
private fun CatalogDownloadConsentDialog(entry: CatalogEntry, onDismiss: () -> Unit, onAccept: () -> Unit) {
    val scroll = rememberScrollState()
    var confirmed by remember { mutableStateOf(false) }
    val readToEnd = scroll.value >= scroll.maxValue
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MiaSurface,
        icon = { Icon(Icons.Default.WarningAmber, null, tint = MiaRed) },
        title = { Text("Antes de baixar este modelo", color = MiaText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(entry.name, color = MiaCyan, fontWeight = FontWeight.Bold)
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TermHeading("Download de terceiros")
                    TermParagraph("O arquivo será baixado de um repositório externo e salvo no armazenamento privado da MIA. O download pode consumir vários gigabytes de dados móveis e espaço interno. Confira se há espaço e prefira Wi-Fi.")
                    TermHeading("Comportamento do modelo")
                    TermParagraph(entry.behavior)
                    TermParagraph("A classificação ‘uncensored’ é uma descrição do ajuste publicado por terceiros, não uma garantia de que o modelo responderá a tudo ou de que não possui salvaguardas. As respostas podem ser incorretas ou inadequadas.")
                    TermHeading("Licença e procedência")
                    TermParagraph(entry.caution)
                    TermParagraph("A MIA verifica o cabeçalho GGUF e registra o hash do arquivo, mas isso não certifica a origem, a licença ou a segurança do conteúdo gerado. Consulte a licença e a página do projeto antes de usar ou redistribuir o modelo.")
                    TermHeading("Execução local")
                    TermParagraph("Baixar não significa que o modelo será executado neste aparelho. A compatibilidade depende da arquitetura, memória disponível, runtime e formato do modelo. O desempenho pode ser lento e alguns modelos podem não carregar.")
                }
                if (!readToEnd) Text("Role até o final para habilitar a confirmação.", color = MiaCyan, fontSize = 10.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = confirmed, onCheckedChange = { if (readToEnd) confirmed = it }, enabled = readToEnd)
                    Text("Li e entendi as informações deste download.", color = MiaText, fontSize = 11.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onAccept, enabled = readToEnd && confirmed) { Text("Continuar e baixar", color = MiaCyan) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = MiaMuted) } }
    )
}

@Composable
private fun ExternalModelConsentDialog(url: String, onDismiss: () -> Unit, onAccept: () -> Unit) {
    var seconds by remember { mutableIntStateOf(18) }
    var confirmed by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) {
        while (seconds > 0) { delay(1000); seconds-- }
    }
    val readToEnd = scroll.value >= scroll.maxValue
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MiaSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.WarningAmber, null, tint = MiaRed)
                Spacer(Modifier.width(8.dp))
                Text("Acesso a uma fonte externa", color = MiaText)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Leia as informações antes de sair da MIA.", color = MiaMuted, fontSize = 12.sp)
                Column(Modifier.heightIn(max = 245.dp).verticalScroll(scroll)) {
                    TermHeading("Origem e responsabilidade")
                    TermParagraph("O navegador abrirá um endereço externo informado por você. A página, o arquivo e o modelo são controlados por terceiros. A MIA não controla o conteúdo publicado nessa página e não certifica o comportamento do modelo. O suporte da MIA limita-se à compatibilidade do formato e ao fluxo de importação, não à configuração do modelo nem às respostas que ele produzir.")
                    TermHeading("Riscos técnicos")
                    TermParagraph("Verifique licença, procedência, tamanho e compatibilidade. Não instale APKs ou programas recebidos junto ao modelo. A MIA importa apenas arquivos de modelo GGUF suportados e não executa scripts contidos em arquivos compactados.")
                    TermHeading("Uso responsável")
                    TermParagraph("Você continua responsável por utilizar o modelo de acordo com a lei, respeitar direitos de terceiros e não causar danos. Os controles e termos da plataforma continuam aplicáveis.")
                    TermHeading("Endereço solicitado")
                    TermParagraph(url)
                }
                LinearProgressIndicator(progress = (18 - seconds) / 18f, modifier = Modifier.fillMaxWidth(), color = MiaBlue)
                Text(if (seconds > 0) "Aguarde ${seconds}s para liberar a confirmação." else if (!readToEnd) "Role até o final para confirmar." else "Texto exibido até o final." , color = MiaCyan, fontSize = 10.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = confirmed, onCheckedChange = { if (seconds == 0 && readToEnd) confirmed = it }, enabled = seconds == 0 && readToEnd)
                    Text("Li e compreendi os riscos acima.", color = MiaText, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAccept, enabled = seconds == 0 && readToEnd && confirmed) { Text("Abrir navegador", color = MiaCyan) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = MiaMuted) } }
    )
}

@Composable
private fun ImportConsentDialog(runtimeAvailable: Boolean, onDismiss: () -> Unit, onAccept: () -> Unit) {
    val scroll = rememberScrollState()
    var confirmed by remember { mutableStateOf(false) }
    val readToEnd = scroll.value >= scroll.maxValue
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MiaSurface,
        title = { Text("Importar modelo para a MIA", color = MiaText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.heightIn(max = 245.dp).verticalScroll(scroll)) {
                    TermParagraph("A MIA copiará o arquivo selecionado para o armazenamento privado do aplicativo. São aceitos arquivos GGUF ou ZIP contendo um único GGUF. O processamento é feito no próprio aparelho, sem enviar os pesos do modelo para qualquer servidor de IA.")
                    TermParagraph("O ZIP será tratado como dado, não como programa. A MIA não executa arquivos APK, scripts, bibliotecas ou instaladores presentes no pacote. Arquivos com formato inválido serão recusados. O modelo local recebe apenas o texto da conversa: esta integração não oferece ferramentas de navegação na internet nem acesso direto aos arquivos pessoais do aparelho.")
                    TermParagraph("A importação verifica o cabeçalho GGUF e calcula o hash SHA-256 para identificação. Isso não certifica a procedência, a licença, a segurança do conteúdo ou a qualidade do modelo.")
                    TermParagraph(if (runtimeAvailable) "Você deve ter direito de utilizar o arquivo e respeitar a licença do modelo. Após a importação, modelos GGUF compatíveis poderão ser carregados no aparelho; compatibilidade e desempenho dependem do dispositivo e do modelo." else "Você deve ter direito de utilizar o arquivo e respeitar a licença do modelo. A execução local requer arquitetura ARM64 (arm64-v8a), memória livre suficiente e um modelo compatível. O motor atual usa CPU e pode demorar; não oferece aceleração GPU nesta integração.")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = confirmed, onCheckedChange = { if (readToEnd) confirmed = it }, enabled = readToEnd)
                    Text("Li e aceito as condições de importação.", color = MiaText, fontSize = 11.sp)
                }
                if (!readToEnd) Text("Role até o fim para habilitar a confirmação.", color = MiaCyan, fontSize = 10.sp)
            }
        },
        confirmButton = { TextButton(onClick = onAccept, enabled = readToEnd && confirmed) { Text("Selecionar arquivo", color = MiaCyan) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = MiaMuted) } }
    )
}


@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column {
        Text(title, color = MiaText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = MiaMuted, fontSize = 11.sp)
    }
}

@Composable
private fun EmptyCard(title: String, subtitle: String) {
    Surface(color = MiaSurface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MiaBorder)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.FolderOpen, null, tint = MiaMuted, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(9.dp))
            Text(title, color = MiaText, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = MiaMuted, fontSize = 11.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun InfoPanel(text: String) {
    Surface(color = MiaSurfaceAlt, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MiaBorder)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, null, tint = MiaCyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, color = MiaMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun TermHeading(text: String) {
    Text(text, color = MiaCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 7.dp, bottom = 3.dp))
}

@Composable
private fun TermParagraph(text: String) {
    Text(text, color = MiaMuted, fontSize = 11.sp, lineHeight = 17.sp)
}
