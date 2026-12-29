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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.krono.browser.feature.ai.AiAgentStep
import com.krono.browser.feature.ai.AiOpenTabContext
import com.krono.browser.feature.ai.KronoAiManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class VoiceOrbPhase {
    IDLE,
    LISTENING,
    WORKING,
    SPEAKING,
    ACTION_DONE,
}

/**
 * Full-screen animated rotating gradient border aura (Cobalt -> Indigo -> Cyan -> Violet)
 * displayed while the autonomous Voice AI Agent is listening, thinking, or manipulating the visible webpage!
 */
@Composable
fun AiWorkingAuraOverlay(
    visible: Boolean,
    statusLabel: String?,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)),
        exit = fadeOut(tween(340)),
        modifier = modifier.fillMaxSize(),
    ) {
        val infinite = rememberInfiniteTransition(label = "aiAura")
        val shift by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "auraShift",
        )
        val glowAlpha by infinite.animateFloat(
            initialValue = 0.52f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(
                animation = tween(1050, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "auraAlpha",
        )

        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val colors = listOf(
                    Color(0xFF2563EB).copy(alpha = glowAlpha),
                    Color(0xFF4F46E5).copy(alpha = glowAlpha),
                    Color(0xFF06B6D4).copy(alpha = glowAlpha),
                    Color(0xFF8B5CF6).copy(alpha = glowAlpha),
                    Color(0xFF22D3EE).copy(alpha = glowAlpha),
                )
                val startOffset = Offset(size.width * shift, 0f)
                val endOffset = Offset(size.width * (1f - shift), size.height)
                val perimeterBrush = Brush.linearGradient(
                    colors = colors,
                    start = startOffset,
                    end = endOffset,
                )
                // Fixed screen-edge glowing border (NO Canvas rotation!)
                drawRoundRect(
                    brush = perimeterBrush,
                    cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                    style = Stroke(width = 6.dp.toPx()),
                )
                drawRoundRect(
                    brush = perimeterBrush,
                    alpha = 0.22f,
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                    style = Stroke(width = 16.dp.toPx()),
                )
            }

            if (!statusLabel.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp, start = 20.dp, end = 20.dp)
                        .shadow(12.dp, RoundedCornerShape(KronoRadii.Pill), clip = false)
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xE61E1B4B), Color(0xE60C4A6E)),
                            ),
                        )
                        .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.65f), RoundedCornerShape(KronoRadii.Pill))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF22D3EE),
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = statusLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Autonomous Real-Time Voice + Live-Action AI Agent Orb:
 * - Listens in French (SpeechRecognizer), plans multi-step browser actions via [KronoAiManager.planAutonomousTask]
 *   (or instant local parser), and executes every step VISIBLY on the active webpage (navigating, filling inputs
 *   with glowing Cobalt-Cyan rings, clicking buttons, scrolling, finding info) while narrating in real time via TTS!
 * - Drives [onAiWorkingChanged] so the full-screen animated gradient aura lights up while the AI works.
 */
@Composable
fun KronoVoiceAiOrbOverlay(
    engineManager: KronoEngineManager,
    aiManager: KronoAiManager,
    browserState: KronoBrowserState,
    onRequestAudioPermission: (onGranted: () -> Unit) -> Unit,
    onOpenFullAiChat: () -> Unit,
    onAiWorkingChanged: (isWorking: Boolean, statusLabel: String?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aiState by aiManager.state.collectAsStateWithLifecycle()

    var phase by remember { mutableStateOf(VoiceOrbPhase.IDLE) }
    var continuousSession by remember { mutableStateOf(false) }
    var rearmMicToken by remember { mutableStateOf(0) }
    var liveTranscript by remember { mutableStateOf("") }
    var statusCaption by remember { mutableStateOf("") }
    var showCard by remember { mutableStateOf(false) }
    var isAutoScrolling by remember { mutableStateOf(false) }
    var agentJob by remember { mutableStateOf<Job?>(null) }

    // Notify parent shell whenever the AI is actively listening, working, or speaking
    LaunchedEffect(phase, statusCaption) {
        val working = phase == VoiceOrbPhase.LISTENING || phase == VoiceOrbPhase.WORKING || phase == VoiceOrbPhase.SPEAKING
        val banner = when (phase) {
            VoiceOrbPhase.LISTENING -> "Krono IA vous écoute… (mode continu)"
            VoiceOrbPhase.WORKING -> statusCaption.ifBlank { "Krono IA agit sur la page…" }
            VoiceOrbPhase.SPEAKING -> "Krono IA vous répond…"
            else -> null
        }
        onAiWorkingChanged(working, banner)
    }

    // Text-to-Speech engine (French)
    val ttsRef = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.FRENCH
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        if (phase != VoiceOrbPhase.WORKING) {
                            phase = VoiceOrbPhase.SPEAKING
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        if (phase == VoiceOrbPhase.SPEAKING || phase == VoiceOrbPhase.ACTION_DONE) {
                            if (continuousSession) {
                                // Automatically keep listening after AI finishes answering!
                                rearmMicToken += 1
                            } else {
                                phase = VoiceOrbPhase.IDLE
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (continuousSession) {
                            rearmMicToken += 1
                        } else if (phase == VoiceOrbPhase.SPEAKING) {
                            phase = VoiceOrbPhase.IDLE
                        }
                    }
                })
            }
        }
        ttsRef.value = engine
        onDispose {
            continuousSession = false
            agentJob?.cancel()
            onAiWorkingChanged(false, null)
            runCatching { engine?.stop() }
            runCatching { engine?.shutdown() }
            ttsRef.value = null
        }
    }

    fun speak(text: String, queue: Boolean = false) {
        val clean = text.replace(Regex("[*#`_]"), "").trim()
        if (clean.isBlank()) return
        val params = Bundle()
        val mode = if (queue) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
        ttsRef.value?.speak(clean.take(600), mode, params, "krono_voice_${System.currentTimeMillis()}")
    }

    fun stopAllAiWork(endContinuous: Boolean = true) {
        if (endContinuous) continuousSession = false
        agentJob?.cancel()
        agentJob = null
        runCatching { ttsRef.value?.stop() }
        if (isAutoScrolling) {
            engineManager.pageStopAutoScroll()
            isAutoScrolling = false
        }
        phase = VoiceOrbPhase.IDLE
    }

    val recognizerRef = remember { mutableStateOf<SpeechRecognizer?>(null) }
    DisposableEffect(context) {
        onDispose {
            runCatching { recognizerRef.value?.destroy() }
            recognizerRef.value = null
        }
    }

    suspend fun executeStepVisibly(step: AiAgentStep) {
        val note = step.spokenNote.trim()
        if (note.isNotBlank()) {
            statusCaption = note
            speak(note, queue = true)
        }
        when (step.type) {
            "navigate" -> {
                if (step.target.isNotBlank()) {
                    statusCaption = "Ouverture de ${step.target}…"
                    engineManager.loadInputInFocusedTab(step.target)
                    delay(2400L)
                }
            }
            "wait" -> {
                val ms = step.value.toLongOrNull()?.coerceIn(400L, 5000L) ?: 1500L
                delay(ms)
            }
            "fill" -> {
                statusCaption = "Saisie dans « ${step.target} »…"
                engineManager.pageFillInput(step.target, step.value)
                delay(950L)
            }
            "click" -> {
                statusCaption = "Clic sur « ${step.target} »…"
                engineManager.pageClickElement(step.target)
                delay(1100L)
            }
            "scroll" -> {
                val px = step.value.toIntOrNull() ?: 540
                engineManager.pageScrollBy(px)
                delay(600L)
            }
            "auto_scroll" -> {
                engineManager.pageStartAutoScroll(2)
                isAutoScrolling = true
            }
            "stop_scroll" -> {
                engineManager.pageStopAutoScroll()
                isAutoScrolling = false
            }
            "find" -> {
                statusCaption = "Recherche sur la page : « ${step.target} »…"
                engineManager.pageFindAndHighlight(step.target)
                delay(700L)
            }
            "back" -> {
                engineManager.goBackFocusedTab()
                delay(800L)
            }
        }
    }

    fun handleSpokenCommand(rawSpoken: String) {
        val spoken = rawSpoken.trim()
        val lower = spoken.lowercase(Locale.FRENCH)
        liveTranscript = spoken
        showCard = true

        val focusedTab = browserState.focusedTab

        // Fast instant commands (zero latency)
        if (lower.contains("scroll progressivement") || lower.contains("défile progressivement") || lower.contains("auto scroll") || lower.contains("défile doucement")) {
            engineManager.pageStartAutoScroll(2)
            isAutoScrolling = true
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Défilement progressif activé. Dites « stop » pour arrêter."
            speak("Défilement progressif activé.")
            return
        }
        if (lower == "stop" || lower.contains("stop scroll") || lower.contains("arrête")) {
            stopAllAiWork()
            statusCaption = "Action et défilement arrêtés."
            speak("C'est arrêté.")
            return
        }
        if (lower.startsWith("descends") || lower.contains("plus bas")) {
            engineManager.pageScrollBy(540)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Défilement vers le bas."
            return
        }
        if (lower.startsWith("remonte") || lower.contains("plus haut")) {
            engineManager.pageScrollBy(-540)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Défilement vers le haut."
            return
        }
        if (lower == "retour" || lower.contains("page précédente")) {
            engineManager.goBackFocusedTab()
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Retour à la page précédente."
            return
        }
        if (lower == "actualise" || lower == "recharge") {
            engineManager.reloadFocusedTab()
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Actualisation en cours."
            return
        }
        if (lower.contains("mode pc") || lower.contains("version ordinateur")) {
            focusedTab?.let { engineManager.toggleDesktopMode(it.id) }
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Mode PC basculé."
            speak("Mode ordinateur basculé.")
            return
        }

        // Autonomous Multi-Step Agent Loop (LLM Planner + Fallback Local Parser)
        agentJob?.cancel()
        agentJob = scope.launch {
            phase = VoiceOrbPhase.WORKING
            statusCaption = "Krono IA prépare le plan d'action…"

            val openTabsContext = browserState.tabs
                .filter { !it.isStartPage && it.url.isNotBlank() }
                .map { t ->
                    AiOpenTabContext(
                        title = t.title.ifBlank { t.displayHost },
                        url = t.url,
                        isActive = t.id == focusedTab?.id,
                    )
                }

            val plan = aiManager.planAutonomousTask(
                userGoal = spoken,
                activeTabTitle = focusedTab?.takeIf { !it.isStartPage }?.title,
                activeTabUrl = focusedTab?.takeIf { !it.isStartPage }?.url,
                openTabs = openTabsContext,
            )

            if (plan != null) {
                if (plan.spokenStart.isNotBlank()) {
                    statusCaption = plan.spokenStart
                    speak(plan.spokenStart)
                }
                for (step in plan.steps) {
                    executeStepVisibly(step)
                }
                if (plan.spokenEnd.isNotBlank()) {
                    statusCaption = plan.spokenEnd
                    phase = VoiceOrbPhase.SPEAKING
                    speak(plan.spokenEnd, queue = true)
                } else {
                    phase = VoiceOrbPhase.ACTION_DONE
                    if (continuousSession) rearmMicToken += 1
                }
                return@launch
            }

            // Local smart fallback when no external AI API key is configured yet
            val fillRegex1 = Regex("^(?:remplis|rempli|complète)\\s+(.+?)\\s+(?:avec|par)\\s+(.+)$", RegexOption.IGNORE_CASE)
            val fillRegex2 = Regex("^(?:écris|ecris|tape|saisis)\\s+(.+?)\\s+dans\\s+(.+)$", RegexOption.IGNORE_CASE)
            val clickRegex = Regex("^(?:clique sur|appuie sur)\\s+(.+)$", RegexOption.IGNORE_CASE)
            val findRegex = Regex("^(?:où est|ou est|trouve|localise|cherche sur la page)\\s+(.+)$", RegexOption.IGNORE_CASE)
            val navRegex = Regex("^(?:ouvre|va sur|affiche|cherche|recherche)\\s+(.+)$", RegexOption.IGNORE_CASE)

            when {
                fillRegex1.find(spoken) != null -> {
                    val m = fillRegex1.find(spoken)!!
                    executeStepVisibly(AiAgentStep("fill", m.groupValues[1].trim(), m.groupValues[2].trim(), "Je remplis le champ ${m.groupValues[1].trim()}."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    if (continuousSession) rearmMicToken += 1
                }
                fillRegex2.find(spoken) != null -> {
                    val m = fillRegex2.find(spoken)!!
                    executeStepVisibly(AiAgentStep("fill", m.groupValues[2].trim(), m.groupValues[1].trim(), "C'est saisi dans ${m.groupValues[2].trim()}."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    if (continuousSession) rearmMicToken += 1
                }
                lower == "valide" || lower == "valider" || lower == "envoyer" -> {
                    executeStepVisibly(AiAgentStep("click", "valider", "", "Je clique sur valider."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    if (continuousSession) rearmMicToken += 1
                }
                clickRegex.find(spoken) != null -> {
                    val m = clickRegex.find(spoken)!!
                    executeStepVisibly(AiAgentStep("click", m.groupValues[1].trim(), "", "Je clique sur ${m.groupValues[1].trim()}."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    if (continuousSession) rearmMicToken += 1
                }
                findRegex.find(spoken) != null -> {
                    val m = findRegex.find(spoken)!!
                    executeStepVisibly(AiAgentStep("find", m.groupValues[1].trim(), "", "Je localise ${m.groupValues[1].trim()} sur la page."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    if (continuousSession) rearmMicToken += 1
                }
                navRegex.find(spoken) != null -> {
                    val m = navRegex.find(spoken)!!
                    executeStepVisibly(AiAgentStep("navigate", m.groupValues[1].trim(), "", "J'ouvre ${m.groupValues[1].trim()}."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    if (continuousSession) rearmMicToken += 1
                }
                else -> {
                    statusCaption = "Pour les tâches IA complexes (créer un compte, scénarios multi-étapes), configurez Gemini, OpenAI, Claude ou Colab dans l'Assistant IA."
                    phase = VoiceOrbPhase.SPEAKING
                    speak("Configurez votre fournisseur IA dans l'Assistant pour activer l'agent autonome complet.")
                }
            }
        }
    }

    fun startListeningNow() {
        continuousSession = true
        stopAllAiWork(endContinuous = false)
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            continuousSession = false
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
                statusCaption = "Je vous écoute… (dites « stop » ou appuyez sur la boule pour arrêter)"
                showCard = true
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) && continuousSession) {
                    // Stay continuously waiting for the user's next command!
                    rearmMicToken += 1
                    return
                }
                continuousSession = false
                phase = VoiceOrbPhase.IDLE
                statusCaption = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Erreur micro. Vérifiez les autorisations."
                    SpeechRecognizer.ERROR_NETWORK -> "Connexion requise pour la reconnaissance vocale."
                    else -> "Écoute arrêtée."
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull()?.trim()
                if (!best.isNullOrBlank()) {
                    handleSpokenCommand(best)
                } else if (continuousSession) {
                    rearmMicToken += 1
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

    LaunchedEffect(rearmMicToken) {
        if (rearmMicToken > 0 && continuousSession) {
            delay(500L)
            if (continuousSession) {
                startListeningNow()
            }
        }
    }

    fun onOrbTapped() {
        when (phase) {
            VoiceOrbPhase.LISTENING -> {
                continuousSession = false
                runCatching { recognizerRef.value?.stopListening() }
                runCatching { recognizerRef.value?.cancel() }
                phase = VoiceOrbPhase.IDLE
                statusCaption = "Micro mis en pause."
            }
            VoiceOrbPhase.WORKING, VoiceOrbPhase.SPEAKING -> stopAllAiWork(endContinuous = true)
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
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )
    val isActivePulse = phase == VoiceOrbPhase.LISTENING || phase == VoiceOrbPhase.WORKING || phase == VoiceOrbPhase.SPEAKING

    Box(modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        ) {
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
                            1.2.dp,
                            Brush.horizontalGradient(
                                listOf(Color(0xFF2563EB), Color(0xFF4F46E5), Color(0xFF06B6D4)),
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
                                    VoiceOrbPhase.SPEAKING -> Icons.AutoMirrored.Rounded.VolumeUp
                                    else -> Icons.Rounded.AutoAwesome
                                },
                                contentDescription = null,
                                tint = Color(0xFF22D3EE),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = when (phase) {
                                    VoiceOrbPhase.LISTENING -> "Krono IA • Écoute en direct…"
                                    VoiceOrbPhase.WORKING -> "Krono IA • Action en cours…"
                                    VoiceOrbPhase.SPEAKING -> "Krono IA • Réponse vocale"
                                    VoiceOrbPhase.ACTION_DONE -> "Krono IA • Terminé ✓"
                                    VoiceOrbPhase.IDLE -> "Krono IA Autonome"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF22D3EE),
                            )
                        }
                        IconButton(
                            onClick = {
                                stopAllAiWork()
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
                        if (isAutoScrolling || phase == VoiceOrbPhase.WORKING) {
                            Text(
                                text = "Arrêter",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = KronoColors.AlertTerracotta,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { stopAllAiWork() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = "Assistant IA (${aiState.modelName.take(14)}) →",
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isAutoScrolling || phase == VoiceOrbPhase.WORKING) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(KronoRadii.Pill))
                            .background(KronoColors.AlertTerracotta.copy(alpha = 0.92f))
                            .clickable { stopAllAiWork() }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = if (phase == VoiceOrbPhase.WORKING) "Stop IA" else "Stop scroll",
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
                                            Color(0xFF06B6D4).copy(alpha = 0.48f),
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
                                        VoiceOrbPhase.WORKING -> listOf(Color(0xFF2563EB), Color(0xFF8B5CF6), Color(0xFF06B6D4))
                                        VoiceOrbPhase.SPEAKING -> listOf(Color(0xFF6366F1), Color(0xFF06B6D4))
                                        else -> listOf(Color(0xFF4F46E5), Color(0xFF06B6D4))
                                    },
                                ),
                            )
                            .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                            .clickable(onClick = ::onOrbTapped),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = when (phase) {
                                VoiceOrbPhase.LISTENING -> Icons.Rounded.GraphicEq
                                VoiceOrbPhase.WORKING, VoiceOrbPhase.SPEAKING -> Icons.Rounded.Stop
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
