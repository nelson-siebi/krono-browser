package com.krono.browser.feature.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoActionChip
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSectionHeader
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.extensions.ExtensionsUiState
import com.krono.browser.core.extensions.KronoExtensionManager

@Composable
fun ExtensionsSheetContent(
    uiState: ExtensionsUiState,
    onInstallUrl: (String) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onUninstall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var xpiUrlInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KronoColors.Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Extensions Firefox (.xpi)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KronoColors.InkPrimary,
                )
                Text(
                    text = "${uiState.installed.size} installée(s) • GeckoView WebExtensionController",
                    style = KronoType.MonoData.copy(fontSize = 11.sp),
                    color = KronoColors.InkSecondary,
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

        Spacer(Modifier.height(12.dp))

        // Direct .xpi URL installer
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(KronoRadii.Control))
                    .background(KronoColors.SurfaceElevated)
                    .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Control))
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
                            Text(
                                text = "URL d'un fichier .xpi (addons.mozilla.org…)",
                                fontSize = 12.sp,
                                color = KronoColors.InkMuted,
                            )
                        }
                        inner()
                    },
                )
            }

            KronoActionChip(
                label = if (uiState.isInstalling) "…" else "Installer",
                icon = Icons.Filled.Add,
                active = true,
                onClick = {
                    if (xpiUrlInput.isNotBlank() && !uiState.isInstalling) {
                        onInstallUrl(xpiUrlInput)
                        xpiUrlInput = ""
                    }
                },
            )
        }

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.installed.isNotEmpty()) {
                item {
                    KronoSectionHeader(
                        title = "Extensions installées",
                        trailing = "${uiState.installed.size}",
                    )
                }
                items(uiState.installed, key = { it.id }) { ext ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Control))
                            .background(KronoColors.SurfaceElevated)
                            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Extension,
                            contentDescription = null,
                            tint = if (ext.isEnabled) KronoColors.SignalEmerald else KronoColors.InkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ext.name,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = KronoColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "v${ext.version}",
                                style = KronoType.MonoData.copy(fontSize = 11.sp),
                                color = KronoColors.InkMuted,
                            )
                        }
                        Switch(
                            checked = ext.isEnabled,
                            onCheckedChange = { onToggleEnabled(ext.id, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = KronoColors.Canvas,
                                checkedTrackColor = KronoColors.SignalEmerald,
                            ),
                        )
                        if (!ext.isBuiltIn) {
                            IconButton(
                                onClick = { onUninstall(ext.id) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Désinstaller",
                                    tint = KronoColors.InkMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                KronoSectionHeader(
                    title = "Catalogue rapide Mozilla AMO",
                    trailing = "1-CLIC",
                )
            }
            items(KronoExtensionManager.CuratedCatalog, key = { it.slug }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KronoRadii.Control))
                        .background(KronoColors.SurfaceElevated)
                        .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = KronoColors.InkPrimary,
                        )
                        Text(
                            text = item.summary,
                            fontSize = 11.5.sp,
                            color = KronoColors.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    KronoActionChip(
                        label = "Ajouter",
                        icon = Icons.Filled.Add,
                        active = false,
                        onClick = { if (!uiState.isInstalling) onInstallUrl(item.xpiUrl) },
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}
