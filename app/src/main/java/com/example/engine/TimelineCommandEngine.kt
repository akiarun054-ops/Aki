package com.example.engine

import com.example.model.AspectRatio
import com.example.model.AudioClipConfig
import com.example.model.BeatMarker
import com.example.model.CaptionCue
import com.example.model.CineProject
import com.example.model.ClipKeyframe
import com.example.model.ColorGradeConfig
import com.example.model.ContinuityBible
import com.example.model.EffectsConfig
import com.example.model.FilmLookPreset
import com.example.model.ResolutionPreset
import com.example.model.SpeedConfig
import com.example.model.TextOverlayConfig
import com.example.model.TimelineClip
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.model.TransitionConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/**
 * Pure, reversible command interface implementing the Command Pattern
 * over a single serializable CineProject state tree for unlimited undo/redo.
 */
sealed interface TimelineCommand {
    val description: String
    fun execute(project: CineProject): CineProject
    fun undo(project: CineProject): CineProject
}

data class HistoryState(
    val project: CineProject,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val undoDepth: Int = 0,
    val redoDepth: Int = 0,
    val lastActionLabel: String = "Project loaded"
)

class CommandHistoryManager(initialProject: CineProject) {
    private data class HistoryEntry(
        val command: TimelineCommand,
        val previousState: CineProject
    )

    private val undoStack = ArrayDeque<HistoryEntry>()
    private val redoStack = ArrayDeque<TimelineCommand>()

    private val _state = MutableStateFlow(HistoryState(project = initialProject))
    val state: StateFlow<HistoryState> = _state.asStateFlow()

    val currentProject: CineProject
        get() = _state.value.project

    fun execute(command: TimelineCommand): CineProject {
        val prev = _state.value.project
        val next = command.execute(prev).copy(updatedAtMs = System.currentTimeMillis())
        undoStack.addLast(HistoryEntry(command, prev))
        redoStack.clear()
        emit(next, command.description)
        return next
    }

    fun undo(): CineProject? {
        val entry = undoStack.removeLastOrNull() ?: return null
        val restored = entry.command.undo(_state.value.project)
        // Fall back to exact snapshot if any floating point drift occurred
        val finalState = if (restored == entry.previousState) restored else entry.previousState
        redoStack.addLast(entry.command)
        emit(finalState, "Undo: ${entry.command.description}")
        return finalState
    }

    fun redo(): CineProject? {
        val cmd = redoStack.removeLastOrNull() ?: return null
        val prev = _state.value.project
        val reapplied = cmd.execute(prev).copy(updatedAtMs = System.currentTimeMillis())
        undoStack.addLast(HistoryEntry(cmd, prev))
        emit(reapplied, "Redo: ${cmd.description}")
        return reapplied
    }

    fun replaceProject(project: CineProject, label: String = "Loaded project") {
        undoStack.clear()
        redoStack.clear()
        emit(project, label)
    }

    private fun emit(project: CineProject, label: String) {
        _state.value = HistoryState(
            project = project,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            undoDepth = undoStack.size,
            redoDepth = redoStack.size,
            lastActionLabel = label
        )
    }
}

private fun CineProject.updateTrack(
    trackId: String,
    transform: (TimelineTrack) -> TimelineTrack
): CineProject = copy(tracks = tracks.map { if (it.id == trackId) transform(it) else it })

private fun CineProject.updateClip(
    clipId: String,
    transform: (TimelineClip) -> TimelineClip
): CineProject = copy(
    tracks = tracks.map { track ->
        if (track.clips.any { it.id == clipId }) {
            track.copy(clips = track.clips.map { if (it.id == clipId) transform(it) else it })
        } else {
            track
        }
    }
)

private fun CineProject.findClip(clipId: String): Pair<TimelineTrack, TimelineClip>? {
    for (track in tracks) {
        val clip = track.clips.firstOrNull { it.id == clipId }
        if (clip != null) return track to clip
    }
    return null
}

// --- Track Commands ---

class AddTrackCommand(
    private val type: TrackType,
    private val customName: String? = null,
    private val trackId: String = UUID.randomUUID().toString()
) : TimelineCommand {
    override val description: String = "Add ${type.label} track"

    override fun execute(project: CineProject): CineProject {
        val count = project.tracks.count { it.type == type } + 1
        val prefix = when (type) {
            TrackType.VIDEO -> "V"
            TrackType.AUDIO -> "A"
            TrackType.TEXT -> "T"
            TrackType.OVERLAY -> "FX"
        }
        val track = TimelineTrack(
            id = trackId,
            name = customName ?: "$prefix$count • ${type.label}",
            type = type
        )
        return project.copy(tracks = project.tracks + track)
    }

    override fun undo(project: CineProject): CineProject =
        project.copy(tracks = project.tracks.filterNot { it.id == trackId })
}

class ToggleTrackMuteCommand(private val trackId: String) : TimelineCommand {
    override val description: String = "Toggle track mute"
    override fun execute(project: CineProject): CineProject =
        project.updateTrack(trackId) { it.copy(isMuted = !it.isMuted) }
    override fun undo(project: CineProject): CineProject = execute(project)
}

class ToggleTrackLockCommand(private val trackId: String) : TimelineCommand {
    override val description: String = "Toggle track lock"
    override fun execute(project: CineProject): CineProject =
        project.updateTrack(trackId) { it.copy(isLocked = !it.isLocked) }
    override fun undo(project: CineProject): CineProject = execute(project)
}

// --- Core NLE Clip Commands (Add, Trim, Split, Ripple Delete, Slip, Slide, Roll) ---

class AddClipCommand(private val clip: TimelineClip) : TimelineCommand {
    override val description: String = "Add clip \"${clip.name}\""

    override fun execute(project: CineProject): CineProject =
        project.updateTrack(clip.trackId) { track ->
            track.copy(clips = (track.clips + clip).sortedBy { it.timelineStartMs })
        }

    override fun undo(project: CineProject): CineProject =
        project.updateTrack(clip.trackId) { track ->
            track.copy(clips = track.clips.filterNot { it.id == clip.id })
        }
}

class MoveClipCommand(
    private val clipId: String,
    private val newStartMs: Long,
    private val newTrackId: String? = null
) : TimelineCommand {
    override val description: String = "Move clip"
    private var oldStartMs: Long = 0L
    private var oldTrackId: String = ""

    override fun execute(project: CineProject): CineProject {
        val (track, clip) = project.findClip(clipId) ?: return project
        if (track.isLocked) return project
        oldStartMs = clip.timelineStartMs
        oldTrackId = track.id
        val targetTrackId = newTrackId ?: track.id
        val movedClip = clip.copy(
            trackId = targetTrackId,
            timelineStartMs = max(0L, newStartMs)
        )
        return project.copy(
            tracks = project.tracks.map { t ->
                when (t.id) {
                    oldTrackId -> if (oldTrackId == targetTrackId) {
                        t.copy(clips = t.clips.map { if (it.id == clipId) movedClip else it }.sortedBy { it.timelineStartMs })
                    } else {
                        t.copy(clips = t.clips.filterNot { it.id == clipId })
                    }
                    targetTrackId -> t.copy(clips = (t.clips + movedClip).sortedBy { it.timelineStartMs })
                    else -> t
                }
            }
        )
    }

    override fun undo(project: CineProject): CineProject =
        MoveClipCommand(clipId, oldStartMs, oldTrackId).execute(project)
}

class TrimClipCommand(
    private val clipId: String,
    private val newTrimInMs: Long,
    private val newTrimOutMs: Long,
    private val newTimelineStartMs: Long? = null
) : TimelineCommand {
    override val description: String = "Trim clip"
    private var previousClip: TimelineClip? = null

    override fun execute(project: CineProject): CineProject {
        val (track, clip) = project.findClip(clipId) ?: return project
        if (track.isLocked) return project
        previousClip = clip
        val clampedIn = newTrimInMs.coerceIn(0L, max(0L, clip.sourceDurationMs - 100L))
        val clampedOut = newTrimOutMs.coerceIn(clampedIn + 100L, max(clampedIn + 100L, clip.sourceDurationMs))
        return project.updateClip(clipId) {
            it.copy(
                trimInMs = clampedIn,
                trimOutMs = clampedOut,
                timelineStartMs = max(0L, newTimelineStartMs ?: it.timelineStartMs)
            )
        }
    }

    override fun undo(project: CineProject): CineProject {
        val prev = previousClip ?: return project
        return project.updateClip(clipId) { prev }
    }
}

class SplitClipCommand(
    private val clipId: String,
    private val splitTimelineMs: Long,
    private val secondClipId: String = UUID.randomUUID().toString()
) : TimelineCommand {
    override val description: String = "Split clip at ${TimecodeFormatterHelper.short(splitTimelineMs)}"
    private var originalClip: TimelineClip? = null

    override fun execute(project: CineProject): CineProject {
        val (track, clip) = project.findClip(clipId) ?: return project
        if (track.isLocked) return project
        if (splitTimelineMs <= clip.timelineStartMs + 100L || splitTimelineMs >= clip.timelineEndMs - 100L) {
            return project
        }
        originalClip = clip
        val offsetTimelineMs = splitTimelineMs - clip.timelineStartMs
        val sourceSplitMs = clip.trimInMs + (offsetTimelineMs * clip.speedConfig.rate).toLong()
        val leftClip = clip.copy(trimOutMs = sourceSplitMs.coerceIn(clip.trimInMs + 100L, clip.trimOutMs - 100L))
        val rightClip = clip.copy(
            id = secondClipId,
            name = "${clip.name} (B)",
            timelineStartMs = splitTimelineMs,
            trimInMs = leftClip.trimOutMs,
            keyframes = clip.keyframes
                .filter { it.timeOffsetMs >= offsetTimelineMs }
                .map { it.copy(timeOffsetMs = it.timeOffsetMs - offsetTimelineMs) }
        )
        return project.updateTrack(track.id) { t ->
            t.copy(
                clips = t.clips.flatMap { c ->
                    if (c.id == clipId) listOf(leftClip, rightClip) else listOf(c)
                }.sortedBy { it.timelineStartMs }
            )
        }
    }

    override fun undo(project: CineProject): CineProject {
        val orig = originalClip ?: return project
        return project.updateTrack(orig.trackId) { t ->
            t.copy(
                clips = t.clips
                    .filterNot { it.id == secondClipId }
                    .map { if (it.id == orig.id) orig else it }
                    .sortedBy { it.timelineStartMs }
            )
        }
    }
}

/**
 * Removes a clip and shifts all subsequent clips on the same track left to close the gap.
 */
class RippleDeleteClipCommand(private val clipId: String) : TimelineCommand {
    override val description: String = "Ripple delete clip"
    private var previousTrack: TimelineTrack? = null

    override fun execute(project: CineProject): CineProject {
        val (track, clip) = project.findClip(clipId) ?: return project
        if (track.isLocked) return project
        previousTrack = track
        val gapMs = clip.effectiveDurationMs
        val updatedClips = track.clips
            .filterNot { it.id == clipId }
            .map { other ->
                if (other.timelineStartMs >= clip.timelineStartMs) {
                    other.copy(timelineStartMs = max(0L, other.timelineStartMs - gapMs))
                } else {
                    other
                }
            }
            .sortedBy { it.timelineStartMs }
        return project.updateTrack(track.id) { it.copy(clips = updatedClips) }
    }

    override fun undo(project: CineProject): CineProject {
        val prev = previousTrack ?: return project
        return project.updateTrack(prev.id) { prev }
    }
}

/**
 * Slip edit: shifts trimIn and trimOut simultaneously within source media without changing timeline position or duration.
 */
class SlipClipCommand(
    private val clipId: String,
    private val deltaSourceMs: Long
) : TimelineCommand {
    override val description: String = "Slip clip content"
    private var previousClip: TimelineClip? = null

    override fun execute(project: CineProject): CineProject {
        val (track, clip) = project.findClip(clipId) ?: return project
        if (track.isLocked) return project
        previousClip = clip
        val span = clip.trimOutMs - clip.trimInMs
        val maxIn = max(0L, clip.sourceDurationMs - span)
        val newIn = (clip.trimInMs + deltaSourceMs).coerceIn(0L, maxIn)
        return project.updateClip(clipId) { it.copy(trimInMs = newIn, trimOutMs = newIn + span) }
    }

    override fun undo(project: CineProject): CineProject {
        val prev = previousClip ?: return project
        return project.updateClip(clipId) { prev }
    }
}

/**
 * Slide edit: moves a clip along the timeline and adjusts neighboring clip trims to fill/accommodate the slide.
 */
class SlideClipCommand(
    private val clipId: String,
    private val deltaTimelineMs: Long
) : TimelineCommand {
    override val description: String = "Slide clip"
    private var previousTrack: TimelineTrack? = null

    override fun execute(project: CineProject): CineProject {
        val (track, clip) = project.findClip(clipId) ?: return project
        if (track.isLocked) return project
        previousTrack = track
        val sorted = track.clips.sortedBy { it.timelineStartMs }.toMutableList()
        val idx = sorted.indexOfFirst { it.id == clipId }
        if (idx < 0) return project

        val newStart = max(0L, clip.timelineStartMs + deltaTimelineMs)
        val actualDelta = newStart - clip.timelineStartMs
        sorted[idx] = clip.copy(timelineStartMs = newStart)

        if (idx > 0) {
            val prevClip = sorted[idx - 1]
            val targetOut = (prevClip.trimOutMs + actualDelta)
                .coerceIn(prevClip.trimInMs + 100L, prevClip.sourceDurationMs)
            sorted[idx - 1] = prevClip.copy(trimOutMs = targetOut)
        }
        if (idx < sorted.lastIndex) {
            val nextClip = sorted[idx + 1]
            val targetStart = max(newStart + clip.effectiveDurationMs, nextClip.timelineStartMs + actualDelta)
            val targetIn = (nextClip.trimInMs + actualDelta)
                .coerceIn(0L, max(0L, nextClip.trimOutMs - 100L))
            sorted[idx + 1] = nextClip.copy(timelineStartMs = targetStart, trimInMs = targetIn)
        }

        return project.updateTrack(track.id) { it.copy(clips = sorted.sortedBy { c -> c.timelineStartMs }) }
    }

    override fun undo(project: CineProject): CineProject {
        val prev = previousTrack ?: return project
        return project.updateTrack(prev.id) { prev }
    }
}

/**
 * Roll edit: moves the shared edit point between clipId and its immediately following neighbor on the same track.
 */
class RollEditCommand(
    private val leftClipId: String,
    private val deltaMs: Long
) : TimelineCommand {
    override val description: String = "Roll edit cut point"
    private var previousTrack: TimelineTrack? = null

    override fun execute(project: CineProject): CineProject {
        val (track, left) = project.findClip(leftClipId) ?: return project
        if (track.isLocked) return project
        val sorted = track.clips.sortedBy { it.timelineStartMs }.toMutableList()
        val idx = sorted.indexOfFirst { it.id == leftClipId }
        if (idx < 0 || idx >= sorted.lastIndex) return project
        val right = sorted[idx + 1]
        previousTrack = track

        val maxPositive = min(left.sourceDurationMs - left.trimOutMs, right.trimOutMs - right.trimInMs - 100L)
        val maxNegative = min(left.trimOutMs - left.trimInMs - 100L, right.trimInMs)
        val clampedDelta = deltaMs.coerceIn(-max(0L, maxNegative), max(0L, maxPositive))

        sorted[idx] = left.copy(trimOutMs = left.trimOutMs + clampedDelta)
        sorted[idx + 1] = right.copy(
            timelineStartMs = max(0L, right.timelineStartMs + clampedDelta),
            trimInMs = right.trimInMs + clampedDelta
        )
        return project.updateTrack(track.id) { it.copy(clips = sorted) }
    }

    override fun undo(project: CineProject): CineProject {
        val prev = previousTrack ?: return project
        return project.updateTrack(prev.id) { prev }
    }
}

// --- Keyframe, Grade, Effects, Speed, Transition, Text, Audio, Caption & Beat Commands ---

class UpsertKeyframeCommand(
    private val clipId: String,
    private val keyframe: ClipKeyframe
) : TimelineCommand {
    override val description: String = "Set keyframe"
    private var previousKeyframes: List<ClipKeyframe> = emptyList()

    override fun execute(project: CineProject): CineProject {
        val (_, clip) = project.findClip(clipId) ?: return project
        previousKeyframes = clip.keyframes
        val updated = (clip.keyframes.filterNot { kotlin.math.abs(it.timeOffsetMs - keyframe.timeOffsetMs) < 40L } + keyframe)
            .sortedBy { it.timeOffsetMs }
        return project.updateClip(clipId) { it.copy(keyframes = updated) }
    }

    override fun undo(project: CineProject): CineProject =
        project.updateClip(clipId) { it.copy(keyframes = previousKeyframes) }
}

class UpdateColorGradeCommand(
    private val clipId: String,
    private val grade: ColorGradeConfig
) : TimelineCommand {
    override val description: String = "Update color grade"
    private var previous: ColorGradeConfig? = null

    override fun execute(project: CineProject): CineProject {
        val (_, clip) = project.findClip(clipId) ?: return project
        previous = clip.colorGrade
        return project.updateClip(clipId) { it.copy(colorGrade = grade) }
    }

    override fun undo(project: CineProject): CineProject =
        previous?.let { prev -> project.updateClip(clipId) { it.copy(colorGrade = prev) } } ?: project
}

class UpdateEffectsCommand(
    private val clipId: String,
    private val effects: EffectsConfig
) : TimelineCommand {
    override val description: String = "Update effects & mask"
    private var previous: EffectsConfig? = null

    override fun execute(project: CineProject): CineProject {
        val (_, clip) = project.findClip(clipId) ?: return project
        previous = clip.effects
        return project.updateClip(clipId) { it.copy(effects = effects) }
    }

    override fun undo(project: CineProject): CineProject =
        previous?.let { prev -> project.updateClip(clipId) { it.copy(effects = prev) } } ?: project
}

class UpdateSpeedCommand(
    private val clipId: String,
    private val speedConfig: SpeedConfig
) : TimelineCommand {
    override val description: String = "Update speed (${"%.2fx".format(speedConfig.rate)})"
    private var previous: SpeedConfig? = null

    override fun execute(project: CineProject): CineProject {
        val (_, clip) = project.findClip(clipId) ?: return project
        previous = clip.speedConfig
        return project.updateClip(clipId) { it.copy(speedConfig = speedConfig) }
    }

    override fun undo(project: CineProject): CineProject =
        previous?.let { prev -> project.updateClip(clipId) { it.copy(speedConfig = prev) } } ?: project
}

class UpdateTransitionCommand(
    private val clipId: String,
    private val isIncoming: Boolean,
    private val transition: TransitionConfig
) : TimelineCommand {
    override val description: String = "Apply ${transition.type.label} transition"
    private var previous: TransitionConfig? = null

    override fun execute(project: CineProject): CineProject {
        val (_, clip) = project.findClip(clipId) ?: return project
        previous = if (isIncoming) clip.transitionIn else clip.transitionOut
        return project.updateClip(clipId) {
            if (isIncoming) it.copy(transitionIn = transition) else it.copy(transitionOut = transition)
        }
    }

    override fun undo(project: CineProject): CineProject {
        val prev = previous ?: return project
        return project.updateClip(clipId) {
            if (isIncoming) it.copy(transitionIn = prev) else it.copy(transitionOut = prev)
        }
    }
}

class UpdateTextOverlayCommand(
    private val clipId: String,
    private val textOverlay: TextOverlayConfig
) : TimelineCommand {
    override val description: String = "Update title overlay"
    private var previous: TextOverlayConfig? = null

    override fun execute(project: CineProject): CineProject {
        val (_, clip) = project.findClip(clipId) ?: return project
        previous = clip.textOverlay
        return project.updateClip(clipId) { it.copy(textOverlay = textOverlay, name = textOverlay.text.take(24).ifBlank { it.name }) }
    }

    override fun undo(project: CineProject): CineProject =
        project.updateClip(clipId) { it.copy(textOverlay = previous) }
}

class UpdateAudioConfigCommand(
    private val clipId: String,
    private val audioConfig: AudioClipConfig
) : TimelineCommand {
    override val description: String = "Update audio mix"
    private var previous: AudioClipConfig? = null

    override fun execute(project: CineProject): CineProject {
        val (_, clip) = project.findClip(clipId) ?: return project
        previous = clip.audioConfig
        return project.updateClip(clipId) { it.copy(audioConfig = audioConfig) }
    }

    override fun undo(project: CineProject): CineProject =
        previous?.let { prev -> project.updateClip(clipId) { it.copy(audioConfig = prev) } } ?: project
}

class UpsertCaptionCueCommand(private val cue: CaptionCue) : TimelineCommand {
    override val description: String = "Save subtitle cue"
    private var previousCaptions: List<CaptionCue> = emptyList()

    override fun execute(project: CineProject): CineProject {
        previousCaptions = project.captions
        val updated = (project.captions.filterNot { it.id == cue.id } + cue).sortedBy { it.startMs }
        return project.copy(captions = updated)
    }

    override fun undo(project: CineProject): CineProject = project.copy(captions = previousCaptions)
}

class DeleteCaptionCueCommand(private val cueId: String) : TimelineCommand {
    override val description: String = "Delete subtitle cue"
    private var previousCaptions: List<CaptionCue> = emptyList()

    override fun execute(project: CineProject): CineProject {
        previousCaptions = project.captions
        return project.copy(captions = project.captions.filterNot { it.id == cueId })
    }

    override fun undo(project: CineProject): CineProject = project.copy(captions = previousCaptions)
}

class SetBeatMarkersCommand(private val markers: List<BeatMarker>) : TimelineCommand {
    override val description: String = "Detect audio beats (${markers.size})"
    private var previous: List<BeatMarker> = emptyList()

    override fun execute(project: CineProject): CineProject {
        previous = project.beatMarkers
        return project.copy(beatMarkers = markers.sortedBy { it.timeMs })
    }

    override fun undo(project: CineProject): CineProject = project.copy(beatMarkers = previous)
}

/**
 * Splits clips on the primary video track along detected audio beat markers for rhythmic music cuts.
 */
class AutoCutToBeatsCommand(private val videoTrackId: String) : TimelineCommand {
    override val description: String = "Auto-cut video track to music beats"
    private var previousTrack: TimelineTrack? = null

    override fun execute(project: CineProject): CineProject {
        val track = project.tracks.firstOrNull { it.id == videoTrackId } ?: return project
        if (track.isLocked || project.beatMarkers.isEmpty()) return project
        previousTrack = track
        var currentProject = project
        for (beat in project.beatMarkers) {
            val currentTrack = currentProject.tracks.firstOrNull { it.id == videoTrackId } ?: break
            val targetClip = currentTrack.clips.firstOrNull {
                beat.timeMs > it.timelineStartMs + 250L && beat.timeMs < it.timelineEndMs - 250L
            }
            if (targetClip != null) {
                currentProject = SplitClipCommand(targetClip.id, beat.timeMs).execute(currentProject)
            }
        }
        return currentProject
    }

    override fun undo(project: CineProject): CineProject {
        val prev = previousTrack ?: return project
        return project.updateTrack(prev.id) { prev }
    }
}

class UpdateProjectSettingsCommand(
    private val name: String? = null,
    private val fps: Int? = null,
    private val aspectRatio: AspectRatio? = null,
    private val resolution: ResolutionPreset? = null,
    private val cinematicMotionBlur: Boolean? = null,
    private val filmLookPreset: FilmLookPreset? = null
) : TimelineCommand {
    override val description: String = "Update sequence settings"
    private var previousProject: CineProject? = null

    override fun execute(project: CineProject): CineProject {
        previousProject = project
        return project.copy(
            name = name ?: project.name,
            fps = fps ?: project.fps,
            aspectRatio = aspectRatio ?: project.aspectRatio,
            resolution = resolution ?: project.resolution,
            cinematicMotionBlur = cinematicMotionBlur ?: project.cinematicMotionBlur,
            filmLookPreset = filmLookPreset ?: project.filmLookPreset
        )
    }

    override fun undo(project: CineProject): CineProject = previousProject ?: project
}

class UpdateContinuityBibleCommand(private val bible: ContinuityBible) : TimelineCommand {
    override val description: String = "Update continuity bible"
    private var previous: ContinuityBible? = null

    override fun execute(project: CineProject): CineProject {
        previous = project.continuityBible
        return project.copy(continuityBible = bible)
    }

    override fun undo(project: CineProject): CineProject =
        previous?.let { project.copy(continuityBible = it) } ?: project
}

private object TimecodeFormatterHelper {
    fun short(ms: Long): String {
        val sec = (ms / 1000L) % 60L
        val min = (ms / 60_000L)
        return "%02d:%02d".format(min, sec)
    }
}
