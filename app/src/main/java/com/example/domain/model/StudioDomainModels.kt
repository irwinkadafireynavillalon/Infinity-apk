package com.example.domain.model

enum class StudioSection(val title: String) {
    KERNEL("Núcleo & Autónomo"),
    PROJECTS("Proyectos"),
    IDE("IDE & Iconos"),
    QA_SANDBOX("AST & Logcat"),
    BUILD("Compilar APK/AAB"),
    MODELS_MCP("IA Local & MCP"),
    HARDWARE("Hardware & RAM"),
    WORKSPACE_APPS("Workspace & Apps"),
    THEMES_ACCOUNT("Temas & Cuenta"),
    NETWORK("Red & Escudos")
}

enum class ProjectTemplate(val label: String, val description: String, val defaultPackageSuffix: String) {
    SCRATCH("Desde Cero", "Arquitectura limpia MVVM + Compose + Room", "cleanapp"),
    ECOMMERCE("E-Commerce & Pagos", "Catálogo, carrito, checkout y recibos", "shoppay"),
    SECURITY_SUITE("Suite de Seguridad y Red", "Auditoría local, escudos y registros", "secsuite"),
    SAAS_AUTOMATION("Plataforma SaaS + Automatización", "Flujos WorkManager, métricas y panel", "saasflow"),
    DIGITAL_WALLET_POS("Billetera Digital / POS", "Cobros QR, ledger SQLite y arqueo", "walletpos")
}

enum class ProjectEngine(val label: String) {
    ANDROID_KOTLIN_COMPOSE("Android Nativo (Kotlin + Compose + Gradle)"),
    DUAL_MULTIPLATFORM("Multiplataforma Dual (KMP Shared)"),
    PWA_HYBRID("Web Progresiva Empaquetada")
}

enum class SdkModuleOption(
    val id: String,
    val label: String,
    val gradleLine: String
) {
    COMPOSE_M3("compose_m3", "Jetpack Compose + Material 3", "implementation(libs.androidx.compose.material3)"),
    NAV_ROOM_WORK("nav_room_work", "Navigation, Room, Lifecycle, Coroutines & WorkManager", "implementation(libs.androidx.room.ktx)\nimplementation(libs.androidx.work.runtime.ktx)"),
    NDK_SIGN("ndk_sign", "Puente Nativo C/C++ (NDK) + Firma V2/V3", "externalNativeBuild { cmake { path = file(\"src/main/cpp/CMakeLists.txt\") } }"),
    NETWORK_KTOR("network_ktor", "Capa de Red Opcional (Retrofit2 / Ktor)", "implementation(libs.retrofit)"),
    CLOUD_SYNC("cloud_sync", "Persistencia Local / Sync Cloud Opcional", "implementation(libs.androidx.datastore.preferences)"),
    AST_REPAIR("ast_repair", "Núcleo Auto-Reparación y Linter AST", "// Studio AST Self-Healing Analyzer enabled"),
    CAMERAX_SENSORS("camerax_sensors", "CámaraX y Sensores Nativos Android", "implementation(libs.androidx.camera.camera2)")
}

enum class LogLevel(val label: String) {
    VERBOSE("Verbose"),
    DEBUG("Debug"),
    INFO("Info"),
    WARN("Warning"),
    ERROR("Error"),
    FATAL("Fatal"),
    NET("Red")
}

data class StudioLogEntry(
    val id: String,
    val timestamp: String,
    val level: LogLevel,
    val tag: String,
    val packageName: String = "com.example",
    val message: String,
    val affectedFileName: String? = null
)

data class AuditIssue(
    val id: String,
    val fileId: String,
    val fileName: String,
    val lineNumber: Int,
    val severity: String,
    val description: String,
    val originalSnippet: String,
    val patchedSnippet: String
)

enum class StageStatus {
    PENDING,
    RUNNING,
    PASSED,
    WARNING
}

data class BuildStageState(
    val index: Int,
    val title: String,
    val status: StageStatus = StageStatus.PENDING,
    val durationMs: Long = 0L,
    val detail: String = ""
)

data class PromptVaultItem(
    val id: String,
    val title: String,
    val category: String,
    val promptText: String,
    val schematicJson: String
)

data class MetallicThemePreset(
    val id: String,
    val title: String,
    val primaryHex: String,
    val secondaryHex: String,
    val accentHex: String,
    val backgroundHex: String,
    val surfaceHex: String,
    val cardHex: String,
    val borderHex: String,
    val textHex: String,
    val textSecondaryHex: String
)

data class InProcessSkill(
    val id: String,
    val name: String,
    val description: String,
    val schemaTag: String
)

data class McpToolDefinition(
    val id: String,
    val name: String,
    val description: String,
    val defaultParamHint: String
)

data class HardwareTelemetry(
    val totalRamMb: Long,
    val availRamMb: Long,
    val artHeapUsedMb: Long,
    val artHeapMaxMb: Long,
    val nativeHeapMb: Long,
    val internalCacheKb: Long,
    val codeCacheKb: Long,
    val externalCacheKb: Long,
    val l2DiskCacheKb: Long,
    val zramTotalMb: Long,
    val zramFreeMb: Long,
    val freeStorageMb: Long,
    val workspaceSizeKb: Long,
    val cpuCores: Int,
    val thermalCelsius: String,
    val activeModelName: String
)

data class InstalledAppEntry(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val apkSizeMb: Float,
    val riskLabel: String
)

data class WorkspaceEntry(
    val name: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

object StudioCatalog {
    val metallicThemes = listOf(
        MetallicThemePreset(
            id = "ORO_METALICO",
            title = "Oro Metálico",
            primaryHex = "#FFD400",
            secondaryHex = "#C5CAD6",
            accentHex = "#22C55E",
            backgroundHex = "#0C0910",
            surfaceHex = "#15101D",
            cardHex = "#231B30",
            borderHex = "#2E2440",
            textHex = "#F5F2FA",
            textSecondaryHex = "#9F96B5"
        ),
        MetallicThemePreset(
            id = "PLATA_TITANIO",
            title = "Plata Titanio",
            primaryHex = "#D8DFE9",
            secondaryHex = "#E5B800",
            accentHex = "#38BDF8",
            backgroundHex = "#12141A",
            surfaceHex = "#1B1F29",
            cardHex = "#252B38",
            borderHex = "#3F485E",
            textHex = "#F8FAFC",
            textSecondaryHex = "#AEB8CB"
        ),
        MetallicThemePreset(
            id = "CIAN_NEON",
            title = "Cian Neón",
            primaryHex = "#00F0B5",
            secondaryHex = "#FFD400",
            accentHex = "#38BDF8",
            backgroundHex = "#070B14",
            surfaceHex = "#0F1726",
            cardHex = "#152238",
            borderHex = "#1E3A5F",
            textHex = "#E6F4FF",
            textSecondaryHex = "#8CA8C8"
        ),
        MetallicThemePreset(
            id = "OBSIDIANA_OSCURA",
            title = "Obsidiana Oscura",
            primaryHex = "#E5B800",
            secondaryHex = "#A78BFA",
            accentHex = "#34D399",
            backgroundHex = "#050507",
            surfaceHex = "#0D0D12",
            cardHex = "#16161F",
            borderHex = "#272736",
            textHex = "#FAFAFA",
            textSecondaryHex = "#A1A1AA"
        ),
        MetallicThemePreset(
            id = "BLANCO_TECNICO",
            title = "Blanco Técnico",
            primaryHex = "#9A6B00",
            secondaryHex = "#475569",
            accentHex = "#0F766E",
            backgroundHex = "#F3F4F6",
            surfaceHex = "#FFFFFF",
            cardHex = "#E5E7EB",
            borderHex = "#CBD5E1",
            textHex = "#0F172A",
            textSecondaryHex = "#475569"
        ),
        MetallicThemePreset(
            id = "ALTO_CONTRASTE",
            title = "Alto Contraste",
            primaryHex = "#FFEE00",
            secondaryHex = "#00FFFF",
            accentHex = "#00FF66",
            backgroundHex = "#000000",
            surfaceHex = "#0B0B0B",
            cardHex = "#141414",
            borderHex = "#FFFFFF",
            textHex = "#FFFFFF",
            textSecondaryHex = "#E5E7EB"
        ),
        MetallicThemePreset(
            id = "VIOLETA_NEON",
            title = "Violeta Neón",
            primaryHex = "#9D4EDD",
            secondaryHex = "#FFD400",
            accentHex = "#38BDF8",
            backgroundHex = "#090710",
            surfaceHex = "#130E20",
            cardHex = "#1D1531",
            borderHex = "#4C2885",
            textHex = "#F5EEFF",
            textSecondaryHex = "#B4A2D8"
        ),
        MetallicThemePreset(
            id = "AZUL_ELECTRICO",
            title = "Azul Eléctrico",
            primaryHex = "#38BDF8",
            secondaryHex = "#FFD400",
            accentHex = "#818CF8",
            backgroundHex = "#050A14",
            surfaceHex = "#0B1526",
            cardHex = "#11203B",
            borderHex = "#1E3A6E",
            textHex = "#EFF6FF",
            textSecondaryHex = "#93C5FD"
        ),
        MetallicThemePreset(
            id = "ESMERALDA_QUANTICA",
            title = "Esmeralda Quántica",
            primaryHex = "#10B981",
            secondaryHex = "#D4AF37",
            accentHex = "#22D3EE",
            backgroundHex = "#040D0A",
            surfaceHex = "#0A1B15",
            cardHex = "#112921",
            borderHex = "#1F4D3D",
            textHex = "#ECFDF5",
            textSecondaryHex = "#86EFAC"
        ),
        MetallicThemePreset(
            id = "CARMESI_SOLAR",
            title = "Carmesí Solar",
            primaryHex = "#F43F5E",
            secondaryHex = "#FBBF24",
            accentHex = "#FB7185",
            backgroundHex = "#12060A",
            surfaceHex = "#1E0B12",
            cardHex = "#2B101A",
            borderHex = "#5E1C31",
            textHex = "#FFF1F2",
            textSecondaryHex = "#FDA4AF"
        )
    )

    val promptVault = listOf(
        PromptVaultItem(
            id = "chat_inference",
            title = "Conversación e Inferencia + Historial",
            category = "IA Local",
            promptText = "Genera pantallas de conversación IA en proceso con streaming Flow e historial en Room.",
            schematicJson = """{"screens":["InferenceChatScreen","SessionHistoryScreen","ModelConfigScreen"],"entities":["ChatSession","ChatMessage"],"permissions":["RECORD_AUDIO"]}"""
        ),
        PromptVaultItem(
            id = "hw_telemetry",
            title = "Panel Telemetría Hardware & Sensores",
            category = "Hardware",
            promptText = "Genera tablero de telemetría en tiempo real con RAM, CPU térmica y sensores Android.",
            schematicJson = """{"screens":["TelemetryDashboard","ThermalGraphScreen","RamShieldScreen"],"entities":["MetricSnapshot"],"permissions":[]}"""
        ),
        PromptVaultItem(
            id = "service_boot",
            title = "Servicio Persistente & BootReceiver",
            category = "Segundo Plano",
            promptText = "Genera arquitectura con Foreground Service, WorkManager y receptor de arranque BootReceiver.",
            schematicJson = """{"screens":["ServiceWatchdogScreen","ScheduledAuditScreen"],"entities":["WorkerTaskLog"],"permissions":["FOREGROUND_SERVICE","RECEIVE_BOOT_COMPLETED"]}"""
        ),
        PromptVaultItem(
            id = "files_xml_usb",
            title = "Gestor Local + Parser XML/JSON + USB OTG",
            category = "Utilidades",
            promptText = "Genera gestor de archivos en filesDir, parser XML/JSON nativo y detector USB OTG.",
            schematicJson = """{"screens":["LocalFilesScreen","XmlJsonParserScreen","UsbOtgInspectorScreen"],"entities":["ParsedDocument"],"permissions":[]}"""
        )
    )

    val inProcessSkills = listOf(
        InProcessSkill("skill_kotlin_ast", "Kotlin AST & Refactor", "Detección de NPE, fugas de Context, hilos bloqueantes y parches", "AST/Linter"),
        InProcessSkill("skill_compose_ui", "Jetpack Compose M3", "Síntesis de pantallas adaptativas, insets y temas metálicos", "UI/Compose"),
        InProcessSkill("skill_room_sql", "Room & DataStore Local", "Inspección de tablas SQLite, migraciones y respaldos JSON", "Persistencia"),
        InProcessSkill("skill_aapt_dex", "Empaquetado APK/AAB", "Generación de recursos R, DEX y firma SHA-256 sin PC", "Build Engine"),
        InProcessSkill("skill_sec_audit", "Auditoría Cero-Puertos", "Verificación estricta sin sockets, HTTP ni permisos invasivos", "Seguridad")
    )

    val mcpTools = listOf(
        McpToolDefinition("mcp_list_tree", "project.tree", "Lista el árbol completo de archivos del proyecto activo en filesDir y Room", "Filtro opcional (ej: .kt)"),
        McpToolDefinition("mcp_grep_project", "project.search", "Busca un símbolo o texto exacto en todos los archivos del proyecto", "Texto a buscar (ej: ViewModel)"),
        McpToolDefinition("mcp_ast_lint", "analyzer.ast_lint", "Ejecuta el analizador AST sobre sintaxis, permisos, fugas y UI Thread", "Sin parámetro"),
        McpToolDefinition("mcp_room_schema", "database.inspect_room", "Inspecciona conteo y esquema actual de tablas Room SQLite", "Sin parámetro"),
        McpToolDefinition("mcp_diag_ram", "system.diagnostics", "Consulta RAM libre, ART Heap, ZRAM y almacenamiento interno", "Sin parámetro")
    )

    val sensitiveAppOps = listOf(
        "Cámara",
        "Ubicación",
        "Micrófono",
        "Almacenamiento",
        "Sensores corporales",
        "Portapapeles",
        "Inicio automático",
        "Wake Locks",
        "Superposición"
    )
}
