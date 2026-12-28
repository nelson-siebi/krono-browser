package com.krono.browser.feature.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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
import com.krono.browser.core.designsystem.KronoType

@Composable
fun AiAssistantSheetContent(
    uiState: AiUiState,
    activeTabTitle: String?,
    activeTabUrl: String?,
    openTabsCount: Int = 0,
    onSendPrompt: (String) -> Unit,
    onSaveConfig: (provider: AiProvider, apiKey: String, model: String, endpoint: String, shareTabs: Boolean) -> Unit,
    onTestConnection: () -> Unit = {},
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var promptDraft by remember { mutableStateOf("") }
    var showConfig by remember { mutableStateOf(uiState.provider.requiresApiKey && uiState.apiKey.isBlank()) }

    var cfgProvider by remember(uiState.provider) { mutableStateOf(uiState.provider) }
    var cfgKey by remember(uiState.apiKey) { mutableStateOf(uiState.apiKey) }
    var cfgModel by remember(uiState.modelName) { mutableStateOf(uiState.modelName) }
    var cfgEndpoint by remember(uiState.customEndpoint) { mutableStateOf(uiState.customEndpoint) }
    var cfgShareTabs by remember(uiState.shareOpenTabsContext) { mutableStateOf(uiState.shareOpenTabsContext) }

    val listState = rememberLazyListState()
    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KronoColors.Canvas)
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        // Compact status bar with icon buttons (less text, cleaner UX)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                KronoPillBadge(
                    text = uiState.modelName.take(20),
                    containerColor = KronoColors.ChronoAmberDim,
                    contentColor = KronoColors.ChronoAmber,
                )
                if (uiState.shareOpenTabsContext && openTabsCount > 0) {
                    KronoPillBadge(
                        text = "$openTabsCount onglet(s) liés",
                        containerColor = KronoColors.SignalEmeraldDim,
                        contentColor = KronoColors.SignalEmerald,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showConfig = !showConfig }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Configurer l'IA",
                        tint = if (showConfig) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (uiState.messages.isNotEmpty()) {
                    IconButton(onClick = onClearChat, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Vider",
                            tint = KronoColors.InkSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Universal Provider Config Panel (scrollable when keyboard is open so input never gets crushed!)
        if (showConfig) {
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(KronoRadii.Card))
                    .background(KronoColors.Surface)
                    .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Card))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Fournisseur IA (n'importe quel modèle ou serveur Colab)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KronoColors.InkPrimary,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiProvider.entries.forEach { p ->
                        val active = cfgProvider == p
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(KronoRadii.Pill))
                                .background(if (active) KronoColors.ChronoAmberDim else KronoColors.SurfaceElevated)
                                .border(
                                    1.dp,
                                    if (active) KronoColors.ChronoAmber else KronoColors.Hairline,
                                    RoundedCornerShape(KronoRadii.Pill),
                                )
                                .clickable {
                                    cfgProvider = p
                                    cfgModel = p.defaultModel
                                    cfgEndpoint = p.defaultEndpoint
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = when (p) {
                                    AiProvider.GEMINI -> "Gemini"
                                    AiProvider.OPENAI_COMPAT -> "OpenAI / Groq"
                                    AiProvider.CLAUDE -> "Claude"
                                    AiProvider.COLAB_CUSTOM -> "Colab / Ollama"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                            )
                        }
                    }
                }

                AiConfigField(
                    label = "Modèle",
                    value = cfgModel,
                    placeholder = cfgProvider.defaultModel,
                    onValueChange = { cfgModel = it },
                )

                if (cfgProvider != AiProvider.GEMINI) {
                    AiConfigField(
                        label = "Endpoint URL (OpenAI, Colab ngrok/cloudflared, Ollama…)",
                        value = cfgEndpoint,
                        placeholder = cfgProvider.defaultEndpoint,
                        onValueChange = { cfgEndpoint = it },
                    )
                }

                AiConfigField(
                    label = if (cfgProvider.requiresApiKey) "Clé API" else "Clé API / Token (optionnel)",
                    value = cfgKey,
                    placeholder = if (cfgProvider.requiresApiKey) "Coller votre clé API…" else "Laisser vide si serveur Colab/Ollama ouvert",
                    onValueChange = { cfgKey = it },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Accès aux sessions ouvertes",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = KronoColors.InkPrimary,
                        )
                        Text(
                            text = "Permet à l'IA de voir tes onglets ouverts pour trouver des infos",
                            fontSize = 11.sp,
                            color = KronoColors.InkSecondary,
                        )
                    }
                    Switch(
                        checked = cfgShareTabs,
                        onCheckedChange = { cfgShareTabs = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = KronoColors.ChronoAmber),
                    )
                }

                if (!uiState.connectionTestResult.isNullOrBlank()) {
                    Text(
                        text = uiState.connectionTestResult,
                        style = KronoType.MonoData.copy(fontSize = 11.5.sp),
                        color = if (uiState.connectionTestResult.startsWith("Connecté")) KronoColors.SignalEmerald else KronoColors.AlertTerracotta,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KronoActionChip(
                        label = if (uiState.isTestingConnection) "Test…" else "Tester",
                        icon = Icons.Rounded.CheckCircle,
                        active = false,
                        onClick = {
                            onSaveConfig(cfgProvider, cfgKey, cfgModel, cfgEndpoint, cfgShareTabs)
                            onTestConnection()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    KronoActionChip(
                        label = "Enregistrer",
                        icon = Icons.Rounded.AutoAwesome,
                        active = true,
                        onClick = {
                            onSaveConfig(cfgProvider, cfgKey, cfgModel, cfgEndpoint, cfgShareTabs)
                            showConfig = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (!uiState.errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = uiState.errorMessage,
                fontSize = 12.sp,
                color = KronoColors.AlertTerracotta,
            )
        }

        Spacer(Modifier.height(10.dp))

        // Quick Action Prompts when conversation is empty
        if (uiState.messages.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = KronoColors.ChronoAmber,
                    modifier = Modifier.size(34.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Assistant IA Universel",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = KronoColors.InkPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Connecte Gemini, OpenAI, Claude ou ton propre serveur Colab.",
                    fontSize = 12.5.sp,
                    color = KronoColors.InkSecondary,
                )
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Résume mes onglets ouverts et trouve les infos clés",
                        "Aide-moi à remplir un formulaire professionnel",
                        "Explique cette page simplement",
                    ).forEach { quick ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(KronoRadii.Control))
                                .background(KronoColors.Surface)
                                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                                .clickable { onSendPrompt(quick) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = quick,
                                fontSize = 13.sp,
                                color = KronoColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(uiState.messages, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (msg.isUser) KronoColors.ChronoAmberDim else KronoColors.Surface)
                                .border(
                                    1.dp,
                                    if (msg.isUser) KronoColors.ChronoAmber.copy(alpha = 0.45f) else KronoColors.Hairline,
                                    RoundedCornerShape(16.dp),
                                )
                                .padding(12.dp),
                        ) {
                            androidx.compose.foundation.text.selection.SelectionContainer {
                                Text(
                                    text = msg.text,
                                    fontSize = 13.5.sp,
                                    color = KronoColors.InkPrimary,
                                    lineHeight = 19.sp,
                                )
                            }
                            if (!msg.isUser) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("Krono AI", msg.text))
                                                Toast.makeText(context, "Réponse copiée", Toast.LENGTH_SHORT).show()
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copier",
                                            tint = KronoColors.InkMuted,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text("Copier", fontSize = 11.sp, color = KronoColors.InkMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Chat Input Bar (always anchored cleanly above the keyboard)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(KronoRadii.Pill))
                .background(KronoColors.Surface)
                .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Pill))
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = promptDraft,
                onValueChange = { promptDraft = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(KronoColors.ChronoAmber),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (promptDraft.isNotBlank() && !uiState.isThinking) {
                            onSendPrompt(promptDraft)
                            promptDraft = ""
                        }
                    },
                ),
                decorationBox = { inner ->
                    if (promptDraft.isEmpty()) {
                        Text(
                            text = "Demander à l'IA (onglets, résumé, rédaction…)",
                            fontSize = 13.sp,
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
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (promptDraft.isNotBlank()) KronoColors.ChronoAmber else KronoColors.SurfaceElevated)
                    .clickable(enabled = promptDraft.isNotBlank() && !uiState.isThinking) {
                        onSendPrompt(promptDraft)
                        promptDraft = ""
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (uiState.isThinking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Envoyer",
                        tint = if (promptDraft.isNotBlank()) Color.White else KronoColors.InkMuted,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AiConfigField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, fontSize = 11.5.sp, color = KronoColors.InkSecondary)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 13.sp),
            cursorBrush = SolidColor(KronoColors.ChronoAmber),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(KronoRadii.Control))
                .background(KronoColors.SurfaceElevated)
                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                .padding(horizontal = 10.dp, vertical = 9.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, fontSize = 12.sp, color = KronoColors.InkMuted)
                inner()
            },
        )
    }
}
