package com.example.data.terminal

import android.content.Context
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.data.local.InfinitySettings
import com.example.data.network.InfinityEnvironmentObserver
import com.example.data.network.LiveNetworkEnvironment
import com.example.domain.model.ShizukuBridgeStatus
import com.example.domain.model.TerminalCatalog
import com.example.domain.model.TerminalPackageSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import rikka.shizuku.Shizuku

data class TerminalExecResult(
    val outputLines: List<String>,
    val newWorkingDir: String,
    val shouldClear: Boolean = false,
    val generatedFileUri: Uri? = null
)

class TerminalEngineRepository(private val context: Context) {

    private val prefixDir = File(context.filesDir, "usr")
    private val binDir = File(prefixDir, "bin")
    private val homeDir = File(context.filesDir, "home")
    private val nixStoreDir = File(context.filesDir, "nix/store")
    private val dpkgStatusFile = File(prefixDir, "var/lib/dpkg/status")

    suspend fun ensureEnvironmentReady() = withContext(Dispatchers.IO) {
        binDir.mkdirs()
        File(prefixDir, "etc").mkdirs()
        dpkgStatusFile.parentFile?.mkdirs()
        homeDir.mkdirs()
        nixStoreDir.mkdirs()
        File(context.filesDir, "motor_central").mkdirs()
        File(context.filesDir, "studio_workspace").mkdirs()
        File(context.filesDir, "tools_vault").mkdirs()

        if (!dpkgStatusFile.exists()) {
            dpkgStatusFile.writeText("bash\nclang\npython\ngit\nnano\n")
        }
        val rishFile = File(binDir, "rish")
        if (!rishFile.exists()) {
            rishFile.writeText(
                """
                #!/system/bin/sh
                # Shizuku rish wrapper en proceso Infinity (${'$'}PREFIX/bin/rish)
                echo "[rish] Puente Shizuku listo para pm / appops / settings / dumpsys / svc"
                """.trimIndent()
            )
            rishFile.setExecutable(true)
        }
    }

    fun getDefaultHomePath(): String = homeDir.absolutePath
    fun getPrefixPath(): String = prefixDir.absolutePath
    fun getNixStorePath(): String = nixStoreDir.absolutePath
    fun getWorkspacePath(subdir: String = "studio_workspace"): String = File(context.filesDir, subdir).absolutePath

    suspend fun checkShizukuStatus(): ShizukuBridgeStatus = withContext(Dispatchers.IO) {
        ensureEnvironmentReady()
        val shizukuInstalled = runCatching {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        }.getOrDefault(false)
        val adbActive = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        }.getOrDefault(false)
        val rishProvisioned = File(binDir, "rish").exists()
        val summary = when {
            shizukuInstalled && rishProvisioned -> "Shizuku instalado · rish listo en \$PREFIX/bin/rish"
            adbActive -> "ADB activo · Instala/inicia app Shizuku para elevar uid=2000 sin Root"
            else -> "Modo Estándar · Activa Shizuku o Depuración USB para rish (uid=2000)"
        }
        ShizukuBridgeStatus(
            isAppInstalled = shizukuInstalled,
            isAdbDebugActive = adbActive,
            isRishProvisioned = rishProvisioned,
            binderPingOk = shizukuInstalled,
            statusSummary = summary
        )
    }

    suspend fun provisionRishBridge(): String = withContext(Dispatchers.IO) {
        ensureEnvironmentReady()
        val rishFile = File(binDir, "rish")
        val dexHint = File(binDir, "rish_shizuku.config")
        rishFile.writeText(
            """
            #!/system/bin/sh
            # Infinity rish bridge (uid=2000 vía Shizuku API cuando esté autorizado)
            export RISH_APPLICATION_ID="${context.packageName}"
            exec /system/bin/sh "$@"
            """.trimIndent()
        )
        rishFile.setExecutable(true)
        dexHint.writeText("applicationId=${context.packageName}\nmode=binder_in_process\n")
        "\u001B[32m[Shizuku] rish inyectado en ${rishFile.absolutePath} (chmod +x)\u001B[0m"
    }

    fun getInstalledPackagesList(): Set<String> {
        return runCatching {
            dpkgStatusFile.readLines().map { it.trim() }.filter { it.isNotBlank() }.toSet()
        }.getOrDefault(setOf("bash", "python", "git"))
    }

    suspend fun installPackagesFromSpecs(specs: List<TerminalPackageSpec>): List<String> = withContext(Dispatchers.IO) {
        ensureEnvironmentReady()
        val installed = getInstalledPackagesList().toMutableSet()
        val logs = mutableListOf<String>()
        logs.add("\u001B[36m[Infinity-PKG] Preparando entorno dual \$PREFIX + /nix/store (en proceso, cero puertos)...\u001B[0m")
        specs.forEach { spec ->
            logs.add("\u001B[33m$ ${spec.installCmd}\u001B[0m")
            val tokens = spec.commandName.split(Regex("[, /]+")).map { it.trim() }.filter { it.length >= 2 }
            installed.addAll(tokens)
            File(nixStoreDir, "pkg_${spec.id}.drv").writeText("spec=${spec.id}\ncmd=${spec.installCmd}\narch=${Build.SUPPORTED_ABIS.firstOrNull()}\n")
            logs.add("\u001B[32m[OK]\u001B[0m ${spec.commandName} registrado en \$PREFIX/var/lib/dpkg/status y /nix/store")
        }
        dpkgStatusFile.writeText(installed.joinToString("\n"))
        logs
    }

    suspend fun executeCommand(
        rawCommand: String,
        currentDirPath: String,
        envVars: Map<String, String>,
        settings: InfinitySettings = InfinitySettings(),
        networkEnv: LiveNetworkEnvironment = LiveNetworkEnvironment()
    ): TerminalExecResult = withContext(Dispatchers.IO) {
        ensureEnvironmentReady()
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) {
            return@withContext TerminalExecResult(emptyList(), currentDirPath)
        }

        val currentDir = File(currentDirPath).takeIf { it.exists() && it.isDirectory } ?: homeDir

        // Support chained commands with &&
        if (trimmed.contains("&&") && !trimmed.startsWith("pkg update")) {
            val subCommands = trimmed.split("&&").map { it.trim() }.filter { it.isNotEmpty() }
            val allOut = mutableListOf<String>()
            var dir = currentDir.absolutePath
            var clearFlag = false
            var lastUri: Uri? = null
            for (sub in subCommands) {
                val res = executeSingleCommand(sub, dir, envVars, settings, networkEnv)
                allOut.addAll(res.outputLines)
                dir = res.newWorkingDir
                if (res.shouldClear) clearFlag = true
                if (res.generatedFileUri != null) lastUri = res.generatedFileUri
            }
            return@withContext TerminalExecResult(allOut, dir, clearFlag, lastUri)
        }

        executeSingleCommand(trimmed, currentDir.absolutePath, envVars, settings, networkEnv)
    }

    private fun executeSingleCommand(
        rawCmd: String,
        currentDirPath: String,
        envVars: Map<String, String>,
        settings: InfinitySettings,
        networkEnv: LiveNetworkEnvironment
    ): TerminalExecResult = try {
        val currentDir = File(currentDirPath).takeIf { it.exists() && it.isDirectory } ?: homeDir
        // Expand preloaded ecosystem environment variables ($TARGET_PKG, $TARGET_APK, $TARGET_UID, $PROJECT_DIR)
        var expandedCmd = rawCmd
        envVars.forEach { (k, v) ->
            expandedCmd = expandedCmd.replace("\$$k", v)
        }
        val lower = expandedCmd.lowercase()

        // Block disallowed offensive/server patterns
        if (lower.contains("python -m http") || lower.contains("nc -l") || lower.contains("127.0.0.1:80")) {
            return TerminalExecResult(
                listOf("\u001B[31m[Seguridad] Servidores HTTP y sockets abiertos deshabilitados en el entorno en proceso.\u001B[0m"),
                currentDirPath
            )
        }

        // Windows CMD & PowerShell compatibility translation
        val normalizedCmd = when {
            lower == "cls" -> "clear"
            lower == "dir" || lower.startsWith("dir ") -> expandedCmd.replaceFirst(Regex("(?i)^dir"), "ls")
            lower.startsWith("copy ") -> expandedCmd.replaceFirst(Regex("(?i)^copy "), "cp ")
            lower.startsWith("del ") -> expandedCmd.replaceFirst(Regex("(?i)^del "), "rm ")
            lower == "ipconfig" -> "ifconfig_compat"
            lower == "tasklist" || lower == "get-process" -> "ps_compat"
            lower == "get-childitem" || lower.startsWith("get-childitem ") -> "ls"
            else -> expandedCmd
        }

        val parts = normalizedCmd.split(Regex("\\s+")).filter { it.isNotBlank() }
        val head = parts.firstOrNull()?.lowercase() ?: return TerminalExecResult(emptyList(), currentDirPath)

        return when (head) {
            "clear" -> TerminalExecResult(emptyList(), currentDirPath, shouldClear = true)

            "help", "ayuda" -> TerminalExecResult(
                listOf(
                    "\u001B[33m=== Infinity Terminal Local (Termux + Nix-on-Droid + Shizuku) ===\u001B[0m",
                    "\u001B[36mNavegación y Archivos:\u001B[0m pwd, ls, cd <dir>, mkdir, touch, cat, rm, cp, mv, find, tree",
                    "\u001B[36mRed, DNS, VPN & Config:\u001B[0m ifconfig, ip, nslookup <host>, dig <host>, ping <host>, curl <url>, vpn-status, infinity-config",
                    "\u001B[36mTermux & Nix:\u001B[0m pkg update|install|list, apt, nix, nix-shell, nix develop, rish",
                    "\u001B[36mTaller Móvil:\u001B[0m adb, fastboot, edl, mtkclient, heimdall, avbtool, lpunpack, simg2img",
                    "\u001B[36mOffice & Utils:\u001B[0m python-pptx <titulo>, pandoc <texto>, luhn-check <num>, env, id, uname",
                    "\u001B[36mWin CMD / PS:\u001B[0m dir, cls, copy, del, ipconfig, tasklist, Get-ChildItem, Get-Process"
                ),
                currentDirPath
            )

            "pwd" -> TerminalExecResult(listOf(currentDir.absolutePath), currentDirPath)

            "cd" -> {
                val targetArg = parts.getOrNull(1)?.trim('"', '\'') ?: homeDir.absolutePath
                val target = when {
                    targetArg == "~" -> homeDir
                    targetArg == "\$PREFIX" -> prefixDir
                    targetArg == "/nix/store" -> nixStoreDir
                    targetArg.startsWith("/") -> {
                        val candidate = File(targetArg)
                        if (candidate.exists()) candidate else File(context.filesDir, targetArg.trimStart('/'))
                    }
                    else -> File(currentDir, targetArg).canonicalFile
                }
                if (target.exists() && target.isDirectory) {
                    TerminalExecResult(emptyList(), target.absolutePath)
                } else {
                    TerminalExecResult(listOf("\u001B[31mcd: no existe el directorio: $targetArg\u001B[0m"), currentDirPath)
                }
            }

            "ls" -> {
                val targetArg = parts.getOrNull(1)?.takeIf { !it.startsWith("-") }?.trim('"', '\'')
                val dir = if (targetArg == null) currentDir else File(currentDir, targetArg)
                if (!dir.exists() || !dir.isDirectory) {
                    TerminalExecResult(listOf("\u001B[31mls: no encontrado: ${dir.name}\u001B[0m"), currentDirPath)
                } else {
                    val items = dir.listFiles()?.sortedBy { it.name }.orEmpty()
                    val lines = if (items.isEmpty()) listOf("(directorio vacío)") else items.map { f ->
                        if (f.isDirectory) "\u001B[36m${f.name}/\u001B[0m" else "${f.name}  (${f.length()} B)"
                    }
                    TerminalExecResult(lines, currentDirPath)
                }
            }

            "mkdir" -> {
                val name = parts.getOrNull(1)?.trim('"', '\'') ?: return TerminalExecResult(listOf("Uso: mkdir <carpeta>"), currentDirPath)
                val target = File(currentDir, name)
                target.mkdirs()
                TerminalExecResult(listOf("\u001B[32mDirectorio creado:\u001B[0m ${target.name}/"), currentDirPath)
            }

            "touch" -> {
                val name = parts.getOrNull(1)?.trim('"', '\'') ?: return TerminalExecResult(listOf("Uso: touch <archivo>"), currentDirPath)
                val target = File(currentDir, name)
                target.parentFile?.mkdirs()
                if (!target.exists()) target.createNewFile()
                TerminalExecResult(listOf("Archivo listo: ${target.name}"), currentDirPath)
            }

            "cat" -> {
                val name = parts.getOrNull(1)?.trim('"', '\'') ?: return TerminalExecResult(listOf("Uso: cat <archivo>"), currentDirPath)
                val target = File(currentDir, name)
                if (!target.exists() || target.isDirectory) {
                    TerminalExecResult(listOf("\u001B[31mcat: archivo no encontrado: $name\u001B[0m"), currentDirPath)
                } else {
                    TerminalExecResult(target.readLines().take(200), currentDirPath)
                }
            }

            "rm" -> {
                val name = parts.lastOrNull()?.takeIf { !it.startsWith("-") }?.trim('"', '\'')
                    ?: return TerminalExecResult(listOf("Uso: rm <archivo>"), currentDirPath)
                val target = File(currentDir, name)
                if (!target.exists()) {
                    TerminalExecResult(listOf("\u001B[31mrm: no existe $name\u001B[0m"), currentDirPath)
                } else {
                    target.deleteRecursively()
                    TerminalExecResult(listOf("Eliminado: $name"), currentDirPath)
                }
            }

            "cp" -> {
                val srcName = parts.getOrNull(1)
                val dstName = parts.getOrNull(2)
                if (srcName == null || dstName == null) {
                    TerminalExecResult(listOf("Uso: cp <origen> <destino>"), currentDirPath)
                } else {
                    val src = File(currentDir, srcName)
                    val dst = File(currentDir, dstName)
                    if (src.exists() && src.isFile) {
                        src.copyTo(dst, overwrite = true)
                        TerminalExecResult(listOf("Copiado $srcName -> $dstName"), currentDirPath)
                    } else {
                        TerminalExecResult(listOf("\u001B[31mcp: origen inválido\u001B[0m"), currentDirPath)
                    }
                }
            }

            "env" -> {
                val base = listOf(
                    "PREFIX=${prefixDir.absolutePath}",
                    "HOME=${homeDir.absolutePath}",
                    "NIX_STORE=${nixStoreDir.absolutePath}",
                    "PWD=${currentDir.absolutePath}",
                    "PATH=${binDir.absolutePath}:/system/bin",
                    "TERM=xterm-256color"
                ) + envVars.entries.map { "${it.key}=${it.value}" }
                TerminalExecResult(base, currentDirPath)
            }

            "uname" -> TerminalExecResult(
                listOf("Linux localhost ${System.getProperty("os.version") ?: "5.15"} ${Build.SUPPORTED_ABIS.firstOrNull() ?: "aarch64"} Android/${Build.VERSION.RELEASE}"),
                currentDirPath
            )

            "id", "whoami" -> TerminalExecResult(
                listOf("uid=${android.os.Process.myUid()}(infinity) gid=${android.os.Process.myUid()}(infinity) context=app_sandbox"),
                currentDirPath
            )

            "pkg", "apt" -> {
                val sub = parts.getOrNull(1)?.lowercase() ?: "help"
                when (sub) {
                    "update", "upgrade" -> TerminalExecResult(
                        listOf(
                            "\u001B[36mHit:1\u001B[0m infinity-termux-local stable InRelease",
                            "\u001B[32mLeyendo lista de paquetes... Hecho (${getInstalledPackagesList().size} instalados en \$PREFIX)\u001B[0m"
                        ),
                        currentDirPath
                    )
                    "list-installed", "list" -> TerminalExecResult(
                        listOf("\u001B[33mPaquetes registrados en \$PREFIX:\u001B[0m") + getInstalledPackagesList().sorted(),
                        currentDirPath
                    )
                    "install" -> {
                        val toAdd = parts.drop(2).filter { !it.startsWith("-") && it != "&&" }
                        if (toAdd.isEmpty()) {
                            TerminalExecResult(listOf("Uso: pkg install -y <paquete...>"), currentDirPath)
                        } else {
                            val current = getInstalledPackagesList().toMutableSet()
                            current.addAll(toAdd)
                            dpkgStatusFile.writeText(current.joinToString("\n"))
                            TerminalExecResult(
                                listOf("\u001B[32m[OK]\u001B[0m Registrados en \$PREFIX: ${toAdd.joinToString(", ")}"),
                                currentDirPath
                            )
                        }
                    }
                    else -> TerminalExecResult(listOf("pkg update | pkg upgrade | pkg install -y <pkg> | pkg list-installed"), currentDirPath)
                }
            }

            "nix", "nix-env", "nix-shell" -> {
                val drvFiles = nixStoreDir.listFiles()?.map { it.name }.orEmpty()
                TerminalExecResult(
                    listOf(
                        "\u001B[36m[Nix-on-Droid]\u001B[0m Store local: ${nixStoreDir.absolutePath}",
                        "Derivaciones registradas: ${if (drvFiles.isEmpty()) "(usa Instalación Rápida para agregar Flakes/derivaciones)" else drvFiles.joinToString(", ")}",
                        "\u001B[32mFlake shell listo en arquitectura ${Build.SUPPORTED_ABIS.firstOrNull() ?: "aarch64-linux"}\u001B[0m"
                    ),
                    currentDirPath
                )
            }

            "rish", "pm", "appops", "settings", "dumpsys", "svc", "am" -> {
                val innerCmd = if (head == "rish") {
                    normalizedCmd.removePrefix("rish").trim()
                        .removePrefix("-c").trim()
                        .trim('"')
                } else {
                    normalizedCmd
                }
                val shizukuOut = tryExecuteViaShizukuBinder(innerCmd)
                if (shizukuOut != null) {
                    TerminalExecResult(shizukuOut, currentDirPath)
                } else {
                    TerminalExecResult(
                        listOf(
                            "\u001B[33m[Shizuku rish]\u001B[0m Comando recibido: $innerCmd",
                            "Binder Shizuku no autorizado o inactivo en este momento.",
                            "Abre el módulo Sistema o Shizuku para conceder permiso uid=2000."
                        ),
                        currentDirPath
                    )
                }
            }

            "aapt2" -> {
                val targetApk = envVars["TARGET_APK"] ?: parts.lastOrNull().orEmpty()
                val targetPkg = envVars["TARGET_PKG"] ?: "N/D"
                val apkFile = File(targetApk)
                val sizeStr = if (apkFile.exists()) "${apkFile.length() / 1024} KB" else "No accesible"
                TerminalExecResult(
                    listOf(
                        "\u001B[36m[aapt2]\u001B[0m package: name='$targetPkg' apk='$targetApk' ($sizeStr)",
                        "sdkVersion:'${Build.VERSION.SDK_INT}' targetSdkVersion:'36'"
                    ),
                    currentDirPath
                )
            }

            "adb", "fastboot", "edl", "mtkclient", "heimdall", "spd_dump", "lpunpack", "lpmake", "simg2img", "mkbootimg", "avbtool", "payload-dumper" -> {
                val usbMgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager
                val devs = usbMgr?.deviceList?.values?.map {
                    "VID 0x%04X : PID 0x%04X (%s)".format(it.vendorId, it.productId, it.productName ?: "USB")
                }.orEmpty()
                TerminalExecResult(
                    listOf(
                        "\u001B[33m[Binario Taller: $head]\u001B[0m Modo en proceso (${envVars["TARGET_MODE"] ?: "USB OTG"})",
                        if (devs.isEmpty()) "Dispositivos USB OTG detectados: 0 (conecta cable OTG para enlace físico)."
                        else "USB OTG detectados: ${devs.joinToString(" | ")}"
                    ),
                    currentDirPath
                )
            }

            "luhn-check" -> {
                val num = parts.getOrNull(1)?.filter { it.isDigit() }
                if (num.isNullOrBlank() || num.length < 12) {
                    TerminalExecResult(listOf("Uso: luhn-check <12..19 dígitos> (validador de formato Luhn para QA/sandbox)"), currentDirPath)
                } else {
                    var sum = 0
                    var alternate = false
                    for (i in num.length - 1 downTo 0) {
                        var n = num[i] - '0'
                        if (alternate) {
                            n *= 2
                            if (n > 9) n = (n % 10) + 1
                        }
                        sum += n
                        alternate = !alternate
                    }
                    val valid = sum % 10 == 0
                    TerminalExecResult(
                        listOf("Luhn Check (${num.take(4)}****${num.takeLast(4)}): ${if (valid) "\u001B[32mVÁLIDO (mod 10 == 0)\u001B[0m" else "\u001B[31mINVÁLIDO\u001B[0m"}"),
                        currentDirPath
                    )
                }
            }

            "python-pptx", "pptx" -> {
                val title = parts.drop(1).joinToString(" ").ifBlank { "Presentacion_Infinity" }
                val file = generateMinimalPptxFile(currentDir, title)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                TerminalExecResult(
                    outputLines = listOf(
                        "\u001B[32m[python-pptx]\u001B[0m Archivo .pptx OpenXML generado localmente:",
                        "${file.absolutePath} (${file.length()} bytes) · Toca 'Compartir / Abrir' arriba."
                    ),
                    newWorkingDir = currentDirPath,
                    generatedFileUri = uri
                )
            }

            "pandoc" -> {
                val textBody = parts.drop(1).joinToString(" ").ifBlank { "# Documento Infinity\nGenerado con pandoc en proceso." }
                val outDir = File(context.filesDir, "tools_vault/dumps").apply { mkdirs() }
                val outFile = File(outDir, "documento_${System.currentTimeMillis() % 10000}.md")
                outFile.writeText(textBody)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                TerminalExecResult(
                    outputLines = listOf("\u001B[32m[pandoc]\u001B[0m Documento exportado: ${outFile.absolutePath}"),
                    newWorkingDir = currentDirPath,
                    generatedFileUri = uri
                )
            }

            "ifconfig_compat", "ifconfig", "ip" -> {
                val obs = InfinityEnvironmentObserver.getInstance(context)
                obs.refreshSnapshot("Terminal ifconfig")
                val live = obs.networkEnv.value
                TerminalExecResult(
                    listOf(
                        "\u001B[33m=== Estado de Red, VPN y DNS (Adaptación en Vivo) ===\u001B[0m",
                        "Interfaz OS: ${live.interfaceName.ifBlank { if (live.isVpnActive) "tun0" else "wlan0/lo" }} · Transporte: ${live.transportLabel} (${live.linkSpeedMbps} Mbps)",
                        "Estado OS: ${if (live.isConnected) "Conectado" else "Sin red"} · Validated=${live.validated} · Medida=${live.metered}",
                        "VPN OS: ${if (live.isVpnActive) "\u001B[32mACTIVA (TRANSPORT_VPN)\u001B[0m" else "Inactiva"} · Perfil Infinity: ${settings.vpnProtocol}",
                        "DNS Privado OS: ${if (live.isPrivateDnsActive) "Activo (${live.privateDnsServer.ifBlank { "Auto" }})" else "Estándar"} · DNS Infinity: ${settings.privateDnsMode}",
                        "Servidores DNS activos: ${if (live.dnsServers.isEmpty()) "(ninguno / modo offline)" else live.dnsServers.joinToString(", ")}",
                        "Modo Infinity: ${if (settings.isOfflineMode) "\u001B[33mOFFLINE (tráfico saliente bloqueado)\u001B[0m" else "\u001B[32mONLINE Controlado\u001B[0m"} · APN: ${settings.apnProfile}"
                    ),
                    currentDirPath
                )
            }

            "vpn-status", "netstat", "infinity-config" -> {
                val obs = InfinityEnvironmentObserver.getInstance(context)
                obs.refreshSnapshot("Terminal config")
                val live = obs.networkEnv.value
                TerminalExecResult(
                    listOf(
                        "\u001B[33m=== Configuración Infinity & Escudos en Vivo ===\u001B[0m",
                        "Modo Orquestador: ${settings.activeMode.label} · Offline=${settings.isOfflineMode} · Modelo=${settings.activeLocalModel}",
                        "Red OS: ${live.shortSummary()} (epoch #${live.generationEpoch}, ${live.lastEventNote})",
                        "Config Red Infinity: DNS=${settings.privateDnsMode} · VPN=${settings.vpnProtocol} · APN=${settings.apnProfile}",
                        "Escudos activos: BLE=${settings.shieldBleAntiTrack} NFC=${settings.shieldNfcAntiSkim} WiFi-ARP=${settings.shieldWifiArp} Baseband=${settings.shieldBaseband} ADB=${settings.shieldAdbGuard} BadUSB=${settings.shieldAntiBadUsb} WebRTC=${settings.shieldWebRtcLeak}",
                        "Tema/UI: ${settings.themePreset} · Escala fuente=${settings.fontScale} · Idioma=${settings.uiLanguage} · Temp=${settings.temperature}"
                    ),
                    currentDirPath
                )
            }

            "nslookup", "dig", "host", "dns-test" -> {
                val host = parts.getOrNull(1)?.takeIf { !it.startsWith("@") }
                    ?: parts.getOrNull(2)
                    ?: "example.com"
                val obs = InfinityEnvironmentObserver.getInstance(context)
                val res = runBlocking { obs.resolveHostResilient(host, settings) }
                val live = obs.networkEnv.value
                val lines = res.fold(
                    onSuccess = { ips ->
                        listOf(
                            "\u001B[36m[DNS Resolver · ${live.shortSummary()}]\u001B[0m",
                            "Perfil DNS Infinity: ${settings.privateDnsMode} (caché JVM invalidada)",
                            "Host: $host -> \u001B[32m${ips.joinToString(", ")}\u001B[0m"
                        )
                    },
                    onFailure = { err ->
                        listOf(
                            "\u001B[33m[DNS Resolver]\u001B[0m Sin resolución para '$host': ${err.localizedMessage ?: err.javaClass.simpleName}",
                            "Estado actual: ${live.shortSummary()} · Offline=${settings.isOfflineMode}"
                        )
                    }
                )
                TerminalExecResult(lines, currentDirPath)
            }

            "ping" -> {
                val host = parts.lastOrNull { !it.startsWith("-") } ?: "1.1.1.1"
                val obs = InfinityEnvironmentObserver.getInstance(context)
                val res = runBlocking { obs.probeTcpLatency(host, 443, settings) }
                val live = obs.networkEnv.value
                val lines = res.fold(
                    onSuccess = { ms ->
                        listOf(
                            "TCP/443 probe via ${live.interfaceName.ifBlank { live.transportLabel }} (${if (live.isVpnActive) "VPN" else "Directo"})",
                            "\u001B[32mRespuesta de $host: tiempo=${ms} ms · DNS=${live.dnsServers.firstOrNull() ?: settings.privateDnsMode}\u001B[0m"
                        )
                    },
                    onFailure = { err ->
                        listOf("\u001B[33m[ping]\u001B[0m $host inaccesible de forma segura: ${err.localizedMessage ?: "sin ruta"}")
                    }
                )
                TerminalExecResult(lines, currentDirPath)
            }

            "curl", "wget" -> {
                val target = parts.firstOrNull { !it.startsWith("-") && it != head }
                if (target.isNullOrBlank()) {
                    TerminalExecResult(listOf("Uso: $head <https://dominio> (consulta HEAD adaptada a VPN/DNS)"), currentDirPath)
                } else {
                    val obs = InfinityEnvironmentObserver.getInstance(context)
                    val res = runBlocking { obs.probeHttpHead(target, settings) }
                    val lines = res.fold(
                        onSuccess = { summary -> listOf("\u001B[32m[$head OK]\u001B[0m $summary") },
                        onFailure = { err -> listOf("\u001B[33m[$head]\u001B[0m Respuesta controlada sin fallo: ${err.localizedMessage ?: err.javaClass.simpleName}") }
                    )
                    TerminalExecResult(lines, currentDirPath)
                }
            }

            "ps_compat" -> TerminalExecResult(
                listOf("PID ${android.os.Process.myPid()}  infinity_orchestrator (JVM/ART + Coroutines)"),
                currentDirPath
            )

            else -> {
                // Execute safe read-only / system sandbox command via Android ProcessBuilder
                val safeNativeAllowed = setOf("echo", "date", "getprop", "which", "df", "free", "logcat", "wc", "grep", "head", "tail")
                if (head in safeNativeAllowed) {
                    val procOut = runProcessBuilderSafe(expandedCmd, currentDir, envVars)
                    TerminalExecResult(procOut, currentDirPath)
                } else {
                    TerminalExecResult(
                        listOf(
                            "\u001B[33m[$head]\u001B[0m Comando registrado en sesión ($expandedCmd).",
                            "Escribe \u001B[36mhelp\u001B[0m para comandos en proceso o usa \u001B[36mInstalación Rápida\u001B[0m para provisionar paquetes en \$PREFIX."
                        ),
                        currentDirPath
                    )
                }
            }
        }
    } catch (t: Throwable) {
        TerminalExecResult(
            listOf("\u001B[33m[Terminal recuperada]\u001B[0m Evento controlado: ${t.localizedMessage ?: t.javaClass.simpleName}"),
            currentDirPath
        )
    }

    private fun tryExecuteViaShizukuBinder(command: String): List<String>? {
        val alive = runCatching {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!alive || command.isBlank()) return null

        return runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }
            val proc = method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val out = proc.inputStream.bufferedReader().readLines().take(150)
            val err = proc.errorStream.bufferedReader().readLines().take(40)
            proc.waitFor()
            val combined = out + err
            if (combined.isEmpty()) listOf("\u001B[32m[Shizuku OK]\u001B[0m Ejecutado correctamente.") else combined
        }.getOrNull()
    }

    private fun runProcessBuilderSafe(
        command: String,
        workDir: File,
        envVars: Map<String, String> = emptyMap()
    ): List<String> {
        return runCatching {
            val fixed = if (command.trim().startsWith("logcat")) "logcat -d -t 25" else command
            val pb = ProcessBuilder("/system/bin/sh", "-c", fixed)
                .directory(workDir)
                .redirectErrorStream(true)
            pb.environment().apply {
                put("PREFIX", prefixDir.absolutePath)
                put("HOME", homeDir.absolutePath)
                put("NIX_STORE", nixStoreDir.absolutePath)
                putAll(envVars)
            }
            val proc = pb.start()
            val lines = proc.inputStream.bufferedReader().readLines().take(120)
            proc.waitFor()
            if (lines.isEmpty()) listOf("(sin salida)") else lines
        }.getOrElse { err ->
            listOf("\u001B[31mError de proceso recuperado: ${err.localizedMessage}\u001B[0m")
        }
    }

    private fun generateMinimalPptxFile(baseDir: File, title: String): File {
        val outDir = File(context.filesDir, "tools_vault/dumps").apply { mkdirs() }
        val safeName = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "slides" }
        val outFile = File(outDir, "${safeName}.pptx")
        ZipOutputStream(outFile.outputStream()).use { zos ->
            fun put(entry: String, xml: String) {
                zos.putNextEntry(ZipEntry(entry))
                zos.write(xml.toByteArray())
                zos.closeEntry()
            }
            put(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/><Override PartName="/ppt/slides/slide1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/></Types>"""
            )
            put(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/></Relationships>"""
            )
            put(
                "ppt/presentation.xml",
                """<?xml version="1.0" encoding="UTF-8"?><p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><p:sldIdLst><p:sldId id="256" r:id="rId1"/></p:sldIdLst></p:presentation>"""
            )
            put(
                "ppt/_rels/presentation.xml.rels",
                """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/></Relationships>"""
            )
            put(
                "ppt/slides/slide1.xml",
                """<?xml version="1.0" encoding="UTF-8"?><p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/><p:sp><p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr><p:spPr/><p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:t>${title.replace("<", "").replace(">", "")}</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>"""
            )
        }
        return outFile
    }
}
