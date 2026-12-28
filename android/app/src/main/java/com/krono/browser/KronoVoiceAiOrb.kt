package com.krono.browser

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.feature.ai.AiOpenTabContext
import com.krono.browser.feature.ai.KronoAiManager
import java.util.Locale

private enum class VoiceOrbPhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ACTION_DONE,
}

/**
 * Real-Time Voice + Action AI Orb floating cleanly above the bottom dock.
 * - Uses Android SpeechRecognizer (fr-FR) + TextToSpeech (Locale.FRENCH)
 * - Executes live on-page commands (progressive scroll, fill inputs, click/validate, find info, open/search)
 * - Delegates open questions / off-site research to [KronoAiManager] and speaks the answer aloud.
 */
@Composable
fun KronoVoiceAiOrbOverlay(
    engineManager: KronoEngineManager,
    aiManager: KronoAiManager,
    browserState: KronoBrowserState,
    onRequestAudioPermission: (onGranted: () -> Unit) -> Unit,
    onOpenFullAiChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val aiState by aiManager.state.collectAsStateWithLifecycle()

    var phase by remember { mutableStateOf(VoiceOrbPhase.IDLE) }
    var liveTranscript by remember { mutableStateOf("") }
    var statusCaption by remember { mutableStateOf("") }
    var showCard by remember { mutableStateOf(false) }
    var isAutoScrolling by remember { mutableStateOf(false) }
    var awaitingAiReplyCount by remember { mutableStateOf(-1) }

    // Text-to-Speech engine (French)
    val ttsRef = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.FRENCH
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        phase = VoiceOrbPhase.SPEAKING
                    }

                    override fun onDone(utteranceId: String?) {
                        if (phase == VoiceOrbPhase.SPEAKING) {
                            phase = VoiceOrbPhase.IDLE
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (phase == VoiceOrbPhase.SPEAKING) {
                            phase = VoiceOrbPhase.IDLE
                        }
                    }
                })
            }
        }
        ttsRef.value = engine
        onDispose {
            runCatching { engine?.stop() }
            runCatching { engine?.shutdown() }
            ttsRef.value = null
        }
    }

    fun speak(text: String) {
        val clean = text.replace(Regex("[*#`_]"), "").trim()
        if (clean.isBlank()) return
        val params = Bundle()
        phase = VoiceOrbPhase.SPEAKING
        ttsRef.value?.speak(clean.take(600), TextToSpeech.QUEUE_FLUSH, params, "krono_voice_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        runCatching { ttsRef.value?.stop() }
        if (phase == VoiceOrbPhase.SPEAKING) phase = VoiceOrbPhase.IDLE
    }

    // SpeechRecognizer instance
    val recognizerRef = remember { mutableStateOf<SpeechRecognizer?>(null) }
    DisposableEffect(context) {
        onDispose {
            runCatching { recognizerRef.value?.destroy() }
            recognizerRef.value = null
        }
    }

    // Watch for AI reply when a voice prompt was forwarded to KronoAiManager
    LaunchedEffect(aiState.messages.size, aiState.isThinking, aiState.errorMessage) {
        if (awaitingAiReplyCount >= 0 && !aiState.isThinking) {
            val latest = aiState.messages.lastOrNull()
            if (aiState.messages.size > awaitingAiReplyCount && latest != null && !latest.isUser) {
                awaitingAiReplyCount = -1
                statusCaption = latest.text
                showCard = true
                speak(latest.text)
            } else if (!aiState.errorMessage.isNullOrBlank()) {
                awaitingAiReplyCount = -1
                statusCaption = aiState.errorMessage ?: "Configurez votre clé IA dans Assistant IA."
                phase = VoiceOrbPhase.IDLE
                showCard = true
            }
        }
    }

    fun handleSpokenCommand(rawSpoken: String) {
        val spoken = rawSpoken.trim()
        val lower = spoken.lowercase(Locale.FRENCH)
        liveTranscript = spoken
        showCard = true

        val focusedTab = browserState.focusedTab

        // 1. Progressive Auto-Scroll
        if (lower.contains("scroll progressivement") ||
            lower.contains("défile progressivement") ||
            lower.contains("défilement progressif") ||
            lower.contains("auto scroll") ||
            lower.contains("défile doucement")
        ) {
            engineManager.pageStartAutoScroll(2)
            isAutoScrolling = true
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Défilement progressif activé. Dites « stop » pour arrêter."
            speak("Défilement progressif activé.")
            return
        }

        // 2. Stop Auto-Scroll
        if (lower == "stop" || lower.contains("stop scroll") || lower.contains("arrête le défilement") || lower.contains("arrête de défiler")) {
            engineManager.pageStopAutoScroll()
            isAutoScrolling = false
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Défilement arrêté."
            speak("Défilement arrêté.")
            return
        }

        // 3. Single Scroll Down / Up
        if (lower.startsWith("descends") || lower.contains("scroll bas") || lower.contains("plus bas")) {
            engineManager.pageScrollBy(540)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Défilement vers le bas."
            return
        }
        if (lower.startsWith("remonte") || lower.contains("scroll haut") || lower.contains("plus haut")) {
            engineManager.pageScrollBy(-540)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Défilement vers le haut."
            return
        }

        // 4. Fill form input: "remplis <champ> avec <valeur>" OR "écris <valeur> dans <champ>"
        val fillRegex1 = Regex("^(?:remplis|rempli|complète)\\s+(.+?)\\s+(?:avec|par)\\s+(.+)$", RegexOption.IGNORE_CASE)
        val fillRegex2 = Regex("^(?:écris|ecris|tape|saisis)\\s+(.+?)\\s+dans\\s+(.+)$", RegexOption.IGNORE_CASE)
        fillRegex1.find(spoken)?.let { m ->
            val field = m.groupValues[1].trim()
            val value = m.groupValues[2].trim()
            engineManager.pageFillInput(field, value)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Champ « $field » rempli avec « $value »."
            speak("J'ai rempli le champ $field.")
            return
        }
        fillRegex2.find(spoken)?.let { m ->
            val value = m.groupValues[1].trim()
            val field = m.groupValues[2].trim()
            engineManager.pageFillInput(field, value)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Saisie de « $value » dans « $field »."
            speak("C'est écrit dans $field.")
            return
        }

        // 5. Click / Validate / Submit
        if (lower == "valide" || lower == "valider" || lower == "soumets" || lower == "envoyer" || lower == "confirme") {
            engineManager.pageClickElement("valider")
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Bouton de validation cliqué."
            speak("Validation envoyée.")
            return
        }
        val clickRegex = Regex("^(?:clique sur|appuie sur|ouvre le bouton)\\s+(.+)$", RegexOption.IGNORE_CASE)
        clickRegex.find(spoken)?.let { m ->
            val target = m.groupValues[1].trim()
            engineManager.pageClickElement(target)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Clic sur « $target »."
            speak("Je clique sur $target.")
            return
        }

        // 6. Find & Highlight info on current page
        val findRegex = Regex("^(?:où est|ou est|trouve|localise|cherche sur la page)\\s+(.+)$", RegexOption.IGNORE_CASE)
        findRegex.find(spoken)?.let { m ->
            val query = m.groupValues[1].trim()
            engineManager.pageFindAndHighlight(query)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Recherche sur la page : « $query »."
            speak("Je cherche $query sur la page.")
            return
        }

        // 7. Navigate / Search the Web
        val navRegex = Regex("^(?:ouvre|va sur|affiche|cherche|recherche)\\s+(.+)$", RegexOption.IGNORE_CASE)
        navRegex.find(spoken)?.let { m ->
            val target = m.groupValues[1].trim()
            engineManager.loadInputInFocusedTab(target)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Navigation vers « $target »."
            speak("J'ouvre $target.")
            return
        }

        // 8. Browser controls
        if (lower == "retour" || lower.contains("page précédente")) {
            engineManager.goBackFocusedTab()
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Retour à la page précédente."
            return
        }
        if (lower == "actualise" || lower == "recharge" || lower.contains("rafraîchis")) {
            engineManager.reloadFocusedTab()
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Actualisation de la page."
            return
        }
        if (lower.contains("mode pc") || lower.contains("version ordinateur")) {
            focusedTab?.let { engineManager.toggleDesktopMode(it.id) }
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Basculement Mode PC / Mobile."
            speak("Mode ordinateur basculé.")
            return
        }

        // 9. Otherwise: Ask Universal AI Assistant with open-tabs context and read response aloud!
        val openTabsContext = browserState.tabs
            .filter { !it.isStartPage && it.url.isNotBlank() }
            .map { t ->
                AiOpenTabContext(
                    title = t.title.ifBlank { t.displayHost },
                    url = t.url,
                    isActive = t.id == focusedTab?.id,
                )
            }
        phase = VoiceOrbPhase.THINKING
        statusCaption = "L'IA réfléchit…"
        awaitingAiReplyCount = aiState.messages.size
        aiManager.sendPrompt(
            userPrompt = spoken,
            activeTabTitle = focusedTab?.takeIf { !it.isStartPage }?.title,
            activeTabUrl = focusedTab?.takeIf { !it.isStartPage }?.url,
            openTabs = openTabsContext,
        )
    }

    fun startListeningNow() {
        stopSpeaking()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Toast.makeText(context, "Reconnaissance vocale indisponible sur cet appareil", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching { recognizerRef.value?.destroy() }
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizerRef.value = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                phase = VoiceOrbPhase.LISTENING
                liveTranscript = ""
                statusCaption = "Parlez maintenant… (ex: « scroll progressivement », « remplis… », « valide »)"
                showCard = true
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                phase = VoiceOrbPhase.IDLE
                statusCaption = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Je n'ai pas compris. Appuyez sur la boule pour réessayer."
                    SpeechRecognizer.ERROR_AUDIO -> "Erreur micro. Vérifiez les autorisations."
                    SpeechRecognizer.ERROR_NETWORK -> "Connexion requise pour la reconnaissance vocale."
                    else -> "Écoute interrompue."
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull()?.trim()
                if (!best.isNullOrBlank()) {
                    handleSpokenCommand(best)
                } else {
                    phase = VoiceOrbPhase.IDLE
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    liveTranscript = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        sr.startListening(intent)
    }

    fun onOrbTapped() {
        when (phase) {
            VoiceOrbPhase.LISTENING -> {
                runCatching { recognizerRef.value?.stopListening() }
                phase = VoiceOrbPhase.IDLE
            }
            VoiceOrbPhase.SPEAKING -> stopSpeaking()
            else -> {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    startListeningNow()
                } else {
                    onRequestAudioPermission { startListeningNow() }
                }
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "orbPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )
    val isActivePulse = phase == VoiceOrbPhase.LISTENING || phase == VoiceOrbPhase.THINKING || phase == VoiceOrbPhase.SPEAKING

    Box(modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        ) {
            // Compact Live Voice Transcript & AI Response Card
            AnimatedVisibility(
                visible = showCard,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(16.dp, RoundedCornerShape(20.dp), clip = false)
                        .clip(RoundedCornerShape(20.dp))
                        .background(KronoColors.Glass)
                        .border(
                            1.dp,
                            Brush.horizontalGradient(
                                listOf(Color(0xFF4F46E5), Color(0xFF06B6D4)),
                            ),
                            RoundedCornerShape(20.dp),
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = when (phase) {
                                    VoiceOrbPhase.LISTENING -> Icons.Rounded.GraphicEq
                                    VoiceOrbPhase.SPEAKING -> Icons.Rounded.VolumeUp
                                    else -> Icons.Rounded.AutoAwesome
                                },
                                contentDescription = null,
                                tint = Color(0xFF22D3EE),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = when (phase) {
                                    VoiceOrbPhase.LISTENING -> "Krono IA • Écoute en cours…"
                                    VoiceOrbPhase.THINKING -> "Krono IA • Analyse…"
                                    VoiceOrbPhase.SPEAKING -> "Krono IA • Réponse vocale"
                                    VoiceOrbPhase.ACTION_DONE -> "Krono IA • Action exécutée"
                                    VoiceOrbPhase.IDLE -> "Krono IA Vocale"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF22D3EE),
                            )
                        }
                        IconButton(
                            onClick = {
                                stopSpeaking()
                                showCard = false
                            },
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Fermer",
                                tint = KronoColors.InkSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    if (liveTranscript.isNotBlank()) {
                        Text(
                            text = "« $liveTranscript »",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.InkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (statusCaption.isNotBlank()) {
                        Text(
                            text = statusCaption,
                            fontSize = 12.5.sp,
                            color = KronoColors.InkSecondary,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isAutoScrolling) {
                            Text(
                                text = "Arrêter le scroll",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = KronoColors.AlertTerracotta,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        engineManager.pageStopAutoScroll()
                                        isAutoScrolling = false
                                        statusCaption = "Défilement arrêté."
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = "Ouvrir l'Assistant complet →",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.ChronoAmber,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    showCard = false
                                    onOpenFullAiChat()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Floating Cobalt-Cyan Glowing Voice AI Orb
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isAutoScrolling) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(KronoRadii.Pill))
                            .background(KronoColors.AlertTerracotta.copy(alpha = 0.92f))
                            .clickable {
                                engineManager.pageStopAutoScroll()
                                isAutoScrolling = false
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = "Stop scroll",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(60.dp),
                ) {
                    if (isActivePulse) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            Color(0xFF06B6D4).copy(alpha = 0.45f),
                                            Color.Transparent,
                                        ),
                                    ),
                                ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .shadow(14.dp, CircleShape, clip = false)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = when (phase) {
                                        VoiceOrbPhase.LISTENING -> listOf(Color(0xFF06B6D4), Color(0xFF22D3EE))
                                        VoiceOrbPhase.SPEAKING -> listOf(Color(0xFF6366F1), Color(0xFF06B6D4))
                                        else -> listOf(Color(0xFF4F46E5), Color(0xFF06B6D4))
                                    },
                                ),
                            )
                            .border(
                                1.5.dp,
                                Color.White.copy(alpha = 0.35f),
                                CircleShape,
                            )
                            .clickable(onClick = ::onOrbTapped),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = when (phase) {
                                VoiceOrbPhase.LISTENING -> Icons.Rounded.GraphicEq
                                VoiceOrbPhase.SPEAKING -> Icons.Rounded.Stop
                                VoiceOrbPhase.THINKING -> Icons.Rounded.AutoAwesome
                                else -> Icons.Rounded.Mic
                            },
                            contentDescription = "Assistant IA Vocal",
                            tint = Color.White,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }
            }
        }
    }
}
