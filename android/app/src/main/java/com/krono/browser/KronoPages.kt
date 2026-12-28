package com.krono.browser

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoActionChip
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoFavicon
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSectionHeader
import com.krono.browser.core.designsystem.KronoSheetHandle
import com.krono.browser.core.engine.ContextMediaType
import com.krono.browser.core.engine.ContextMenuRequest
import com.krono.browser.core.storage.HistoryEntry
import com.krono.browser.core.storage.KronoSettings
import com.krono.browser.core.storage.SearchEngine
import com.krono.browser.core.storage.ThemePreference

/**
 * Full-screen dedicated page shell with top navigation bar (Back + Title + optional action).
 */
@Composable
fun KronoFullPageScaffold(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KronoColors.Canvas),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(KronoColors.Surface)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Retour",
                    tint = KronoColors.InkPrimary,
                )
            }
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = KronoColors.InkPrimary,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = KronoColors.InkSecondary,
                    )
                }
            }
            if (trailingAction != null) {
                trailingAction()
            }
        }
        HorizontalDivider(thickness = 1.dp, color = KronoColors.Hairline)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            content = content,
        )
    }
}

@Composable
fun AdvancedSettingsPage(
    settings: KronoSettings,
    isBatteryExempt: Boolean,
    updateState: KronoUpdateState = KronoUpdateState(),
    onCheckUpdates: () -> Unit = {},
    onStartUpdate: () -> Unit = {},
    onInstallUpdate: (String) -> Unit = {},
    onUpdateSettings: ((KronoSettings) -> KronoSettings) -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onClearBrowsingData: () -> Unit,
    onBack: () -> Unit,
) {
    var clearedBanner by remember { mutableStateOf(false) }

    KronoFullPageScaffold(
        title = "Paramètres avancés",
        subtitle = "Moteur de recherche, confidentialité & tâches longues",
        onBack = onBack,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Search Engine Selector (Google default)
            KronoSectionHeader(title = "Moteur de recherche par défaut")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchEngine.entries.forEach { engine ->
                    val selected = settings.searchEngine == engine
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Control))
                            .background(if (selected) KronoColors.ChronoAmberDim else KronoColors.Surface)
                            .border(
                                1.dp,
                                if (selected) KronoColors.ChronoAmber else KronoColors.Hairline,
                                RoundedCornerShape(KronoRadii.Control),
                            )
                            .clickable { onUpdateSettings { it.copy(searchEngine = engine) } }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = engine.displayName,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                        )
                        if (selected) {
                            Text(
                                text = "ACTIF",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = KronoColors.ChronoAmber,
                            )
                        }
                    }
                }
            }

            // 2. Theme Preference
            KronoSectionHeader(title = "Apparence")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemePreference.entries.forEach { pref ->
                    val selected = settings.themePreference == pref
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(KronoRadii.Pill))
                            .background(if (selected) KronoColors.ChronoAmberDim else KronoColors.Surface)
                            .border(
                                1.dp,
                                if (selected) KronoColors.ChronoAmber else KronoColors.Hairline,
                                RoundedCornerShape(KronoRadii.Pill),
                            )
                            .clickable { onUpdateSettings { it.copy(themePreference = pref) } }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = pref.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                        )
                    }
                }
            }

            // 3. Browsing & RAM Policy Switches
            KronoSectionHeader(title = "Navigation & Mémoire")
            SettingToggleRow(
                title = "Mode PC (Desktop) par défaut",
                subtitle = "Charge les sites en version ordinateur (idéal pour Colab & GitHub)",
                checked = settings.desktopModeByDefault,
                onCheckedChange = { v -> onUpdateSettings { it.copy(desktopModeByDefault = v) } },
            )
            SettingToggleRow(
                title = "Protection anti-pistage stricte",
                subtitle = "Bloque les traqueurs et scripts publicitaires dans GeckoView",
                checked = settings.trackingProtectionStrict,
                onCheckedChange = { v -> onUpdateSettings { it.copy(trackingProtectionStrict = v) } },
            )
            SettingToggleRow(
                title = "Geler les onglets au redémarrage",
                subtitle = "Ouvre les anciens onglets à 0 Mo RAM jusqu'au clic",
                checked = settings.autoFreezeRestoredTabs,
                onCheckedChange = { v -> onUpdateSettings { it.copy(autoFreezeRestoredTabs = v) } },
            )
            SettingToggleRow(
                title = "CPU Lock par défaut en Tâche Longue",
                subtitle = "Garde le processeur réveillé écran éteint pour les sessions épinglées",
                checked = settings.wakeLockByDefault,
                onCheckedChange = { v -> onUpdateSettings { it.copy(wakeLockByDefault = v) } },
            )

            // 4. Battery & Privacy Actions
            KronoSectionHeader(title = "Système & Confidentialité")
            KronoActionChip(
                label = if (isBatteryExempt) "Optimisation batterie : Exemptée (OK)" else "Exclure Krono de l'optimisation batterie (Doze)",
                icon = Icons.Filled.Shield,
                active = isBatteryExempt,
                activeAccent = KronoColors.SignalEmerald,
                activeBg = KronoColors.SignalEmeraldDim,
                onClick = onRequestBatteryExemption,
                modifier = Modifier.fillMaxWidth(),
            )

            KronoActionChip(
                label = if (clearedBanner) "Données effacées ✓" else "Effacer l'historique, le cache et les cookies",
                icon = Icons.Filled.DeleteOutline,
                active = true,
                activeAccent = KronoColors.AlertTerracotta,
                activeBg = KronoColors.AlertTerracottaDim,
                onClick = {
                    onClearBrowsingData()
                    clearedBanner = true
                },
                modifier = Modifier.fillMaxWidth(),
            )

            // 5. About Krono & In-App Auto-Updater
            KronoSectionHeader(title = "Mises à jour & Version")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(KronoRadii.Card))
                    .background(KronoColors.Surface)
                    .border(
                        1.dp,
                        if (updateState.availableUpdate != null) KronoColors.SignalEmerald.copy(alpha = 0.5f) else KronoColors.Hairline,
                        RoundedCornerShape(KronoRadii.Card),
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.mipmap.ic_launcher),
                        contentDescription = "Krono",
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Krono Browser v${updateState.currentVersion}",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = KronoColors.InkPrimary,
                        )
                        Text(
                            text = "ABI : ${KronoUpdateManager.preferredAbiTag()} • Mises à jour directes GitHub",
                            fontSize = 11.5.sp,
                            color = KronoColors.InkSecondary,
                        )
                    }
                }

                if (!updateState.statusMessage.isNullOrBlank()) {
                    Text(
                        text = updateState.statusMessage,
                        fontSize = 12.sp,
                        color = if (updateState.availableUpdate != null) KronoColors.SignalEmerald else KronoColors.InkSecondary,
                    )
                }

                val readyApk = updateState.readyToInstallApkPath
                val available = updateState.availableUpdate
                when {
                    readyApk != null -> {
                        KronoActionChip(
                            label = "Installer la mise à jour maintenant",
                            icon = Icons.Filled.Download,
                            active = true,
                            activeAccent = KronoColors.SignalEmerald,
                            activeBg = KronoColors.SignalEmeraldDim,
                            onClick = { onInstallUpdate(readyApk) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    available != null -> {
                        if (available.releaseNotes.isNotBlank()) {
                            Text(
                                text = available.releaseNotes,
                                fontSize = 11.5.sp,
                                color = KronoColors.InkSecondary,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        KronoActionChip(
                            label = if (updateState.activeDownloadTaskId != null) {
                                "Téléchargement de ${available.tagName} en cours…"
                            } else {
                                "Mettre à jour vers ${available.tagName}"
                            },
                            icon = Icons.Filled.Download,
                            active = true,
                            activeAccent = KronoColors.SignalEmerald,
                            activeBg = KronoColors.SignalEmeraldDim,
                            onClick = {
                                if (updateState.activeDownloadTaskId == null) onStartUpdate()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> {
                        KronoActionChip(
                            label = if (updateState.isChecking) "Vérification en cours…" else "Vérifier les mises à jour",
                            icon = Icons.Filled.Download,
                            active = false,
                            onClick = onCheckUpdates,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Control))
            .background(KronoColors.Surface)
            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = KronoColors.InkPrimary,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = KronoColors.InkSecondary,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = KronoColors.Canvas,
                checkedTrackColor = KronoColors.ChronoAmber,
            ),
        )
    }
}

@Composable
fun HistoryFullPage(
    entries: List<HistoryEntry>,
    onOpenUrl: (String) -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit,
) {
    var filterQuery by remember { mutableStateOf("") }
    val filtered = remember(entries, filterQuery) {
        if (filterQuery.isBlank()) entries
        else entries.filter {
            it.title.contains(filterQuery, ignoreCase = true) ||
                it.url.contains(filterQuery, ignoreCase = true)
        }
    }

    KronoFullPageScaffold(
        title = "Historique",
        subtitle = "${entries.size} page(s) enregistrée(s)",
        onBack = onBack,
        trailingAction = {
            if (entries.isNotEmpty()) {
                IconButton(onClick = onClearHistory) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Tout effacer",
                        tint = KronoColors.AlertTerracotta,
                    )
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(KronoRadii.Pill))
                    .background(KronoColors.Surface)
                    .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Pill))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = KronoColors.InkMuted,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(KronoColors.ChronoAmber),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (filterQuery.isEmpty()) {
                            Text("Rechercher dans l'historique…", fontSize = 13.5.sp, color = KronoColors.InkMuted)
                        }
                        inner()
                    },
                )
            }

            Spacer(Modifier.height(14.dp))

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Aucun historique pour le moment.",
                        fontSize = 14.sp,
                        color = KronoColors.InkSecondary,
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.id }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(KronoRadii.Control))
                                .background(KronoColors.Surface)
                                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                                .clickable { onOpenUrl(entry.url) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            KronoFavicon(
                                urlOrHost = entry.url,
                                fallbackBadge = entry.title.take(1).ifBlank { "W" },
                                fallbackColor = KronoColors.SurfacePressed,
                                size = 28.dp,
                                cornerRadius = 8.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KronoColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = entry.url,
                                    fontSize = 11.5.sp,
                                    color = KronoColors.InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Long-press Context Menu for web links, images, videos, and audio.
 */
@Composable
fun WebContextMenuSheetContent(
    request: ContextMenuRequest,
    onOpenInNewTab: (String) -> Unit,
    onOpenInLongTask: (String) -> Unit,
    onDownloadWithIdm: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
) {
    val primaryUrl = request.mediaUri ?: request.linkUri ?: return
    val headerLabel = when (request.mediaType) {
        ContextMediaType.IMAGE -> "Image"
        ContextMediaType.VIDEO -> "Vidéo"
        ContextMediaType.AUDIO -> "Audio"
        ContextMediaType.NONE -> "Lien web"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(KronoColors.Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        KronoSheetHandle()

        Text(
            text = request.title ?: headerLabel,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = KronoColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = primaryUrl,
            fontSize = 11.5.sp,
            color = KronoColors.InkMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(14.dp))

        if (request.mediaUri != null) {
            ContextMenuRow(
                icon = Icons.Filled.Download,
                label = "Télécharger le média avec IDM (8 segments)",
                highlight = true,
                onClick = { onDownloadWithIdm(request.mediaUri!!) },
            )
        }

        if (request.linkUri != null) {
            ContextMenuRow(
                icon = Icons.Filled.OpenInNew,
                label = "Ouvrir le lien dans un nouvel onglet",
                onClick = { onOpenInNewTab(request.linkUri!!) },
            )
            ContextMenuRow(
                icon = Icons.Filled.Bolt,
                label = "Ouvrir en Mode Tâche Longue (⚡)",
                onClick = { onOpenInLongTask(request.linkUri!!) },
            )
            ContextMenuRow(
                icon = Icons.Filled.Download,
                label = "Télécharger le fichier lié (IDM)",
                onClick = { onDownloadWithIdm(request.linkUri!!) },
            )
            ContextMenuRow(
                icon = Icons.Filled.ContentCopy,
                label = "Copier l'adresse du lien",
                onClick = { onCopyUrl(request.linkUri!!) },
            )
        }

        if (request.mediaUri != null && request.mediaUri != request.linkUri) {
            ContextMenuRow(
                icon = Icons.Filled.OpenInNew,
                label = "Ouvrir le média dans un nouvel onglet",
                onClick = { onOpenInNewTab(request.mediaUri!!) },
            )
            ContextMenuRow(
                icon = Icons.Filled.ContentCopy,
                label = "Copier l'adresse du média",
                onClick = { onCopyUrl(request.mediaUri!!) },
            )
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ContextMenuRow(
    icon: ImageVector,
    label: String,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(KronoRadii.Control))
            .background(if (highlight) KronoColors.ChronoAmberDim else KronoColors.SurfaceElevated)
            .border(
                1.dp,
                if (highlight) KronoColors.ChronoAmber.copy(alpha = 0.55f) else KronoColors.Hairline,
                RoundedCornerShape(KronoRadii.Control),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlight) KronoColors.ChronoAmber else KronoColors.InkPrimary,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) KronoColors.ChronoAmber else KronoColors.InkPrimary,
        )
    }
}
