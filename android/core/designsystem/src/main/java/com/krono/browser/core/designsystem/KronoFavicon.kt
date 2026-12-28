package com.krono.browser.core.designsystem

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private object FaviconMemoryCache {
    private val cache = LruCache<String, Bitmap>(64)

    fun get(host: String): Bitmap? = cache.get(host)
    fun put(host: String, bmp: Bitmap) {
        cache.put(host, bmp)
    }
}

/**
 * Loads real high-resolution website favicons asynchronously with an in-memory LRU cache
 * and an automatic fallback monogram when offline or on local/LAN hosts.
 */
@Composable
fun KronoFavicon(
    urlOrHost: String,
    fallbackBadge: String,
    fallbackColor: Color,
    size: Dp = 32.dp,
    cornerRadius: Dp = 10.dp,
    modifier: Modifier = Modifier,
) {
    val host = remember(urlOrHost) {
        urlOrHost
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
            .trim()
            .lowercase()
    }

    val isFetchable = host.contains(".") &&
        !host.startsWith("10.") &&
        !host.startsWith("192.168.") &&
        !host.startsWith("127.") &&
        host != "krono"

    var bitmap by remember(host) { mutableStateOf(FaviconMemoryCache.get(host)) }

    LaunchedEffect(host) {
        if (!isFetchable || bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val faviconUrl = URL("https://www.google.com/s2/favicons?domain=$host&sz=128")
                val conn = (faviconUrl.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    instanceFollowRedirects = true
                }
                try {
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.use { BitmapFactory.decodeStream(it) }
                    } else {
                        null
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
        if (loaded != null) {
            FaviconMemoryCache.put(host, loaded)
            bitmap = loaded
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (bitmap != null) Color.White else fallbackColor),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = host,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = fallbackBadge.take(2).uppercase(),
                fontSize = (size.value * 0.38f).sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
        }
    }
}
