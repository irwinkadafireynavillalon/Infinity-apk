package com.example.ui.screens.portal

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
import androidx.core.content.FileProvider
import com.example.data.orchestrator.CapabilityDescriptor
import com.example.data.rmee.RmeeSnapshot
import com.example.ui.theme.*
import com.example.util.AppShareHelper
import java.io.File
import java.security.MessageDigest

data class LocalApkEntry(
    val name: String,
    val sizeLabel: String,
    val sourceFolder: String,
    val sha256: String,
    val file: File
)
data class VerifiedEcosystemTool(val name: String, val author: String, val url: String, val category: String)

fun computeFileSha256(file: File): String = runCatching {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(8192)
        var read = input.read(buf)
        while (read > 0) {
            digest.update(buf, 0, read)
            read = input.read(buf)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) }
}.getOrDefault("unavailable")

fun scanLocalWorkspaceApks(context: Context): List<LocalApkEntry> {
    val folders = listOf(
        "system_apks" to File(context.filesDir, "system_apks"),
        "tools_vault/apks" to File(context.filesDir, "tools_vault/apks"),
        "studio_builds" to File(context.filesDir, "studio_builds"),
        "archivo_downloads" to File(context.filesDir, "archivo_downloads")
    )
    val result = mutableListOf<LocalApkEntry>()
    folders.forEach { (label, dir) ->
        dir.mkdirs()
        dir.listFiles()?.filter { it.isFile && (it.name.endsWith(".apk", true) || it.name.endsWith(".apks", true) || it.name.endsWith(".aab", true)) }
            ?.forEach { f ->
                val kb = (f.length() / 1024L).coerceAtLeast(1L)
                val sizeStr = if (kb >= 1024L) "${"%.1f".format(kb / 1024.0)} MB" else "$kb KB"
                result.add(LocalApkEntry(f.name, sizeStr, label, computeFileSha256(f), f))
            }
    }
    return result.sortedBy { it.name.lowercase() }
}

fun exportPortalHtmlFile(
    context: Context,
    title: String,
    tagline: String,
    contactEmail: String,
    template: String
): Result<File> = runCatching {
    val dir = File(context.filesDir, "portal_web").apply { mkdirs() }
    val outFile = File(dir, "index.html")
    val escapedTitle = title.replace("<", "&lt;").replace(">", "&gt;")
    val escapedTagline = tagline.replace("<", "&lt;").replace(">", "&gt;")
    val escapedEmail = contactEmail.replace("<", "&lt;").replace(">", "&gt;")
    val html = """
        <!DOCTYPE html>
        <html lang="es">
        <head>
          <meta charset="UTF-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0" />
          <title>$escapedTitle</title>
          <style>
            body { margin:0; font-family: system-ui, -apple-system, sans-serif; background:#0c0910; color:#f5f2fa; padding:32px; }
            .card { max-width:720px; margin:auto; background:#15101d; border:1px solid #ffd400; border-radius:18px; padding:28px; }
            h1 { color:#ffd400; margin-top:0; }
            .badge { display:inline-block; background:#231b30; color:#ffd400; padding:4px 12px; border-radius:999px; font-size:12px; }
            a.btn { display:inline-block; margin-top:16px; background:#ffd400; color:#0c0910; padding:12px 20px; border-radius:10px; font-weight:bold; text-decoration:none; }
          </style>
        </head>
        <body>
          <div class="card">
            <span class="badge">$template</span>
            <h1>$escapedTitle</h1>
            <p>$escapedTagline</p>
            <p>Contacto directo: <strong>$escapedEmail</strong></p>
            <a class="btn" href="mailto:$escapedEmail">Solicitar Soporte</a>
          </div>
        </body>
        </html>
    """.trimIndent()
    outFile.writeText(html, Charsets.UTF_8)
    outFile
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PortalRootScreen(
    onBack: () -> Unit,
    onOpenTerminal: () -> Unit,
    capabilities: List<CapabilityDescriptor> = emptyList(),
    rmeeSnapshot: RmeeSnapshot? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Repositorios Oficiales",
        "Catálogo APKs (SHA-256)",
        "Fuentes Seguras",
        "Constructor Web HTML5",
        "Ecosistema & Servicios"
    )

    var portalTitle by remember { mutableStateOf("Infinity Portal Services") }
    var portalTagline by remember { mutableStateOf("Plataforma de Soluciones Digitales y Apps Autónomas") }
    var portalTemplate by remember { mutableStateOf("Portafolio Creativo") }
    var contactEmail by remember { mutableStateOf("soporte@infinityaos.dev") }
    var previewViewport by remember { mutableStateOf("Móvil (390px)") }
    var showHtmlPreview by remember { mutableStateOf(false) }
    var exportedHtmlFile by remember { mutableStateOf<File?>(null) }
    var exportNotice by remember { mutableStateOf<String?>(null) }

    var localApks by remember { mutableStateOf(scanLocalWorkspaceApks(context)) }

    val importApkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                var displayName = "app_importada_${System.currentTimeMillis() % 10000}.apk"
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && idx >= 0) displayName = c.getString(idx) ?: displayName
                }
                val destDir = File(context.filesDir, "system_apks").apply { mkdirs() }
                val destFile = File(destDir, displayName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output -> input.copyTo(output) }
                }
                localApks = scanLocalWorkspaceApks(context)
                exportNotice = "APK importado: ${destFile.name}"
            }
        }
    }

    val officialTools = remember {
        listOf(
            VerifiedEcosystemTool("Shizuku Official Releases", "RikkaApps (GitHub)", "https://github.com/RikkaApps/Shizuku/releases", "Sistema / ADB"),
            VerifiedEcosystemTool("Termux App", "Termux (GitHub)", "https://github.com/termux/termux-app/releases", "Terminal Linux"),
            VerifiedEcosystemTool("F-Droid Open Catalog", "F-Droid", "https://f-droid.org/", "Repositorio Libre"),
            VerifiedEcosystemTool("Infinity AI Studio App", "Proyecto Actual", AppShareHelper.PUBLIC_APP_URL, "Enlace Público")
        )
    }

    Scaffold(
        containerColor = InfinityVoidBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Portal de Vinculación", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                        Text("Repositorios · APKs Reales · Web Builder", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("portal_back_button")) {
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
                            Text("Hub Listo", style = MaterialTheme.typography.labelSmall, color = InfinityOnlineGreen, fontWeight = FontWeight.Bold)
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
                            modifier = Modifier.clickable { selectedTab = index }.testTag("portal_tab_$index")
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
                                Text("Vinculación de Estudios y Repositorios", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text("Accesos reales para compartir Infinity o abrir tus entornos externos en navegador.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)

                                HorizontalDivider(color = InfinityBorderSubtle)

                                RepoLinkRow("GitHub (Repositorios)", "https://github.com", context)
                                RepoLinkRow("Google AI Studio (Applet)", AppShareHelper.PUBLIC_APP_URL, context)
                                RepoLinkRow("Android Developer Docs", "https://developer.android.com", context)

                                Button(
                                    onClick = { AppShareHelper.shareInstalledApk(context) },
                                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("portal_share_apk_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Compartir APK de Infinity", fontWeight = FontWeight.Bold)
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
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Catálogo de APKs en Workspace", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                        Text("${localApks.size} archivo(s) reales en filesDir/", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                    }
                                    Row {
                                        IconButton(onClick = { importApkLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*")) }) {
                                            Icon(Icons.Rounded.UploadFile, contentDescription = "Importar APK", tint = InfinityGold)
                                        }
                                        IconButton(onClick = { localApks = scanLocalWorkspaceApks(context) }, modifier = Modifier.testTag("portal_refresh_apks_button")) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Escanear", tint = InfinityGold)
                                        }
                                    }
                                }

                                HorizontalDivider(color = InfinityBorderSubtle)

                                if (localApks.isEmpty()) {
                                    Text(
                                        "No hay archivos .apk/.aab guardados aún en system_apks/ ni studio_builds/. Usa 'Importar' o extrae una app desde el módulo Sistema.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InfinityTextSecondary
                                    )
                                } else {
                                    localApks.forEach { apk ->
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
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                    Surface(color = InfinityGold.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp), modifier = Modifier.size(42.dp)) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(Icons.Rounded.Android, contentDescription = null, tint = InfinityGold)
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column {
                                                        Text(apk.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                                                        Text("${apk.sourceFolder} · ${apk.sizeLabel}", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                                        Text("SHA-256: ${apk.sha256.take(20)}…", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = InfinityOnlineGreen)
                                                    }
                                                }
                                                Button(
                                                    onClick = {
                                                        runCatching {
                                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk.file)
                                                            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                                setDataAndType(uri, "application/vnd.android.package-archive")
                                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            }
                                                            context.startActivity(viewIntent)
                                                        }.onFailure {
                                                            AppShareHelper.shareLocalFile(context, apk.file, "application/vnd.android.package-archive", "Compartir ${apk.name}")
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text("Instalar", style = MaterialTheme.typography.labelMedium)
                                                }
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
                            border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Recursos y Releases Oficiales", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text("Enlaces directos a repositorios oficiales externos.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)

                                HorizontalDivider(color = InfinityBorderSubtle)

                                officialTools.forEach { app ->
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
                                                Text(app.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                                                Text("${app.author} · ${app.category}", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                            }
                                            IconButton(onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.url)))
                                                }
                                            }) {
                                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Abrir enlace", tint = InfinityGold)
                                            }
                                        }
                                    }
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
                            border = BorderStroke(1.2.dp, InfinityBorderGold.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Constructor Visual de Portal Web", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text("Genera un documento real HTML5 en filesDir/portal_web/index.html listo para compartir o publicar.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)

                                OutlinedTextField(value = portalTitle, onValueChange = { portalTitle = it }, label = { Text("Título de la Página") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = portalTagline, onValueChange = { portalTagline = it }, label = { Text("Lema / Descripción de Servicios") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = contactEmail, onValueChange = { contactEmail = it }, label = { Text("Correo de Atención a Clientes") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                                Text("Plantilla de Diseño", style = MaterialTheme.typography.labelLarge, color = InfinityTextPrimary, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Portafolio Creativo", "Tienda de Apps", "Taller de Servicios").forEach { tmpl ->
                                        FilterChip(selected = portalTemplate == tmpl, onClick = { portalTemplate = tmpl }, label = { Text(tmpl, style = MaterialTheme.typography.labelSmall) })
                                    }
                                }

                                Text("Vista Responsive ($previewViewport)", style = MaterialTheme.typography.labelLarge, color = InfinityTextPrimary, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Móvil (390px)", "Tablet (768px)", "Escritorio (1280px)").forEach { vp ->
                                        FilterChip(selected = previewViewport == vp, onClick = { previewViewport = vp }, label = { Text(vp, style = MaterialTheme.typography.labelSmall) })
                                    }
                                }

                                OutlinedButton(
                                    onClick = { showHtmlPreview = !showHtmlPreview },
                                    modifier = Modifier.fillMaxWidth().testTag("portal_preview_toggle")
                                ) {
                                    Text(if (showHtmlPreview) "Ocultar Vista Previa HTML/CSS" else "Ver Vista Previa HTML/CSS ($previewViewport)")
                                }

                                if (showHtmlPreview) {
                                    Surface(
                                        color = InfinityVoidBg,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.6f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(12.dp)) {
                                            Text("Viewport activo: $previewViewport · Plantilla: $portalTemplate", style = MaterialTheme.typography.labelSmall, color = InfinityGold)
                                            Text("<h1>$portalTitle</h1>\n<p>$portalTagline</p>\n<a href=\"mailto:$contactEmail\">Solicitar Soporte</a>", style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = InfinityOnlineGreen)
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        exportPortalHtmlFile(context, portalTitle, portalTagline, contactEmail, portalTemplate)
                                            .onSuccess { out ->
                                                exportedHtmlFile = out
                                                exportNotice = "Portal web guardado en ${out.absolutePath} (${out.length()} bytes)"
                                            }
                                            .onFailure { err ->
                                                exportNotice = "Error exportando HTML: ${err.localizedMessage}"
                                            }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("portal_export_html_button")
                                ) {
                                    Icon(Icons.Rounded.Publish, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Exportar y Guardar Portal Web", fontWeight = FontWeight.Bold)
                                }

                                if (exportedHtmlFile != null) {
                                    OutlinedButton(
                                        onClick = { AppShareHelper.shareLocalFile(context, exportedHtmlFile!!, "text/html", "Compartir index.html") },
                                        border = BorderStroke(1.dp, InfinityOnlineGreen),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, tint = InfinityOnlineGreen)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Compartir index.html", color = InfinityOnlineGreen)
                                    }
                                }

                                if (exportNotice != null) {
                                    Surface(
                                        color = InfinitySurfaceElevated,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, InfinityOnlineGreen)
                                    ) {
                                        Text(
                                            text = exportNotice!!,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                            color = InfinityOnlineGreen,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                4 -> {
                    item {
                        Surface(
                            color = InfinitySurfaceCard,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, InfinityBorderGold.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Matriz de Capacidades y Ecosistema", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text(
                                    text = "Publicación Web Remota: No configurado (solo exportación local a filesDir/portal_web/index.html)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InfinityWarningAmber
                                )
                                if (rmeeSnapshot != null) {
                                    Text(
                                        text = "RMEE ${rmeeSnapshot.schemaVersion} · ${rmeeSnapshot.components.size} componentes registrados",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InfinityOnlineGreen
                                    )
                                }
                                HorizontalDivider(color = InfinityBorderSubtle)
                                if (capabilities.isEmpty()) {
                                    Text("Sin descriptores reportados todavía por el bus interno.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
                                } else {
                                    capabilities.forEach { cap ->
                                        Surface(
                                            color = InfinitySurfaceElevated,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, InfinityBorderSubtle)
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                                    Text(cap.displayName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = InfinityGold)
                                                    Text(
                                                        text = "${cap.stateLabel} · ${if (cap.supportsOffline) "Offline OK" else "Requiere red"}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (cap.supportsOffline) InfinityOnlineGreen else InfinityWarningAmber
                                                    )
                                                }
                                                Text(cap.detail, style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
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
}

@Composable
private fun RepoLinkRow(title: String, url: String, context: Context) {
    Surface(
        color = InfinitySurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, InfinityBorderSubtle),
        modifier = Modifier.fillMaxWidth().clickable {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                Text(url, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
            }
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Abrir", tint = InfinityGold)
        }
    }
}
