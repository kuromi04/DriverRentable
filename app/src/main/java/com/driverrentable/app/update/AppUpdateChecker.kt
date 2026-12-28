package com.driverrentable.app.update

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AppUpdateChecker {

    private const val VERSION_URL =
        "https://kuromi04.github.io/DriverRentable/version.json"

    fun checkForUpdates(activity: AppCompatActivity) {
        activity.lifecycleScope.launch {
            val info = fetchRemoteVersion() ?: return@launch
            val currentCode = getCurrentVersionCode(activity)
            if (info.versionCode > currentCode && !activity.isFinishing && !activity.isDestroyed) {
                showUpdateDialog(activity, info)
            }
        }
    }

    private suspend fun fetchRemoteVersion(): RemoteVersion? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(VERSION_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                useCaches = false
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                return@withContext null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val json = JSONObject(body)
            RemoteVersion(
                versionCode = json.optInt("versionCode", 0),
                versionName = json.optString("versionName", ""),
                changelog = json.optString("changelog", "Hay mejoras y correcciones disponibles."),
                downloadUrl = json.optString(
                    "downloadUrl",
                    "https://github.com/kuromi04/DriverRentable/releases/latest"
                )
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun getCurrentVersionCode(activity: AppCompatActivity): Long {
        val pkgInfo = activity.packageManager.getPackageInfo(activity.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
    }

    private fun showUpdateDialog(activity: AppCompatActivity, info: RemoteVersion) {
        AlertDialog.Builder(activity)
            .setTitle("Nueva versión disponible (v${info.versionName})")
            .setMessage(info.changelog)
            .setPositiveButton("Descargar") { _, _ ->
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl))
                activity.startActivity(intent)
            }
            .setNegativeButton("Más tarde", null)
            .show()
    }

    private data class RemoteVersion(
        val versionCode: Int,
        val versionName: String,
        val changelog: String,
        val downloadUrl: String
    )
}
