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
class KronoAiManager(appContext: Context) {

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

    fun sendPrompt(
        userPrompt: String,
        activeTabTitle: String?,
        activeTabUrl: String?,
        openTabs: List<AiOpenTabContext> = emptyList(),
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

        _state.update {
            it.copy(
                messages = it.messages + AiMessage(isUser = true, text = prompt),
                isThinking = true,
                errorMessage = null,
            )
        }

        scope.launch {
            try {
                val contextHeader = buildString {
                    append("Tu es l'assistant intégré de Krono Browser (par Nelsius Studio). Réponds de façon claire, directe et utile en français.\n")
                    append("Si l'utilisateur demande de remplir un formulaire ou de rédiger des champs, fournis des valeurs prêtes à copier champ par champ.\n")
                    if (snapshot.shareOpenTabsContext) {
                        if (openTabs.isNotEmpty()) {
                            append("\nSessions / onglets actuellement ouverts dans Krono :\n")
                            openTabs.take(12).forEachIndexed { idx, tab ->
                                val tag = if (tab.isActive) " [ONGLET ACTIF]" else ""
                                append("${idx + 1}. ${tab.title} — ${tab.url}$tag\n")
                            }
                        } else if (!activeTabUrl.isNullOrBlank()) {
                            append("Onglet actif : ${activeTabTitle ?: "Sans titre"} ($activeTabUrl)\n")
                        }
                    }
                }
                val fullPrompt = "$contextHeader\nDemande utilisateur : $prompt"

                val reply = withContext(Dispatchers.IO) {
                    dispatchPrompt(snapshot, fullPrompt)
                }

                _state.update {
                    it.copy(
                        messages = it.messages + AiMessage(isUser = false, text = reply),
                        isThinking = false,
                    )
                }
            } catch (t: Throwable) {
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
     * Autonomous multi-step browser agent planner:
     * Turns a natural-language voice goal (e.g. "Va sur github.com et remplis le champ recherche avec krono")
     * into structured, visible browser actions + real-time spoken French narration.
     */
    suspend fun planAutonomousTask(
        userGoal: String,
        activeTabTitle: String?,
        activeTabUrl: String?,
        openTabs: List<AiOpenTabContext> = emptyList(),
    ): AiAgentPlan? {
        val snapshot = _state.value
        if (snapshot.provider.requiresApiKey && snapshot.apiKey.isBlank()) return null

        val plannerPrompt = buildString {
            append("Tu es l'agent vocal autonome de Krono Browser (Nelsius Studio). ")
            append("L'utilisateur te parle à voix haute pendant qu'il regarde son navigateur.\n")
            append("IMPORTANT — Reformulation intelligente (ASR) : la transcription vocale peut contenir des mots mal prononcés, mal découpés, déplacés, des fautes phonétiques ou un mélange français/anglais (ex: 'collab' = Google Colab, 'izy' = IzyDownloader, 'téléch' = télécharger, 'remplie' = remplir, noms de sites/champs déformés). ")
            append("Déduis TOUJOURS l'intention réelle de l'utilisateur à partir du contexte de la page ouverte et des onglets, reformule mentalement sa phrase proprement, et exécute exactement ce qu'il voulait dire sans bloquer sur une faute de dictée.\n")
            append("Réponds UNIQUEMENT avec un objet JSON valide (sans markdown ```json) au format :\n")
            append("""{"understoodIntent":"reformulation claire et courte de ce que l'utilisateur a voulu dire","spokenStart":"phrase courte dite immédiatement en français","steps":[{"type":"navigate|wait|fill|click|scroll|auto_scroll|stop_scroll|find|back","target":"url ou nom du champ ou bouton","value":"valeur à saisir ou pixels","spokenNote":"courte narration en français"}],"spokenEnd":"conclusion parlée en français"}""")
            append("\nRègles :\n")
            append("- Si l'utilisateur demande d'aller sur un site et faire des actions (remplir un formulaire, créer un compte, chercher), mets 'navigate' puis 'wait' (value:'2200'), puis les 'fill' et 'click'.\n")
            append("- Si c'est une question générale ou une discussion sans action web, mets steps:[] et réponds naturellement dans spokenEnd.\n")
            append("- Ne valide jamais un paiement réel sans demander.\n")
            if (!activeTabUrl.isNullOrBlank()) {
                append("Onglet actuellement visible : ${activeTabTitle ?: ""} ($activeTabUrl)\n")
            }
            if (openTabs.isNotEmpty()) {
                append("Onglets ouverts : ${openTabs.take(6).joinToString { "${it.title} (${it.url})" }}\n")
            }
            append("Transcription vocale brute : $userGoal")
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val raw = dispatchPrompt(snapshot, plannerPrompt).trim()
                val jsonStr = raw
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()
                val startIdx = jsonStr.indexOf('{')
                val endIdx = jsonStr.lastIndexOf('}')
                if (startIdx < 0 || endIdx <= startIdx) return@runCatching null
                val obj = JSONObject(jsonStr.substring(startIdx, endIdx + 1))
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
                AiAgentPlan(
                    understoodIntent = obj.optString("understoodIntent", ""),
                    spokenStart = obj.optString("spokenStart", ""),
                    steps = steps,
                    spokenEnd = obj.optString("spokenEnd", ""),
                )
            }.getOrNull()
        }
    }

    private fun dispatchPrompt(snapshot: AiUiState, fullPrompt: String): String {
        return when (snapshot.provider) {
            AiProvider.GEMINI -> callGemini(
                apiKey = snapshot.apiKey,
                model = snapshot.modelName,
                prompt = fullPrompt,
            )
            AiProvider.CLAUDE -> callClaude(
                endpoint = snapshot.customEndpoint,
                apiKey = snapshot.apiKey,
                model = snapshot.modelName,
                prompt = fullPrompt,
            )
            AiProvider.OPENAI_COMPAT, AiProvider.COLAB_CUSTOM -> callOpenAiCompatible(
                endpoint = snapshot.customEndpoint,
                apiKey = snapshot.apiKey,
                model = snapshot.modelName,
                prompt = fullPrompt,
            )
        }
    }

    private fun callGemini(apiKey: String, model: String, prompt: String): String {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
        val body = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt)),
                    ),
                ),
            )
        }
        val responseText = postJson(url, body.toString(), headers = emptyMap())
        val root = JSONObject(responseText)
        val candidates = root.optJSONArray("candidates")
            ?: throw IllegalStateException("Réponse Gemini vide")
        val first = candidates.getJSONObject(0)
        val parts = first.getJSONObject("content").getJSONArray("parts")
        return parts.getJSONObject(0).optString("text", "(Réponse vide)").trim()
    }

    private fun callClaude(endpoint: String, apiKey: String, model: String, prompt: String): String {
        val url = URL(endpoint.ifBlank { AiProvider.CLAUDE.defaultEndpoint })
        val body = JSONObject().apply {
            put("model", model)
            put("max_tokens", 1024)
            put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put("content", prompt),
                ),
            )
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

    private fun callOpenAiCompatible(endpoint: String, apiKey: String, model: String, prompt: String): String {
        val url = URL(endpoint)
        val body = JSONObject().apply {
            put("model", model)
            put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put("content", prompt),
                ),
            )
        }
        val headers = if (apiKey.isNotBlank()) mapOf("Authorization" to "Bearer $apiKey") else emptyMap()
        val responseText = postJson(url, body.toString(), headers = headers)
        val root = JSONObject(responseText)
        // Support standard OpenAI format, Ollama /api/chat format, or simple Colab {"response": "..."} format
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
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "KronoBrowser/0.7")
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
