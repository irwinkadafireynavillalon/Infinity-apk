package com.example.ui.screens.media

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.ExifInterface
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.ui.theme.*
import com.example.util.AppShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun inspectExifMetadata(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            val make = exif.getAttribute(ExifInterface.TAG_MAKE)
            val model = exif.getAttribute(ExifInterface.TAG_MODEL)
            val date = exif.getAttribute(ExifInterface.TAG_DATETIME)
            val lat = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE)
            val lon = exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE)
            val items = listOfNotNull(
                make?.let { "Marca: $it" },
                model?.let { "Modelo: $it" },
                date?.let { "Fecha: $it" },
                if (lat != null || lon != null) "GPS: [${lat ?: "?"}, ${lon ?: "?"}]" else null
            )
            if (items.isEmpty()) "Sin etiquetas EXIF sensibles detectadas." else "EXIF detectado: ${items.joinToString(" · ")}"
        } ?: "No se pudo leer flujo de imagen."
    }.getOrElse { "Imagen lista para limpieza EXIF." }
}

fun stripExifToSanitizedFile(context: Context, uri: Uri): Result<File> = runCatching {
    val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream)
    } ?: error("No se pudo decodificar la imagen")
    val outDir = File(context.filesDir, "sanitized").apply { mkdirs() }
    val outFile = File(outDir, "clean_${System.currentTimeMillis()}.jpg")
    outFile.outputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
    }
    bitmap.recycle()
    outFile
}

private data class ExternalMediaAppInfo(val name: String, val packageName: String, val installed: Boolean)

private fun detectInstalledMediaPlayers(context: Context): List<ExternalMediaAppInfo> {
    val candidates = listOf(
        "Spotify" to "com.spotify.music",
        "YouTube Music" to "com.google.android.apps.youtube.music",
        "VLC Media Player" to "org.videolan.vlc",
        "Apple Music" to "com.apple.android.music"
    )
    return candidates.map { (name, pkg) ->
        val installed = runCatching {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
        ExternalMediaAppInfo(name, pkg, installed)
    }
}

private fun sendMediaKeyToSystem(context: Context, keyCode: Int) {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val down = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
    val up = KeyEvent(KeyEvent.ACTION_UP, keyCode)
    am.dispatchMediaKeyEvent(down)
    am.dispatchMediaKeyEvent(up)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaRootScreen(
    onBack: () -> Unit,
    onOpenTerminal: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Reproductor MX", "Cola & Externos", "Editor & Sanitizador EXIF", "Grabadora de Voz")

    // Real MediaPlayer state & mutable playlist queue
    val mediaPlayer = remember { MediaPlayer() }
    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentTrackTitle by remember { mutableStateOf("Ningún archivo abierto") }
    var currentTrackInfo by remember { mutableStateOf("Selecciona un audio o nota de voz para reproducir") }
    var playbackPosition by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableIntStateOf(0) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var repeatEnabled by remember { mutableStateOf(false) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    val playQueue = remember { mutableStateListOf<Pair<String, Uri>>() }

    fun loadAndPlayUri(uri: Uri, label: String, enqueueIfAbsent: Boolean = true) {
        if (enqueueIfAbsent && playQueue.none { it.second == uri }) {
            playQueue.add(label to uri)
        }
        runCatching {
            mediaPlayer.reset()
            mediaPlayer.setDataSource(context, uri)
            mediaPlayer.isLooping = repeatEnabled
            mediaPlayer.prepare()
            durationMs = mediaPlayer.duration.coerceAtLeast(1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                mediaPlayer.playbackParams = PlaybackParams().setSpeed(playbackSpeed)
            }
            mediaPlayer.start()
            isPrepared = true
            isPlaying = true
            currentTrackTitle = label
            currentTrackInfo = "Duración: ${durationMs / 1000}s · Velocidad ${playbackSpeed}x"
        }.onFailure { err ->
            isPrepared = false
            isPlaying = false
            currentTrackInfo = "Error cargando medio: ${err.localizedMessage}"
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            runCatching {
                if (mediaPlayer.isPlaying && durationMs > 0) {
                    playbackPosition = (mediaPlayer.currentPosition.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else if (!mediaPlayer.isPlaying) {
                    isPlaying = false
                }
            }
            delay(350L)
        }
    }

    val mediaFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val label = uri.lastPathSegment?.substringAfterLast("/") ?: "Archivo Multimedia"
            loadAndPlayUri(uri, label)
        }
    }

    // External Players & AudioManager state
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var systemMusicActive by remember { mutableStateOf(audioManager.isMusicActive) }
    val externalApps = remember { detectInstalledMediaPlayers(context) }

    // EXIF Sanitizer state
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var exifStatus by remember { mutableStateOf("Selecciona una foto para auditar y limpiar metadatos EXIF") }
    var sanitizedFile by remember { mutableStateOf<File?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            sanitizedFile = null
            scope.launch {
                val report = withContext(Dispatchers.IO) { inspectExifMetadata(context, uri) }
                exifStatus = report
            }
        }
    }

    // Real Voice Recorder state
    val voiceDir = remember(context) { File(context.filesDir, "voice_notes").apply { mkdirs() } }
    var recordingsList by remember {
        mutableStateOf(voiceDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty())
    }
    var isRecording by remember { mutableStateOf(false) }
    var activeRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var activeRecordFile by remember { mutableStateOf<File?>(null) }
    var recordSeconds by remember { mutableIntStateOf(0) }

    fun refreshRecordings() {
        recordingsList = voiceDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()
    }

    fun startRealRecording() {
        runCatching {
            val outFile = File(voiceDir, "nota_${System.currentTimeMillis()}.m4a")
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setOutputFile(outFile.absolutePath)
            rec.prepare()
            rec.start()
            activeRecorder = rec
            activeRecordFile = outFile
            recordSeconds = 0
            isRecording = true
        }.onFailure { err ->
            isRecording = false
            scope.launch { snackbarHostState.showSnackbar("No se pudo iniciar micrófono: ${err.localizedMessage}") }
        }
    }

    fun stopRealRecording() {
        runCatching {
            activeRecorder?.stop()
            activeRecorder?.release()
        }
        activeRecorder = null
        isRecording = false
        refreshRecordings()
        activeRecordFile?.let { file ->
            scope.launch { snackbarHostState.showSnackbar("Audio guardado: ${file.name}") }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRealRecording()
        else scope.launch { snackbarHostState.showSnackbar("Permiso RECORD_AUDIO requerido para grabar notas") }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(1000L)
            recordSeconds++
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayer.release() }
            runCatching { activeRecorder?.release() }
        }
    }

    Scaffold(
        containerColor = InfinityVoidBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Media & Multimedia", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                        Text("MediaPlayer · Sesiones · Sanitizador EXIF · Voz", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("media_back_button")) {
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
                            Text("Media Nativo", style = MaterialTheme.typography.labelSmall, color = InfinityOnlineGreen, fontWeight = FontWeight.Bold)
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
                            modifier = Modifier.clickable { selectedTab = index }.testTag("media_tab_$index")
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
                            border = BorderStroke(1.2.dp, InfinityBorderGold.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Reproductor Multimedia Nativo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)

                                Surface(
                                    color = Color.Black,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, InfinityBorderSubtle),
                                    modifier = Modifier.fillMaxWidth().height(150.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Rounded.MusicVideo, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(46.dp))
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(currentTrackTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(currentTrackInfo, style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary, maxLines = 2, textAlign = TextAlign.Center)
                                        }
                                    }
                                }

                                Slider(
                                    value = playbackPosition,
                                    onValueChange = { frac ->
                                        playbackPosition = frac
                                        if (isPrepared && durationMs > 0) {
                                            runCatching { mediaPlayer.seekTo((frac * durationMs).toInt()) }
                                        }
                                    },
                                    colors = SliderDefaults.colors(thumbColor = InfinityGold, activeTrackColor = InfinityGold)
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    IconButton(onClick = {
                                        if (isPrepared) {
                                            val target = (mediaPlayer.currentPosition - 10_000).coerceAtLeast(0)
                                            runCatching { mediaPlayer.seekTo(target) }
                                        }
                                    }) {
                                        Icon(Icons.Rounded.Replay10, contentDescription = "-10s", tint = InfinityGold, modifier = Modifier.size(30.dp))
                                    }
                                    IconButton(onClick = {
                                        if (!isPrepared) {
                                            mediaFilePicker.launch(arrayOf("audio/*", "video/*"))
                                        } else if (isPlaying) {
                                            runCatching { mediaPlayer.pause() }
                                            isPlaying = false
                                        } else {
                                            runCatching { mediaPlayer.start() }
                                            isPlaying = true
                                        }
                                    }, modifier = Modifier.testTag("media_play_pause_button")) {
                                        Icon(if (isPlaying) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle, contentDescription = "Play/Pause", tint = InfinityGold, modifier = Modifier.size(46.dp))
                                    }
                                    IconButton(onClick = {
                                        if (isPrepared && durationMs > 0) {
                                            val target = (mediaPlayer.currentPosition + 10_000).coerceAtMost(durationMs)
                                            runCatching { mediaPlayer.seekTo(target) }
                                        }
                                    }) {
                                        Icon(Icons.Rounded.Forward10, contentDescription = "+10s", tint = InfinityGold, modifier = Modifier.size(30.dp))
                                    }
                                }

                                HorizontalDivider(color = InfinityBorderSubtle)

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { mediaFilePicker.launch(arrayOf("audio/*", "video/*")) },
                                        colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                        modifier = Modifier.weight(1f).testTag("media_open_file_button")
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Abrir Archivo")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            playbackSpeed = when (playbackSpeed) {
                                                1.0f -> 1.25f
                                                1.25f -> 1.5f
                                                1.5f -> 2.0f
                                                else -> 1.0f
                                            }
                                            if (isPrepared && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                                runCatching { mediaPlayer.playbackParams = PlaybackParams().setSpeed(playbackSpeed) }
                                            }
                                        },
                                        border = BorderStroke(1.dp, InfinityGold),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Velocidad: ${playbackSpeed}x", color = InfinityGold)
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
                            border = BorderStroke(1.dp, Color(0xFF1DB954).copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color(0xFF1DB954), modifier = Modifier.size(24.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text("Control de Audio del Sistema", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                                    }
                                    Surface(color = Color(0xFF1DB954).copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            if (systemMusicActive) "Audio Activo" else "En Espera",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF1DB954),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Text("Envía teclas multimedia reales (AudioManager) y detecta reproductores instalados en tu dispositivo.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(onClick = { sendMediaKeyToSystem(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS); systemMusicActive = audioManager.isMusicActive }, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Anterior", tint = Color(0xFF1DB954))
                                    }
                                    Button(
                                        onClick = {
                                            sendMediaKeyToSystem(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                                            systemMusicActive = audioManager.isMusicActive
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DB954), contentColor = Color.Black),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play/Pause")
                                    }
                                    OutlinedButton(onClick = { sendMediaKeyToSystem(context, KeyEvent.KEYCODE_MEDIA_NEXT); systemMusicActive = audioManager.isMusicActive }, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente", tint = Color(0xFF1DB954))
                                    }
                                }

                                HorizontalDivider(color = InfinityBorderSubtle)
                                Text("Cola de Reproducción Local (${playQueue.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = repeatEnabled,
                                        onClick = {
                                            repeatEnabled = !repeatEnabled
                                            runCatching { mediaPlayer.isLooping = repeatEnabled }
                                        },
                                        label = { Text("Repetir", style = MaterialTheme.typography.labelSmall) }
                                    )
                                    FilterChip(
                                        selected = shuffleEnabled,
                                        onClick = {
                                            shuffleEnabled = !shuffleEnabled
                                            if (shuffleEnabled && playQueue.size > 1) playQueue.shuffle()
                                        },
                                        label = { Text("Aleatorio", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                if (playQueue.isEmpty()) {
                                    Text("Abre archivos o notas de voz para armar tu cola local.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
                                } else {
                                    playQueue.forEachIndexed { idx, (label, uri) ->
                                        Surface(
                                            color = InfinitySurfaceElevated,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, InfinityBorderSubtle),
                                            modifier = Modifier.fillMaxWidth().clickable {
                                                loadAndPlayUri(uri, label, enqueueIfAbsent = false)
                                                selectedTab = 0
                                            }
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(10.dp)) {
                                                Text("${idx + 1}. $label", style = MaterialTheme.typography.bodySmall, color = InfinityTextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                IconButton(onClick = { playQueue.removeAt(idx) }) {
                                                    Icon(Icons.Rounded.Close, contentDescription = "Quitar de cola", tint = InfinityTextSecondary, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = InfinityBorderSubtle)
                                externalApps.forEach { app ->
                                    Surface(color = InfinitySurfaceElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, InfinityBorderSubtle)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                            Column {
                                                Text(app.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InfinityTextPrimary)
                                                Text(if (app.installed) "Instalado (${app.packageName})" else "No instalado", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                            }
                                            if (app.installed) {
                                                OutlinedButton(onClick = {
                                                    context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it) }
                                                }) { Text("Abrir") }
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
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Sanitizador & Limpieza de Metadatos EXIF", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text("Inspecciona etiquetas reales GPS/cámara y re-codifica una copia limpia sin metadatos EXIF en filesDir/sanitized/.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                                        modifier = Modifier.weight(1f).testTag("media_pick_image_button")
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Elegir Imagen")
                                    }
                                    if (selectedImageUri != null && sanitizedFile == null) {
                                        Button(
                                            onClick = {
                                                val src = selectedImageUri ?: return@Button
                                                scope.launch {
                                                    val res = withContext(Dispatchers.IO) { stripExifToSanitizedFile(context, src) }
                                                    res.onSuccess { out ->
                                                        sanitizedFile = out
                                                        exifStatus = "Metadatos EXIF eliminados. Archivo limpio: ${out.name} (${out.length() / 1024} KB)"
                                                    }.onFailure { err ->
                                                        exifStatus = "Error limpiando EXIF: ${err.localizedMessage}"
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = InfinityOnlineGreen, contentColor = Color.White),
                                            modifier = Modifier.weight(1f).testTag("media_sanitize_button")
                                        ) {
                                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Sanitizar EXIF")
                                        }
                                    }
                                }

                                if (sanitizedFile != null) {
                                    OutlinedButton(
                                        onClick = {
                                            AppShareHelper.shareLocalFile(context, sanitizedFile!!, "image/jpeg", "Compartir imagen sin EXIF")
                                        },
                                        border = BorderStroke(1.dp, InfinityOnlineGreen),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, tint = InfinityOnlineGreen)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Compartir Copia Limpia", color = InfinityOnlineGreen)
                                    }
                                }

                                if (selectedImageUri != null) {
                                    AsyncImage(
                                        model = selectedImageUri,
                                        contentDescription = "Imagen seleccionada",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp))
                                    )
                                }

                                Surface(
                                    color = InfinitySurfaceElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, InfinityBorderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = exifStatus,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                        color = if (sanitizedFile != null) InfinityOnlineGreen else InfinityTextPrimary,
                                        modifier = Modifier.padding(12.dp)
                                    )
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
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Grabadora de Voz Local (.m4a)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InfinityGold)
                                Text("Graba notas de voz reales mediante MediaRecorder en filesDir/voice_notes/ sin subir nada a la nube.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (isRecording) {
                                                stopRealRecording()
                                            } else {
                                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                                if (granted) startRealRecording() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = if (isRecording) InfinityErrorRed else InfinityGold),
                                        shape = CircleShape,
                                        modifier = Modifier.size(68.dp).testTag("media_record_button")
                                    ) {
                                        Icon(if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = "Grabar", tint = if (isRecording) Color.White else InfinityOnGold, modifier = Modifier.size(32.dp))
                                    }
                                }

                                if (isRecording) {
                                    Text("Grabando audio AAC... ${recordSeconds}s", style = MaterialTheme.typography.labelMedium, color = InfinityErrorRed, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                                }

                                HorizontalDivider(color = InfinityBorderSubtle)
                                Text("Grabaciones en Almacenamiento (${recordingsList.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)

                                if (recordingsList.isEmpty()) {
                                    Text("Aún no hay grabaciones guardadas.", style = MaterialTheme.typography.bodySmall, color = InfinityTextSecondary)
                                } else {
                                    recordingsList.forEach { file ->
                                        Surface(
                                            color = InfinitySurfaceElevated,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, InfinityBorderSubtle),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.padding(12.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                    Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = InfinityGold)
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column {
                                                        Text(file.name, style = MaterialTheme.typography.bodyMedium, color = InfinityTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text("${file.length() / 1024} KB", style = MaterialTheme.typography.labelSmall, color = InfinityTextSecondary)
                                                    }
                                                }
                                                IconButton(onClick = {
                                                    loadAndPlayUri(Uri.fromFile(file), file.name)
                                                    selectedTab = 0
                                                }) {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = InfinityGold)
                                                }
                                                IconButton(onClick = {
                                                    AppShareHelper.shareLocalFile(context, file, "audio/mp4", "Compartir nota de voz")
                                                }) {
                                                    Icon(Icons.Rounded.Share, contentDescription = "Compartir", tint = InfinityOnlineGreen)
                                                }
                                                IconButton(onClick = {
                                                    file.delete()
                                                    refreshRecordings()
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
            }
        }
    }
}
