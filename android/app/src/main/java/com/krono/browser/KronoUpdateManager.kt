package com.krono.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.krono.browser.core.downloader.KronoDownloadEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class KronoReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String,
    val sha256Hex: String? = null,
)

data class KronoUpdateState(
    val currentVersion: String = "0.4.0",
    val isChecking: Boolean = false,
    val availableUpdate: KronoReleaseInfo? = null,
    val activeDownloadTaskId: String? = null,
    val readyToInstallApkPath: String? = null,
    val statusMessage: String? = null,
    val bannerDismissed: Boolean = false,
)

/**
 * Lightweight In-App Updater connected directly to GitHub Releases (`nelson-siebi/krono-browser`).
 * - Auto-detects the exact CPU ABI (`arm64-v8a` / `armeabi-v7a` / `x86_64`)
 * - Downloads the update APK via Krono's own multi-segment IDM engine (with live notification & ETA)
 * - Launches the native Android APK installer via FileProvider as soon as the download completes
 */
class KronoUpdateManager(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val currentVer: String = resolveCurrentVersion(appContext)

    private val _state = MutableStateFlow(KronoUpdateState(currentVersion = currentVer))
    val state: StateFlow<KronoUpdateState> = _state.asStateFlow()

    @Volatile
    private var pendingInstallApkPath: String? = null

    fun resumePendingInstallIfPermitted(context: Context) {
        val pending = pendingInstallApkPath ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()) {
            pendingInstallApkPath = null
            installDownloadedApk(context, pending)
        }
    }

    fun dismissBanner() {
        _state.update { it.copy(bannerDismissed = true) }
    }

    fun checkForUpdates(userInitiated: Boolean = false) {
        if (_state.value.isChecking) return
        _state.update {
            it.copy(
                isChecking = true,
                statusMessage = if (userInitiated) "Vérification des mises à jour sur GitHub…" else it.statusMessage,
            )
        }

        scope.launch {
            try {
                val latest = fetchLatestRelease()
                if (latest != null && isNewerVersion(latest.versionName, currentVer)) {
                    _state.update {
                        it.copy(
                            isChecking = false,
                            availableUpdate = latest,
                            bannerDismissed = false,
                            statusMessage = "Nouvelle version ${latest.tagName} disponible !",
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            isChecking = false,
                            availableUpdate = null,
                            statusMessage = if (userInitiated) "Krono v$currentVer est déjà à jour." else null,
                        )
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isChecking = false,
                        statusMessage = if (userInitiated) "Impossible de vérifier : ${e.message ?: "hors ligne"}" else null,
                    )
                }
            }
        }
    }

    fun startUpdateDownload(downloadEngine: KronoDownloadEngine): String? {
        val update = _state.value.availableUpdate ?: return null
        // Always use a single verified stream (requestedSegments = 1) for APK updates to guarantee zero corruption
        val taskId = downloadEngine.enqueue(
            rawUrl = update.apkDownloadUrl,
            requestedSegments = 1,
            customFileName = "Krono-${update.tagName}-${preferredAbiTag()}.apk",
        )
        if (taskId != null) {
            _state.update {
                it.copy(
                    activeDownloadTaskId = taskId,
                    readyToInstallApkPath = null,
                    statusMessage = "Téléchargement de ${update.tagName} en cours (enregistré dans Téléchargements/Krono)…",
                )
            }
        }
        return taskId
    }

    fun onDownloadCompleted(taskId: String, outputPath: String) {
        if (_state.value.activeDownloadTaskId == taskId) {
            _state.update {
                it.copy(
                    activeDownloadTaskId = null,
                    readyToInstallApkPath = outputPath,
                    statusMessage = "Mise à jour téléchargée et prête à installer !",
                )
            }
        }
    }

    fun installDownloadedApk(context: Context, apkPath: String) {
        val file = File(apkPath)
        val expectedBytes = _state.value.availableUpdate?.apkSizeBytes ?: 0L
        val expectedSha256 = _state.value.availableUpdate?.sha256Hex
        if (!file.exists() || !isValidApkFile(file, expectedBytes, expectedSha256)) {
            pendingInstallApkPath = null
            Toast.makeText(
                context,
                "Fichier APK incomplet ou corrompu (vérification d’intégrité échouée). Relance le téléchargement.",
                Toast.LENGTH_LONG,
            ).show()
            _state.update { it.copy(readyToInstallApkPath = null) }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            pendingInstallApkPath = apkPath
            Toast.makeText(
                context,
                "Autorise Krono à installer des mises à jour : l’installation reprendra automatiquement au retour.",
                Toast.LENGTH_LONG,
            ).show()
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(settingsIntent) }
            return
        }

        pendingInstallApkPath = null
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        }.onFailure {
            Toast.makeText(context, "Impossible de lancer l'installateur Android.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isValidApkFile(file: File, expectedBytes: Long, expectedSha256: String?): Boolean {
        if (file.length() < 10L * 1024L * 1024L) return false
        if (expectedBytes > 0L && kotlin.math.abs(file.length() - expectedBytes) > 64 * 1024L) return false
        val validZipHeader = runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                input.read(header) == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
        if (!validZipHeader) return false
        if (!expectedSha256.isNullOrBlank()) {
            val actualSha = computeSha256Hex(file) ?: return false
            if (!actualSha.equals(expectedSha256.trim(), ignoreCase = true)) return false
        }
        return true
    }

    private fun computeSha256Hex(file: File): String? = runCatching {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun fetchLatestRelease(): KronoReleaseInfo? {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "KronoBrowser/$currentVer")
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim()
            if (tag.isBlank()) return null

            val assets = json.optJSONArray("assets") ?: return null
            val abi = preferredAbiTag()
            var chosenUrl: String? = null
            var chosenName: String? = null
            var chosenSize = 0L
            var chosenSha256: String? = null

            // First pass: exact CPU ABI match
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (name.endsWith(".apk", ignoreCase = true) && name.contains(abi, ignoreCase = true)) {
                    chosenUrl = url
                    chosenName = name
                    chosenSize = asset.optLong("size", 0L)
                    chosenSha256 = extractSha256FromDigest(asset.optString("digest"))
                    break
                }
            }
            // Fallback: any APK asset
            if (chosenUrl == null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        chosenUrl = url
                        chosenName = name
                        chosenSize = asset.optLong("size", 0L)
                        chosenSha256 = extractSha256FromDigest(asset.optString("digest"))
                        break
                    }
                }
            }
            if (chosenUrl.isNullOrBlank() || chosenName.isNullOrBlank()) return null

            KronoReleaseInfo(
                tagName = tag,
                versionName = tag.removePrefix("v").removePrefix("V"),
                releaseTitle = json.optString("name", "Krono Browser $tag").ifBlank { "Krono Browser $tag" },
                releaseNotes = json.optString("body", "").trim().take(400),
                apkDownloadUrl = chosenUrl,
                apkFileName = chosenName,
                apkSizeBytes = chosenSize,
                htmlUrl = json.optString("html_url", "https://github.com/nelson-siebi/krono-browser/releases"),
                sha256Hex = chosenSha256,
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun extractSha256FromDigest(rawDigest: String): String? {
        val clean = rawDigest.trim()
        if (!clean.startsWith("sha256:", ignoreCase = true)) return null
        val hex = clean.substringAfter(':').trim()
        return hex.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F' } }
    }

    companion object {
        private const val LATEST_RELEASE_API =
            "https://api.github.com/repos/nelson-siebi/krono-browser/releases/latest"

        fun preferredAbiTag(): String {
            val abis = Build.SUPPORTED_ABIS ?: emptyArray()
            return when {
                abis.any { it.contains("arm64", ignoreCase = true) } -> "arm64-v8a"
                abis.any { it.contains("armeabi", ignoreCase = true) } -> "armeabi-v7a"
                abis.any { it.contains("x86_64", ignoreCase = true) } -> "x86_64"
                else -> "arm64-v8a"
            }
        }

        private fun resolveCurrentVersion(context: Context): String {
            return runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.4.0"
            }.getOrDefault("0.4.0")
        }

        fun isNewerVersion(remote: String, local: String): Boolean {
            val rParts = remote.removePrefix("v").removePrefix("V").split(".").map { it.toIntOrNull() ?: 0 }
            val lParts = local.removePrefix("v").removePrefix("V").split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(rParts.size, lParts.size)
            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val l = lParts.getOrElse(i) { 0 }
                if (r > l) return true
                if (r < l) return false
            }
            return false
        }
    }
}
