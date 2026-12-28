package com.krono.browser.core.downloader

import android.content.Context
import android.os.Environment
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
}

/**
 * IDM-style multi-segment HTTP Range download engine for Android.
 * Mirrors the exact segment-planning & resume contract of `core-rust/downloader`
 * so the native Rust UniFFI backend can be swapped in transparently without UI changes.
 */
class KronoDownloadEngine(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloads = MutableStateFlow<List<DownloadTaskItem>>(emptyList())
    val downloads: StateFlow<List<DownloadTaskItem>> = _downloads.asStateFlow()

    fun enqueue(
        rawUrl: String,
        requestedSegments: Int = 8,
        customFileName: String? = null,
    ) {
        val url = rawUrl.trim()
        if (url.isEmpty()) return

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
        launchTask(task.id)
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
    }

    fun resume(taskId: String) {
        val task = _downloads.value.firstOrNull { it.id == taskId } ?: return
        if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.COMPLETED) return
        updateTask(taskId) { it.copy(errorMessage = null) }
        launchTask(taskId)
    }

    fun remove(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        _downloads.update { list -> list.filterNot { it.id == taskId } }
    }

    private fun launchTask(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        val job = scope.launch {
            try {
                val current = _downloads.value.firstOrNull { it.id == taskId } ?: return@launch

                // 1. Probe metadata if segments aren't planned yet
                val planned = if (current.segments.isEmpty()) {
                    val probe = probeRemoteFile(current.url)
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
                    updated
                } else {
                    val updated = current.copy(status = DownloadStatus.RUNNING)
                    updateTask(taskId) { updated }
                    updated
                }

                // 2. Pre-allocate file when size is known
                val outFile = File(planned.outputPath)
                outFile.parentFile?.mkdirs()
                if (planned.totalBytes > 0L) {
                    RandomAccessFile(outFile, "rw").use { raf ->
                        if (raf.length() != planned.totalBytes) {
                            raf.setLength(planned.totalBytes)
                        }
                    }
                }

                // 3. Download all incomplete segments concurrently
                val bytesWindow = AtomicLong(0L)
                val speedJob = launch {
                    while (isActive) {
                        kotlinx.coroutines.delay(1000L)
                        val bps = bytesWindow.getAndSet(0L)
                        updateTask(taskId) { it.copy(speedBytesPerSec = bps) }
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

                updateTask(taskId) {
                    it.copy(status = DownloadStatus.COMPLETED, speedBytesPerSec = 0L)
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
            } finally {
                activeJobs.remove(taskId)
            }
        }
        activeJobs[taskId] = job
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
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            if (supportsRange && segment.endByte >= resumeStart) {
                setRequestProperty("Range", "bytes=$resumeStart-${segment.endByte}")
            }
        }

        try {
            conn.connect()
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code sur le segment #${segment.index + 1}")
            }

            var writtenForSegment = segment.downloadedBytes
            var lastUiEmitMs = System.currentTimeMillis()
            val buffer = ByteArray(16 * 1024)

            RandomAccessFile(outputFile, "rw").use { raf ->
                raf.seek(resumeStart)
                conn.inputStream.use { input ->
                    while (true) {
                        kotlinx.coroutines.yield()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        raf.write(buffer, 0, read)
                        writtenForSegment += read
                        bytesCounter.addAndGet(read.toLong())

                        val now = System.currentTimeMillis()
                        if (now - lastUiEmitMs >= 300L) {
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

    private data class ProbeResult(val contentLength: Long, val supportsRange: Boolean)

    private fun probeRemoteFile(url: String): ProbeResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 12_000
            readTimeout = 12_000
            instanceFollowRedirects = true
        }
        return try {
            conn.connect()
            val length = conn.contentLengthLong
            val acceptRanges = conn.getHeaderField("Accept-Ranges") ?: ""
            val supportsRange = length > 0L && acceptRanges.contains("bytes", ignoreCase = true)
            ProbeResult(contentLength = length.coerceAtLeast(0L), supportsRange = supportsRange)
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
            val path = url.substringBefore("?").substringAfterLast("/")
            return if (path.isNotBlank() && path.contains(".")) path else "krono-download-${System.currentTimeMillis()}.bin"
        }
    }
}
