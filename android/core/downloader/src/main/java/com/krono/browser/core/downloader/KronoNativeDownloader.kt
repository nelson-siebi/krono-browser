package com.krono.browser.core.downloader

import org.json.JSONArray

/**
 * Native bridge to `libkrono_downloader.so` (compiled from `core-rust/downloader`).
 * Gracefully falls back to Kotlin segment planning when the native `.so` is not bundled
 * for the current ABI, ensuring zero crashes on any device.
 */
object KronoNativeDownloader {

    val isNativeLoaded: Boolean = try {
        System.loadLibrary("krono_downloader")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    private external fun nativePlanSegmentsJson(totalBytes: Long, requestedSegments: Int): String

    fun planSegments(totalBytes: Long, requestedSegments: Int): List<DownloadSegment> {
        if (isNativeLoaded) {
            runCatching {
                val json = nativePlanSegmentsJson(totalBytes, requestedSegments)
                val arr = JSONArray(json)
                return List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    DownloadSegment(
                        index = o.getInt("index"),
                        startByte = o.getLong("start"),
                        endByte = o.getLong("end"),
                    )
                }
            }
        }
        return KronoDownloadEngine.planSegments(totalBytes, requestedSegments)
    }
}
