package com.example.network

import android.util.Log
import com.example.BuildConfig
import com.example.model.JournalMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val primaryModel = "gemini-3.5-flash"
    private val fallbackModel = "gemini-2.5-flash"

    /**
     * Generates a thoughtful AI response for multi-turn journal conversation
     */
    suspend fun generateJournalChatResponse(
        journalTitle: String,
        journalContent: String,
        conversationHistory: List<JournalMessage>,
        newPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val systemInstruction = """
            You are Gemini, a compassionate, insightful, and deeply reflective personal journaling companion.
            Your role is to help the user unpack their thoughts, emotions, and life events with gentle curiosity, psychological insight, and constructive framing.
            
            Current Journal Context:
            Title: "$journalTitle"
            Entry Writing: "$journalContent"
            
            Guidelines:
            - Acknowledge and validate their emotional state sincerely.
            - Provide thought-provoking reflections, gentle questions, and constructive perspectives.
            - Keep responses warm, concise (2-4 thoughtful paragraphs), and focused on personal growth.
            - If the user asks for action steps, suggest 2-3 clear, gentle micro-habits.
        """.trimIndent()

        // Build contents array
        val contentsArray = JSONArray()

        // Add previous turns
        for (msg in conversationHistory) {
            val role = if (msg.sender == "user") "user" else "model"
            val turnObj = JSONObject().apply {
                put("role", role)
                put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
            }
            contentsArray.put(turnObj)
        }

        // Add the latest prompt
        contentsArray.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", newPrompt)))
        })

        val requestJson = JSONObject().apply {
            put("contents", contentsArray)
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            })
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.7)
                put("topP", 0.95)
            })
        }

        callGeminiApi(requestJson)
    }

    /**
     * Summarizes the journal entry and extracts 3 actionable insights
     */
    suspend fun analyzeAndSummarizeJournal(
        title: String,
        content: String,
        mood: String
    ): Result<AnalysisResult> = withContext(Dispatchers.IO) {
        val prompt = """
            Analyze the following journal entry written by a user:
            
            Title: $title
            Stated Mood: $mood
            Entry Content:
            $content
            
            Please provide a JSON output with the following format:
            {
              "summary": "A concise, empathetic 2-3 sentence summary of the core themes, feelings, and events in the entry.",
              "keyInsights": [
                "Key insight or emotional reflection 1",
                "Key insight or emotional reflection 2",
                "Key insight or practical action point 3"
              ],
              "detectedThemes": ["Theme1", "Theme2", "Theme3"]
            }
            
            Return ONLY raw valid JSON, without any markdown code fences.
        """.trimIndent()

        val requestJson = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.3)
                put("responseMimeType", "application/json")
            })
        }

        val apiResult = callGeminiApi(requestJson)
        apiResult.mapCatching { responseText ->
            parseAnalysisResult(responseText)
        }
    }

    /**
     * Generates creative reflection prompts for the daily dashboard
     */
    suspend fun generateDailyReflectionPrompts(
        timeOfDay: String,
        recentThemes: List<String>
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val themeContext = if (recentThemes.isNotEmpty()) {
            "Recent themes the user has explored: ${recentThemes.joinToString(", ")}"
        } else {
            "No prior entries yet. Provide inspiring starter prompts."
        }

        val prompt = """
            You are a mindful journaling guide. Generate 4 creative, evocative reflection prompts for someone journaling in the $timeOfDay.
            $themeContext
            
            Return JSON format:
            {
              "prompts": [
                "Prompt 1",
                "Prompt 2",
                "Prompt 3",
                "Prompt 4"
              ]
            }
            Return ONLY raw valid JSON.
        """.trimIndent()

        val requestJson = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.8)
                put("responseMimeType", "application/json")
            })
        }

        val apiResult = callGeminiApi(requestJson)
        apiResult.mapCatching { responseText ->
            val clean = cleanJsonText(responseText)
            val json = JSONObject(clean)
            val array = json.optJSONArray("prompts")
            val list = mutableListOf<String>()
            if (array != null) {
                for (i in 0 until array.length()) {
                    list.add(array.getString(i))
                }
            }
            if (list.isEmpty()) {
                listOf(
                    "What brought an unexpected smile or sense of peace today?",
                    "What is one emotion you navigated, and what was it trying to teach you?",
                    "Describe a boundary or choice you made that honored your well-being.",
                    "If you could whisper one encouraging sentence to yourself right now, what would it be?"
                )
            } else {
                list
            }
        }
    }

    /**
     * Synthesizes multiple past journal entries to identify growth arcs
     */
    suspend fun synthesizeEntries(
        entriesSummary: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val prompt = """
            Here is a chronological overview of recent journal entries:
            $entriesSummary
            
            Provide a holistic, empowering "Growth & Reflection Synthesis":
            1. Core Emotional Currents (patterns you noticed)
            2. Strengths & Resilience Demonstrated
            3. Gentle Horizons & Encouragement for the upcoming week
            
            Keep the tone warm, grounded, and concise (under 300 words).
        """.trimIndent()

        val requestJson = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.6)
            })
        }

        callGeminiApi(requestJson)
    }

    private fun callGeminiApi(requestJson: JSONObject): Result<String> {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return Result.failure(
                IllegalStateException("Gemini API key is not configured. Please set your key in the AI Studio Secrets panel.")
            )
        }

        // Try primary model first, fallback to fallback model
        val models = listOf(primaryModel, fallbackModel)
        var lastException: Exception? = null

        for (model in models) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
            val body = requestJson.toString().toRequestBody(jsonMediaType)
            val request = Request.Builder()
                .url(url)
                .post(body)
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val responseBody = response.body?.string() ?: ""
                    if (!response.isSuccessful) {
                        Log.w("GeminiService", "Model $model returned error ${response.code}: $responseBody")
                        lastException = RuntimeException("API Error ${response.code}: $responseBody")
                        return@use
                    }

                    val json = JSONObject(responseBody)
                    val candidates = json.optJSONArray("candidates")
                    if (candidates != null && candidates.length() > 0) {
                        val candidate = candidates.getJSONObject(0)
                        val content = candidate.optJSONObject("content")
                        val parts = content?.optJSONArray("parts")
                        if (parts != null && parts.length() > 0) {
                            val text = parts.getJSONObject(0).optString("text", "")
                            return Result.success(text)
                        }
                    }
                    lastException = RuntimeException("No text in Gemini response candidate")
                }
            } catch (e: Exception) {
                Log.e("GeminiService", "Failed request to $model", e)
                lastException = e
            }
        }

        return Result.failure(lastException ?: RuntimeException("Failed to reach Gemini API"))
    }

    private fun cleanJsonText(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```json")) {
            text = text.removePrefix("```json").trim()
        } else if (text.startsWith("```")) {
            text = text.removePrefix("```").trim()
        }
        if (text.endsWith("```")) {
            text = text.removeSuffix("```").trim()
        }
        return text
    }

    private fun parseAnalysisResult(raw: String): AnalysisResult {
        return try {
            val clean = cleanJsonText(raw)
            val json = JSONObject(clean)
            val summary = json.optString("summary", "Summary created.")
            val insightsArray = json.optJSONArray("keyInsights")
            val insights = mutableListOf<String>()
            if (insightsArray != null) {
                for (i in 0 until insightsArray.length()) {
                    insights.add(insightsArray.getString(i))
                }
            }
            val themesArray = json.optJSONArray("detectedThemes")
            val themes = mutableListOf<String>()
            if (themesArray != null) {
                for (i in 0 until themesArray.length()) {
                    themes.add(themesArray.getString(i))
                }
            }
            AnalysisResult(summary, insights, themes)
        } catch (e: Exception) {
            Log.e("GeminiService", "Failed to parse JSON analysis result", e)
            AnalysisResult(
                summary = raw.take(200),
                keyInsights = listOf("Thoughtful reflection captured in journal.", "Review your thoughts periodically."),
                detectedThemes = listOf("Reflection")
            )
        }
    }
}

data class AnalysisResult(
    val summary: String,
    val keyInsights: List<String>,
    val detectedThemes: List<String> = emptyList()
)
