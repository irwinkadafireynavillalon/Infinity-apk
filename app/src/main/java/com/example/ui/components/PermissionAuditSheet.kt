package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.theme.InfinityBorderGold
import com.example.ui.theme.InfinityBorderSubtle
import com.example.ui.theme.InfinityGold
import com.example.ui.theme.InfinityOnGold
import com.example.ui.theme.InfinityOnlineGreen
import com.example.ui.theme.InfinitySurfaceCard
import com.example.ui.theme.InfinitySurfaceElevated
import com.example.ui.theme.InfinityTextPrimary
import com.example.ui.theme.InfinityTextSecondary
import com.example.ui.theme.InfinityWarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionAuditSheet(
    onDismiss: () -> Unit,
    onMarkAuditCompleted: () -> Unit
) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }

    val micGranted = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val notifGranted = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val shizukuInstalled = remember(refreshTick) {
        runCatching {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        }.getOrDefault(false)
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshTick++
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshTick++
    }

    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = InfinitySurfaceElevated,
        contentColor = InfinityTextPrimary
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .testTag("permission_audit_sheet")
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Centro de Auditoría de Permisos",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = InfinityGold
                        )
                        Text(
                            text = "Transparencia por categorías (Política Google Play · Cero permisos de almacenamiento amplio)",
                            style = MaterialTheme.typography.bodySmall,
                            color = InfinityTextSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = InfinityBorderSubtle)
            }

            item {
                AuditCategoryCard(
                    title = "1. Permisos en Tiempo de Ejecución (Opcionales)",
                    subtitle = "Solo se solicitan si activas micrófono o alertas.",
                    rows = listOf(
                        AuditRowData(
                            name = "Micrófono (RECORD_AUDIO)",
                            detail = "Dictado de voz en Chat y Grabadora Media (.m4a)",
                            granted = micGranted,
                            actionLabel = if (micGranted) "Concedido" else "Solicitar",
                            onAction = { if (!micGranted) micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                        ),
                        AuditRowData(
                            name = "Notificaciones (POST_NOTIFICATIONS)",
                            detail = "Alertas WorkManager y servicio en primer plano",
                            granted = notifGranted,
                            actionLabel = if (notifGranted) "Concedido" else "Solicitar",
                            onAction = {
                                if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        )
                    )
                )
            }

            item {
                AuditCategoryCard(
                    title = "2. Cero Permisos (Photo Picker & SAF)",
                    subtitle = "No declaramos READ_MEDIA_* ni READ_EXTERNAL_STORAGE.",
                    rows = listOf(
                        AuditRowData(
                            name = "Photo Picker del Sistema",
                            detail = "Seleccionas fotos/videos uno por uno sin exponer tu galería",
                            granted = true,
                            actionLabel = "Cumple Play",
                            onAction = {}
                        ),
                        AuditRowData(
                            name = "Storage Access Framework (SAF)",
                            detail = "Importas modelos .gguf/.task o exportas respaldos JSON por documento",
                            granted = true,
                            actionLabel = "Activo",
                            onAction = {}
                        )
                    )
                )
            }

            item {
                AuditCategoryCard(
                    title = "3. Tiempo de Instalación & Especiales",
                    subtitle = "Red estándar y puentes opcionales del sistema.",
                    rows = listOf(
                        AuditRowData(
                            name = "Red y Servicio DataSync",
                            detail = "INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE_DATA_SYNC",
                            granted = true,
                            actionLabel = "Declarado",
                            onAction = {}
                        ),
                        AuditRowData(
                            name = "Shizuku / Opciones de Desarrollador",
                            detail = if (shizukuInstalled) "Shizuku detectado en el dispositivo" else "Opcional: no instalado",
                            granted = shizukuInstalled,
                            actionLabel = "Ajustes App",
                            onAction = {
                                runCatching {
                                    val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(i)
                                }
                            }
                        )
                    )
                )
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
        HorizontalDivider(color = InfinityBorderSubtle)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            OutlinedButton(
                onClick = {
                    runCatching {
                        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(i)
                    }
                },
                border = BorderStroke(1.dp, InfinityGold),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ajustes Android", color = InfinityGold)
            }
            Button(
                onClick = {
                    onMarkAuditCompleted()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                modifier = Modifier.weight(1f).testTag("permission_audit_confirm_button")
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Confirmar Revisión", fontWeight = FontWeight.Bold)
            }
        }
        }
    }
}

private data class AuditRowData(
    val name: String,
    val detail: String,
    val granted: Boolean,
    val actionLabel: String,
    val onAction: () -> Unit
)

@Composable
private fun AuditCategoryCard(
    title: String,
    subtitle: String,
    rows: List<AuditRowData>
) {
    Surface(
        color = InfinitySurfaceCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = InfinityGold, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
            rows.forEach { row ->
                Surface(
                    color = InfinitySurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, InfinityBorderSubtle)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (row.granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (row.granted) InfinityOnlineGreen else InfinityWarningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(row.name, style = MaterialTheme.typography.labelMedium, color = InfinityTextPrimary, fontWeight = FontWeight.Bold)
                                Text(row.detail, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        OutlinedButton(
                            onClick = row.onAction,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, if (row.granted) InfinityOnlineGreen else InfinityGold)
                        ) {
                            Text(
                                text = row.actionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (row.granted) InfinityOnlineGreen else InfinityGold
                            )
                        }
                    }
                }
            }
        }
    }
}
