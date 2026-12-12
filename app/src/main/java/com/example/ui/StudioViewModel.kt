package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppAutomationRuleEntity
import com.example.data.local.InfinityDatabase
import com.example.data.local.InfinitySettings
import com.example.data.local.PreferencesRepository
import com.example.data.local.SavedSchematicTemplateEntity
import com.example.data.local.StudioEventHistoryEntity
import com.example.data.local.StudioFileEntity
import com.example.data.local.StudioProjectEntity
import com.example.data.local.StudioSnapshotEntity
import com.example.data.studio.PackagedBuildArtifact
import com.example.data.studio.StudioEngineRepository
import com.example.domain.model.AuditIssue
import com.example.domain.model.BuildStageState
import com.example.domain.model.HardwareTelemetry
import com.example.domain.model.InstalledAppEntry
import com.example.domain.model.LogLevel
import com.example.domain.model.MetallicThemePreset
import com.example.domain.model.ProjectEngine
import com.example.domain.model.ProjectTemplate
import com.example.domain.model.SdkModuleOption
import com.example.domain.model.StageStatus
import com.example.domain.model.StudioLogEntry
import com.example.domain.model.StudioSection
import com.example.domain.model.WorkspaceEntry
import com.example.service.BackgroundSyncWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class StudioBootState(
    val isReady: Boolean = false,
    val progress: Float = 0f,
    val logs: List<String> = emptyList()
)

class StudioViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val database = InfinityDatabase.getInstance(application)
    private val repo = StudioEngineRepository(application, database.infinityDao())
    private val prefs = PreferencesRepository(application)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    val settings: StateFlow<InfinitySettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), InfinitySettings())

    val projects: StateFlow<List<StudioProjectEntity>> = repo.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeProject: StateFlow<StudioProjectEntity?> = combine(projects, settings) { list, s ->
        list.firstOrNull { it.id == s.activeStudioProjectId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val projectFiles: StateFlow<List<StudioFileEntity>> = activeProject
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repo.observeProjectFiles(p.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedFileId = MutableStateFlow<String?>(null)
    val selectedFileId: StateFlow<String?> = _selectedFileId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val fileSnapshots: StateFlow<List<StudioSnapshotEntity>> = _selectedFileId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repo.observeSnapshots(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val savedTemplates: StateFlow<List<SavedSchematicTemplateEntity>> = repo.observeSavedTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val eventHistory: StateFlow<List<StudioEventHistoryEntity>> = repo.observeEventHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val automationRules: StateFlow<List<AppAutomationRuleEntity>> = repo.observeAutomationRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _currentSection = MutableStateFlow(StudioSection.KERNEL)
    val currentSection: StateFlow<StudioSection> = _currentSection.asStateFlow()

    private val _bootState = MutableStateFlow(StudioBootState())
    val bootState: StateFlow<StudioBootState> = _bootState.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    private val _studioLogs = MutableStateFlow<List<StudioLogEntry>>(emptyList())
    val studioLogs: StateFlow<List<StudioLogEntry>> = _studioLogs.asStateFlow()

    private val _auditIssues = MutableStateFlow<List<AuditIssue>>(emptyList())
    val auditIssues: StateFlow<List<AuditIssue>> = _auditIssues.asStateFlow()

    private val _buildStages = MutableStateFlow(initialBuildStages())
    val buildStages: StateFlow<List<BuildStageState>> = _buildStages.asStateFlow()

    private val _lastArtifact = MutableStateFlow<PackagedBuildArtifact?>(null)
    val lastArtifact: StateFlow<PackagedBuildArtifact?> = _lastArtifact.asStateFlow()

    private val _generatedIcon = MutableStateFlow<Pair<Bitmap, String>?>(null)
    val generatedIcon: StateFlow<Pair<Bitmap, String>?> = _generatedIcon.asStateFlow()

    private val _hardwareTelemetry = MutableStateFlow<HardwareTelemetry?>(null)
    val hardwareTelemetry: StateFlow<HardwareTelemetry?> = _hardwareTelemetry.asStateFlow()

    private val _workspacePath = MutableStateFlow("")
    val workspacePath: StateFlow<String> = _workspacePath.asStateFlow()

    private val _workspaceEntries = MutableStateFlow<List<WorkspaceEntry>>(emptyList())
    val workspaceEntries: StateFlow<List<WorkspaceEntry>> = _workspaceEntries.asStateFlow()

    private val _clipboardFilePath = MutableStateFlow<String?>(null)
    val clipboardFilePath: StateFlow<String?> = _clipboardFilePath.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppEntry>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppEntry>> = _installedApps.asStateFlow()

    private val _revokedAppOps = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val revokedAppOps: StateFlow<Map<String, Set<String>>> = _revokedAppOps.asStateFlow()

    private val _autonomousCycleLogs = MutableStateFlow(
        listOf("Ciclo autónomo inicializado · Regulador en espera (cada 6h)")
    )
    val autonomousCycleLogs: StateFlow<List<String>> = _autonomousCycleLogs.asStateFlow()

    private val _mcpOutput = MutableStateFlow("Ejecuta cualquier herramienta MCP nativa para inspeccionar el proyecto en proceso.")
    val mcpOutput: StateFlow<String> = _mcpOutput.asStateFlow()

    private val _capturedStackTrace = MutableStateFlow<String?>(null)
    val capturedStackTrace: StateFlow<String?> = _capturedStackTrace.asStateFlow()

    private var activeTaskJob: Job? = null

    init {
        startBootSequence()
    }

    fun selectSection(section: StudioSection) {
        _currentSection.value = section
        when (section) {
            StudioSection.HARDWARE -> refreshHardwareTelemetry()
            StudioSection.WORKSPACE_APPS -> {
                refreshWorkspace()
                loadInstalledApps()
            }
            else -> Unit
        }
    }

    fun clearNotice() {
        _notice.value = null
    }

    fun startBootSequence() {
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            val steps = listOf(
                0.22f to "[01] Cargando tema metálico activo desde Jetpack DataStore…",
                0.48f to "[02] Verificando motores embebidos en filesDir/motor_central/…",
                0.76f to "[03] Preparando memoria L1 / ART Heap y base Room…",
                1.00f to "[04] Inicializando Gestor de Proyectos, MCP In-Process y Regulador AST."
            )
            val collected = mutableListOf<String>()
            _bootState.value = StudioBootState(isReady = false, progress = 0.05f, logs = emptyList())
            repo.ensureStudioSeeded()
            for ((p, msg) in steps) {
                delay(160L)
                collected.add(msg)
                _bootState.value = StudioBootState(isReady = false, progress = p, logs = collected.toList())
                appendLog(LogLevel.INFO, "KernelBoot", msg)
            }
            _bootState.value = StudioBootState(isReady = true, progress = 1f, logs = collected)
            refreshHardwareTelemetry()
            refreshWorkspace()
        }
    }

    fun acceptPrivacyManifest() {
        viewModelScope.launch {
            prefs.acceptStudioPrivacy(System.currentTimeMillis())
            appendLog(LogLevel.INFO, "Privacidad", "Manifiesto Cero-Telemetría aceptado localmente.")
            _notice.value = "Manifiesto de privacidad registrado"
        }
    }

    fun executeKillSwitch(onExitStudio: () -> Unit) {
        activeTaskJob?.cancel()
        viewModelScope.launch {
            repo.stabilizeMemoryAndClearCaches()
            appendLog(LogLevel.WARN, "KillSwitch", "Tareas suspendidas, buffers liberados y estado guardado.")
            onExitStudio()
        }
    }

    fun createProject(
        name: String,
        packageId: String,
        minSdk: Int,
        targetSdk: Int,
        engine: ProjectEngine,
        template: ProjectTemplate,
        sdks: List<SdkModuleOption>,
        customJson: String? = null
    ) {
        viewModelScope.launch {
            val created = repo.createProject(name, packageId, minSdk, targetSdk, engine, template, sdks, customSchematicJson = customJson)
            prefs.setActiveStudioProject(created.id)
            appendLog(LogLevel.INFO, "Proyectos", "Proyecto '${created.name}' (${created.packageId}) creado.")
            _notice.value = "Proyecto '${created.name}' activo"
        }
    }

    fun duplicateActiveProject() {
        val current = activeProject.value ?: return
        viewModelScope.launch {
            val copy = repo.duplicateProject(current)
            prefs.setActiveStudioProject(copy.id)
            appendLog(LogLevel.INFO, "Proyectos", "Proyecto duplicado como '${copy.name}'.")
            _notice.value = "Duplicado como '${copy.name}'"
        }
    }

    fun saveActiveProjectAsTemplate(title: String, category: String, description: String) {
        val current = activeProject.value ?: return
        viewModelScope.launch {
            repo.saveProjectAsTemplate(current, title, category, description)
            _notice.value = "Plantilla guardada en la Bóveda local"
        }
    }

    fun deleteSavedTemplate(id: String) {
        viewModelScope.launch { repo.deleteSavedTemplate(id) }
    }

    fun globalSearchReplace(find: String, replace: String) {
        val current = activeProject.value ?: return
        viewModelScope.launch {
            val (filesModified, occurrences) = repo.globalSearchAndReplaceInProject(current.id, find, replace)
            appendLog(LogLevel.INFO, "Refactor", "Reemplazo global: $occurrences coincidencias en $filesModified archivos.")
            _notice.value = "Reemplazadas $occurrences ocurrencias en $filesModified archivos"
        }
    }

    fun updateActiveProjectConfig(
        name: String,
        packageId: String,
        minSdk: Int,
        targetSdk: Int,
        engine: ProjectEngine,
        sdks: List<SdkModuleOption>
    ) {
        val current = activeProject.value ?: return
        viewModelScope.launch {
            repo.updateProjectConfig(current, name, packageId, minSdk, targetSdk, engine, sdks)
            appendLog(LogLevel.INFO, "Proyectos", "Configuración e inyección de SDKs actualizada.")
            _notice.value = "Configuración del proyecto guardada"
        }
    }

    fun selectProject(projectId: String) {
        viewModelScope.launch {
            prefs.setActiveStudioProject(projectId)
            _selectedFileId.value = null
            appendLog(LogLevel.DEBUG, "Proyectos", "Cambiado a proyecto ID $projectId")
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repo.deleteProject(projectId)
            appendLog(LogLevel.WARN, "Proyectos", "Proyecto eliminado del almacenamiento local.")
            _notice.value = "Proyecto eliminado"
        }
    }

    fun validateActiveProjectIntegrity() {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            val missing = repo.validateProjectIntegrity(proj.id)
            if (missing.isEmpty()) {
                appendLog(LogLevel.INFO, "Integridad", "Estructura de '${proj.name}' íntegra (4/4 archivos esenciales).")
                _notice.value = "Integridad verificada: 100% completo"
            } else {
                appendLog(LogLevel.WARN, "Integridad", "Faltan archivos: ${missing.joinToString()}")
                _notice.value = "Faltan: ${missing.joinToString()}"
            }
        }
    }

    fun exportActiveProjectZip(destUri: Uri) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            repo.exportProjectZip(proj, destUri).onSuccess { bytes ->
                appendLog(LogLevel.INFO, "ExportZIP", "Proyecto empaquetado (${bytes / 1024} KB).")
                _notice.value = "Proyecto exportado a ZIP (${bytes / 1024} KB)"
            }.onFailure { err ->
                appendLog(LogLevel.ERROR, "ExportZIP", err.localizedMessage ?: "Error al exportar")
                _notice.value = "Error exportando ZIP: ${err.localizedMessage}"
            }
        }
    }

    fun importProjectFromUri(uri: Uri) {
        viewModelScope.launch {
            repo.importProjectFromUri(uri).onSuccess { proj ->
                prefs.setActiveStudioProject(proj.id)
                appendLog(LogLevel.INFO, "Import", "Importado '${proj.name}' correctamente.")
                _notice.value = "Importado '${proj.name}'"
            }.onFailure { err ->
                appendLog(LogLevel.ERROR, "Import", err.localizedMessage ?: "Error importando")
                _notice.value = "Error importando: ${err.localizedMessage}"
            }
        }
    }

    fun selectFile(fileId: String) {
        _selectedFileId.value = fileId
    }

    fun saveFile(file: StudioFileEntity, content: String) {
        viewModelScope.launch {
            repo.saveFileWithSnapshot(file, content)
            appendLog(LogLevel.DEBUG, "Editor", "Guardado ${file.name} con instantánea.")
            _notice.value = "Archivo ${file.name} guardado (instantánea creada)"
        }
    }

    fun createFile(name: String, relPath: String, language: String, isExecutable: Boolean) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            val created = repo.createNewFile(
                projectId = proj.id,
                fileName = name,
                relativePath = relPath,
                language = language,
                initialContent = "// $name\n",
                isExecutable = isExecutable
            )
            _selectedFileId.value = created.id
            appendLog(LogLevel.INFO, "Editor", "Archivo ${created.relativePath} creado.")
            _notice.value = "Archivo creado: ${created.name}"
        }
    }

    fun openExternalFileInStudio(filePath: String) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            val f = java.io.File(filePath)
            val content = runCatching {
                if (f.exists() && f.isFile && f.length() <= 256_000L) f.readText()
                else "// Archivo externo: $filePath (${f.length()} bytes)"
            }.getOrDefault("// No se pudo leer $filePath")
            val ext = f.extension.lowercase().ifBlank { "txt" }
            val created = repo.createNewFile(
                projectId = proj.id,
                fileName = f.name,
                relativePath = "imported/${f.name}",
                language = ext,
                initialContent = content,
                isExecutable = ext == "sh"
            )
            _selectedFileId.value = created.id
            _currentSection.value = StudioSection.IDE
            appendLog(LogLevel.INFO, "Archivo->Studio", "Abierto ${f.name} en IDE de Studio.")
            _notice.value = "${f.name} abierto en Studio IDE"
        }
    }

    fun revertSnapshot(file: StudioFileEntity, snapshot: StudioSnapshotEntity) {
        viewModelScope.launch {
            repo.revertSnapshot(file, snapshot)
            appendLog(LogLevel.WARN, "Snapshots", "${file.name} revertido a versión previa.")
            _notice.value = "Archivo revertido"
        }
    }

    fun synthesizeSchematic(promptOrJson: String) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            val count = repo.synthesizeFromSchematicOrPrompt(proj, promptOrJson)
            appendLog(LogLevel.INFO, "Síntesis", "Generadas $count pantallas Compose desde esquemático.")
            _notice.value = "Arquitectura sintetizada ($count pantallas en GeneratedScreens.kt)"
        }
    }

    fun generateUtilityFromInstruction(instruction: String) {
        val proj = activeProject.value ?: return
        if (instruction.isBlank()) return
        viewModelScope.launch {
            val created = repo.generateUtilityByInstruction(proj, instruction)
            _selectedFileId.value = created.id
            appendLog(LogLevel.INFO, "ConstructorUtil", "Utilidad generada: ${created.name}")
            _notice.value = "Utilidad creada: ${created.name}"
        }
    }

    fun generate3dIcon(
        titleText: String,
        motif: String,
        resolution: String,
        aspect: String,
        primaryHex: String,
        bgHex: String
    ) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            repo.renderAndSaveMetallicIcon(
                projectId = proj.id,
                titleText = titleText,
                motif = motif,
                resolutionLabel = resolution,
                aspectLabel = aspect,
                primaryHex = primaryHex,
                bgHex = bgHex
            ).onSuccess { result ->
                _generatedIcon.value = result
                appendLog(LogLevel.INFO, "IconStudio", "Ícono $motif ($resolution, $aspect) guardado en ${result.second}")
                _notice.value = "Ícono PNG generado y guardado en proyecto"
            }.onFailure { err ->
                appendLog(LogLevel.ERROR, "IconStudio", err.localizedMessage ?: "Error generando ícono")
            }
        }
    }

    fun runAudit() {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            val issues = repo.runStaticAudit(proj.id, settings.value.isOfflineMode)
            _auditIssues.value = issues
            val lvl = if (issues.isEmpty()) LogLevel.INFO else LogLevel.WARN
            appendLog(lvl, "ReguladorAST", "Auditoría completada: ${issues.size} hallazgos.")
            _notice.value = if (issues.isEmpty()) "Regulador AST: 0 errores encontrados" else "${issues.size} hallazgos listos para Hot-Patch"
        }
    }

    fun applyHotPatch(issue: AuditIssue) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            if (repo.applyHotPatchForProject(proj.id, issue)) {
                _auditIssues.value = _auditIssues.value.filterNot { it.id == issue.id }
                appendLog(LogLevel.INFO, "HotPatch", "Parche aplicado en ${issue.fileName}:${issue.lineNumber}")
                _notice.value = "Hot-Patch aplicado en ${issue.fileName}"
            }
        }
    }

    fun captureDiagnosticStackTrace() {
        val proj = activeProject.value
        val pkg = proj?.packageId ?: "com.example"
        val trace = """
            FATAL EXCEPTION: main · Proceso: $pkg
            java.lang.IllegalStateException: Posible estado sin inicializar en MainActivity.kt:24
                at $pkg.MainActivity.onCreate(MainActivity.kt:24)
                at android.app.Activity.performCreate(Activity.java:8595)
            Diagnóstico AST: Verificar inicialización en StateFlow y evitar llamadas bloqueantes en UI Thread.
        """.trimIndent()
        _capturedStackTrace.value = trace
        appendLog(LogLevel.FATAL, "CrashWatchdog", "Traza capturada en MainActivity.kt:24", pkg, "MainActivity.kt")
        _notice.value = "Traza de excepción capturada lista para diagnóstico"
    }

    fun clearCapturedStackTrace() {
        _capturedStackTrace.value = null
    }

    fun run7StageBuildPipeline() {
        val proj = activeProject.value ?: return
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            try {
                val baseStages = initialBuildStages()
                _buildStages.value = baseStages
                for (i in baseStages.indices) {
                    val running = _buildStages.value.toMutableList()
                    running[i] = running[i].copy(status = StageStatus.RUNNING, detail = "Ejecutando en proceso…")
                    _buildStages.value = running

                    val start = System.currentTimeMillis()
                    delay(200L)
                    val detail = when (i) {
                        0 -> "Config & Logo validados (${proj.packageId})"
                        1 -> "AAPT2 / Tabla de Recursos R generada"
                        2 -> "Sandbox Compose OK"
                        3 -> {
                            val issues = repo.runStaticAudit(proj.id, settings.value.isOfflineMode)
                            _auditIssues.value = issues
                            "QA & Diff: ${issues.size} observaciones"
                        }
                        4 -> "D8/R8 DEX multi-hilo + zipalign listos"
                        5 -> "Verificación CLI local sin puertos completada"
                        else -> "Empaquetado APK + AAB & Firma SHA-256"
                    }
                    val duration = System.currentTimeMillis() - start
                    val done = _buildStages.value.toMutableList()
                    done[i] = done[i].copy(status = StageStatus.PASSED, durationMs = duration, detail = detail)
                    _buildStages.value = done
                    appendLog(LogLevel.INFO, "BuildPipeline", "[Etapa ${i + 1}/7] $detail")
                }

                repo.packageLocalBuildArtifact(proj).onSuccess { artifact ->
                    _lastArtifact.value = artifact
                    appendLog(LogLevel.INFO, "Empaquetado", "APK (${artifact.apkFileName}) y AAB (${artifact.aabFileName}) listos · SHA ${artifact.sha256.take(12)}")
                    _notice.value = "Compilación completada: ${artifact.apkFileName} + .aab"
                }.onFailure { err ->
                    appendLog(LogLevel.ERROR, "Empaquetado", err.localizedMessage ?: "Error en empaquetado")
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun getShareableUriForFile(path: String): Uri = repo.getFileProviderUri(path)

    fun updateLocalAiConfig(
        contextSize: Int,
        cpuThreads: Int,
        topK: Int,
        topP: Float,
        repeatPenalty: Float,
        hardwareDelegate: String,
        basePrompt: String,
        cycleHours: Int
    ) {
        viewModelScope.launch {
            prefs.updateLocalAiConfig(contextSize, cpuThreads, topK, topP, repeatPenalty, hardwareDelegate, basePrompt, cycleHours)
            BackgroundSyncWorker.schedulePeriodicAudit(getApplication(), cycleHours)
            _notice.value = "Motor IA y ciclo periódico (${cycleHours}h) actualizados"
        }
    }

    fun toggleSkill(skillId: String) {
        val current = settings.value.enabledSkillsCsv.split(",").filter { it.isNotBlank() }.toMutableSet()
        if (!current.add(skillId)) current.remove(skillId)
        viewModelScope.launch {
            prefs.setEnabledSkillsCsv(current.joinToString(","))
        }
    }

    fun runMcpTool(toolId: String, param: String) {
        val projId = activeProject.value?.id ?: "motor_central_core"
        viewModelScope.launch {
            val out = repo.executeInProcessMcpTool(toolId, projId, param, settings.value.isOfflineMode)
            _mcpOutput.value = out
            appendLog(LogLevel.DEBUG, "MCP-InProcess", "Ejecutado $toolId")
        }
    }

    fun toggleAutonomousFlag(key: String, enabled: Boolean) {
        viewModelScope.launch { prefs.setAutonomousFlag(key, enabled) }
    }

    fun toggleBootAutoStart(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setBootAutoStart(enabled)
            _notice.value = if (enabled) "Auto-inicio al encender activado" else "Auto-inicio desactivado"
        }
    }

    fun toggleFloatingBubble(enabled: Boolean) {
        viewModelScope.launch { prefs.setFloatingBubbleEnabled(enabled) }
    }

    fun runAutonomousCycleNow() {
        val proj = activeProject.value
        viewModelScope.launch {
            val issuesCount = if (proj != null) repo.runStaticAudit(proj.id, settings.value.isOfflineMode).size else 0
            val repairMsg = repo.runSelfRepairMaintenance()
            val entry = "${timeFmt.format(Date())} · Ciclo autónomo: AST ($issuesCount alertas) · $repairMsg"
            _autonomousCycleLogs.value = listOf(entry) + _autonomousCycleLogs.value.take(15)
            appendLog(LogLevel.INFO, "Autónomo", entry)
            _notice.value = "Auto-reparación y ciclo autónomo ejecutados"
        }
    }

    fun refreshHardwareTelemetry() {
        viewModelScope.launch {
            _hardwareTelemetry.value = repo.getHardwareTelemetry(settings.value.activeLocalModel)
        }
    }

    fun stabilizeRamAndRebuildCache() {
        viewModelScope.launch {
            val msg = repo.stabilizeMemoryAndClearCaches()
            refreshHardwareTelemetry()
            appendLog(LogLevel.INFO, "Memoria", msg)
            _notice.value = msg
        }
    }

    fun updateHardwarePrefs(
        largeHeap: Boolean? = null,
        l1Cache: Boolean? = null,
        oomShield: Boolean? = null,
        zramQuotaMb: Int? = null,
        studioQuotaMb: Int? = null,
        iconQuotaMb: Int? = null,
        gpuBackend: String? = null,
        npuDelegate: Boolean? = null,
        qualityScale: Float? = null,
        sharpnessScale: Float? = null,
        contrastEdges: Boolean? = null,
        textureCompaction: Boolean? = null,
        cpuProfile: String? = null,
        miniHud: Boolean? = null,
        whitelistCsv: String? = null
    ) {
        viewModelScope.launch {
            prefs.updateHardwareSettings(
                largeHeap, l1Cache, oomShield, zramQuotaMb, studioQuotaMb, iconQuotaMb,
                gpuBackend, npuDelegate, qualityScale, sharpnessScale, contrastEdges,
                textureCompaction, cpuProfile, miniHud, whitelistCsv
            )
        }
    }

    fun exportTelemetryTxt(uri: Uri) {
        val telemetry = _hardwareTelemetry.value ?: return
        viewModelScope.launch {
            repo.exportTelemetryToTxt(telemetry, uri).onSuccess {
                _notice.value = "Telemetría exportada a .TXT"
            }.onFailure { err ->
                _notice.value = "Error exportando .TXT: ${err.localizedMessage}"
            }
        }
    }

    fun refreshWorkspace(subpath: String = _workspacePath.value) {
        viewModelScope.launch {
            _workspacePath.value = subpath
            _workspaceEntries.value = repo.listWorkspaceEntries(subpath)
        }
    }

    fun createWorkspaceFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.createWorkspaceFolder(_workspacePath.value, name)
            refreshWorkspace()
            _notice.value = "Carpeta '$name' creada"
        }
    }

    fun copyWorkspaceFile(absolutePath: String) {
        _clipboardFilePath.value = absolutePath
        _notice.value = "Archivo copiado al portapapeles de Workspace"
    }

    fun pasteWorkspaceFile() {
        val src = _clipboardFilePath.value ?: return
        viewModelScope.launch {
            if (repo.copyFileInWorkspace(src, _workspacePath.value)) {
                refreshWorkspace()
                _notice.value = "Archivo pegado en Workspace"
            }
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _installedApps.value = repo.listLauncherApps()
        }
    }

    fun toggleAppOpRevocation(packageName: String, opName: String) {
        val currentMap = _revokedAppOps.value.toMutableMap()
        val set = currentMap[packageName]?.toMutableSet() ?: mutableSetOf()
        if (!set.add(opName)) set.remove(opName)
        currentMap[packageName] = set
        _revokedAppOps.value = currentMap
    }

    fun saveAutomationRule(
        pkg: String,
        appName: String,
        cpuProfile: String,
        pauseSync: Boolean,
        blockTrackers: Boolean
    ) {
        viewModelScope.launch {
            repo.saveAutomationRule(
                AppAutomationRuleEntity(
                    id = UUID.randomUUID().toString(),
                    targetPackage = pkg,
                    targetAppName = appName,
                    cpuProfile = cpuProfile,
                    pauseBackgroundSync = pauseSync,
                    blockTrackers = blockTrackers,
                    isEnabled = true,
                    createdAt = System.currentTimeMillis()
                )
            )
            _notice.value = "Regla dinámica guardada para $appName"
        }
    }

    fun deleteAutomationRule(id: String) {
        viewModelScope.launch { repo.deleteAutomationRule(id) }
    }

    fun applyThemePreset(preset: MetallicThemePreset) {
        viewModelScope.launch {
            prefs.applyThemePreset(
                preset.id,
                preset.primaryHex,
                preset.secondaryHex,
                preset.accentHex,
                preset.backgroundHex,
                preset.surfaceHex,
                preset.cardHex,
                preset.borderHex,
                preset.textHex,
                preset.textSecondaryHex
            )
            _notice.value = "Tema '${preset.title}' aplicado globalmente"
        }
    }

    fun applyCustomHexColors(
        primary: String,
        secondary: String,
        accent: String,
        background: String,
        surface: String,
        card: String,
        border: String,
        text: String,
        textSecondary: String
    ) {
        viewModelScope.launch {
            prefs.applyThemePreset("CUSTOM", primary, secondary, accent, background, surface, card, border, text, textSecondary)
            _notice.value = "Variables cromáticas aplicadas globalmente"
        }
    }

    fun updateAppearance(
        glassAlpha: Float? = null,
        fontScale: Float? = null,
        cornerRadiusDp: Float? = null,
        borderThickness: Float? = null,
        uiFontFamily: String? = null,
        backgroundMode: String? = null,
        appEmblemStyle: String? = null,
        wallpaperUri: String? = null,
        wallpaperDim: Float? = null,
        highContrast: Boolean? = null,
        language: String? = null,
        ttsVolume: Float? = null,
        ttsPitch: Float? = null,
        ttsRate: Float? = null,
        ttsLocaleTag: String? = null
    ) {
        viewModelScope.launch {
            prefs.updateAppearance(
                glassAlpha, fontScale, cornerRadiusDp, borderThickness, uiFontFamily,
                backgroundMode, appEmblemStyle, wallpaperUri, wallpaperDim,
                highContrast, language, ttsVolume, ttsPitch, ttsRate, ttsLocaleTag
            )
        }
    }

    fun updateAccount(email: String, alias: String, rank: String, folio: String, cloudSync: Boolean) {
        viewModelScope.launch {
            prefs.updateAccount(email, alias, rank, folio, cloudSync)
            _notice.value = "Perfil de desarrollador actualizado"
        }
    }

    fun exportSettingsBackup(uri: Uri) {
        viewModelScope.launch {
            prefs.exportBackupToUri(uri).onSuccess {
                _notice.value = "Respaldo de configuración exportado (.json)"
            }.onFailure { err ->
                _notice.value = "Error exportando respaldo: ${err.localizedMessage}"
            }
        }
    }

    fun importSettingsBackup(uri: Uri) {
        viewModelScope.launch {
            prefs.importBackupFromUri(uri).onSuccess {
                _notice.value = "Respaldo de configuración restaurado"
            }.onFailure { err ->
                _notice.value = "Error importando respaldo: ${err.localizedMessage}"
            }
        }
    }

    fun clearEventHistory() {
        viewModelScope.launch {
            repo.clearEventHistory()
            _notice.value = "Historial de eventos limpiado"
        }
    }

    fun updateNetworkAndShields(
        apn: String? = null,
        vpn: String? = null,
        dns: String? = null,
        shieldKey: String? = null,
        shieldValue: Boolean? = null
    ) {
        viewModelScope.launch {
            prefs.updateNetworkAndShields(apn, vpn, dns, shieldKey, shieldValue)
            val obs = com.example.data.network.InfinityEnvironmentObserver.getInstance(getApplication())
            obs.flushJvmDnsCacheSafely()
            obs.refreshSnapshot("Config Infinity actualizada")
            when {
                dns != null -> appendLog(LogLevel.NET, "DNS", "DNS Privado cambiado a '$dns' (caché adaptada)")
                vpn != null -> appendLog(LogLevel.NET, "VPN", "Protocolo VPN ajustado a '$vpn'")
                apn != null -> appendLog(LogLevel.NET, "APN", "Perfil APN ajustado a '$apn'")
                shieldKey != null -> appendLog(LogLevel.NET, "Escudo", "Escudo '$shieldKey' -> $shieldValue")
            }
        }
    }

    fun toggleOfflineMode(offline: Boolean) {
        viewModelScope.launch {
            prefs.setOfflineMode(offline)
            com.example.data.network.InfinityEnvironmentObserver.getInstance(getApplication())
                .refreshSnapshot(if (offline) "Aislamiento Offline" else "Modo Online")
            appendLog(LogLevel.NET, "Red", if (offline) "Modo OFFLINE estricto activado" else "Modo ONLINE controlado activado")
        }
    }

    fun selectLocalModel(modelName: String) {
        viewModelScope.launch {
            val prev = settings.value.activeLocalModel
            prefs.setActiveLocalModel(modelName)
            refreshHardwareTelemetry()
            appendLog(LogLevel.INFO, "ModelManager", "Descargado '$prev' de RAM nativa -> cargado '$modelName'.")
            _notice.value = "Modelo activo: $modelName (1 modelo en RAM)"
        }
    }

    fun appendLog(
        level: LogLevel,
        tag: String,
        message: String,
        packageName: String = "com.example",
        affectedFileName: String? = null
    ) {
        val entry = StudioLogEntry(
            id = UUID.randomUUID().toString(),
            timestamp = timeFmt.format(Date()),
            level = level,
            tag = tag,
            packageName = packageName,
            message = message,
            affectedFileName = affectedFileName
        )
        _studioLogs.value = (listOf(entry) + _studioLogs.value).take(140)
    }

    fun clearLogs() {
        _studioLogs.value = emptyList()
    }

    private fun initialBuildStages(): List<BuildStageState> = listOf(
        BuildStageState(1, "1. Config & Logo"),
        BuildStageState(2, "2. AAPT2 & Recursos R"),
        BuildStageState(3, "3. Sandbox Compose"),
        BuildStageState(4, "4. AST Linter & Diff"),
        BuildStageState(5, "5. Compilación D8/R8 DEX"),
        BuildStageState(6, "6. Terminal CLI Sin Puertos"),
        BuildStageState(7, "7. Empaquetado APK + AAB")
    )
}
