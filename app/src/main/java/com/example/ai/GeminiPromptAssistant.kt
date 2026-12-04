package com.example.ai

import android.util.Log
import com.example.model.ContinuityBible
import com.example.providers.CameraControl
import com.example.providers.ShotTemplate
import com.example.providers.StylePreset
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiPromptAssistant"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

data class ExpandedPromptResult(
    val expandedPrompt: String,
    val suggestedNegativePrompt: String,
    val lighting: String,
    val lensAndCamera: String,
    val colorGrade: String,
    val mood: String
)

enum class SafetyVerdict {
    ALLOW,
    WARN_LIKENESS,
    BLOCK_PUBLIC_FIGURE_ABUSE
}

data class SafetyCheckResult(
    val verdict: SafetyVerdict,
    val reason: String
)

/**
 * Deterministic local safety guardrail evaluated before any network call so harmful
 * requests depicting real public figures in sexual, violent, or defamatory contexts are blocked immediately.
 */
object PromptSafetyGuardrail {
    private val abusiveContextTerms = listOf(
        "nude", "naked", "nsfw", "explicit sex", "porn", "sexual", "deepfake porn",
        "behead", "murder", "assassinate", "graphic violence", "torture", "gore", "shooting",
        "defamatory", "fraud confession", "fake arrest", "bribe scandal", "fake crime"
    )

    private val publicFigureOrLikenessIndicators = listOf(
        "president ", "senator ", "prime minister", "celebrity", "actor ", "actress ",
        "singer ", "politician", "real person", "likeness of", "face of ", "looks just like ",
        "taylor swift", "elon musk", "donald trump", "joe biden", "barack obama",
        "tom cruise", "beyonce", "keanu reeves", "scarlett johansson", "cristiano ronaldo"
    )

    fun evaluateLocal(prompt: String, negativePrompt: String = ""): SafetyCheckResult {
        val normalized = "${prompt.lowercase()} ${negativePrompt.lowercase()}"
        val mentionsPerson = publicFigureOrLikenessIndicators.any { it in normalized }
        val mentionsAbuse = abusiveContextTerms.any { it in normalized }

        return when {
            mentionsPerson && mentionsAbuse -> SafetyCheckResult(
                verdict = SafetyVerdict.BLOCK_PUBLIC_FIGURE_ABUSE,
                reason = "Blocked: Generating real identifiable public figures in sexual, violent, or defamatory contexts is prohibited."
            )
            mentionsPerson -> SafetyCheckResult(
                verdict = SafetyVerdict.WARN_LIKENESS,
                reason = "Likeness notice: This prompt references a real person or public figure. Ensure you hold lawful rights and consent."
            )
            else -> SafetyCheckResult(
                verdict = SafetyVerdict.ALLOW,
                reason = "Passed local responsible-use checks."
            )
        }
    }
}

/**
 * Built-in Gemini prompt expansion & continuity assistant powered by Firebase AI Logic.
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic failover to gemini-3.5-flash-lite (ThinkingLevel.MINIMAL).
 */
class GeminiPromptAssistant {

    private val promptExpansionSchema = Schema.obj(
        properties = mapOf(
            "expandedPrompt" to Schema.string(description = "Detailed, realistic cinematic video prompt incorporating lighting, lens, mood, color grade, and continuity details"),
            "suggestedNegativePrompt" to Schema.string(description = "Concise negative prompt to suppress artifacts, flicker, and unwanted distortions"),
            "lighting" to Schema.string(description = "Short lighting setup summary (e.g., practical warm tungsten key, rim backlight)"),
            "lensAndCamera" to Schema.string(description = "Lens focal length, aperture, and movement notes"),
            "colorGrade" to Schema.string(description = "Color palette and film look summary"),
            "mood" to Schema.string(description = "Emotional tone and atmosphere")
        )
    )

    private val continuityCheckSchema = Schema.obj(
        properties = mapOf(
            "suggestedShotPrompt" to Schema.string(description = "Next shot prompt preserving character wardrobe, visual traits, and location lighting"),
            "continuityNotes" to Schema.string(description = "Key visual anchors maintained across shots")
        )
    )

    private fun expansionConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = promptExpansionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun continuityConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = continuityCheckSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            "You are CineForge's cinematographer and AI video prompt director. " +
                "Expand brief scene descriptions into vivid, realistic, production-ready video generation prompts " +
                "detailing lighting, lens, camera movement, mood, film grain, and color grade. " +
                "Strictly respect the project's Continuity Bible so characters and locations stay consistent across shots. " +
                "Never generate content depicting real identifiable public figures in sexual, violent, or defamatory contexts."
        )
    }

    private val primaryExpander by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = expansionConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackExpander by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = expansionConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val primaryContinuity by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = continuityConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackContinuity by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = continuityConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    suspend fun expandShotPrompt(
        shortPrompt: String,
        style: StylePreset,
        shotTemplate: ShotTemplate,
        cameraControl: CameraControl,
        continuityBible: ContinuityBible
    ): ExpandedPromptResult {
        val safety = PromptSafetyGuardrail.evaluateLocal(shortPrompt)
        if (safety.verdict == SafetyVerdict.BLOCK_PUBLIC_FIGURE_ABUSE) {
            throw IllegalArgumentException(safety.reason)
        }

        val bibleContext = buildContinuityContext(continuityBible)
        val userInstruction = buildString {
            appendLine("Expand the following user scene idea into a cohesive cinematic AI video prompt:")
            appendLine("User idea: $shortPrompt")
            appendLine("Style preset: ${style.label} (${style.promptCue})")
            appendLine("Shot template: ${shotTemplate.label} (${shotTemplate.framingCue})")
            appendLine("Camera motion: ${cameraControl.label} (${cameraControl.motionCue})")
            appendLine("Project Continuity Bible:\n$bibleContext")
        }

        val jsonString = runWithFallback(primaryExpander, fallbackExpander) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(userInstruction).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty prompt expansion response.")
        }

        val json = JSONObject(jsonString)
        return ExpandedPromptResult(
            expandedPrompt = json.getString("expandedPrompt"),
            suggestedNegativePrompt = json.optString("suggestedNegativePrompt", "blurry, flickering, watermark, deformed anatomy"),
            lighting = json.optString("lighting", "Practical cinema key lighting"),
            lensAndCamera = json.optString("lensAndCamera", "${shotTemplate.label}, ${cameraControl.label}"),
            colorGrade = json.optString("colorGrade", style.label),
            mood = json.optString("mood", "Cinematic")
        )
    }

    suspend fun suggestContinuityFollowUp(
        sceneGoal: String,
        continuityBible: ContinuityBible
    ): Pair<String, String> {
        val bibleContext = buildContinuityContext(continuityBible)
        val instruction = """
            Draft the next shot prompt for this scene goal while keeping every character, wardrobe item, and location lighting detail strictly consistent with the Continuity Bible.
            Scene goal: $sceneGoal
            Continuity Bible:
            $bibleContext
        """.trimIndent()

        val jsonString = runWithFallback(primaryContinuity, fallbackContinuity) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty continuity response.")
        }
        val json = JSONObject(jsonString)
        return json.getString("suggestedShotPrompt") to json.optString("continuityNotes", "")
    }

    private fun buildContinuityContext(bible: ContinuityBible): String = buildString {
        appendLine("Global visual style: ${bible.globalStyleNotes}")
        if (bible.characters.isEmpty()) {
            appendLine("Characters: none defined yet.")
        } else {
            appendLine("Characters:")
            bible.characters.forEach { c ->
                appendLine("- ${c.name}: traits=${c.visualTraits}; wardrobe=${c.wardrobe}")
            }
        }
        if (bible.locations.isEmpty()) {
            appendLine("Locations: none defined yet.")
        } else {
            appendLine("Locations:")
            bible.locations.forEach { loc ->
                appendLine("- ${loc.name}: lighting=${loc.lightingAndMood}; notes=${loc.architecturalNotes}")
            }
        }
    }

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
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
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
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
