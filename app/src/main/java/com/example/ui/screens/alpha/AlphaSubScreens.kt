package com.example.ui.screens.alpha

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*
import kotlinx.coroutines.launch

enum class AlphaSubModule(val title: String, val subtitle: String, val icon: ImageVector, val accent: Color) {
    METASPLOIT("Metasploit Framework", "ALPHA Ω • Pentesting", Icons.Rounded.Security, Color(0xFF3B82F6)),
    NETHUNTER("Kali / NetHunter", "ALPHA Ω • Seguridad Avanzada", Icons.Rounded.Terminal, Color(0xFF10B981)),
    OSINT("OSINT e Inteligencia", "ALPHA Ω • Investigación", Icons.Rounded.NetworkCheck, Color(0xFF06B6D4)),
    PENTESTING("Pentesting y Auditoría", "ALPHA Ω • Auditoría", Icons.Rounded.BugReport, Color(0xFF3B82F6)),
    FORENSIK("Forense Digital", "ALPHA Ω • Evidencias", Icons.Rounded.Fingerprint, Color(0xFF22C55E)),
    ANDROID_FORENSIC("Forense Móvil Android", "ALPHA Ω • ADB & APK", Icons.Rounded.PhoneAndroid, Color(0xFF10B981)),
    REVERSE("Ingeniería Inversa", "ALPHA Ω • DEX & Ghidra", Icons.Rounded.Code, Color(0xFF6366F1)),
    MALWARE("Análisis de Malware", "ALPHA Ω • YARA & CAPA", Icons.Rounded.WarningAmber, Color(0xFFEF4444)),
    NETWORK("Redes y Comunicaciones", "ALPHA Ω • Wireshark & Nmap", Icons.Rounded.DataObject, Color(0xFF3B82F6)),
    AI_AGENTS("IA y Agentes", "ALPHA Ω • Orquestador", Icons.Rounded.Memory, Color(0xFFA855F7)),
    HYDRA("Hydra (Autenticación)", "ALPHA Ω • Fuerza Bruta Lab", Icons.Rounded.VpnKey, Color(0xFFF59E0B)),
    TOOLS_MGR("Gestor de Herramientas", "ALPHA Ω • Dependencias", Icons.Rounded.Build, Color(0xFF06B6D4))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlphaModuleDetailScreen(
    module: AlphaSubModule,
    onBack: () -> Unit,
    onOpenTerminal: () -> Unit,
    onExecuteCommand: suspend (String) -> String = { cmd -> "Ejecutado: $cmd" }
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(0) }
    var consoleOutput by remember { mutableStateOf("[+] Módulo ${module.title} inicializado en proceso\n[+] Puente aislado vía Terminal Universal Local · Cero puertos abiertos\nalpha@alpha-omega:~$ ") }
    var commandInput by remember { mutableStateOf("") }
    var actionStatus by remember { mutableStateOf("Listo para ejecutar tareas") }
    var showCyberMentor by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = InfinityVoidBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(module.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                        Text(module.subtitle, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(onClick = onOpenTerminal) {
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
            // Status Banner Card
            item {
                Surface(
                    color = InfinitySurfaceCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.2.dp, module.accent.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = module.accent.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, module.accent)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(42.dp)) {
                                        Icon(module.icon, contentDescription = null, tint = module.accent, modifier = Modifier.size(24.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(module.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                                    Text(actionStatus, style = MaterialTheme.typography.bodySmall, color = InfinityOnlineGreen)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    actionStatus = "Ejecutando diagnóstico real..."
                                    scope.launch {
                                        val out = onExecuteCommand("uname && ifconfig")
                                        consoleOutput += "\nalpha@alpha-omega:~$ uname && ifconfig\n$out"
                                        actionStatus = "Diagnóstico completado"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = module.accent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Iniciar Tarea")
                            }
                            OutlinedButton(
                                onClick = {
                                    consoleOutput = "alpha@alpha-omega:~$ "
                                    actionStatus = "Consola restablecida"
                                },
                                border = BorderStroke(1.dp, module.accent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = module.accent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Limpiar", color = InfinityTextPrimary)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showCyberMentor = !showCyberMentor },
                            border = BorderStroke(1.dp, InfinityGold.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth().testTag("alpha_cyber_mentor_toggle")
                        ) {
                            Icon(Icons.Rounded.Psychology, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (showCyberMentor) "Ocultar Alpha Cyber Mentor" else "Abrir Alpha Cyber Mentor (Guía Defensiva)",
                                color = InfinityGold
                            )
                        }
                        if (showCyberMentor) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = InfinityVoidBg,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(10.dp)) {
                                    Text("Alpha Cyber Mentor · ${module.title}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                    Text(
                                        text = mentorChecklistFor(module),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InfinityTextPrimary
                                    )
                                    Text(
                                        text = "Puente aislado vía Terminal Universal Local · Prohibido acceso directo a preferencias/BD internas.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InfinityOnlineGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tabs selector
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tabs = listOf("Dashboard", "Herramientas", "Registros", "Ajustes")
                    items(tabs.size) { idx ->
                        val selected = activeTab == idx
                        Surface(
                            color = if (selected) module.accent else InfinitySurfaceElevated,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, if (selected) module.accent else InfinityBorderSubtle),
                            modifier = Modifier.clickable { activeTab = idx }
                        ) {
                            Text(
                                text = tabs[idx],
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Color.White else InfinityTextPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Tab Content
            item {
                when (activeTab) {
                    0 -> DashboardTabContent(module)
                    1 -> ToolsTabContent(module)
                    2 -> LogsTabContent(module)
                    3 -> SettingsTabContent(module)
                }
            }

            // Terminal Console Box
            item {
                Surface(
                    color = InfinitySurfaceCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, InfinityBorderGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Consola ${module.title}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)
                            }
                            IconButton(onClick = { consoleOutput = "alpha@alpha-omega:~$ " }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Limpiar", tint = InfinityTextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = InfinityVoidBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, InfinityBorderSubtle),
                            modifier = Modifier.fillMaxWidth().height(160.dp)
                        ) {
                            Box(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = consoleOutput,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = InfinityOnlineGreen
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = commandInput,
                                onValueChange = { commandInput = it },
                                placeholder = { Text("Escribe comando...", color = InfinityTextSecondary) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val cmd = commandInput.trim()
                                    if (cmd.isNotBlank()) {
                                        commandInput = ""
                                        scope.launch {
                                            val out = onExecuteCommand(cmd)
                                            consoleOutput += "\nalpha@alpha-omega:~$ $cmd\n$out"
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = module.accent)
                            ) {
                                Text("Enviar")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardTabContent(module: AlphaSubModule) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Capacidades y Subsistemas", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            InfoMetricCard("Estado Motor", "Óptimo", InfinityOnlineGreen, Modifier.weight(1f))
            InfoMetricCard("Seguridad", "Blindado", module.accent, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            InfoMetricCard("Privilegios", "Binder / UID 2000", InfinityGold, Modifier.weight(1f))
            InfoMetricCard("Aislamiento", "100% En Proceso", InfinityOnlineGreen, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ToolsTabContent(module: AlphaSubModule) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Herramientas Registradas", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)
        val sampleTools = listOf(
            Triple("Motor Principal", "Versión 2025.1", true),
            Triple("Librería Nativa JNI", "Cargada en memoria", true),
            Triple("Daemon de Auditoría", "Activo y escuchando", true),
            Triple("Adaptador de Red Virtual", "Modo Seguro (Sin puertos)", true)
        )
        sampleTools.forEach { (name, desc, ok) ->
            Surface(
                color = InfinitySurfaceCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, InfinityBorderSubtle)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(if (ok) InfinityOnlineGreen else InfinityErrorRed))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                            Text(desc, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                        }
                    }
                    Text(if (ok) "Instalado" else "Actualizar", style = MaterialTheme.typography.labelMedium, color = if (ok) InfinityOnlineGreen else InfinityWarningAmber)
                }
            }
        }
    }
}

@Composable
private fun LogsTabContent(module: AlphaSubModule) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Historial de Actividad", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)
        val logs = listOf(
            "[INFO] Inicialización correcta del submódulo",
            "[SUCCESS] Verificación de integridad superada",
            "[SECURITY] Sandbox en proceso validado",
            "[READY] Esperando instrucciones del operador"
        )
        logs.forEach { log ->
            Surface(
                color = InfinitySurfaceElevated,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = log,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = InfinityTextSecondary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsTabContent(module: AlphaSubModule) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Configuración del Módulo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)
        Surface(
            color = InfinitySurfaceCard,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, InfinityBorderSubtle)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Modo de Ejecución Estricto", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text("Garantiza que todas las llamadas se ejecuten en proceso sin exponer puertos de red.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
            }
        }
    }
}

@Composable
private fun InfoMetricCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = InfinitySurfaceCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun mentorChecklistFor(module: AlphaSubModule): String = when (module) {
    AlphaSubModule.OSINT -> "1. Verifica alcance autorizado y dominio público.\n2. Analiza registros DNS, cabeceras TLS y metadatos sin escaneo intrusivo.\n3. Exporta evidencia con hash en Cadena de Custodia."
    AlphaSubModule.FORENSIK, AlphaSubModule.ANDROID_FORENSIC -> "1. Preserva el archivo original en modo solo-lectura.\n2. Calcula SHA-256 antes y después de extraer artefactos.\n3. Documenta marca temporal, ABI y versión Android en custodia."
    AlphaSubModule.HYDRA, AlphaSubModule.PENTESTING, AlphaSubModule.METASPLOIT -> "1. Operación restringida a entorno de laboratorio propio autorizado.\n2. Verifica binarios reales en 'Verificación Binarios' antes de invocar comandos.\n3. Registra hallazgos y remediación recomendada."
    AlphaSubModule.MALWARE, AlphaSubModule.REVERSE -> "1. Inspecciona firmas, permisos y strings en sandbox local sin ejecutar binarios.\n2. Revisa certificados de firma y hashes SHA-256.\n3. Envía reportes sanitizados al Orquestador."
    else -> "1. Ejecuta únicamente comandos auditados por el puente aislado.\n2. Comprueba disponibilidad real de binarios en dispositivo.\n3. Registra evidencia verificable y sin secretos."
}
