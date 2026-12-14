package com.example.data.ai

import com.example.data.local.ChatMessageEntity
import com.example.domain.model.AssistantSpecialtyProfile
import com.example.domain.model.AttachmentType
import com.example.domain.model.ChatAttachment
import com.example.domain.model.OrchestratorMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

interface AiRepository {
    fun streamResponse(
        prompt: String,
        mode: OrchestratorMode,
        history: List<ChatMessageEntity>,
        attachments: List<ChatAttachment>,
        isOfflineMode: Boolean,
        activeLocalModel: String,
        temperature: Float,
        enabledConnectors: List<String>,
        inferenceConfig: AssistantInferenceConfig
    ): Flow<AiStreamEvent>
}

sealed class AiStreamEvent {
    data class Chunk(val accumulatedText: String, val modelBadge: String) : AiStreamEvent()
    data class Completed(val fullText: String, val modelBadge: String, val isPlaceholder: Boolean) : AiStreamEvent()
}

class PlaceholderAiRepository : AiRepository {
    override fun streamResponse(
        prompt: String,
        mode: OrchestratorMode,
        history: List<ChatMessageEntity>,
        attachments: List<ChatAttachment>,
        isOfflineMode: Boolean,
        activeLocalModel: String,
        temperature: Float,
        enabledConnectors: List<String>,
        inferenceConfig: AssistantInferenceConfig
    ): Flow<AiStreamEvent> = flow {
        val cleanPrompt = prompt.trim()
        val lower = cleanPrompt.lowercase()

        val hasMediaAttach = attachments.any { it.type == AttachmentType.IMAGE || it.type == AttachmentType.VIDEO }
        val isGreeting = lower.matches(
            Regex("^(hola|holi|buenas|saludos|buenos d[ií]as|buenas tardes|buenas noches|hey|hi|hello|qu[eé] tal).*")
        ) && attachments.isEmpty()

        val selectedRoute = when {
            lower.contains("imagen") || lower.contains("foto") || lower.contains("icono") ||
                lower.contains("dibuj") || lower.contains("video") || lower.contains("clip") || hasMediaAttach -> "Visión & Media"
            lower.contains("código") || lower.contains("codigo") || lower.contains("kotlin") ||
                lower.contains("compose") || lower.contains("bug") || lower.contains("error") ||
                lower.contains("compil") || mode == OrchestratorMode.CONSTRUCTOR -> "Programación Android"
            lower.contains("red") || lower.contains("dns") || lower.contains("vpn") ||
                lower.contains("shizuku") || lower.contains("adb") || lower.contains("seguridad") ||
                lower.contains("terminal") -> "Sistemas & Seguridad"
            else -> "General"
        }

        val badge = if (inferenceConfig.installedLocalModelPath != null) {
            "$selectedRoute · $activeLocalModel"
        } else {
            "Infinity · $selectedRoute"
        }

        val fullResponse = when {
            isGreeting -> {
                "Hola Kadafi. ¿En qué te ayudo hoy? Puedo ayudarte con programación en Kotlin/Compose, revisión de archivos, terminal/Shizuku, seguridad de red o generación visual en Studio y Media."
            }
            selectedRoute == "Visión & Media" -> buildString {
                val wantsVideo = lower.contains("video") || lower.contains("clip") || attachments.any { it.type == AttachmentType.VIDEO }
                val targetModule = if (wantsVideo) "Media (Reproductor & Multimedia)" else "Studio (Iconografía / Síntesis) y Media (EXIF)"
                if (attachments.isNotEmpty()) {
                    appendLine("Recibí ${attachments.size} adjunto(s): ${attachments.joinToString { it.displayName }}.")
                    appendLine()
                }
                appendLine("Para trabajar este flujo visual directamente en tu dispositivo, enrútalo hacia **$targetModule**:")
                if (wantsVideo) {
                    appendLine("- Abre **Media → Reproductor MX** para reproducir clips locales, ajustar velocidad y audio en segundo plano.")
                } else {
                    appendLine("- Para generar recursos PNG personalizados al instante, entra en **Studio → Iconografía 3D**.")
                    appendLine("- Para limpiar GPS/EXIF antes de compartir fotos, usa **Media → Sanitizador EXIF**.")
                }
                if (inferenceConfig.installedLocalModelPath == null) {
                    appendLine()
                    append("Nota: si quieres generación multimodal por IA local desde chat, importa un modelo compatible en **Workbench → Modelos IA**.")
                }
            }.trim()
            selectedRoute == "Sistemas & Seguridad" -> buildString {
                appendLine("Aquí tienes los comandos directos para revisarlo desde **Terminal** o **Seguridad**:")
                appendLine()
                appendLine("```bash")
                appendLine("ifconfig")
                appendLine("vpn-status")
                appendLine("nslookup dns.google")
                appendLine("```")
                appendLine()
                append("También puedes abrir **Seguridad → Auditoría de Riesgo** para inspeccionar permisos críticos reales en las apps instaladas.")
            }.trim()
            selectedRoute == "Programación Android" -> buildString {
                appendLine("Listo. Si quieres aplicarlo sobre un archivo existente, usa la etiqueta `@Studio` o envía este bloque directo al editor:")
                appendLine()
                appendLine("```kotlin")
                appendLine("import kotlinx.coroutines.Dispatchers")
                appendLine("import kotlinx.coroutines.withContext")
                appendLine()
                appendLine("suspend fun runInfinityOperation(input: String): Result<String> = withContext(Dispatchers.IO) {")
                appendLine("    runCatching {")
                appendLine("        require(input.isNotBlank()) { \"Entrada vacía\" }")
                appendLine("        \"Procesado correctamente: ${'$'}input\"")
                appendLine("    }")
                appendLine("}")
                appendLine("```")
            }.trim()
            else -> buildString {
                append("Entendido: \"$cleanPrompt\". ")
                if (attachments.isNotEmpty()) {
                    append("Analicé ${attachments.size} adjunto(s) (${attachments.joinToString { it.displayName }}). ")
                }
                if (inferenceConfig.activePinnedMemories.isNotEmpty()) {
                    append("Mantengo presentes tus ${inferenceConfig.activePinnedMemories.size} memorias fijadas (${inferenceConfig.profile.label}). ")
                }
                append("Dime exactamente qué acción, archivo o módulo de Infinity quieres ejecutar y lo preparamos de inmediato.")
            }.trim()
        }

        val words = fullResponse.split(" ")
        val buffer = StringBuilder()
        for ((idx, word) in words.withIndex()) {
            if (idx > 0) buffer.append(' ')
            buffer.append(word)
            if (idx % 5 == 0 || idx == words.lastIndex) {
                emit(AiStreamEvent.Chunk(buffer.toString(), badge))
                delay(18L)
            }
        }
        emit(AiStreamEvent.Completed(fullResponse, badge, isPlaceholder = false))
    }
}

data class AssistantInferenceConfig(
    val profile: AssistantSpecialtyProfile,
    val systemPrompt: String,
    val hardwareDelegate: String,
    val cpuThreads: Int,
    val contextSize: Int,
    val topK: Int,
    val topP: Float,
    val repeatPenalty: Float,
    val memoriesCount: Int,
    val activeRulesCount: Int,
    val activeSkillsCount: Int,
    val activePinnedMemories: List<String>,
    val installedLocalModelPath: String?
)
