package com.krono.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoMetricCell
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSectionHeader
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.core.runtime.RuntimeMetrics

private data class QuickWorkspace(
    val title: String,
    val subtitle: String,
    val url: String,
    val icon: ImageVector,
    val desktopMode: Boolean = false,
)

private val DefaultWorkspaces = listOf(
    QuickWorkspace(
        title = "Google Colab",
        subtitle = "Mode PC activé • Notebooks & GPU",
        url = "https://colab.research.google.com",
        icon = Icons.Filled.Science,
        desktopMode = true,
    ),
    QuickWorkspace(
        title = "GitHub",
        subtitle = "Dépôts, Actions & Pull Requests",
        url = "https://github.com",
        icon = Icons.Filled.Code,
    ),
    QuickWorkspace(
        title = "Test Heartbeat Phase 0",
        subtitle = "Serveur local 10.0.2.2:8765",
        url = KronoEngineManager.DEFAULT_TEST_SERVER_URL,
        icon = Icons.Filled.Bolt,
    ),
    QuickWorkspace(
        title = "DuckDuckGo",
        subtitle = "Recherche rapide & privée",
        url = "https://duckduckgo.com",
        icon = Icons.Filled.Search,
    ),
)

/**
 * Zero-RAM Compose Start Page: opens instantly without allocating a GeckoSession.
 */
@Composable
fun KronoStartPage(
    browserState: KronoBrowserState,
    metrics: RuntimeMetrics,
    onOpenWorkspace: (url: String, desktopMode: Boolean) -> Unit,
    onFocusOmnibar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KronoColors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 28.dp),
    ) {
        // Brand Signature (precision typography, zero decorative clutter)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column {
                Text(
                    text = "KRONO",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp,
                    color = KronoColors.InkPrimary,
                )
                Text(
                    text = "Navigateur tâches longues & mémoire maîtrisée",
                    fontSize = 13.sp,
                    color = KronoColors.InkSecondary,
                )
            }
            Text(
                text = "v0.1",
                style = KronoType.MonoData,
                color = KronoColors.ChronoAmber,
            )
        }

        Spacer(Modifier.height(22.dp))

        // Direct Omnibar Trigger
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(KronoRadii.Surface))
                .background(KronoColors.SurfaceElevated)
                .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Surface))
                .clickable(onClick = onFocusOmnibar)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = KronoColors.InkMuted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Rechercher ou saisir une adresse URL…",
                fontSize = 14.sp,
                color = KronoColors.InkMuted,
            )
        }

        Spacer(Modifier.height(22.dp))

        // Live Memory & Task Snapshot
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KronoMetricCell(
                label = "Tâches longues",
                value = "${browserState.pinnedCount}",
                valueColor = if (browserState.pinnedCount > 0) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                modifier = Modifier.weight(1f),
            )
            KronoMetricCell(
                label = "Onglets gelés",
                value = "${browserState.frozenTabs.size}",
                valueColor = KronoColors.SignalEmerald,
                modifier = Modifier.weight(1f),
            )
            KronoMetricCell(
                label = "RAM PSS",
                value = "${metrics.totalPssMb} Mo",
                valueColor = KronoColors.InkPrimary,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(24.dp))
        KronoSectionHeader(title = "Accès rapide")
        Spacer(Modifier.height(10.dp))

        // Clean hairline ledger rows (zero nested cards)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DefaultWorkspaces.forEach { ws ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KronoRadii.Control))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                        .clickable { onOpenWorkspace(ws.url, ws.desktopMode) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = ws.icon,
                        contentDescription = null,
                        tint = if (ws.desktopMode) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ws.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = KronoColors.InkPrimary,
                        )
                        Text(
                            text = ws.subtitle,
                            fontSize = 12.sp,
                            color = KronoColors.InkMuted,
                        )
                    }
                    Text(
                        text = "→",
                        style = KronoType.MonoData,
                        color = KronoColors.InkMuted,
                    )
                }
            }
        }
    }
}
