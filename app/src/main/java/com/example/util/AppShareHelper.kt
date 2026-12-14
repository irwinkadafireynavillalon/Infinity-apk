package com.example.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object AppShareHelper {
    const val PUBLIC_APP_URL = "https://ais-pre-t6gdr7marrminv3jwe5i5n-18373113044.us-east1.run.app"

    fun prepareSelfApkFile(context: Context): Result<File> = runCatching {
        val sourcePath = context.applicationInfo?.sourceDir
            ?.takeIf { it.isNotBlank() }
            ?: error("Ruta del APK instalado no disponible")
        val sourceFile = File(sourcePath)
        require(sourceFile.exists() && sourceFile.isFile) {
            "No se encontró el archivo APK base en $sourcePath"
        }
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val destApk = File(exportsDir, "Infinity_AOS.apk")
        sourceFile.copyTo(destApk, overwrite = true)
        destApk
    }

    fun buildApkShareIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Infinity AOS (.apk)")
            putExtra(
                Intent.EXTRA_TEXT,
                "Instala Infinity AOS o ábrelo en AI Studio: $PUBLIC_APP_URL"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildAppLinkShareIntent(url: String = PUBLIC_APP_URL): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Infinity AOS")
            putExtra(
                Intent.EXTRA_TEXT,
                "Prueba Infinity AOS en Google AI Studio / Android: $url"
            )
        }
    }

    fun shareInstalledApk(context: Context): Result<File> = runCatching {
        val apkFile = prepareSelfApkFile(context).getOrThrow()
        val intent = Intent.createChooser(
            buildApkShareIntent(context, apkFile),
            "Compartir APK de Infinity"
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        apkFile
    }

    fun shareAppLink(context: Context, url: String = PUBLIC_APP_URL): Result<Unit> = runCatching {
        val intent = Intent.createChooser(
            buildAppLinkShareIntent(url),
            "Compartir enlace de Infinity"
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun shareLocalFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String
    ): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
