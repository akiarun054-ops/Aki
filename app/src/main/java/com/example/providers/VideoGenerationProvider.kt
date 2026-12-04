package com.example.providers

import com.example.model.AspectRatio
import com.example.model.ResolutionPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

enum class GenerationMode(val label: String) {
    TEXT_TO_VIDEO("Text to Video"),
    IMAGE_TO_VIDEO("Image to Video"),
    VIDEO_TO_VIDEO("Video to Video")
}

enum class StylePreset(val label: String, val promptCue: String) {
    CINEMATIC("Cinematic 35mm", "shot on ARRI Alexa Mini LF, 35mm anamorphic lens, subtle film grain, dramatic tungsten lighting"),
    DOCUMENTARY("Documentary", "handheld cinema verite, natural ambient lighting, crisp shallow depth of field, authentic texture"),
    ANIME("Anime Film", "hand-crafted theatrical anime cinematography, expressive rim lighting, detailed painted backgrounds"),
    PRODUCT_AD("Product Ad", "high-speed studio macro cinematography, crisp specular reflections, velvet obsidian backdrop"),
    MUSIC_VIDEO("Music Video", "stylized neon-amber color grade, kinetic camera energy, atmospheric haze and lens flare"),
    NOIR_THRILLER("Noir Thriller", "high-contrast chiaroscuro lighting, rain-slicked reflections, moody shadows")
}

enum class ShotTemplate(val label: String, val framingCue: String) {
    ESTABLISHING("Establishing Shot", "wide sweeping establishing shot revealing scale, architecture, and atmosphere"),
    CLOSE_UP("Close-Up", "intimate 85mm close-up capturing subtle emotion, eye light, and fine surface detail"),
    OVER_SHOULDER("Over-the-Shoulder", "composed over-the-shoulder perspective with foreground depth framing the subject"),
    TRACKING("Tracking Shot", "smooth stabilized lateral tracking shot moving in sync with the subject"),
    LOW_ANGLE("Hero Low-Angle", "dramatic low-angle upward perspective accentuating stature and skyline")
}

enum class CameraControl(val label: String, val motionCue: String) {
    STATIC_LOCKED("Locked Tripod", "steady tripod composition with zero camera shake"),
    PAN("Smooth Pan", "controlled horizontal pan revealing the scene"),
    TILT("Vertical Tilt", "deliberate vertical tilt rising along the subject"),
    DOLLY_IN("Dolly Push-In", "cinematic motorized dolly pushing smoothly toward the subject"),
    ZOOM("Optical Zoom", "subtle optical focal length zoom"),
    ORBIT("360° Orbit", "fluid arc orbit circling smoothly around the centerpiece")
}

data class VideoGenerationRequest(
    val providerId: String,
    val mode: GenerationMode = GenerationMode.TEXT_TO_VIDEO,
    val prompt: String,
    val negativePrompt: String = "",
    val stylePreset: StylePreset = StylePreset.CINEMATIC,
    val shotTemplate: ShotTemplate = ShotTemplate.ESTABLISHING,
    val cameraControl: CameraControl = CameraControl.DOLLY_IN,
    val resolution: ResolutionPreset = ResolutionPreset.FHD_1080P,
    val aspectRatio: AspectRatio = AspectRatio.RATIO_16_9,
    val durationSec: Int = 5,
    val fps: Int = 24,
    val seed: Long? = null,
    val referenceMediaUri: String? = null,
    val motionStrength: Float = 0.65f,
    val motionDirection: String = "Forward"
) {
    fun promptSha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(prompt.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

data class ProviderCapabilities(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val isLocal: Boolean,
    val requiresApiKey: Boolean,
    val supportedModes: Set<GenerationMode>,
    val supportedResolutions: Set<ResolutionPreset>,
    val supportedAspectRatios: Set<AspectRatio>,
    val supportedFps: List<Int>,
    val supportsSeed: Boolean,
    val defaultModelName: String,
    val pricingSummary: String
)

data class CostEstimate(
    val estimatedUsd: Double,
    val breakdown: String,
    val isLocalFree: Boolean = false
)

enum class RemoteJobState {
    QUEUED,
    PROCESSING,
    SUCCEEDED,
    FAILED,
    CANCELLED
}

data class ProviderJobStatus(
    val remoteJobId: String,
    val state: RemoteJobState,
    val progress: Float,
    val outputVideoUrl: String? = null,
    val message: String? = null
)

data class LocalModelRecommendation(
    val modelName: String,
    val minVramGb: Int,
    val recommendedResolution: String,
    val notes: String
)

data class LocalServerHardwareReport(
    val reachable: Boolean,
    val endpointUrl: String,
    val gpuName: String,
    val vramGb: Int,
    val recommendations: List<LocalModelRecommendation>,
    val statusMessage: String
)

/**
 * Pluggable Video Generation Provider Service Interface (SPI).
 * Cloud providers authenticate exclusively with the user's encrypted BYO key; local runners use the user's endpoint.
 */
interface VideoGenerationProvider {
    val capabilities: ProviderCapabilities
    fun estimateCost(request: VideoGenerationRequest): CostEstimate
    suspend fun submitJob(request: VideoGenerationRequest, apiKey: String?, endpointOverride: String? = null): ProviderJobStatus
    suspend fun pollStatus(remoteJobId: String, apiKey: String?, endpointOverride: String? = null): ProviderJobStatus
    suspend fun cancelJob(remoteJobId: String, apiKey: String?, endpointOverride: String? = null): Boolean
}

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

private fun createSafeHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(45, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.SECONDS)
    // Intentionally NO HTTP header logging interceptor so user API keys are never logged.
    .build()

// --- 1. Google Veo Provider (BYO API Key) ---

class GoogleVeoProvider(
    private val client: OkHttpClient = createSafeHttpClient()
) : VideoGenerationProvider {
    override val capabilities = ProviderCapabilities(
        id = "google_veo",
        displayName = "Google Veo API",
        subtitle = "Photorealistic cinema & native 24 fps physics (BYO Key)",
        isLocal = false,
        requiresApiKey = true,
        supportedModes = setOf(GenerationMode.TEXT_TO_VIDEO, GenerationMode.IMAGE_TO_VIDEO),
        supportedResolutions = setOf(ResolutionPreset.HD_720P, ResolutionPreset.FHD_1080P),
        supportedAspectRatios = setOf(AspectRatio.RATIO_16_9, AspectRatio.RATIO_9_16),
        supportedFps = listOf(24),
        supportsSeed = true,
        defaultModelName = "veo-2.0-generate-001",
        pricingSummary = "~$0.35 / sec billed directly to your Google AI account"
    )

    override fun estimateCost(request: VideoGenerationRequest): CostEstimate {
        val perSec = if (request.resolution == ResolutionPreset.FHD_1080P) 0.40 else 0.35
        val total = ((request.durationSec * perSec) * 100.0).roundToInt() / 100.0
        return CostEstimate(
            estimatedUsd = total,
            breakdown = "${request.durationSec}s × $${"%.2f".format(perSec)}/s (${request.resolution.label}, Veo API)"
        )
    }

    override suspend fun submitJob(
        request: VideoGenerationRequest,
        apiKey: String?,
        endpointOverride: String?
    ): ProviderJobStatus = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        require(key.isNotEmpty()) { "Google Veo API key is required. Add your key in Settings > Provider Vault." }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/${capabilities.defaultModelName}:predictLongRunning"
        val bodyJson = JSONObject().apply {
            put("instances", JSONArray().put(JSONObject().apply {
                put("prompt", "${request.prompt}. ${request.cameraControl.motionCue}.")
            }))
            put("parameters", JSONObject().apply {
                put("aspectRatio", request.aspectRatio.label)
                put("durationSeconds", request.durationSec.coerceIn(5, 8))
                if (request.negativePrompt.isNotBlank()) put("negativePrompt", request.negativePrompt)
                request.seed?.let { put("seed", it) }
            })
        }

        val httpReq = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", key)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Google Veo HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsed = JSONObject(raw)
            val opName = parsed.optString("name", "veo-op-${System.currentTimeMillis()}")
            ProviderJobStatus(
                remoteJobId = opName,
                state = RemoteJobState.PROCESSING,
                progress = 0.15f,
                message = "Submitted to Google Veo ($opName)"
            )
        }
    }

    override suspend fun pollStatus(
        remoteJobId: String,
        apiKey: String?,
        endpointOverride: String?
    ): ProviderJobStatus = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        require(key.isNotEmpty()) { "Missing Google Veo API key." }
        val url = "https://generativelanguage.googleapis.com/v1beta/$remoteJobId"
        val httpReq = Request.Builder().url(url).addHeader("x-goog-api-key", key).get().build()
        client.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Veo status HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsed = JSONObject(raw)
            val done = parsed.optBoolean("done", false)
            if (done) {
                val videoUri = parsed.optJSONObject("response")
                    ?.optJSONObject("generateVideoResponse")
                    ?.optJSONArray("generatedSamples")
                    ?.optJSONObject(0)
                    ?.optJSONObject("video")
                    ?.optString("uri")
                ProviderJobStatus(remoteJobId, RemoteJobState.SUCCEEDED, 1f, outputVideoUrl = videoUri, message = "Completed")
            } else {
                ProviderJobStatus(remoteJobId, RemoteJobState.PROCESSING, 0.55f, message = "Rendering on Google Veo…")
            }
        }
    }

    override suspend fun cancelJob(remoteJobId: String, apiKey: String?, endpointOverride: String?): Boolean = true
}

// --- 2. OpenAI Sora Provider (BYO API Key) ---

class OpenAiSoraProvider(
    private val client: OkHttpClient = createSafeHttpClient()
) : VideoGenerationProvider {
    override val capabilities = ProviderCapabilities(
        id = "openai_sora",
        displayName = "OpenAI Sora API",
        subtitle = "High-coherence cinematic generation & remix (BYO Key)",
        isLocal = false,
        requiresApiKey = true,
        supportedModes = setOf(GenerationMode.TEXT_TO_VIDEO, GenerationMode.IMAGE_TO_VIDEO, GenerationMode.VIDEO_TO_VIDEO),
        supportedResolutions = setOf(ResolutionPreset.HD_720P, ResolutionPreset.FHD_1080P),
        supportedAspectRatios = setOf(AspectRatio.RATIO_16_9, AspectRatio.RATIO_9_16, AspectRatio.RATIO_1_1),
        supportedFps = listOf(24, 30),
        supportsSeed = true,
        defaultModelName = "sora-2",
        pricingSummary = "~$0.10–$0.30 / sec billed directly to your OpenAI account"
    )

    override fun estimateCost(request: VideoGenerationRequest): CostEstimate {
        val perSec = if (request.resolution == ResolutionPreset.FHD_1080P) 0.25 else 0.12
        val total = ((request.durationSec * perSec) * 100.0).roundToInt() / 100.0
        return CostEstimate(
            estimatedUsd = total,
            breakdown = "${request.durationSec}s × $${"%.2f".format(perSec)}/s (${request.resolution.label}, Sora API)"
        )
    }

    override suspend fun submitJob(
        request: VideoGenerationRequest,
        apiKey: String?,
        endpointOverride: String?
    ): ProviderJobStatus = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        require(key.isNotEmpty()) { "OpenAI API key is required. Add your key in Settings > Provider Vault." }

        val (w, h) = request.resolution.dimensionsFor(request.aspectRatio)
        val bodyJson = JSONObject().apply {
            put("model", capabilities.defaultModelName)
            put("prompt", "${request.prompt}. ${request.stylePreset.promptCue}.")
            put("size", "${w}x${h}")
            put("seconds", request.durationSec.coerceIn(4, 20))
        }

        val httpReq = Request.Builder()
            .url("https://api.openai.com/v1/videos")
            .addHeader("Authorization", "Bearer $key")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("OpenAI Sora HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsed = JSONObject(raw)
            val id = parsed.optString("id", "sora-${System.currentTimeMillis()}")
            ProviderJobStatus(id, RemoteJobState.QUEUED, 0.12f, message = "Queued on OpenAI Sora ($id)")
        }
    }

    override suspend fun pollStatus(
        remoteJobId: String,
        apiKey: String?,
        endpointOverride: String?
    ): ProviderJobStatus = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        require(key.isNotEmpty()) { "Missing OpenAI API key." }
        val httpReq = Request.Builder()
            .url("https://api.openai.com/v1/videos/$remoteJobId")
            .addHeader("Authorization", "Bearer $key")
            .get()
            .build()
        client.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Sora status HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsed = JSONObject(raw)
            val status = parsed.optString("status", "in_progress")
            val progress = (parsed.optDouble("progress", 50.0) / 100.0).toFloat().coerceIn(0f, 1f)
            when (status) {
                "completed" -> ProviderJobStatus(remoteJobId, RemoteJobState.SUCCEEDED, 1f, outputVideoUrl = parsed.optString("url"))
                "failed" -> ProviderJobStatus(remoteJobId, RemoteJobState.FAILED, progress, message = parsed.optString("error"))
                else -> ProviderJobStatus(remoteJobId, RemoteJobState.PROCESSING, progress, message = "Rendering ($status)")
            }
        }
    }

    override suspend fun cancelJob(remoteJobId: String, apiKey: String?, endpointOverride: String?): Boolean = true
}

// --- 3. Luma Dream Machine Provider (BYO API Key) ---

class LumaDreamMachineProvider(
    private val client: OkHttpClient = createSafeHttpClient()
) : VideoGenerationProvider {
    override val capabilities = ProviderCapabilities(
        id = "luma_dream_machine",
        displayName = "Luma Dream Machine",
        subtitle = "Ray-2 camera keyframes, T2V & I2V (BYO Key)",
        isLocal = false,
        requiresApiKey = true,
        supportedModes = setOf(GenerationMode.TEXT_TO_VIDEO, GenerationMode.IMAGE_TO_VIDEO, GenerationMode.VIDEO_TO_VIDEO),
        supportedResolutions = setOf(ResolutionPreset.HD_720P, ResolutionPreset.FHD_1080P, ResolutionPreset.UHD_4K),
        supportedAspectRatios = setOf(AspectRatio.RATIO_16_9, AspectRatio.RATIO_9_16, AspectRatio.RATIO_1_1, AspectRatio.RATIO_4_5),
        supportedFps = listOf(24, 30),
        supportsSeed = false,
        defaultModelName = "ray-2",
        pricingSummary = "~$0.20 / 5s clip billed directly to your Luma Labs account"
    )

    override fun estimateCost(request: VideoGenerationRequest): CostEstimate {
        val multiplier = when (request.resolution) {
            ResolutionPreset.HD_720P -> 1.0
            ResolutionPreset.FHD_1080P -> 1.4
            ResolutionPreset.UHD_4K -> 2.6
        }
        val total = ((request.durationSec * 0.04 * multiplier) * 100.0).roundToInt() / 100.0
        return CostEstimate(
            estimatedUsd = total,
            breakdown = "${request.durationSec}s Ray-2 (${request.resolution.label}, Luma API)"
        )
    }

    override suspend fun submitJob(
        request: VideoGenerationRequest,
        apiKey: String?,
        endpointOverride: String?
    ): ProviderJobStatus = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        require(key.isNotEmpty()) { "Luma Dream Machine API key is required. Add your key in Settings > Provider Vault." }

        val bodyJson = JSONObject().apply {
            put("model", capabilities.defaultModelName)
            put("prompt", "${request.prompt}, ${request.cameraControl.motionCue}")
            put("aspect_ratio", request.aspectRatio.label)
            put("resolution", request.resolution.label.lowercase())
            put("duration", "${request.durationSec.coerceIn(5, 9)}s")
        }

        val httpReq = Request.Builder()
            .url("https://api.lumalabs.ai/dream-machine/v1/generations")
            .addHeader("Authorization", "Bearer $key")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Luma HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsed = JSONObject(raw)
            val id = parsed.optString("id", "luma-${System.currentTimeMillis()}")
            ProviderJobStatus(id, RemoteJobState.QUEUED, 0.15f, message = "Submitted to Luma Ray-2 ($id)")
        }
    }

    override suspend fun pollStatus(
        remoteJobId: String,
        apiKey: String?,
        endpointOverride: String?
    ): ProviderJobStatus = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        require(key.isNotEmpty()) { "Missing Luma API key." }
        val httpReq = Request.Builder()
            .url("https://api.lumalabs.ai/dream-machine/v1/generations/$remoteJobId")
            .addHeader("Authorization", "Bearer $key")
            .get()
            .build()
        client.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Luma status HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsed = JSONObject(raw)
            when (parsed.optString("state")) {
                "completed" -> ProviderJobStatus(
                    remoteJobId,
                    RemoteJobState.SUCCEEDED,
                    1f,
                    outputVideoUrl = parsed.optJSONObject("assets")?.optString("video")
                )
                "failed" -> ProviderJobStatus(remoteJobId, RemoteJobState.FAILED, 0f, message = parsed.optString("failure_reason"))
                else -> ProviderJobStatus(remoteJobId, RemoteJobState.PROCESSING, 0.5f, message = "Dreaming on Luma…")
            }
        }
    }

    override suspend fun cancelJob(remoteJobId: String, apiKey: String?, endpointOverride: String?): Boolean = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        if (key.isEmpty()) return@withContext false
        val httpReq = Request.Builder()
            .url("https://api.lumalabs.ai/dream-machine/v1/generations/$remoteJobId")
            .addHeader("Authorization", "Bearer $key")
            .delete()
            .build()
        runCatching { client.newCall(httpReq).execute().use { it.isSuccessful } }.getOrDefault(false)
    }
}

// --- 4. Fal.ai / Replicate Multi-Model Provider (BYO API Key) ---

class FalMultiModelProvider(
    private val client: OkHttpClient = createSafeHttpClient()
) : VideoGenerationProvider {
    override val capabilities = ProviderCapabilities(
        id = "fal_multi_model",
        displayName = "Fal.ai / Replicate Hub",
        subtitle = "Kling, Wan 2.1, Hunyuan & Minimax serverless (BYO Key)",
        isLocal = false,
        requiresApiKey = true,
        supportedModes = setOf(GenerationMode.TEXT_TO_VIDEO, GenerationMode.IMAGE_TO_VIDEO, GenerationMode.VIDEO_TO_VIDEO),
        supportedResolutions = setOf(ResolutionPreset.HD_720P, ResolutionPreset.FHD_1080P),
        supportedAspectRatios = setOf(AspectRatio.RATIO_16_9, AspectRatio.RATIO_9_16, AspectRatio.RATIO_1_1),
        supportedFps = listOf(24, 30, 60),
        supportsSeed = true,
        defaultModelName = "fal-ai/kling-video/v1.6/pro/text-to-video",
        pricingSummary = "~$0.07–$0.14 / sec billed directly to your Fal.ai account"
    )

    override fun estimateCost(request: VideoGenerationRequest): CostEstimate {
        val perSec = if (request.resolution == ResolutionPreset.FHD_1080P) 0.10 else 0.07
        val total = ((request.durationSec * perSec) * 100.0).roundToInt() / 100.0
        return CostEstimate(
            estimatedUsd = total,
            breakdown = "${request.durationSec}s × $${"%.2f".format(perSec)}/s (Fal.ai Queue)"
        )
    }

    override suspend fun submitJob(
        request: VideoGenerationRequest,
        apiKey: String?,
        endpointOverride: String?
    ): ProviderJobStatus = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        require(key.isNotEmpty()) { "Fal.ai API key is required. Add your key in Settings > Provider Vault." }

        val modelPath = if (request.mode == GenerationMode.IMAGE_TO_VIDEO) {
            "fal-ai/kling-video/v1.6/pro/image-to-video"
        } else {
            capabilities.defaultModelName
        }

        val bodyJson = JSONObject().apply {
            put("prompt", "${request.prompt}. ${request.cameraControl.motionCue}.")
            if (request.negativePrompt.isNotBlank()) put("negative_prompt", request.negativePrompt)
            put("aspect_ratio", request.aspectRatio.label)
            put("duration", request.durationSec.coerceIn(5, 10).toString())
            request.seed?.let { put("seed", it) }
        }

        val httpReq = Request.Builder()
            .url("https://queue.fal.run/$modelPath")
            .addHeader("Authorization", "Key $key")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Fal.ai HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsed = JSONObject(raw)
            val requestId = parsed.optString("request_id", "fal-${System.currentTimeMillis()}")
            ProviderJobStatus(requestId, RemoteJobState.QUEUED, 0.15f, message = "Queued on Fal.ai ($requestId)")
        }
    }

    override suspend fun pollStatus(
        remoteJobId: String,
        apiKey: String?,
        endpointOverride: String?
    ): ProviderJobStatus = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        require(key.isNotEmpty()) { "Missing Fal.ai API key." }
        val httpReq = Request.Builder()
            .url("https://queue.fal.run/${capabilities.defaultModelName}/requests/$remoteJobId/status")
            .addHeader("Authorization", "Key $key")
            .get()
            .build()
        client.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Fal.ai status HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsed = JSONObject(raw)
            when (parsed.optString("status")) {
                "COMPLETED" -> ProviderJobStatus(remoteJobId, RemoteJobState.SUCCEEDED, 1f, outputVideoUrl = parsed.optString("response_url"))
                "FAILED" -> ProviderJobStatus(remoteJobId, RemoteJobState.FAILED, 0f, message = "Fal.ai job failed")
                else -> ProviderJobStatus(remoteJobId, RemoteJobState.PROCESSING, 0.55f, message = "Running on Fal.ai…")
            }
        }
    }

    override suspend fun cancelJob(remoteJobId: String, apiKey: String?, endpointOverride: String?): Boolean = true
}

// --- 5. Local Open-Source Inference Server Provider (ComfyUI / Diffusers Worker) ---

class LocalInferenceServerProvider(
    private val client: OkHttpClient = createSafeHttpClient()
) : VideoGenerationProvider {
    override val capabilities = ProviderCapabilities(
        id = "local_server",
        displayName = "Local Open-Source Server",
        subtitle = "ComfyUI / Diffusers HTTP worker • Zero API fees",
        isLocal = true,
        requiresApiKey = false,
        supportedModes = setOf(GenerationMode.TEXT_TO_VIDEO, GenerationMode.IMAGE_TO_VIDEO, GenerationMode.VIDEO_TO_VIDEO),
        supportedResolutions = setOf(ResolutionPreset.HD_720P, ResolutionPreset.FHD_1080P, ResolutionPreset.UHD_4K),
        supportedAspectRatios = setOf(AspectRatio.RATIO_16_9, AspectRatio.RATIO_9_16, AspectRatio.RATIO_1_1, AspectRatio.RATIO_4_5),
        supportedFps = listOf(24, 30, 60),
        supportsSeed = true,
        defaultModelName = "wan2.1-t2v-1.3b-fp8",
        pricingSummary = "$0.00 • Runs entirely on your own GPU hardware"
    )

    override fun estimateCost(request: VideoGenerationRequest): CostEstimate = CostEstimate(
        estimatedUsd = 0.0,
        breakdown = "$0.00 — Local GPU hardware (no provider fee)",
        isLocalFree = true
    )

    suspend fun probeHardware(endpointUrl: String, bearerToken: String? = null): LocalServerHardwareReport =
        withContext(Dispatchers.IO) {
            val base = endpointUrl.trim().trimEnd('/')
            if (base.isBlank()) {
                return@withContext LocalServerHardwareReport(
                    reachable = false,
                    endpointUrl = base,
                    gpuName = "Unconfigured",
                    vramGb = 0,
                    recommendations = recommendModelsForVram(8),
                    statusMessage = "Enter your local worker URL (e.g., http://10.0.2.2:8188)."
                )
            }
            val reqBuilder = Request.Builder().url("$base/system_stats").get()
            if (!bearerToken.isNullOrBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${bearerToken.trim()}")
            }
            runCatching {
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        LocalServerHardwareReport(
                            reachable = false,
                            endpointUrl = base,
                            gpuName = "Endpoint returned HTTP ${resp.code}",
                            vramGb = 0,
                            recommendations = recommendModelsForVram(12),
                            statusMessage = "Server responded with HTTP ${resp.code}. Verify your ComfyUI/Diffusers worker."
                        )
                    } else {
                        val json = JSONObject(resp.body?.string().orEmpty().ifBlank { "{}" })
                        val devices = json.optJSONArray("devices")
                        val firstDev = devices?.optJSONObject(0)
                        val gpuName = firstDev?.optString("name", "Detected Local GPU") ?: "Detected Local GPU"
                        val vramBytes = firstDev?.optLong("vram_total", 12L * 1024 * 1024 * 1024) ?: (12L * 1024 * 1024 * 1024)
                        val vramGb = (vramBytes / (1024L * 1024L * 1024L)).toInt().coerceAtLeast(4)
                        LocalServerHardwareReport(
                            reachable = true,
                            endpointUrl = base,
                            gpuName = gpuName,
                            vramGb = vramGb,
                            recommendations = recommendModelsForVram(vramGb),
                            statusMessage = "Connected • $gpuName ($vramGb GB VRAM)"
                        )
                    }
                }
            }.getOrElse { err ->
                LocalServerHardwareReport(
                    reachable = false,
                    endpointUrl = base,
                    gpuName = "Offline / Unreachable",
                    vramGb = 0,
                    recommendations = recommendModelsForVram(8),
                    statusMessage = "Could not reach $base (${err.localizedMessage ?: "connection refused"}). Start your local Python/ComfyUI worker."
                )
            }
        }

    fun recommendModelsForVram(vramGb: Int): List<LocalModelRecommendation> = buildList {
        add(
            LocalModelRecommendation(
                modelName = "LTX-Video 2B (FP8)",
                minVramGb = 6,
                recommendedResolution = "720p @ 24 fps",
                notes = "Real-time fast drafts on 6–8 GB consumer GPUs."
            )
        )
        add(
            LocalModelRecommendation(
                modelName = "Wan 2.1 T2V/I2V 1.3B",
                minVramGb = 8,
                recommendedResolution = "720p @ 24 fps",
                notes = if (vramGb >= 8) "Recommended fit for your VRAM tier." else "Requires 8 GB+ VRAM."
            )
        )
        if (vramGb >= 12) {
            add(
                LocalModelRecommendation(
                    modelName = "CogVideoX-5B (NF4)",
                    minVramGb = 12,
                    recommendedResolution = "1080p @ 24 fps",
                    notes = "Strong cinematic motion coherence for 12–16 GB GPUs."
                )
            )
        }
        if (vramGb >= 20) {
            add(
                LocalModelRecommendation(
                    modelName = "HunyuanVideo 13B / Wan 2.1 14B",
                    minVramGb = 24,
                    recommendedResolution = "1080p–4K upscaled @ 24 fps",
                    notes = "Flagship open-weights cinema realism for 24 GB+ GPUs."
                )
            )
        }
    }

    override suspend fun submitJob(
        request: VideoGenerationRequest,
        apiKey: String?,
        endpointOverride: String?
    ): ProviderJobStatus = withContext(Dispatchers.IO) {
        val base = endpointOverride?.trim()?.trimEnd('/').orEmpty()
        require(base.isNotEmpty()) { "Configure your Local Inference Server URL in Settings first." }

        val (w, h) = request.resolution.dimensionsFor(request.aspectRatio)
        val payload = JSONObject().apply {
            put("mode", request.mode.name)
            put("prompt", request.prompt)
            put("negative_prompt", request.negativePrompt)
            put("width", w)
            put("height", h)
            put("fps", request.fps)
            put("duration_sec", request.durationSec)
            put("motion_strength", request.motionStrength)
            request.seed?.let { put("seed", it) }
        }

        val reqBuilder = Request.Builder()
            .url("$base/api/v1/generate")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (!apiKey.isNullOrBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Local server HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsed = JSONObject(raw.ifBlank { "{}" })
            val id = parsed.optString("job_id", "local-${System.currentTimeMillis()}")
            ProviderJobStatus(id, RemoteJobState.PROCESSING, 0.2f, message = "Running on local server ($id)")
        }
    }

    override suspend fun pollStatus(
        remoteJobId: String,
        apiKey: String?,
        endpointOverride: String?
    ): ProviderJobStatus = withContext(Dispatchers.IO) {
        val base = endpointOverride?.trim()?.trimEnd('/').orEmpty()
        require(base.isNotEmpty()) { "Missing local server URL." }
        val reqBuilder = Request.Builder().url("$base/api/v1/jobs/$remoteJobId").get()
        if (!apiKey.isNullOrBlank()) reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        client.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Local job poll HTTP ${resp.code}: ${extractErrorMessage(raw)}")
            }
            val parsed = JSONObject(raw)
            when (parsed.optString("status", "processing").lowercase()) {
                "completed", "succeeded" -> ProviderJobStatus(
                    remoteJobId,
                    RemoteJobState.SUCCEEDED,
                    1f,
                    outputVideoUrl = parsed.optString("output_url")
                )
                "failed" -> ProviderJobStatus(remoteJobId, RemoteJobState.FAILED, 0f, message = parsed.optString("error"))
                else -> ProviderJobStatus(
                    remoteJobId,
                    RemoteJobState.PROCESSING,
                    parsed.optDouble("progress", 0.5).toFloat().coerceIn(0f, 1f),
                    message = "Generating on local GPU…"
                )
            }
        }
    }

    override suspend fun cancelJob(remoteJobId: String, apiKey: String?, endpointOverride: String?): Boolean = true
}

class ProviderRegistry {
    val googleVeo = GoogleVeoProvider()
    val openAiSora = OpenAiSoraProvider()
    val lumaDreamMachine = LumaDreamMachineProvider()
    val falMultiModel = FalMultiModelProvider()
    val localServer = LocalInferenceServerProvider()

    val allProviders: List<VideoGenerationProvider> = listOf(
        googleVeo,
        openAiSora,
        lumaDreamMachine,
        falMultiModel,
        localServer
    )

    fun byId(id: String): VideoGenerationProvider =
        allProviders.firstOrNull { it.capabilities.id == id } ?: googleVeo
}

private fun extractErrorMessage(rawBody: String): String {
    if (rawBody.isBlank()) return "Empty response body"
    return runCatching {
        val json = JSONObject(rawBody)
        json.optJSONObject("error")?.optString("message")
            ?: json.optString("detail").takeIf { it.isNotBlank() }
            ?: json.optString("message").takeIf { it.isNotBlank() }
            ?: rawBody.take(160)
    }.getOrDefault(rawBody.take(160))
}
