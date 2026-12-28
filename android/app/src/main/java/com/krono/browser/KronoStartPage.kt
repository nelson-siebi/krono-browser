package com.krono.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoPillBadge
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.downloader.DownloadStatus
import com.krono.browser.core.downloader.DownloadTaskItem
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.core.runtime.RuntimeMetrics

private data class SpeedDialEntry(
    val label: String,
    val badge: String,
    val url: String?,
    val startColor: Color,
    val endColor: Color,
    val textColor: Color = Color.White,
    val desktopMode: Boolean = false,
)

private val DefaultSpeedDials = listOf(
    SpeedDialEntry("Colab PC", "CO", "https://colab.research.google.com", Color(0xFFF9AB00), Color(0xFFE37400), desktopMode = true),
    SpeedDialEntry("GitHub", "GH", "https://github.com", Color(0xFF2B3137), Color(0xFF1F2328)),
    SpeedDialEntry("YouTube", "▶", "https://m.youtube.com", Color(0xFFFF0033), Color(0xFFCC0022)),
    SpeedDialEntry("Chat / IA", "AI", "https://gemini.google.com", Color(0xFF10A37F), Color(0xFF0B7D60)),
    SpeedDialEntry("DuckDuckGo", "DD", "https://duckduckgo.com", Color(0xFFDE5833), Color(0xFFC4411E)),
    SpeedDialEntry("Wikipedia", "W", "https://fr.wikipedia.org", Color(0xFF3B82F6), Color(0xFF1D4ED8)),
    SpeedDialEntry("Test PoC", "⚡", KronoEngineManager.DEFAULT_TEST_SERVER_URL, Color(0xFF2B2010), Color(0xFF1E170B), textColor = Color(0xFFFF9F2E)),
    SpeedDialEntry("Ajouter", "+", null, Color(0xFF252932), Color(0xFF1C1F26), textColor = Color(0xFF9AA3B2)),
)

/**
 * Flagship v2 Zero-RAM Start Page:
 * Subtle ambient top glow, Krono squircle brand mark, Live Now Bar widget for active long tasks,
 * 4-column colored Speed Dial squircles, and live IDM download progress widget.
 */
@Composable
fun KronoStartPage(
    browserState: KronoBrowserState,
    metrics: RuntimeMetrics,
    activeDownload: DownloadTaskItem?,
    onOpenWorkspace: (url: String, desktopMode: Boolean) -> Unit,
    onSelectPinnedTab: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onFocusOmnibar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pinnedTab = browserState.pinnedTabs.firstOrNull()
    val ambientAccent = KronoColors.ChronoAmber.copy(alpha = 0.18f)
    val canvasColor = KronoColors.Canvas

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasColor)
            .background(
                Brush.radialGradient(
                    colors = listOf(ambientAccent, Color.Transparent),
                    center = Offset(500f, -120f),
                    radius = 900f,
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 104.dp),
        ) {
            // 1. Brand Greeting + Live RAM Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFFF9F2E), Color(0xFFFF6B2B)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "K",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF111111),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Krono",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = KronoColors.InkPrimary,
                    )
                }

                KronoPillBadge(
                    text = "${metrics.totalPssMb} Mo • ${browserState.frozenTabs.size} gelé(s)",
                    containerColor = KronoColors.SignalEmeraldDim,
                    contentColor = KronoColors.SignalEmerald,
                )
            }

            Spacer(Modifier.height(20.dp))

            // 2. Live Now Bar Widget (Samsung One UI 9 / Live Activity spirit)
            if (pinnedTab != null) {
                val mins = metrics.uptimeSeconds / 60
                val secs = metrics.uptimeSeconds % 60
                val timerStr = "%02d:%02d".format(mins, secs)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KronoRadii.Card))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.ChronoAmber.copy(alpha = 0.4f), RoundedCornerShape(KronoRadii.Card))
                        .clickable { onSelectPinnedTab(pinnedTab.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KronoColors.ChronoAmberDim),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = KronoColors.ChronoAmber,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pinnedTab.title.ifBlank { pinnedTab.displayHost },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val extra = if (pinnedTab.isDesktopMode) " • Mode PC" else ""
                        Text(
                            text = "Tâche longue active$extra",
                            fontSize = 11.5.sp,
                            color = KronoColors.InkSecondary,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    KronoPillBadge(
                        text = timerStr,
                        containerColor = KronoColors.ChronoAmberDim,
                        contentColor = KronoColors.ChronoAmber,
                    )
                }
                Spacer(Modifier.height(20.dp))
            }

            // 3. Speed Dial 4-Column Squircle Grid
            val rows = DefaultSpeedDials.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        rowItems.forEach { entry ->
                            Column(
                                modifier = Modifier
                                    .width(74.dp)
                                    .clickable {
                                        if (entry.url != null) {
                                            onOpenWorkspace(entry.url, entry.desktopMode)
                                        } else {
                                            onFocusOmnibar()
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(KronoRadii.Squircle))
                                        .background(
                                            Brush.linearGradient(listOf(entry.startColor, entry.endColor)),
                                        )
                                        .border(
                                            BorderStroke(1.dp, KronoColors.Hairline),
                                            RoundedCornerShape(KronoRadii.Squircle),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = entry.badge,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = entry.textColor,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = entry.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = KronoColors.InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }

            // 4. Live IDM Download Widget (shown when a download is active or paused)
            if (activeDownload != null) {
                Spacer(Modifier.height(22.dp))
                val pct = (activeDownload.progressFraction * 100f).toInt()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KronoRadii.Surface))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Surface))
                        .clickable(onClick = onOpenDownloads)
                        .padding(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Téléchargement • ${activeDownload.segments.size.coerceAtLeast(1)} seg.",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = KronoColors.InkPrimary,
                        )
                        Text(
                            text = if (activeDownload.status == DownloadStatus.RUNNING) "$pct% • Actif" else "$pct% • ${activeDownload.status.name}",
                            style = KronoType.MonoData,
                            color = KronoColors.SignalEmerald,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = activeDownload.fileName,
                        fontSize = 12.sp,
                        color = KronoColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (activeDownload.segments.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            activeDownload.segments.forEach { seg ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(KronoColors.SurfacePressed),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(seg.progressFraction)
                                            .fillMaxHeight()
                                            .background(
                                                if (seg.isComplete) KronoColors.SignalEmerald else KronoColors.ChronoAmber,
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
