package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiRepository
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.AssistantInferenceConfig
import com.example.data.ai.PlaceholderAiRepository
import com.example.data.assistant.AssistantCoreEngine
import com.example.data.connections.ConnectionAuthType
import com.example.data.connections.UniversalConnectionRecord
import com.example.data.connections.UniversalConnectionsRepository
import com.example.data.local.AssistantMemoryEntity
import com.example.data.local.AssistantRuleEntity
import com.example.data.local.AssistantSkillEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.example.data.local.BackupPreviewInfo
import com.example.data.local.BackupRestoreManager
import com.example.data.local.DeviceDiagnostics
import com.example.data.local.InfinityDatabase
import com.example.data.local.InfinityRepository
import com.example.data.local.InfinitySettings
import com.example.data.local.PreferencesRepository
import com.example.data.local.ServerConnectorEntity
import com.example.data.local.StudioFileEntity
import com.example.data.local.StudioProjectEntity
import com.example.data.network.InfinityEnvironmentObserver
import com.example.data.orchestrator.AlphaBridgeCommandRequest
import com.example.data.orchestrator.AlphaBridgeCommandResponse
import com.example.data.orchestrator.AuditEvent
import com.example.data.orchestrator.CacheQuotaSnapshot
import com.example.data.orchestrator.CapabilityDescriptor
import com.example.data.orchestrator.ErrorLayerCategory
import com.example.data.orchestrator.HybridTaskRouter
import com.example.data.orchestrator.InfinityInternalBus
import com.example.data.orchestrator.InfinityLayerError
import com.example.data.orchestrator.OrchestratorLifecycleState
import com.example.data.orchestrator.SpecialistModelSpec
import com.example.data.orchestrator.StartupHealthSnapshot
import com.example.data.orchestrator.StartupPhaseStep
import com.example.data.orchestrator.TaskContinuityEntry
import com.example.data.orchestrator.TaskRequest
import com.example.data.orchestrator.TaskResult
import com.example.data.orchestrator.TaskStatus
import com.example.data.rmee.RmeeRegistryRepository
import com.example.data.rmee.RmeeSnapshot
import com.example.data.terminal.TerminalEngineRepository
import com.example.domain.model.AssistantSpecialtyProfile
import com.example.domain.model.AttachmentType
import com.example.domain.model.BrowserTabState
import com.example.domain.model.ChatAttachment
import com.example.domain.model.ContextInjectionSource
import com.example.domain.model.CoreModuleId
import com.example.domain.model.OnDeviceModelEntry
import com.example.domain.model.OrchestratorMode
import com.example.domain.model.PendingAssistantAction
import com.example.service.BackgroundSyncWorker
import com.example.service.OrchestratorForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface ChatStreamState {
    data object Idle : ChatStreamState
    data object Loading : ChatStreamState
    data class Streaming(val text: String, val modelBadge: String) : ChatStreamState
    data class Error(val message: String) : ChatStreamState
}

data class TerminalEntry(
    val id: String = UUID.randomUUID().toString(),
    val command: String,
    val output: String
)

class InfinityViewModel @JvmOverloads constructor(
    application: Application,
    private val aiRepository: AiRepository = PlaceholderAiRepository()
) : AndroidViewModel(application) {

    private val database = InfinityDatabase.getInstance(application)
    private val dao = database.infinityDao()
    private val repository = InfinityRepository(application, dao)
    private val assistantEngine = AssistantCoreEngine(application, dao)
    private val preferences = PreferencesRepository(application)
    private val rmeeRepo = RmeeRegistryRepository(application)
    private val hybridRouter = HybridTaskRouter(application)
    private val connectionsRepo = UniversalConnectionsRepository(application)
    private val backupManager = BackupRestoreManager(application)
    private val terminalBridgeRepo = TerminalEngineRepository(application)

    val busLifecycleState: StateFlow<OrchestratorLifecycleState> = InfinityInternalBus.lifecycleState
    val busTasks: StateFlow<List<TaskStatus>> = InfinityInternalBus.tasks
    val busAuditLog: StateFlow<List<AuditEvent>> = InfinityInternalBus.auditLog
    val busCapabilities: StateFlow<List<CapabilityDescriptor>> = InfinityInternalBus.capabilities
    val startupHealth: StateFlow<StartupHealthSnapshot> = InfinityInternalBus.startupHealth

    private val _backupsList = MutableStateFlow<List<File>>(emptyList())
    val backupsList: StateFlow<List<File>> = _backupsList.asStateFlow()

    private val _lastBackupPreview = MutableStateFlow<BackupPreviewInfo?>(null)
    val lastBackupPreview: StateFlow<BackupPreviewInfo?> = _lastBackupPreview.asStateFlow()

    private val _activeChatTaskId = MutableStateFlow<String?>(null)

    val settings: StateFlow<InfinitySettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), InfinitySettings())

    val sessions: StateFlow<List<ChatSessionEntity>> = repository.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val studioFiles: StateFlow<List<StudioFileEntity>> = repository.observeStudioFiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val connectors: StateFlow<List<ServerConnectorEntity>> = repository.observeConnectors()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val memories: StateFlow<List<AssistantMemoryEntity>> = repository.observeMemories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val rules: StateFlow<List<AssistantRuleEntity>> = repository.observeRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val skills: StateFlow<List<AssistantSkillEntity>> = repository.observeSkills()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<ChatMessageEntity>> = _activeSessionId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeMessages(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _streamState = MutableStateFlow<ChatStreamState>(ChatStreamState.Idle)
    val streamState: StateFlow<ChatStreamState> = _streamState.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _stagedAttachments = MutableStateFlow<List<ChatAttachment>>(emptyList())
    val stagedAttachments: StateFlow<List<ChatAttachment>> = _stagedAttachments.asStateFlow()

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    private val _diagnostics = MutableStateFlow<DeviceDiagnostics?>(null)
    val diagnostics: StateFlow<DeviceDiagnostics?> = _diagnostics.asStateFlow()

    private val _onDeviceModels = MutableStateFlow<List<OnDeviceModelEntry>>(emptyList())
    val onDeviceModels: StateFlow<List<OnDeviceModelEntry>> = _onDeviceModels.asStateFlow()

    private val _loadedModelPath = MutableStateFlow<String?>(null)
    private val _pendingAction = MutableStateFlow<PendingAssistantAction?>(null)
    val pendingAction: StateFlow<PendingAssistantAction?> = _pendingAction.asStateFlow()

    private val _activeBrowserTab = MutableStateFlow<BrowserTabState?>(null)
    val activeBrowserTab: StateFlow<BrowserTabState?> = _activeBrowserTab.asStateFlow()

    private val _matchingMessageSessionIds = MutableStateFlow<Set<String>>(emptySet())
    val matchingMessageSessionIds: StateFlow<Set<String>> = _matchingMessageSessionIds.asStateFlow()

    private val _terminalHistory = MutableStateFlow(
        listOf(TerminalEntry(command = "status", output = "Infinity Terminal Local inicializada (en proceso dentro de filesDir, cero puertos)."))
    )
    val terminalHistory: StateFlow<List<TerminalEntry>> = _terminalHistory.asStateFlow()

    private val _rmeeSnapshot = MutableStateFlow<RmeeSnapshot?>(null)
    val rmeeSnapshot: StateFlow<RmeeSnapshot?> = _rmeeSnapshot.asStateFlow()

    private val _continuityQueue = MutableStateFlow<List<TaskContinuityEntry>>(emptyList())
    val continuityQueue: StateFlow<List<TaskContinuityEntry>> = _continuityQueue.asStateFlow()

    private val _specialistPool = MutableStateFlow<List<SpecialistModelSpec>>(emptyList())
    val specialistPool: StateFlow<List<SpecialistModelSpec>> = _specialistPool.asStateFlow()

    private val _cacheQuota = MutableStateFlow(
        CacheQuotaSnapshot(0L, 1024L * 1024L * 1024L, 0L, 3L * 1024L * 1024L * 1024L)
    )
    val cacheQuota: StateFlow<CacheQuotaSnapshot> = _cacheQuota.asStateFlow()

    private val _universalConnections = MutableStateFlow<List<UniversalConnectionRecord>>(emptyList())
    val universalConnections: StateFlow<List<UniversalConnectionRecord>> = _universalConnections.asStateFlow()

    private val _activeOpenModules = MutableStateFlow(listOf(CoreModuleId.CHATBOT))
    val activeOpenModules: StateFlow<List<CoreModuleId>> = _activeOpenModules.asStateFlow()

    private val _pendingModuleOverflowTarget = MutableStateFlow<CoreModuleId?>(null)
    val pendingModuleOverflowTarget: StateFlow<CoreModuleId?> = _pendingModuleOverflowTarget.asStateFlow()

    private var generationJob: Job? = null

    init {
        viewModelScope.launch {
            runNonSimulatedStartup()
        }
    }

    private suspend fun runNonSimulatedStartup() {
        val app = getApplication<Application>()
        val steps = mutableListOf<StartupPhaseStep>()

        // 1. Terminal Universal Local
        val terminalReady = runCatching {
            File(app.filesDir, "terminal_env/home").mkdirs()
            true
        }.getOrDefault(false)
        steps.add(
            StartupPhaseStep(
                order = 1,
                moduleName = "Terminal Universal Local",
                status = if (terminalReady) "LISTO" else "ERROR",
                detail = if (terminalReady) "Entorno Bash-first en filesDir/terminal_env listo" else "No se pudo inicializar workspace",
                ready = terminalReady
            )
        )

        // 2. Chatbot Conversacional
        repository.ensureSeeded()
        steps.add(
            StartupPhaseStep(
                order = 2,
                moduleName = "Chatbot Conversacional",
                status = "LISTO",
                detail = "Repositorio Room inicializado y listo para sesiones",
                ready = true
            )
        )

        // 3. Orquestador Central & RMEE
        assistantEngine.ensureSeeded()
        refreshDiagnostics()
        steps.add(
            StartupPhaseStep(
                order = 3,
                moduleName = "Orquestador Central & RMEE",
                status = "LISTO",
                detail = "Bus tipado, router híbrido y registro RMEE activos",
                ready = true
            )
        )

        // 4. Memoria Persistente / RAG & Bóvedas protegidas
        backupManager.ensureIsolatedDirectories()
        listAvailableBackups()
        steps.add(
            StartupPhaseStep(
                order = 4,
                moduleName = "Memoria Persistente / RAG & Bóvedas",
                status = "LISTO",
                detail = "Carpetas protegidas (ia_locales, memoria_largo_plazo, vault) aisladas",
                ready = true
            )
        )

        // 5. Runtime IA / Escáner Modelos locales
        refreshOnDeviceModels()
        val foundModels = _onDeviceModels.value.size
        steps.add(
            StartupPhaseStep(
                order = 5,
                moduleName = "Runtime IA / Escáner Modelos",
                status = if (foundModels > 0) "MODELOS ($foundModels)" else "SIN GGUF",
                detail = if (foundModels > 0) "$foundModels modelo(s) local(es) detectado(s) en disco" else "Escaneo real completado (0 modelos importados aún)",
                ready = true
            )
        )

        refreshOrchestratorState()

        val (totalRamMb, availRamMb) = runCatching {
            val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mem = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mem)
            (mem.totalMem / (1024L * 1024L)) to (mem.availMem / (1024L * 1024L))
        }.getOrDefault(0L to 0L)

        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "N/D"
        val freeStorageMb = runCatching { app.filesDir.usableSpace / (1024L * 1024L) }.getOrDefault(0L)

        InfinityInternalBus.updateStartupHealth(
            StartupHealthSnapshot(
                initialized = true,
                totalRamMb = totalRamMb,
                availRamMb = availRamMb,
                primaryAbi = primaryAbi,
                freeStorageMb = freeStorageMb,
                steps = steps,
                completedAtMs = System.currentTimeMillis()
            )
        )

        registerCoreCapabilities(foundModels)
        InfinityInternalBus.recordAudit(
            sourceModule = "StartupSequence",
            action = "STARTUP_COMPLETE",
            detail = "5 fases verificadas · RAM libre ${availRamMb}/${totalRamMb} MB · ABI=$primaryAbi · Disco=${freeStorageMb} MB"
        )
    }

    private fun registerCoreCapabilities(localModelsCount: Int) {
        val descriptors = listOf(
            CapabilityDescriptor("chatbot", "Chatbot IA", true, "En línea", "Chat con historial Room, TTS, dictado y router híbrido"),
            CapabilityDescriptor("studio", "Infinity Studio", true, "En línea", "Editor de código, snippets y pipeline local de compilación"),
            CapabilityDescriptor("tools", "Taller & OTG", true, "En línea", "Diagnóstico hardware, perfil térmico y gestión OTG/bóveda"),
            CapabilityDescriptor("system", "Sistema & APKs", true, "En línea", "Inspección de paquetes instalados y exportación solo-lectura"),
            CapabilityDescriptor("files", "Explorador & Bóveda", true, "En línea", "Archivos internos, bóveda aislada y escáner SHA-256 de duplicados"),
            CapabilityDescriptor("browser", "Navegador Seguro", true, "En línea", "WebView aislado con filtro de trackers, análisis de riesgo URL y TLS explícito"),
            CapabilityDescriptor("terminal", "Terminal Local", true, "En línea", "Shell local en proceso dentro de filesDir sin puertos abiertos"),
            CapabilityDescriptor("server", "MCP & Skills", true, "En línea", "Orquestación de skills, conectores y trazas Rayos X sanitizadas"),
            CapabilityDescriptor("security", "Escudo de Red", true, "En línea", "Auditoría de configuración red, WebRTC/ARP y reglas defensivas"),
            CapabilityDescriptor("media", "Media3 & Audio", true, "En línea", "Reproductor local, visor técnico con limpieza EXIF y grabadora"),
            CapabilityDescriptor("portal", "Portal & Web", true, "En línea", "Catálogo APK SHA-256 y constructor HTML5 local (sin hosting remoto)"),
            CapabilityDescriptor("automation", "Automatización", true, "En línea", "Reglas condicionales AND/OR/NOT y modo simulación seguro"),
            CapabilityDescriptor("alpha", "Alpha Ω", true, "En línea", "Laboratorio de auditoría aislado conectado únicamente vía Puente Terminal (${localModelsCount} GGUF)")
        )
        descriptors.forEach { InfinityInternalBus.registerCapability(it) }
    }

    fun refreshOrchestratorState() {
        viewModelScope.launch {
            val s = settings.value
            val models = _onDeviceModels.value
            _rmeeSnapshot.value = rmeeRepo.loadOrInitialize(
                lastEvolutionCheckMs = s.lastEvolutionCheckMs,
                hasLocalModels = models.isNotEmpty()
            )
            _continuityQueue.value = hybridRouter.loadContinuityQueue()
            _specialistPool.value = hybridRouter.getSpecialistPoolCatalog(models)
            _cacheQuota.value = hybridRouter.getCacheQuotaSnapshot()
            _universalConnections.value = connectionsRepo.loadAll()
        }
    }

    fun requestOpenWorkspaceModule(module: CoreModuleId): Boolean {
        val current = _activeOpenModules.value
        if (module in current) {
            _activeOpenModules.value = current.filter { it != module } + module
            return true
        }
        if (current.size < MAX_OPEN_MODULES) {
            _activeOpenModules.value = current + module
            return true
        }
        _pendingModuleOverflowTarget.value = module
        return false
    }

    fun dismissModuleOverflowDialog() {
        _pendingModuleOverflowTarget.value = null
    }

    fun replaceActiveModuleAndOpen(moduleToClose: CoreModuleId): CoreModuleId? {
        val target = _pendingModuleOverflowTarget.value ?: return null
        val updated = _activeOpenModules.value.filter { it != moduleToClose } + target
        _activeOpenModules.value = updated.takeLast(MAX_OPEN_MODULES)
        _pendingModuleOverflowTarget.value = null
        return target
    }

    fun markPermissionsAuditCompleted() {
        viewModelScope.launch {
            preferences.markPermissionsAuditCompleted(true)
            refreshOrchestratorState()
        }
    }

    fun runEvolutionAuditNow() {
        viewModelScope.launch {
            val snap = rmeeRepo.recordEvolutionAudit("Verificación manual de estado, dependencias y cuotas")
            preferences.recordEvolutionCheck(snap.lastEvolutionCheckMs)
            _rmeeSnapshot.value = snap
            _uiNotice.value = "Auditoría Evolution registrada en RMEE"
        }
    }

    fun buildSanitizedRayosXJson(): String {
        val s = settings.value
        val quota = hybridRouter.getCacheQuotaSnapshot()
        val pendingCount = hybridRouter.loadContinuityQueue().count {
            it.status.name == "PENDING_CONNECTIVITY"
        }
        return rmeeRepo.exportSanitizedRayosXJson(
            activeModeLabel = s.activeMode.label,
            isOfflineMode = s.isOfflineMode,
            pendingQueueCount = pendingCount,
            cacheUsedMb = quota.cacheUsedMb,
            backupUsedMb = quota.backupUsedMb,
            permissionsAuditDone = s.permissionsAuditCompleted
        )
    }

    fun resumePendingContinuityItems() {
        viewModelScope.launch {
            val pending = hybridRouter.loadContinuityQueue().filter { it.status.name == "PENDING_CONNECTIVITY" }
            if (pending.isEmpty()) {
                _uiNotice.value = "No hay subtareas pendientes en la cola"
                return@launch
            }
            if (settings.value.isOfflineMode || !hybridRouter.isNetworkOnline()) {
                _uiNotice.value = "Sin red activa: las ${pending.size} subtareas siguen en espera"
                return@launch
            }
            pending.forEach { entry ->
                hybridRouter.markResumed(entry.id)
            }
            _continuityQueue.value = hybridRouter.loadContinuityQueue()
            _uiNotice.value = "Reanudación idempotente completada (${pending.size} subtarea(s))"
        }
    }

    fun clearCompletedContinuityItems() {
        viewModelScope.launch {
            _continuityQueue.value = hybridRouter.clearResumedEntries()
        }
    }

    fun upsertUniversalConnection(
        id: String?,
        name: String,
        category: String,
        authType: ConnectionAuthType,
        endpointOrTarget: String,
        rawSecret: String,
        isConnected: Boolean
    ) {
        viewModelScope.launch {
            _universalConnections.value = connectionsRepo.upsertConnection(
                id, name, category, authType, endpointOrTarget, rawSecret, isConnected
            )
            _uiNotice.value = "Conexión '$name' guardada (secreto enmascarado)"
        }
    }

    fun toggleUniversalConnection(id: String) {
        viewModelScope.launch {
            _universalConnections.value = connectionsRepo.toggleConnection(id)
        }
    }

    fun updateActiveBrowserTab(tab: BrowserTabState?) { _activeBrowserTab.value = tab }
    fun updateComposerText(value: String) { _composerText.value = value }
    fun clearNotice() { _uiNotice.value = null }

    fun appendDictatedText(spoken: String) {
        if (spoken.isBlank()) return
        val current = _composerText.value
        _composerText.value = if (current.isBlank()) spoken.trim() else "${current.trimEnd()} ${spoken.trim()}"
    }

    fun startNewChat() {
        generationJob?.cancel()
        _streamState.value = ChatStreamState.Idle
        _activeSessionId.value = null
        _stagedAttachments.value = emptyList()
        _composerText.value = ""
    }

    fun selectSession(sessionId: String) {
        generationJob?.cancel()
        _streamState.value = ChatStreamState.Idle
        _activeSessionId.value = sessionId
    }

    fun togglePinSession(sessionId: String) {
        viewModelScope.launch { repository.togglePinSession(sessionId) }
    }

    fun updateSessionMetadata(sessionId: String, folderName: String, tagsCsv: String) {
        viewModelScope.launch {
            repository.updateSessionMetadata(sessionId, folderName, tagsCsv)
            _uiNotice.value = "Sesión organizada en carpeta '$folderName'"
        }
    }

    fun searchHistoryFullText(query: String) {
        viewModelScope.launch {
            _matchingMessageSessionIds.value = repository.findSessionIdsMatching(query)
        }
    }

    fun branchFromMessage(messageId: String) {
        val currentId = _activeSessionId.value ?: return
        viewModelScope.launch {
            val branch = repository.branchSessionFromMessage(currentId, messageId, settings.value.activeMode.name)
            if (branch != null) {
                _activeSessionId.value = branch.id
                _uiNotice.value = "Conversación bifurcada (${branch.folioTag})"
            }
        }
    }

    fun editPromptAndRegenerate(messageId: String, newPrompt: String) {
        val currentId = _activeSessionId.value ?: return
        val clean = newPrompt.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            if (repository.replaceMessageAndTruncateAfter(currentId, messageId, clean)) {
                sendMessage(overridePrompt = clean, appendUserBubble = false, bypassSafetyCheck = true)
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            if (_activeSessionId.value == sessionId) _activeSessionId.value = null
            repository.deleteSession(sessionId)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            _activeSessionId.value = null
            repository.clearAllHistory()
            _uiNotice.value = "Historial local eliminado"
        }
    }

    fun attachMedia(uri: Uri, type: AttachmentType) {
        viewModelScope.launch {
            _stagedAttachments.value = _stagedAttachments.value + repository.readAttachment(uri, type)
        }
    }

    fun attachTextDocuments(uris: List<Uri>) {
        viewModelScope.launch {
            val currentDocs = _stagedAttachments.value.count { it.type == AttachmentType.TEXT_DOCUMENT }
            val remainingSlots = (MAX_TEXT_DOCUMENTS - currentDocs).coerceAtLeast(0)
            if (remainingSlots == 0) {
                _uiNotice.value = "Máximo 5 documentos de texto por mensaje"
                return@launch
            }
            val selected = uris.take(remainingSlots)
            val newAttachments = mutableListOf<ChatAttachment>()
            var rejectedNonText = false
            for (uri in selected) {
                val item = repository.readAttachment(uri, AttachmentType.TEXT_DOCUMENT)
                if (isSupportedTextDocument(item.displayName, item.mimeType)) newAttachments.add(item) else rejectedNonText = true
            }
            if (newAttachments.isNotEmpty()) _stagedAttachments.value = _stagedAttachments.value + newAttachments
            if (uris.size > remainingSlots) {
                _uiNotice.value = "Solo se adjuntaron $remainingSlots documentos (máximo 5 documentos de texto)"
            } else if (rejectedNonText) {
                _uiNotice.value = "Solo se permiten documentos de texto (.txt, .md, .kt, .py, .json, .csv, .log)"
            }
        }
    }

    fun removeAttachment(id: String) {
        _stagedAttachments.value = _stagedAttachments.value.filterNot { it.id == id }
    }

    fun injectContextSnippet(source: ContextInjectionSource, activeProject: StudioProjectEntity?) {
        viewModelScope.launch {
            val snippet = assistantEngine.buildContextInjection(
                source = source,
                activeProject = activeProject,
                activeBrowserTab = _activeBrowserTab.value,
                settings = settings.value
            )
            val current = _composerText.value
            _composerText.value = if (current.isBlank()) snippet else "$current\n$snippet"
        }
    }

    fun confirmOrDismissPendingAction(approved: Boolean) {
        val pending = _pendingAction.value ?: return
        _pendingAction.value = null
        if (approved) {
            sendMessage(overridePrompt = pending.commandOrPayload, bypassSafetyCheck = true)
        } else {
            _uiNotice.value = "Acción bloqueada por guardia de reglas"
        }
    }

    fun sendMessage(
        overridePrompt: String? = null,
        appendUserBubble: Boolean = true,
        bypassSafetyCheck: Boolean = false
    ) {
        val rawPrompt = (overridePrompt ?: _composerText.value).trim()
        val attachments = _stagedAttachments.value
        if (rawPrompt.isBlank() && attachments.isEmpty()) return

        if (!bypassSafetyCheck && rawPrompt.isNotBlank()) {
            val guarded = assistantEngine.evaluateSafetyRules(rawPrompt, rules.value)
            if (guarded != null) {
                _pendingAction.value = guarded
                return
            }
        }

        if (overridePrompt == null) _composerText.value = ""
        _stagedAttachments.value = emptyList()

        generationJob?.cancel()
        val taskStatus = InfinityInternalBus.dispatchTask(
            TaskRequest(
                sourceModule = "Chatbot",
                targetModule = "Orquestador Central",
                actionName = "CHAT_INFERENCE",
                payloadSummary = rawPrompt.ifBlank { "Adjuntos (${attachments.size})" }
            )
        )
        _activeChatTaskId.value = taskStatus.taskId

        generationJob = viewModelScope.launch {
            try {
                InfinityInternalBus.updateTaskState(
                    taskStatus.taskId,
                    OrchestratorLifecycleState.ANALYZING,
                    "Evaluando sesión y contexto local"
                )
                val s = settings.value
                val sessionId = _activeSessionId.value ?: run {
                    val title = rawPrompt.ifBlank { attachments.firstOrNull()?.displayName ?: "Nueva charla" }
                    val created = repository.createSession(title, s.activeMode.name)
                    _activeSessionId.value = created.id
                    created.id
                }

                repository.touchSession(
                    sessionId = sessionId,
                    titleIfEmpty = rawPrompt.ifBlank { attachments.firstOrNull()?.displayName ?: "Charla" },
                    modeName = s.activeMode.name
                )

                if (appendUserBubble) {
                    val attachSummary = attachments.joinToString(" · ") {
                        val icon = when (it.type) {
                            AttachmentType.IMAGE -> "Imagen"
                            AttachmentType.VIDEO -> "Video"
                            AttachmentType.TEXT_DOCUMENT -> "Doc"
                        }
                        "$icon: ${it.displayName}"
                    }
                    repository.saveMessage(
                        ChatMessageEntity(
                            id = UUID.randomUUID().toString(),
                            sessionId = sessionId,
                            role = "user",
                            text = rawPrompt.ifBlank { "Adjuntos enviados para análisis" },
                            modelBadge = s.activeMode.label,
                            attachmentsSummary = attachSummary,
                            attachmentUrisCsv = attachments.filter { it.type != AttachmentType.TEXT_DOCUMENT }
                                .joinToString("|") { it.uriString },
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }

                if (RmeeRegistryRepository.isRayosXCommand(rawPrompt)) {
                    val rayosXJson = buildSanitizedRayosXJson()
                    val responseText = buildString {
                        appendLine("Aquí tienes el estado técnico real **Rayos X de Infinity** (sanitizado sin llaves, tokens ni cookies):")
                        appendLine()
                        appendLine("```json")
                        appendLine(rayosXJson)
                        appendLine("```")
                    }
                    repository.saveMessage(
                        ChatMessageEntity(
                            id = UUID.randomUUID().toString(),
                            sessionId = sessionId,
                            role = "model",
                            text = responseText,
                            modelBadge = "RMEE · Rayos X Infinity",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    _streamState.value = ChatStreamState.Idle
                    InfinityInternalBus.completeTask(TaskResult(taskStatus.taskId, true, "Rayos X generado"))
                    _activeChatTaskId.value = null
                    refreshOrchestratorState()
                    return@launch
                }

                InfinityInternalBus.updateTaskState(
                    taskStatus.taskId,
                    OrchestratorLifecycleState.PLANNING,
                    "Enrutando proveedor/modelo especializado"
                )
                val history = repository.getMessagesOnce(sessionId)
                val activeConnectors = connectors.value.filter { it.isEnabled }.map { it.name }
                val profile = AssistantSpecialtyProfile.entries.firstOrNull { it.id == s.assistantProfileId }
                    ?: AssistantSpecialtyProfile.GENERAL
                val pinnedMems = memories.value.filter { it.isPinned }.map { "${it.title}: ${it.content}" }
                val decision = hybridRouter.routeTask(
                    prompt = rawPrompt,
                    mode = s.activeMode,
                    attachments = attachments,
                    isOfflineMode = s.isOfflineMode,
                    installedModels = _onDeviceModels.value,
                    activeLocalModelName = s.activeLocalModel
                )
                val installedPath = decision.selectedLocalModel?.absolutePath
                refreshOrchestratorState()

                if (InfinityInternalBus.isTaskCancelled(taskStatus.taskId)) {
                    _streamState.value = ChatStreamState.Idle
                    _activeChatTaskId.value = null
                    return@launch
                }

                val config = AssistantInferenceConfig(
                    profile = profile,
                    systemPrompt = s.baseSystemPrompt,
                    hardwareDelegate = s.hardwareDelegate,
                    cpuThreads = s.cpuThreads,
                    contextSize = s.contextSize,
                    topK = s.topK,
                    topP = s.topP,
                    repeatPenalty = s.repeatPenalty,
                    memoriesCount = memories.value.size,
                    activeRulesCount = rules.value.count { it.isEnabled },
                    activeSkillsCount = skills.value.count { it.isEnabled },
                    activePinnedMemories = pinnedMems,
                    installedLocalModelPath = installedPath
                )

                InfinityInternalBus.updateTaskState(
                    taskStatus.taskId,
                    OrchestratorLifecycleState.EXECUTING,
                    "Generando respuesta (${decision.enginePath})"
                )
                _streamState.value = ChatStreamState.Loading
                aiRepository.streamResponse(
                    prompt = rawPrompt,
                    mode = s.activeMode,
                    history = history,
                    attachments = attachments,
                    isOfflineMode = s.isOfflineMode,
                    activeLocalModel = s.activeLocalModel,
                    temperature = s.temperature,
                    enabledConnectors = activeConnectors,
                    inferenceConfig = config
                ).collect { event ->
                    if (InfinityInternalBus.isTaskCancelled(taskStatus.taskId)) {
                        throw CancellationException("Tarea cancelada desde bus")
                    }
                    when (event) {
                        is AiStreamEvent.Chunk -> _streamState.value = ChatStreamState.Streaming(event.accumulatedText, event.modelBadge)
                        is AiStreamEvent.Completed -> {
                            _streamState.value = ChatStreamState.Idle
                            repository.saveMessage(
                                ChatMessageEntity(
                                    id = UUID.randomUUID().toString(),
                                    sessionId = sessionId,
                                    role = "model",
                                    text = event.fullText,
                                    modelBadge = event.modelBadge,
                                    isPlaceholderNotice = event.isPlaceholder,
                                    createdAt = System.currentTimeMillis()
                                )
                            )
                            InfinityInternalBus.completeTask(
                                TaskResult(taskStatus.taskId, true, "Respuesta guardada (${event.modelBadge})")
                            )
                            _activeChatTaskId.value = null
                        }
                    }
                }
            } catch (e: CancellationException) {
                _streamState.value = ChatStreamState.Idle
                if (!InfinityInternalBus.isTaskCancelled(taskStatus.taskId)) {
                    InfinityInternalBus.cancelTask(taskStatus.taskId, "Generación interrumpida")
                }
                _activeChatTaskId.value = null
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "No se pudo completar la respuesta"
                _streamState.value = ChatStreamState.Error(msg)
                InfinityInternalBus.completeTask(
                    TaskResult(
                        taskStatus.taskId,
                        false,
                        msg,
                        InfinityLayerError(ErrorLayerCategory.ORCHESTRATOR, "CHAT_EXEC_FAIL", msg)
                    )
                )
                _activeChatTaskId.value = null
            }
        }
    }

    fun cancelActiveTask(taskId: String) {
        InfinityInternalBus.cancelTask(taskId, "Cancelado manualmente por el usuario")
        if (_activeChatTaskId.value == taskId) {
            generationJob?.cancel()
            _streamState.value = ChatStreamState.Idle
            _activeChatTaskId.value = null
        }
        _uiNotice.value = "Tarea detenida y marcada como cancelada en el bus"
    }

    fun regenerateLastResponse() {
        val lastUserMessage = activeMessages.value.lastOrNull { it.role == "user" } ?: return
        sendMessage(overridePrompt = lastUserMessage.text, appendUserBubble = true, bypassSafetyCheck = true)
    }

    fun exportActiveSession(destUri: Uri, format: String) {
        val sid = _activeSessionId.value ?: return
        viewModelScope.launch {
            val session = repository.getSessionById(sid) ?: return@launch
            val msgs = repository.getMessagesOnce(sid)
            assistantEngine.exportSessionToUri(destUri, session, msgs, format)
                .onSuccess { _uiNotice.value = it }
                .onFailure { _uiNotice.value = "Error al exportar: ${it.localizedMessage}" }
        }
    }

    fun saveCodeAsRecipe(fileName: String, content: String) {
        viewModelScope.launch {
            val out = assistantEngine.saveCodeSnippetAsRecipe(fileName, content)
            _uiNotice.value = "Receta guardada en Taller: ${out.name}"
        }
    }

    fun upsertMemory(id: String?, category: String, title: String, content: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.upsertMemory(
                AssistantMemoryEntity(
                    id = id ?: UUID.randomUUID().toString(),
                    category = category.ifBlank { "Preferencia" },
                    title = title.trim().ifBlank { "Nota" },
                    content = content.trim(),
                    isPinned = pinned,
                    updatedAt = System.currentTimeMillis()
                )
            )
            _uiNotice.value = "Memoria guardada"
        }
    }

    fun deleteMemory(id: String) = viewModelScope.launch { repository.deleteMemory(id) }

    fun upsertRule(id: String?, title: String, ruleText: String, requiresConfirmation: Boolean, enabled: Boolean) {
        viewModelScope.launch {
            repository.upsertRule(
                AssistantRuleEntity(
                    id = id ?: UUID.randomUUID().toString(),
                    title = title.trim().ifBlank { "Regla" },
                    ruleText = ruleText.trim(),
                    requiresConfirmation = requiresConfirmation,
                    isEnabled = enabled,
                    createdAt = System.currentTimeMillis()
                )
            )
            _uiNotice.value = "Regla de guardia actualizada"
        }
    }

    fun deleteRule(id: String) = viewModelScope.launch { repository.deleteRule(id) }

    fun upsertSkill(id: String?, name: String, category: String, description: String, scriptOrJson: String, enabled: Boolean, isBuiltIn: Boolean = false) {
        viewModelScope.launch {
            repository.upsertSkill(
                AssistantSkillEntity(
                    id = id ?: UUID.randomUUID().toString(),
                    name = name.trim().ifBlank { "Skill local" },
                    category = category.trim().ifBlank { "Personalizada" },
                    description = description.trim(),
                    scriptOrJson = scriptOrJson.trim(),
                    isBuiltIn = isBuiltIn,
                    isEnabled = enabled,
                    updatedAt = System.currentTimeMillis()
                )
            )
            _uiNotice.value = "Skill MCP guardada"
        }
    }

    fun deleteSkill(id: String) = viewModelScope.launch { repository.deleteSkill(id) }

    fun executeSkillIntoChat(skill: AssistantSkillEntity, activeProject: StudioProjectEntity?) {
        val task = InfinityInternalBus.dispatchTask(
            TaskRequest(
                sourceModule = "MCP & Skills",
                targetModule = "Chatbot",
                actionName = "EXEC_SKILL",
                payloadSummary = skill.name
            )
        )
        viewModelScope.launch {
            InfinityInternalBus.updateTaskState(task.taskId, OrchestratorLifecycleState.EXECUTING, "Ejecutando skill ${skill.name}")
            val mdOutput = assistantEngine.executeSkill(skill, activeProject, _activeBrowserTab.value, settings.value)
            val s = settings.value
            val sid = _activeSessionId.value ?: repository.createSession("Skill · ${skill.name}", s.activeMode.name).id.also {
                _activeSessionId.value = it
            }
            repository.saveMessage(
                ChatMessageEntity(
                    id = UUID.randomUUID().toString(),
                    sessionId = sid,
                    role = "model",
                    text = mdOutput,
                    modelBadge = "MCP Skill · ${skill.category}",
                    createdAt = System.currentTimeMillis()
                )
            )
            InfinityInternalBus.completeTask(TaskResult(task.taskId, true, "Skill '${skill.name}' completada"))
            _uiNotice.value = "Skill '${skill.name}' ejecutada en proceso"
        }
    }

    fun refreshOnDeviceModels() {
        viewModelScope.launch {
            _onDeviceModels.value = assistantEngine.scanOnDeviceModels(settings.value, _loadedModelPath.value)
        }
    }

    fun selectOnDeviceModel(model: OnDeviceModelEntry) {
        viewModelScope.launch {
            val availMb = assistantEngine.purgeRamAndReturnAvailableMb()
            _loadedModelPath.value = model.absolutePath
            preferences.setActiveLocalModel(model.fileName)
            refreshOnDeviceModels()
            InfinityInternalBus.recordAudit(
                sourceModule = "RuntimeIA",
                action = "MODEL_RAM_SWITCH",
                detail = "RAM purgada (${availMb}MB libres) · Activado ${model.fileName} sin eliminar modelos/memoria persistente"
            )
            _uiNotice.value = "RAM purgada (${availMb}MB libres) · Cargado ${model.fileName}"
        }
    }

    fun importOnDeviceModel(uri: Uri) {
        viewModelScope.launch {
            assistantEngine.importModelFromUri(uri).onSuccess { name ->
                refreshDiagnostics()
                refreshOnDeviceModels()
                _uiNotice.value = "Modelo importado: $name"
            }.onFailure { _uiNotice.value = it.localizedMessage ?: "Error al importar modelo" }
        }
    }

    fun deleteOnDeviceModel(model: OnDeviceModelEntry) {
        viewModelScope.launch {
            assistantEngine.deleteLocalModel(model.absolutePath)
            if (_loadedModelPath.value == model.absolutePath) _loadedModelPath.value = null
            refreshOnDeviceModels()
            _uiNotice.value = "Modelo eliminado de almacenamiento interno"
        }
    }

    fun purgeRamQuick() {
        viewModelScope.launch {
            val avail = assistantEngine.purgeRamAndReturnAvailableMb()
            InfinityInternalBus.recordAudit(
                sourceModule = "MemoryGuard",
                action = "RAM_PURGE",
                detail = "RAM liberada (${avail} MB disponibles) · Memorias persistentes y modelos intactos"
            )
            _uiNotice.value = "RAM optimizada · $avail MB disponibles (memoria y modelos intactos)"
        }
    }

    fun cleanReconstructibleCacheOnly() {
        viewModelScope.launch {
            val report = backupManager.cleanReconstructibleCacheOnly()
            refreshOrchestratorState()
            val kb = (report.freedBytes / 1024L).coerceAtLeast(0L)
            InfinityInternalBus.recordAudit(
                sourceModule = "BackupRestoreManager",
                action = "CLEAN_TEMP_CACHE_ONLY",
                detail = "Liberados $kb KB temporales · Carpetas protegidas preservadas: ${report.preservedProtectedFolders.joinToString()}"
            )
            _uiNotice.value = "Caché temporal limpiado ($kb KB) · ia_locales, memoria y bóveda intactas"
        }
    }

    fun listAvailableBackups() {
        _backupsList.value = backupManager.listBackups()
    }

    fun createProtectedBackup() {
        viewModelScope.launch {
            backupManager.exportProtectedBackupWithSha256(settings.value)
                .onSuccess { preview ->
                    _lastBackupPreview.value = preview
                    listAvailableBackups()
                    refreshOrchestratorState()
                    InfinityInternalBus.recordAudit(
                        sourceModule = "BackupRestoreManager",
                        action = "BACKUP_EXPORTED",
                        detail = "${preview.fileName} (${preview.sizeBytes} bytes) · SHA256=${preview.payloadSha256.take(12)}..."
                    )
                    _uiNotice.value = "Respaldo protegido creado: ${preview.fileName}"
                }
                .onFailure { err ->
                    _uiNotice.value = "Error en respaldo: ${err.localizedMessage}"
                }
        }
    }

    fun previewBackupFile(file: File) {
        backupManager.previewBackupManifest(file)
            .onSuccess { _lastBackupPreview.value = it }
            .onFailure { _uiNotice.value = "No se pudo leer respaldo: ${it.localizedMessage}" }
    }

    fun restoreBackupFile(file: File, overwriteConfirmed: Boolean) {
        viewModelScope.launch {
            backupManager.restoreBackup(file, overwriteConfirmed, preferences)
                .onSuccess { preview ->
                    _lastBackupPreview.value = preview
                    InfinityInternalBus.recordAudit(
                        sourceModule = "BackupRestoreManager",
                        action = "BACKUP_RESTORED",
                        detail = "Restaurado ${preview.fileName} (SHA-256 verificado)"
                    )
                    _uiNotice.value = "Respaldo restaurado y verificado (${preview.fileName})"
                }
                .onFailure { err ->
                    _uiNotice.value = "Restauración rechazada: ${err.localizedMessage}"
                }
        }
    }

    suspend fun executeAlphaTerminalCommand(subModule: String, rawCmd: String): AlphaBridgeCommandResponse {
        val app = getApplication<Application>()
        return InfinityInternalBus.dispatchAlphaTerminalBridge(
            request = AlphaBridgeCommandRequest(
                subModuleName = subModule,
                command = rawCmd
            )
        ) { safeCmd ->
            val result = terminalBridgeRepo.executeCommand(
                rawCommand = safeCmd,
                currentDirPath = terminalBridgeRepo.getDefaultHomePath(),
                envVars = mapOf("SOURCE" to "ALPHA_OMEGA", "ISOLATED_BRIDGE" to "1"),
                settings = settings.value,
                networkEnv = InfinityEnvironmentObserver.getInstance(app).networkEnv.value
            )
            result.outputLines.joinToString("\n").ifBlank { "Comando ejecutado vía puente aislado: $safeCmd" }
        }
    }

    fun setMode(mode: OrchestratorMode) = viewModelScope.launch { preferences.setActiveMode(mode) }
    fun setOfflineMode(offline: Boolean) = viewModelScope.launch { preferences.setOfflineMode(offline) }
    fun setTemperature(value: Float) = viewModelScope.launch { preferences.setTemperature(value) }
    fun setMaxTokens(tokens: Int) = viewModelScope.launch { preferences.setMaxTokens(tokens) }
    fun toggleModule(moduleId: String, online: Boolean) = viewModelScope.launch { preferences.setModuleOnline(moduleId, online) }

    fun setActiveLocalModel(modelName: String) {
        viewModelScope.launch {
            preferences.setActiveLocalModel(modelName)
            refreshOnDeviceModels()
            _uiNotice.value = "Modelo activo: $modelName (política 1 modelo en RAM)"
        }
    }

    fun updateAssistantPrefs(profileId: String? = null, handsFree: Boolean? = null, bubbleOpacity: Float? = null, bubbleSnap: Boolean? = null) {
        viewModelScope.launch { preferences.updateAssistantPrefs(profileId, handsFree, bubbleOpacity, bubbleSnap) }
    }

    fun updateBubbleSettings(
        side: String? = null,
        yFraction: Float? = null,
        sizeDp: Float? = null,
        glowIntensity: Float? = null,
        hidden: Boolean? = null
    ) {
        viewModelScope.launch { preferences.updateBubbleSettings(side, yFraction, sizeDp, glowIntensity, hidden) }
    }

    fun updateTtsSettings(
        localeTag: String? = null,
        pitch: Float? = null,
        rate: Float? = null,
        volume: Float? = null
    ) {
        viewModelScope.launch {
            preferences.updateAppearance(
                ttsLocaleTag = localeTag,
                ttsPitch = pitch,
                ttsRate = rate,
                ttsVolume = volume
            )
        }
    }

    fun updateInferenceConfig(contextSize: Int, cpuThreads: Int, topK: Int, topP: Float, repeatPenalty: Float, delegate: String, systemPrompt: String) {
        viewModelScope.launch {
            preferences.updateLocalAiConfig(contextSize, cpuThreads, topK, topP, repeatPenalty, delegate, systemPrompt, settings.value.autonomousCycleHours)
            refreshOnDeviceModels()
            _uiNotice.value = "Hiperparámetros de inferencia aplicados"
        }
    }

    fun setForegroundNotification(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setForegroundNotifications(enabled)
            val app = getApplication<Application>()
            if (enabled) {
                runCatching { OrchestratorForegroundService.start(app) }
                    .onSuccess { _uiNotice.value = "Notificación en primer plano activada" }
                    .onFailure { _uiNotice.value = "No se pudo iniciar servicio en primer plano: ${it.localizedMessage}" }
            } else {
                runCatching { OrchestratorForegroundService.stop(app) }
                _uiNotice.value = "Notificación en primer plano desactivada"
            }
        }
    }

    fun setBackgroundNotification(enabled: Boolean) = viewModelScope.launch { preferences.setBackgroundNotifications(enabled) }

    fun triggerBackgroundNotification() {
        runCatching {
            BackgroundSyncWorker.enqueueDiagnosticNotification(getApplication(), delaySeconds = 1L)
            _uiNotice.value = "Tarea en segundo plano programada con WorkManager"
        }.onFailure { _uiNotice.value = "WorkManager en espera: ${it.localizedMessage}" }
    }

    fun saveStudioFile(file: StudioFileEntity, newContent: String) {
        viewModelScope.launch {
            repository.saveStudioFile(file.copy(content = newContent, updatedAt = System.currentTimeMillis()))
            _uiNotice.value = "Guardado en Room y filesDir/${file.relativePath}"
        }
    }

    fun toggleConnector(connector: ServerConnectorEntity) {
        viewModelScope.launch {
            val nextEnabled = !connector.isEnabled
            repository.updateConnector(connector.copy(isEnabled = nextEnabled, statusLabel = if (nextEnabled) "Skill activa" else "Desconectado"))
        }
    }

    fun updateConnectorEndpoint(connector: ServerConnectorEntity, endpoint: String, skills: String) {
        viewModelScope.launch {
            repository.updateConnector(connector.copy(mcpEndpoint = endpoint.trim(), skillsSummary = skills.trim()))
            _uiNotice.value = "Conector ${connector.name} actualizado"
        }
    }

    fun importGgufModel(uri: Uri) = importOnDeviceModel(uri)

    fun refreshDiagnostics() {
        viewModelScope.launch { _diagnostics.value = repository.getDiagnostics() }
    }

    fun runTerminalCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isBlank()) return
        if (trimmed.equals("clear", ignoreCase = true)) {
            _terminalHistory.value = emptyList()
            return
        }
        viewModelScope.launch {
            val output = repository.executeSafeTerminalCommand(trimmed)
            _terminalHistory.value = _terminalHistory.value + TerminalEntry(command = trimmed, output = output)
        }
    }

    private fun isSupportedTextDocument(fileName: String, mimeType: String): Boolean {
        val lowerName = fileName.lowercase()
        val allowedExts = listOf(".txt", ".md", ".kt", ".kts", ".java", ".py", ".ts", ".tsx", ".js", ".json", ".yaml", ".yml", ".xml", ".csv", ".log", ".sql", ".sh", ".env")
        return mimeType.startsWith("text/") || mimeType == "application/json" || mimeType == "application/xml" || allowedExts.any { lowerName.endsWith(it) }
    }

    companion object {
        const val MAX_TEXT_DOCUMENTS = 5
        const val MAX_OPEN_MODULES = 4
    }
}
