package com.example.data.rmee

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class RmeeComponentState(val label: String) {
    ESPECIFICADO("Especificado"),
    DISPONIBLE("Disponible"),
    DESCARGADO("Descargado"),
    INSTALADO("Instalado"),
    PROBADO("Probado"),
    VERIFICADO("Verificado")
}

data class RmeeComponentRecord(
    val id: String,
    val name: String,
    val category: String,
    val state: RmeeComponentState,
    val versionTag: String,
    val notes: String,
    val updatedAtMs: Long
)

data class RmeeSnapshot(
    val schemaVersion: String,
    val appVersionName: String,
    val lastUpdatedMs: Long,
    val lastEvolutionCheckMs: Long,
    val nextEvolutionDueMs: Long,
    val components: List<RmeeComponentRecord>,
    val changeLog: List<String>
) {
    val isEvolutionOverdue: Boolean
        get() = System.currentTimeMillis() >= nextEvolutionDueMs
}

class RmeeRegistryRepository(private val context: Context) {

    private val motorDir: File
        get() = File(context.filesDir, "motor_central").apply { mkdirs() }

    private val registryFile: File
        get() = File(motorDir, "rmee_registry.json")

    private val secretPatterns = listOf(
        Regex("(?i)(api[_-]?key|token|secret|password|cookie|authorization|bearer)\\s*[:=]\\s*[\"']?([A-Za-z0-9_\\-\\.=:+/]{6,})[\"']?"),
        Regex("AIza[0-9A-Za-z\\-_]{20,}"),
        Regex("sk-[A-Za-z0-9]{16,}"),
        Regex("ghp_[A-Za-z0-9]{20,}")
    )

    fun loadOrInitialize(
        lastEvolutionCheckMs: Long = 0L,
        hasLocalModels: Boolean = false,
        hasFirebaseAiConfigured: Boolean = false
    ): RmeeSnapshot {
        val existing = readRegistryFile()
        if (existing != null) {
            return existing.copy(
                lastEvolutionCheckMs = maxOf(existing.lastEvolutionCheckMs, lastEvolutionCheckMs),
                nextEvolutionDueMs = (maxOf(existing.lastEvolutionCheckMs, lastEvolutionCheckMs)) + THREE_DAYS_MS
            )
        }
        val now = System.currentTimeMillis()
        val effectiveEvo = if (lastEvolutionCheckMs > 0L) lastEvolutionCheckMs else now
        val initial = RmeeSnapshot(
            schemaVersion = "RMEE-v10.2",
            appVersionName = resolveAppVersionName(),
            lastUpdatedMs = now,
            lastEvolutionCheckMs = effectiveEvo,
            nextEvolutionDueMs = effectiveEvo + THREE_DAYS_MS,
            components = defaultComponents(now, hasLocalModels, hasFirebaseAiConfigured),
            changeLog = listOf(
                "${fmtTime(now)} · Inicialización RMEE v10 en motor_central/rmee_registry.json",
                "${fmtTime(now)} · Regla vigente: Orquestador híbrido Online+Offline + política de honestidad"
            )
        )
        writeRegistryAtomically(initial)
        return initial
    }

    fun recordComponentState(
        id: String,
        newState: RmeeComponentState,
        note: String? = null
    ): RmeeSnapshot {
        val current = loadOrInitialize()
        val now = System.currentTimeMillis()
        val updated = current.components.map { rec ->
            if (rec.id == id) {
                rec.copy(
                    state = newState,
                    notes = note ?: rec.notes,
                    updatedAtMs = now
                )
            } else {
                rec
            }
        }
        val logEntry = "${fmtTime(now)} · [$id] -> ${newState.label}${note?.let { " ($it)" } ?: ""}"
        val next = current.copy(
            lastUpdatedMs = now,
            components = updated,
            changeLog = (listOf(logEntry) + current.changeLog).take(40)
        )
        writeRegistryAtomically(next)
        return next
    }

    fun recordEvolutionAudit(note: String = "Ciclo Evolution 3 días completado"): RmeeSnapshot {
        val current = loadOrInitialize()
        val now = System.currentTimeMillis()
        val next = current.copy(
            lastUpdatedMs = now,
            lastEvolutionCheckMs = now,
            nextEvolutionDueMs = now + THREE_DAYS_MS,
            changeLog = (listOf("${fmtTime(now)} · Evolution Check: $note") + current.changeLog).take(40)
        )
        writeRegistryAtomically(next)
        return next
    }

    fun exportSanitizedRayosXJson(
        activeModeLabel: String,
        isOfflineMode: Boolean,
        pendingQueueCount: Int,
        cacheUsedMb: Long,
        backupUsedMb: Long,
        permissionsAuditDone: Boolean
    ): String {
        val snap = loadOrInitialize()
        val root = JSONObject().apply {
            put("protocolo", "RAYOS_X_INFINITY_RMEE")
            put("schema_version", snap.schemaVersion)
            put("app_version", snap.appVersionName)
            put("package_id", context.packageName)
            put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("android_sdk", Build.VERSION.SDK_INT)
            put("generated_at_iso", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date()))
            put("sanitizado_sin_secretos", true)
            put("orquestacion", JSONObject().apply {
                put("modo_activo", activeModeLabel)
                put("offline_forzado", isOfflineMode)
                put("cola_continuidad_pendientes", pendingQueueCount)
                put("cache_persistente_mb", cacheUsedMb)
                put("cache_limite_mb", 1024)
                put("respaldo_cloud_mb", backupUsedMb)
                put("respaldo_limite_mb", 3072)
                put("auditoria_permisos_completada", permissionsAuditDone)
            })
            put("evolution_3_dias", JSONObject().apply {
                put("ultima_revision_ms", snap.lastEvolutionCheckMs)
                put("proxima_revision_ms", snap.nextEvolutionDueMs)
            })
            val compsArr = JSONArray()
            snap.components.forEach { c ->
                compsArr.put(JSONObject().apply {
                    put("id", c.id)
                    put("nombre", c.name)
                    put("categoria", c.category)
                    put("estado", c.state.label)
                    put("version", c.versionTag)
                    put("detalle", sanitizeText(c.notes))
                })
            }
            put("componentes", compsArr)
            val logsArr = JSONArray()
            snap.changeLog.take(15).forEach { logsArr.put(sanitizeText(it)) }
            put("historial_cambios_recientes", logsArr)
        }
        return sanitizeText(root.toString(2))
    }

    fun sanitizeText(raw: String): String {
        var clean = raw
        secretPatterns.forEach { rx ->
            clean = clean.replace(rx) { match ->
                if (match.groups.size > 1 && match.groupValues.size > 2) {
                    "${match.groupValues[1]}=[REDACTED]"
                } else {
                    "[REDACTED_SECRET]"
                }
            }
        }
        return clean
    }

    private fun readRegistryFile(): RmeeSnapshot? {
        if (!registryFile.exists()) return null
        return runCatching {
            val obj = JSONObject(registryFile.readText(Charsets.UTF_8))
            val compsArr = obj.optJSONArray("components") ?: JSONArray()
            val comps = (0 until compsArr.length()).map { i ->
                val c = compsArr.getJSONObject(i)
                val st = RmeeComponentState.entries.firstOrNull {
                    it.name == c.optString("state") || it.label == c.optString("state")
                } ?: RmeeComponentState.ESPECIFICADO
                RmeeComponentRecord(
                    id = c.optString("id"),
                    name = c.optString("name"),
                    category = c.optString("category"),
                    state = st,
                    versionTag = c.optString("versionTag", "1.0"),
                    notes = c.optString("notes"),
                    updatedAtMs = c.optLong("updatedAtMs", 0L)
                )
            }
            val logsArr = obj.optJSONArray("changeLog") ?: JSONArray()
            val logs = (0 until logsArr.length()).map { logsArr.getString(it) }
            RmeeSnapshot(
                schemaVersion = obj.optString("schemaVersion", "RMEE-v10.2"),
                appVersionName = obj.optString("appVersionName", resolveAppVersionName()),
                lastUpdatedMs = obj.optLong("lastUpdatedMs", System.currentTimeMillis()),
                lastEvolutionCheckMs = obj.optLong("lastEvolutionCheckMs", System.currentTimeMillis()),
                nextEvolutionDueMs = obj.optLong("nextEvolutionDueMs", System.currentTimeMillis() + THREE_DAYS_MS),
                components = comps,
                changeLog = logs
            )
        }.getOrNull()
    }

    private fun writeRegistryAtomically(snapshot: RmeeSnapshot) {
        runCatching {
            val root = JSONObject().apply {
                put("schemaVersion", snapshot.schemaVersion)
                put("appVersionName", snapshot.appVersionName)
                put("lastUpdatedMs", snapshot.lastUpdatedMs)
                put("lastEvolutionCheckMs", snapshot.lastEvolutionCheckMs)
                put("nextEvolutionDueMs", snapshot.nextEvolutionDueMs)
                val compsArr = JSONArray()
                snapshot.components.forEach { c ->
                    compsArr.put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("category", c.category)
                        put("state", c.state.name)
                        put("versionTag", c.versionTag)
                        put("notes", sanitizeText(c.notes))
                        put("updatedAtMs", c.updatedAtMs)
                    })
                }
                put("components", compsArr)
                val logsArr = JSONArray()
                snapshot.changeLog.forEach { logsArr.put(sanitizeText(it)) }
                put("changeLog", logsArr)
            }
            val tmp = File(motorDir, "rmee_registry.json.tmp")
            tmp.writeText(root.toString(2), Charsets.UTF_8)
            if (registryFile.exists()) registryFile.delete()
            tmp.renameTo(registryFile)
        }
    }

    private fun resolveAppVersionName(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
    }.getOrDefault("1.0")

    private fun defaultComponents(
        now: Long,
        hasLocalModels: Boolean,
        hasFirebaseAiConfigured: Boolean
    ): List<RmeeComponentRecord> = listOf(
        RmeeComponentRecord(
            id = "orchestrator_router",
            name = "Orquestador Central Híbrido",
            category = "Cerebro",
            state = RmeeComponentState.VERIFICADO,
            versionTag = "v10",
            notes = "Enrutamiento automático Online+Offline con cola de continuidad e idempotencia",
            updatedAtMs = now
        ),
        RmeeComponentRecord(
            id = "chatbot_ui",
            name = "Chatbot IA & Workbench",
            category = "Interfaz",
            state = RmeeComponentState.VERIFICADO,
            versionTag = "v10",
            notes = "Respuestas directas sin tablas relleno, selector voz TTS y burbuja acoplada lateral",
            updatedAtMs = now
        ),
        RmeeComponentRecord(
            id = "firebase_ai_logic",
            name = "Firebase AI Logic (Gemini)",
            category = "Cloud IA",
            state = if (hasFirebaseAiConfigured) RmeeComponentState.INSTALADO else RmeeComponentState.DISPONIBLE,
            versionTag = "sdk-boM",
            notes = if (hasFirebaseAiConfigured) "Provisionado con App Check" else "Pendiente de aceptación del usuario para activar Gemini cloud",
            updatedAtMs = now
        ),
        RmeeComponentRecord(
            id = "local_model_pool",
            name = "Pool Modelos Locales (.gguf/.task/.tflite)",
            category = "IA Local",
            state = if (hasLocalModels) RmeeComponentState.INSTALADO else RmeeComponentState.ESPECIFICADO,
            versionTag = "v10",
            notes = "Política 1 modelo activo en RAM bajo demanda; verificación SHA-256 al importar",
            updatedAtMs = now
        ),
        RmeeComponentRecord(
            id = "terminal_local",
            name = "Terminal Local + Shizuku rish",
            category = "Núcleo",
            state = RmeeComponentState.VERIFICADO,
            versionTag = "v9",
            notes = "Ejecutor en proceso dentro de filesDir + soporte Shizuku cuando esté autorizado",
            updatedAtMs = now
        ),
        RmeeComponentRecord(
            id = "mcp_skills",
            name = "MCP SKILLS · Conectores & Despliegue",
            category = "Integraciones",
            state = RmeeComponentState.INSTALADO,
            versionTag = "v6",
            notes = "Conectores configurables con enmascaramiento de secretos y perfiles de conexión",
            updatedAtMs = now
        ),
        RmeeComponentRecord(
            id = "security_shield",
            name = "Seguridad, Cortafuegos Local & Auditoría",
            category = "Seguridad",
            state = RmeeComponentState.VERIFICADO,
            versionTag = "v6",
            notes = "Auditoría real de paquetes OS, reglas allowlist locales, notas sin bloqueo AES-256",
            updatedAtMs = now
        ),
        RmeeComponentRecord(
            id = "media_mx",
            name = "Media (Reproductor MX, EXIF, Voz)",
            category = "Multimedia",
            state = RmeeComponentState.VERIFICADO,
            versionTag = "v6",
            notes = "MediaPlayer nativo, cola de reproducción, limpieza EXIF real y grabadora AAC",
            updatedAtMs = now
        ),
        RmeeComponentRecord(
            id = "portal_hub",
            name = "Portal (Repos, APKs SHA-256, HTML5)",
            category = "Distribución",
            state = RmeeComponentState.VERIFICADO,
            versionTag = "v6",
            notes = "Escáner APKs locales con digest SHA-256 y constructor web HTML5",
            updatedAtMs = now
        ),
        RmeeComponentRecord(
            id = "automation_guardian",
            name = "Automatización & Guardián Anti-Bucles",
            category = "Flujos",
            state = RmeeComponentState.VERIFICADO,
            versionTag = "v6",
            notes = "WorkManager con restricciones reales, historial CSV y límite 5 ejecuciones/min",
            updatedAtMs = now
        ),
        RmeeComponentRecord(
            id = "alpha_omega",
            name = "Alpha Ω (12 Submódulos)",
            category = "Laboratorio",
            state = RmeeComponentState.INSTALADO,
            versionTag = "v6",
            notes = "Detección real de binarios disponibles en entorno y telemetría de dispositivo",
            updatedAtMs = now
        )
    )

    private fun fmtTime(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))

    companion object {
        private const val THREE_DAYS_MS = 3L * 24L * 60L * 60L * 1000L

        fun isRayosXCommand(prompt: String): Boolean {
            val lower = prompt.lowercase()
            return lower.contains("rayos x de infinity") ||
                lower.contains("rayos-x de infinity") ||
                lower == "rayos x" ||
                lower.contains("exportar rmee")
        }
    }
}
