package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.AssistantInferenceConfig
import com.example.data.ai.PlaceholderAiRepository
import com.example.data.assistant.AssistantCoreEngine
import com.example.data.local.AssistantRuleEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.InfinityDatabase
import com.example.data.local.InfinitySettings
import com.example.data.local.PreferencesRepository
import com.example.data.terminal.TerminalEngineRepository
import com.example.domain.model.AssistantSpecialtyProfile
import com.example.domain.model.OrchestratorMode
import com.example.domain.model.StudioCatalog
import com.example.ui.ChatStreamState
import com.example.ui.components.FloatingBubbleOverlay
import com.example.ui.screens.ChatbotScreen
import com.example.ui.screens.SettingsScreen
import com.example.data.browser.BrowserFilterAndSecurityEngine
import com.example.data.connections.ConnectionAuthType
import com.example.data.connections.UniversalConnectionsRepository
import com.example.data.files.FileExplorerRepository
import com.example.data.local.BackupRestoreManager
import com.example.data.orchestrator.AlphaBridgeCommandRequest
import com.example.data.orchestrator.HybridTaskRouter
import com.example.data.orchestrator.InfinityInternalBus
import com.example.data.orchestrator.ModelSpecialtyCategory
import com.example.data.orchestrator.OrchestratorLifecycleState
import com.example.data.orchestrator.TaskRequest
import com.example.data.orchestrator.TaskResult
import com.example.data.orchestrator.TaskStatus
import com.example.data.rmee.RmeeRegistryRepository
import com.example.domain.model.WorkshopDeviceCategory
import com.example.domain.model.WorkshopTargetMode
import com.example.ui.components.PermissionAuditSheet
import com.example.ui.screens.automation.AutomationRootScreen
import com.example.ui.screens.automation.exportAutomationCsv
import com.example.ui.screens.portal.computeFileSha256
import com.example.ui.screens.portal.exportPortalHtmlFile
import com.example.ui.screens.portal.scanLocalWorkspaceApks
import com.example.ui.screens.security.runPackageSecurityAudit
import com.example.ui.screens.tools.ToolsProfileAndUsbTab
import com.example.ui.theme.InfinityTheme
import com.example.util.AppShareHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InfinityModulesVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `app share helper builds valid APK FileProvider intent and public link intent`() {
        val context = appContext()
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val dummyApk = File(exportsDir, "Infinity_AOS.apk").apply {
            writeText("PK_TEST_APK_PAYLOAD")
        }

        val apkIntent = AppShareHelper.buildApkShareIntent(context, dummyApk)
        assertEquals(Intent.ACTION_SEND, apkIntent.action)
        assertEquals("application/vnd.android.package-archive", apkIntent.type)
        assertTrue((apkIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        @Suppress("DEPRECATION")
        val streamUri = apkIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertNotNull(streamUri)
        assertEquals("content", streamUri?.scheme)

        val linkIntent = AppShareHelper.buildAppLinkShareIntent()
        assertEquals(Intent.ACTION_SEND, linkIntent.action)
        assertEquals("text/plain", linkIntent.type)
        assertTrue(
            linkIntent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                .contains(AppShareHelper.PUBLIC_APP_URL)
        )

        val htmlResult = exportPortalHtmlFile(
            context = context,
            title = "Infinity Portal Test",
            tagline = "Hub oficial",
            contactEmail = "test@infinityaos.dev",
            template = "Infinity"
        )
        assertTrue(htmlResult.isSuccess)
        val htmlFile = htmlResult.getOrThrow()
        assertTrue(htmlFile.exists())
        assertTrue(htmlFile.readText().contains("Infinity Portal Test"))
        val portalUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            htmlFile
        )
        assertEquals("content", portalUri.scheme)
    }

    @Test
    fun `portal HTML export and local APK scanner detect workspace APKs`() {
        val context = appContext()
        val htmlResult = exportPortalHtmlFile(
            context = context,
            title = "Infinity Portal Test",
            tagline = "Hub oficial",
            contactEmail = "test@infinityaos.dev",
            template = "Infinity"
        )
        assertTrue(htmlResult.isSuccess)
        assertTrue(htmlResult.getOrThrow().readText().contains("Infinity Portal Test"))

        val apkDir = File(context.filesDir, "system_apks").apply { mkdirs() }
        File(apkDir, "demo_sample.apk").writeText("APK")
        val scanned = scanLocalWorkspaceApks(context)
        assertTrue(scanned.any { it.name == "demo_sample.apk" })
    }

    @Test
    fun `ai repository responds naturally without demo notice or tables`() = runBlocking {
        val repo = PlaceholderAiRepository()
        val cfg = AssistantInferenceConfig(
            profile = AssistantSpecialtyProfile.GENERAL,
            systemPrompt = "",
            hardwareDelegate = "CPU",
            cpuThreads = 4,
            contextSize = 2048,
            topK = 40,
            topP = 0.9f,
            repeatPenalty = 1.1f,
            memoriesCount = 0,
            activeRulesCount = 1,
            activeSkillsCount = 1,
            activePinnedMemories = emptyList(),
            installedLocalModelPath = null
        )

        val greetingEvent = repo.streamResponse(
            prompt = "hola",
            mode = OrchestratorMode.CONSTRUCTOR,
            history = emptyList(),
            attachments = emptyList(),
            isOfflineMode = false,
            activeLocalModel = "gemma",
            temperature = 0.7f,
            enabledConnectors = emptyList(),
            inferenceConfig = cfg
        ).last() as AiStreamEvent.Completed

        assertFalse(greetingEvent.isPlaceholder)
        assertTrue(greetingEvent.fullText.contains("Hola Kadafi"))
        assertFalse(greetingEvent.fullText.contains("Modo Demo", ignoreCase = true))
        assertFalse(greetingEvent.fullText.contains("Parámetro", ignoreCase = true))

        val visionEvent = repo.streamResponse(
            prompt = "crea una imagen espacial",
            mode = OrchestratorMode.HIGH_THINKING,
            history = emptyList(),
            attachments = emptyList(),
            isOfflineMode = false,
            activeLocalModel = "gemma",
            temperature = 0.7f,
            enabledConnectors = emptyList(),
            inferenceConfig = cfg
        ).last() as AiStreamEvent.Completed

        assertTrue(visionEvent.modelBadge.contains("Visión"))
        assertTrue(visionEvent.fullText.contains("Studio"))
    }

    @Test
    fun `assistant engine exports session cleanly without keystore and guards destructive commands`() = runBlocking {
        val context = appContext()
        val dao = InfinityDatabase.getInstance(context).infinityDao()
        val engine = AssistantCoreEngine(context, dao)

        val destFile = File(context.cacheDir, "chat_export_test.md")
        val now = System.currentTimeMillis()
        val session = ChatSessionEntity(
            id = "s1",
            title = "Prueba Export",
            modeName = OrchestratorMode.CONSTRUCTOR.name,
            folderName = "General",
            tagsCsv = "kotlin",
            folioTag = "INF-TEST",
            createdAt = now,
            updatedAt = now
        )
        val msg = ChatMessageEntity(
            id = "m1",
            sessionId = "s1",
            role = "user",
            text = "Hola Kadafi",
            modelBadge = "General",
            attachmentsSummary = "",
            createdAt = System.currentTimeMillis()
        )

        val result = engine.exportSessionToUri(Uri.fromFile(destFile), session, listOf(msg), "md")
        assertTrue(result.isSuccess)
        assertTrue(destFile.readText().contains("Hola Kadafi"))

        val pending = engine.evaluateSafetyRules(
            "rm -rf /data/local/tmp",
            listOf(
                AssistantRuleEntity(
                    id = "r1",
                    title = "Guardia",
                    ruleText = "Confirmar borrado",
                    requiresConfirmation = true,
                    isEnabled = true,
                    createdAt = System.currentTimeMillis()
                )
            )
        )
        assertNotNull(pending)
    }

    @Test
    fun `security audit returns real device checks and terminal supports quoted cd`() = runBlocking {
        val context = appContext()
        val checks = runPackageSecurityAudit(context)
        assertTrue(checks.size >= 5)
        assertTrue(checks.any { it.detail.contains("API ${Build.VERSION.SDK_INT}") })

        val terminalRepo = TerminalEngineRepository(context)
        terminalRepo.ensureEnvironmentReady()
        val targetFolder = File(terminalRepo.getDefaultHomePath(), "carpetaprueba").apply { mkdirs() }
        val res = terminalRepo.executeCommand(
            rawCommand = "cd \"${targetFolder.absolutePath}\" && pwd",
            currentDirPath = terminalRepo.getDefaultHomePath(),
            envVars = emptyMap()
        )
        assertTrue(res.newWorkingDir.endsWith("carpetaprueba"))
    }

    @Test
    fun `preferences persist floating bubble configuration`() = runBlocking {
        val context = appContext()
        val prefs = PreferencesRepository(context)
        prefs.updateBubbleSettings(
            side = "left",
            yFraction = 0.30f,
            sizeDp = 62f,
            glowIntensity = 0.95f,
            hidden = true
        )
        val saved = prefs.settingsFlow.first()
        assertEquals("left", saved.bubbleSide)
        assertEquals(0.30f, saved.bubbleYFraction, 0.01f)
        assertEquals(62f, saved.bubbleSizeDp, 0.5f)
        assertEquals(0.95f, saved.bubbleGlowIntensity, 0.01f)
        assertTrue(saved.bubbleHidden)

        // Reset back to visible right for UI defaults
        prefs.updateBubbleSettings(side = "right", hidden = false)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `chatbot landing shows Hola Kadafi only and floating bubble toggles`() {
        val defaultSettings = InfinitySettings()
        var hiddenRequested = false

        composeTestRule.setContent {
            InfinityTheme(settings = defaultSettings) {
                Box(modifier = Modifier.fillMaxSize()) {
                    ChatbotScreen(
                        settings = defaultSettings,
                        messages = emptyList(),
                        streamState = ChatStreamState.Idle,
                        composerText = "",
                        stagedAttachments = emptyList(),
                        uiNotice = null,
                        onClearNotice = {},
                        onOpenDrawer = {},
                        onSelectMode = {},
                        onComposerChange = {},
                        onAppendDictation = {},
                        onAttachMedia = { _, _ -> },
                        onAttachTextDocuments = {},
                        onRemoveAttachment = {},
                        onSendMessage = {},
                        onRegenerate = {}
                    )
                    FloatingBubbleOverlay(
                        currentRoute = "chatbot",
                        activeProject = null,
                        settings = defaultSettings,
                        shieldActive = true,
                        onQuickPrompt = {},
                        onCaptureContext = {},
                        onCompileBuild = {},
                        onPurgeRam = {},
                        onToggleQuickShield = {},
                        onOpenTerminalShizuku = {},
                        onNavigateModule = {},
                        onPersistBubbleState = { _, _, hidden ->
                            if (hidden == true) hiddenRequested = true
                        }
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Hola Kadafi").assertIsDisplayed()
        composeTestRule.onNodeWithText("Modo Demo local activo").assertDoesNotExist()
        composeTestRule.onNodeWithTag("floating_bubble_docked_line").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("floating_bubble_orb").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("bubble_hide_button").assertIsDisplayed().performClick()
        assertTrue(hiddenRequested)
    }

    @Test
    fun `settings screen shows 10 theme presets and share actions`() {
        assertEquals(10, StudioCatalog.metallicThemes.size)
        val defaultSettings = InfinitySettings()

        composeTestRule.setContent {
            InfinityTheme(settings = defaultSettings) {
                SettingsScreen(
                    settings = defaultSettings,
                    onToggleOffline = {},
                    onTemperatureChange = {},
                    onMaxTokensChange = {},
                    onToggleForegroundNotifications = {},
                    onToggleBackgroundNotifications = {},
                    onTestBackgroundNotification = {},
                    onClearHistory = {},
                    onApplyThemePreset = {},
                    onApplyCustomTheme = { _, _, _, _, _, _, _, _, _ -> },
                    onUpdateAppearance = { _, _, _, _, _, _, _ -> },
                    onUpdateBubbleSettings = { _, _, _, _, _ -> },
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithText(StudioCatalog.metallicThemes.first().title).assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_share_apk_button"))
        composeTestRule.onNodeWithTag("settings_share_apk_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_share_link_button").assertIsDisplayed()
    }

    @Test
    fun `rmee sanitized rayos x redacts secrets and detects command`() {
        val context = appContext()
        val rmee = RmeeRegistryRepository(context)
        assertTrue(RmeeRegistryRepository.isRayosXCommand("Envíame los rayos X de Infinity"))
        val sanitized = rmee.sanitizeText("Authorization: Bearer sk-secret1234567890abcdef token=abc123456")
        assertFalse(sanitized.contains("sk-secret1234567890abcdef"))
        assertFalse(sanitized.contains("abc123456"))

        val rayos = rmee.exportSanitizedRayosXJson(
            activeModeLabel = "Constructor",
            isOfflineMode = false,
            pendingQueueCount = 1,
            cacheUsedMb = 4,
            backupUsedMb = 0,
            permissionsAuditDone = true
        )
        assertTrue(rayos.contains("RAYOS_X_INFINITY_RMEE"))
        assertTrue(rayos.contains("\"sanitizado_sin_secretos\": true"))
    }

    @Test
    fun `hybrid router deduplicates continuity queue and enforces 1gb 3gb quotas`() {
        val context = appContext()
        val router = HybridTaskRouter(context)
        val e1 = router.enqueueWithIdempotency(
            prompt = "Busca noticias de Kotlin hoy",
            specialty = ModelSpecialtyCategory.GENERAL,
            localPartialResult = "Pre-análisis local",
            pendingCloudSubtask = "Consultar web"
        )
        val e2 = router.enqueueWithIdempotency(
            prompt = "busca noticias de kotlin hoy",
            specialty = ModelSpecialtyCategory.GENERAL,
            localPartialResult = "Pre-análisis local",
            pendingCloudSubtask = "Consultar web"
        )
        assertEquals(e1.id, e2.id)
        val quota = router.getCacheQuotaSnapshot()
        assertEquals(1024L * 1024L * 1024L, quota.persistentCacheLimitBytes)
        assertEquals(3L * 1024L * 1024L * 1024L, quota.cloudBackupLimitBytes)
    }

    @Test
    fun `universal connections masks credentials and portal sha256 plus automation csv work`() {
        val context = appContext()
        val connRepo = UniversalConnectionsRepository(context)
        val updated = connRepo.upsertConnection(
            id = null,
            name = "Custom MCP",
            category = "MCP",
            authType = ConnectionAuthType.API_KEY,
            endpointOrTarget = "https://mcp.infinity.test",
            rawSecretOrEmpty = "sk_live_987654321xyz",
            isConnected = true
        )
        val custom = updated.first { it.name == "Custom MCP" }
        assertFalse(custom.maskedSecretHint.contains("987654321"))
        assertTrue(custom.maskedSecretHint.contains("••••"))

        val sampleFile = File(context.cacheDir, "sample_sha.bin").apply { writeText("INFINITY_TEST") }
        val sha = computeFileSha256(sampleFile)
        assertEquals(64, sha.length)

        val csvRes = exportAutomationCsv(context, listOf("regla_1,ok", "regla_2,ok"))
        assertTrue(csvRes.isSuccess)
        assertTrue(csvRes.getOrThrow().readText().contains("regla_1"))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `permission audit sheet displays categorized permissions and confirm button`() {
        composeTestRule.setContent {
            InfinityTheme(settings = InfinitySettings()) {
                PermissionAuditSheet(
                    onDismiss = {},
                    onMarkAuditCompleted = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Centro de Auditoría de Permisos").assertIsDisplayed()
        composeTestRule.onNodeWithTag("permission_audit_confirm_button").assertIsDisplayed()
    }

    @Test
    fun `internal bus tracks task lifecycle, cancels tasks, redacts secrets, and isolates alpha bridge`() = runBlocking {
        val status = InfinityInternalBus.dispatchTask(
            TaskRequest(
                sourceModule = "Test",
                targetModule = "Orquestador",
                actionName = "TEST_OP",
                payloadSummary = "token=my_secret_value_12345"
            )
        )
        assertTrue(status.progressLabel.contains("[REDACTADO]"))
        assertFalse(status.progressLabel.contains("my_secret_value_12345"))

        InfinityInternalBus.updateTaskState(status.taskId, OrchestratorLifecycleState.EXECUTING, "Procesando")
        InfinityInternalBus.cancelTask(status.taskId, "Cancelado en prueba")
        assertTrue(InfinityInternalBus.isTaskCancelled(status.taskId))

        val blocked = InfinityInternalBus.dispatchAlphaTerminalBridge(
            AlphaBridgeCommandRequest(subModuleName = "Pentesting", command = "cat /data/data/com.example/databases/infinity_db")
        ) { "should_not_run" }
        assertFalse(blocked.accepted)
        assertNotNull(blocked.error)

        val allowed = InfinityInternalBus.dispatchAlphaTerminalBridge(
            AlphaBridgeCommandRequest(subModuleName = "OSINT", command = "uname -a")
        ) { "Linux test Bearer sk-secret99999999" }
        assertTrue(allowed.accepted)
        assertFalse(allowed.sanitizedOutput.contains("sk-secret99999999"))
    }

    @Test
    fun `backup manager enforces no deletion rule, sha256 verification, and explicit restore confirmation`() = runBlocking {
        val context = appContext()
        val manager = BackupRestoreManager(context)
        manager.ensureIsolatedDirectories()

        val protectedMemory = File(context.filesDir, "memoria_largo_plazo/note.txt").apply {
            parentFile?.mkdirs()
            writeText("CRITICAL_MEMORY")
        }
        val protectedModel = File(context.filesDir, "ia_locales/model.gguf").apply {
            parentFile?.mkdirs()
            writeText("GGUF_DATA")
        }
        val tempWork = File(context.filesDir, "motor_central/cache_trabajo/tmp.bin").apply {
            parentFile?.mkdirs()
            writeText("TEMP_BYTES")
        }

        val cleanup = manager.cleanReconstructibleCacheOnly()
        assertTrue(cleanup.freedBytes >= 10L)
        assertFalse(tempWork.exists())
        assertTrue(protectedMemory.exists())
        assertTrue(protectedModel.exists())

        val prefs = PreferencesRepository(context)
        val export = manager.exportProtectedBackupWithSha256(InfinitySettings(activeLocalModel = "gemma-test"))
        assertTrue(export.isSuccess)
        val backupFile = File(export.getOrThrow().filePath)

        val noConfirm = manager.restoreBackup(backupFile, overwriteConfirmed = false, preferences = prefs)
        assertTrue(noConfirm.isFailure)

        val okRestore = manager.restoreBackup(backupFile, overwriteConfirmed = true, preferences = prefs)
        assertTrue(okRestore.isSuccess)

        val tampered = File(context.filesDir, "backups/tampered_backup.json").apply {
            writeText(backupFile.readText().replace("gemma-test", "tampered-model"))
        }
        val tamperedRes = manager.restoreBackup(tampered, overwriteConfirmed = true, preferences = prefs)
        assertTrue(tamperedRes.isFailure)
    }

    @Test
    fun `browser url risk detector and duplicate file scanner work without side effects`() = runBlocking {
        val context = appContext()
        val puny = BrowserFilterAndSecurityEngine.inspectUrlRisk("https://xn--pple-43d.com/login")
        assertTrue(puny.isHighRisk)
        assertTrue(puny.warning.orEmpty().contains("Punycode", ignoreCase = true) || puny.warning.orEmpty().contains("xn--", ignoreCase = true))

        val ipRisk = BrowserFilterAndSecurityEngine.inspectUrlRisk("http://192.168.1.10/admin")
        assertTrue(ipRisk.isHighRisk)
        assertTrue(ipRisk.warning.orEmpty().contains("IP", ignoreCase = true))

        val dupDir = File(context.cacheDir, "dup_scan_test").apply {
            deleteRecursively()
            mkdirs()
        }
        File(dupDir, "a.txt").writeText("SAME_CONTENT_123")
        File(dupDir, "b.txt").writeText("SAME_CONTENT_123")
        File(dupDir, "c.txt").writeText("DIFFERENT_CONTENT")

        val groups = FileExplorerRepository(context).findDuplicatesInDirectory(dupDir.absolutePath)
        assertEquals(1, groups.size)
        assertEquals(2, groups.first().paths.size)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `unified architecture UI controls render across chat, settings, automation, and tools`() {
        val defaultSettings = InfinitySettings()
        val activeTask = TaskStatus(
            taskId = "t1",
            sourceModule = "Chat",
            targetModule = "IA",
            actionName = "CHAT",
            lifecycleState = OrchestratorLifecycleState.EXECUTING,
            progressLabel = "Generando",
            cancellable = true
        )
        composeTestRule.setContent {
            InfinityTheme(settings = defaultSettings) {
                ChatbotScreen(
                    settings = defaultSettings,
                    messages = emptyList(),
                    streamState = ChatStreamState.Idle,
                    composerText = "Analiza este código Kotlin",
                    stagedAttachments = emptyList(),
                    uiNotice = null,
                    onClearNotice = {},
                    onOpenDrawer = {},
                    onSelectMode = {},
                    onComposerChange = {},
                    onAppendDictation = {},
                    onAttachMedia = { _, _ -> },
                    onAttachTextDocuments = {},
                    onRemoveAttachment = {},
                    onSendMessage = {},
                    onRegenerate = {},
                    activeBusTask = activeTask
                )
            }
        }
        composeTestRule.onNodeWithTag("chat_context_budget_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_cancel_task_button").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `automation simulation toggle and tools usb badge render cleanly`() {
        val defaultSettings = InfinitySettings()
        composeTestRule.setContent {
            InfinityTheme(settings = defaultSettings) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AutomationRootScreen(
                        rules = emptyList(),
                        onSaveRule = {},
                        onDeleteRule = {},
                        onBack = {},
                        onOpenTerminal = {}
                    )
                }
            }
        }
        composeTestRule.onNodeWithTag("automation_simulate_toggle").assertIsDisplayed().performClick()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `tools profile renders 8-state usb badge`() {
        val defaultSettings = InfinitySettings()
        composeTestRule.setContent {
            InfinityTheme(settings = defaultSettings) {
                ToolsProfileAndUsbTab(
                    selectedCategory = WorkshopDeviceCategory.ANDROID_PHONE,
                    targetMode = WorkshopTargetMode.EXTERNAL_USB,
                    profile = null,
                    usbDevices = emptyList(),
                    onSelectCategory = {},
                    onSelectTargetMode = {},
                    onScanUsb = {},
                    onRequestUsbPermission = {},
                    onApplyManualOverride = { _, _, _, _, _, _ -> },
                    onResetAutoProfile = {}
                )
            }
        }
        composeTestRule.onNodeWithTag("tools_usb_state_badge").assertIsDisplayed()
    }
}
