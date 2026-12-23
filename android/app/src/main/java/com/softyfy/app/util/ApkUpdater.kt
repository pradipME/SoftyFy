package com.softyfy.app.util

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Downloads a signed release APK and hands it to Android's package installer. */
object ApkUpdater {
    const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    const val DEFAULT_APK_URL =
        "https://github.com/pradipME/SoftyFy/releases/latest/download/SoftyFy-native.apk"

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Never let a stale release asset silently downgrade an installed app. */
    fun isNewerVersion(downloadedVersionCode: Long, installedVersionCode: Long): Boolean =
        downloadedVersionCode > installedVersionCode

    fun openInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
        )
    }

    suspend fun downloadAndOpenInstaller(
        context: Context,
        apkUrl: String,
        onProgress: suspend (String) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            val downloads = context.getSystemService(DownloadManager::class.java)
                ?: throw IOException("Android download service is unavailable")
            val apkName = "SoftyFy-update-${System.currentTimeMillis()}.apk"
            val apkFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), apkName)
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("SoftyFy update")
                .setDescription("Downloading the latest SoftyFy app")
                .setMimeType(APK_MIME_TYPE)
                .setAllowedOverMetered(true)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(
                    context,
                    Environment.DIRECTORY_DOWNLOADS,
                    apkName,
                )
            val downloadId = downloads.enqueue(request)

            while (true) {
                val query = DownloadManager.Query().setFilterById(downloadId)
                val cursor = downloads.query(query)
                if (cursor == null || !cursor.moveToFirst()) throw IOException("Update download was interrupted")
                val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                cursor.close()

                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> break
                    DownloadManager.STATUS_FAILED -> throw IOException("Update download failed (code $reason)")
                    else -> {
                        val progress = if (total > 0L) "Downloading update… ${downloaded * 100 / total}%" else "Downloading update…"
                        withContext(Dispatchers.Main) { onProgress(progress) }
                    }
                }
                delay(500L)
            }

            // GitHub Releases latest can lag behind version.json. Verify the
            // downloaded APK is actually newer before opening the installer.
            val downloadedInfo = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
                ?: throw IOException("Downloaded update could not be read")
            val installedInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val downloadedCode = PackageInfoCompat.getLongVersionCode(downloadedInfo)
            val installedCode = PackageInfoCompat.getLongVersionCode(installedInfo)
            if (!isNewerVersion(downloadedCode, installedCode)) {
                apkFile.delete()
                throw IOException(
                    "Latest release APK (v${downloadedInfo.versionName}) is not newer than " +
                        "installed version ${installedInfo.versionName}. Skipping downgrade.",
                )
            }

            val apkUri = downloads.getUriForDownloadedFile(downloadId)
                ?: throw IOException("Downloaded APK could not be opened")
            withContext(Dispatchers.Main) {
                onProgress("Download complete. Opening Android installer…")
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(apkUri, APK_MIME_TYPE)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}
