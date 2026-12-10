package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.AssistantMessage
import com.example.domain.model.FinanceTransaction
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class VideoBlueprint(
    val title: String,
    val promptAnalysis: String,
    val hindiScript: String,
    val scenesSummary: String,
    val audioCue: String,
    val qualityChecklist: String
)

data class InstagramDraft(
    val title: String,
    val hooks: List<String>,
    val script: String,
    val caption: String,
    val hashtags: String
)

data class ResearchDraft(
    val executiveSummary: String,
    val findings: String,
    val actionPlan: String,
    val citations: String
)

data class AutomationPlanDraft(
    val title: String,
    val description: String,
    val delayMinutes: Long,
    val repeatDaily: Boolean
)

class GeminiAiService {

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // --- 1. Personal Assistant (Hindi Voice & Text Streaming Chat) ---
    private fun assistantSystemInstruction(language: String): Content = content {
        text(
            "You are AITrendPilot Personal Assistant, a sharp, warm, and highly capable AI assistant built for Indian creators and founders. " +
                "Primary language preference: $language (respond naturally in clear Hindi Devanagari or clean Hinglish when prompted in Hindi, or English if asked in English). " +
                "Keep answers practical, concise, voice-friendly (no cluttered markdown symbols when speaking), and never invent fake metrics or external actions you cannot perform."
        )
    }

    private val primaryAssistantModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = assistantSystemInstruction("Hindi (hi-IN)")
        )
    }

    private val fallbackAssistantModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = assistantSystemInstruction("Hindi (hi-IN)")
        )
    }

    fun streamAssistantReply(
        historyMessages: List<AssistantMessage>,
        userPrompt: String
    ): Flow<String> = flow {
        val chatHistory = historyMessages.takeLast(14).map { msg ->
            content(if (msg.role == "MODEL") "model" else "user") {
                text(msg.text)
            }
        }
        val fullText = runWithFallback(primaryAssistantModel, fallbackAssistantModel) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (fullText.isBlank()) {
            throw IllegalStateException("AI Assistant returned an empty response.")
        }
    }

    // --- 2. AI Video Production Blueprint (Structured JSON) ---
    private val videoSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Short reel title"),
            "promptAnalysis" to Schema.string("Target audience, hook angle, pacing analysis"),
            "hindiScript" to Schema.string("Complete Hindi voiceover script with timing markers"),
            "scenesSummary" to Schema.string("Numbered 9:16 visual scene breakdown with camera & lighting cues"),
            "audioCue" to Schema.string("Background music tempo, genre, and SFX placement"),
            "qualityChecklist" to Schema.string("Technical & content quality gate checks for 9:16 Reel")
        )
    )

    private fun videoConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = videoSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryVideoModel by lazy {
        Firebase.ai.generativeModel(modelName = PRIMARY_MODEL, generationConfig = videoConfig(ThinkingLevel.LOW))
    }

    private val fallbackVideoModel by lazy {
        Firebase.ai.generativeModel(modelName = FALLBACK_MODEL, generationConfig = videoConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun generateVideoBlueprint(
        prompt: String,
        durationSec: Long,
        resolution: String
    ): VideoBlueprint {
        val instruction = """
            Analyze this Instagram Reel prompt for a 9:16 vertical video ($durationSec seconds, target $resolution).
            Prompt: "$prompt"
            Create a production-ready Hindi voiceover script, detailed scene-by-scene 9:16 visual breakdown, music/SFX cues, and a pre-render quality checklist.
        """.trimIndent()

        val jsonText = runWithFallback(primaryVideoModel, fallbackVideoModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("Video blueprint generation returned empty output.")
        val json = JSONObject(jsonText)
        return VideoBlueprint(
            title = json.optString("title", "Reel Production"),
            promptAnalysis = json.optString("promptAnalysis", ""),
            hindiScript = json.optString("hindiScript", ""),
            scenesSummary = json.optString("scenesSummary", ""),
            audioCue = json.optString("audioCue", ""),
            qualityChecklist = json.optString("qualityChecklist", "")
        )
    }

    // --- 2b. Optional Storyboard Keyframe Image (gemini-nano-banana-2.1) ---
    private val storyboardImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    suspend fun generateStoryboardFrame(scenePrompt: String): Bitmap {
        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            storyboardImageModel.generateContent(
                "Vertical 9:16 cinematic Instagram Reel keyframe still, crisp modern lighting, no text overlay: $scenePrompt"
            )
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        return imagePart?.image
            ?: throw IllegalStateException("Image model did not return a storyboard frame.")
    }

    // --- 3. Instagram Team (Structured JSON) ---
    private val instagramSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Reel/Post concept title"),
            "hooks" to Schema.array(Schema.string(), "3 high-retention opening hooks in Hindi/Hinglish"),
            "script" to Schema.string("Concise 9:16 Reel spoken script"),
            "caption" to Schema.string("Engaging Instagram caption with CTA"),
            "hashtags" to Schema.string("10-15 targeted niche hashtags")
        )
    )

    private fun instagramConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = instagramSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryInstagramModel by lazy {
        Firebase.ai.generativeModel(modelName = PRIMARY_MODEL, generationConfig = instagramConfig(ThinkingLevel.LOW))
    }

    private val fallbackInstagramModel by lazy {
        Firebase.ai.generativeModel(modelName = FALLBACK_MODEL, generationConfig = instagramConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun generateInstagramPackage(topic: String, niche: String): InstagramDraft {
        val prompt = """
            You are the AITrendPilot Instagram Growth Team.
            Topic: "$topic"
            Niche/Audience: "$niche"
            Generate 3 scroll-stopping hooks (Hindi/Hinglish), a crisp Reel script, an Instagram caption with strong CTA, and targeted hashtags.
        """.trimIndent()

        val jsonText = runWithFallback(primaryInstagramModel, fallbackInstagramModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("Instagram package generation returned empty output.")
        val json = JSONObject(jsonText)
        val hooksArray = json.optJSONArray("hooks")
        val hooks = buildList {
            if (hooksArray != null) {
                for (i in 0 until hooksArray.length()) {
                    add(hooksArray.optString(i))
                }
            }
        }
        return InstagramDraft(
            title = json.optString("title", topic),
            hooks = hooks,
            script = json.optString("script", ""),
            caption = json.optString("caption", ""),
            hashtags = json.optString("hashtags", "")
        )
    }

    // --- 4. Research Team (Structured JSON) ---
    private val researchSchema = Schema.obj(
        properties = mapOf(
            "executiveSummary" to Schema.string("Clear summary of problem & answer"),
            "findings" to Schema.string("Detailed multi-point analysis with evidence notes"),
            "actionPlan" to Schema.string("Step-by-step execution recommendations"),
            "citations" to Schema.string("Authoritative source domains, standards, and verification queries")
        )
    )

    private fun researchConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = researchSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryResearchModel by lazy {
        Firebase.ai.generativeModel(modelName = PRIMARY_MODEL, generationConfig = researchConfig(ThinkingLevel.LOW))
    }

    private val fallbackResearchModel by lazy {
        Firebase.ai.generativeModel(modelName = FALLBACK_MODEL, generationConfig = researchConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun generateResearchReport(topic: String): ResearchDraft {
        val prompt = """
            You are the AITrendPilot Research Team.
            Research Topic / Problem: "$topic"
            Produce an executive summary, structured findings, an actionable plan, and authoritative reference citations/verification sources.
            Be honest about facts and never fabricate statistics.
        """.trimIndent()

        val jsonText = runWithFallback(primaryResearchModel, fallbackResearchModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("Research report generation returned empty output.")
        val json = JSONObject(jsonText)
        return ResearchDraft(
            executiveSummary = json.optString("executiveSummary", ""),
            findings = json.optString("findings", ""),
            actionPlan = json.optString("actionPlan", ""),
            citations = json.optString("citations", "")
        )
    }

    // --- 5. Finance Team Advisor (Analyzes ONLY real user-recorded transactions) ---
    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    suspend fun analyzeRealFinanceLedger(
        accountFilter: String,
        transactions: List<FinanceTransaction>
    ): String {
        if (transactions.isEmpty()) {
            return "No recorded transactions found in $accountFilter ledger. Add approved entries first so the Finance Team can analyze real cashflow."
        }
        val summaryLines = transactions.take(40).joinToString("\n") {
            "- ${it.entryDate} | ${it.accountType} | ${it.txType} | ${it.category} | INR ${it.amount} | ${it.note}"
        }
        val prompt = """
            Analyze ONLY these verified user-approved financial ledger entries ($accountFilter):
            $summaryLines
            Provide: 1) Cashflow & Profit/Loss observation, 2) Top expense category alert, 3) 2 practical saving/tax-readiness suggestions in Hindi/English mix.
            Do NOT invent numbers outside the list above.
        """.trimIndent()

        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }
    }

    // --- 6. Automation Team Task Parser ---
    private val automationSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Short actionable reminder title"),
            "description" to Schema.string("Details of the scheduled task"),
            "delayMinutes" to Schema.integer("Minutes from now to trigger (minimum 1, maximum 10080)"),
            "repeatDaily" to Schema.boolean("Whether task repeats daily")
        )
    )

    private fun automationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = automationSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryAutomationModel by lazy {
        Firebase.ai.generativeModel(modelName = PRIMARY_MODEL, generationConfig = automationConfig(ThinkingLevel.LOW))
    }

    private val fallbackAutomationModel by lazy {
        Firebase.ai.generativeModel(modelName = FALLBACK_MODEL, generationConfig = automationConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun parseAutomationCommand(command: String): AutomationPlanDraft {
        val prompt = """
            Convert this user scheduling request into a structured Android reminder task:
            "$command"
        """.trimIndent()
        val jsonText = runWithFallback(primaryAutomationModel, fallbackAutomationModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }
        val json = JSONObject(jsonText)
        return AutomationPlanDraft(
            title = json.optString("title", "Scheduled Task").take(200),
            description = json.optString("description", command).take(1000),
            delayMinutes = json.optLong("delayMinutes", 15L).coerceIn(1L, 10_080L),
            repeatDaily = json.optBoolean("repeatDaily", false)
        )
    }
}
