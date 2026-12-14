package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.connections.ConnectionAuthType
import com.example.data.connections.UniversalConnectionRecord
import com.example.data.local.AssistantMemoryEntity
import com.example.data.local.AssistantRuleEntity
import com.example.data.local.AssistantSkillEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.InfinitySettings
import com.example.data.orchestrator.CacheQuotaSnapshot
import com.example.data.orchestrator.OrchestratorLifecycleState
import com.example.data.orchestrator.SpecialistModelSpec
import com.example.data.orchestrator.StartupHealthSnapshot
import com.example.data.orchestrator.TaskContinuityEntry
import com.example.data.orchestrator.TaskStatus
import com.example.data.rmee.RmeeSnapshot
import com.example.domain.model.AttachmentType
import com.example.domain.model.ChatAttachment
import com.example.domain.model.ContextInjectionSource
import com.example.domain.model.CoreModuleId
import com.example.domain.model.OnDeviceModelEntry
import com.example.domain.model.OrchestratorMode
import com.example.domain.model.PendingAssistantAction
import com.example.ui.ChatStreamState
import com.example.ui.InfinityViewModel
import com.example.ui.components.MarkdownRichRenderer
import com.example.ui.screens.assistant.AssistantWorkbenchSheet
import com.example.ui.theme.InfinityBorderGold
import com.example.ui.theme.InfinityBorderSubtle
import com.example.ui.theme.InfinityErrorRed
import com.example.ui.theme.InfinityGold
import com.example.ui.theme.InfinityGoldGlow
import com.example.ui.theme.InfinityOnGold
import com.example.ui.theme.InfinityOnlineGreen
import com.example.ui.theme.InfinitySurfaceCard
import com.example.ui.theme.InfinitySurfaceDark
import com.example.ui.theme.InfinitySurfaceElevated
import com.example.ui.theme.InfinityTextPrimary
import com.example.ui.theme.InfinityTextSecondary
import com.example.ui.theme.InfinityVoidBg
import com.example.ui.theme.InfinityWarningAmber
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatbotScreen(
    settings: InfinitySettings,
    messages: List<ChatMessageEntity>,
    streamState: ChatStreamState,
    composerText: String,
    stagedAttachments: List<ChatAttachment>,
    uiNotice: String?,
    memories: List<AssistantMemoryEntity> = emptyList(),
    rules: List<AssistantRuleEntity> = emptyList(),
    skills: List<AssistantSkillEntity> = emptyList(),
    onDeviceModels: List<OnDeviceModelEntry> = emptyList(),
    pendingAction: PendingAssistantAction? = null,
    onConfirmPendingAction: (Boolean) -> Unit = {},
    onClearNotice: () -> Unit,
    onOpenDrawer: () -> Unit,
    onSelectMode: (OrchestratorMode) -> Unit,
    onComposerChange: (String) -> Unit,
    onAppendDictation: (String) -> Unit,
    onAttachMedia: (Uri, AttachmentType) -> Unit,
    onAttachTextDocuments: (List<Uri>) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSendMessage: (String?) -> Unit,
    onRegenerate: () -> Unit,
    onBranchFromMessage: (String) -> Unit = {},
    onEditMessageAndRegenerate: (String, String) -> Unit = { _, _ -> },
    onExportSession: (Uri, String) -> Unit = { _, _ -> },
    onInjectContext: (ContextInjectionSource) -> Unit = {},
    onSaveCodeAsRecipe: (String, String) -> Unit = { _, _ -> },
    onSendCodeToStudio: (String, String) -> Unit = { _, _ -> },
    onOpenModule: (CoreModuleId) -> Unit = {},
    onSendToTerminal: (String, Boolean) -> Unit = { _, _ -> },
    onSelectProfile: (String) -> Unit = {},
    onUpsertRule: (String?, String, String, Boolean, Boolean) -> Unit = { _, _, _, _, _ -> },
    onDeleteRule: (String) -> Unit = {},
    onUpsertMemory: (String?, String, String, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    onDeleteMemory: (String) -> Unit = {},
    onUpsertSkill: (String?, String, String, String, String, Boolean, Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteSkill: (String) -> Unit = {},
    onExecuteSkill: (AssistantSkillEntity) -> Unit = {},
    onImportModel: (Uri) -> Unit = {},
    onSelectModel: (OnDeviceModelEntry) -> Unit = {},
    onDeleteModel: (OnDeviceModelEntry) -> Unit = {},
    onUpdateInference: (Int, Int, Int, Float, Float, String, String) -> Unit = { _, _, _, _, _, _, _ -> },
    onUpdateAssistantPrefs: (String?, Boolean?, Float?, Boolean?) -> Unit = { _, _, _, _ -> },
    onUpdateTtsSettings: (String?, Float?, Float?, Float?) -> Unit = { _, _, _, _ -> },
    onUpdateBubbleSettings: (String?, Float?, Float?, Float?, Boolean?) -> Unit = { _, _, _, _, _ -> },
    universalConnections: List<UniversalConnectionRecord> = emptyList(),
    continuityQueue: List<TaskContinuityEntry> = emptyList(),
    specialistPool: List<SpecialistModelSpec> = emptyList(),
    cacheQuota: CacheQuotaSnapshot = CacheQuotaSnapshot(0L, 1024L * 1024L * 1024L, 0L, 3L * 1024L * 1024L * 1024L),
    rmeeSnapshot: RmeeSnapshot? = null,
    onUpsertConnection: (String?, String, String, ConnectionAuthType, String, String, Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onToggleConnection: (String) -> Unit = {},
    onResumeContinuity: () -> Unit = {},
    onClearCompletedContinuity: () -> Unit = {},
    onRunEvolutionAudit: () -> Unit = {},
    activeBusTask: TaskStatus? = null,
    onCancelActiveTask: (String) -> Unit = {},
    startupHealth: StartupHealthSnapshot? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var showModeMenu by remember { mutableStateOf(false) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showWorkbenchSheet by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportFormat by remember { mutableStateOf("md") }
    var editingMessage by remember { mutableStateOf<ChatMessageEntity?>(null) }
    var editPromptDraft by remember { mutableStateOf("") }
    var speakingMessageId by remember { mutableStateOf<String?>(null) }
    var lastAutoSpokenId by remember { mutableStateOf<String?>(null) }

    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.forLanguageTag(settings.ttsLocaleTag)
                ttsReady = true
            }
        }
        engine
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            if (settings.assistantHandsFree) {
                onSendMessage(spoken)
            } else {
                onAppendDictation(spoken)
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchVoiceDictation(context, speechLauncher) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
        } else {
            scope.launch { snackbarHostState.showSnackbar("Permiso de micrófono denegado") }
        }
    }

    DisposableEffect(tts, settings.assistantHandsFree) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                speakingMessageId = null
                if (settings.assistantHandsFree) {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        launchVoiceDictation(context, speechLauncher) {}
                    }
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { speakingMessageId = null }
        })
        onDispose {}
    }

    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    LaunchedEffect(messages.lastOrNull()?.id, settings.assistantHandsFree, ttsReady) {
        val last = messages.lastOrNull()
        if (settings.assistantHandsFree && ttsReady && last != null && last.role == "model" && last.id != lastAutoSpokenId) {
            lastAutoSpokenId = last.id
            speakingMessageId = last.id
            tts.language = Locale.forLanguageTag(settings.ttsLocaleTag)
            tts.setPitch(settings.ttsPitch.coerceIn(0.6f, 1.6f))
            tts.setSpeechRate(settings.ttsRate.coerceIn(0.6f, 1.8f))
            tts.speak(last.text.take(1500), TextToSpeech.QUEUE_FLUSH, null, last.id)
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAttachMedia(uri, AttachmentType.IMAGE)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAttachMedia(uri, AttachmentType.VIDEO)
    }
    val docsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAttachTextDocuments(uris)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) onExportSession(uri, exportFormat)
    }

    LaunchedEffect(uiNotice) {
        if (!uiNotice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(uiNotice)
            onClearNotice()
        }
    }

    LaunchedEffect(messages.size, streamState) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.fillMaxWidth().background(InfinitySurfaceDark).statusBarsPadding()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 6.dp)
                ) {
                    IconButton(onClick = onOpenDrawer, modifier = Modifier.testTag("top_bar_menu_button")) {
                        Icon(Icons.Rounded.Menu, contentDescription = stringResource(R.string.cd_open_menu), tint = InfinityTextPrimary)
                    }
                    Image(
                        painter = painterResource(id = R.drawable.infinity_logo),
                        contentDescription = stringResource(R.string.cd_logo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(26.dp).clip(RoundedCornerShape(7.dp))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = InfinityGold,
                        modifier = Modifier.weight(1f)
                    )

                    if (settings.assistantHandsFree) {
                        IconButton(onClick = { onUpdateAssistantPrefs(null, false, null, null) }) {
                            Icon(Icons.Rounded.RecordVoiceOver, contentDescription = "Manos Libres activo", tint = InfinityOnlineGreen, modifier = Modifier.size(19.dp))
                        }
                    }

                    if (settings.floatingBubbleEnabled && settings.bubbleHidden) {
                        IconButton(
                            onClick = { onUpdateBubbleSettings(null, null, null, null, false) },
                            modifier = Modifier.testTag("restore_bubble_button")
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Mostrar Burbuja", tint = InfinityGold, modifier = Modifier.size(19.dp))
                        }
                    }

                    IconButton(onClick = { showWorkbenchSheet = true }, modifier = Modifier.testTag("open_workbench_button")) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Workbench Asistente", tint = InfinityGold, modifier = Modifier.size(20.dp))
                    }

                    if (messages.isNotEmpty()) {
                        IconButton(onClick = { showExportDialog = true }, modifier = Modifier.testTag("export_chat_button")) {
                            Icon(Icons.Rounded.Download, contentDescription = "Exportar conversación", tint = InfinityTextPrimary, modifier = Modifier.size(19.dp))
                        }
                    }

                    Box {
                        Surface(
                            color = InfinitySurfaceElevated,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, InfinityBorderGold),
                            modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { showModeMenu = true }.testTag("mode_selector_pill")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(settings.activeMode.label, style = MaterialTheme.typography.labelMedium, color = InfinityTextPrimary)
                            }
                        }
                        DropdownMenu(expanded = showModeMenu, onDismissRequest = { showModeMenu = false }, containerColor = InfinitySurfaceElevated) {
                            OrchestratorMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(mode.label, style = MaterialTheme.typography.labelLarge, color = if (mode == settings.activeMode) InfinityGold else InfinityTextPrimary)
                                            Text(mode.subtitle, style = MaterialTheme.typography.labelMedium, color = InfinityTextSecondary)
                                        }
                                    },
                                    onClick = { onSelectMode(mode); showModeMenu = false }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(if (settings.isOfflineMode) InfinityWarningAmber else InfinityOnlineGreen))
                    Spacer(modifier = Modifier.width(6.dp))
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        val stateLabel = when (streamState) {
                            is ChatStreamState.Idle -> if (settings.isOfflineMode) "Listo · Offline" else "Listo · Híbrido"
                            is ChatStreamState.Loading -> "Pensando…"
                            is ChatStreamState.Streaming -> "Respondiendo…"
                            is ChatStreamState.Error -> "Error"
                        }
                        val stateColor = when (streamState) {
                            is ChatStreamState.Idle -> if (settings.isOfflineMode) InfinityWarningAmber else InfinityOnlineGreen
                            is ChatStreamState.Loading, is ChatStreamState.Streaming -> InfinityGold
                            is ChatStreamState.Error -> MaterialTheme.colorScheme.error
                        }
                        Surface(
                            color = stateColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, stateColor.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("chat_state_pill")
                        ) {
                            Text(stateLabel, style = MaterialTheme.typography.labelSmall, color = stateColor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                        }
                    }
                    if (activeBusTask != null && activeBusTask.cancellable) {
                        item {
                            Surface(
                                color = InfinitySurfaceCard,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, InfinityErrorRed.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onCancelActiveTask(activeBusTask.taskId) }
                                    .testTag("chat_cancel_task_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Stop,
                                        contentDescription = "Detener tarea activa",
                                        tint = InfinityErrorRed,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${activeBusTask.lifecycleState.label} · Detener",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InfinityErrorRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else if (startupHealth?.initialized == true) {
                        item {
                            QuickModuleShortcutChip(
                                icon = Icons.Rounded.AutoFixHigh,
                                label = "RAM ${startupHealth.availRamMb}MB",
                                onClick = { showWorkbenchSheet = true },
                                tag = "chat_startup_ram_chip"
                            )
                        }
                    }
                    item {
                        QuickModuleShortcutChip(
                            icon = Icons.Rounded.Tune,
                            label = "Perfil: ${settings.assistantProfileId.replaceFirstChar { it.uppercase() }}",
                            onClick = { showWorkbenchSheet = true },
                            tag = "chat_profile_chip"
                        )
                    }
                    item { QuickModuleShortcutChip(Icons.Rounded.Code, "Studio", { onOpenModule(CoreModuleId.STUDIO) }, "chat_shortcut_studio") }
                    item { QuickModuleShortcutChip(Icons.Rounded.Build, "Tools", { onOpenModule(CoreModuleId.TOOLS) }, "chat_shortcut_tools") }
                    item { QuickModuleShortcutChip(Icons.Rounded.Security, "Sistema", { onOpenModule(CoreModuleId.SYSTEM) }, "chat_shortcut_system") }
                    item { QuickModuleShortcutChip(Icons.Rounded.FolderOpen, "Archivo", { onOpenModule(CoreModuleId.FILES) }, "chat_shortcut_files") }
                    item { QuickModuleShortcutChip(Icons.Rounded.Public, "Navegador", { onOpenModule(CoreModuleId.BROWSER) }, "chat_shortcut_browser") }
                    item { QuickModuleShortcutChip(Icons.Rounded.Terminal, ">_ Terminal", { onOpenModule(CoreModuleId.TERMINAL) }, "chat_shortcut_terminal") }
                }
                HorizontalDivider(color = InfinityBorderSubtle)
            }
        },
        bottomBar = {
            val historyChars = remember(messages) { messages.takeLast(6).sumOf { it.text.length } }
            ChatComposerBar(
                composerText = composerText,
                stagedAttachments = stagedAttachments,
                maxTokens = settings.maxTokens,
                historyChars = historyChars,
                isGenerating = streamState is ChatStreamState.Loading || streamState is ChatStreamState.Streaming,
                onComposerChange = onComposerChange,
                onInjectContext = onInjectContext,
                onOpenAttachSheet = { showAttachmentSheet = true },
                onMicClick = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        launchVoiceDictation(context, speechLauncher) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                    } else {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onRemoveAttachment = onRemoveAttachment,
                onSendClick = { onSendMessage(null) }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (messages.isEmpty() && streamState is ChatStreamState.Idle) {
                EmptyInfinityLanding(onQuickPrompt = { prompt -> onSendMessage(prompt) })
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(messages, key = { it.id }) { msg ->
                        if (msg.role == "user") {
                            UserMessageBubble(
                                msg = msg,
                                onEdit = {
                                    editingMessage = msg
                                    editPromptDraft = msg.text
                                }
                            )
                        } else {
                            AssistantMessageCard(
                                msg = msg,
                                isSpeaking = speakingMessageId == msg.id,
                                onToggleSpeak = {
                                    if (!ttsReady) {
                                        scope.launch { snackbarHostState.showSnackbar("TTS no disponible en este dispositivo") }
                                    } else if (speakingMessageId == msg.id) {
                                        tts.stop(); speakingMessageId = null
                                    } else {
                                        speakingMessageId = msg.id
                                        tts.language = Locale.forLanguageTag(settings.ttsLocaleTag)
                                        tts.setPitch(settings.ttsPitch.coerceIn(0.6f, 1.6f))
                                        tts.setSpeechRate(settings.ttsRate.coerceIn(0.6f, 1.8f))
                                        tts.speak(msg.text, TextToSpeech.QUEUE_FLUSH, null, msg.id)
                                    }
                                },
                                onCopy = { copyToClipboard(context, msg.text); scope.launch { snackbarHostState.showSnackbar("Respuesta copiada") } },
                                onCopyCode = { code -> copyToClipboard(context, code); scope.launch { snackbarHostState.showSnackbar("Código copiado") } },
                                onShare = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, msg.text)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Compartir respuesta de Infinity"))
                                },
                                onRegenerate = onRegenerate,
                                onBranch = { onBranchFromMessage(msg.id) },
                                onSendToTerminal = { cmd, shizuku -> onSendToTerminal(cmd, shizuku) },
                                onSendToStudio = onSendCodeToStudio,
                                onSaveRecipe = onSaveCodeAsRecipe
                            )
                        }
                    }

                    when (streamState) {
                        is ChatStreamState.Loading -> item {
                            Surface(color = InfinitySurfaceDark, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, InfinityBorderSubtle)) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                                    CircularProgressIndicator(color = InfinityGold, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Orquestando respuesta…", style = MaterialTheme.typography.bodyMedium, color = InfinityTextSecondary)
                                }
                            }
                        }
                        is ChatStreamState.Streaming -> item {
                            Surface(color = InfinitySurfaceDark, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.6f))) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(streamState.modelBadge, style = MaterialTheme.typography.labelSmall, color = InfinityGold)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    MarkdownRichRenderer(
                                        markdown = streamState.text,
                                        onCopyCode = { copyToClipboard(context, it) },
                                        onRunInTerminal = { cmd, shizuku -> onSendToTerminal(cmd, shizuku) },
                                        onSendToStudio = onSendCodeToStudio,
                                        onSaveRecipe = onSaveCodeAsRecipe
                                    )
                                }
                            }
                        }
                        is ChatStreamState.Error -> item {
                            Surface(color = InfinitySurfaceCard, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)) {
                                Text(streamState.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
                            }
                        }
                        ChatStreamState.Idle -> Unit
                    }
                }
            }
        }
    }

    if (showWorkbenchSheet) {
        AssistantWorkbenchSheet(
            settings = settings,
            memories = memories,
            rules = rules,
            skills = skills,
            onDeviceModels = onDeviceModels,
            onDismiss = { showWorkbenchSheet = false },
            onSelectProfile = onSelectProfile,
            onUpsertRule = onUpsertRule,
            onDeleteRule = onDeleteRule,
            onUpsertMemory = onUpsertMemory,
            onDeleteMemory = onDeleteMemory,
            onUpsertSkill = onUpsertSkill,
            onDeleteSkill = onDeleteSkill,
            onExecuteSkill = onExecuteSkill,
            onImportModel = onImportModel,
            onSelectModel = onSelectModel,
            onDeleteModel = onDeleteModel,
            onUpdateInference = onUpdateInference,
            onUpdateAssistantPrefs = onUpdateAssistantPrefs,
            onUpdateTtsSettings = onUpdateTtsSettings,
            onUpdateBubbleSettings = onUpdateBubbleSettings,
            universalConnections = universalConnections,
            continuityQueue = continuityQueue,
            specialistPool = specialistPool,
            cacheQuota = cacheQuota,
            rmeeSnapshot = rmeeSnapshot,
            onUpsertConnection = onUpsertConnection,
            onToggleConnection = onToggleConnection,
            onResumeContinuity = onResumeContinuity,
            onClearCompletedContinuity = onClearCompletedContinuity,
            onRunEvolutionAudit = onRunEvolutionAudit
        )
    }

    if (pendingAction != null) {
        AlertDialog(
            onDismissRequest = { onConfirmPendingAction(false) },
            title = { Text(pendingAction.title, color = InfinityGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(pendingAction.riskReason, style = MaterialTheme.typography.bodyMedium)
                    Surface(color = InfinityVoidBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, InfinityBorderSubtle)) {
                        Text(pendingAction.commandOrPayload, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onConfirmPendingAction(true) }, colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold)) {
                    Text("Autorizar y Continuar")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { onConfirmPendingAction(false) }) { Text("Cancelar") }
            }
        )
    }

    if (editingMessage != null) {
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text("Editar prompt y regenerar", color = InfinityGold) },
            text = {
                OutlinedTextField(
                    value = editPromptDraft,
                    onValueChange = { editPromptDraft = it },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = editingMessage
                        editingMessage = null
                        if (target != null && editPromptDraft.isNotBlank()) {
                            onEditMessageAndRegenerate(target.id, editPromptDraft)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold)
                ) { Text("Regenerar desde aquí") }
            },
            dismissButton = { TextButton(onClick = { editingMessage = null }) { Text("Cancelar") } }
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Exportar Sesión", color = InfinityGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("md" to "Markdown", "txt" to "TXT", "json" to "JSON").forEach { (fmt, lbl) ->
                            OutlinedButton(
                                onClick = { exportFormat = fmt },
                                border = BorderStroke(1.dp, if (exportFormat == fmt) InfinityGold else InfinityBorderSubtle)
                            ) { Text(lbl) }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportDialog = false
                        exportLauncher.launch("infinity_chat_${System.currentTimeMillis() % 10000}.$exportFormat")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold)
                ) { Text("Exportar") }
            },
            dismissButton = { TextButton(onClick = { showExportDialog = false }) { Text("Cerrar") } }
        )
    }

    if (showAttachmentSheet) {
        ModalBottomSheet(onDismissRequest = { showAttachmentSheet = false }, containerColor = InfinitySurfaceElevated, contentColor = InfinityTextPrimary) {
            val docCount = stagedAttachments.count { it.type == AttachmentType.TEXT_DOCUMENT }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("Adjuntar al Orquestador", style = MaterialTheme.typography.titleMedium, color = InfinityGold)
                AttachmentSheetOption(Icons.Rounded.Image, "Imagen (Photo Picker)", "Selecciona una foto de tu dispositivo sin permisos extra") {
                    showAttachmentSheet = false
                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                AttachmentSheetOption(Icons.Rounded.Videocam, "Video (Photo Picker)", "Adjunta un clip de video para análisis") {
                    showAttachmentSheet = false
                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }
                AttachmentSheetOption(Icons.Outlined.Description, "Documentos de texto ($docCount/${InfinityViewModel.MAX_TEXT_DOCUMENTS})", "Solo texto (.txt, .md, .kt, .py, .json, .csv, .log) · Máx. 5") {
                    showAttachmentSheet = false
                    docsPicker.launch(arrayOf("text/*", "application/json", "application/xml"))
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Infinity", text))
}

@Composable
private fun EmptyInfinityLanding(onQuickPrompt: (String) -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(116.dp)
                .background(brush = Brush.radialGradient(colors = listOf(InfinityGoldGlow, Color.Transparent)), shape = CircleShape)
        ) {
            Image(
                painter = painterResource(id = R.drawable.infinity_logo),
                contentDescription = stringResource(R.string.cd_logo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(92.dp).clip(RoundedCornerShape(22.dp))
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall, color = InfinityGold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Hola Kadafi", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
    }
}

@Composable
private fun QuickGoldChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = Modifier.testTag("quick_chip_$label")
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}


@Composable
private fun UserMessageBubble(msg: ChatMessageEntity, onEdit: () -> Unit) {
    val mediaUris = remember(msg.attachmentUrisCsv) { msg.attachmentUrisCsv.split("|").filter { it.isNotBlank() } }
    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
        Surface(color = InfinitySurfaceCard, shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp), border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.45f)), modifier = Modifier.widthIn(max = 320.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (mediaUris.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        items(mediaUris) { uriStr ->
                            AsyncImage(model = Uri.parse(uriStr), contentDescription = "Adjunto multimedia", contentScale = ContentScale.Crop, modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)))
                        }
                    }
                }
                if (msg.attachmentsSummary.isNotBlank()) {
                    Text(msg.attachmentsSummary, style = MaterialTheme.typography.labelSmall, color = InfinityGold, modifier = Modifier.padding(bottom = 6.dp))
                }
                Text(msg.text, style = MaterialTheme.typography.bodyLarge, color = InfinityTextPrimary)
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onEdit).padding(horizontal = 6.dp, vertical = 3.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Editar prompt", tint = InfinityTextSecondary, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Editar", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickModuleShortcutChip(icon: ImageVector, label: String, onClick: () -> Unit, tag: String) {
    Surface(color = InfinitySurfaceElevated, shape = RoundedCornerShape(50), border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.55f)), modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).testTag(tag)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
            Icon(icon, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = InfinityTextPrimary)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantMessageCard(
    msg: ChatMessageEntity,
    isSpeaking: Boolean,
    onToggleSpeak: () -> Unit,
    onCopy: () -> Unit,
    onCopyCode: (String) -> Unit,
    onShare: () -> Unit,
    onRegenerate: () -> Unit,
    onBranch: () -> Unit,
    onSendToTerminal: (String, Boolean) -> Unit,
    onSendToStudio: (String, String) -> Unit,
    onSaveRecipe: (String, String) -> Unit
) {
    Surface(color = InfinitySurfaceDark, shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp), border = BorderStroke(1.dp, InfinityBorderSubtle), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(msg.modelBadge, style = MaterialTheme.typography.labelSmall, color = InfinityGold)
                Text(
                    text = if (msg.isPlaceholderNotice) "Respuesta local · Gemini requiere Firebase" else "Modo local · Gemini requiere Firebase",
                    style = MaterialTheme.typography.labelSmall,
                    color = InfinityWarningAmber
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            MarkdownRichRenderer(
                markdown = msg.text,
                onCopyCode = onCopyCode,
                onRunInTerminal = onSendToTerminal,
                onSendToStudio = onSendToStudio,
                onSaveRecipe = onSaveRecipe
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = InfinityBorderSubtle)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MessageActionChip(if (isSpeaking) Icons.Rounded.Stop else Icons.Outlined.VolumeUp, if (isSpeaking) "Detener" else "Voz", if (isSpeaking) InfinityGold else InfinityTextSecondary, onToggleSpeak, "msg_tts_${msg.id}")
                MessageActionChip(Icons.Outlined.ContentCopy, "Copiar", InfinityTextSecondary, onCopy, "msg_copy_${msg.id}")
                MessageActionChip(Icons.Outlined.Share, "Compartir", InfinityTextSecondary, onShare, "msg_share_${msg.id}")
                MessageActionChip(Icons.Outlined.Refresh, "Regenerar", InfinityTextSecondary, onRegenerate, "msg_regen_${msg.id}")
                MessageActionChip(Icons.Rounded.AltRoute, "Bifurcar", InfinityGold, onBranch, "msg_branch_${msg.id}")
                MessageActionChip(Icons.Rounded.Terminal, "Terminal", InfinityGold, {
                    val codeBlock = Regex("```(?:[a-zA-Z]+)?\\n([\\s\\S]*?)```").find(msg.text)?.groupValues?.getOrNull(1)?.trim()
                    val cmdPayload = codeBlock?.takeIf { it.isNotBlank() } ?: msg.text.lines().firstOrNull { it.trim().isNotBlank() }.orEmpty()
                    onSendToTerminal(cmdPayload, false)
                }, "msg_terminal_${msg.id}")
            }
        }
    }
}

@Composable
private fun MessageActionChip(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit, tag: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 7.dp, vertical = 5.dp).testTag(tag)) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun ChatComposerBar(
    composerText: String,
    stagedAttachments: List<ChatAttachment>,
    maxTokens: Int,
    historyChars: Int,
    isGenerating: Boolean,
    onComposerChange: (String) -> Unit,
    onInjectContext: (ContextInjectionSource) -> Unit,
    onOpenAttachSheet: () -> Unit,
    onMicClick: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSendClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(InfinityVoidBg).imePadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
        // @ Multi-Module Context Injector bar
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
            items(ContextInjectionSource.entries) { src ->
                Surface(
                    color = InfinitySurfaceElevated,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, InfinityBorderSubtle),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onInjectContext(src) }.testTag("inject_${src.name.lowercase()}")
                ) {
                    Text(src.tag, style = MaterialTheme.typography.labelSmall, color = InfinityGold, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                }
            }
        }

        if (composerText.isNotBlank() || stagedAttachments.isNotEmpty()) {
            val safeMaxTokens = maxTokens.coerceAtLeast(256)
            val estimatedTokens = ((historyChars + composerText.length + stagedAttachments.size * 180) / 4).coerceAtLeast(1)
            val ratio = (estimatedTokens.toFloat() / safeMaxTokens.toFloat()).coerceIn(0f, 1f)
            val barColor = if (ratio > 0.85f) InfinityWarningAmber else InfinityGold
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("chat_context_budget_bar")
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Presupuesto de contexto en escena",
                        style = MaterialTheme.typography.labelSmall,
                        color = InfinityTextSecondary
                    )
                    Text(
                        text = "~$estimatedTokens / $safeMaxTokens tokens",
                        style = MaterialTheme.typography.labelSmall,
                        color = barColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                LinearProgressIndicator(
                    progress = { ratio },
                    color = barColor,
                    trackColor = InfinitySurfaceElevated,
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp))
                )
            }
        }

        if (stagedAttachments.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                items(stagedAttachments, key = { it.id }) { item ->
                    Surface(color = InfinitySurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.5f))) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
                            if (item.type == AttachmentType.IMAGE || item.type == AttachmentType.VIDEO) {
                                AsyncImage(model = Uri.parse(item.uriString), contentDescription = item.displayName, contentScale = ContentScale.Crop, modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)))
                            } else {
                                Icon(Icons.Outlined.Description, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(item.displayName, style = MaterialTheme.typography.labelMedium, color = InfinityTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
                            IconButton(onClick = { onRemoveAttachment(item.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Quitar adjunto", tint = InfinityTextSecondary, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }

        Surface(color = InfinitySurfaceDark, shape = RoundedCornerShape(26.dp), border = BorderStroke(1.dp, InfinityBorderSubtle), modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
                IconButton(onClick = onOpenAttachSheet, modifier = Modifier.testTag("composer_attach_button")) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = stringResource(R.string.cd_attach), tint = InfinityTextSecondary)
                }
                IconButton(onClick = onMicClick, modifier = Modifier.testTag("composer_mic_button")) {
                    Icon(Icons.Rounded.Mic, contentDescription = stringResource(R.string.cd_mic), tint = InfinityTextSecondary)
                }
                Surface(color = InfinityVoidBg, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, InfinityBorderSubtle), modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        if (composerText.isEmpty()) {
                            Text(stringResource(R.string.input_placeholder), style = MaterialTheme.typography.bodyLarge, color = InfinityTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        BasicTextField(
                            value = composerText,
                            onValueChange = onComposerChange,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = InfinityTextPrimary),
                            cursorBrush = SolidColor(InfinityGold),
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth().testTag("composer_text_input")
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = InfinityGold,
                    shape = CircleShape,
                    modifier = Modifier.size(46.dp).clip(CircleShape).clickable(enabled = !isGenerating, onClick = onSendClick).testTag("composer_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isGenerating) CircularProgressIndicator(color = InfinityOnGold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        else Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.cd_send), tint = InfinityOnGold, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(stringResource(R.string.input_helper), style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun AttachmentSheetOption(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(color = InfinitySurfaceCard, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, InfinityBorderSubtle), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = InfinityTextPrimary)
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = InfinityTextSecondary)
            }
        }
    }
}

private fun launchVoiceDictation(context: Context, launcher: androidx.activity.result.ActivityResultLauncher<Intent>, onError: (String) -> Unit) {
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla para dictar a Infinity…")
    }
    try { launcher.launch(intent) } catch (_: Exception) { onError("Dictado por voz no disponible en este emulador/dispositivo") }
}
