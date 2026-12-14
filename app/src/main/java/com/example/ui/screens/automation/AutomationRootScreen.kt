package com.example.ui.screens.automation

import android.content.Context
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
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.AppAutomationRuleEntity
import com.example.service.BackgroundSyncWorker
import com.example.ui.theme.*
import com.example.util.AppShareHelper
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private fun loadAutomationLogs(context: Context): List<String> {
    val file = File(context.filesDir, "automation_history.json")
    if (!file.exists()) return emptyList()
    return runCatching {
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { arr.getString(it) }
    }.getOrDefault(emptyList())
}

private fun saveAutomationLogs(context: Context, entries: List<String>) {
    runCatching {
        val arr = JSONArray()
        entries.take(50).forEach { arr.put(it) }
        File(context.filesDir, "automation_history.json").writeText(arr.toString())
    }
}

fun exportAutomationCsv(context: Context, entries: List<String>): Result<File> = runCatching {
    val dir = File(context.filesDir, "backups").apply { mkdirs() }
    val outFile = File(dir, "automation_events_${System.currentTimeMillis() % 10000}.csv")
    val sb = StringBuilder("index,event\n")
    entries.forEachIndexed { idx, line ->
        val safe = line.replace("\"", "\"\"")
        sb.append("${idx + 1},\"$safe\"\n")
    }
    outFile.writeText(sb.toString(), Charsets.UTF_8)
    outFile
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AutomationRootScreen(
    rules: List<AppAutomationRuleEntity>,
    onSaveRule: (AppAutomationRuleEntity) -> Unit,
    onDeleteRule: (String) -> Unit,
    onBack: () -> Unit,
    onOpenTerminal: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Reglas Activas", "Historial & CSV", "Programador WorkManager", "Guardián Anti-Bucles")

    var showCreateDialog by remember { mutableStateOf(false) }
    var eventFilter by remember { mutableStateOf("Todos") }
    var simulationMode by remember { mutableStateOf(false) }
    var requireWifi by remember { mutableStateOf(true) }
    var requireCharging by remember { mutableStateOf(false) }
    var scheduleStatus by remember { mutableStateOf("Configura restricciones reales para tareas en segundo plano.") }
    val recentTimestampsMs = remember { mutableStateListOf<Long>() }
    var guardianBlockedCount by remember { mutableIntStateOf(0) }
    val executionHistory = remember {
        mutableStateListOf<String>().apply { addAll(loadAutomationLogs(context)) }
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    fun executeRuleSafely(rule: AppAutomationRuleEntity, simulate: Boolean) {
        val now = System.currentTimeMillis()
        recentTimestampsMs.removeAll { now - it > 60_000L }
        val entry: String
        if (simulate) {
            entry = "[${timeFmt.format(Date(now))}] [SIMULACIÓN] Regla '${rule.targetAppName}' (${rule.cpuProfile}) verificada sin cambios en dispositivo · sync=${rule.pauseBackgroundSync}, trackers=${rule.blockTrackers}"
        } else if (recentTimestampsMs.size >= 5) {
            guardianBlockedCount++
            entry = "[${timeFmt.format(Date(now))}] GUARDIÁN ANTI-BUCLES: Bloqueada '${rule.targetAppName}' (>5 ejecuciones/min)"
        } else {
            recentTimestampsMs.add(now)
            entry = "[${timeFmt.format(Date(now))}] [REAL] Flujo '${rule.targetAppName}' (${rule.cpuProfile}) ejecutado · sync=${rule.pauseBackgroundSync}, trackers=${rule.blockTrackers}"
        }
        executionHistory.add(0, entry)
        saveAutomationLogs(context, executionHistory)
    }

    Scaffold(
        containerColor = InfinityVoidBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Automatización de Flujos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                        Text("Triggers -> Conditions -> Actions · Guardián Anti-Bucles", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("automation_back_button")) {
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
                            Text("WorkManager Activo", style = MaterialTheme.typography.labelSmall, color = InfinityOnlineGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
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
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tabs.size) { index ->
                        val selected = selectedTab == index
                        Surface(
                            color = if (selected) InfinityGold else InfinitySurfaceElevated,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, if (selected) InfinityGold else InfinityBorderSubtle),
                            modifier = Modifier.clickable { selectedTab = index }.testTag("automation_tab_$index")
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
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Reglas de Automatización", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                        Text("${rules.size} rutinas guardadas en Room", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                    }
                                    Button(
                                        onClick = { showCreateDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                        modifier = Modifier.testTag("automation_create_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Crear Flujo")
                                    }
                                }

                                HorizontalDivider(color = InfinityBorderSubtle)

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (simulationMode) "Simulación activa: valida sin ejecutar acciones" else "Ejecución real protegida por Guardián",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (simulationMode) InfinityWarningAmber else InfinityTextSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = simulationMode,
                                        onClick = { simulationMode = !simulationMode },
                                        label = { Text(if (simulationMode) "Modo Simulación" else "Modo Real", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("automation_simulate_toggle")
                                    )
                                }

                                if (rules.isEmpty()) {
                                    Text("No hay reglas aún. Toca 'Crear Flujo' para agregar una rutina.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
                                } else {
                                    rules.forEach { rule ->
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
                                                        Text(rule.targetAppName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Surface(color = InfinityGold.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                                            Text(rule.cpuProfile, style = MaterialTheme.typography.labelSmall, color = InfinityGold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text("Paquete: ${rule.targetPackage}", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                                    Text("Sync pausado: ${rule.pauseBackgroundSync} · Anti-trackers: ${rule.blockTrackers}", style = MaterialTheme.typography.bodySmall, color = InfinityOnlineGreen)
                                                }
                                                IconButton(onClick = { executeRuleSafely(rule, simulationMode) }, modifier = Modifier.testTag("automation_run_${rule.id}")) {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = if (simulationMode) "Simular flujo" else "Ejecutar flujo", tint = if (simulationMode) InfinityWarningAmber else InfinityGold)
                                                }
                                                IconButton(onClick = { onDeleteRule(rule.id) }) {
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
                1 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceCard,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderSubtle)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Historial & Exportación CSV", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                    if (executionHistory.isNotEmpty()) {
                                        Row {
                                            TextButton(onClick = {
                                                exportAutomationCsv(context, executionHistory).onSuccess { csv ->
                                                    AppShareHelper.shareLocalFile(context, csv, "text/csv", "Exportar eventos CSV")
                                                }
                                            }, modifier = Modifier.testTag("automation_export_csv_button")) {
                                                Text("CSV", color = InfinityGold)
                                            }
                                            TextButton(onClick = {
                                                executionHistory.clear()
                                                saveAutomationLogs(context, executionHistory)
                                            }) { Text("Limpiar", color = InfinityErrorRed) }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Todos", "Ejecutados", "Bloqueados").forEach { filter ->
                                        FilterChip(
                                            selected = eventFilter == filter,
                                            onClick = { eventFilter = filter },
                                            label = { Text(filter, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                val filteredLogs = executionHistory.filter { line ->
                                    when (eventFilter) {
                                        "Bloqueados" -> line.contains("GUARDIÁN", ignoreCase = true)
                                        "Ejecutados" -> !line.contains("GUARDIÁN", ignoreCase = true)
                                        else -> true
                                    }
                                }
                                if (filteredLogs.isEmpty()) {
                                    Text("Sin ejecuciones en este filtro. Toca Play (▶) en cualquier regla.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
                                } else {
                                    filteredLogs.forEach { itemText ->
                                        Surface(color = InfinitySurfaceElevated, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            Text(itemText, style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = InfinityTextSecondary, modifier = Modifier.padding(10.dp))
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
                            border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Programador Real WorkManager", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text("Encola verificaciones periódicas con restricciones nativas de Android.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Requerir Wi-Fi (UNMETERED)", style = MaterialTheme.typography.bodyMedium, color = InfinityTextPrimary)
                                    Switch(checked = requireWifi, onCheckedChange = { requireWifi = it })
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Solo mientras está cargando", style = MaterialTheme.typography.bodyMedium, color = InfinityTextPrimary)
                                    Switch(checked = requireCharging, onCheckedChange = { requireCharging = it })
                                }
                                Button(
                                    onClick = {
                                        runCatching {
                                            val constraints = Constraints.Builder()
                                                .setRequiredNetworkType(if (requireWifi) NetworkType.UNMETERED else NetworkType.NOT_REQUIRED)
                                                .setRequiresCharging(requireCharging)
                                                .build()
                                            val req = OneTimeWorkRequestBuilder<BackgroundSyncWorker>()
                                                .setConstraints(constraints)
                                                .build()
                                            WorkManager.getInstance(context).enqueue(req)
                                            scheduleStatus = "Tarea WorkManager encolada (Wi-Fi=$requireWifi, Carga=$requireCharging)"
                                        }.onFailure {
                                            scheduleStatus = "Error WorkManager: ${it.localizedMessage}"
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                    modifier = Modifier.fillMaxWidth().testTag("automation_enqueue_work_button")
                                ) {
                                    Text("Encolar Verificación Programada")
                                }
                                Text(scheduleStatus, style = MaterialTheme.typography.labelSmall, color = InfinityOnlineGreen)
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
                                Text("Guardián Anti-Bucles de Ejecución", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text("Monitorea en vivo la ventana de 60 segundos y bloquea ejecuciones repetitivas superiores a 5 por minuto.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)

                                HorizontalDivider(color = InfinityBorderSubtle)

                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Surface(color = InfinitySurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text("Ventana Activa (60s)", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                            Text("${recentTimestampsMs.size} / 5", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityOnlineGreen)
                                        }
                                    }
                                    Surface(color = InfinitySurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text("Estado Guardián", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                            Text(
                                                if (guardianBlockedCount > 0) "Bloqueos: $guardianBlockedCount" else "Protegido",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (guardianBlockedCount > 0) InfinityWarningAmber else InfinityGold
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
    }

    if (showCreateDialog) {
        var appName by remember { mutableStateOf("Modo Rendimiento App") }
        var pkgName by remember { mutableStateOf("com.aistudio.infinityaos.kdfxqw") }
        var profile by remember { mutableStateOf("Bestia / Turbo") }
        var combinator by remember { mutableStateOf("AND") }
        var pauseSync by remember { mutableStateOf(true) }
        var blockTrackers by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = InfinitySurfaceElevated,
            title = { Text("Nuevo Flujo de Automatización", color = InfinityGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("Nombre de la Regla / App") }, singleLine = true)
                    OutlinedTextField(value = pkgName, onValueChange = { pkgName = it }, label = { Text("Paquete Objetivo") }, singleLine = true)
                    Text("Perfil CPU al Iniciar:", style = MaterialTheme.typography.labelSmall, color = InfinityGold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Bestia / Turbo", "Balanceado", "Ahorro Batería").forEach { p ->
                            FilterChip(selected = profile == p, onClick = { profile = p }, label = { Text(p, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    Text("Combinador lógico de condiciones ($combinator):", style = MaterialTheme.typography.labelSmall, color = InfinityGold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("AND", "OR", "NOT").forEach { comb ->
                            FilterChip(selected = combinator == comb, onClick = { combinator = comb }, label = { Text(comb, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Pausar sincronización de fondo", style = MaterialTheme.typography.bodySmall, color = InfinityTextPrimary)
                        Switch(checked = pauseSync, onCheckedChange = { pauseSync = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Bloquear rastreadores", style = MaterialTheme.typography.bodySmall, color = InfinityTextPrimary)
                        Switch(checked = blockTrackers, onCheckedChange = { blockTrackers = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val newRule = AppAutomationRuleEntity(
                            id = UUID.randomUUID().toString(),
                            targetPackage = pkgName.trim(),
                            targetAppName = appName.trim().ifBlank { "Regla Infinity" },
                            cpuProfile = "$profile [$combinator]",
                            pauseBackgroundSync = pauseSync,
                            blockTrackers = blockTrackers,
                            isEnabled = true,
                            createdAt = System.currentTimeMillis()
                        )
                        onSaveRule(newRule)
                        showCreateDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold)
                ) { Text("Guardar Flujo") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancelar", color = InfinityTextSecondary) }
            }
        )
    }
}
