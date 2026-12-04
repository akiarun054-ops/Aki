package com.example.model

import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

enum class AspectRatio(val label: String, val widthRatio: Int, val heightRatio: Int) {
    RATIO_16_9("16:9", 16, 9),
    RATIO_9_16("9:16", 9, 16),
    RATIO_1_1("1:1", 1, 1),
    RATIO_4_5("4:5", 4, 5)
}

enum class ResolutionPreset(val label: String, val baseShortEdge: Int) {
    HD_720P("720p", 720),
    FHD_1080P("1080p", 1080),
    UHD_4K("4K", 2160);

    fun dimensionsFor(aspectRatio: AspectRatio): Pair<Int, Int> {
        val rawW: Int
        val rawH: Int
        if (aspectRatio.widthRatio >= aspectRatio.heightRatio) {
            rawH = baseShortEdge
            rawW = ((baseShortEdge.toFloat() * aspectRatio.widthRatio) / aspectRatio.heightRatio).roundToInt()
        } else {
            rawW = baseShortEdge
            rawH = ((baseShortEdge.toFloat() * aspectRatio.heightRatio) / aspectRatio.widthRatio).roundToInt()
        }
        // Align to multiples of 16 for hardware video codecs
        return ((rawW / 16) * 16) to ((rawH / 16) * 16)
    }
}

enum class FilmLookPreset(val label: String) {
    NONE("Natural Rec.709"),
    KODAK_2383("Kodak 2383 Print"),
    ARRI_LOGC("ARRI Cinema LogC"),
    ANAMORPHIC_AMBER("Tungsten Teal & Amber"),
    NOIR_SILVER("Silver Gelatin Noir"),
    DOCUMENTARY("Raw Documentary")
}

enum class TrackType(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
    TEXT("Text"),
    OVERLAY("Overlay")
}

enum class EditToolMode(val label: String, val shortcutKey: String) {
    SELECT("Select", "V"),
    TRIM("Trim", "T"),
    SPLIT("Razor Split", "C"),
    RIPPLE_DELETE("Ripple Del", "X"),
    SLIP("Slip", "Y"),
    SLIDE("Slide", "U"),
    ROLL("Roll", "N")
}

enum class TransitionType(val label: String) {
    NONE("None"),
    CROSS_DISSOLVE("Cross Dissolve"),
    WIPE_LEFT("Wipe Left"),
    WIPE_RIGHT("Wipe Right"),
    ZOOM_IN("Zoom Punch"),
    GLITCH("Digital Glitch"),
    CUSTOM_PRESET("Custom Preset")
}

enum class MaskShape(val label: String) {
    NONE("None"),
    RECTANGLE("Rectangle"),
    ELLIPSE("Ellipse"),
    CINEMA_239("2.39:1 Letterbox"),
    LINEAR_SPLIT("Linear Wipe")
}

enum class TextTemplate(val label: String) {
    CINEMA_TITLE("Cinema Title"),
    LOWER_THIRD("Lower Third"),
    SUBTITLE_BAR("Subtitle Bar"),
    MINIMAL_CAPTION("Minimal Caption"),
    IMPACT_SOCIAL("Social Hook")
}

enum class TextAnimation(val label: String) {
    NONE("Static"),
    FADE("Smooth Fade"),
    SLIDE_UP("Slide Up"),
    TYPEWRITER("Typewriter"),
    SCALE_POP("Scale Pop")
}

enum class TitleFontChoice(val label: String) {
    SPACE_GROTESK("Space Grotesk"),
    PLUS_JAKARTA("Plus Jakarta Sans"),
    JETBRAINS_MONO("JetBrains Mono")
}

data class SpeedRampPoint(
    val normalizedPosition: Float, // 0f..1f within clip
    val speedMultiplier: Float     // 0.25f..4.0f
)

data class SpeedConfig(
    val rate: Float = 1.0f,
    val isReversed: Boolean = false,
    val freezeFrameAtMs: Long? = null,
    val rampPoints: List<SpeedRampPoint> = emptyList()
)

data class ClipKeyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeOffsetMs: Long,
    val positionX: Float = 0f,     // normalized -1f..1f
    val positionY: Float = 0f,     // normalized -1f..1f
    val scale: Float = 1f,         // 0.1f..4f
    val rotationDeg: Float = 0f,   // -360f..360f
    val opacity: Float = 1f,       // 0f..1f
    val volume: Float = 1f         // 0f..2f
)

data class ColorGradeConfig(
    val lutName: String? = null,
    val lutIntensity: Float = 1f,
    val lutSampleRgb: List<Float> = emptyList(), // compact parsed RGB bias from .cube
    val exposure: Float = 0f,         // -2f..2f EV
    val contrast: Float = 1f,         // 0.5f..2f
    val saturation: Float = 1f,       // 0f..2f
    val temperature: Float = 0f,      // -1f..1f (cool..warm)
    val tint: Float = 0f,             // -1f..1f (green..magenta)
    val curveShadows: Float = 0f,     // -0.5f..0.5f
    val curveMidtones: Float = 0f,    // -0.5f..0.5f
    val curveHighlights: Float = 0f,  // -0.5f..0.5f
    val vignette: Float = 0f          // 0f..1f
)

data class EffectsConfig(
    val blur: Float = 0f,
    val sharpen: Float = 0f,
    val filmGrain: Float = 0f,
    val chromaticAberration: Float = 0f,
    val stabilization: Float = 0f,
    val backgroundRemoval: Boolean = false,
    val chromaKeyEnabled: Boolean = false,
    val chromaKeyColorHex: String = "#00B140",
    val chromaKeyTolerance: Float = 0.28f,
    val maskShape: MaskShape = MaskShape.NONE,
    val maskFeather: Float = 0.1f
)

data class TransitionConfig(
    val type: TransitionType = TransitionType.NONE,
    val durationMs: Long = 500L,
    val customPresetName: String? = null
)

data class TextOverlayConfig(
    val text: String = "",
    val template: TextTemplate = TextTemplate.CINEMA_TITLE,
    val animation: TextAnimation = TextAnimation.FADE,
    val fontChoice: TitleFontChoice = TitleFontChoice.SPACE_GROTESK,
    val fontSizeSp: Float = 28f,
    val colorHex: String = "#F1F5F9"
)

data class AudioClipConfig(
    val volume: Float = 1.0f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val noiseReduction: Float = 0f,
    val waveformPeaks: List<Float> = defaultWaveformPeaks()
)

data class C2paClipProvenance(
    val assertionId: String = "urn:uuid:${UUID.randomUUID()}",
    val providerId: String,
    val modelName: String,
    val promptSha256: String,
    val seed: Long? = null,
    val createdAtIso: String
)

data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String,
    val name: String,
    val mediaUri: String? = null,
    val proxyUri: String? = null,
    val isAiGenerated: Boolean = false,
    val sourceDurationMs: Long = 5000L,
    val timelineStartMs: Long = 0L,
    val trimInMs: Long = 0L,
    val trimOutMs: Long = 5000L,
    val accentHex: String = "#F5A623",
    val speedConfig: SpeedConfig = SpeedConfig(),
    val keyframes: List<ClipKeyframe> = emptyList(),
    val colorGrade: ColorGradeConfig = ColorGradeConfig(),
    val effects: EffectsConfig = EffectsConfig(),
    val transitionIn: TransitionConfig = TransitionConfig(),
    val transitionOut: TransitionConfig = TransitionConfig(),
    val textOverlay: TextOverlayConfig? = null,
    val audioConfig: AudioClipConfig = AudioClipConfig(),
    val provenance: C2paClipProvenance? = null
) {
    val effectiveDurationMs: Long
        get() {
            val rawSpan = max(100L, trimOutMs - trimInMs)
            val rate = speedConfig.rate.coerceIn(0.1f, 8f)
            return max(100L, (rawSpan / rate).toLong())
        }

    val timelineEndMs: Long
        get() = timelineStartMs + effectiveDurationMs
}

data class TimelineTrack(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: TrackType,
    val isMuted: Boolean = false,
    val isLocked: Boolean = false,
    val isVisible: Boolean = true,
    val clips: List<TimelineClip> = emptyList()
)

data class CaptionCue(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val speaker: String = ""
)

data class BeatMarker(
    val timeMs: Long,
    val strength: Float = 1.0f
)

data class ContinuityCharacter(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val visualTraits: String,
    val wardrobe: String
)

data class ContinuityLocation(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val lightingAndMood: String,
    val architecturalNotes: String
)

data class ContinuityBible(
    val globalStyleNotes: String = "Anamorphic 35mm cinema lens, subtle halation, warm tungsten practicals against obsidian shadows.",
    val characters: List<ContinuityCharacter> = emptyList(),
    val locations: List<ContinuityLocation> = emptyList()
)

data class CineProject(
    val schemaVersion: Int = 1,
    val formatIdentifier: String = "cineforge.project.v1",
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Untitled Sequence",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val fps: Int = 24,
    val aspectRatio: AspectRatio = AspectRatio.RATIO_16_9,
    val resolution: ResolutionPreset = ResolutionPreset.FHD_1080P,
    val cinematicMotionBlur: Boolean = true,
    val filmLookPreset: FilmLookPreset = FilmLookPreset.KODAK_2383,
    val continuityBible: ContinuityBible = ContinuityBible(),
    val tracks: List<TimelineTrack> = defaultStarterTracks(),
    val captions: List<CaptionCue> = emptyList(),
    val beatMarkers: List<BeatMarker> = emptyList()
) {
    val totalDurationMs: Long
        get() {
            val clipMax = tracks.flatMap { it.clips }.maxOfOrNull { it.timelineEndMs } ?: 0L
            val captionMax = captions.maxOfOrNull { it.endMs } ?: 0L
            return max(10_000L, max(clipMax, captionMax))
        }

    val hasAiGeneratedMedia: Boolean
        get() = tracks.any { track -> track.clips.any { it.isAiGenerated || it.provenance != null } }

    val allProvenanceRecords: List<C2paClipProvenance>
        get() = tracks.flatMap { it.clips }.mapNotNull { it.provenance }
}

fun defaultWaveformPeaks(seed: Int = 17, count: Int = 32): List<Float> {
    return List(count) { idx ->
        val wave = kotlin.math.sin((idx + seed) * 0.65) * 0.35 +
            kotlin.math.cos((idx * 1.3) + seed) * 0.25 + 0.5
        wave.toFloat().coerceIn(0.12f, 0.98f)
    }
}

fun defaultStarterTracks(): List<TimelineTrack> = listOf(
    TimelineTrack(id = "track_v1", name = "V1 • Main Cinema", type = TrackType.VIDEO),
    TimelineTrack(id = "track_o1", name = "V2 • Overlay / FX", type = TrackType.OVERLAY),
    TimelineTrack(id = "track_t1", name = "T1 • Titles", type = TrackType.TEXT),
    TimelineTrack(id = "track_a1", name = "A1 • Score & Dialogue", type = TrackType.AUDIO)
)

object TimecodeFormatter {
    fun format(ms: Long, fps: Int = 24): String {
        val safeMs = max(0L, ms)
        val totalSeconds = safeMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val safeFps = fps.coerceIn(1, 120)
        val frames = (((safeMs % 1000L) * safeFps) / 1000L).coerceIn(0L, safeFps - 1L)
        return "%02d:%02d:%02d:%02d".format(hours, minutes, seconds, frames)
    }
}
