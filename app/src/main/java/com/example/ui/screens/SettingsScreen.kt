package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.BackupPreviewInfo
import com.example.data.local.InfinitySettings
import com.example.data.orchestrator.AuditEvent
import com.example.data.orchestrator.StartupHealthSnapshot
import com.example.data.orchestrator.TaskStatus
import com.example.domain.model.MetallicThemePreset
import com.example.domain.model.StudioCatalog
import com.example.ui.theme.*
import com.example.util.AppShareHelper
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: InfinitySettings,
    onToggleOffline: (Boolean) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onMaxTokensChange: (Int) -> Unit,
    onToggleForegroundNotifications: (Boolean) -> Unit,
    onToggleBackgroundNotifications: (Boolean) -> Unit,
    onTestBackgroundNotification: () -> Unit,
    onClearHistory: () -> Unit,
    onApplyThemePreset: (MetallicThemePreset) -> Unit,
    onApplyCustomTheme: (String, String, String, String, String, String, String, String, String) -> Unit,
    onUpdateAppearance: (Float?, Float?, Float?, Float?, String?, String?, Float?) -> Unit,
    onUpdateBubbleSettings: (String?, Float?, Float?, Float?, Boolean?) -> Unit = { _, _, _, _, _ -> },
    onBack: () -> Unit,
    onOpenPermissionAudit: () -> Unit = {},
    onRunEvolutionAudit: () -> Unit = {},
    onExportRayosX: () -> String = { "{}" },
    cacheQuotaSummary: String = "Caché temporal límite 1 GB · Respaldo límite 3 GB",
    evolutionOverdue: Boolean = false,
    busTasks: List<TaskStatus> = emptyList(),
    busAuditLog: List<AuditEvent> = emptyList(),
    startupHealth: StartupHealthSnapshot? = null,
    backups: List<File> = emptyList(),
    lastBackupPreview: BackupPreviewInfo? = null,
    onCleanCacheOnly: () -> Unit = {},
    onCreateBackup: () -> Unit = {},
    onPreviewBackup: (File) -> Unit = {},
    onRestoreBackup: (File, Boolean) -> Unit = { _, _ -> }
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var shareFeedback by remember { mutableStateOf<String?>(null) }
    var rayosFeedback by remember { mutableStateOf<String?>(null) }
    var pendingRestoreFile by remember { mutableStateOf<File?>(null) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Apariencia & Temas",
        "Asistente & Burbuja",
        "Red & Permisos",
        "Cuotas & Rayos X"
    )

    var customPrimary by remember { mutableStateOf(settings.primaryHex) }
    var customText by remember { mutableStateOf(settings.textHex) }
    var customBorder by remember { mutableStateOf(settings.borderHex) }

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUpdateAppearance(null, null, null, null, null, uri.toString(), null)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingAction?.invoke()
        }
        pendingAction = null
    }

    fun runWithNotificationPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                action()
            } else {
                pendingAction = action
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            action()
        }
    }

    Scaffold(
        containerColor = InfinityVoidBg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(InfinitySurfaceDark)
                    .statusBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .padding(horizontal = 8.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = InfinityGold
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = InfinityGold
                    )
                }
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tabs.size) { idx ->
                        val selected = selectedTab == idx
                        FilterChip(
                            selected = selected,
                            onClick = { selectedTab = idx },
                            label = { Text(tabs[idx], style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("settings_tab_$idx")
                        )
                    }
                }
                HorizontalDivider(color = InfinityBorderSubtle)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .testTag("settings_list")
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        SettingsCard(title = "Temas y Personalización Visual") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Selecciona uno de los 10 temas predeterminados:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InfinityTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    StudioCatalog.metallicThemes.forEach { preset ->
                                        val selected = settings.themePreset == preset.id
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onApplyThemePreset(preset) },
                                            label = { Text(preset.title, style = MaterialTheme.typography.labelMedium) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.Palette,
                                                    contentDescription = null,
                                                    tint = if (selected) InfinityOnGold else InfinityGold,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                HorizontalDivider(color = InfinityBorderSubtle)
                                Spacer(modifier = Modifier.height(4.dp))

                                Text(
                                    text = "Fondo de Imagen y Opacidad",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InfinityTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { wallpaperPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Elegir Fondo")
                                    }
                                    if (settings.wallpaperUri.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = { onUpdateAppearance(null, null, null, null, null, "", null) },
                                            border = BorderStroke(1.dp, InfinityErrorRed),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Quitar Fondo", color = InfinityErrorRed)
                                        }
                                    }
                                }

                                Text(
                                    text = "Opacidad / Trasparencia de Fondo: ${(settings.wallpaperDimAlpha * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = InfinityTextSecondary
                                )
                                Slider(
                                    value = settings.wallpaperDimAlpha,
                                    onValueChange = { onUpdateAppearance(null, null, null, null, null, null, it) },
                                    valueRange = 0.2f..0.98f,
                                    colors = SliderDefaults.colors(thumbColor = InfinityGold, activeTrackColor = InfinityGold)
                                )

                                Spacer(modifier = Modifier.height(4.dp))
                                HorizontalDivider(color = InfinityBorderSubtle)
                                Spacer(modifier = Modifier.height(4.dp))

                                Text(
                                    text = "Color de Letra, Contorno y Barras",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InfinityTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = customPrimary,
                                        onValueChange = { customPrimary = it },
                                        label = { Text("Color Primario") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = customText,
                                        onValueChange = { customText = it },
                                        label = { Text("Color de Letra") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = customBorder,
                                        onValueChange = { customBorder = it },
                                        label = { Text("Color Contorno") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            onApplyCustomTheme(
                                                customPrimary,
                                                settings.secondaryHex,
                                                settings.accentHex,
                                                settings.backgroundHex,
                                                settings.surfaceHex,
                                                settings.cardHex,
                                                customBorder,
                                                customText,
                                                settings.textSecondaryHex
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = InfinitySurfaceElevated),
                                        modifier = Modifier.align(Alignment.CenterVertically).height(50.dp)
                                    ) {
                                        Text("Aplicar Colores", color = InfinityGold)
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Escala de Tamaño y Contornos de Barras: ${String.format("%.2f", settings.fontScale)}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = InfinityTextSecondary
                                )
                                Slider(
                                    value = settings.fontScale,
                                    onValueChange = { onUpdateAppearance(null, it, null, null, null, null, null) },
                                    valueRange = 0.80f..1.40f,
                                    colors = SliderDefaults.colors(thumbColor = InfinityGold, activeTrackColor = InfinityGold)
                                )

                                Text(
                                    text = "Grosor de Contornos (Border): ${String.format("%.1f", settings.borderThicknessDp)} dp",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = InfinityTextSecondary
                                )
                                Slider(
                                    value = settings.borderThicknessDp,
                                    onValueChange = { onUpdateAppearance(null, null, null, it, null, null, null) },
                                    valueRange = 0.5f..3.0f,
                                    colors = SliderDefaults.colors(thumbColor = InfinityGold, activeTrackColor = InfinityGold)
                                )
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        SettingsCard(title = "Orquestación Híbrida y Modo") {
                            SettingsSwitchRow(
                                title = "Modo Offline (IA local prioritaria)",
                                subtitle = "Usa perfil local ${settings.activeLocalModel} en filesDir",
                                checked = settings.isOfflineMode,
                                onCheckedChange = onToggleOffline,
                                tag = "settings_offline_switch"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Temperatura: ${String.format("%.2f", settings.temperature)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = InfinityTextPrimary
                            )
                            Slider(
                                value = settings.temperature,
                                onValueChange = onTemperatureChange,
                                valueRange = 0.0f..1.5f,
                                colors = SliderDefaults.colors(
                                    thumbColor = InfinityGold,
                                    activeTrackColor = InfinityGold
                                )
                            )
                            Text(
                                text = "Máximo de tokens: ${settings.maxTokens}",
                                style = MaterialTheme.typography.labelLarge,
                                color = InfinityTextPrimary
                            )
                            Slider(
                                value = settings.maxTokens.toFloat(),
                                onValueChange = { onMaxTokensChange((it / 128f).roundToInt() * 128) },
                                valueRange = 256f..8192f,
                                colors = SliderDefaults.colors(
                                    thumbColor = InfinityGold,
                                    activeTrackColor = InfinityGold
                                )
                            )
                        }
                    }
                    item {
                        SettingsCard(title = "Burbuja Flotante y Contorno Lateral") {
                            SettingsSwitchRow(
                                title = "Mostrar burbuja flotante lateral",
                                subtitle = if (settings.bubbleHidden) "Actualmente oculta (actívala para mostrar la barra dorada)" else "Visible y acoplada al borde ${if (settings.bubbleSide == "left") "izquierdo" else "derecho"}",
                                checked = !settings.bubbleHidden,
                                onCheckedChange = { show -> onUpdateBubbleSettings(null, null, null, null, !show) },
                                tag = "settings_bubble_visibility_switch"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Borde de acoplamiento:", style = MaterialTheme.typography.labelMedium, color = InfinityTextPrimary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("left" to "Izquierdo", "right" to "Derecho").forEach { (sideKey, label) ->
                                    FilterChip(
                                        selected = settings.bubbleSide == sideKey,
                                        onClick = { onUpdateBubbleSettings(sideKey, null, null, null, false) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Tamaño: ${settings.bubbleSizeDp.roundToInt()} dp · Brillo dorado: ${(settings.bubbleGlowIntensity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                            Slider(
                                value = settings.bubbleSizeDp,
                                onValueChange = { onUpdateBubbleSettings(null, null, it, null, null) },
                                valueRange = 42f..70f,
                                colors = SliderDefaults.colors(thumbColor = InfinityGold, activeTrackColor = InfinityGold)
                            )
                            Slider(
                                value = settings.bubbleGlowIntensity,
                                onValueChange = { onUpdateBubbleSettings(null, null, null, it, null) },
                                valueRange = 0.25f..1.0f,
                                colors = SliderDefaults.colors(thumbColor = InfinityGold, activeTrackColor = InfinityGold)
                            )
                        }
                    }
                }
                2 -> {
                    item {
                        SettingsCard(title = "Permisos de Android & Play Policy") {
                            Text(
                                text = "Revisa o concede permisos bajo demanda (Micrófono, Notificaciones) y accesos sin permiso (Photo Picker, SAF, Shizuku).",
                                style = MaterialTheme.typography.bodySmall,
                                color = InfinityTextSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onOpenPermissionAudit,
                                colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                modifier = Modifier.fillMaxWidth().testTag("settings_permission_audit_button")
                            ) {
                                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Abrir Centro de Auditoría de Permisos")
                            }
                        }
                    }
                    item {
                        SettingsCard(title = "Notificaciones (Primer y Segundo Plano)") {
                            SettingsSwitchRow(
                                title = "Notificación en primer plano",
                                subtitle = "Servicio persistente para estado de Infinity AOS",
                                checked = settings.foregroundNotificationsEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        runWithNotificationPermission { onToggleForegroundNotifications(true) }
                                    } else {
                                        onToggleForegroundNotifications(false)
                                    }
                                },
                                tag = "settings_fg_notif_switch"
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            SettingsSwitchRow(
                                title = "Alertas en segundo plano (WorkManager)",
                                subtitle = "Reporta verificaciones de memoria y conectores",
                                checked = settings.backgroundNotificationsEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        runWithNotificationPermission { onToggleBackgroundNotifications(true) }
                                    } else {
                                        onToggleBackgroundNotifications(false)
                                    }
                                },
                                tag = "settings_bg_notif_switch"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    runWithNotificationPermission { onTestBackgroundNotification() }
                                },
                                border = BorderStroke(1.dp, InfinityGold),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Probar Notificación Push Inmediata", color = InfinityGold)
                            }
                        }
                    }
                }
                3 -> {
                    item {
                        SettingsCard(title = "Diagnóstico, Cuotas & Rayos X RMEE") {
                            Text(cacheQuotaSummary, style = MaterialTheme.typography.bodySmall, color = InfinityTextPrimary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (evolutionOverdue) {
                                    "Revisión Evolution (cada 3 días): Pendiente de ejecutar."
                                } else {
                                    "Revisión Evolution (cada 3 días): Al día."
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (evolutionOverdue) InfinityWarningAmber else InfinityOnlineGreen
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = onRunEvolutionAudit,
                                    border = BorderStroke(1.dp, InfinityGold),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Auditoría 3 días", color = InfinityGold)
                                }
                                Button(
                                    onClick = {
                                        val json = onExportRayosX()
                                        val outFile = java.io.File(context.filesDir, "motor_central/rayos_x_settings.json").apply {
                                            parentFile?.mkdirs()
                                            writeText(json, Charsets.UTF_8)
                                        }
                                        rayosFeedback = "Rayos X sanitizado exportado (${outFile.length()} bytes)"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                    modifier = Modifier.weight(1f).testTag("settings_export_rayosx_button")
                                ) {
                                    Text("Rayos X JSON")
                                }
                            }
                            if (!rayosFeedback.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(rayosFeedback!!, style = MaterialTheme.typography.labelSmall, color = InfinityOnlineGreen)
                            }
                        }
                    }
                    item {
                        SettingsCard(title = "Secuencia de Arranque & Regla de No Eliminación") {
                            if (startupHealth != null && startupHealth.steps.isNotEmpty()) {
                                Text(
                                    text = "RAM libre: ${startupHealth.availRamMb}/${startupHealth.totalRamMb} MB · ABI: ${startupHealth.primaryAbi} · Disco libre: ${startupHealth.freeStorageMb} MB",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = InfinityOnlineGreen
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                startupHealth.steps.forEach { step ->
                                    Text(
                                        text = "${step.order}. ${step.moduleName}: ${step.status} — ${step.detail}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (step.ready) InfinityTextPrimary else InfinityWarningAmber
                                    )
                                }
                            } else {
                                Text(
                                    text = "Secuencia de arranque en 5 pasos pendiente de lectura.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InfinityTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onCleanCacheOnly,
                                border = BorderStroke(1.dp, InfinityOnlineGreen),
                                modifier = Modifier.fillMaxWidth().testTag("settings_clean_temp_cache_button")
                            ) {
                                Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = InfinityOnlineGreen, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Limpiar solo caché temporal (sin tocar memoria/modelos)", color = InfinityOnlineGreen)
                            }
                        }
                    }
                    item {
                        SettingsCard(title = "Respaldo & Restauración JSON (SHA-256 · 3 GB)") {
                            Text(
                                text = "Exporta configuración sin secretos con firma SHA-256 y solicita confirmación explícita antes de sobrescribir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InfinityTextSecondary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onCreateBackup,
                                colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                modifier = Modifier.fillMaxWidth().testTag("settings_create_backup_button")
                            ) {
                                Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Crear Respaldo SHA-256")
                            }
                            if (lastBackupPreview != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    color = InfinitySurfaceElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (lastBackupPreview.checksumValid) InfinityOnlineGreen else InfinityErrorRed)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = "${lastBackupPreview.fileName} (${lastBackupPreview.sizeBytes} bytes)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = InfinityTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = lastBackupPreview.summary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (lastBackupPreview.checksumValid) InfinityOnlineGreen else InfinityErrorRed
                                        )
                                    }
                                }
                            }
                            if (backups.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                backups.take(4).forEach { file ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "${file.name} (${(file.length() / 1024L).coerceAtLeast(1L)} KB)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InfinityTextPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                onPreviewBackup(file)
                                                pendingRestoreFile = file
                                            }
                                        ) {
                                            Text("Previsualizar / Restaurar", color = InfinityGold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        SettingsCard(title = "Bus Interno & Auditoría (${busTasks.size} tareas · ${busAuditLog.size} eventos)") {
                            if (busTasks.isEmpty() && busAuditLog.isEmpty()) {
                                Text("Sin eventos recientes en el bus tipado.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
                            } else {
                                busTasks.take(4).forEach { task ->
                                    Text(
                                        text = "[${task.lifecycleState.label}] ${task.sourceModule} -> ${task.targetModule}: ${task.progressLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InfinityGold
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                busAuditLog.take(6).forEach { ev ->
                                    Text(
                                        text = "[${ev.severity}] ${ev.sourceModule}/${ev.action}: ${ev.detail}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InfinityTextSecondary
                                    )
                                }
                            }
                        }
                    }
                    item {
                        SettingsCard(title = "Datos y Almacenamiento") {
                            OutlinedButton(
                                onClick = onClearHistory,
                                border = BorderStroke(1.dp, InfinityErrorRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = InfinityErrorRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Purgar Historial de Sesiones y Caché", color = InfinityErrorRed)
                            }
                        }
                    }
                }
            }

            // Always visible at bottom across all tabs so share actions remain accessible immediately
            item {
                SettingsCard(title = "Compartir Aplicación Infinity") {
                    Text(
                        text = "Envía el instalador APK real o el enlace directo del proyecto en Google AI Studio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InfinityTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                AppShareHelper.shareInstalledApk(context)
                                    .onSuccess { shareFeedback = "APK preparado (${it.name}, ${it.length() / 1024} KB)" }
                                    .onFailure { shareFeedback = "No se pudo compartir APK: ${it.localizedMessage}" }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                            modifier = Modifier.weight(1f).testTag("settings_share_apk_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Compartir APK")
                        }
                        OutlinedButton(
                            onClick = {
                                AppShareHelper.shareAppLink(context)
                                    .onSuccess { shareFeedback = "Selector de enlace abierto" }
                                    .onFailure { shareFeedback = "Error al compartir enlace: ${it.localizedMessage}" }
                            },
                            border = BorderStroke(1.dp, InfinityGold),
                            modifier = Modifier.weight(1f).testTag("settings_share_link_button")
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Compartir Link", color = InfinityGold)
                        }
                    }
                    if (!shareFeedback.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(shareFeedback!!, style = MaterialTheme.typography.labelSmall, color = InfinityOnlineGreen)
                    }
                }
            }
        }

        val restoreTarget = pendingRestoreFile
        if (restoreTarget != null) {
            AlertDialog(
                onDismissRequest = { pendingRestoreFile = null },
                title = { Text("Confirmar Restauración SHA-256", color = InfinityGold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Archivo: ${restoreTarget.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InfinityTextPrimary
                        )
                        if (lastBackupPreview != null) {
                            Text(
                                text = "Integridad: ${if (lastBackupPreview.checksumValid) "SHA-256 VÁLIDO" else "SHA-256 INVÁLIDO"}\n${lastBackupPreview.summary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (lastBackupPreview.checksumValid) InfinityOnlineGreen else InfinityErrorRed
                            )
                        }
                        Text(
                            text = "Esta operación sobrescribirá tus preferencias actuales (modelo, tema, temperatura y tokens). Tus carpetas protegidas y modelos GGUF NO se eliminarán.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InfinityTextSecondary
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val fileToRestore = restoreTarget
                            pendingRestoreFile = null
                            onRestoreBackup(fileToRestore, true)
                        },
                        enabled = lastBackupPreview?.checksumValid != false,
                        colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold)
                    ) {
                        Text("Sobrescribir y Restaurar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRestoreFile = null }) {
                        Text("Cancelar")
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = InfinitySurfaceDark,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, InfinityBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = InfinityGold
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = InfinityTextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = InfinityTextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = InfinityOnGold,
                checkedTrackColor = InfinityGold
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
