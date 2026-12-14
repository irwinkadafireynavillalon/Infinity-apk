package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.connections.UniversalConnectionRecord
import com.example.data.local.DeviceDiagnostics
import com.example.data.local.InfinitySettings
import com.example.data.local.ServerConnectorEntity
import com.example.data.local.StudioFileEntity
import com.example.data.rmee.RmeeSnapshot
import com.example.domain.model.MotorCentralCatalog
import com.example.ui.TerminalEntry
import com.example.ui.theme.InfinityBorderGold
import com.example.ui.theme.InfinityBorderSubtle
import com.example.ui.theme.InfinityGold
import com.example.ui.theme.InfinityOnGold
import com.example.ui.theme.InfinityOnlineGreen
import com.example.ui.theme.InfinitySurfaceCard
import com.example.ui.theme.InfinitySurfaceDark
import com.example.ui.theme.InfinitySurfaceElevated
import com.example.ui.theme.InfinityTextPrimary
import com.example.ui.theme.InfinityTextSecondary
import com.example.ui.theme.InfinityVoidBg
import com.example.ui.theme.MonoFontFamily

@Composable
private fun ModuleTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit
) {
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
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("module_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = InfinityGold
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = InfinityGold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = InfinityTextSecondary
                )
            }
        }
        HorizontalDivider(color = InfinityBorderSubtle)
    }
}

@Composable
fun ToolsWorkshopScreen(
    settings: InfinitySettings,
    diagnostics: DeviceDiagnostics?,
    onSelectLocalModel: (String) -> Unit,
    onImportGguf: (Uri) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportGguf(uri)
    }

    Scaffold(
        containerColor = InfinityVoidBg,
        topBar = {
            ModuleTopBar(
                title = "Tools (Taller) · Modelos & RAM",
                subtitle = "Un modelo GGUF cargado a la vez en filesDir",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            item {
                Surface(
                    color = InfinitySurfaceDark,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Memory, contentDescription = null, tint = InfinityGold)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Telemetría Real del Dispositivo", style = MaterialTheme.typography.titleMedium, color = InfinityGold)
                            }
                            IconButton(onClick = onRefreshDiagnostics) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar diagnóstico", tint = InfinityGold)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        if (diagnostics != null) {
                            Text(
                                text = "RAM disponible: ${diagnostics.availableRamMb} MB / ${diagnostics.totalRamMb} MB",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InfinityTextPrimary
                            )
                            Text(
                                text = "Almacenamiento libre: ${diagnostics.freeStorageMb} MB · Carpetas motor_central/: ${diagnostics.motorCentralDirsCount}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InfinityTextSecondary
                            )
                            Text(
                                text = "Archivos .gguf importados en filesDir: ${diagnostics.installedGgufFiles.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = InfinityOnlineGreen,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { modelPicker.launch(arrayOf("*/*")) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = InfinityGold,
                                contentColor = InfinityOnGold
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tools_import_gguf_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Importar archivo .gguf a filesDir", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Catálogo de modelos fundacionales (.gguf)",
                    style = MaterialTheme.typography.titleMedium,
                    color = InfinityTextPrimary
                )
            }

            items(MotorCentralCatalog.ggufModels, key = { it.fileName }) { spec ->
                val isSelected = settings.activeLocalModel == spec.fileName
                val isInstalled = diagnostics?.installedGgufFiles?.any { it.equals(spec.fileName, ignoreCase = true) } == true
                val stateLabel = when {
                    isSelected && isInstalled -> "En RAM"
                    isInstalled -> "Instalado"
                    else -> "Especificado"
                }
                Surface(
                    color = if (isSelected) InfinitySurfaceCard else InfinitySurfaceDark,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (isSelected) InfinityGold else InfinityBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectLocalModel(spec.fileName) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = spec.fileName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InfinityGold,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    color = (if (isInstalled) InfinityOnlineGreen else InfinityGold).copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = stateLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isInstalled) InfinityOnlineGreen else InfinityGold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = spec.role,
                                style = MaterialTheme.typography.bodyMedium,
                                color = InfinityTextPrimary
                            )
                            Text(
                                text = "${spec.folderPath} · ~${spec.approxSizeMb} MB" +
                                    (spec.companionFile?.let { " + $it" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = InfinityTextSecondary
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Modelo activo",
                                tint = InfinityOnlineGreen
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LocalTerminalScreen(
    entries: List<TerminalEntry>,
    onRunCommand: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var commandInput by remember { mutableStateOf("") }

    Scaffold(
        containerColor = InfinityVoidBg,
        topBar = {
            ModuleTopBar(
                title = "Terminal local",
                subtitle = "Ejecutor seguro en proceso · Cero puertos ni localhost",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
                .padding(12.dp)
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                items(listOf("help", "status", "tree", "models", "ls", "clear")) { quick ->
                    Surface(
                        color = InfinitySurfaceElevated,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onRunCommand(quick) }
                    ) {
                        Text(
                            text = quick,
                            style = MaterialTheme.typography.labelSmall,
                            color = InfinityGold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Surface(
                color = InfinitySurfaceDark,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, InfinityBorderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        Column {
                            Text(
                                text = "$ ${entry.command}",
                                style = MaterialTheme.typography.labelSmall,
                                color = InfinityGold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = entry.output,
                                style = MaterialTheme.typography.labelSmall,
                                color = InfinityTextPrimary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    placeholder = { Text("Comando permitido (ej: help, tree, status)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = MonoFontFamily,
                        color = InfinityTextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terminal_command_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        onRunCommand(commandInput)
                        commandInput = ""
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = InfinityGold,
                        contentColor = InfinityOnGold
                    ),
                    modifier = Modifier.testTag("terminal_run_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Ejecutar")
                }
            }
        }
    }
}

@Composable
fun ServerConnectorsScreen(
    connectors: List<ServerConnectorEntity>,
    onToggleConnector: (ServerConnectorEntity) -> Unit,
    onUpdateConnector: (ServerConnectorEntity, String, String) -> Unit,
    onBack: () -> Unit,
    universalConnections: List<UniversalConnectionRecord> = emptyList(),
    rmeeSnapshot: RmeeSnapshot? = null,
    onToggleUniversalConnection: (String) -> Unit = {},
    onExportRayosX: () -> String = { "{}" }
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var editingConnector by remember { mutableStateOf<ServerConnectorEntity?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Perfiles de Conexión",
        "Sincronización & Despliegue",
        "Diagnóstico & Endpoint",
        "Secretos Enmascarados"
    )
    var diagnosticResult by remember { mutableStateOf("Toca 'Validar Endpoints' para inspeccionar rutas MCP registradas.") }
    var exportedRayosNotice by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = InfinityVoidBg,
        topBar = {
            ModuleTopBar(
                title = "MCP SKILLS · Conectores & Despliegue",
                subtitle = "Antes: Servidor · GitHub, Cloud, IA, Supabase, perfiles y secretos",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tabs.size) { index ->
                        val selected = selectedTab == index
                        Surface(
                            color = if (selected) InfinityGold else InfinitySurfaceElevated,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, if (selected) InfinityGold else InfinityBorderSubtle),
                            modifier = Modifier.clickable { selectedTab = index }.testTag("mcpskills_tab_$index")
                        ) {
                            Text(
                                text = tabs[index],
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) InfinityOnGold else InfinityTextPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    items(connectors, key = { it.id }) { connector ->
                        Surface(
                            color = InfinitySurfaceDark,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                1.dp,
                                if (connector.isEnabled) InfinityBorderGold.copy(alpha = 0.6f) else InfinityBorderSubtle
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { editingConnector = connector }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SettingsEthernet,
                                    contentDescription = null,
                                    tint = if (connector.isEnabled) InfinityGold else InfinityTextSecondary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${connector.name} · ${connector.category}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = InfinityTextPrimary
                                    )
                                    Text(
                                        text = connector.mcpEndpoint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InfinityGold
                                    )
                                    Text(
                                        text = "Skills: ${connector.skillsSummary}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = InfinityTextSecondary
                                    )
                                }
                                Switch(
                                    checked = connector.isEnabled,
                                    onCheckedChange = { onToggleConnector(connector) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = InfinityOnGold,
                                        checkedTrackColor = InfinityGold
                                    )
                                )
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceDark,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                                Text("Sincronización & Despliegue Honesto", style = MaterialTheme.typography.titleMedium, color = InfinityGold)
                                Text(
                                    "Aquí puedes revisar los puentes de despliegue y el estado real en RMEE. Ningún conector simula sincronización en la nube cuando falta provisión o red.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InfinityTextSecondary
                                )
                                val comps = rmeeSnapshot?.components.orEmpty()
                                comps.take(6).forEach { comp ->
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(comp.name, style = MaterialTheme.typography.bodySmall, color = InfinityTextPrimary, modifier = Modifier.weight(1f))
                                        Text(comp.state.label, style = MaterialTheme.typography.labelSmall, color = InfinityOnlineGreen)
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceDark,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                                Text("Diagnóstico de Endpoints MCP", style = MaterialTheme.typography.titleMedium, color = InfinityGold)
                                Button(
                                    onClick = {
                                        val enabledCount = connectors.count { it.isEnabled }
                                        val validRoutes = connectors.count { it.mcpEndpoint.startsWith("https://") || it.mcpEndpoint.startsWith("mcp://") || it.mcpEndpoint.startsWith("local://") }
                                        diagnosticResult = "Conectores activos: $enabledCount / ${connectors.size}\nEndpoints con esquema válido: $validRoutes / ${connectors.size}\nMotor local: en proceso (0 puertos localhost)"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Validar Endpoints")
                                }
                                Text(diagnosticResult, style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = InfinityOnlineGreen)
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
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                                Text("Secretos Enmascarados & Exportación RMEE", style = MaterialTheme.typography.titleMedium, color = InfinityGold)
                                Text("Las llaves, tokens y cookies siempre se omiten o enmascaran antes de exportar el JSON Rayos X.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
                                universalConnections.forEach { conn ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${conn.name} (${conn.authType.label})", style = MaterialTheme.typography.labelLarge, color = InfinityTextPrimary)
                                            Text("Hint: ${conn.maskedSecretHint}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = InfinityGold)
                                        }
                                        Switch(checked = conn.isConnected, onCheckedChange = { onToggleUniversalConnection(conn.id) })
                                    }
                                }
                                Button(
                                    onClick = {
                                        val json = onExportRayosX()
                                        val outFile = java.io.File(context.filesDir, "motor_central/rayos_x_export.json").apply {
                                            parentFile?.mkdirs()
                                            writeText(json, Charsets.UTF_8)
                                        }
                                        exportedRayosNotice = "Exportado sanitizado (${outFile.length()} bytes) en motor_central/rayos_x_export.json"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                    modifier = Modifier.fillMaxWidth().testTag("mcpskills_export_rayosx_button")
                                ) {
                                    Text("Generar JSON Rayos X Sanitizado")
                                }
                                if (exportedRayosNotice != null) {
                                    Text(exportedRayosNotice!!, style = MaterialTheme.typography.labelSmall, color = InfinityOnlineGreen)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val target = editingConnector
    if (target != null) {
        var endpointDraft by remember(target.id) { mutableStateOf(target.mcpEndpoint) }
        var skillsDraft by remember(target.id) { mutableStateOf(target.skillsSummary) }
        AlertDialog(
            onDismissRequest = { editingConnector = null },
            containerColor = InfinitySurfaceElevated,
            title = { Text("Configurar ${target.name}", color = InfinityGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = endpointDraft,
                        onValueChange = { endpointDraft = it },
                        label = { Text("Ruta / Puente MCP") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = skillsDraft,
                        onValueChange = { skillsDraft = it },
                        label = { Text("Skills habilitadas") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateConnector(target, endpointDraft, skillsDraft)
                        editingConnector = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = InfinityGold,
                        contentColor = InfinityOnGold
                    )
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingConnector = null }) {
                    Text("Cancelar", color = InfinityTextSecondary)
                }
            }
        )
    }
}
