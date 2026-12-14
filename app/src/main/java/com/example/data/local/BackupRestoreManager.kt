package com.example.data.local

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class CacheCleanupReport(
    val freedBytes: Long,
    val preservedProtectedFolders: List<String>
)

data class BackupPreviewInfo(
    val filePath: String,
    val fileName: String,
    val createdAtMs: Long,
    val schemaVersion: String,
    val payloadSha256: String,
    val checksumValid: Boolean,
    val sizeBytes: Long,
    val summary: String
)

/**
 * Enforces "Regla de No Eliminación":
 * - Temporary working cache (cacheDir + filesDir/motor_central/cache_trabajo) can be cleaned safely up to 1 GB quota.
 * - Long-term protected folders (ia_locales, conocimiento_offline, memoria_largo_plazo, tools_vault, studio_workspace, vault, databases)
 *   are NEVER deleted by cache cleanup.
 * - Backups follow a 3 GB quota and verify SHA-256 checksums before restore.
 */
class BackupRestoreManager(private val context: Context) {

    private val protectedFolderNames = listOf(
        "ia_locales",
        "conocimiento_offline",
        "memoria_largo_plazo",
        "tools_vault",
        "studio_workspace",
        "vault",
        "databases"
    )

    private val backupsDir: File
        get() = File(context.filesDir, "backups").apply { mkdirs() }

    private val tempWorkCacheDir: File
        get() = File(context.filesDir, "motor_central/cache_trabajo").apply { mkdirs() }

    fun ensureIsolatedDirectories() {
        protectedFolderNames.forEach { name ->
            File(context.filesDir, name).mkdirs()
        }
        tempWorkCacheDir.mkdirs()
        backupsDir.mkdirs()
    }

    fun cleanReconstructibleCacheOnly(): CacheCleanupReport {
        ensureIsolatedDirectories()
        var freed = 0L
        listOf(context.cacheDir, tempWorkCacheDir).forEach { dir ->
            dir.listFiles()?.forEach { child ->
                val sz = measureSize(child)
                if (child.deleteRecursively()) {
                    freed += sz
                }
            }
        }
        return CacheCleanupReport(
            freedBytes = freed,
            preservedProtectedFolders = protectedFolderNames
        )
    }

    fun exportProtectedBackupWithSha256(
        settings: InfinitySettings,
        notes: String = "Respaldo de configuración, memoria y registro Infinity AO"
    ): Result<BackupPreviewInfo> = runCatching {
        ensureIsolatedDirectories()
        val currentBackupBytes = measureSize(backupsDir)
        val limitBytes = 3L * 1024L * 1024L * 1024L
        if (currentBackupBytes > limitBytes) {
            error("Cuota de respaldos de 3 GB superada (${currentBackupBytes / (1024 * 1024)} MB)")
        }

        val now = System.currentTimeMillis()
        val protectedStats = JSONArray().apply {
            protectedFolderNames.forEach { folder ->
                val f = File(context.filesDir, folder)
                put(JSONObject().apply {
                    put("folder", folder)
                    put("bytes", measureSize(f))
                })
            }
        }

        val payloadObj = JSONObject().apply {
            put("activeMode", settings.activeMode.name)
            put("isOfflineMode", settings.isOfflineMode)
            put("activeLocalModel", settings.activeLocalModel)
            put("temperature", settings.temperature.toDouble())
            put("maxTokens", settings.maxTokens)
            put("themePreset", settings.themePreset)
            put("primaryHex", settings.primaryHex)
            put("secondaryHex", settings.secondaryHex)
            put("accentHex", settings.accentHex)
            put("backgroundHex", settings.backgroundHex)
            put("surfaceHex", settings.surfaceHex)
            put("cardHex", settings.cardHex)
            put("borderHex", settings.borderHex)
            put("textHex", settings.textHex)
            put("textSecondaryHex", settings.textSecondaryHex)
            put("cornerRadiusDp", settings.cornerRadiusDp.toDouble())
            put("fontScale", settings.fontScale.toDouble())
            put("uiFontFamily", settings.uiFontFamily)
            put("baseSystemPrompt", settings.baseSystemPrompt)
            put("cpuProfile", settings.cpuProfile)
            put("gpuBackend", settings.gpuBackend)
            put("enabledSkillsCsv", settings.enabledSkillsCsv)
            put("protectedFolders", protectedStats)
        }

        val canonicalPayload = payloadObj.toString()
        val sha256 = sha256Hex(canonicalPayload)

        val root = JSONObject().apply {
            put("schemaVersion", "infinity_backup_v1")
            put("createdAtMs", now)
            put("notes", notes)
            put("payloadSha256", sha256)
            put("payload", payloadObj)
        }

        val outFile = File(backupsDir, "infinity_backup_${now}.json")
        outFile.writeText(root.toString(2), Charsets.UTF_8)

        BackupPreviewInfo(
            filePath = outFile.absolutePath,
            fileName = outFile.name,
            createdAtMs = now,
            schemaVersion = "infinity_backup_v1",
            payloadSha256 = sha256,
            checksumValid = true,
            sizeBytes = outFile.length(),
            summary = "Modelo: ${settings.activeLocalModel} · Tema: ${settings.themePreset} · Sin secretos"
        )
    }

    fun listBackups(): List<File> {
        ensureIsolatedDirectories()
        return backupsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun previewBackupManifest(file: File): Result<BackupPreviewInfo> = runCatching {
        if (!file.exists()) error("Archivo de respaldo no encontrado")
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val schema = root.optString("schemaVersion", "desconocido")
        val created = root.optLong("createdAtMs", 0L)
        val expectedSha = root.optString("payloadSha256", "")
        val payloadObj = root.getJSONObject("payload")
        val actualSha = sha256Hex(payloadObj.toString())
        val valid = expectedSha.isNotBlank() && expectedSha.equals(actualSha, ignoreCase = true)
        val model = payloadObj.optString("activeLocalModel", "N/D")
        val theme = payloadObj.optString("themePreset", "N/D")
        BackupPreviewInfo(
            filePath = file.absolutePath,
            fileName = file.name,
            createdAtMs = created,
            schemaVersion = schema,
            payloadSha256 = expectedSha,
            checksumValid = valid,
            sizeBytes = file.length(),
            summary = "Modelo: $model · Tema: $theme · SHA-256: ${if (valid) "VÁLIDO" else "INVÁLIDO"}"
        )
    }

    suspend fun restoreBackup(
        file: File,
        overwriteConfirmed: Boolean,
        preferences: PreferencesRepository
    ): Result<BackupPreviewInfo> {
        if (!overwriteConfirmed) {
            return Result.failure(IllegalStateException("Se requiere confirmación explícita antes de sobrescribir la configuración"))
        }
        val preview = previewBackupManifest(file).getOrElse { return Result.failure(it) }
        if (!preview.checksumValid) {
            return Result.failure(SecurityException("Checksum SHA-256 inválido; restauración abortada por seguridad"))
        }
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val payload = root.getJSONObject("payload")
            preferences.setOfflineMode(payload.optBoolean("isOfflineMode", false))
            if (payload.has("activeLocalModel")) {
                preferences.setActiveLocalModel(payload.getString("activeLocalModel"))
            }
            if (payload.has("temperature")) {
                preferences.setTemperature(payload.getDouble("temperature").toFloat())
            }
            if (payload.has("maxTokens")) {
                preferences.setMaxTokens(payload.getInt("maxTokens"))
            }
            if (payload.has("themePreset") && payload.has("primaryHex")) {
                preferences.applyThemePreset(
                    preset = payload.optString("themePreset", "ORO_METALICO"),
                    primary = payload.optString("primaryHex", "#FFD400"),
                    secondary = payload.optString("secondaryHex", "#C5CAD6"),
                    accent = payload.optString("accentHex", "#22C55E"),
                    background = payload.optString("backgroundHex", "#0C0910"),
                    surface = payload.optString("surfaceHex", "#15101D"),
                    card = payload.optString("cardHex", "#231B30"),
                    border = payload.optString("borderHex", "#2E2440"),
                    text = payload.optString("textHex", "#F5F2FA"),
                    textSecondary = payload.optString("textSecondaryHex", "#9F96B5")
                )
            }
            preview
        }
    }

    private fun measureSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { measureSize(it) } ?: 0L
    }

    private fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
