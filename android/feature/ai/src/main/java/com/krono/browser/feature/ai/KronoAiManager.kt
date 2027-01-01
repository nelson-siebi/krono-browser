package com.krono.browser.feature.ai

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

enum class AiProvider(
    val displayName: String,
    val defaultModel: String,
    val defaultEndpoint: String,
    val requiresApiKey: Boolean,
) {
    GEMINI(
        displayName = "Google Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultEndpoint = "https://generativelanguage.googleapis.com/v1beta/models",
        requiresApiKey = true,
    ),
    OPENAI_COMPAT(
        displayName = "OpenAI / Groq / DeepSeek / OpenRouter",
        defaultModel = "gpt-4o-mini",
        defaultEndpoint = "https://api.openai.com/v1/chat/completions",
        requiresApiKey = true,
    ),
    CLAUDE(
        displayName = "Anthropic Claude",
        defaultModel = "claude-3-5-sonnet-latest",
        defaultEndpoint = "https://api.anthropic.com/v1/messages",
        requiresApiKey = true,
    ),
    COLAB_CUSTOM(
        displayName = "Colab / Ollama / Serveur Perso",
        defaultModel = "llama3.2",
        defaultEndpoint = "https://votre-tunnel.trycloudflare.com/v1/chat/completions",
        requiresApiKey = false,
    ),
}

data class AiOpenTabContext(
    val title: String,
    val url: String,
    val isActive: Boolean,
)

data class AiPageState(
    val url: String? = null,
    val title: String? = null,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val isStartPage: Boolean = false,
    val networkStatus: String = "En ligne",
    val isVpnActive: Boolean = false,
    val isCaptivePortal: Boolean = false,
    val recentDiagnosticErrors: String = "",
)

data class AiMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
)

data class AiAgentStep(
    val type: String,
    val target: String = "",
    val value: String = "",
    val spokenNote: String = "",
)

data class AiAgentPlan(
    val understoodIntent: String = "",
    val spokenStart: String = "",
    val steps: List<AiAgentStep> = emptyList(),
    val spokenEnd: String = "",
)

data class AiUiState(
    val provider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val customEndpoint: String = AiProvider.OPENAI_COMPAT.defaultEndpoint,
    val modelName: String = AiProvider.GEMINI.defaultModel,
    val shareOpenTabsContext: Boolean = true,
    val messages: List<AiMessage> = emptyList(),
    val isThinking: Boolean = false,
    val isTestingConnection: Boolean = false,
    val connectionTestResult: String? = null,
    val errorMessage: String? = null,
)

/**
 * Universal, lazy-loaded AI Assistant client for Krono Browser (Nelsius Studio).
 * Supports ANY AI backend:
 * - Google Gemini
 * - OpenAI, Groq, DeepSeek, Mistral, OpenRouter
 * - Anthropic Claude
 * - Any Google Colab (ngrok / cloudflared / vLLM / FastAPI) or local Ollama endpoint
 *
 * Includes live connection testing and multi-tab open-session context awareness.
 */
class KronoAiManager(
    appContext: Context,
    private val onLog: (level: String, message: String) -> Unit = { _, _ -> },
    private val proxyProvider: () -> java.net.Proxy? = { null },
) {

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(loadSavedConfig())
    val state: StateFlow<AiUiState> = _state.asStateFlow()

    fun updateConfig(
        provider: AiProvider,
        apiKey: String,
        modelName: String,
        customEndpoint: String,
        shareOpenTabsContext: Boolean = _state.value.shareOpenTabsContext,
    ) {
        val cleanKey = apiKey.trim()
        val cleanModel = modelName.trim().ifBlank { provider.defaultModel }
        val cleanEndpoint = customEndpoint.trim().ifBlank { provider.defaultEndpoint }

        prefs.edit()
            .putString(KEY_PROVIDER, provider.name)
            .putString(KEY_API_KEY, cleanKey)
            .putString(KEY_MODEL, cleanModel)
            .putString(KEY_ENDPOINT, cleanEndpoint)
            .putBoolean(KEY_SHARE_TABS, shareOpenTabsContext)
            .apply()

        _state.update {
            it.copy(
                provider = provider,
                apiKey = cleanKey,
                modelName = cleanModel,
                customEndpoint = cleanEndpoint,
                shareOpenTabsContext = shareOpenTabsContext,
                connectionTestResult = null,
                errorMessage = null,
            )
        }
    }

    fun testConnection() {
        val snapshot = _state.value
        if (snapshot.isTestingConnection) return
        if (snapshot.provider.requiresApiKey && snapshot.apiKey.isBlank()) {
            _state.update { it.copy(connectionTestResult = "Clé API requise pour ${snapshot.provider.displayName}.") }
            return
        }

        _state.update { it.copy(isTestingConnection = true, connectionTestResult = "Test en cours…", errorMessage = null) }
        scope.launch {
            val start = System.currentTimeMillis()
            try {
                val reply = withContext(Dispatchers.IO) {
                    dispatchPrompt(snapshot, "Réponds uniquement par OK.")
                }
                val ms = System.currentTimeMillis() - start
                _state.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestResult = "Connecté ✓ (${ms} ms) — ${reply.take(40)}",
                    )
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestResult = "Échec : ${t.message ?: "serveur injoignable"}",
                    )
                }
            }
        }
    }

    fun clearConversation() {
        _state.update { it.copy(messages = emptyList(), errorMessage = null) }
    }

    fun recordVoiceTurn(userText: String, assistantText: String) {
        val u = userText.trim()
        val a = assistantText.trim()
        if (u.isEmpty() && a.isEmpty()) return
        _state.update { cur ->
            val next = ArrayList(cur.messages)
            if (u.isNotEmpty()) next.add(AiMessage(isUser = true, text = u))
            if (a.isNotEmpty()) next.add(AiMessage(isUser = false, text = a))
            cur.copy(messages = next.takeLast(40))
        }
    }

    private fun describePageState(pageState: AiPageState?, activeTabTitle: String?, activeTabUrl: String?): String {
        val sb = StringBuilder()
        if (pageState != null) {
            sb.append("État réseau : ${pageState.networkStatus}")
            if (pageState.isVpnActive) sb.append(" (VPN actif — certains sites/YouTube peuvent ralentir ou bloquer)")
            if (pageState.isCaptivePortal) sb.append(" (PORTAIL CAPTIF Wi-Fi détecté — authentification réseau requise !)")
            sb.append("\n")
            when {
                pageState.isStartPage || pageState.url.isNullOrBlank() ->
                    sb.append("Page affichée : écran d'accueil Krono (aucun site web chargé).\n")
                pageState.isLoading && pageState.progress < 90 ->
                    sb.append("Page en cours de chargement (${pageState.progress}%) : ${pageState.title ?: "titre non reçu"} (${pageState.url}). ATTENTION : l'écran peut encore être blanc ou le réseau lent. Ne prétends PAS voir le contenu de la page tant qu'elle n'est pas chargée.\n")
                pageState.title.isNullOrBlank() && !pageState.isLoading ->
                    sb.append("Page potentiellement BLANCHE ou bloquée (${pageState.url}, titre vide, chargement terminé). Préviens l'utilisateur honnêtement et propose d'actualiser ou de vérifier le réseau/VPN.\n")
                else ->
                    sb.append("Page active : ${pageState.title} (${pageState.url}, chargée à ${pageState.progress}%)\n")
            }
            if (pageState.recentDiagnosticErrors.isNotBlank()) {
                sb.append("Erreurs/alertes récentes de Krono (utilise-les pour diagnostiquer un souci) :\n")
                sb.append(pageState.recentDiagnosticErrors.trim())
                sb.append("\n")
            }
        } else if (!activeTabUrl.isNullOrBlank()) {
            sb.append("Onglet actif : ${activeTabTitle ?: "Sans titre"} ($activeTabUrl)\n")
        }
        return sb.toString()
    }

    fun sendPrompt(
        userPrompt: String,
        activeTabTitle: String?,
        activeTabUrl: String?,
        openTabs: List<AiOpenTabContext> = emptyList(),
        pageState: AiPageState? = null,
    ) {
        val prompt = userPrompt.trim()
        if (prompt.isEmpty() || _state.value.isThinking) return

        val snapshot = _state.value
        if (snapshot.provider.requiresApiKey && snapshot.apiKey.isBlank()) {
            _state.update {
                it.copy(
                    errorMessage = "Configure ton fournisseur IA (Gemini, OpenAI, Claude ou Colab/Ollama) via l'icône Réglages ci-dessus.",
                )
            }
            return
        }

        val priorHistory = snapshot.messages.takeLast(10)
        _state.update {
            it.copy(
                messages = (it.messages + AiMessage(isUser = true, text = prompt)).takeLast(40),
                isThinking = true,
                errorMessage = null,
            )
        }

        scope.launch {
            try {
                val systemPrompt = buildString {
                    append("Tu es l'assistant intégré de Krono Browser (par Nelsius Studio). Réponds de façon claire, posée, honnête et utile en français.\n")
                    append("MÉMOIRE : tu disposes de l'historique récent de la conversation — tiens-en compte pour comprendre les pronoms, suites et références.\n")
                    append("HONNÊTETÉ VISUELLE : tu ne vois que les métadonnées ci-dessous (pas de capture d'écran directe). Si une page est blanche, encore en chargement ou si le réseau est lent/hors ligne, dis-le clairement au lieu d'inventer du contenu.\n")
                    append("Si l'utilisateur demande de remplir un formulaire ou de rédiger des champs, fournis des valeurs prêtes à copier champ par champ.\n")
                    append("\n")
                    append(describePageState(pageState, activeTabTitle, activeTabUrl))
                    if (snapshot.shareOpenTabsContext && openTabs.isNotEmpty()) {
                        append("\nSessions / onglets actuellement ouverts dans Krono :\n")
                        openTabs.take(12).forEachIndexed { idx, tab ->
                            val tag = if (tab.isActive) " [ONGLET ACTIF]" else ""
                            append("${idx + 1}. ${tab.title} — ${tab.url}$tag\n")
                        }
                    }
                }

                onLog("INFO", "IA chat (${snapshot.provider.name}) • hist=${priorHistory.size} • loading=${pageState?.isLoading ?: false}")
                val reply = withContext(Dispatchers.IO) {
                    dispatchPrompt(
                        snapshot = snapshot,
                        fullPrompt = prompt,
                        history = priorHistory,
                        systemInstruction = systemPrompt,
                    )
                }

                _state.update {
                    it.copy(
                        messages = (it.messages + AiMessage(isUser = false, text = reply)).takeLast(40),
                        isThinking = false,
                    )
                }
            } catch (t: Throwable) {
                onLog("ERROR", "IA chat échoué : ${t.message ?: "erreur réseau"}")
                _state.update {
                    it.copy(
                        isThinking = false,
                        errorMessage = t.message ?: "Erreur réseau vers le fournisseur IA",
                    )
                }
            }
        }
    }

    /**
     * Autonomous multi-step browser agent planner with conversation memory & real page-state awareness.
     * Turns a natural-language voice goal into structured, visible browser actions + honest French narration.
     */
    suspend fun planAutonomousTask(
        userGoal: String,
        activeTabTitle: String?,
        activeTabUrl: String?,
        openTabs: List<AiOpenTabContext> = emptyList(),
        pageState: AiPageState? = null,
    ): AiAgentPlan? {
        val snapshot = _state.value
        if (snapshot.provider.requiresApiKey && snapshot.apiKey.isBlank()) return null

        val priorHistory = snapshot.messages.takeLast(8)
        val systemPrompt = buildString {
            append("Tu es l'agent vocal réfléchi de Krono Browser (Nelsius Studio). ")
            append("L'utilisateur te parle à voix haute pendant qu'il regarde son navigateur.\n")
            append("RÈGLES CRITIQUES :\n")
            append("1. MÉMOIRE : tiens compte de l'historique de la conversation pour comprendre la suite logique.\n")
            append("2. HONNÊTETÉ SUR L'ÉCRAN & LE RÉSEAU : regarde attentivement l'état réel de la page ci-dessous. ")
            append("Si le réseau est hors ligne, si la page est en cours de chargement (<90%), ou si la page semble blanche/vide, NE PRÉTENDS JAMAIS voir des éléments dessus ! ")
            append("Dis-le honnêtement à voix haute (ex. « La page est encore en cours de chargement, le réseau semble lent ») et ne lance pas d'actions click/fill à l'aveugle.\n")
            append("3. RÉFLEXION & ASR : la transcription vocale peut déformer des mots (ex: 'collab' = Google Colab, 'izy' = IzyDownloader). ")
            append("Comprends les mots français simples comme 'guitare', 'recette', 'météo', etc. Si un mot est trop court ou ambigu sans action claire, demande une précision brève ou propose une recherche Google plutôt que d'inventer.\n")
            append("4. FORMAT : réponds UNIQUEMENT avec un objet JSON valide (sans markdown ```json) :\n")
            append("""{"understoodIntent":"reformulation claire et fidèle","spokenStart":"phrase courte dite immédiatement en français (vide si simple question)","steps":[{"type":"navigate|wait|fill|click|scroll|auto_scroll|stop_scroll|find|back|reload|new_tab|close_tab|freeze_others|pin_tab|split_screen|desktop_mode|private_tab|open_downloads|open_history|open_extensions|open_settings|open_izy|open_tabs|translate_page|share_page|save_pdf","target":"url ou champ ou bouton","value":"valeur ou pixels","spokenNote":"courte narration"}],"spokenEnd":"réponse ou conclusion claire et honnête en français"}""")
            append("\n5. ACTIONS KRONO INTERNES : tu peux piloter TOUT Krono — 'freeze_others' (geler les onglets secondaires), 'pin_tab' (Mode Tâche Longue), 'new_tab' (target=url optionnelle), 'close_tab' (fermer l'onglet actif), 'reload', 'split_screen', 'desktop_mode' (basculer Mode PC/Mobile), 'private_tab' (ouvrir un onglet privé), 'open_downloads', 'open_history', 'open_extensions', 'open_settings', 'open_izy' (IzyDownloader), 'open_tabs' (gestionnaire d'onglets), 'translate_page', 'share_page', 'save_pdf'.\n")
            append("6. Si c'est une question générale ou une discussion sans action web, mets steps:[] et réponds naturellement dans spokenEnd.\n")
            append("7. Ne valide jamais un paiement réel sans demander.\n\n")
            append(describePageState(pageState, activeTabTitle, activeTabUrl))
            if (openTabs.isNotEmpty()) {
                append("Onglets ouverts : ${openTabs.take(6).joinToString { "${it.title} (${it.url})" }}\n")
            }
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                onLog("INFO", "Agent vocal (${snapshot.provider.name}) • hist=${priorHistory.size} • url=${pageState?.url ?: activeTabUrl ?: "home"} • prog=${pageState?.progress ?: 0}%")
                val raw = dispatchPrompt(
                    snapshot = snapshot,
                    fullPrompt = "Transcription vocale : $userGoal",
                    history = priorHistory,
                    systemInstruction = systemPrompt,
                ).trim()
                val extractedJson = extractFirstJsonObject(raw)
                if (extractedJson == null) {
                    onLog("WARN", "Agent vocal : JSON introuvable (${raw.take(90).replace('\n', ' ')})")
                    return@runCatching null
                }
                val obj = JSONObject(extractedJson)
                val stepsJson = obj.optJSONArray("steps") ?: JSONArray()
                val steps = buildList {
                    for (i in 0 until stepsJson.length()) {
                        val s = stepsJson.optJSONObject(i) ?: continue
                        val type = s.optString("type").trim().lowercase()
                        if (type.isNotBlank()) {
                            add(
                                AiAgentStep(
                                    type = type,
                                    target = s.optString("target", ""),
                                    value = s.optString("value", ""),
                                    spokenNote = s.optString("spokenNote", ""),
                                ),
                            )
                        }
                    }
                }
                val plan = AiAgentPlan(
                    understoodIntent = obj.optString("understoodIntent", ""),
                    spokenStart = obj.optString("spokenStart", ""),
                    steps = steps,
                    spokenEnd = obj.optString("spokenEnd", ""),
                )
                recordVoiceTurn(
                    userText = plan.understoodIntent.ifBlank { userGoal },
                    assistantText = plan.spokenEnd.ifBlank { plan.spokenStart },
                )
                plan
            }.onFailure { err ->
                onLog("ERROR", "Agent vocal échoué : ${err.message ?: "erreur inconnue"}")
            }.getOrNull()
        }
    }

    private fun extractFirstJsonObject(raw: String): String? {
        val cleaned = raw
            .replace(Regex("```(?:json)?", RegexOption.IGNORE_CASE), "")
            .trim()
        val start = cleaned.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escapeNext = false
        for (i in start until cleaned.length) {
            val c = cleaned[i]
            if (escapeNext) {
                escapeNext = false
                continue
            }
            if (c == '\\' && inString) {
                escapeNext = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') depth++
                else if (c == '}') {
                    depth--
                    if (depth == 0) {
                        return cleaned.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun dispatchPrompt(
        snapshot: AiUiState,
        fullPrompt: String,
        history: List<AiMessage> = emptyList(),
        systemInstruction: String? = null,
    ): String {
        return when (snapshot.provider) {
            AiProvider.GEMINI -> callGemini(
                apiKey = snapshot.apiKey,
                model = snapshot.modelName,
                prompt = fullPrompt,
                history = history,
                systemInstruction = systemInstruction,
            )
            AiProvider.CLAUDE -> callClaude(
                endpoint = snapshot.customEndpoint,
                apiKey = snapshot.apiKey,
                model = snapshot.modelName,
                prompt = fullPrompt,
                history = history,
                systemInstruction = systemInstruction,
            )
            AiProvider.OPENAI_COMPAT, AiProvider.COLAB_CUSTOM -> callOpenAiCompatible(
                endpoint = snapshot.customEndpoint,
                apiKey = snapshot.apiKey,
                model = snapshot.modelName,
                prompt = fullPrompt,
                history = history,
                systemInstruction = systemInstruction,
            )
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        prompt: String,
        history: List<AiMessage>,
        systemInstruction: String?,
    ): String {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
        val contents = JSONArray()
        history.forEach { msg ->
            contents.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", msg.text))),
            )
        }
        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", prompt))),
        )
        val body = JSONObject().apply {
            if (!systemInstruction.isNullOrBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))),
                )
            }
            put("contents", contents)
        }
        val responseText = postJson(url, body.toString(), headers = emptyMap())
        val root = JSONObject(responseText)
        val candidates = root.optJSONArray("candidates")
            ?: throw IllegalStateException("Réponse Gemini vide")
        val first = candidates.getJSONObject(0)
        val parts = first.getJSONObject("content").getJSONArray("parts")
        return parts.getJSONObject(0).optString("text", "(Réponse vide)").trim()
    }

    private fun callClaude(
        endpoint: String,
        apiKey: String,
        model: String,
        prompt: String,
        history: List<AiMessage>,
        systemInstruction: String?,
    ): String {
        val url = URL(endpoint.ifBlank { AiProvider.CLAUDE.defaultEndpoint })
        val messages = JSONArray()
        history.forEach { msg ->
            messages.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "assistant")
                    .put("content", msg.text),
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", prompt))
        val body = JSONObject().apply {
            put("model", model)
            put("max_tokens", 1024)
            if (!systemInstruction.isNullOrBlank()) put("system", systemInstruction)
            put("messages", messages)
        }
        val headers = mapOf(
            "x-api-key" to apiKey,
            "anthropic-version" to "2023-06-01",
        )
        val responseText = postJson(url, body.toString(), headers = headers)
        val root = JSONObject(responseText)
        val content = root.optJSONArray("content")
            ?: throw IllegalStateException("Réponse Claude vide")
        return content.getJSONObject(0).optString("text", "(Réponse vide)").trim()
    }

    private fun callOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        prompt: String,
        history: List<AiMessage>,
        systemInstruction: String?,
    ): String {
        val url = URL(endpoint)
        val messages = JSONArray()
        if (!systemInstruction.isNullOrBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemInstruction))
        }
        history.forEach { msg ->
            messages.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "assistant")
                    .put("content", msg.text),
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", prompt))
        val body = JSONObject().apply {
            put("model", model)
            put("messages", messages)
        }
        val headers = if (apiKey.isNotBlank()) mapOf("Authorization" to "Bearer $apiKey") else emptyMap()
        val responseText = postJson(url, body.toString(), headers = headers)
        val root = JSONObject(responseText)
        val choices = root.optJSONArray("choices")
        if (choices != null && choices.length() > 0) {
            return choices.getJSONObject(0).getJSONObject("message").optString("content", "(Réponse vide)").trim()
        }
        val ollamaMsg = root.optJSONObject("message")?.optString("content")
        if (!ollamaMsg.isNullOrBlank()) return ollamaMsg.trim()
        val direct = root.optString("response").ifBlank { root.optString("text").ifBlank { root.optString("output") } }
        if (direct.isNotBlank()) return direct.trim()
        throw IllegalStateException("Format de réponse IA non reconnu")
    }

    private fun postJson(url: URL, jsonPayload: String, headers: Map<String, String>): String {
        val proxy = proxyProvider()
        val conn = ((if (proxy != null) url.openConnection(proxy) else url.openConnection()) as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "KronoBrowser/1.5.6")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(jsonPayload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } } ?: ""
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code : ${text.take(180)}")
            }
            return text
        } catch (e: java.net.UnknownHostException) {
            val proxyNote = if (proxy != null) " / proxy actif" else ""
            throw IllegalStateException("Serveur IA introuvable (DNS$proxyNote). Vérifie ton VPN, ton proxy ou ta connexion mobile.", e)
        } finally {
            conn.disconnect()
        }
    }

    private fun loadSavedConfig(): AiUiState {
        val provider = runCatching {
            AiProvider.valueOf(prefs.getString(KEY_PROVIDER, AiProvider.GEMINI.name) ?: "")
        }.getOrDefault(AiProvider.GEMINI)
        return AiUiState(
            provider = provider,
            apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            modelName = prefs.getString(KEY_MODEL, provider.defaultModel) ?: provider.defaultModel,
            customEndpoint = prefs.getString(KEY_ENDPOINT, provider.defaultEndpoint) ?: provider.defaultEndpoint,
            shareOpenTabsContext = prefs.getBoolean(KEY_SHARE_TABS, true),
        )
    }

    companion object {
        private const val PREFS_NAME = "krono_ai_config"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL = "model_name"
        private const val KEY_ENDPOINT = "custom_endpoint"
        private const val KEY_SHARE_TABS = "share_open_tabs"
    }
}
