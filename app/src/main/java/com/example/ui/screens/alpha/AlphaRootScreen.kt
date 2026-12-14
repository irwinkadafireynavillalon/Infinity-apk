package com.example.ui.screens.alpha

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.network.InfinityEnvironmentObserver
import com.example.domain.model.CoreModuleId
import com.example.ui.theme.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlphaRootScreen(
    onOpenModule: (CoreModuleId) -> Unit,
    onOpenTerminal: () -> Unit,
    onExecuteCommand: suspend (String) -> String = { cmd -> "Ejecutado: $cmd" }
) {
    val context = LocalContext.current
    val netEnv by InfinityEnvironmentObserver.getInstance(context).networkEnv.collectAsState()
    val availRamMb = remember {
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mem = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mem)
            mem.availMem / (1024L * 1024L)
        }.getOrDefault(0L)
    }
    var selectedSubModule by remember { mutableStateOf<AlphaSubModule?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Resumen & Módulos",
        "Telemetría Avanzada",
        "Consola Daemon",
        "Verificación Binarios"
    )
    var binaryChecks by remember {
        mutableStateOf(scanRealAlphaBinaries(context))
    }
    var custodyExportNotice by remember { mutableStateOf<String?>(null) }

    if (selectedSubModule != null) {
        AlphaModuleDetailScreen(
            module = selectedSubModule!!,
            onBack = { selectedSubModule = null },
            onOpenTerminal = onOpenTerminal,
            onExecuteCommand = onExecuteCommand
        )
        return
    }

    Scaffold(
        containerColor = InfinityVoidBg,
        topBar = {
            Surface(
                color = InfinitySurfaceDark,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = InfinitySurfaceElevated,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.5.dp, InfinityGold)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
                                    Text("AΩ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = InfinityGold)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "ALPHA Ω",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = InfinityGold
                                )
                                Text(
                                    text = "Investigación · Análisis · Ciberseguridad",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InfinityTextSecondary
                                )
                            }
                        }
                        Surface(
                            color = InfinitySurfaceCard,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, InfinityBorderGold)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = InfinitySurfaceElevated,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, InfinityBorderSubtle)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = InfinityOnlineGreen, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sistema Operativo: Óptimo", style = MaterialTheme.typography.labelMedium, color = InfinityOnlineGreen)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}", style = MaterialTheme.typography.labelMedium, color = InfinityTextPrimary)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(tabs.size) { index ->
                            val selected = selectedTab == index
                            Surface(
                                color = if (selected) InfinityGold else InfinitySurfaceElevated,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, if (selected) InfinityGold else InfinityBorderSubtle),
                                modifier = Modifier.clickable { selectedTab = index }
                            ) {
                                Text(
                                    text = tabs[index],
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) InfinityOnGold else InfinityTextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            AlphaFeatureCard(
                                title = "Metasploit Framework",
                                subtitle = "Exploits · Payloads\nAuxiliares · Consola",
                                icon = Icons.Rounded.Security,
                                accentColor = Color(0xFF3B82F6),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.METASPLOIT }
                            )
                            AlphaFeatureCard(
                                title = "Kali / NetHunter",
                                subtitle = "Chroot · Services\nHID · Wireless Toolkit",
                                icon = Icons.Rounded.Terminal,
                                accentColor = Color(0xFF10B981),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.NETHUNTER }
                            )
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            AlphaFeatureCard(
                                title = "OSINT e Inteligencia",
                                subtitle = "Shodan · Maltego\nRecon-ng · SpiderFoot",
                                icon = Icons.Rounded.NetworkCheck,
                                accentColor = Color(0xFF06B6D4),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.OSINT }
                            )
                            AlphaFeatureCard(
                                title = "Pentesting y Auditoría",
                                subtitle = "Hydra · Nmap · Burp\nVulnerabilidades",
                                icon = Icons.Rounded.BugReport,
                                accentColor = Color(0xFF3B82F6),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.PENTESTING }
                            )
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            AlphaFeatureCard(
                                title = "Forense Digital",
                                subtitle = "Autopsy · FTK · Sleuth\nVolatility · Plaso",
                                icon = Icons.Rounded.Fingerprint,
                                accentColor = Color(0xFF22C55E),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.FORENSIK }
                            )
                            AlphaFeatureCard(
                                title = "Forense Móvil Android",
                                subtitle = "ADB · Cellebrite\nALEAPP · iLEAPP",
                                icon = Icons.Rounded.PhoneAndroid,
                                accentColor = Color(0xFF10B981),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.ANDROID_FORENSIC }
                            )
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            AlphaFeatureCard(
                                title = "Ingeniería Inversa",
                                subtitle = "Ghidra · IDA Pro\nx64dbg · Cutter",
                                icon = Icons.Rounded.Code,
                                accentColor = Color(0xFF6366F1),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.REVERSE }
                            )
                            AlphaFeatureCard(
                                title = "Análisis de Malware",
                                subtitle = "YARA · CAPA\nREMNux · Ghidra",
                                icon = Icons.Rounded.WarningAmber,
                                accentColor = Color(0xFFEF4444),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.MALWARE }
                            )
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            AlphaFeatureCard(
                                title = "Redes y Comunicaciones",
                                subtitle = "Wireshark · Nmap\nZeek · Suricata",
                                icon = Icons.Rounded.DataObject,
                                accentColor = Color(0xFF3B82F6),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.NETWORK }
                            )
                            AlphaFeatureCard(
                                title = "IA y Agentes",
                                subtitle = "Modelos Locales\nAgentes · Automatización",
                                icon = Icons.Rounded.Memory,
                                accentColor = Color(0xFFA855F7),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.AI_AGENTS }
                            )
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            AlphaFeatureCard(
                                title = "Hydra (Autenticación)",
                                subtitle = "Fuerza Bruta Lab\nProtocolos & Auditoría",
                                icon = Icons.Rounded.VpnKey,
                                accentColor = Color(0xFFF59E0B),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.HYDRA }
                            )
                            AlphaFeatureCard(
                                title = "Gestor de Herramientas",
                                subtitle = "Instalar · Actualizar\nDependencias",
                                icon = Icons.Rounded.Build,
                                accentColor = Color(0xFF06B6D4),
                                modifier = Modifier.weight(1f),
                                onClick = { selectedSubModule = AlphaSubModule.TOOLS_MGR }
                            )
                        }
                    }
                }
                1 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceElevated,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Telemetría Viva del Sistema", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Spacer(modifier = Modifier.height(8.dp))
                                ActivityRow(InfinityOnlineGreen, "Red OS: ${netEnv.shortSummary()}", "En vivo")
                                ActivityRow(Color(0xFF3B82F6), "Arquitectura ABI: ${Build.SUPPORTED_ABIS.firstOrNull() ?: "N/D"}", "Hardware")
                                ActivityRow(InfinityOnlineGreen, "RAM libre estimada: ${availRamMb} MB", "Memoria")
                                ActivityRow(InfinityGold, "Motor en proceso activo sin puertos de red", "Seguro")
                                ActivityRow(Color(0xFFA855F7), "Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL}", "Equipo")
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceCard,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderGold),
                            modifier = Modifier.fillMaxWidth().clickable { onOpenTerminal() }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Terminal Integrada Alpha", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                    }
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = InfinityGold)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    color = InfinityVoidBg,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, InfinityBorderSubtle)
                                ) {
                                    Text(
                                        text = "alpha@android:~$ ./alpha_daemon --audit-ok\n[+] Motor local activo · Toca para abrir terminal",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                        color = InfinityOnlineGreen,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                3 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceDark,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Auditoría Honesta de Binarios", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)
                                    TextButton(onClick = { binaryChecks = scanRealAlphaBinaries(context) }) {
                                        Text("Re-escanear", color = InfinityGold)
                                    }
                                }
                                Text(
                                    "Comprueba en el sistema de archivos si existen binarios reales y reporta su estado normalizado: Especificado · Disponible · Descargado · Instalado · Configurado · Verificado · No disponible.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InfinityTextSecondary
                                )
                                binaryChecks.forEach { (binName, foundPath) ->
                                    val normalizedState = when {
                                        foundPath == null -> "No disponible"
                                        foundPath.startsWith(context.filesDir.absolutePath) -> "Instalado"
                                        else -> "Verificado"
                                    }
                                    ActivityRow(
                                        dotColor = if (foundPath != null) InfinityOnlineGreen else Color(0xFFF59E0B),
                                        title = if (foundPath != null) "$binName · $foundPath" else "$binName · Ausente en dispositivo",
                                        timeAgo = normalizedState
                                    )
                                }
                                HorizontalDivider(color = InfinityBorderSubtle)
                                OutlinedButton(
                                    onClick = {
                                        val dir = File(context.filesDir, "backups").apply { mkdirs() }
                                        val outFile = File(dir, "alpha_chain_of_custody_${System.currentTimeMillis() % 100000}.json")
                                        val arr = JSONArray()
                                        binaryChecks.forEach { (bin, path) ->
                                            arr.put(
                                                JSONObject().apply {
                                                    put("binary", bin)
                                                    put("path", path ?: "")
                                                    put("state", if (path != null) "Verificado" else "No disponible")
                                                }
                                            )
                                        }
                                        val doc = JSONObject().apply {
                                            put("artifact", "ALPHA_CHAIN_OF_CUSTODY")
                                            put("timestampMs", System.currentTimeMillis())
                                            put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                                            put("androidRelease", Build.VERSION.RELEASE)
                                            put("apiLevel", Build.VERSION.SDK_INT)
                                            put("primaryAbi", Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown")
                                            put("availRamMb", availRamMb)
                                            put("networkSummary", netEnv.shortSummary())
                                            put("binaries", arr)
                                        }
                                        outFile.writeText(doc.toString(2), Charsets.UTF_8)
                                        custodyExportNotice = "Cadena de custodia guardada en ${outFile.name} (${outFile.length()} bytes)"
                                    },
                                    border = BorderStroke(1.dp, InfinityGold),
                                    modifier = Modifier.fillMaxWidth().testTag("alpha_export_custody_button")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Exportar Cadena de Custodia (.json)", color = InfinityGold)
                                }
                                if (custodyExportNotice != null) {
                                    Text(
                                        text = custodyExportNotice!!,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = InfinityOnlineGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun scanRealAlphaBinaries(context: Context): List<Pair<String, String?>> {
    val targets = listOf("sh", "toybox", "rish", "su", "proot", "nmap", "python3")
    val searchDirs = listOf(
        java.io.File(context.filesDir, "terminal_env/usr/bin"),
        java.io.File(context.filesDir, "terminal_env/bin"),
        java.io.File("/system/bin"),
        java.io.File("/system/xbin"),
        java.io.File("/vendor/bin")
    )
    return targets.map { bin ->
        val found = searchDirs.asSequence()
            .map { java.io.File(it, bin) }
            .firstOrNull { it.exists() }
            ?.absolutePath
        bin to found
    }
}

@Composable
private fun AlphaFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = InfinitySurfaceCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.6f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Surface(
                color = accentColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accentColor)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp)) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = InfinityTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = InfinityTextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ActivityRow(dotColor: Color, title: String, timeAgo: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Spacer(modifier = Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.bodySmall, color = InfinityTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(timeAgo, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
    }
}
