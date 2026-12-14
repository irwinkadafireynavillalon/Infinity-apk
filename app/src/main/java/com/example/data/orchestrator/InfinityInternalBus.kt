package com.example.data.orchestrator

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class OrchestratorLifecycleState(val label: String) {
    IDLE("Inactivo"),
    RECEIVING("Recibiendo"),
    ANALYZING("Analizando"),
    PLANNING("Planificando"),
    CHECKING("Verificando"),
    WAITING("Esperando"),
    EXECUTING("Ejecutando"),
    DELEGATING("Delegando"),
    RECOVERING("Recuperando"),
    PARTIALLY_COMPLETED("Completado parcial"),
    COMPLETED("Completado"),
    FAILED("Fallido"),
    CANCELLED("Cancelado"),
    INTERRUPTED("Interrumpido")
}

enum class ErrorLayerCategory(val label: String) {
    UI("Interfaz UI"),
    VALIDATION("Validación"),
    LOGIC("Lógica"),
    ORCHESTRATOR("Orquestador"),
    SERVICE("Servicio"),
    ENGINE("Motor"),
    EXTERNAL_PROVIDER("Proveedor Externo"),
    STORAGE("Almacenamiento"),
    PERMISSIONS("Permisos"),
    COMPATIBILITY("Compatibilidad"),
    RESOURCES("Recursos"),
    CONNECTIVITY("Conectividad"),
    EXECUTION("Ejecución")
}

data class InfinityLayerError(
    val category: ErrorLayerCategory,
    val code: String,
    val message: String,
    val recoverable: Boolean = true
)

data class TaskRequest(
    val id: String = UUID.randomUUID().toString(),
    val sourceModule: String,
    val targetModule: String,
    val actionName: String,
    val payloadSummary: String,
    val requiresNetwork: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class TaskStatus(
    val taskId: String,
    val sourceModule: String,
    val targetModule: String,
    val actionName: String,
    val lifecycleState: OrchestratorLifecycleState,
    val progressLabel: String,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val cancellable: Boolean = true
)

data class TaskResult(
    val taskId: String,
    val success: Boolean,
    val outputSummary: String,
    val error: InfinityLayerError? = null,
    val completedAtMs: Long = System.currentTimeMillis()
)

data class CapabilityDescriptor(
    val moduleId: String,
    val displayName: String,
    val supportsOffline: Boolean,
    val stateLabel: String,
    val detail: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class AuditEvent(
    val id: String = UUID.randomUUID().toString(),
    val sourceModule: String,
    val action: String,
    val detail: String,
    val severity: String = "INFO",
    val timestampMs: Long = System.currentTimeMillis()
)

data class StartupPhaseStep(
    val order: Int,
    val moduleName: String,
    val status: String,
    val detail: String,
    val ready: Boolean
)

data class StartupHealthSnapshot(
    val initialized: Boolean = false,
    val totalRamMb: Long = 0L,
    val availRamMb: Long = 0L,
    val primaryAbi: String = "",
    val freeStorageMb: Long = 0L,
    val steps: List<StartupPhaseStep> = emptyList(),
    val completedAtMs: Long = 0L
)

/**
 * Typed bridge enforcing strict isolation between Alpha Omega and Infinity AO:
 * Alpha Omega only communicates through Terminal Universal Local via this contract,
 * never accessing Infinity's Room database or secrets directly.
 */
data class AlphaBridgeCommandRequest(
    val requestId: String = UUID.randomUUID().toString(),
    val subModuleName: String,
    val command: String,
    val requestedAtMs: Long = System.currentTimeMillis()
)

data class AlphaBridgeCommandResponse(
    val requestId: String,
    val accepted: Boolean,
    val sanitizedOutput: String,
    val error: InfinityLayerError? = null
)

object InfinityInternalBus {

    private val _lifecycleState = MutableStateFlow(OrchestratorLifecycleState.IDLE)
    val lifecycleState: StateFlow<OrchestratorLifecycleState> = _lifecycleState.asStateFlow()

    private val _tasks = MutableStateFlow<List<TaskStatus>>(emptyList())
    val tasks: StateFlow<List<TaskStatus>> = _tasks.asStateFlow()

    private val _auditLog = MutableStateFlow<List<AuditEvent>>(emptyList())
    val auditLog: StateFlow<List<AuditEvent>> = _auditLog.asStateFlow()

    private val _capabilities = MutableStateFlow<List<CapabilityDescriptor>>(emptyList())
    val capabilities: StateFlow<List<CapabilityDescriptor>> = _capabilities.asStateFlow()

    private val _startupHealth = MutableStateFlow(StartupHealthSnapshot())
    val startupHealth: StateFlow<StartupHealthSnapshot> = _startupHealth.asStateFlow()

    private val cancelledIds = mutableSetOf<String>()

    private val secretPatterns = listOf(
        Regex("sk-[a-zA-Z0-9_\\-]{8,}"),
        Regex("ghp_[a-zA-Z0-9]{8,}"),
        Regex("AIza[0-9A-Za-z_\\-]{10,}"),
        Regex("(?i)(bearer\\s+)[a-zA-Z0-9._\\-]{8,}"),
        Regex("(?i)(token|apikey|api_key|secret|password|cookie)\\s*[:=]\\s*[^\\s,;\"']+")
    )

    fun redactSecrets(raw: String): String {
        var clean = raw
        secretPatterns.forEach { regex ->
            clean = regex.replace(clean) { m ->
                if (m.groupValues.size > 1 && m.groupValues[1].isNotBlank()) {
                    "${m.groupValues[1]}[REDACTADO]"
                } else {
                    "[REDACTADO]"
                }
            }
        }
        return clean
    }

    fun dispatchTask(request: TaskRequest): TaskStatus {
        val status = TaskStatus(
            taskId = request.id,
            sourceModule = request.sourceModule,
            targetModule = request.targetModule,
            actionName = request.actionName,
            lifecycleState = OrchestratorLifecycleState.RECEIVING,
            progressLabel = redactSecrets(request.payloadSummary).take(90)
        )
        _lifecycleState.value = OrchestratorLifecycleState.RECEIVING
        _tasks.value = (listOf(status) + _tasks.value).take(40)
        recordAudit(
            sourceModule = request.sourceModule,
            action = "TASK_DISPATCH:${request.actionName}",
            detail = "Destino=${request.targetModule} · ${status.progressLabel}"
        )
        return status
    }

    fun updateTaskState(
        taskId: String,
        state: OrchestratorLifecycleState,
        progressLabel: String
    ) {
        if (taskId in cancelledIds) return
        _lifecycleState.value = state
        val safeLabel = redactSecrets(progressLabel).take(120)
        _tasks.value = _tasks.value.map { t ->
            if (t.taskId == taskId) {
                t.copy(
                    lifecycleState = state,
                    progressLabel = safeLabel,
                    updatedAtMs = System.currentTimeMillis(),
                    cancellable = state !in setOf(
                        OrchestratorLifecycleState.COMPLETED,
                        OrchestratorLifecycleState.FAILED,
                        OrchestratorLifecycleState.CANCELLED
                    )
                )
            } else t
        }
    }

    fun completeTask(result: TaskResult) {
        val state = if (result.success) {
            OrchestratorLifecycleState.COMPLETED
        } else {
            OrchestratorLifecycleState.FAILED
        }
        updateTaskState(result.taskId, state, result.outputSummary)
        if (_tasks.value.none {
                it.lifecycleState in setOf(
                    OrchestratorLifecycleState.RECEIVING,
                    OrchestratorLifecycleState.ANALYZING,
                    OrchestratorLifecycleState.PLANNING,
                    OrchestratorLifecycleState.CHECKING,
                    OrchestratorLifecycleState.EXECUTING,
                    OrchestratorLifecycleState.DELEGATING
                )
            }
        ) {
            _lifecycleState.value = OrchestratorLifecycleState.IDLE
        }
        recordAudit(
            sourceModule = "OrchestratorBus",
            action = if (result.success) "TASK_COMPLETED" else "TASK_FAILED:${result.error?.category?.name ?: "EXECUTION"}",
            detail = redactSecrets(result.outputSummary),
            severity = if (result.success) "INFO" else "ERROR"
        )
    }

    fun cancelTask(taskId: String, reason: String = "Cancelado por el usuario") {
        cancelledIds.add(taskId)
        _tasks.value = _tasks.value.map { t ->
            if (t.taskId == taskId) {
                t.copy(
                    lifecycleState = OrchestratorLifecycleState.CANCELLED,
                    progressLabel = redactSecrets(reason),
                    updatedAtMs = System.currentTimeMillis(),
                    cancellable = false
                )
            } else t
        }
        _lifecycleState.value = OrchestratorLifecycleState.IDLE
        recordAudit("OrchestratorBus", "TASK_CANCELLED", "$taskId · $reason", "WARN")
    }

    fun isTaskCancelled(taskId: String): Boolean = taskId in cancelledIds

    fun registerCapability(descriptor: CapabilityDescriptor) {
        val current = _capabilities.value.filterNot { it.moduleId == descriptor.moduleId }
        _capabilities.value = (current + descriptor).sortedBy { it.moduleId }
    }

    fun recordAudit(
        sourceModule: String,
        action: String,
        detail: String,
        severity: String = "INFO"
    ) {
        val event = AuditEvent(
            sourceModule = sourceModule,
            action = action,
            detail = redactSecrets(detail),
            severity = severity
        )
        _auditLog.value = (listOf(event) + _auditLog.value).take(80)
    }

    fun updateStartupHealth(snapshot: StartupHealthSnapshot) {
        _startupHealth.value = snapshot
    }

    suspend fun dispatchAlphaTerminalBridge(
        request: AlphaBridgeCommandRequest,
        executor: suspend (String) -> String
    ): AlphaBridgeCommandResponse {
        val cmd = request.command.trim()
        if (cmd.isBlank()) {
            return AlphaBridgeCommandResponse(
                requestId = request.requestId,
                accepted = false,
                sanitizedOutput = "",
                error = InfinityLayerError(
                    category = ErrorLayerCategory.VALIDATION,
                    code = "ALPHA_EMPTY_CMD",
                    message = "Comando vacío rechazado por contrato Alpha-Terminal"
                )
            )
        }
        val forbiddenTokens = listOf("infinity_preferences", "infinity_db", "connections_registry")
        if (forbiddenTokens.any { cmd.contains(it, ignoreCase = true) }) {
            recordAudit(
                sourceModule = "AlphaBridge",
                action = "BRIDGE_BLOCKED",
                detail = "Intento de acceso directo a almacenamiento interno de Infinity desde ${request.subModuleName}",
                severity = "WARN"
            )
            return AlphaBridgeCommandResponse(
                requestId = request.requestId,
                accepted = false,
                sanitizedOutput = "Acceso denegado: Alpha Ω opera aislado y solo usa comandos de Terminal Universal.",
                error = InfinityLayerError(
                    category = ErrorLayerCategory.PERMISSIONS,
                    code = "ALPHA_ISOLATION_VIOLATION",
                    message = "Acceso directo a BD o secretos de Infinity bloqueado"
                )
            )
        }
        val task = dispatchTask(
            TaskRequest(
                id = request.requestId,
                sourceModule = "Alpha Ω (${request.subModuleName})",
                targetModule = "Terminal Universal Local",
                actionName = "BRIDGE_EXEC",
                payloadSummary = cmd
            )
        )
        updateTaskState(task.taskId, OrchestratorLifecycleState.DELEGATING, "Enrutando vía Puente Alpha-Terminal")
        return runCatching {
            val out = redactSecrets(executor(cmd))
            completeTask(TaskResult(task.taskId, true, "Salida (${out.length} chars)"))
            AlphaBridgeCommandResponse(
                requestId = request.requestId,
                accepted = true,
                sanitizedOutput = out
            )
        }.getOrElse { err ->
            val layerErr = InfinityLayerError(
                category = ErrorLayerCategory.EXECUTION,
                code = "ALPHA_EXEC_ERR",
                message = err.localizedMessage ?: "Error en ejecución terminal"
            )
            completeTask(TaskResult(task.taskId, false, layerErr.message, layerErr))
            AlphaBridgeCommandResponse(
                requestId = request.requestId,
                accepted = false,
                sanitizedOutput = layerErr.message,
                error = layerErr
            )
        }
    }
}
