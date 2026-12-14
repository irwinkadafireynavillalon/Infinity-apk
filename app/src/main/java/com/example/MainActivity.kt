package com.example

import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.data.network.InfinityEnvironmentObserver
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil.compose.AsyncImage
import com.example.data.terminal.TerminalEngineRepository
import com.example.domain.model.ContextInjectionSource
import com.example.domain.model.CoreModuleId
import com.example.domain.model.TerminalShellProfile
import com.example.service.InfinityNotificationHelper
import com.example.ui.BrowserViewModel
import com.example.ui.FilesViewModel
import com.example.ui.InfinityViewModel
import com.example.ui.StudioViewModel
import com.example.ui.SystemViewModel
import com.example.ui.TerminalViewModel
import com.example.ui.ToolsViewModel
import com.example.ui.components.FloatingBubbleOverlay
import com.example.ui.components.InfinityDrawerContent
import com.example.ui.components.PermissionAuditSheet
import com.example.ui.screens.ChatbotScreen
import com.example.ui.screens.ServerConnectorsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.automation.AutomationRootScreen
import com.example.ui.screens.browser.BrowserRootScreen
import com.example.ui.screens.files.FilesRootScreen
import com.example.ui.screens.media.MediaRootScreen
import com.example.ui.screens.portal.PortalRootScreen
import com.example.ui.screens.security.SecurityRootScreen
import com.example.ui.screens.studio.StudioRootScreen
import com.example.ui.screens.system.SystemRootScreen
import com.example.ui.screens.terminal.TerminalRootScreen
import com.example.ui.screens.tools.ToolsRootScreen
import com.example.ui.theme.InfinityTheme
import com.example.ui.theme.MonoFontFamily
import com.example.util.AppShareHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

private const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        InfinityNotificationHelper.ensureChannels(this)
        InfinityEnvironmentObserver.getInstance(applicationContext)
        setContent {
            val viewModel: InfinityViewModel = viewModel()
            val studioViewModel: StudioViewModel = viewModel()
            val toolsViewModel: ToolsViewModel = viewModel()
            val systemViewModel: SystemViewModel = viewModel()
            val filesViewModel: FilesViewModel = viewModel()
            val terminalViewModel: TerminalViewModel = viewModel()
            val browserViewModel: BrowserViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            InfinityTheme(settings = settings) {
                InfinityAppRoot(
                    viewModel = viewModel,
                    studioViewModel = studioViewModel,
                    toolsViewModel = toolsViewModel,
                    systemViewModel = systemViewModel,
                    filesViewModel = filesViewModel,
                    terminalViewModel = terminalViewModel,
                    browserViewModel = browserViewModel
                )
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        runCatching {
            InfinityEnvironmentObserver.getInstance(applicationContext)
                .refreshSnapshot("Configuración Android actualizada")
        }
    }
}

@Composable
fun InfinityAppRoot(
    viewModel: InfinityViewModel,
    studioViewModel: StudioViewModel,
    toolsViewModel: ToolsViewModel,
    systemViewModel: SystemViewModel,
    filesViewModel: FilesViewModel,
    terminalViewModel: TerminalViewModel,
    browserViewModel: BrowserViewModel
) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: CoreModuleId.CHATBOT.route

    val context = LocalContext.current
    val appContext = context.applicationContext
    val inlineTerminalRepo = remember(appContext) { TerminalEngineRepository(appContext) }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val streamState by viewModel.streamState.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val stagedAttachments by viewModel.stagedAttachments.collectAsStateWithLifecycle()
    val uiNotice by viewModel.uiNotice.collectAsStateWithLifecycle()
    val connectors by viewModel.connectors.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val onDeviceModels by viewModel.onDeviceModels.collectAsStateWithLifecycle()
    val pendingAction by viewModel.pendingAction.collectAsStateWithLifecycle()
    val matchingMessageSessionIds by viewModel.matchingMessageSessionIds.collectAsStateWithLifecycle()
    val hardwareTelemetry by studioViewModel.hardwareTelemetry.collectAsStateWithLifecycle()
    val activeProject by studioViewModel.activeProject.collectAsStateWithLifecycle()
    val automationRules by studioViewModel.automationRules.collectAsStateWithLifecycle()
    val browserTabs by browserViewModel.tabs.collectAsStateWithLifecycle()
    val activeBrowserTabId by browserViewModel.activeTabId.collectAsStateWithLifecycle()
    val rmeeSnapshot by viewModel.rmeeSnapshot.collectAsStateWithLifecycle()
    val continuityQueue by viewModel.continuityQueue.collectAsStateWithLifecycle()
    val specialistPool by viewModel.specialistPool.collectAsStateWithLifecycle()
    val cacheQuota by viewModel.cacheQuota.collectAsStateWithLifecycle()
    val universalConnections by viewModel.universalConnections.collectAsStateWithLifecycle()
    val activeOpenModules by viewModel.activeOpenModules.collectAsStateWithLifecycle()
    val pendingModuleOverflowTarget by viewModel.pendingModuleOverflowTarget.collectAsStateWithLifecycle()
    val busTasks by viewModel.busTasks.collectAsStateWithLifecycle()
    val busAuditLog by viewModel.busAuditLog.collectAsStateWithLifecycle()
    val busCapabilities by viewModel.busCapabilities.collectAsStateWithLifecycle()
    val startupHealth by viewModel.startupHealth.collectAsStateWithLifecycle()
    val backupsList by viewModel.backupsList.collectAsStateWithLifecycle()
    val lastBackupPreview by viewModel.lastBackupPreview.collectAsStateWithLifecycle()

    var showPermissionAuditSheet by remember { mutableStateOf(false) }

    LaunchedEffect(settings.permissionsAuditCompleted) {
        if (!settings.permissionsAuditCompleted) {
            showPermissionAuditSheet = true
        }
    }

    LaunchedEffect(browserTabs, activeBrowserTabId) {
        viewModel.updateActiveBrowserTab(browserTabs.firstOrNull { it.id == activeBrowserTabId })
    }

    LaunchedEffect(settings.miniHudEnabled) {
        while (settings.miniHudEnabled) {
            studioViewModel.refreshHardwareTelemetry()
            delay(3000L)
        }
    }

    fun navigateSingleTop(route: String) {
        navController.navigate(route) {
            launchSingleTop = true
            popUpTo(CoreModuleId.CHATBOT.route) { saveState = true }
            restoreState = true
        }
    }

    fun navigateModuleWithPolicy(module: CoreModuleId) {
        if (viewModel.requestOpenWorkspaceModule(module)) {
            navigateSingleTop(module.route)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentRoute == CoreModuleId.CHATBOT.route,
        drawerContent = {
            InfinityDrawerContent(
                sessions = sessions,
                activeSessionId = activeSessionId,
                currentRoute = currentRoute,
                settings = settings,
                matchingMessageSessionIds = matchingMessageSessionIds,
                onSearchFullText = viewModel::searchHistoryFullText,
                onTogglePinSession = viewModel::togglePinSession,
                onNewChat = {
                    viewModel.startNewChat()
                    scope.launch { drawerState.close() }
                    navigateModuleWithPolicy(CoreModuleId.CHATBOT)
                },
                onSelectSession = { id ->
                    viewModel.selectSession(id)
                    scope.launch { drawerState.close() }
                    navigateModuleWithPolicy(CoreModuleId.CHATBOT)
                },
                onDeleteSession = { id -> viewModel.deleteSession(id) },
                onNavigateModule = { module ->
                    scope.launch { drawerState.close() }
                    navigateModuleWithPolicy(module)
                },
                onShareApp = {
                    scope.launch { drawerState.close() }
                    if (AppShareHelper.shareInstalledApk(context).isFailure) {
                        AppShareHelper.shareAppLink(context)
                    }
                },
                onOpenPermissionAudit = {
                    scope.launch { drawerState.close() }
                    showPermissionAuditSheet = true
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    navigateSingleTop(ROUTE_SETTINGS)
                },
                activeOpenModules = activeOpenModules
            )
        }
    ) {
        val cs = MaterialTheme.colorScheme
        val backgroundModifier = if (settings.backgroundMode == "Degradado Metálico") {
            Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        cs.surface,
                        cs.background,
                        cs.surfaceVariant.copy(alpha = 0.65f),
                        cs.background
                    )
                )
            )
        } else {
            Modifier.background(cs.background)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(backgroundModifier)
        ) {
            if (settings.wallpaperUri.isNotBlank()) {
                AsyncImage(
                    model = Uri.parse(settings.wallpaperUri),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            cs.background.copy(
                                alpha = settings.wallpaperDimAlpha.coerceIn(0.2f, 0.96f)
                            )
                        )
                )
            }

            NavHost(
                navController = navController,
                startDestination = CoreModuleId.CHATBOT.route
            ) {
                composable(CoreModuleId.CHATBOT.route) {
                    ChatbotScreen(
                        settings = settings,
                        messages = messages,
                        streamState = streamState,
                        composerText = composerText,
                        stagedAttachments = stagedAttachments,
                        uiNotice = uiNotice,
                        memories = memories,
                        rules = rules,
                        skills = skills,
                        onDeviceModels = onDeviceModels,
                        pendingAction = pendingAction,
                        onConfirmPendingAction = viewModel::confirmOrDismissPendingAction,
                        onClearNotice = viewModel::clearNotice,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onSelectMode = viewModel::setMode,
                        onComposerChange = viewModel::updateComposerText,
                        onAppendDictation = viewModel::appendDictatedText,
                        onAttachMedia = viewModel::attachMedia,
                        onAttachTextDocuments = viewModel::attachTextDocuments,
                        onRemoveAttachment = viewModel::removeAttachment,
                        onSendMessage = viewModel::sendMessage,
                        onRegenerate = viewModel::regenerateLastResponse,
                        onBranchFromMessage = viewModel::branchFromMessage,
                        onEditMessageAndRegenerate = viewModel::editPromptAndRegenerate,
                        onExportSession = viewModel::exportActiveSession,
                        onInjectContext = { source: ContextInjectionSource ->
                            viewModel.injectContextSnippet(source, activeProject)
                        },
                        onSaveCodeAsRecipe = viewModel::saveCodeAsRecipe,
                        onSendCodeToStudio = { lang, code ->
                            val ext = when (lang.lowercase()) {
                                "kotlin", "kt" -> "kt"
                                "python", "py" -> "py"
                                "javascript", "js" -> "js"
                                "typescript", "ts" -> "ts"
                                "bash", "sh" -> "sh"
                                "json" -> "json"
                                "xml" -> "xml"
                                "html" -> "html"
                                "css" -> "css"
                                else -> "txt"
                            }
                            val snippetDir = File(appContext.filesDir, "studio_workspace/snippets").apply { mkdirs() }
                            val snippetFile = File(snippetDir, "chat_snippet_${System.currentTimeMillis()}.$ext")
                            snippetFile.writeText(code)
                            studioViewModel.openExternalFileInStudio(snippetFile.absolutePath)
                            navigateSingleTop(CoreModuleId.STUDIO.route)
                        },
                        onOpenModule = { mod -> navigateModuleWithPolicy(mod) },
                        onSendToTerminal = { cmdPayload, needsShizuku ->
                            terminalViewModel.openFromEcosystem(
                                profile = if (needsShizuku) TerminalShellProfile.SHIZUKU_RISH else TerminalShellProfile.BASH,
                                workingSubdir = "home",
                                banner = "Snippet enviado desde Infinity Chat",
                                envVars = mapOf("SOURCE" to "INFINITY_CHAT"),
                                commandToRun = cmdPayload
                            )
                            navigateModuleWithPolicy(CoreModuleId.TERMINAL)
                        },
                        onSelectProfile = { profileId ->
                            viewModel.updateAssistantPrefs(profileId = profileId)
                        },
                        onUpsertRule = viewModel::upsertRule,
                        onDeleteRule = viewModel::deleteRule,
                        onUpsertMemory = viewModel::upsertMemory,
                        onDeleteMemory = viewModel::deleteMemory,
                        onUpsertSkill = viewModel::upsertSkill,
                        onDeleteSkill = viewModel::deleteSkill,
                        onExecuteSkill = { skill -> viewModel.executeSkillIntoChat(skill, activeProject) },
                        onImportModel = viewModel::importOnDeviceModel,
                        onSelectModel = viewModel::selectOnDeviceModel,
                        onDeleteModel = viewModel::deleteOnDeviceModel,
                        onUpdateInference = viewModel::updateInferenceConfig,
                        onUpdateAssistantPrefs = viewModel::updateAssistantPrefs,
                        onUpdateTtsSettings = viewModel::updateTtsSettings,
                        onUpdateBubbleSettings = viewModel::updateBubbleSettings,
                        universalConnections = universalConnections,
                        continuityQueue = continuityQueue,
                        specialistPool = specialistPool,
                        cacheQuota = cacheQuota,
                        rmeeSnapshot = rmeeSnapshot,
                        onUpsertConnection = viewModel::upsertUniversalConnection,
                        onToggleConnection = viewModel::toggleUniversalConnection,
                        onResumeContinuity = viewModel::resumePendingContinuityItems,
                        onClearCompletedContinuity = viewModel::clearCompletedContinuityItems,
                        onRunEvolutionAudit = viewModel::runEvolutionAuditNow,
                        activeBusTask = busTasks.firstOrNull { it.cancellable },
                        onCancelActiveTask = viewModel::cancelActiveTask,
                        startupHealth = startupHealth
                    )
                }
                composable(CoreModuleId.STUDIO.route) {
                    StudioRootScreen(
                        studioViewModel = studioViewModel,
                        onInjectToChat = { injectedText ->
                            val existing = viewModel.composerText.value
                            val combined = if (existing.isBlank()) injectedText else "$existing\n\n$injectedText"
                            viewModel.updateComposerText(combined)
                            navigateSingleTop(CoreModuleId.CHATBOT.route)
                        },
                        onOpenTerminal = {
                            val projName = activeProject?.name ?: "studio"
                            terminalViewModel.openFromEcosystem(
                                profile = TerminalShellProfile.BASH,
                                workingSubdir = "studio_workspace",
                                banner = "Entorno \$PROJECT_DIR cargado ($projName)",
                                envVars = mapOf("PROJECT_DIR" to "studio_workspace", "PROJECT_NAME" to projName)
                            )
                            navigateSingleTop(CoreModuleId.TERMINAL.route)
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(CoreModuleId.TOOLS.route) {
                    ToolsRootScreen(
                        toolsViewModel = toolsViewModel,
                        onOpenTerminal = {
                            val target = toolsViewModel.targetMode.value.label
                            terminalViewModel.openFromEcosystem(
                                profile = TerminalShellProfile.TALLER_OTG,
                                workingSubdir = "tools_vault",
                                banner = "Consola Taller OTG activa ($target)",
                                envVars = mapOf("TARGET_MODE" to target, "VAULT_DIR" to "tools_vault")
                            )
                            navigateSingleTop(CoreModuleId.TERMINAL.route)
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(CoreModuleId.SYSTEM.route) {
                    SystemRootScreen(
                        systemViewModel = systemViewModel,
                        onOpenTerminalForPackage = { pkgName, apkPath, dataDir, uid ->
                            terminalViewModel.openFromEcosystem(
                                profile = TerminalShellProfile.SHIZUKU_RISH,
                                workingSubdir = "system_apks",
                                banner = "Contexto Sistema: \$TARGET_PKG=$pkgName | \$TARGET_UID=$uid",
                                envVars = mapOf(
                                    "TARGET_PKG" to pkgName,
                                    "TARGET_APK" to apkPath,
                                    "TARGET_DATA" to dataDir,
                                    "TARGET_UID" to uid.toString()
                                ),
                                commandToRun = "rish -c \"dumpsys package $pkgName\""
                            )
                            navigateSingleTop(CoreModuleId.TERMINAL.route)
                        },
                        onOpenInFileExplorer = { subDir ->
                            filesViewModel.openWorkspaceSubdir(subDir)
                            navigateSingleTop(CoreModuleId.FILES.route)
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(CoreModuleId.FILES.route) {
                    FilesRootScreen(
                        filesViewModel = filesViewModel,
                        onOpenTerminal = { currentDir, selectedFile ->
                            terminalViewModel.openFromEcosystem(
                                profile = if (filesViewModel.rootEnabled.value || currentDir.startsWith("/system") || currentDir.startsWith("/data")) {
                                    TerminalShellProfile.SHIZUKU_RISH
                                } else {
                                    TerminalShellProfile.BASH
                                },
                                workingSubdir = "home",
                                banner = "Archivo -> Terminal: \$PWD=$currentDir",
                                envVars = buildMap {
                                    put("PWD", currentDir)
                                    put("SELECTED_DIR", currentDir)
                                    if (!selectedFile.isNullOrBlank()) put("SELECTED_FILE", selectedFile)
                                },
                                commandToRun = "cd \"$currentDir\" && ls -la"
                            )
                            navigateSingleTop(CoreModuleId.TERMINAL.route)
                        },
                        onSendToTools = { filePath ->
                            val file = java.io.File(filePath)
                            val ext = file.extension.lowercase()
                            val folder = when (ext) {
                                "img", "bin", "mbn", "elf", "tar", "md5" -> "firmwares"
                                "apk", "apks", "xapk", "zip" -> "apks"
                                "sh" -> "scripts"
                                else -> "backups"
                            }
                            toolsViewModel.importFileToVault(Uri.fromFile(file), folder, "ARCHIVO")
                            navigateSingleTop(CoreModuleId.TOOLS.route)
                        },
                        onSendToStudio = { filePath ->
                            studioViewModel.openExternalFileInStudio(filePath)
                            navigateSingleTop(CoreModuleId.STUDIO.route)
                        },
                        onSendToChat = { payload ->
                            val existing = viewModel.composerText.value
                            val combined = if (existing.isBlank()) payload else "$existing\n\n$payload"
                            viewModel.updateComposerText(combined)
                            navigateSingleTop(CoreModuleId.CHATBOT.route)
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(CoreModuleId.TERMINAL.route) {
                    TerminalRootScreen(
                        terminalViewModel = terminalViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(CoreModuleId.SERVER.route) {
                    ServerConnectorsScreen(
                        connectors = connectors,
                        onToggleConnector = viewModel::toggleConnector,
                        onUpdateConnector = viewModel::updateConnectorEndpoint,
                        onBack = { navController.popBackStack() },
                        universalConnections = universalConnections,
                        rmeeSnapshot = rmeeSnapshot,
                        onToggleUniversalConnection = viewModel::toggleUniversalConnection,
                        onExportRayosX = viewModel::buildSanitizedRayosXJson
                    )
                }
                composable(CoreModuleId.BROWSER.route) {
                    BrowserRootScreen(
                        browserViewModel = browserViewModel,
                        onAnalyzeWithInfinity = { payload ->
                            val existing = viewModel.composerText.value
                            val combined = if (existing.isBlank()) payload else "$existing\n\n$payload"
                            viewModel.updateComposerText(combined)
                            navigateSingleTop(CoreModuleId.CHATBOT.route)
                        },
                        onOpenInTerminal = { cmd ->
                            terminalViewModel.openFromEcosystem(
                                profile = TerminalShellProfile.BASH,
                                workingSubdir = "downloads",
                                banner = "Consola Navegador: $cmd",
                                envVars = mapOf("SOURCE" to "BROWSER"),
                                commandToRun = cmd
                            )
                            navigateSingleTop(CoreModuleId.TERMINAL.route)
                        },
                        onOpenDownloadsInFiles = {
                            filesViewModel.openWorkspaceSubdir("downloads")
                            navigateSingleTop(CoreModuleId.FILES.route)
                        },
                        onBack = { navController.popBackStack() },
                        onSendHtmlToStudio = { _, html ->
                            val snippetDir = File(appContext.filesDir, "studio_workspace/snippets").apply { mkdirs() }
                            val snippetFile = File(snippetDir, "browser_dom_${System.currentTimeMillis()}.html")
                            snippetFile.writeText(html)
                            studioViewModel.openExternalFileInStudio(snippetFile.absolutePath)
                            navigateSingleTop(CoreModuleId.STUDIO.route)
                        }
                    )
                }
                composable(CoreModuleId.SECURITY.route) {
                    SecurityRootScreen(
                        settings = settings,
                        onUpdateNetworkAndShield = { apn, vpn, dns, key, value ->
                            studioViewModel.updateNetworkAndShields(apn, vpn, dns, key, value)
                        },
                        onBack = { navController.popBackStack() },
                        onOpenTerminal = {
                            terminalViewModel.openFromEcosystem(
                                profile = TerminalShellProfile.SHIZUKU_RISH,
                                workingSubdir = "home",
                                banner = "Consola de Seguridad y Auditoría",
                                envVars = mapOf("SOURCE" to "SECURITY"),
                                commandToRun = "getprop | grep -E \"dns|vpn|secure\""
                            )
                            navigateSingleTop(CoreModuleId.TERMINAL.route)
                        }
                    )
                }
                composable(CoreModuleId.MEDIA.route) {
                    MediaRootScreen(
                        onBack = { navController.popBackStack() },
                        onOpenTerminal = {
                            terminalViewModel.openFromEcosystem(
                                profile = TerminalShellProfile.BASH,
                                workingSubdir = "home",
                                banner = "Consola Media3 / Multimedia",
                                envVars = mapOf("SOURCE" to "MEDIA"),
                                commandToRun = "dumpsys media_session"
                            )
                            navigateSingleTop(CoreModuleId.TERMINAL.route)
                        }
                    )
                }
                composable(CoreModuleId.PORTAL.route) {
                    PortalRootScreen(
                        onBack = { navController.popBackStack() },
                        onOpenTerminal = {
                            terminalViewModel.openFromEcosystem(
                                profile = TerminalShellProfile.BASH,
                                workingSubdir = "portal_web",
                                banner = "Consola Portal & Repositorios",
                                envVars = mapOf("SOURCE" to "PORTAL"),
                                commandToRun = "ls -la"
                            )
                            navigateSingleTop(CoreModuleId.TERMINAL.route)
                        },
                        capabilities = busCapabilities,
                        rmeeSnapshot = rmeeSnapshot
                    )
                }
                composable(CoreModuleId.AUTOMATION.route) {
                    AutomationRootScreen(
                        rules = automationRules,
                        onSaveRule = { r ->
                            studioViewModel.saveAutomationRule(
                                r.targetPackage,
                                r.targetAppName,
                                r.cpuProfile,
                                r.pauseBackgroundSync,
                                r.blockTrackers
                            )
                        },
                        onDeleteRule = studioViewModel::deleteAutomationRule,
                        onBack = { navController.popBackStack() },
                        onOpenTerminal = {
                            terminalViewModel.openFromEcosystem(
                                profile = TerminalShellProfile.BASH,
                                workingSubdir = "home",
                                banner = "Consola Automatización WorkManager",
                                envVars = mapOf("SOURCE" to "AUTOMATION"),
                                commandToRun = "dumpsys jobscheduler | grep -i infinity"
                            )
                            navigateSingleTop(CoreModuleId.TERMINAL.route)
                        }
                    )
                }
                composable(CoreModuleId.ALPHA.route) {
                    com.example.ui.screens.alpha.AlphaRootScreen(
                        onOpenModule = { mod -> navigateSingleTop(mod.route) },
                        onOpenTerminal = {
                            terminalViewModel.openFromEcosystem(
                                profile = TerminalShellProfile.BASH,
                                workingSubdir = "home",
                                banner = "Terminal Alpha Ω integrada",
                                envVars = mapOf("SOURCE" to "ALPHA_DASHBOARD"),
                                commandToRun = "echo 'Alpha Ω Security Daemon active'"
                            )
                            navigateSingleTop(CoreModuleId.TERMINAL.route)
                        },
                        onExecuteCommand = { cmd ->
                            viewModel.executeAlphaTerminalCommand("Alpha Ω", cmd).sanitizedOutput
                        }
                    )
                }
                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        onToggleOffline = viewModel::setOfflineMode,
                        onTemperatureChange = viewModel::setTemperature,
                        onMaxTokensChange = viewModel::setMaxTokens,
                        onToggleForegroundNotifications = viewModel::setForegroundNotification,
                        onToggleBackgroundNotifications = viewModel::setBackgroundNotification,
                        onTestBackgroundNotification = viewModel::triggerBackgroundNotification,
                        onClearHistory = viewModel::clearAllHistory,
                        onApplyThemePreset = studioViewModel::applyThemePreset,
                        onApplyCustomTheme = studioViewModel::applyCustomHexColors,
                        onUpdateAppearance = { glass, scale, corner, border, mode, uri, dim ->
                            studioViewModel.updateAppearance(
                                glassAlpha = glass,
                                fontScale = scale,
                                cornerRadiusDp = corner,
                                borderThickness = border,
                                backgroundMode = mode,
                                wallpaperUri = uri,
                                wallpaperDim = dim
                            )
                        },
                        onUpdateBubbleSettings = viewModel::updateBubbleSettings,
                        onBack = { navController.popBackStack() },
                        onOpenPermissionAudit = { showPermissionAuditSheet = true },
                        onRunEvolutionAudit = viewModel::runEvolutionAuditNow,
                        onExportRayosX = viewModel::buildSanitizedRayosXJson,
                        cacheQuotaSummary = "Caché temporal: ${cacheQuota.cacheUsedMb} / ${cacheQuota.cacheLimitMb} MB · Respaldos: ${cacheQuota.backupUsedMb} / ${cacheQuota.backupLimitMb} MB",
                        evolutionOverdue = rmeeSnapshot?.isEvolutionOverdue == true,
                        busTasks = busTasks,
                        busAuditLog = busAuditLog,
                        startupHealth = startupHealth,
                        backups = backupsList,
                        lastBackupPreview = lastBackupPreview,
                        onCleanCacheOnly = viewModel::cleanReconstructibleCacheOnly,
                        onCreateBackup = viewModel::createProtectedBackup,
                        onPreviewBackup = viewModel::previewBackupFile,
                        onRestoreBackup = viewModel::restoreBackupFile
                    )
                }
            }

            if (settings.miniHudEnabled) {
                DraggableMiniHud(
                    cpuProfile = settings.cpuProfile,
                    availRamMb = hardwareTelemetry?.availRamMb ?: 0L,
                    artUsedMb = hardwareTelemetry?.artHeapUsedMb ?: 0L,
                    thermal = hardwareTelemetry?.thermalCelsius ?: "N/D"
                )
            }

            val shieldActive = settings.shieldWebRtcLeak && settings.shieldWifiArp
            FloatingBubbleOverlay(
                currentRoute = currentRoute,
                activeProject = activeProject,
                settings = settings,
                shieldActive = shieldActive,
                onQuickPrompt = { prompt ->
                    viewModel.updateComposerText(prompt)
                    navigateSingleTop(CoreModuleId.CHATBOT.route)
                },
                onCaptureContext = {
                    val projInfo = if (activeProject != null) {
                        "[Contexto Infinity · Ruta: $currentRoute | Proyecto: ${activeProject!!.name} (${activeProject!!.packageId}) | Arquitectura: ${activeProject!!.architecture} | Modelo: ${settings.activeLocalModel}]\nAnaliza el estado actual y sugiere mejoras:"
                    } else {
                        "[Contexto Infinity · Ruta: $currentRoute | Modelo: ${settings.activeLocalModel}]\nRevisa la pantalla actual:"
                    }
                    viewModel.updateComposerText(projInfo)
                    navigateSingleTop(CoreModuleId.CHATBOT.route)
                },
                onCompileBuild = {
                    studioViewModel.run7StageBuildPipeline()
                },
                onPurgeRam = {
                    studioViewModel.stabilizeRamAndRebuildCache()
                },
                onToggleQuickShield = {
                    val target = !shieldActive
                    studioViewModel.updateNetworkAndShields(null, null, null, "webrtc", target)
                    studioViewModel.updateNetworkAndShields(null, null, null, "wifi", target)
                },
                onOpenTerminalShizuku = {
                    terminalViewModel.openFromEcosystem(
                        profile = TerminalShellProfile.SHIZUKU_RISH,
                        workingSubdir = "home",
                        banner = "Consola Shizuku invocada desde Burbuja Infinity",
                        envVars = mapOf("SOURCE" to "BUBBLE")
                    )
                    navigateSingleTop(CoreModuleId.TERMINAL.route)
                },
                onNavigateModule = { mod ->
                    navigateModuleWithPolicy(mod)
                },
                onPersistBubbleState = { side, yFrac, hidden ->
                    viewModel.updateBubbleSettings(
                        side = side,
                        yFraction = yFrac,
                        hidden = hidden
                    )
                }
            )

            val overflowTarget = pendingModuleOverflowTarget
            if (overflowTarget != null) {
                AlertDialog(
                    onDismissRequest = viewModel::dismissModuleOverflowDialog,
                    title = { Text("Límite de 4 módulos activos") },
                    text = {
                        Column {
                            Text("Para conservar memoria en dispositivo, selecciona cuál de los 4 módulos activos deseas cerrar para abrir ${overflowTarget.title}:")
                            Spacer(modifier = Modifier.size(10.dp))
                            activeOpenModules.forEach { activeMod ->
                                OutlinedButton(
                                    onClick = {
                                        val nextTarget = viewModel.replaceActiveModuleAndOpen(activeMod)
                                        if (nextTarget != null) {
                                            navigateSingleTop(nextTarget.route)
                                        }
                                    },
                                    modifier = Modifier.padding(vertical = 3.dp)
                                ) {
                                    Text("Cerrar ${activeMod.title} y abrir ${overflowTarget.title}")
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = viewModel::dismissModuleOverflowDialog) {
                            Text("Cancelar")
                        }
                    }
                )
            }

            if (showPermissionAuditSheet) {
                PermissionAuditSheet(
                    onDismiss = { showPermissionAuditSheet = false },
                    onMarkAuditCompleted = {
                        viewModel.markPermissionsAuditCompleted()
                        showPermissionAuditSheet = false
                    }
                )
            }
        }
    }
}

@Composable
private fun DraggableMiniHud(
    cpuProfile: String,
    availRamMb: Long,
    artUsedMb: Long,
    thermal: String
) {
    val cs = MaterialTheme.colorScheme
    var offsetX by remember { mutableFloatStateOf(24f) }
    var offsetY by remember { mutableFloatStateOf(160f) }

    Surface(
        color = cs.surface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, cs.primary),
        shadowElevation = 6.dp,
        modifier = Modifier
            .statusBarsPadding()
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX += dragAmount.x
                    offsetY += dragAmount.y
                }
            }
            .testTag("studio_mini_hud_overlay")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Memory,
                contentDescription = "Mini-HUD de telemetría",
                tint = cs.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = "HUD · $cpuProfile · $thermal",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = cs.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "RAM libre ${availRamMb}MB · ART ${artUsedMb}MB",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = cs.onSurface
                )
            }
        }
    }
}
