package com.krono.browser

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import androidx.compose.material.icons.rounded.OpenInFull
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
 * Full-screen animated luminous perimeter aura (Cobalt -> Indigo -> Cyan -> Violet)
 * displayed while the autonomous Voice AI Agent is active on the page.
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
            initialValue = 0.45f,
            targetValue = 0.88f,
            animationSpec = infiniteRepeatable(
                animation = tween(1150, easing = FastOutSlowInEasing),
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
                drawRoundRect(
                    brush = perimeterBrush,
                    cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                    style = Stroke(width = 4.5.dp.toPx()),
                )
                drawRoundRect(
                    brush = perimeterBrush,
                    alpha = 0.18f,
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                    style = Stroke(width = 14.dp.toPx()),
                )
            }

            if (!statusLabel.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp, start = 20.dp, end = 20.dp)
                        .shadow(10.dp, RoundedCornerShape(KronoRadii.Pill), clip = false)
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF0B1224).copy(alpha = 0.72f),
                                    Color(0xFF0E2A47).copy(alpha = 0.72f),
                                ),
                            ),
                        )
                        .border(
                            1.dp,
                            Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF8B5CF6))),
                            RoundedCornerShape(KronoRadii.Pill),
                        )
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = statusLabel,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.95f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Persistent Real-Time Voice + Autonomous Action AI Orb:
 * - Stays continuously active across silence, timeouts, and answers until the user explicitly
 *   taps Stop/Close or says a closing phrase ("c'est bon", "tu peux te déconnecter", "au revoir").
 * - Translucent glassmorphism HUD that never saturates the screen.
 * - Morphing Voice -> Animated IA Gradient Button.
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
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val aiState by aiManager.state.collectAsStateWithLifecycle()

    var phase by remember { mutableStateOf(VoiceOrbPhase.IDLE) }
    var continuousSession by remember { mutableStateOf(false) }
    var rearmMicToken by remember { mutableStateOf(0) }
    var rearmDelayMs by remember { mutableStateOf(450L) }
    var liveTranscript by remember { mutableStateOf("") }
    var statusCaption by remember { mutableStateOf("") }
    var showCard by remember { mutableStateOf(false) }
    var isAutoScrolling by remember { mutableStateOf(false) }
    var agentJob by remember { mutableStateOf<Job?>(null) }

    // Notify parent shell (full-screen aura + bottom address bar animated glow)
    LaunchedEffect(continuousSession, phase, statusCaption) {
        val active = continuousSession || phase == VoiceOrbPhase.LISTENING || phase == VoiceOrbPhase.WORKING || phase == VoiceOrbPhase.SPEAKING
        val banner = when {
            !active -> null
            phase == VoiceOrbPhase.WORKING -> statusCaption.ifBlank { "Krono IA agit sur la page…" }
            phase == VoiceOrbPhase.SPEAKING -> "Krono IA vous répond…"
            else -> "Krono IA à l'écoute…"
        }
        onAiWorkingChanged(active, banner)
    }

    // Text-to-Speech engine (French) with main-thread-safe callbacks
    val ttsRef = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.FRENCH
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            if (phase != VoiceOrbPhase.WORKING) {
                                phase = VoiceOrbPhase.SPEAKING
                            }
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            if (phase == VoiceOrbPhase.SPEAKING || phase == VoiceOrbPhase.ACTION_DONE) {
                                if (continuousSession) {
                                    // Always re-arm listening right after finishing speaking!
                                    phase = VoiceOrbPhase.ACTION_DONE
                                    rearmDelayMs = 450L
                                    rearmMicToken += 1
                                } else {
                                    phase = VoiceOrbPhase.IDLE
                                }
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            if (continuousSession) {
                                phase = VoiceOrbPhase.ACTION_DONE
                                rearmDelayMs = 550L
                                rearmMicToken += 1
                            } else if (phase == VoiceOrbPhase.SPEAKING) {
                                phase = VoiceOrbPhase.IDLE
                            }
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

    fun speak(text: String, queue: Boolean = false): Boolean {
        val clean = text.replace(Regex("[*#`_]"), "").trim()
        if (clean.isBlank()) return false
        val engine = ttsRef.value ?: return false
        val params = Bundle()
        val mode = if (queue) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
        val res = runCatching {
            engine.speak(clean.take(600), mode, params, "krono_voice_${System.currentTimeMillis()}")
        }.getOrDefault(TextToSpeech.ERROR)
        return res == TextToSpeech.SUCCESS
    }

    val recognizerRef = remember { mutableStateOf<SpeechRecognizer?>(null) }
    DisposableEffect(context) {
        onDispose {
            runCatching { recognizerRef.value?.destroy() }
            recognizerRef.value = null
        }
    }

    fun destroyRecognizerSafely() {
        runCatching { recognizerRef.value?.cancel() }
        runCatching { recognizerRef.value?.destroy() }
        recognizerRef.value = null
    }

    fun stopAllAiWork(endContinuous: Boolean = true) {
        if (endContinuous) {
            continuousSession = false
            destroyRecognizerSafely()
        }
        agentJob?.cancel()
        agentJob = null
        runCatching { ttsRef.value?.stop() }
        if (isAutoScrolling) {
            engineManager.pageStopAutoScroll()
            isAutoScrolling = false
        }
        phase = VoiceOrbPhase.IDLE
    }

    fun scheduleRearm(delayMs: Long = 450L) {
        if (!continuousSession) return
        rearmDelayMs = delayMs
        rearmMicToken += 1
    }

    fun isClosingPhrase(lower: String): Boolean {
        val triggers = listOf(
            "c'est bon",
            "c est bon",
            "merci c'est bon",
            "tu peux te déconnecter",
            "tu peux te deconnecter",
            "déconnecte",
            "deconnecte",
            "arrête l'écoute",
            "arrete l'ecoute",
            "arrête toi",
            "arrete toi",
            "ferme l'assistant",
            "ferme l'ia",
            "stop l'ia",
            "stop assistant",
            "au revoir",
            "c'est tout merci",
            "stop listening",
            "goodbye",
        )
        return triggers.any { lower.contains(it) }
    }

    fun normalizeSpokenPhonetics(raw: String): String {
        var s = raw.trim()
        // Common French ASR phonetic normalizations
        val replacements = listOf(
            Regex("\\bcollab\\b", RegexOption.IGNORE_CASE) to "colab",
            Regex("\\bgoogle collab\\b", RegexOption.IGNORE_CASE) to "colab.research.google.com",
            Regex("\\bizy ?download(er)?\\b", RegexOption.IGNORE_CASE) to "IzyDownloader",
            Regex("\\bremplie\\b", RegexOption.IGNORE_CASE) to "remplis",
            Regex("\\bdescend\\b", RegexOption.IGNORE_CASE) to "descends",
            Regex("\\byoutube\\b", RegexOption.IGNORE_CASE) to "YouTube",
        )
        for ((pattern, repl) in replacements) {
            s = pattern.replace(s, repl)
        }
        return s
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
                val typingMs = (step.value.length * 45L).coerceIn(300L, 2200L)
                delay(900L + typingMs)
            }
            "click" -> {
                statusCaption = "Clic sur « ${step.target} »…"
                engineManager.pageClickElement(step.target)
                delay(1350L)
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
        val spoken = normalizeSpokenPhonetics(rawSpoken)
        val lower = spoken.lowercase(Locale.FRENCH)
        liveTranscript = spoken
        showCard = true

        val focusedTab = browserState.focusedTab

        // 1. Explicit disconnect phrases -> ONLY place where voice ends the continuous session!
        if (isClosingPhrase(lower)) {
            stopAllAiWork(endContinuous = true)
            statusCaption = "Session vocale terminée. Appuyez sur le micro pour reprendre."
            speak("D'accord, je me déconnecte. À bientôt !")
            scope.launch {
                delay(2400L)
                if (!continuousSession) showCard = false
            }
            return
        }

        // 2. "stop" / "arrête" stops an active scroll or action, while keeping Voice AI listening!
        if (lower == "stop" || lower.contains("stop scroll") || lower == "arrête" || lower == "arrete") {
            if (isAutoScrolling || phase == VoiceOrbPhase.WORKING) {
                stopAllAiWork(endContinuous = false)
                phase = VoiceOrbPhase.ACTION_DONE
                statusCaption = "Action arrêtée. Je reste à votre écoute."
                if (!speak("C'est arrêté.")) scheduleRearm(500L)
            } else {
                // Nothing running -> politely disconnect
                stopAllAiWork(endContinuous = true)
                statusCaption = "Session vocale mise en pause."
                speak("D'accord, j'arrête l'écoute.")
            }
            return
        }

        // 3. Fast instant navigation commands (always re-arm continuous listening!)
        if (lower.contains("scroll progressivement") || lower.contains("défile progressivement") || lower.contains("auto scroll") || lower.contains("défile doucement")) {
            engineManager.pageStartAutoScroll(2)
            isAutoScrolling = true
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Défilement progressif activé."
            if (!speak("Défilement activé.")) scheduleRearm(500L)
            return
        }
        if (lower.startsWith("descends") || lower.contains("plus bas")) {
            engineManager.pageScrollBy(540)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Défilement vers le bas."
            scheduleRearm(350L)
            return
        }
        if (lower.startsWith("remonte") || lower.contains("plus haut")) {
            engineManager.pageScrollBy(-540)
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Défilement vers le haut."
            scheduleRearm(350L)
            return
        }
        if (lower == "retour" || lower.contains("page précédente")) {
            engineManager.goBackFocusedTab()
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Retour à la page précédente."
            scheduleRearm(450L)
            return
        }
        if (lower == "actualise" || lower == "recharge") {
            engineManager.reloadFocusedTab()
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Actualisation en cours."
            scheduleRearm(450L)
            return
        }
        if (lower.contains("mode pc") || lower.contains("version ordinateur")) {
            focusedTab?.let { engineManager.toggleDesktopMode(it.id) }
            phase = VoiceOrbPhase.ACTION_DONE
            statusCaption = "Mode ordinateur basculé."
            if (!speak("Mode ordinateur basculé.")) scheduleRearm(450L)
            return
        }

        // 4. Autonomous Multi-Step Agent Loop (LLM Planner with Smart ASR Reformulation + Local Fallback)
        agentJob?.cancel()
        agentJob = scope.launch {
            phase = VoiceOrbPhase.WORKING
            statusCaption = "Analyse contextuelle…"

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
                if (plan.understoodIntent.isNotBlank()) {
                    liveTranscript = plan.understoodIntent
                }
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
                    val queued = speak(plan.spokenEnd, queue = true)
                    if (!queued) {
                        phase = VoiceOrbPhase.ACTION_DONE
                        scheduleRearm(550L)
                    }
                } else {
                    phase = VoiceOrbPhase.ACTION_DONE
                    scheduleRearm(500L)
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
                    executeStepVisibly(AiAgentStep("fill", m.groupValues[1].trim(), m.groupValues[2].trim(), "Je remplis ${m.groupValues[1].trim()}."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    scheduleRearm(500L)
                }
                fillRegex2.find(spoken) != null -> {
                    val m = fillRegex2.find(spoken)!!
                    executeStepVisibly(AiAgentStep("fill", m.groupValues[2].trim(), m.groupValues[1].trim(), "C'est saisi."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    scheduleRearm(500L)
                }
                lower == "valide" || lower == "valider" || lower == "envoyer" -> {
                    executeStepVisibly(AiAgentStep("click", "valider", "", "Je valide."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    scheduleRearm(500L)
                }
                clickRegex.find(spoken) != null -> {
                    val m = clickRegex.find(spoken)!!
                    executeStepVisibly(AiAgentStep("click", m.groupValues[1].trim(), "", "Je clique sur ${m.groupValues[1].trim()}."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    scheduleRearm(500L)
                }
                findRegex.find(spoken) != null -> {
                    val m = findRegex.find(spoken)!!
                    executeStepVisibly(AiAgentStep("find", m.groupValues[1].trim(), "", "Je localise ${m.groupValues[1].trim()}."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    scheduleRearm(500L)
                }
                navRegex.find(spoken) != null -> {
                    val m = navRegex.find(spoken)!!
                    executeStepVisibly(AiAgentStep("navigate", m.groupValues[1].trim(), "", "J'ouvre ${m.groupValues[1].trim()}."))
                    phase = VoiceOrbPhase.ACTION_DONE
                    scheduleRearm(500L)
                }
                else -> {
                    statusCaption = "Configurez Gemini, OpenAI, Claude ou Colab dans l'Assistant IA pour les dialogues complets."
                    phase = VoiceOrbPhase.SPEAKING
                    if (!speak("Configurez votre fournisseur IA dans l'Assistant pour activer l'agent complet.")) {
                        phase = VoiceOrbPhase.ACTION_DONE
                        scheduleRearm(650L)
                    }
                }
            }
        }
    }

    fun startListeningNow() {
        continuousSession = true
        if (phase == VoiceOrbPhase.WORKING || phase == VoiceOrbPhase.SPEAKING) {
            agentJob?.cancel()
            runCatching { ttsRef.value?.stop() }
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            continuousSession = false
            Toast.makeText(context, "Reconnaissance vocale indisponible sur cet appareil", Toast.LENGTH_SHORT).show()
            return
        }
        destroyRecognizerSafely()
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizerRef.value = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                phase = VoiceOrbPhase.LISTENING
                if (statusCaption.isBlank() || statusCaption.startsWith("Session")) {
                    statusCaption = "À l'écoute… dites « c'est bon » pour arrêter"
                }
                showCard = true
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    continuousSession = false
                    phase = VoiceOrbPhase.IDLE
                    statusCaption = "Autorisation micro requise."
                    return
                }
                if (continuousSession) {
                    // Never drop the session on silence, timeout, recognizer busy, or transient audio glitches!
                    phase = VoiceOrbPhase.ACTION_DONE
                    val backoff = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                        -> 350L
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT,
                        -> 900L
                        else -> 1200L
                    }
                    scheduleRearm(backoff)
                } else {
                    phase = VoiceOrbPhase.IDLE
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull()?.trim()
                if (!best.isNullOrBlank()) {
                    handleSpokenCommand(best)
                } else if (continuousSession) {
                    phase = VoiceOrbPhase.ACTION_DONE
                    scheduleRearm(350L)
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
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        }
        runCatching {
            sr.startListening(intent)
        }.onFailure {
            if (continuousSession) scheduleRearm(900L)
        }
    }

    // Immediate re-arm loop
    LaunchedEffect(rearmMicToken) {
        if (rearmMicToken > 0 && continuousSession) {
            delay(rearmDelayMs)
            if (continuousSession && phase != VoiceOrbPhase.WORKING && phase != VoiceOrbPhase.SPEAKING && phase != VoiceOrbPhase.LISTENING) {
                startListeningNow()
            }
        }
    }

    // Watchdog: guarantees Voice AI NEVER silently dies while continuousSession is ON
    LaunchedEffect(continuousSession) {
        while (continuousSession) {
            delay(1800L)
            if (continuousSession && (phase == VoiceOrbPhase.IDLE || phase == VoiceOrbPhase.ACTION_DONE)) {
                val speakingNow = runCatching { ttsRef.value?.isSpeaking == true }.getOrDefault(false)
                if (!speakingNow) {
                    startListeningNow()
                }
            }
        }
    }

    fun onOrbTapped() {
        if (continuousSession || phase != VoiceOrbPhase.IDLE) {
            stopAllAiWork(endContinuous = true)
            showCard = false
        } else {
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

    val infiniteAnim = rememberInfiniteTransition(label = "orbAnim")
    val pulseScale by infiniteAnim.animateFloat(
        initialValue = 1f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )
    val gradientShift by infiniteAnim.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "gradientShift",
    )
    val isSessionActive = continuousSession || phase == VoiceOrbPhase.LISTENING || phase == VoiceOrbPhase.WORKING || phase == VoiceOrbPhase.SPEAKING

    Box(modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        ) {
            // Translucent, ultra-compact Glassmorphism Voice HUD (never saturates the screen!)
            AnimatedVisibility(
                visible = showCard && (isSessionActive || statusCaption.isNotBlank()),
                enter = fadeIn(tween(200)) + slideInVertically { it / 3 },
                exit = fadeOut(tween(180)) + slideOutVertically { it / 3 },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF0A1020).copy(alpha = 0.62f),
                                    Color(0xFF0F172A).copy(alpha = 0.70f),
                                ),
                            ),
                        )
                        .border(
                            1.dp,
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF38BDF8).copy(alpha = 0.55f),
                                    Color(0xFF8B5CF6).copy(alpha = 0.55f),
                                    Color(0xFF22D3EE).copy(alpha = 0.45f),
                                ),
                            ),
                            RoundedCornerShape(18.dp),
                        )
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                tint = when (phase) {
                                    VoiceOrbPhase.SPEAKING -> Color(0xFF34D399)
                                    VoiceOrbPhase.WORKING -> Color(0xFFA78BFA)
                                    else -> Color(0xFF38BDF8)
                                },
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = when (phase) {
                                    VoiceOrbPhase.LISTENING -> "Krono IA • En ligne"
                                    VoiceOrbPhase.WORKING -> "Krono IA • En action"
                                    VoiceOrbPhase.SPEAKING -> "Krono IA • Parole"
                                    else -> "Krono IA"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF7DD3FC),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    showCard = false
                                    onOpenFullAiChat()
                                },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInFull,
                                    contentDescription = "Ouvrir le chat IA",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    stopAllAiWork(endContinuous = true)
                                    showCard = false
                                },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Fermer",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }

                    if (liveTranscript.isNotBlank()) {
                        Text(
                            text = "« $liveTranscript »",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.96f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (statusCaption.isNotBlank()) {
                        Text(
                            text = statusCaption,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            color = Color(0xFFCBD5E1).copy(alpha = 0.90f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Morphing Voice -> Animated IA Gradient Orb Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isAutoScrolling) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(KronoRadii.Pill))
                            .background(KronoColors.AlertTerracotta.copy(alpha = 0.85f))
                            .clickable {
                                engineManager.pageStopAutoScroll()
                                isAutoScrolling = false
                            }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Stop scroll",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(56.dp),
                ) {
                    if (isSessionActive) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            when (phase) {
                                                VoiceOrbPhase.WORKING -> Color(0xFFA855F7).copy(alpha = 0.50f)
                                                VoiceOrbPhase.SPEAKING -> Color(0xFF10B981).copy(alpha = 0.45f)
                                                else -> Color(0xFF06B6D4).copy(alpha = 0.48f)
                                            },
                                            Color.Transparent,
                                        ),
                                    ),
                                ),
                        )
                    }

                    val orbColors = when {
                        !isSessionActive -> listOf(
                            Color(0xFF1E293B).copy(alpha = 0.88f),
                            Color(0xFF0F172A).copy(alpha = 0.92f),
                        )
                        phase == VoiceOrbPhase.WORKING -> listOf(
                            Color(0xFF2563EB),
                            Color(0xFF8B5CF6),
                            Color(0xFFEC4899),
                            Color(0xFF06B6D4),
                        )
                        phase == VoiceOrbPhase.SPEAKING -> listOf(
                            Color(0xFF059669),
                            Color(0xFF06B6D4),
                            Color(0xFF3B82F6),
                        )
                        else -> listOf(
                            Color(0xFF06B6D4),
                            Color(0xFF2563EB),
                            Color(0xFF7C3AED),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .shadow(if (isSessionActive) 14.dp else 8.dp, CircleShape, clip = false)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = orbColors,
                                    start = Offset(0f, 120f * gradientShift),
                                    end = Offset(120f, 120f * (1f - gradientShift)),
                                ),
                            )
                            .border(
                                width = if (isSessionActive) 1.5.dp else 1.dp,
                                brush = if (isSessionActive) {
                                    Brush.linearGradient(listOf(Color(0xFF67E8F9), Color(0xFFC084FC)))
                                } else {
                                    Brush.linearGradient(listOf(Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.12f)))
                                },
                                shape = CircleShape,
                            )
                            .clickable(onClick = ::onOrbTapped),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSessionActive) {
                            // Morphs into animated IA emblem when active!
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = when (phase) {
                                        VoiceOrbPhase.SPEAKING -> Icons.AutoMirrored.Rounded.VolumeUp
                                        else -> Icons.Rounded.AutoAwesome
                                    },
                                    contentDescription = "Arrêter Krono IA",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "IA",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Activer Krono IA Vocal",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
