package com.example.data.connections

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class ConnectionAuthType(val label: String) {
    OAUTH_ACCOUNT("Cuenta / OAuth"),
    API_KEY("API Key"),
    PROJECT_CREDENTIAL("Credencial de proyecto"),
    LOCAL_CLI_SDK("Integración local CLI/SDK")
}

data class UniversalConnectionRecord(
    val id: String,
    val name: String,
    val category: String,
    val authType: ConnectionAuthType,
    val endpointOrTarget: String,
    val maskedSecretHint: String,
    val isConnected: Boolean,
    val lastVerifiedMs: Long
)

class UniversalConnectionsRepository(private val context: Context) {

    private val registryFile: File
        get() = File(File(context.filesDir, "motor_central").apply { mkdirs() }, "connections_registry.json")

    fun loadAll(): List<UniversalConnectionRecord> {
        if (!registryFile.exists()) {
            val defaults = defaultConnections()
            saveAll(defaults)
            return defaults
        }
        return runCatching {
            val arr = JSONArray(registryFile.readText(Charsets.UTF_8))
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val auth = ConnectionAuthType.entries.firstOrNull { it.name == o.optString("authType") }
                    ?: ConnectionAuthType.LOCAL_CLI_SDK
                UniversalConnectionRecord(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    category = o.optString("category"),
                    authType = auth,
                    endpointOrTarget = o.optString("endpointOrTarget"),
                    maskedSecretHint = o.optString("maskedSecretHint", "No configurado"),
                    isConnected = o.optBoolean("isConnected", false),
                    lastVerifiedMs = o.optLong("lastVerifiedMs", 0L)
                )
            }
        }.getOrElse { defaultConnections() }
    }

    fun upsertConnection(
        id: String?,
        name: String,
        category: String,
        authType: ConnectionAuthType,
        endpointOrTarget: String,
        rawSecretOrEmpty: String,
        isConnected: Boolean
    ): List<UniversalConnectionRecord> {
        val current = loadAll().toMutableList()
        val masked = maskSecret(rawSecretOrEmpty)
        val existingIdx = current.indexOfFirst { it.id == id }
        val record = UniversalConnectionRecord(
            id = id ?: UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Conector" },
            category = category.trim().ifBlank { "MCP" },
            authType = authType,
            endpointOrTarget = endpointOrTarget.trim(),
            maskedSecretHint = if (rawSecretOrEmpty.isNotBlank()) masked else (current.getOrNull(existingIdx)?.maskedSecretHint ?: "Sin secreto"),
            isConnected = isConnected,
            lastVerifiedMs = System.currentTimeMillis()
        )
        if (existingIdx >= 0) current[existingIdx] = record else current.add(0, record)
        saveAll(current)
        return current
    }

    fun toggleConnection(id: String): List<UniversalConnectionRecord> {
        val updated = loadAll().map {
            if (it.id == id) it.copy(isConnected = !it.isConnected, lastVerifiedMs = System.currentTimeMillis()) else it
        }
        saveAll(updated)
        return updated
    }

    private fun maskSecret(secret: String): String {
        val s = secret.trim()
        if (s.isEmpty()) return "Sin secreto"
        if (s.length <= 6) return "••••••"
        return "${s.take(3)}••••${s.takeLast(3)}"
    }

    private fun saveAll(list: List<UniversalConnectionRecord>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { r ->
                arr.put(JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("category", r.category)
                    put("authType", r.authType.name)
                    put("endpointOrTarget", r.endpointOrTarget)
                    put("maskedSecretHint", r.maskedSecretHint)
                    put("isConnected", r.isConnected)
                    put("lastVerifiedMs", r.lastVerifiedMs)
                })
            }
            registryFile.writeText(arr.toString(2), Charsets.UTF_8)
        }
    }

    private fun defaultConnections(): List<UniversalConnectionRecord> = listOf(
        UniversalConnectionRecord(
            id = "conn_firebase_ai",
            name = "Firebase AI Logic (Gemini)",
            category = "Cloud IA",
            authType = ConnectionAuthType.PROJECT_CREDENTIAL,
            endpointOrTarget = "Firebase App Check + Vertex/Gemini",
            maskedSecretHint = "Pendiente de provisión",
            isConnected = false,
            lastVerifiedMs = 0L
        ),
        UniversalConnectionRecord(
            id = "conn_github",
            name = "GitHub Repositorios",
            category = "Código",
            authType = ConnectionAuthType.OAUTH_ACCOUNT,
            endpointOrTarget = "https://api.github.com",
            maskedSecretHint = "OAuth / Enlace directo",
            isConnected = true,
            lastVerifiedMs = System.currentTimeMillis()
        ),
        UniversalConnectionRecord(
            id = "conn_shizuku",
            name = "Shizuku CLI / rish",
            category = "Sistema",
            authType = ConnectionAuthType.LOCAL_CLI_SDK,
            endpointOrTarget = "moe.shizuku.privileged.api",
            maskedSecretHint = "IPC Binder Local",
            isConnected = true,
            lastVerifiedMs = System.currentTimeMillis()
        ),
        UniversalConnectionRecord(
            id = "conn_mcp_custom",
            name = "Servidor MCP / API Externa",
            category = "MCP",
            authType = ConnectionAuthType.API_KEY,
            endpointOrTarget = "https://mcp.ejemplo.local/sse",
            maskedSecretHint = "Configurar token",
            isConnected = false,
            lastVerifiedMs = 0L
        )
    )
}
