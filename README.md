# Infinity APK

Aplicación Android nativa del ecosistema Infinity. El proyecto contiene código Kotlin/Jetpack Compose y componentes de interfaz, datos, servicios y módulos de IA. Esta guía documenta la compilación del código fuente; no afirma que todos los servicios externos estén configurados o activos.

## Requisitos
- Android Studio y JDK 17.
- Android SDK Platform 36 y Build Tools 36.
- Gradle según `gradle/wrapper/gradle-wrapper.properties`.
- Conexión a Internet para dependencias.

## Compilar
Si existe el wrapper completo:
```bash
chmod +x gradlew
./gradlew clean assembleDebug
./gradlew test
./gradlew lint
``
Si falta `gradlew` o `gradle-wrapper.jar`, regenera el wrapper en Android Studio o usa Gradle compatible con la versión declarada.
APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Configuración y seguridad
No incluyas claves, tokens, archivos de servicio ni keystores en Git. Usa archivos locales ignorados por Git o GitHub Actions Secrets. Comprueba los endpoints y permisos configurados antes de ejecutar módulos que dependan de servicios externos.

## Inventario
Revisa `app/src/main`, `app/build.gradle.kts`, `gradle/libs.versions.toml` y `app/src/test` para dependencias, módulos y pruebas. Ejecuta la app en dispositivo real para validar permisos, servicios en segundo plano y compatibilidad.
