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

enum class AiProvider(val displayName: String, val defaultModel: String) {
    GEMINI("Gemini (Google)", "gemini-2.5-flash"),
    OPENAI_COMPAT("OpenAI / Ollama / OpenRouter", "gpt-4o-mini"),
}

data class AiMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
)

data class AiUiState(
    val provider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val customEndpoint: String = "https://api.openai.com/v1/chat/completions",
    val modelName: String = AiProvider.GEMINI.defaultModel,
    val messages: List<AiMessage> = emptyList(),
    val isThinking: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Optional, lazy-loaded AI Assistant client for Krono Browser.
 * Consumes zero RAM and zero CPU until the user explicitly opens the AI sheet.
 * Supports BYOK (Bring Your Own Key) for Gemini and OpenAI-compatible/local Ollama endpoints.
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
    ) {
        val cleanKey = apiKey.trim()
        val cleanModel = modelName.trim().ifBlank { provider.defaultModel }
        val cleanEndpoint = customEndpoint.trim().ifBlank { "https://api.openai.com/v1/chat/completions" }

        prefs.edit()
            .putString(KEY_PROVIDER, provider.name)
            .putString(KEY_API_KEY, cleanKey)
            .putString(KEY_MODEL, cleanModel)
            .putString(KEY_ENDPOINT, cleanEndpoint)
            .apply()

        _state.update {
            it.copy(
                provider = provider,
                apiKey = cleanKey,
                modelName = cleanModel,
                customEndpoint = cleanEndpoint,
                errorMessage = null,
            )
        }
    }

    fun clearConversation() {
        _state.update { it.copy(messages = emptyList(), errorMessage = null) }
    }

    fun sendPrompt(
        userPrompt: String,
        activeTabTitle: String?,
        activeTabUrl: String?,
    ) {
        val prompt = userPrompt.trim()
        if (prompt.isEmpty() || _state.value.isThinking) return

        val snapshot = _state.value
        val needsKey = snapshot.provider == AiProvider.GEMINI ||
            !snapshot.customEndpoint.contains("localhost") && !snapshot.customEndpoint.contains("127.0.0.1") && !snapshot.customEndpoint.contains("10.0.2.2")

        if (needsKey && snapshot.apiKey.isBlank()) {
            _state.update {
                it.copy(
                    errorMessage = "Configure ta clé API (Gemini, OpenAI ou Ollama local) via le bouton Clé API ci-dessus.",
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
                    append("Tu es l'assistant intégré de Krono Browser. Réponds de façon claire, directe et concise en français.\n")
                    if (!activeTabUrl.isNullOrBlank()) {
                        append("Onglet actif de l'utilisateur : ")
                        append(activeTabTitle ?: "Sans titre")
                        append(" (")
                        append(activeTabUrl)
                        append(")\n")
                    }
                }
                val fullPrompt = "$contextHeader\nDemande utilisateur : $prompt"

                val reply = withContext(Dispatchers.IO) {
                    when (snapshot.provider) {
                        AiProvider.GEMINI -> callGemini(
                            apiKey = snapshot.apiKey,
                            model = snapshot.modelName,
                            prompt = fullPrompt,
                        )
                        AiProvider.OPENAI_COMPAT -> callOpenAiCompatible(
                            endpoint = snapshot.customEndpoint,
                            apiKey = snapshot.apiKey,
                            model = snapshot.modelName,
                            prompt = fullPrompt,
                        )
                    }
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
        val responseText = postJson(url, body.toString(), authHeader = null)
        val root = JSONObject(responseText)
        val candidates = root.optJSONArray("candidates")
            ?: throw IllegalStateException("Réponse Gemini vide")
        val first = candidates.getJSONObject(0)
        val parts = first.getJSONObject("content").getJSONArray("parts")
        return parts.getJSONObject(0).getString("text").trim()
    }

    private fun callOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        prompt: String,
    ): String {
        val url = URL(endpoint)
        val body = JSONObject().apply {
            put("model", model)
            put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", prompt),
                ),
            )
        }
        val auth = apiKey.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        val responseText = postJson(url, body.toString(), authHeader = auth)
        val root = JSONObject(responseText)
        val choices = root.optJSONArray("choices")
            ?: throw IllegalStateException("Réponse API vide")
        return choices.getJSONObject(0).getJSONObject("message").getString("content").trim()
    }

    private fun postJson(url: URL, jsonBody: String, authHeader: String?): String {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (authHeader != null) {
                setRequestProperty("Authorization", authHeader)
            }
        }
        return try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
            } ?: ""
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code : ${text.take(180)}")
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    private fun loadSavedConfig(): AiUiState {
        val providerName = prefs.getString(KEY_PROVIDER, AiProvider.GEMINI.name)
        val provider = runCatching { AiProvider.valueOf(providerName ?: "") }
            .getOrDefault(AiProvider.GEMINI)
        val apiKey = prefs.getString(KEY_API_KEY, "") ?: ""
        val model = prefs.getString(KEY_MODEL, provider.defaultModel) ?: provider.defaultModel
        val endpoint = prefs.getString(KEY_ENDPOINT, "https://api.openai.com/v1/chat/completions")
            ?: "https://api.openai.com/v1/chat/completions"
        return AiUiState(
            provider = provider,
            apiKey = apiKey,
            modelName = model,
            customEndpoint = endpoint,
        )
    }

    companion object {
        private const val PREFS_NAME = "krono_ai_prefs"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL = "model"
        private const val KEY_ENDPOINT = "endpoint"

        val QuickPrompts = listOf(
            "Résumer cette page",
            "Expliquer l'erreur / code",
            "Points clés en 5 puces",
            "Traduire en français",
        )
    }
}
