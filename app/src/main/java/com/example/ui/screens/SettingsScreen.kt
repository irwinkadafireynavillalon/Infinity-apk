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
import com.example.data.local.InfinitySettings
import com.example.domain.model.MetallicThemePreset
import com.example.domain.model.StudioCatalog
import com.example.ui.theme.*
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
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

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
        ) {
            // Theme & Customization Section (Requested)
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

            item {
                SettingsCard(title = "Orquestación y Modo") {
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
