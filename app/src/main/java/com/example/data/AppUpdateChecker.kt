package com.example.data

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val latestVersionName: String,
    val latestTag: String,
    val apkDownloadUrl: String,
    val releasePageUrl: String,
    val releaseNotes: String,
    val isUpdateAvailable: Boolean
)

sealed interface UpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

object AppUpdateChecker {
    private const val REPO_OWNER = "Waseem9828"
    private const val REPO_NAME = "Prayer-time"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NamazTimeAndroid/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val hint = when (response.code) {
                        404 -> "No published release yet (make sure repo is public)."
                        403 -> "GitHub API rate limit reached or repo is private."
                        else -> "Could not check updates (HTTP ${response.code})."
                    }
                    return@withContext UpdateCheckResult.Failed(hint)
                }

                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val tag = json.optString("tag_name").trim()
                val latestVer = tag.removePrefix("v").removePrefix("V").trim()
                val pageUrl = json.optString("html_url", "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest")
                val notes = json.optString("body").trim()

                var apkUrl = ""
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            break
                        }
                    }
                }

                val remoteNewer = isRemoteVersionNewer(latestVer, BuildConfig.VERSION_NAME) ||
                    extractVersionCodeFromNotes(notes)?.let { it > BuildConfig.VERSION_CODE } == true

                if (remoteNewer && (apkUrl.isNotBlank() || pageUrl.isNotBlank())) {
                    UpdateCheckResult.Available(
                        AppUpdateInfo(
                            latestVersionName = latestVer.ifBlank { tag },
                            latestTag = tag,
                            apkDownloadUrl = apkUrl,
                            releasePageUrl = pageUrl,
                            releaseNotes = notes,
                            isUpdateAvailable = true
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
            }
        } catch (_: Exception) {
            UpdateCheckResult.Failed("Check internet connection and try again.")
        }
    }

    private fun extractVersionCodeFromNotes(notes: String): Int? {
        val match = Regex("""versionCode\s+(\d+)""").find(notes)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun isRemoteVersionNewer(remote: String, current: String): Boolean {
        val rParts = remote.split(".").mapNotNull { it.toIntOrNull() }
        val cParts = current.split(".").mapNotNull { it.toIntOrNull() }
        if (rParts.isEmpty() || cParts.isEmpty()) return false
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    fun downloadAndInstallApk(context: Context, info: AppUpdateInfo) {
        val url = info.apkDownloadUrl.ifBlank {
            openInBrowser(context, info.releasePageUrl)
            return
        }
        try {
            val dm = context.getSystemService(DownloadManager::class.java) ?: run {
                openInBrowser(context, url)
                return
            }
            val fileName = "Namaz-Time-${info.latestTag.ifBlank { "update" }}.apk"
            val req = DownloadManager.Request(Uri.parse(url))
                .setTitle("Namaz Time ${info.latestTag}")
                .setDescription("Downloading update APK…")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)

            val downloadId = dm.enqueue(req)

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    val finishedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                    if (finishedId != downloadId) return
                    runCatching { ctx.applicationContext.unregisterReceiver(this) }
                    val apkUri = dm.getUriForDownloadedFile(downloadId) ?: return
                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(apkUri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { ctx.startActivity(installIntent) }
                }
            }

            val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.registerReceiver(
                    context.applicationContext,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_EXPORTED
                )
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.applicationContext.registerReceiver(receiver, filter)
            }
        } catch (_: Exception) {
            openInBrowser(context, url)
        }
    }

    fun openInBrowser(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
