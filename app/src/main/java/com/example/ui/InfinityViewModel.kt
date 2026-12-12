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
import com.example.data.local.AssistantMemoryEntity
import com.example.data.local.AssistantRuleEntity
import com.example.data.local.AssistantSkillEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.DeviceDiagnostics
import com.example.data.local.InfinityDatabase
import com.example.data.local.InfinityRepository
import com.example.data.local.InfinitySettings
import com.example.data.local.PreferencesRepository
import com.example.data.local.ServerConnectorEntity
import com.example.data.local.StudioFileEntity
import com.example.data.local.StudioProjectEntity
import com.example.domain.model.AssistantSpecialtyProfile
import com.example.domain.model.AttachmentType
import com.example.domain.model.BrowserTabState
import com.example.domain.model.ChatAttachment
import com.example.domain.model.ContextInjectionSource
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

    private var generationJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            assistantEngine.ensureSeeded()
            refreshDiagnostics()
            refreshOnDeviceModels()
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
        generationJob = viewModelScope.launch {
            try {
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

                val history = repository.getMessagesOnce(sessionId)
                val activeConnectors = connectors.value.filter { it.isEnabled }.map { it.name }
                val profile = AssistantSpecialtyProfile.entries.firstOrNull { it.id == s.assistantProfileId }
                    ?: AssistantSpecialtyProfile.GENERAL
                val pinnedMems = memories.value.filter { it.isPinned }.map { "${it.title}: ${it.content}" }
                val installedPath = _onDeviceModels.value.firstOrNull { it.isLoadedInRam || it.fileName == s.activeLocalModel }?.absolutePath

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
                        }
                    }
                }
            } catch (e: CancellationException) {
                _streamState.value = ChatStreamState.Idle
                throw e
            } catch (e: Exception) {
                _streamState.value = ChatStreamState.Error(e.localizedMessage ?: "No se pudo completar la respuesta")
            }
        }
    }

    fun regenerateLastResponse() {
        val lastUserMessage = activeMessages.value.lastOrNull { it.role == "user" } ?: return
        sendMessage(overridePrompt = lastUserMessage.text, appendUserBubble = true, bypassSafetyCheck = true)
    }

    fun exportActiveSession(destUri: Uri, format: String, encryptWithKeystore: Boolean) {
        val sid = _activeSessionId.value ?: return
        viewModelScope.launch {
            val session = repository.getSessionById(sid) ?: return@launch
            val msgs = repository.getMessagesOnce(sid)
            assistantEngine.exportSessionToUri(destUri, session, msgs, format, encryptWithKeystore)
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
        viewModelScope.launch {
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
            _uiNotice.value = "RAM optimizada · $avail MB disponibles"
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
    }
}
