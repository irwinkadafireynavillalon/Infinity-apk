package com.example.ui.screens.security

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.InfinitySettings
import com.example.data.network.InfinityEnvironmentObserver
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SecretCodeEntry(val brand: String, val code: String, val title: String, val description: String)
data class VaultCredential(val id: String, val title: String, val username: String, val secret: String, val category: String)
data class SecurityAuditCheck(val title: String, val detail: String, val isOk: Boolean)

fun runPackageSecurityAudit(context: Context): List<SecurityAuditCheck> {
    val pm = context.packageManager
    val netEnv = InfinityEnvironmentObserver.getInstance(context).networkEnv.value
    val packages = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        }
    }.getOrDefault(emptyList())

    val userApps = packages.filter {
        val ai = it.applicationInfo
        ai != null && (ai.flags and ApplicationInfo.FLAG_SYSTEM) == 0
    }

    var overlayApps = 0
    var micOrCamApps = 0
    var locationApps = 0
    var installerApps = 0

    userApps.forEach { pkg ->
        val perms = pkg.requestedPermissions ?: return@forEach
        val flags = pkg.requestedPermissionsFlags
        perms.forEachIndexed { idx, perm ->
            val granted = flags != null && idx < flags.size &&
                (flags[idx] and android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
            if (!granted) return@forEachIndexed
            when (perm) {
                Manifest.permission.SYSTEM_ALERT_WINDOW -> overlayApps++
                Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO -> micOrCamApps++
                Manifest.permission.ACCESS_FINE_LOCATION -> locationApps++
                Manifest.permission.REQUEST_INSTALL_PACKAGES -> installerApps++
            }
        }
    }

    val canInstallApkSelf = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        runCatching { pm.canRequestPackageInstalls() }.getOrDefault(false)
    } else true

    return listOf(
        SecurityAuditCheck(
            title = "Aplicaciones de usuario auditadas (${userApps.size} / ${packages.size} total)",
            detail = "$micOrCamApps permisos concedidos de cámara/micrófono y $locationApps de ubicación precisa en apps de terceros.",
            isOk = micOrCamApps <= 12
        ),
        SecurityAuditCheck(
            title = "Superposición de pantalla (Overlay)",
            detail = "$overlayApps app(s) de usuario declaran SYSTEM_ALERT_WINDOW activo.",
            isOk = overlayApps <= 3
        ),
        SecurityAuditCheck(
            title = "Instalación desde orígenes externos",
            detail = "$installerApps app(s) con permiso de instalación; estado propio = ${if (canInstallApkSelf) "Permitido" else "Bloqueado"}.",
            isOk = installerApps <= 4
        ),
        SecurityAuditCheck(
            title = "Túnel VPN y DNS Privado OS",
            detail = "Red: ${netEnv.shortSummary()} · VPN OS: ${if (netEnv.isVpnActive) "Activa" else "Inactiva"} · Private DNS: ${if (netEnv.isPrivateDnsActive) netEnv.privateDnsServer else "Estándar"}",
            isOk = netEnv.isVpnActive || netEnv.isPrivateDnsActive
        ),
        SecurityAuditCheck(
            title = "Plataforma y Nivel de Seguridad Android",
            detail = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · Parche/Build ${Build.DISPLAY.take(28)}",
            isOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        )
    )
}

private fun loadLocalSecurityNotes(context: Context): List<VaultCredential> {
    val file = File(context.filesDir, "security_notes.json")
    if (!file.exists()) return emptyList()
    return runCatching {
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            VaultCredential(
                id = o.optString("id"),
                title = o.optString("title"),
                username = o.optString("username"),
                secret = o.optString("secret"),
                category = o.optString("category", "Nota")
            )
        }
    }.getOrDefault(emptyList())
}

private fun saveLocalSecurityNotes(context: Context, list: List<VaultCredential>) {
    runCatching {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("username", item.username)
                put("secret", item.secret)
                put("category", item.category)
            })
        }
        File(context.filesDir, "security_notes.json").writeText(arr.toString(2))
    }
}

data class LocalFirewallRule(
    val id: String,
    val target: String,
    val action: String, // "BLOQUEAR" or "PERMITIR"
    val enabled: Boolean
)

private fun loadFirewallRules(context: Context): List<LocalFirewallRule> {
    val file = File(context.filesDir, "firewall_rules.json")
    if (!file.exists()) {
        val defaults = listOf(
            LocalFirewallRule("fw1", "telemetry.sdk.tracking", "BLOQUEAR", true),
            LocalFirewallRule("fw2", "ads.mobile.doubleclick.net", "BLOQUEAR", true),
            LocalFirewallRule("fw3", "api.github.com", "PERMITIR", true)
        )
        saveFirewallRules(context, defaults)
        return defaults
    }
    return runCatching {
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LocalFirewallRule(
                id = o.optString("id"),
                target = o.optString("target"),
                action = o.optString("action", "BLOQUEAR"),
                enabled = o.optBoolean("enabled", true)
            )
        }
    }.getOrDefault(emptyList())
}

private fun saveFirewallRules(context: Context, list: List<LocalFirewallRule>) {
    runCatching {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("target", r.target)
                put("action", r.action)
                put("enabled", r.enabled)
            })
        }
        File(context.filesDir, "firewall_rules.json").writeText(arr.toString(2))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SecurityRootScreen(
    settings: InfinitySettings,
    onUpdateNetworkAndShield: (apn: String?, vpn: String?, dns: String?, shieldKey: String?, shieldValue: Boolean?) -> Unit = { _, _, _, _, _ -> },
    onBack: () -> Unit,
    onOpenTerminal: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Escudos Activos",
        "Cortafuegos & Allowlist",
        "Auditoría VPN/DNS",
        "Notas & Menús Secretos"
    )

    var auditChecks by remember { mutableStateOf(runPackageSecurityAudit(context)) }
    var lastAuditTime by remember { mutableStateOf(SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())) }
    var auditFilterOnlyWarnings by remember { mutableStateOf(false) }

    val firewallRules = remember {
        mutableStateListOf<LocalFirewallRule>().apply { addAll(loadFirewallRules(context)) }
    }
    var newRuleTarget by remember { mutableStateOf("") }
    var newRuleAction by remember { mutableStateOf("BLOQUEAR") }

    val credentials = remember {
        mutableStateListOf<VaultCredential>().apply { addAll(loadLocalSecurityNotes(context)) }
    }
    var showAddDialog by remember { mutableStateOf(false) }

    val secretCodes = remember {
        listOf(
            SecretCodeEntry("Universal", "*#06#", "Consultar IMEI / SN", "Muestra el identificador único del hardware y número de serie"),
            SecretCodeEntry("Universal", "*#*#4636#*#*", "Información de Pruebas", "Menú de pruebas de telefonía, estadísticas de uso e información Wi-Fi"),
            SecretCodeEntry("Samsung", "*#0*#", "Menú de Servicio de Hardware", "Test completo de sensores, pantalla OLED, vibración y digitalizador"),
            SecretCodeEntry("Samsung", "*#0808#", "Ajustes de USB", "Configuración de modo MTP, RNDIS, ACM y puertos DM"),
            SecretCodeEntry("Xiaomi", "*#*#6484#*#*", "Menú CIT (Hardware Test)", "Testeo integral de componentes de hardware MIUI / HyperOS"),
            SecretCodeEntry("MediaTek", "*#*#3646633#*#*", "Engineer Mode MTK", "Calibración de bandas de radiofrecuencia, audio y telemetría SoC"),
            SecretCodeEntry("Qualcomm", "*#*#717717#*#*", "Modo Diagnóstico Qualcomm", "Habilita puerto DIAG para análisis de baseband y calibración QCN"),
            SecretCodeEntry("Motorola", "*#*#2486#*#*", "Modo CQA Motorola", "Menú de aseguramiento de calidad de hardware Motorola"),
            SecretCodeEntry("Google Pixel", "*#*#3424#*#*", "Diagnóstico de Dispositivo", "Pruebas de conectividad y sensores nativos de Google Pixel")
        )
    }

    Scaffold(
        containerColor = InfinityVoidBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Seguridad & Blindaje", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                        Text("Escudo de Red · Auditoría Real · Notas · Dev", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("security_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = InfinityGold)
                    }
                },
                actions = {
                    Surface(
                        color = InfinityOnlineGreen.copy(alpha = 0.16f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, InfinityOnlineGreen)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(InfinityOnlineGreen))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Activo", style = MaterialTheme.typography.labelSmall, color = InfinityOnlineGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(onClick = onOpenTerminal, modifier = Modifier.testTag("security_terminal_button")) {
                        Icon(Icons.Rounded.Terminal, contentDescription = "Terminal", tint = InfinityGold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = InfinitySurfaceDark)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tabs.size) { index ->
                        val selected = selectedTab == index
                        Surface(
                            color = if (selected) InfinityGold else InfinitySurfaceElevated,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, if (selected) InfinityGold else InfinityBorderSubtle),
                            modifier = Modifier.clickable { selectedTab = index }.testTag("security_tab_$index")
                        ) {
                            Text(
                                text = tabs[index],
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) InfinityOnGold else InfinityTextPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceCard,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Protocolos de Comunicación Segura", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text("Alcance honesto: configura políticas internas de Infinity (Navegador, Terminal y Observador OS). Un bloqueo VPN global requiere VpnService del sistema.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)

                                HorizontalDivider(color = InfinityBorderSubtle)

                                Text("DNS Cifrado (DoT / DoH)", style = MaterialTheme.typography.labelLarge, color = InfinityTextPrimary, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("dns.google", "cloudflare-dns.com", "dns.quad9.net").forEach { dns ->
                                        FilterChip(
                                            selected = settings.privateDnsMode.contains(dns),
                                            onClick = { onUpdateNetworkAndShield(null, null, "DoT ($dns)", null, null) },
                                            label = { Text(dns, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                Text("Protocolo VPN / Túnel", style = MaterialTheme.typography.labelLarge, color = InfinityTextPrimary, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("WireGuard", "IKEv2 / IPsec", "OpenVPN Local").forEach { vpn ->
                                        FilterChip(
                                            selected = settings.vpnProtocol.contains(vpn),
                                            onClick = { onUpdateNetworkAndShield(null, vpn, null, null, null) },
                                            label = { Text(vpn, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                HorizontalDivider(color = InfinityBorderSubtle)
                                Text("Interruptores de Protección Activa", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)

                                ShieldToggleRow("Anti-Tracking Bluetooth BLE", "Filtro de contexto para balizas de proximidad", settings.shieldBleAntiTrack) {
                                    onUpdateNetworkAndShield(null, null, null, "ble", it)
                                }
                                ShieldToggleRow("Anti-Skimming NFC Guard", "Monitorea estado de lector NFC en perfiles activos", settings.shieldNfcAntiSkim) {
                                    onUpdateNetworkAndShield(null, null, null, "nfc", it)
                                }
                                ShieldToggleRow("Protección Wi-Fi Anti-ARP Spoofing", "Verifica pasarela de enlace en redes Wi-Fi", settings.shieldWifiArp) {
                                    onUpdateNetworkAndShield(null, null, null, "wifi", it)
                                }
                                ShieldToggleRow("Aislamiento Baseband Móvil", "Preferencia de bloqueo en conexiones no validadas", settings.shieldBaseband) {
                                    onUpdateNetworkAndShield(null, null, null, "baseband", it)
                                }
                                ShieldToggleRow("ADB Authorization Shield", "Bandera de vigilancia para sesiones ADB activas", settings.shieldAdbGuard) {
                                    onUpdateNetworkAndShield(null, null, null, "adb", it)
                                }
                                ShieldToggleRow("Protección Anti-BadUSB", "Alerta ante periféricos HID no reconocidos por OTG", settings.shieldAntiBadUsb) {
                                    onUpdateNetworkAndShield(null, null, null, "badusb", it)
                                }
                                ShieldToggleRow("Filtro Anti-Fuga WebRTC", "Activa reglas anti-WebRTC en el Navegador integrado", settings.shieldWebRtcLeak) {
                                    onUpdateNetworkAndShield(null, null, null, "webrtc", it)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceCard,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Cortafuegos Local & Allowlist (App-Scope)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text("Reglas persistidas en filesDir/firewall_rules.json aplicadas al Navegador y conectores de Infinity.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = newRuleTarget,
                                        onValueChange = { newRuleTarget = it },
                                        label = { Text("Dominio o paquete") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = newRuleAction == "BLOQUEAR",
                                        onClick = { newRuleAction = if (newRuleAction == "BLOQUEAR") "PERMITIR" else "BLOQUEAR" },
                                        label = { Text(newRuleAction, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            if (newRuleTarget.isNotBlank()) {
                                                firewallRules.add(0, LocalFirewallRule(System.currentTimeMillis().toString(), newRuleTarget.trim(), newRuleAction, true))
                                                saveFirewallRules(context, firewallRules)
                                                newRuleTarget = ""
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                        modifier = Modifier.weight(1f).testTag("security_add_firewall_rule_button")
                                    ) {
                                        Text("Agregar Regla")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            saveFirewallRules(context, firewallRules)
                                            scope.launch { snackbarHostState.showSnackbar("Reglas exportadas a firewall_rules.json") }
                                        },
                                        border = BorderStroke(1.dp, InfinityGold),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Guardar JSON", color = InfinityGold)
                                    }
                                }
                                HorizontalDivider(color = InfinityBorderSubtle)
                                firewallRules.forEach { rule ->
                                    Surface(color = InfinitySurfaceElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, InfinityBorderSubtle)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(rule.target, style = MaterialTheme.typography.bodyMedium, color = InfinityTextPrimary, fontWeight = FontWeight.Bold)
                                                Text(rule.action, style = MaterialTheme.typography.labelSmall, color = if (rule.action == "BLOQUEAR") InfinityErrorRed else InfinityOnlineGreen)
                                            }
                                            Switch(
                                                checked = rule.enabled,
                                                onCheckedChange = { enabled ->
                                                    val idx = firewallRules.indexOfFirst { it.id == rule.id }
                                                    if (idx >= 0) {
                                                        firewallRules[idx] = rule.copy(enabled = enabled)
                                                        saveFirewallRules(context, firewallRules)
                                                    }
                                                }
                                            )
                                            IconButton(onClick = {
                                                firewallRules.removeAll { it.id == rule.id }
                                                saveFirewallRules(context, firewallRules)
                                            }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar regla", tint = InfinityErrorRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceCard,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderSubtle)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Auditoría VPN/DNS, Permisos & Amenazas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                        Text("Última inspección real: $lastAuditTime", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                    }
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val fresh = withContext(Dispatchers.IO) { runPackageSecurityAudit(context) }
                                                auditChecks = fresh
                                                lastAuditTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                                                snackbarHostState.showSnackbar("Auditoría real completada (${fresh.size} revisiones)")
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                        modifier = Modifier.testTag("security_audit_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Auditar")
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = !auditFilterOnlyWarnings, onClick = { auditFilterOnlyWarnings = false }, label = { Text("Todas (${auditChecks.size})") })
                                    FilterChip(selected = auditFilterOnlyWarnings, onClick = { auditFilterOnlyWarnings = true }, label = { Text("Alertas (${auditChecks.count { !it.isOk }})") })
                                }

                                HorizontalDivider(color = InfinityBorderSubtle)

                                auditChecks.filter { !auditFilterOnlyWarnings || !it.isOk }.forEach { check ->
                                    AuditCheckRow(check.title, check.detail, check.isOk)
                                }
                            }
                        }
                    }
                }
                3 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceCard,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Notas Locales (Sin Bloqueo AES-256)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                        Text("${credentials.size} registros guardados en almacenamiento interno", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                    }
                                    Button(
                                        onClick = { showAddDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                        modifier = Modifier.testTag("security_add_note_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Nuevo")
                                    }
                                }

                                HorizontalDivider(color = InfinityBorderSubtle)

                                if (credentials.isEmpty()) {
                                    Text(
                                        "Sin notas registradas todavía. Agrega folios, endpoints o referencias de trabajo usando el botón 'Nuevo' (sin bloqueo ni cifrado AES-256).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InfinityTextSecondary
                                    )
                                } else {
                                    credentials.forEach { cred ->
                                        var revealed by remember { mutableStateOf(false) }
                                        Surface(
                                            color = InfinitySurfaceElevated,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, InfinityBorderSubtle)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth().padding(12.dp)
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(cred.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Surface(color = InfinityGold.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                                            Text(cred.category, style = MaterialTheme.typography.labelSmall, color = InfinityGold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    if (cred.username.isNotBlank()) {
                                                        Text(cred.username, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = if (revealed) cred.secret else "••••••••••••",
                                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                                        color = if (revealed) InfinityOnlineGreen else InfinityTextSecondary
                                                    )
                                                }
                                                Row {
                                                    IconButton(onClick = { revealed = !revealed }) {
                                                        Icon(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Mostrar", tint = InfinityGold)
                                                    }
                                                    IconButton(onClick = {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                        cm.setPrimaryClip(ClipData.newPlainText("Nota", cred.secret))
                                                        scope.launch { snackbarHostState.showSnackbar("Copiado al portapapeles") }
                                                    }) {
                                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar", tint = InfinityTextSecondary)
                                                    }
                                                    IconButton(onClick = {
                                                        credentials.removeAll { it.id == cred.id }
                                                        saveLocalSecurityNotes(context, credentials)
                                                    }) {
                                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = InfinityErrorRed)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Surface(
                            color = InfinitySurfaceCard,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Opciones de Desarrollador y Menús Secretos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text("Acceso instantáneo a la configuración avanzada del sistema Android y códigos de diagnóstico OEM.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)

                                Button(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                                        }.onFailure {
                                            runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Code, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Abrir Opciones de Desarrollador en Ajustes", fontWeight = FontWeight.Bold)
                                }

                                HorizontalDivider(color = InfinityBorderSubtle)

                                secretCodes.forEach { entry ->
                                    Surface(
                                        color = InfinitySurfaceElevated,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, InfinityBorderSubtle),
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Código Secreto", entry.code))
                                            scope.launch { snackbarHostState.showSnackbar("Código ${entry.code} copiado") }
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Surface(color = InfinityGold.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                                        Text(entry.brand, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = InfinityGold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(entry.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                                                }
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(entry.description, style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(entry.code, style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily), color = InfinityOnlineGreen, fontWeight = FontWeight.Bold)
                                            }
                                            IconButton(onClick = {
                                                runCatching {
                                                    val dialUri = Uri.parse("tel:${Uri.encode(entry.code)}")
                                                    context.startActivity(Intent(Intent.ACTION_DIAL, dialUri))
                                                }
                                            }) {
                                                Icon(Icons.Rounded.Phone, contentDescription = "Marcar", tint = InfinityGold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var newTitle by remember { mutableStateOf("") }
        var newUsername by remember { mutableStateOf("") }
        var newSecret by remember { mutableStateOf("") }
        var newCategory by remember { mutableStateOf("Nota") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = InfinitySurfaceElevated,
            title = { Text("Agregar Nota Local", color = InfinityGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, label = { Text("Título") }, singleLine = true)
                    OutlinedTextField(value = newUsername, onValueChange = { newUsername = it }, label = { Text("Referencia / Usuario") }, singleLine = true)
                    OutlinedTextField(value = newSecret, onValueChange = { newSecret = it }, label = { Text("Contenido") }, singleLine = true)
                    OutlinedTextField(value = newCategory, onValueChange = { newCategory = it }, label = { Text("Categoría") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTitle.isNotBlank() && newSecret.isNotBlank()) {
                            credentials.add(VaultCredential(System.currentTimeMillis().toString(), newTitle.trim(), newUsername.trim(), newSecret.trim(), newCategory.trim().ifBlank { "Nota" }))
                            saveLocalSecurityNotes(context, credentials)
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold)
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancelar", color = InfinityTextSecondary) }
            }
        )
    }
}

@Composable
private fun ShieldToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = InfinityOnGold, checkedTrackColor = InfinityGold)
        )
    }
}

@Composable
private fun AuditCheckRow(title: String, detail: String, isOk: Boolean) {
    Surface(
        color = InfinitySurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, InfinityBorderSubtle),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = if (isOk) InfinityOnlineGreen else InfinityWarningAmber,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                    Text(detail, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                }
            }
            Text(if (isOk) "Óptimo" else "Revisar", style = MaterialTheme.typography.labelSmall, color = if (isOk) InfinityOnlineGreen else InfinityWarningAmber)
        }
    }
}
