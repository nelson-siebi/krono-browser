package com.krono.browser.feature.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoActionChip
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoPillBadge
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSheetHandle

@Composable
fun AiAssistantSheetContent(
    uiState: AiUiState,
    activeTabTitle: String?,
    activeTabUrl: String?,
    onSendPrompt: (String) -> Unit,
    onSaveConfig: (AiProvider, String, String, String) -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var input by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(uiState.apiKey.isBlank()) }
    var providerDraft by remember(uiState.provider) { mutableStateOf(uiState.provider) }
    var keyDraft by remember(uiState.apiKey) { mutableStateOf(uiState.apiKey) }
    var modelDraft by remember(uiState.modelName) { mutableStateOf(uiState.modelName) }
    var endpointDraft by remember(uiState.customEndpoint) { mutableStateOf(uiState.customEndpoint) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KronoColors.Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        KronoSheetHandle()

        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = KronoColors.ChronoAmber,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Krono IA",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = KronoColors.InkPrimary,
                    )
                    Text(
                        text = "${uiState.provider.displayName} • Module lazy",
                        fontSize = 11.5.sp,
                        color = KronoColors.InkSecondary,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { showSettings = !showSettings }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = "Configurer clé API",
                        tint = if (showSettings) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (uiState.messages.isNotEmpty()) {
                    IconButton(onClick = onClearChat, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Effacer",
                            tint = KronoColors.InkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (!activeTabUrl.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            KronoPillBadge(
                text = "Contexte : ${activeTabTitle?.take(36) ?: activeTabUrl.take(36)}",
                containerColor = KronoColors.SurfaceElevated,
                contentColor = KronoColors.InkSecondary,
            )
        }

        // Collapsible BYOK Provider Configuration
        if (showSettings) {
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(KronoRadii.Card))
                    .background(KronoColors.SurfaceElevated)
                    .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Card))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiProvider.entries.forEach { p ->
                        KronoActionChip(
                            label = if (p == AiProvider.GEMINI) "Gemini" else "OpenAI / Ollama",
                            icon = Icons.Filled.Key,
                            active = providerDraft == p,
                            onClick = {
                                providerDraft = p
                                modelDraft = p.defaultModel
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                AiConfigField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    placeholder = "Clé API (stockée localement sur l'appareil)",
                    isSecret = true,
                )
                AiConfigField(
                    value = modelDraft,
                    onValueChange = { modelDraft = it },
                    placeholder = "Modèle (ex: gemini-2.5-flash)",
                )
                if (providerDraft == AiProvider.OPENAI_COMPAT) {
                    AiConfigField(
                        value = endpointDraft,
                        onValueChange = { endpointDraft = it },
                        placeholder = "Endpoint (ex: http://10.0.2.2:11434/v1/chat/completions)",
                    )
                }
                KronoActionChip(
                    label = "Enregistrer la configuration",
                    icon = Icons.Filled.AutoAwesome,
                    active = true,
                    activeAccent = KronoColors.SignalEmerald,
                    activeBg = KronoColors.SignalEmeraldDim,
                    onClick = {
                        onSaveConfig(providerDraft, keyDraft, modelDraft, endpointDraft)
                        showSettings = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (uiState.errorMessage != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = uiState.errorMessage,
                fontSize = 12.sp,
                color = KronoColors.AlertTerracotta,
            )
        }

        Spacer(Modifier.height(12.dp))

        // Quick-Prompt Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KronoAiManager.QuickPrompts.forEach { suggestion ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(KronoColors.SurfaceElevated)
                        .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Pill))
                        .clickable { onSendPrompt(suggestion) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = suggestion,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = KronoColors.InkPrimary,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Messages Thread
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.messages.isEmpty()) {
                item {
                    Text(
                        text = "Pose une question sur ta page active (Google Colab, documentation, erreur de code…) ou choisis un raccourci ci-dessus.",
                        fontSize = 13.sp,
                        color = KronoColors.InkSecondary,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            } else {
                items(uiState.messages, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (msg.isUser) KronoColors.ChronoAmberDim else KronoColors.SurfaceElevated,
                                )
                                .border(
                                    1.dp,
                                    if (msg.isUser) KronoColors.ChronoAmber.copy(alpha = 0.45f) else KronoColors.Hairline,
                                    RoundedCornerShape(16.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = msg.text,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = KronoColors.InkPrimary,
                            )
                        }
                    }
                }
            }

            if (uiState.isThinking) {
                item {
                    Text(
                        text = "Krono IA réfléchit…",
                        fontSize = 12.sp,
                        color = KronoColors.ChronoAmber,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Prompt Input Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(KronoRadii.Pill))
                .background(KronoColors.SurfaceElevated)
                .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Pill))
                .padding(start = 14.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 13.5.sp),
                cursorBrush = SolidColor(KronoColors.ChronoAmber),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (input.isNotBlank()) {
                            onSendPrompt(input)
                            input = ""
                        }
                    },
                ),
                decorationBox = { inner ->
                    if (input.isEmpty()) {
                        Text(
                            text = "Demander à Krono IA…",
                            fontSize = 13.5.sp,
                            color = KronoColors.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                },
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(KronoColors.ChronoAmber)
                    .clickable {
                        if (input.isNotBlank()) {
                            onSendPrompt(input)
                            input = ""
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Envoyer",
                    tint = Color(0xFF111111),
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun AiConfigField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isSecret: Boolean = false,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Control))
            .background(KronoColors.Surface)
            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = if (isSecret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 12.5.sp),
            cursorBrush = SolidColor(KronoColors.ChronoAmber),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(text = placeholder, fontSize = 12.sp, color = KronoColors.InkMuted)
                }
                inner()
            },
        )
    }
}
