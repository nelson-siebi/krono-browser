package com.krono.browser.feature.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Verified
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoActionChip
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoPillBadge
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSectionHeader
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.extensions.CuratedExtension
import com.krono.browser.core.extensions.ExtensionsUiState
import com.krono.browser.core.extensions.KronoExtensionItem
import com.krono.browser.core.extensions.KronoExtensionManager
import kotlin.math.abs

private enum class ExtensionsTab {
    LIBRARY,
    DISCOVER,
}

private sealed interface ExtensionLabDetail {
    data class Installed(val item: KronoExtensionItem) : ExtensionLabDetail
    data class Catalog(val item: CuratedExtension) : ExtensionLabDetail
}

/**
 * Chrome Web Store / Firefox Add-ons grade Extensions Library & Laboratory:
 * - Two clean views: "Ma Bibliothèque" (installed) & "Découvrir" (curated Mozilla AMO)
 * - Real search bar + category filter chips + custom .xpi URL installer
 * - Dedicated Detail Laboratory view per extension with icon, creator, version, permissions, and controls
 */
@Composable
fun ExtensionsSheetContent(
    uiState: ExtensionsUiState,
    onInstallUrl: (String) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onUninstall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTab by remember { mutableStateOf(if (uiState.installed.isEmpty()) ExtensionsTab.DISCOVER else ExtensionsTab.LIBRARY) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Toutes") }
    var showCustomUrlBar by remember { mutableStateOf(false) }
    var xpiUrlInput by remember { mutableStateOf("") }
    var inspectedDetail by remember { mutableStateOf<ExtensionLabDetail?>(null) }

    // If inspecting a specific extension in the Laboratory Detail view:
    val detail = inspectedDetail
    if (detail != null) {
        ExtensionLaboratoryDetailView(
            detail = detail,
            isInstalling = uiState.isInstalling,
            onBack = { inspectedDetail = null },
            onInstallUrl = { url ->
                onInstallUrl(url)
                inspectedDetail = null
                activeTab = ExtensionsTab.LIBRARY
            },
            onToggleEnabled = { id, enabled -> onToggleEnabled(id, enabled) },
            onUninstall = { id ->
                onUninstall(id)
                inspectedDetail = null
            },
            modifier = modifier,
        )
        return
    }

    val categories = listOf("Toutes", "Sécurité", "Vie privée", "Apparence", "Productivité", "Média", "DevTools")

    val filteredInstalled = remember(uiState.installed, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) uiState.installed
        else uiState.installed.filter {
            it.name.lowercase().contains(q) || it.creator.lowercase().contains(q) || it.description.lowercase().contains(q)
        }
    }

    val filteredCatalog = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        KronoExtensionManager.CuratedCatalog.filter { ext ->
            val matchCat = selectedCategory == "Toutes" || ext.category == selectedCategory
            val matchQ = q.isEmpty() || ext.name.lowercase().contains(q) || ext.creator.lowercase().contains(q) || ext.summary.lowercase().contains(q)
            matchCat && matchQ
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KronoColors.Canvas)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // Segmented Library / Discover Tabs + Custom .xpi URL Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(KronoRadii.Pill))
                    .background(KronoColors.Surface)
                    .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Pill))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ExtSegmentPill(
                    label = "Ma Bibliothèque (${uiState.installed.size})",
                    selected = activeTab == ExtensionsTab.LIBRARY,
                    onClick = { activeTab = ExtensionsTab.LIBRARY },
                    modifier = Modifier.weight(1f),
                )
                ExtSegmentPill(
                    label = "Découvrir (AMO)",
                    selected = activeTab == ExtensionsTab.DISCOVER,
                    onClick = { activeTab = ExtensionsTab.DISCOVER },
                    modifier = Modifier.weight(1f),
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (showCustomUrlBar) KronoColors.ChronoAmberDim else KronoColors.Surface)
                    .border(
                        1.dp,
                        if (showCustomUrlBar) KronoColors.ChronoAmber else KronoColors.Hairline,
                        CircleShape,
                    )
                    .clickable { showCustomUrlBar = !showCustomUrlBar },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = "Installer par URL .xpi",
                    tint = if (showCustomUrlBar) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        if (uiState.statusMessage != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = uiState.statusMessage ?: "",
                style = KronoType.MonoData.copy(fontSize = 11.5.sp),
                color = KronoColors.SignalEmerald,
            )
        }
        if (uiState.errorMessage != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = uiState.errorMessage ?: "",
                style = KronoType.MonoData.copy(fontSize = 11.5.sp),
                color = KronoColors.AlertTerracotta,
            )
        }

        // Optional Direct .xpi URL Installer
        if (showCustomUrlBar) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(KronoRadii.Control))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.ChronoAmber.copy(alpha = 0.5f), RoundedCornerShape(KronoRadii.Control))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = xpiUrlInput,
                        onValueChange = { xpiUrlInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 13.sp),
                        cursorBrush = SolidColor(KronoColors.ChronoAmber),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (xpiUrlInput.isNotBlank()) {
                                    onInstallUrl(xpiUrlInput)
                                    xpiUrlInput = ""
                                }
                            },
                        ),
                        decorationBox = { inner ->
                            if (xpiUrlInput.isEmpty()) {
                                Text("Coller une URL .xpi directe…", fontSize = 12.sp, color = KronoColors.InkMuted)
                            }
                            inner()
                        },
                    )
                }
                KronoActionChip(
                    label = if (uiState.isInstalling) "…" else "Installer",
                    icon = Icons.Rounded.Add,
                    active = true,
                    onClick = {
                        if (xpiUrlInput.isNotBlank() && !uiState.isInstalling) {
                            onInstallUrl(xpiUrlInput)
                            xpiUrlInput = ""
                        }
                    },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Library Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(KronoRadii.Pill))
                .background(KronoColors.Surface)
                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Pill))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = KronoColors.InkMuted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 13.5.sp),
                cursorBrush = SolidColor(KronoColors.ChronoAmber),
                decorationBox = { inner ->
                    if (searchQuery.isEmpty()) {
                        Text("Rechercher une extension, un créateur…", fontSize = 13.sp, color = KronoColors.InkMuted)
                    }
                    inner()
                },
            )
        }

        if (activeTab == ExtensionsTab.DISCOVER) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                categories.forEach { cat ->
                    val sel = selectedCategory == cat
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(KronoRadii.Pill))
                            .background(if (sel) KronoColors.ChronoAmberDim else KronoColors.Surface)
                            .border(
                                1.dp,
                                if (sel) KronoColors.ChronoAmber else KronoColors.Hairline,
                                RoundedCornerShape(KronoRadii.Pill),
                            )
                            .clickable { selectedCategory = cat }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = cat,
                            fontSize = 12.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (activeTab == ExtensionsTab.LIBRARY) {
                if (filteredInstalled.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(KronoRadii.Card))
                                .background(KronoColors.Surface)
                                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Card))
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = KronoColors.ChronoAmber,
                                modifier = Modifier.size(36.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Aucune extension installée",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = KronoColors.InkPrimary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Explorez le catalogue Mozilla AMO pour installer uBlock Origin, Dark Reader, Bitwarden ou vos propres fichiers .xpi.",
                                fontSize = 12.5.sp,
                                color = KronoColors.InkSecondary,
                            )
                            Spacer(Modifier.height(12.dp))
                            KronoActionChip(
                                label = "Explorer le catalogue",
                                icon = Icons.Rounded.Add,
                                active = true,
                                onClick = { activeTab = ExtensionsTab.DISCOVER },
                            )
                        }
                    }
                } else {
                    items(filteredInstalled, key = { it.id }) { ext ->
                        InstalledExtensionLabCard(
                            ext = ext,
                            onInspect = { inspectedDetail = ExtensionLabDetail.Installed(ext) },
                            onToggleEnabled = { enabled -> onToggleEnabled(ext.id, enabled) },
                            onUninstall = { onUninstall(ext.id) },
                        )
                    }
                }
            } else {
                items(filteredCatalog, key = { it.slug }) { item ->
                    CatalogExtensionLabCard(
                        item = item,
                        isInstalling = uiState.isInstalling,
                        onInspect = { inspectedDetail = ExtensionLabDetail.Catalog(item) },
                        onInstall = { onInstallUrl(item.xpiUrl) },
                    )
                }
            }
        }
    }
}

@Composable
private fun InstalledExtensionLabCard(
    ext: KronoExtensionItem,
    onInspect: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onUninstall: () -> Unit,
) {
    val badgeColor = remember(ext.id) { extAccentColor(ext.name) }
    val badgeText = ext.name.trim().take(2).uppercase().ifBlank { "EX" }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Card))
            .background(KronoColors.Surface)
            .border(
                1.dp,
                if (ext.isEnabled) KronoColors.SignalEmerald.copy(alpha = 0.35f) else KronoColors.Hairline,
                RoundedCornerShape(KronoRadii.Card),
            )
            .clickable(onClick = onInspect)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(badgeColor, badgeColor.copy(alpha = 0.7f)))),
                contentAlignment = Alignment.Center,
            ) {
                Text(badgeText, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ext.name,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = KronoColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "par ${ext.creator} • v${ext.version}",
                    fontSize = 11.5.sp,
                    color = KronoColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = ext.isEnabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = KronoColors.SignalEmerald,
                ),
            )
        }

        Text(
            text = ext.description,
            fontSize = 12.5.sp,
            color = KronoColors.InkSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KronoPillBadge(
                text = if (ext.isEnabled) "Active" else "Désactivée",
                containerColor = if (ext.isEnabled) KronoColors.SignalEmeraldDim else KronoColors.SurfaceElevated,
                contentColor = if (ext.isEnabled) KronoColors.SignalEmerald else KronoColors.InkMuted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Laboratoire & Détails ›",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KronoColors.ChronoAmber,
                )
                if (!ext.isBuiltIn) {
                    IconButton(onClick = onUninstall, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Désinstaller",
                            tint = KronoColors.InkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogExtensionLabCard(
    item: CuratedExtension,
    isInstalling: Boolean,
    onInspect: () -> Unit,
    onInstall: () -> Unit,
) {
    val accent = Color(item.accentHex)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Card))
            .background(KronoColors.Surface)
            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Card))
            .clickable(onClick = onInspect)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.72f)))),
                contentAlignment = Alignment.Center,
            ) {
                Text(item.badgeText, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = item.name,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = KronoColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = "par ${item.creator} • ${item.rating}",
                    fontSize = 11.5.sp,
                    color = KronoColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            KronoActionChip(
                label = if (isInstalling) "…" else "Installer",
                icon = Icons.Rounded.Add,
                active = true,
                onClick = { if (!isInstalling) onInstall() },
            )
        }

        Text(
            text = item.summary,
            fontSize = 12.5.sp,
            color = KronoColors.InkSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KronoPillBadge(
                text = item.category,
                containerColor = accent.copy(alpha = 0.14f),
                contentColor = accent,
            )
            Text(
                text = "Voir la fiche laboratoire ›",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = KronoColors.ChronoAmber,
            )
        }
    }
}

@Composable
private fun ExtensionLaboratoryDetailView(
    detail: ExtensionLabDetail,
    isInstalling: Boolean,
    onBack: () -> Unit,
    onInstallUrl: (String) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onUninstall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = when (detail) {
        is ExtensionLabDetail.Installed -> detail.item.name
        is ExtensionLabDetail.Catalog -> detail.item.name
    }
    val creator = when (detail) {
        is ExtensionLabDetail.Installed -> detail.item.creator
        is ExtensionLabDetail.Catalog -> detail.item.creator
    }
    val description = when (detail) {
        is ExtensionLabDetail.Installed -> detail.item.description
        is ExtensionLabDetail.Catalog -> detail.item.summary
    }
    val permissions = when (detail) {
        is ExtensionLabDetail.Installed -> detail.item.permissions
        is ExtensionLabDetail.Catalog -> detail.item.permissions
    }
    val badgeText = when (detail) {
        is ExtensionLabDetail.Installed -> detail.item.name.take(2).uppercase()
        is ExtensionLabDetail.Catalog -> detail.item.badgeText
    }
    val accent = when (detail) {
        is ExtensionLabDetail.Installed -> extAccentColor(detail.item.name)
        is ExtensionLabDetail.Catalog -> Color(detail.item.accentHex)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KronoColors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(KronoRadii.Pill))
                .clickable(onClick = onBack)
                .padding(vertical = 4.dp, horizontal = 4.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Retour",
                tint = KronoColors.InkPrimary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Retour à la bibliothèque",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = KronoColors.InkPrimary,
            )
        }

        // Laboratory Header Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(KronoRadii.Card))
                .background(KronoColors.Surface)
                .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Card))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.7f)))),
                contentAlignment = Alignment.Center,
            ) {
                Text(badgeText, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = KronoColors.InkPrimary)
                Spacer(Modifier.height(2.dp))
                Text("Créateur : $creator", fontSize = 12.5.sp, color = KronoColors.InkSecondary)
                Spacer(Modifier.height(6.dp))
                when (detail) {
                    is ExtensionLabDetail.Installed -> KronoPillBadge(
                        text = "v${detail.item.version} • ${if (detail.item.isEnabled) "Active" else "Désactivée"}",
                        containerColor = if (detail.item.isEnabled) KronoColors.SignalEmeraldDim else KronoColors.SurfaceElevated,
                        contentColor = if (detail.item.isEnabled) KronoColors.SignalEmerald else KronoColors.InkMuted,
                    )
                    is ExtensionLabDetail.Catalog -> KronoPillBadge(
                        text = "${detail.item.category} • ${detail.item.rating} • Mozilla AMO",
                        containerColor = accent.copy(alpha = 0.16f),
                        contentColor = accent,
                    )
                }
            }
        }

        // Description
        KronoSectionHeader(title = "À propos de cette extension")
        Text(
            text = description,
            fontSize = 13.5.sp,
            color = KronoColors.InkPrimary,
            lineHeight = 20.sp,
        )

        // Permissions & Sandbox Laboratory Info
        KronoSectionHeader(title = "Laboratoire & Permissions")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(KronoRadii.Card))
                .background(KronoColors.Surface)
                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Card))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Security, null, tint = KronoColors.SignalEmerald, modifier = Modifier.size(18.dp))
                Text("Moteur natif GeckoView WebExtensionController", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = KronoColors.InkPrimary)
            }
            if (detail is ExtensionLabDetail.Installed) {
                Text("ID : ${detail.item.id}", style = KronoType.MonoData.copy(fontSize = 11.sp), color = KronoColors.InkMuted)
            }
            HorizontalDivider(color = KronoColors.Hairline)
            if (permissions.isEmpty()) {
                Text("Aucune permission spéciale déclarée.", fontSize = 12.sp, color = KronoColors.InkSecondary)
            } else {
                permissions.forEach { perm ->
                    Text("• $perm", fontSize = 12.5.sp, color = KronoColors.InkSecondary)
                }
            }
        }

        // Primary Actions
        when (detail) {
            is ExtensionLabDetail.Installed -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KronoActionChip(
                        label = if (detail.item.isEnabled) "Désactiver" else "Activer",
                        icon = Icons.Rounded.Extension,
                        active = !detail.item.isEnabled,
                        onClick = { onToggleEnabled(detail.item.id, !detail.item.isEnabled) },
                        modifier = Modifier.weight(1f),
                    )
                    if (!detail.item.isBuiltIn) {
                        KronoActionChip(
                            label = "Supprimer",
                            icon = Icons.Rounded.DeleteOutline,
                            active = true,
                            activeAccent = KronoColors.AlertTerracotta,
                            activeBg = KronoColors.AlertTerracottaDim,
                            onClick = { onUninstall(detail.item.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            is ExtensionLabDetail.Catalog -> {
                KronoActionChip(
                    label = if (isInstalling) "Installation en cours…" else "Installer dans Krono",
                    icon = Icons.Rounded.Add,
                    active = true,
                    activeAccent = KronoColors.SignalEmerald,
                    activeBg = KronoColors.SignalEmeraldDim,
                    onClick = { if (!isInstalling) onInstallUrl(detail.item.xpiUrl) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ExtSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(KronoRadii.Pill))
            .background(if (selected) KronoColors.InkPrimary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) KronoColors.Canvas else KronoColors.InkSecondary,
            maxLines = 1,
        )
    }
}

private fun extAccentColor(seed: String): Color {
    val palette = listOf(
        Color(0xFF4F46E5),
        Color(0xFF0891B2),
        Color(0xFF059669),
        Color(0xFF2563EB),
        Color(0xFF7C3AED),
        Color(0xFFDC2626),
        Color(0xFFD97706),
    )
    return palette[abs(seed.hashCode()) % palette.size]
}
