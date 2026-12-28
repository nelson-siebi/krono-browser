package com.krono.browser.core.downloader

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class DownloadStatus {
    PROBING,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
}

data class DownloadSegment(
    val index: Int,
    val startByte: Long,
    val endByte: Long, // inclusive; -1 if unknown total size
    val downloadedBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = if (endByte >= startByte) endByte - startByte + 1L else 0L

    val isComplete: Boolean
        get() = totalBytes > 0 && downloadedBytes >= totalBytes

    val progressFraction: Float
        get() = if (totalBytes <= 0) 0f else (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

data class DownloadTaskItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val fileName: String,
    val outputPath: String,
    val totalBytes: Long = 0L,
    val supportsRange: Boolean = false,
    val requestedSegments: Int = 8,
    val segments: List<DownloadSegment> = emptyList(),
    val status: DownloadStatus = DownloadStatus.PROBING,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String? = null,
) {
    val downloadedBytes: Long
        get() = segments.sumOf { it.downloadedBytes }

    val progressFraction: Float
        get() = if (totalBytes <= 0L) 0f else (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)

    /** Estimated remaining time in seconds, or -1 if unknown. */
    val etaSeconds: Long
        get() {
            if (status != DownloadStatus.RUNNING || totalBytes <= 0L || speedBytesPerSec <= 0L) return -1L
            val remaining = (totalBytes - downloadedBytes).coerceAtLeast(0L)
            return remaining / speedBytesPerSec
        }
}

/**
 * IDM-style multi-segment HTTP Range download engine for Android with:
 * - Atomic JSON disk persistence (`krono_downloads.json`) for exact byte-level resume after restart
 * - Real-time speed & ETA calculation
 * - Automatic ForegroundService notification hook so downloads survive app switching & screen-off
 */
class KronoDownloadEngine(
    private val appContext: Context,
    private val onActiveDownloadsChanged: (List<DownloadTaskItem>) -> Unit = {},
    private val onDownloadCompleted: (DownloadTaskItem) -> Unit = {},
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val manifestFile = File(appContext.filesDir, "krono_downloads.json")

    private val _downloads = MutableStateFlow<List<DownloadTaskItem>>(emptyList())
    val downloads: StateFlow<List<DownloadTaskItem>> = _downloads.asStateFlow()

    init {
        val restored = loadManifest()
        if (restored.isNotEmpty()) {
            _downloads.value = restored
        }
    }

    fun enqueue(
        rawUrl: String,
        requestedSegments: Int = 8,
        customFileName: String? = null,
    ): String? {
        val url = rawUrl.trim()
        if (url.isEmpty()) return null

        val fileName = sanitizeFileName(customFileName) ?: deriveFileName(url)
        val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
        val outFile = File(dir, fileName)

        val task = DownloadTaskItem(
            url = url,
            fileName = fileName,
            outputPath = outFile.absolutePath,
            requestedSegments = requestedSegments.coerceIn(1, 8),
            status = DownloadStatus.PROBING,
        )
        _downloads.update { listOf(task) + it }
        saveManifestAsync()
        notifyForegroundState()
        launchTask(task.id)
        return task.id
    }

    private fun sanitizeFileName(name: String?): String? {
        val clean = name?.trim()?.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")?.take(96)
        return clean?.takeIf { it.isNotBlank() }
    }

    fun pause(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) {
            if (it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PROBING) {
                it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L)
            } else {
                it
            }
        }
        saveManifestAsync()
        notifyForegroundState()
    }

    fun resume(taskId: String) {
        val task = _downloads.value.firstOrNull { it.id == taskId } ?: return
        if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.COMPLETED) return
        updateTask(taskId) { it.copy(errorMessage = null) }
        launchTask(taskId)
    }

    fun remove(taskId: String, deleteFile: Boolean = false) {
        activeJobs.remove(taskId)?.cancel()
        val target = _downloads.value.firstOrNull { it.id == taskId }
        if (deleteFile && target != null) {
            runCatching { File(target.outputPath).delete() }
        }
        _downloads.update { list -> list.filterNot { it.id == taskId } }
        saveManifestAsync()
        notifyForegroundState()
    }

    private fun launchTask(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        val job = scope.launch {
            try {
                val current = _downloads.value.firstOrNull { it.id == taskId } ?: return@launch

                // 1. Probe metadata if segments aren't planned yet
                val planned = if (current.segments.isEmpty()) {
                    val probe = if (current.requestedSegments <= 1) {
                        // Single-stream verified download (used for APK updates & merged streams)
                        ProbeResult(contentLength = 0L, supportsRange = false)
                    } else {
                        probeRemoteFile(current.url)
                    }
                    val segs = planSegments(
                        totalBytes = probe.contentLength,
                        requestedSegments = if (probe.supportsRange) current.requestedSegments else 1,
                    )
                    val updated = current.copy(
                        totalBytes = probe.contentLength,
                        supportsRange = probe.supportsRange,
                        segments = segs,
                        status = DownloadStatus.RUNNING,
                    )
                    updateTask(taskId) { updated }
                    saveManifestAsync()
                    notifyForegroundState()
                    updated
                } else {
                    val updated = current.copy(status = DownloadStatus.RUNNING)
                    updateTask(taskId) { updated }
                    notifyForegroundState()
                    updated
                }

                // 2. Pre-allocate file when size is known
                val outFile = File(planned.outputPath)
                outFile.parentFile?.mkdirs()
                if (planned.totalBytes > 0L && planned.supportsRange) {
                    RandomAccessFile(outFile, "rw").use { raf ->
                        if (raf.length() != planned.totalBytes) {
                            raf.setLength(planned.totalBytes)
                        }
                    }
                } else if (!planned.supportsRange && planned.segments.firstOrNull()?.downloadedBytes == 0L) {
                    // Clean slate for single-stream download so no stale bytes remain
                    if (outFile.exists()) outFile.delete()
                }

                // 3. Download all incomplete segments concurrently
                val bytesWindow = AtomicLong(0L)
                val speedJob = launch {
                    var persistTick = 0
                    while (isActive) {
                        kotlinx.coroutines.delay(1000L)
                        val bps = bytesWindow.getAndSet(0L)
                        updateTask(taskId) { it.copy(speedBytesPerSec = bps) }
                        notifyForegroundState()
                        persistTick += 1
                        if (persistTick % 4 == 0) {
                            saveManifestAsync()
                        }
                    }
                }

                try {
                    coroutineScope {
                        planned.segments.map { seg ->
                            async(Dispatchers.IO) {
                                if (!seg.isComplete) {
                                    downloadSegment(
                                        taskId = taskId,
                                        url = planned.url,
                                        outputFile = outFile,
                                        segment = seg,
                                        supportsRange = planned.supportsRange,
                                        bytesCounter = bytesWindow,
                                    )
                                }
                            }
                        }.awaitAll()
                    }
                } finally {
                    speedJob.cancel()
                }

                // 4. Mirror completed file to the PUBLIC Downloads/Krono/ folder so it stays visible
                // in Android Files/Gallery and survives app uninstalls!
                exportToPublicDownloads(outFile, planned.fileName)

                updateTask(taskId) {
                    val finalSize = if (it.totalBytes > 0L) it.totalBytes else outFile.length()
                    it.copy(
                        totalBytes = finalSize,
                        status = DownloadStatus.COMPLETED,
                        speedBytesPerSec = 0L,
                    )
                }
                saveManifestAsync()
                val doneTask = _downloads.value.firstOrNull { it.id == taskId }
                if (doneTask != null) {
                    onDownloadCompleted(doneTask)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = t.message ?: "Erreur réseau",
                    )
                }
                saveManifestAsync()
            } finally {
                activeJobs.remove(taskId)
                notifyForegroundState()
            }
        }
        activeJobs[taskId] = job
    }

    private fun exportToPublicDownloads(sourceFile: File, fileName: String) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return
        runCatching {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val mime = when (ext) {
                "apk" -> "application/vnd.android.package-archive"
                "mp4" -> "video/mp4"
                "mp3" -> "audio/mpeg"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "pdf" -> "application/pdf"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = appContext.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Krono")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                }
                val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, doneValues, null, null)
            } else {
                @Suppress("DEPRECATION")
                val pubDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Krono")
                if (pubDir.exists() || pubDir.mkdirs()) {
                    val dest = File(pubDir, fileName)
                    sourceFile.copyTo(dest, overwrite = true)
                }
            }
        }
    }

    private fun notifyForegroundState() {
        val active = _downloads.value.filter {
            it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PROBING
        }
        runCatching { onActiveDownloadsChanged(active) }
    }

    private suspend fun downloadSegment(
        taskId: String,
        url: String,
        outputFile: File,
        segment: DownloadSegment,
        supportsRange: Boolean,
        bytesCounter: AtomicLong,
    ) {
        val resumeStart = segment.startByte + segment.downloadedBytes
        val requestRange = supportsRange && segment.endByte >= resumeStart
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "KronoBrowser/0.7 (Android)")
            if (requestRange) {
                setRequestProperty("Range", "bytes=$resumeStart-${segment.endByte}")
            }
        }

        try {
            conn.connect()
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code sur le segment #${segment.index + 1}")
            }
            // Prevent silent file corruption if CDN ignores Range and returns 200 for a non-zero segment
            if (requestRange && segment.index > 0 && code != HttpURLConnection.HTTP_PARTIAL) {
                throw IllegalStateException("Le serveur ne supporte pas le téléchargement multi-segments (HTTP $code)")
            }
            // Capture real Content-Length on single-stream GET when HEAD was skipped
            if (!requestRange && segment.index == 0) {
                val len = conn.contentLengthLong
                if (len > 0L) {
                    updateTask(taskId) { task ->
                        if (task.totalBytes <= 0L) {
                            task.copy(
                                totalBytes = len,
                                segments = listOf(DownloadSegment(0, 0L, len - 1L, segment.downloadedBytes)),
                            )
                        } else {
                            task
                        }
                    }
                }
            }

            var writtenForSegment = segment.downloadedBytes
            var lastUiEmitMs = System.currentTimeMillis()
            val buffer = ByteArray(32 * 1024)

            RandomAccessFile(outputFile, "rw").use { raf ->
                raf.seek(if (requestRange) resumeStart else 0L)
                conn.inputStream.use { input ->
                    while (true) {
                        kotlinx.coroutines.yield()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        raf.write(buffer, 0, read)
                        writtenForSegment += read
                        bytesCounter.addAndGet(read.toLong())

                        val now = System.currentTimeMillis()
                        if (now - lastUiEmitMs >= 350L) {
                            lastUiEmitMs = now
                            updateSegmentProgress(taskId, segment.index, writtenForSegment)
                        }
                    }
                }
            }
            updateSegmentProgress(taskId, segment.index, writtenForSegment)
        } finally {
            conn.disconnect()
        }
    }

    private fun updateSegmentProgress(taskId: String, segIndex: Int, downloadedBytes: Long) {
        updateTask(taskId) { task ->
            task.copy(
                segments = task.segments.map { seg ->
                    if (seg.index == segIndex) seg.copy(downloadedBytes = downloadedBytes) else seg
                },
            )
        }
    }

    private fun updateTask(taskId: String, transform: (DownloadTaskItem) -> DownloadTaskItem) {
        _downloads.update { list ->
            list.map { if (it.id == taskId) transform(it) else it }
        }
    }

    private fun saveManifestAsync() {
        val snapshot = _downloads.value.take(60)
        scope.launch {
            runCatching {
                val arr = JSONArray()
                snapshot.forEach { item ->
                    val segsArr = JSONArray()
                    item.segments.forEach { s ->
                        segsArr.put(
                            JSONObject()
                                .put("index", s.index)
                                .put("startByte", s.startByte)
                                .put("endByte", s.endByte)
                                .put("downloadedBytes", s.downloadedBytes),
                        )
                    }
                    arr.put(
                        JSONObject()
                            .put("id", item.id)
                            .put("url", item.url)
                            .put("fileName", item.fileName)
                            .put("outputPath", item.outputPath)
                            .put("totalBytes", item.totalBytes)
                            .put("supportsRange", item.supportsRange)
                            .put("requestedSegments", item.requestedSegments)
                            .put("status", item.status.name)
                            .put("segments", segsArr),
                    )
                }
                val tmp = File(manifestFile.parentFile, "${manifestFile.name}.tmp")
                tmp.writeText(arr.toString(), Charsets.UTF_8)
                tmp.renameTo(manifestFile)
            }
        }
    }

    private fun loadManifest(): List<DownloadTaskItem> {
        if (!manifestFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(manifestFile.readText(Charsets.UTF_8))
            val out = ArrayList<DownloadTaskItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val statusRaw = runCatching { DownloadStatus.valueOf(obj.optString("status")) }
                    .getOrDefault(DownloadStatus.PAUSED)
                // Any previously running download becomes PAUSED on cold restart so the user can resume cleanly
                val restoredStatus = when (statusRaw) {
                    DownloadStatus.RUNNING, DownloadStatus.PROBING -> DownloadStatus.PAUSED
                    else -> statusRaw
                }
                val segsJson = obj.optJSONArray("segments")
                val segs = ArrayList<DownloadSegment>()
                if (segsJson != null) {
                    for (j in 0 until segsJson.length()) {
                        val s = segsJson.optJSONObject(j) ?: continue
                        segs.add(
                            DownloadSegment(
                                index = s.optInt("index", j),
                                startByte = s.optLong("startByte", 0L),
                                endByte = s.optLong("endByte", -1L),
                                downloadedBytes = s.optLong("downloadedBytes", 0L),
                            ),
                        )
                    }
                }
                out.add(
                    DownloadTaskItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        url = obj.optString("url"),
                        fileName = obj.optString("fileName", "fichier"),
                        outputPath = obj.optString("outputPath"),
                        totalBytes = obj.optLong("totalBytes", 0L),
                        supportsRange = obj.optBoolean("supportsRange", false),
                        requestedSegments = obj.optInt("requestedSegments", 8),
                        segments = segs,
                        status = restoredStatus,
                    ),
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    private data class ProbeResult(val contentLength: Long, val supportsRange: Boolean)

    private fun probeRemoteFile(url: String): ProbeResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 12_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "KronoBrowser/0.4 (Android)")
        }
        return try {
            conn.connect()
            val length = conn.contentLengthLong
            val acceptRanges = conn.getHeaderField("Accept-Ranges") ?: ""
            val supportsRange = length > 0L && acceptRanges.contains("bytes", ignoreCase = true)
            ProbeResult(contentLength = length.coerceAtLeast(0L), supportsRange = supportsRange)
        } catch (_: Throwable) {
            // Fallback gracefully for endpoints that reject HEAD
            ProbeResult(contentLength = 0L, supportsRange = false)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val MIN_CHUNK_BYTES = 256L * 1024L

        fun planSegments(totalBytes: Long, requestedSegments: Int): List<DownloadSegment> {
            if (totalBytes <= 0L) {
                return listOf(DownloadSegment(index = 0, startByte = 0L, endByte = -1L))
            }
            val safeCount = requestedSegments.coerceIn(1, 8)
            val maxBySize = (totalBytes / MIN_CHUNK_BYTES).coerceAtLeast(1L).toInt()
            val count = minOf(safeCount, maxBySize).coerceAtLeast(1)
            val base = totalBytes / count
            val rem = totalBytes % count

            var cursor = 0L
            return List(count) { idx ->
                val len = base + if (idx < rem) 1L else 0L
                val end = cursor + len - 1L
                val seg = DownloadSegment(index = idx, startByte = cursor, endByte = end)
                cursor = end + 1L
                seg
            }
        }

        private fun deriveFileName(url: String): String {
            val clean = url.substringBefore("?").substringAfterLast("/", "")
            return if (clean.isNotBlank() && clean.length <= 64) {
                clean
            } else {
                "krono-download-${System.currentTimeMillis() / 1000}.bin"
            }
        }
    }
}
