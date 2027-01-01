package com.krono.browser

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.krono.browser.core.storage.StartBackgroundStyle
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
    onClearSiteData: (String) -> Boolean = { false },
    onClearBrowsingData: () -> Unit,
    onBack: () -> Unit,
) {
    var clearedBanner by remember { mutableStateOf<String?>(null) }
    var siteHostInput by remember { mutableStateOf("") }
    var confirmClearAll by remember { mutableStateOf(false) }
    var confirmClearHost by remember { mutableStateOf<String?>(null) }
    var activeGroup by remember { mutableStateOf("HUB") }

    val pageTitle = when (activeGroup) {
        "APPEARANCE" -> "Apparence & Accueil"
        "NAVIGATION" -> "Moteur & Navigation"
        "DOWNLOADS" -> "Téléchargements (IDM)"
        "PERFORMANCE" -> "Tâches Longues & Batterie"
        "PRIVACY" -> "Confidentialité & Données"
        "ABOUT" -> "Mises à jour & À propos"
        else -> "Paramètres"
    }
    val pageSubtitle = when (activeGroup) {
        "APPEARANCE" -> "Thème, styles visuels d'accueil & Bulle IA Vocale"
        "NAVIGATION" -> "Moteur de recherche, Mode PC & options avancées"
        "DOWNLOADS" -> "File d'attente, segments, Wi-Fi & reprise automatique"
        "PERFORMANCE" -> "Gestion RAM, gel d'onglets & optimisation Doze"
        "PRIVACY" -> "Anti-pistage, nettoyage par site & cache global"
        "ABOUT" -> "Krono Browser par Nelsius Studio"
        else -> "Personnalisez Krono par catégorie"
    }

    KronoFullPageScaffold(
        title = pageTitle,
        subtitle = pageSubtitle,
        onBack = {
            if (activeGroup != "HUB") activeGroup = "HUB" else onBack()
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (activeGroup) {
                "HUB" -> {
                    // Compact Brand & Update Status Header Card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Card))
                            .background(KronoColors.Surface)
                            .border(
                                1.dp,
                                if (updateState.availableUpdate != null) KronoColors.SignalEmerald.copy(alpha = 0.5f) else KronoColors.Hairline,
                                RoundedCornerShape(KronoRadii.Card),
                            )
                            .clickable { activeGroup = "ABOUT" }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(id = R.mipmap.ic_launcher),
                            contentDescription = "Krono",
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(11.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Krono Browser v${updateState.currentVersion}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = KronoColors.InkPrimary,
                            )
                            Text(
                                text = if (updateState.availableUpdate != null) {
                                    "Mise à jour ${updateState.availableUpdate.tagName} disponible"
                                } else {
                                    "Nelsius Studio • Tout est à jour"
                                },
                                fontSize = 12.sp,
                                color = if (updateState.availableUpdate != null) KronoColors.SignalEmerald else KronoColors.InkSecondary,
                            )
                        }
                        Text(
                            text = "›",
                            fontSize = 22.sp,
                            color = KronoColors.InkMuted,
                        )
                    }

                    Spacer(Modifier.height(2.dp))
                    KronoSectionHeader(title = "Catégories")

                    SettingsGroupCard(
                        title = "Apparence & Accueil",
                        subtitle = "${settings.themePreference.label} / ${settings.startBackground.label} / IA Vocale ${if (settings.voiceOrbEnabled) "ON" else "OFF"}",
                        icon = Icons.Rounded.Palette,
                        accent = KronoColors.ChronoAmber,
                        onClick = { activeGroup = "APPEARANCE" },
                    )
                    SettingsGroupCard(
                        title = "Moteur & Navigation",
                        subtitle = "${settings.searchEngine.displayName} / ${if (settings.desktopModeByDefault) "Mode PC" else "Mode Mobile"}",
                        icon = Icons.Rounded.TravelExplore,
                        accent = Color(0xFF06B6D4),
                        onClick = { activeGroup = "NAVIGATION" },
                    )
                    SettingsGroupCard(
                        title = "Téléchargements (IDM)",
                        subtitle = "${settings.maxConcurrentDownloads} simultanés / ×${settings.defaultDownloadSegments} seg${if (settings.wifiOnlyDownloads) " / Wi-Fi seul" else ""}",
                        icon = Icons.Rounded.Download,
                        accent = KronoColors.SignalEmerald,
                        onClick = { activeGroup = "DOWNLOADS" },
                    )
                    SettingsGroupCard(
                        title = "Tâches Longues & Batterie",
                        subtitle = "${if (isBatteryExempt) "Doze OK" else "Doze actif"} / Gel auto ${if (settings.autoFreezeRestoredTabs) "ON" else "OFF"}",
                        icon = Icons.Rounded.Bolt,
                        accent = KronoColors.SignalEmerald,
                        onClick = { activeGroup = "PERFORMANCE" },
                    )
                    SettingsGroupCard(
                        title = "Confidentialité & Données",
                        subtitle = if (settings.trackingProtectionStrict) "Protection stricte / Nettoyage par site" else "Protection standard / Cookies & cache",
                        icon = Icons.Rounded.Shield,
                        accent = Color(0xFF8B5CF6),
                        onClick = { activeGroup = "PRIVACY" },
                    )
                    SettingsGroupCard(
                        title = "Mises à jour & À propos",
                        subtitle = "v${updateState.currentVersion} / ABI ${KronoUpdateManager.preferredAbiTag()}",
                        icon = Icons.Rounded.SystemUpdate,
                        accent = Color(0xFF3B82F6),
                        onClick = { activeGroup = "ABOUT" },
                    )
                }

                "APPEARANCE" -> {
                    KronoSectionHeader(title = "Thème de l'interface")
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

                    Spacer(Modifier.height(4.dp))
                    KronoSectionHeader(title = "Style & Motif de la page d'accueil")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StartBackgroundStyle.entries.forEach { style ->
                            val selected = settings.startBackground == style
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onUpdateSettings { it.copy(startBackground = style) } }
                                    .padding(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(style.primaryHex), Color(style.secondaryHex)),
                                            ),
                                        )
                                        .border(
                                            if (selected) 2.5.dp else 1.dp,
                                            if (selected) KronoColors.InkPrimary else KronoColors.Hairline,
                                            RoundedCornerShape(16.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = when (style.pattern) {
                                            com.krono.browser.core.storage.StartBackgroundPattern.ARCH_GRID -> "⊞"
                                            com.krono.browser.core.storage.StartBackgroundPattern.TOPO_WAVES -> "◎"
                                            com.krono.browser.core.storage.StartBackgroundPattern.PRISM_GLASS -> "◈"
                                            com.krono.browser.core.storage.StartBackgroundPattern.CONSTELLATION -> "✦"
                                            com.krono.browser.core.storage.StartBackgroundPattern.AURORA_MESH -> "◐"
                                            com.krono.browser.core.storage.StartBackgroundPattern.PURE_MINIMAL -> "◯"
                                        },
                                        fontSize = 20.sp,
                                        color = Color.White.copy(alpha = 0.9f),
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = style.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    KronoSectionHeader(title = "Assistant Vocal")
                    SettingToggleRow(
                        title = "Bulle IA Vocale flottante",
                        subtitle = "Parlez à Krono IA pour scroller, remplir un formulaire, valider ou chercher",
                        checked = settings.voiceOrbEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(voiceOrbEnabled = v) } },
                    )
                }

                "NAVIGATION" -> {
                    KronoSectionHeader(title = "Moteur de recherche par défaut")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SearchEngine.entries.forEach { engine ->
                            val selected = settings.searchEngine == engine
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(KronoRadii.Pill))
                                    .background(if (selected) KronoColors.ChronoAmberDim else KronoColors.Surface)
                                    .border(
                                        1.dp,
                                        if (selected) KronoColors.ChronoAmber else KronoColors.Hairline,
                                        RoundedCornerShape(KronoRadii.Pill),
                                    )
                                    .clickable { onUpdateSettings { it.copy(searchEngine = engine) } }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    text = engine.displayName,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    SettingToggleRow(
                        title = "Contournement auto IzyDownloader (YouTube)",
                        subtitle = "Résout automatiquement les blocages YouTube via votre connexion locale sans rien configurer",
                        checked = settings.izyAutoBypassEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(izyAutoBypassEnabled = v) } },
                    )
                    SettingToggleRow(
                        title = "Mode PC (Desktop) par défaut",
                        subtitle = "Charge automatiquement les sites en version ordinateur",
                        checked = settings.desktopModeByDefault,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(desktopModeByDefault = v) } },
                    )
                    SettingToggleRow(
                        title = "Mode Développeur / Avancé",
                        subtitle = "Active les outils avancés (extensions, tâches longues, debug)",
                        checked = settings.developerMode,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(developerMode = v) } },
                    )

                    Spacer(Modifier.height(8.dp))
                    KronoSectionHeader(title = "Réseau & Proxy (HTTP / SOCKS5)")
                    Text(
                        text = "Appliqué à Krono IA et aux requêtes directes. Pour router toutes les pages web GeckoView, utilise un VPN système.",
                        fontSize = 11.5.sp,
                        color = KronoColors.InkSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.krono.browser.core.storage.ProxyMode.entries.forEach { mode ->
                            val selected = settings.proxyMode == mode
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
                                    .clickable { onUpdateSettings { it.copy(proxyMode = mode) } }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = mode.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (settings.proxyMode != com.krono.browser.core.storage.ProxyMode.SYSTEM) {
                        var hostDraft by remember(settings.proxyHost) { mutableStateOf(settings.proxyHost) }
                        var portDraft by remember(settings.proxyPort) { mutableStateOf(settings.proxyPort.toString()) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            androidx.compose.material3.OutlinedTextField(
                                value = hostDraft,
                                onValueChange = {
                                    hostDraft = it
                                    onUpdateSettings { s -> s.copy(proxyHost = it.trim()) }
                                },
                                label = { Text("Hôte / IP") },
                                singleLine = true,
                                modifier = Modifier.weight(2f),
                            )
                            androidx.compose.material3.OutlinedTextField(
                                value = portDraft,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(5)
                                    portDraft = digits
                                    digits.toIntOrNull()?.takeIf { it in 1..65535 }?.let { p ->
                                        onUpdateSettings { s -> s.copy(proxyPort = p) }
                                    }
                                },
                                label = { Text("Port") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                "DOWNLOADS" -> {
                    KronoSectionHeader(title = "Téléchargements simultanés")
                    Text(
                        text = "Nombre maximal de téléchargements actifs en même temps. Les suivants attendent proprement en file d'attente.",
                        fontSize = 12.sp,
                        color = KronoColors.InkSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(1, 2, 3, 4, 5).forEach { count ->
                            val selected = settings.maxConcurrentDownloads == count
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(KronoRadii.Pill))
                                    .background(if (selected) KronoColors.SignalEmeraldDim else KronoColors.Surface)
                                    .border(
                                        1.dp,
                                        if (selected) KronoColors.SignalEmerald else KronoColors.Hairline,
                                        RoundedCornerShape(KronoRadii.Pill),
                                    )
                                    .clickable { onUpdateSettings { it.copy(maxConcurrentDownloads = count) } }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$count",
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) KronoColors.SignalEmerald else KronoColors.InkPrimary,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    KronoSectionHeader(title = "Segments IDM par défaut")
                    Text(
                        text = "Accélère les gros fichiers directs en découpant la requête en plusieurs flux parallèles.",
                        fontSize = 12.sp,
                        color = KronoColors.InkSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(1, 2, 4, 8).forEach { segs ->
                            val selected = settings.defaultDownloadSegments == segs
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
                                    .clickable { onUpdateSettings { it.copy(defaultDownloadSegments = segs) } }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "×$segs",
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    KronoSectionHeader(title = "Réseau & Fiabilité")
                    SettingToggleRow(
                        title = "Reprise auto sur coupure réseau",
                        subtitle = "Relance automatiquement un téléchargement interrompu jusqu'à 8 fois",
                        checked = settings.autoRetryOnNetworkDrop,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoRetryOnNetworkDrop = v) } },
                    )
                    SettingToggleRow(
                        title = "Télécharger uniquement en Wi-Fi",
                        subtitle = "Met les nouveaux téléchargements en file d'attente sur données mobiles",
                        checked = settings.wifiOnlyDownloads,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(wifiOnlyDownloads = v) } },
                    )
                    SettingToggleRow(
                        title = "Contournement auto IzyDownloader (YouTube)",
                        subtitle = "Renouvelle automatiquement les liens YouTube expirés sans interrompre le téléchargement",
                        checked = settings.izyAutoBypassEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(izyAutoBypassEnabled = v) } },
                    )
                }

                "PERFORMANCE" -> {
                    SettingToggleRow(
                        title = "Geler les onglets au redémarrage",
                        subtitle = "0 Mo RAM sur les anciens onglets jusqu'au clic",
                        checked = settings.autoFreezeRestoredTabs,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoFreezeRestoredTabs = v) } },
                    )
                    SettingToggleRow(
                        title = "CPU Lock par défaut en Tâche Longue",
                        subtitle = "Garde le processeur réveillé écran éteint (Google Colab, builds)",
                        checked = settings.wakeLockByDefault,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(wakeLockByDefault = v) } },
                    )
                    KronoActionChip(
                        label = if (isBatteryExempt) "Batterie (Doze) : Exemptée ✓" else "Exclure Krono de l'optimisation batterie",
                        icon = Icons.Filled.Shield,
                        active = isBatteryExempt,
                        activeAccent = KronoColors.SignalEmerald,
                        activeBg = KronoColors.SignalEmeraldDim,
                        onClick = onRequestBatteryExemption,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                "PRIVACY" -> {
                    SettingToggleRow(
                        title = "Protection anti-pistage stricte",
                        subtitle = "Bloque les traqueurs et scripts publicitaires",
                        checked = settings.trackingProtectionStrict,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(trackingProtectionStrict = v) } },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Card))
                            .background(KronoColors.Surface)
                            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Card))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Effacer les données d'un site précis (cookies, cache, stockage)",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = KronoColors.InkPrimary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(KronoRadii.Control))
                                    .background(KronoColors.SurfaceElevated)
                                    .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Language,
                                    contentDescription = null,
                                    tint = KronoColors.InkMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    value = siteHostInput,
                                    onValueChange = { siteHostInput = it },
                                    singleLine = true,
                                    textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 13.sp),
                                    cursorBrush = SolidColor(KronoColors.ChronoAmber),
                                    modifier = Modifier.fillMaxWidth(),
                                    decorationBox = { inner ->
                                        if (siteHostInput.isEmpty()) Text("ex: youtube.com", fontSize = 12.5.sp, color = KronoColors.InkMuted)
                                        inner()
                                    },
                                )
                            }
                            KronoActionChip(
                                label = "Effacer",
                                icon = Icons.Filled.DeleteOutline,
                                active = siteHostInput.isNotBlank(),
                                activeAccent = KronoColors.AlertTerracotta,
                                activeBg = KronoColors.AlertTerracottaDim,
                                onClick = {
                                    if (siteHostInput.isNotBlank()) confirmClearHost = siteHostInput.trim()
                                },
                            )
                        }

                        if (clearedBanner != null) {
                            Text(
                                text = clearedBanner ?: "",
                                fontSize = 12.sp,
                                color = KronoColors.SignalEmerald,
                            )
                        }

                        HorizontalDivider(color = KronoColors.Hairline)

                        KronoActionChip(
                            label = "Effacer historique, cache & cookies (tous les sites)",
                            icon = Icons.Filled.DeleteOutline,
                            active = true,
                            activeAccent = KronoColors.AlertTerracotta,
                            activeBg = KronoColors.AlertTerracottaDim,
                            onClick = { confirmClearAll = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                "ABOUT" -> {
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
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(11.dp)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Krono Browser v${updateState.currentVersion}",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = KronoColors.InkPrimary,
                                )
                                Text(
                                    text = "Développé par Nelsius Studio • ABI ${KronoUpdateManager.preferredAbiTag()}",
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

                    Spacer(Modifier.height(6.dp))
                    KronoSectionHeader(title = "Journal de diagnostic")
                    val localContext = androidx.compose.ui.platform.LocalContext.current
                    val logEntries by com.krono.browser.core.storage.KronoDiagnosticLogger.entries.collectAsStateWithLifecycle()
                    val logCount = logEntries.size
                    val recentLogs = logEntries.takeLast(12).reversed()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Card))
                            .background(KronoColors.Surface)
                            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Card))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${com.krono.browser.core.storage.KronoDiagnosticLogger.detectNetworkSummary(localContext)} • $logCount événement(s) enregistré(s)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.InkPrimary,
                        )
                        if (recentLogs.isEmpty()) {
                            Text(
                                text = "Aucun événement récent.",
                                fontSize = 11.5.sp,
                                color = KronoColors.InkMuted,
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(KronoColors.Canvas)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                recentLogs.forEach { entry ->
                                    Text(
                                        text = entry.formatLine(),
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        color = when (entry.level) {
                                            "ERROR" -> KronoColors.AlertTerracotta
                                            "WARN" -> KronoColors.ChronoAmber
                                            else -> KronoColors.InkSecondary
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            KronoActionChip(
                                label = "Copier les logs",
                                icon = Icons.Filled.ContentCopy,
                                active = false,
                                onClick = {
                                    val txt = com.krono.browser.core.storage.KronoDiagnosticLogger.exportText()
                                    val cm = localContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Krono Logs", txt))
                                    android.widget.Toast.makeText(localContext, "Logs copiés ✓", android.widget.Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            KronoActionChip(
                                label = "Effacer",
                                icon = Icons.Filled.DeleteOutline,
                                active = false,
                                onClick = {
                                    com.krono.browser.core.storage.KronoDiagnosticLogger.clear()
                                    android.widget.Toast.makeText(localContext, "Journal effacé", android.widget.Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(0.75f),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            containerColor = KronoColors.Surface,
            titleContentColor = KronoColors.InkPrimary,
            textContentColor = KronoColors.InkSecondary,
            title = { Text("Tout effacer ?", fontWeight = FontWeight.Bold) },
            text = { Text("L'historique, les cookies, le cache et le stockage local de tous les sites seront supprimés.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearBrowsingData()
                        clearedBanner = "Données de tous les sites effacées ✓"
                        confirmClearAll = false
                    },
                ) {
                    Text("Tout effacer", color = KronoColors.AlertTerracotta, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text("Annuler", color = KronoColors.InkSecondary)
                }
            },
        )
    }

    val hostToClear = confirmClearHost
    if (hostToClear != null) {
        AlertDialog(
            onDismissRequest = { confirmClearHost = null },
            containerColor = KronoColors.Surface,
            titleContentColor = KronoColors.InkPrimary,
            textContentColor = KronoColors.InkSecondary,
            title = { Text("Effacer $hostToClear ?", fontWeight = FontWeight.Bold) },
            text = { Text("Les cookies, le cache et les données locales enregistrées par $hostToClear seront supprimés.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ok = onClearSiteData(hostToClear)
                        clearedBanner = if (ok) "Données de $hostToClear effacées ✓" else "Domaine invalide"
                        siteHostInput = ""
                        confirmClearHost = null
                    },
                ) {
                    Text("Effacer", color = KronoColors.AlertTerracotta, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearHost = null }) {
                    Text("Annuler", color = KronoColors.InkSecondary)
                }
            },
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Card))
            .background(KronoColors.Surface)
            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Card))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = KronoColors.InkPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = KronoColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = KronoColors.InkMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * True Full-Screen 3-Step Welcome Onboarding Flow (NOT a modal):
 * - Step 1: Brand welcome + Live Theme selector (System / Dark / Light)
 * - Step 2: Live Start Background selector + Default Search Engine
 * - Step 3: Profile choice (Essentiel vs Développeur / Avancé)
 */
@Composable
fun KronoOnboardingScreen(
    settings: KronoSettings,
    onUpdateSettings: ((KronoSettings) -> KronoSettings) -> Unit,
    onFinish: () -> Unit,
) {
    var step by remember { mutableStateOf(0) }
    val ambientPrimary = Color(settings.startBackground.primaryHex).copy(alpha = 0.28f)
    val ambientSecondary = Color(settings.startBackground.secondaryHex).copy(alpha = 0.16f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KronoColors.Canvas)
            .background(
                Brush.verticalGradient(
                    colors = listOf(ambientPrimary, ambientSecondary, Color.Transparent),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: Step indicator + Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Étape ${step + 1} sur 3",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KronoColors.InkSecondary,
                )
                TextButton(onClick = onFinish) {
                    Text(
                        text = "Passer",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = KronoColors.InkSecondary,
                    )
                }
            }

            // Center Step Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                when (step) {
                    0 -> {
                        Image(
                            painter = painterResource(id = R.mipmap.ic_launcher),
                            contentDescription = "Krono Browser",
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(20.dp)),
                        )
                        Spacer(Modifier.height(22.dp))
                        Text(
                            text = "Bienvenue dans Krono",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            color = KronoColors.InkPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Développé par Nelsius Studio. Rapide au quotidien, conçu pour les tâches longues et les téléchargements sans coupure.",
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            color = KronoColors.InkSecondary,
                        )
                        Spacer(Modifier.height(28.dp))
                        Text(
                            text = "Choisis ton thème",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.InkPrimary,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ThemePreference.entries.forEach { pref ->
                                val active = settings.themePreference == pref
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(KronoRadii.Card))
                                        .background(if (active) KronoColors.ChronoAmberDim else KronoColors.Surface)
                                        .border(
                                            if (active) 2.dp else 1.dp,
                                            if (active) KronoColors.ChronoAmber else KronoColors.Hairline,
                                            RoundedCornerShape(KronoRadii.Card),
                                        )
                                        .clickable { onUpdateSettings { it.copy(themePreference = pref) } }
                                        .padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = pref.label,
                                        fontSize = 14.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        Text(
                            text = "Personnalise ton accueil",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            color = KronoColors.InkPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Sélectionne l'ambiance visuelle de ta page d'ouverture et ton moteur de recherche préféré.",
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            color = KronoColors.InkSecondary,
                        )
                        Spacer(Modifier.height(24.dp))
                        Text(
                            text = "Fond d'accueil (aperçu en direct)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.InkPrimary,
                        )
                        Spacer(Modifier.height(12.dp))
                        val bgRows = StartBackgroundStyle.entries.chunked(3)
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            bgRows.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    row.forEach { style ->
                                        val active = settings.startBackground == style
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(KronoRadii.Card))
                                                .background(KronoColors.Surface)
                                                .border(
                                                    if (active) 2.dp else 1.dp,
                                                    if (active) KronoColors.ChronoAmber else KronoColors.Hairline,
                                                    RoundedCornerShape(KronoRadii.Card),
                                                )
                                                .clickable { onUpdateSettings { it.copy(startBackground = style) } }
                                                .padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(42.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        Brush.linearGradient(
                                                            listOf(Color(style.primaryHex), Color(style.secondaryHex)),
                                                        ),
                                                    ),
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = style.label.substringBefore(" "),
                                                fontSize = 11.5.sp,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                color = if (active) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                        Text(
                            text = "Moteur de recherche",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.InkPrimary,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SearchEngine.entries.forEach { engine ->
                                val active = settings.searchEngine == engine
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(KronoRadii.Pill))
                                        .background(if (active) KronoColors.ChronoAmberDim else KronoColors.Surface)
                                        .border(
                                            1.dp,
                                            if (active) KronoColors.ChronoAmber else KronoColors.Hairline,
                                            RoundedCornerShape(KronoRadii.Pill),
                                        )
                                        .clickable { onUpdateSettings { it.copy(searchEngine = engine) } }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        text = engine.displayName,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = "Comment utilises-tu ton navigateur ?",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            color = KronoColors.InkPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Tout reste personnalisable à tout moment dans Paramètres.",
                            fontSize = 14.5.sp,
                            color = KronoColors.InkSecondary,
                        )
                        Spacer(Modifier.height(24.dp))

                        OnboardingProfileCard(
                            title = "Mode Essentiel",
                            subtitle = "Interface épurée et rapide pour naviguer, télécharger des vidéos avec IzyDownloader et gérer tes fichiers simplement.",
                            selected = !settings.developerMode,
                            onClick = { onUpdateSettings { it.copy(developerMode = false) } },
                        )
                        Spacer(Modifier.height(12.dp))
                        OnboardingProfileCard(
                            title = "Mode Développeur & Avancé",
                            subtitle = "Active les outils pro : Tâches Longues (Colab), extensions Firefox (.xpi), écran partagé et IA universelle.",
                            selected = settings.developerMode,
                            onClick = { onUpdateSettings { it.copy(developerMode = true) } },
                        )
                    }
                }
            }

            // Bottom Navigation Bar: Step Dots + Back / Next / Finish
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step > 0) {
                    TextButton(onClick = { step -= 1 }) {
                        Text(
                            text = "Précédent",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.InkSecondary,
                        )
                    }
                } else {
                    Spacer(Modifier.width(72.dp))
                }

                // Step Dots
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0..2) {
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (step == i) 22.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (step == i) KronoColors.ChronoAmber else KronoColors.HairlineStrong),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(KronoColors.ChronoAmber)
                        .clickable {
                            if (step < 2) step += 1 else onFinish()
                        }
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = if (step < 2) "Suivant" else "Commencer",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingProfileCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Card))
            .background(if (selected) KronoColors.ChronoAmberDim else KronoColors.Surface)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) KronoColors.ChronoAmber else KronoColors.Hairline,
                RoundedCornerShape(KronoRadii.Card),
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) KronoColors.ChronoAmber else KronoColors.InkPrimary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = KronoColors.InkSecondary,
        )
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
