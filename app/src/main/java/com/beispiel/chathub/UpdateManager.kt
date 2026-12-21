package com.beispiel.chathub

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object UpdateManager {
    private const val REPO_API = "https://api.github.com/repos/liondobai11-byte/LMail/releases/latest"

    fun getCurrentVersion(activity: Activity): String {
        return try {
            activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    fun checkForUpdates(activity: Activity, manual: Boolean = true) {
        val currentVersion = getCurrentVersion(activity)
        Thread {
            try {
                val conn = (URL(REPO_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val code = conn.responseCode
                if (code != 200) {
                    if (manual) {
                        activity.runOnUiThread {
                            Toast.makeText(activity, "Noch kein GitHub-Release gefunden ($code)", Toast.LENGTH_SHORT).show()
                        }
                    }
                    return@Thread
                }

                val body = conn.inputStream.bufferedReader().readText()
                val json = JSONObject(body)
                val latestTag = json.optString("tag_name", "").removePrefix("v").trim()
                val releaseUrl = json.optString("html_url", "https://github.com/liondobai11-byte/LMail/releases")

                activity.runOnUiThread {
                    if (latestTag.isNotEmpty() && isNewer(latestTag, currentVersion)) {
                        AlertDialog.Builder(activity)
                            .setTitle("Update verfügbar: v$latestTag")
                            .setMessage("Installiert: v$currentVersion\nNeu: v$latestTag\n\nSoll die Release-Seite im Browser geöffnet werden?")
                            .setPositiveButton("Herunterladen") { _, _ ->
                                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl)))
                            }
                            .setNegativeButton("Später", null)
                            .show()
                    } else if (manual) {
                        Toast.makeText(activity, "LMail v$currentVersion ist aktuell!", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                if (manual) {
                    activity.runOnUiThread {
                        Toast.makeText(activity, "Update-Prüfung fehlgeschlagen", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }.start()
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.toIntOrNull() ?: 0 }
        val max = maxOf(r.size, l.size)
        for (i in 0 until max) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }
}
