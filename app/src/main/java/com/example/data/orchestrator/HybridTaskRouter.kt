package com.example.data.orchestrator

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.domain.model.AttachmentType
import com.example.domain.model.ChatAttachment
import com.example.domain.model.OnDeviceModelEntry
import com.example.domain.model.OrchestratorMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

enum class TaskContinuityStatus(val label: String) {
    COMPLETED_LOCAL("Resuelto local"),
    PENDING_CONNECTIVITY("Pendiente de red"),
    RESUMED_ONLINE("Reanudado online")
}

enum class ModelSpecialtyCategory(val label: String, val purpose: String) {
    GENERAL("General y razonamiento", "Conversación, síntesis y planificación"),
    CODING("Programación", "Generación, revisión y depuración Kotlin/Python"),
    VISION("Visión", "Lectura y análisis de imágenes y documentos"),
    EMBEDDINGS("Embeddings y RAG", "Indexación semántica y búsqueda local"),
    AUDIO("Audio y voz", "Síntesis y dictado local"),
    IMAGE_GEN("Imagen", "Creación y edición visual"),
    VIDEO("Video", "Análisis y flujo multimedia")
}

data class SpecialistModelSpec(
    val id: String,
    val displayName: String,
    val category: ModelSpecialtyCategory,
    val formatLabel: String,
    val stateLabel: String,
    val approxSizeMb: Int
)

data class TaskContinuityEntry(
    val id: String,
    val idempotencyKey: String,
    val promptSummary: String,
    val localPartialResult: String,
    val pendingCloudSubtask: String,
    val specialtyCategory: ModelSpecialtyCategory,
    val status: TaskContinuityStatus,
    val checkpointStep: String,
    val retryCount: Int,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

data class CacheQuotaSnapshot(
    val persistentCacheBytes: Long,
    val persistentCacheLimitBytes: Long,
    val cloudBackupBytes: Long,
    val cloudBackupLimitBytes: Long
) {
    val cacheUsedMb: Long get() = persistentCacheBytes / (1024L * 1024L)
    val cacheLimitMb: Long get() = persistentCacheLimitBytes / (1024L * 1024L)
    val backupUsedMb: Long get() = cloudBackupBytes / (1024L * 1024L)
    val backupLimitMb: Long get() = cloudBackupLimitBytes / (1024L * 1024L)
}

data class RoutingDecision(
    val specialty: ModelSpecialtyCategory,
    val enginePath: String,
    val isOnlineAvailable: Boolean,
    val requiresCloudForFreshData: Boolean,
    val selectedLocalModel: OnDeviceModelEntry?,
    val queuedContinuityId: String?
)

class HybridTaskRouter(private val context: Context) {

    private val motorDir: File
        get() = File(context.filesDir, "motor_central").apply { mkdirs() }

    private val queueFile: File
        get() = File(motorDir, "task_continuity_queue.json")

    fun isNetworkOnline(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    }

    fun classifySpecialty(
        prompt: String,
        mode: OrchestratorMode,
        attachments: List<ChatAttachment>
    ): ModelSpecialtyCategory {
        val lower = prompt.lowercase()
        val hasImage = attachments.any { it.type == AttachmentType.IMAGE }
        val hasVideo = attachments.any { it.type == AttachmentType.VIDEO }
        return when {
            hasVideo || lower.contains("video") || lower.contains("clip") -> ModelSpecialtyCategory.VIDEO
            lower.contains("crea una imagen") || lower.contains("genera una imagen") ||
                lower.contains("dibuja") || lower.contains("ilustra") || lower.contains("editar foto") -> ModelSpecialtyCategory.IMAGE_GEN
            hasImage || mode == OrchestratorMode.VISION || lower.contains("imagen") || lower.contains("foto") -> ModelSpecialtyCategory.VISION
            lower.contains("audio") || lower.contains("voz") || lower.contains("transcrib") -> ModelSpecialtyCategory.AUDIO
            lower.contains("rag") || lower.contains("embedding") || lower.contains("busca en mis") -> ModelSpecialtyCategory.EMBEDDINGS
            lower.contains("código") || lower.contains("codigo") || lower.contains("kotlin") ||
                lower.contains("compose") || lower.contains("bug") || lower.contains("error") -> ModelSpecialtyCategory.CODING
            else -> ModelSpecialtyCategory.GENERAL
        }
    }

    fun requiresFreshInternetData(prompt: String): Boolean {
        val lower = prompt.lowercase()
        val liveMarkers = listOf(
            "hoy", "actualidad", "noticias", "clima", "precio", "cotización",
            "github remoto", "sincroniza nube", "firebase", "busca en internet", "última versión"
        )
        return liveMarkers.any { lower.contains(it) }
    }

    fun routeTask(
        prompt: String,
        mode: OrchestratorMode,
        attachments: List<ChatAttachment>,
        isOfflineMode: Boolean,
        installedModels: List<OnDeviceModelEntry>,
        activeLocalModelName: String
    ): RoutingDecision {
        val specialty = classifySpecialty(prompt, mode, attachments)
        val deviceOnline = !isOfflineMode && isNetworkOnline()
        val needsCloud = requiresFreshInternetData(prompt) ||
            specialty == ModelSpecialtyCategory.IMAGE_GEN ||
            specialty == ModelSpecialtyCategory.VIDEO

        val matchedLocal = installedModels.firstOrNull { it.isLoadedInRam }
            ?: installedModels.firstOrNull { it.fileName == activeLocalModelName }
            ?: installedModels.firstOrNull()

        var queuedId: String? = null
        if (!deviceOnline && needsCloud) {
            val entry = enqueueWithIdempotency(
                prompt = prompt,
                specialty = specialty,
                localPartialResult = "Pre-análisis local completado (${specialty.label}).",
                pendingCloudSubtask = "Pendiente de red: validación/ejecución remota de \"$prompt\""
            )
            queuedId = entry.id
        }

        val enginePath = when {
            deviceOnline -> "Híbrido Online+Local · ${specialty.label}"
            matchedLocal != null -> "Modo Local (${matchedLocal.fileName}) · ${specialty.label}"
            else -> "Motor Local en Proceso · ${specialty.label}"
        }

        return RoutingDecision(
            specialty = specialty,
            enginePath = enginePath,
            isOnlineAvailable = deviceOnline,
            requiresCloudForFreshData = needsCloud,
            selectedLocalModel = matchedLocal,
            queuedContinuityId = queuedId
        )
    }

    fun getSpecialistPoolCatalog(installedModels: List<OnDeviceModelEntry>): List<SpecialistModelSpec> {
        val installedNames = installedModels.map { it.fileName.lowercase() }.toSet()
        val candidates = listOf(
            Triple("gemma-3-270m-it-Q4_K_M.gguf", ModelSpecialtyCategory.GENERAL, 210),
            Triple("qwen2.5-1.5b-instruct-q4_k_m.gguf", ModelSpecialtyCategory.GENERAL, 980),
            Triple("qwen2.5-coder-1.5b-instruct-q4_k_m.gguf", ModelSpecialtyCategory.CODING, 990),
            Triple("SmolVLM-256M-Instruct-Q8_0.gguf", ModelSpecialtyCategory.VISION, 340),
            Triple("paraphrase-multilingual-MiniLM-L12-v2-Q8_0.gguf", ModelSpecialtyCategory.EMBEDDINGS, 135),
            Triple("whisper-tiny-local.tflite", ModelSpecialtyCategory.AUDIO, 78),
            Triple("sd-mobile-lite.task", ModelSpecialtyCategory.IMAGE_GEN, 640),
            Triple("video-frame-analyzer.tflite", ModelSpecialtyCategory.VIDEO, 180)
        )
        return candidates.map { (name, cat, sizeMb) ->
            val loaded = installedModels.firstOrNull { it.fileName.equals(name, ignoreCase = true) && it.isLoadedInRam }
            val state = when {
                loaded != null -> "En RAM"
                installedNames.contains(name.lowercase()) -> "Instalado"
                else -> "Especificado (no descargado)"
            }
            SpecialistModelSpec(
                id = name,
                displayName = name,
                category = cat,
                formatLabel = name.substringAfterLast('.', "bin").uppercase(),
                stateLabel = state,
                approxSizeMb = sizeMb
            )
        }
    }

    fun loadContinuityQueue(): List<TaskContinuityEntry> {
        if (!queueFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(queueFile.readText(Charsets.UTF_8))
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val cat = ModelSpecialtyCategory.entries.firstOrNull { it.name == o.optString("specialtyCategory") }
                    ?: ModelSpecialtyCategory.GENERAL
                val status = TaskContinuityStatus.entries.firstOrNull { it.name == o.optString("status") }
                    ?: TaskContinuityStatus.PENDING_CONNECTIVITY
                TaskContinuityEntry(
                    id = o.optString("id"),
                    idempotencyKey = o.optString("idempotencyKey"),
                    promptSummary = o.optString("promptSummary"),
                    localPartialResult = o.optString("localPartialResult"),
                    pendingCloudSubtask = o.optString("pendingCloudSubtask"),
                    specialtyCategory = cat,
                    status = status,
                    checkpointStep = o.optString("checkpointStep", "checkpoint_local_ok"),
                    retryCount = o.optInt("retryCount", 0),
                    createdAtMs = o.optLong("createdAtMs", 0L),
                    updatedAtMs = o.optLong("updatedAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun enqueueWithIdempotency(
        prompt: String,
        specialty: ModelSpecialtyCategory,
        localPartialResult: String,
        pendingCloudSubtask: String
    ): TaskContinuityEntry {
        val current = loadContinuityQueue().toMutableList()
        val key = sha256Short("${specialty.name}:${prompt.trim().lowercase()}")
        val existing = current.firstOrNull { it.idempotencyKey == key && it.status == TaskContinuityStatus.PENDING_CONNECTIVITY }
        if (existing != null) return existing

        val now = System.currentTimeMillis()
        val entry = TaskContinuityEntry(
            id = UUID.randomUUID().toString(),
            idempotencyKey = key,
            promptSummary = prompt.take(120),
            localPartialResult = localPartialResult,
            pendingCloudSubtask = pendingCloudSubtask,
            specialtyCategory = specialty,
            status = TaskContinuityStatus.PENDING_CONNECTIVITY,
            checkpointStep = "local_done_awaiting_network",
            retryCount = 0,
            createdAtMs = now,
            updatedAtMs = now
        )
        current.add(0, entry)
        saveContinuityQueue(current.take(50))
        return entry
    }

    fun markResumed(id: String): List<TaskContinuityEntry> {
        val now = System.currentTimeMillis()
        val updated = loadContinuityQueue().map { entry ->
            if (entry.id == id) {
                entry.copy(
                    status = TaskContinuityStatus.RESUMED_ONLINE,
                    checkpointStep = "resumed_idempotent_complete",
                    retryCount = entry.retryCount + 1,
                    updatedAtMs = now
                )
            } else entry
        }
        saveContinuityQueue(updated)
        return updated
    }

    fun clearResumedEntries(): List<TaskContinuityEntry> {
        val remaining = loadContinuityQueue().filter { it.status == TaskContinuityStatus.PENDING_CONNECTIVITY }
        saveContinuityQueue(remaining)
        return remaining
    }

    fun getCacheQuotaSnapshot(): CacheQuotaSnapshot {
        val cacheDirs = listOf(
            File(context.filesDir, "motor_central"),
            File(context.filesDir, "sanitized"),
            File(context.filesDir, "studio_workspace"),
            context.cacheDir
        )
        val cacheBytes = cacheDirs.sumOf { dirSize(it) }
        val backupBytes = listOf(
            File(context.filesDir, "studio_builds"),
            File(context.filesDir, "backups")
        ).sumOf { dirSize(it) }
        return CacheQuotaSnapshot(
            persistentCacheBytes = cacheBytes,
            persistentCacheLimitBytes = 1024L * 1024L * 1024L, // 1 GB
            cloudBackupBytes = backupBytes,
            cloudBackupLimitBytes = 3L * 1024L * 1024L * 1024L // 3 GB
        )
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    private fun saveContinuityQueue(entries: List<TaskContinuityEntry>) {
        runCatching {
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(JSONObject().apply {
                    put("id", e.id)
                    put("idempotencyKey", e.idempotencyKey)
                    put("promptSummary", e.promptSummary)
                    put("localPartialResult", e.localPartialResult)
                    put("pendingCloudSubtask", e.pendingCloudSubtask)
                    put("specialtyCategory", e.specialtyCategory.name)
                    put("status", e.status.name)
                    put("checkpointStep", e.checkpointStep)
                    put("retryCount", e.retryCount)
                    put("createdAtMs", e.createdAtMs)
                    put("updatedAtMs", e.updatedAtMs)
                })
            }
            val tmp = File(motorDir, "task_continuity_queue.json.tmp")
            tmp.writeText(arr.toString(2), Charsets.UTF_8)
            if (queueFile.exists()) queueFile.delete()
            tmp.renameTo(queueFile)
        }
    }

    private fun sha256Short(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }
}
