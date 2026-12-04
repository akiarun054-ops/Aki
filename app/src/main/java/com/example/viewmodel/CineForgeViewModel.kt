package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ExpandedPromptResult
import com.example.ai.GeminiPromptAssistant
import com.example.ai.PromptSafetyGuardrail
import com.example.ai.SafetyCheckResult
import com.example.ai.SafetyVerdict
import com.example.data.local.AutosaveSnapshotEntity
import com.example.data.local.CineForgeDatabase
import com.example.data.local.GenerationJobEntity
import com.example.data.local.LocalProjectRepository
import com.example.data.local.MediaCacheManager
import com.example.data.local.PolicyReportEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.RenderJobEntity
import com.example.engine.AddClipCommand
import com.example.engine.AddTrackCommand
import com.example.engine.AudioBeatDetector
import com.example.engine.AutoCutToBeatsCommand
import com.example.engine.CommandHistoryManager
import com.example.engine.CubeLutParser
import com.example.engine.DeleteCaptionCueCommand
import com.example.engine.HistoryState
import com.example.engine.ProjectJsonSerializer
import com.example.engine.RippleDeleteClipCommand
import com.example.engine.RollEditCommand
import com.example.engine.SetBeatMarkersCommand
import com.example.engine.SlideClipCommand
import com.example.engine.SlipClipCommand
import com.example.engine.SplitClipCommand
import com.example.engine.SubtitleExporter
import com.example.engine.TimelineCommand
import com.example.engine.ToggleTrackLockCommand
import com.example.engine.ToggleTrackMuteCommand
import com.example.engine.TrimClipCommand
import com.example.engine.UpdateAudioConfigCommand
import com.example.engine.UpdateColorGradeCommand
import com.example.engine.UpdateContinuityBibleCommand
import com.example.engine.UpdateEffectsCommand
import com.example.engine.UpdateProjectSettingsCommand
import com.example.engine.UpdateSpeedCommand
import com.example.engine.UpdateTextOverlayCommand
import com.example.engine.UpdateTransitionCommand
import com.example.engine.UpsertCaptionCueCommand
import com.example.engine.UpsertKeyframeCommand
import com.example.export.C2paProvenanceBuilder
import com.example.export.ExportFormat
import com.example.export.ExportRequest
import com.example.export.HardwareAccelerationReport
import com.example.export.HardwareEncoderDetector
import com.example.export.SocialExportPreset
import com.example.export.VideoExportEngine
import com.example.model.AspectRatio
import com.example.model.AudioClipConfig
import com.example.model.C2paClipProvenance
import com.example.model.CaptionCue
import com.example.model.CineProject
import com.example.model.ClipKeyframe
import com.example.model.ColorGradeConfig
import com.example.model.ContinuityBible
import com.example.model.ContinuityCharacter
import com.example.model.ContinuityLocation
import com.example.model.EditToolMode
import com.example.model.EffectsConfig
import com.example.model.FilmLookPreset
import com.example.model.ResolutionPreset
import com.example.model.SpeedConfig
import com.example.model.TextOverlayConfig
import com.example.model.TimelineClip
import com.example.model.TrackType
import com.example.model.TransitionConfig
import com.example.model.defaultWaveformPeaks
import com.example.providers.CameraControl
import com.example.providers.CostEstimate
import com.example.providers.GenerationMode
import com.example.providers.LocalServerHardwareReport
import com.example.providers.ProviderRegistry
import com.example.providers.RemoteJobState
import com.example.providers.ShotTemplate
import com.example.providers.StylePreset
import com.example.providers.VideoGenerationRequest
import com.example.security.AppPreferences
import com.example.security.AppSettingsStore
import com.example.security.FaceConsentSessionStore
import com.example.security.KeystoreSecretVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

private const val TAG = "CineForgeViewModel"

sealed interface PromptExpandUiState {
    data object Idle : PromptExpandUiState
    data object Loading : PromptExpandUiState
    data class Success(val result: ExpandedPromptResult) : PromptExpandUiState
    data class Error(val message: String) : PromptExpandUiState
}

data class GeneratorFormState(
    val selectedProviderId: String = "google_veo",
    val mode: GenerationMode = GenerationMode.TEXT_TO_VIDEO,
    val prompt: String = "",
    val negativePrompt: String = "blurry, flickering, deformed hands, low quality, text artifact",
    val keepOriginalPrompt: Boolean = false,
    val stylePreset: StylePreset = StylePreset.CINEMATIC,
    val shotTemplate: ShotTemplate = ShotTemplate.ESTABLISHING,
    val cameraControl: CameraControl = CameraControl.DOLLY_IN,
    val resolution: ResolutionPreset = ResolutionPreset.FHD_1080P,
    val aspectRatio: AspectRatio = AspectRatio.RATIO_16_9,
    val durationSec: Int = 5,
    val fps: Int = 24,
    val seedText: String = "",
    val referenceMediaUri: String? = null,
    val referenceContainsRealPerson: Boolean = false,
    val motionStrength: Float = 0.65f,
    val motionDirection: String = "Forward"
) {
    fun toRequest(): VideoGenerationRequest = VideoGenerationRequest(
        providerId = selectedProviderId,
        mode = mode,
        prompt = prompt.trim(),
        negativePrompt = negativePrompt.trim(),
        stylePreset = stylePreset,
        shotTemplate = shotTemplate,
        cameraControl = cameraControl,
        resolution = resolution,
        aspectRatio = aspectRatio,
        durationSec = durationSec,
        fps = fps,
        seed = seedText.toLongOrNull(),
        referenceMediaUri = referenceMediaUri,
        motionStrength = motionStrength,
        motionDirection = motionDirection
    )
}

data class EditorUiState(
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1f,
    val zoomScale: Float = 1.0f,
    val selectedClipId: String? = null,
    val activeTool: EditToolMode = EditToolMode.SELECT,
    val splitBeforeAfterEnabled: Boolean = false,
    val splitBeforeAfterPosition: Float = 0.5f,
    val lastAutosaveTimeLabel: String = "Ready"
)

class CineForgeViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val db = CineForgeDatabase.getInstance(appContext)
    val repository = LocalProjectRepository(appContext, db)
    val cacheManager = MediaCacheManager(appContext)
    val secretVault = KeystoreSecretVault(appContext)
    val faceConsentStore = FaceConsentSessionStore()
    val settingsStore = AppSettingsStore(appContext)
    val providerRegistry = ProviderRegistry()
    private val geminiAssistant = GeminiPromptAssistant()
    private val exportEngine = VideoExportEngine(appContext)

    private val historyManager = CommandHistoryManager(CineProject(name = "Untitled Cinema Cut"))
    val historyState: StateFlow<HistoryState> = historyManager.state

    val savedProjects: StateFlow<List<ProjectEntity>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val crashRecoverySnapshot: StateFlow<AutosaveSnapshotEntity?> = repository.crashRecoverySnapshot
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val generationJobs: StateFlow<List<GenerationJobEntity>> = repository.generationJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val renderJobs: StateFlow<List<RenderJobEntity>> = repository.renderJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val policyReports: StateFlow<List<PolicyReportEntity>> = repository.policyReports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appPreferences: StateFlow<AppPreferences> = settingsStore.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val configuredProviders: StateFlow<Set<String>> = secretVault.configuredProviders
    val consentedFaceUris: StateFlow<Set<String>> = faceConsentStore.consentedUris

    private val _editorUi = MutableStateFlow(EditorUiState())
    val editorUi: StateFlow<EditorUiState> = _editorUi.asStateFlow()

    private val _generatorForm = MutableStateFlow(GeneratorFormState())
    val generatorForm: StateFlow<GeneratorFormState> = _generatorForm.asStateFlow()

    private val _promptExpandState = MutableStateFlow<PromptExpandUiState>(PromptExpandUiState.Idle)
    val promptExpandState: StateFlow<PromptExpandUiState> = _promptExpandState.asStateFlow()

    private val _hardwareReport = MutableStateFlow(HardwareEncoderDetector.detect())
    val hardwareReport: StateFlow<HardwareAccelerationReport> = _hardwareReport.asStateFlow()

    private val _localServerReport = MutableStateFlow<LocalServerHardwareReport?>(null)
    val localServerReport: StateFlow<LocalServerHardwareReport?> = _localServerReport.asStateFlow()

    private val _cacheUsageBytes = MutableStateFlow(0L)
    val cacheUsageBytes: StateFlow<Long> = _cacheUsageBytes.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var playbackJob: Job? = null
    private val activeGenJobs = mutableMapOf<String, Job>()
    private val activeRenderJobs = mutableMapOf<String, Job>()

    init {
        refreshCacheUsage()
        startAutosaveLoop()
        viewModelScope.launch {
            repository.saveProject(historyManager.currentProject)
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showStatus(message: String) {
        _statusBanner.value = message
    }

    // --- 30-Second Autosave & Crash Recovery ---

    private fun startAutosaveLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                val proj = historyManager.currentProject
                repository.saveProject(proj)
                repository.saveAutosaveSnapshot(proj, unclean = true)
                _editorUi.update { it.copy(lastAutosaveTimeLabel = "Autosaved just now") }
            }
        }
    }

    fun markCleanShutdown() {
        viewModelScope.launch {
            val proj = historyManager.currentProject
            repository.saveProject(proj)
            repository.markCleanShutdown(proj.id)
        }
    }

    fun restoreCrashRecovery(snapshot: AutosaveSnapshotEntity) {
        viewModelScope.launch {
            runCatching {
                val restored = ProjectJsonSerializer.fromJson(snapshot.snapshotJson)
                historyManager.replaceProject(restored, "Restored crash recovery snapshot")
                repository.saveProject(restored)
                repository.clearRecoverySnapshot(snapshot.projectId)
                _editorUi.update { it.copy(playheadMs = 0L, selectedClipId = null) }
                showStatus("Restored autosave snapshot for \"${restored.name}\".")
            }.onFailure { err ->
                showStatus("Could not restore snapshot: ${err.localizedMessage}")
            }
        }
    }

    fun dismissCrashRecovery(projectId: String) {
        viewModelScope.launch { repository.clearRecoverySnapshot(projectId) }
    }

    // --- Project Lifecycle & Portable JSON Import/Export ---

    fun createNewProject(
        name: String,
        fps: Int = 24,
        aspectRatio: AspectRatio = AspectRatio.RATIO_16_9,
        resolution: ResolutionPreset = ResolutionPreset.FHD_1080P,
        filmLook: FilmLookPreset = FilmLookPreset.KODAK_2383
    ) {
        val project = CineProject(
            name = name.trim().ifBlank { "Untitled Sequence" },
            fps = fps,
            aspectRatio = aspectRatio,
            resolution = resolution,
            filmLookPreset = filmLook
        )
        historyManager.replaceProject(project, "Created ${project.name}")
        _editorUi.value = EditorUiState()
        viewModelScope.launch {
            repository.saveProject(project)
            showStatus("Created \"${project.name}\" ($fps fps • ${aspectRatio.label}).")
        }
    }

    fun openProject(projectId: String) {
        viewModelScope.launch {
            val loaded = repository.loadProject(projectId)
            if (loaded != null) {
                historyManager.replaceProject(loaded, "Opened ${loaded.name}")
                _editorUi.value = EditorUiState(
                    selectedClipId = loaded.tracks.firstOrNull()?.clips?.firstOrNull()?.id
                )
                showStatus("Loaded \"${loaded.name}\".")
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            showStatus("Deleted local project.")
        }
    }

    fun importProjectFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val json = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Cannot read selected file.")
                }
                val imported = ProjectJsonSerializer.fromJson(json)
                historyManager.replaceProject(imported, "Imported ${imported.name}")
                repository.saveProject(imported)
                showStatus("Imported portable project \"${imported.name}\".")
            }.onFailure { err ->
                showStatus("JSON import failed: ${err.localizedMessage}")
            }
        }
    }

    fun exportProjectJsonFile(): File {
        val proj = historyManager.currentProject
        val file = File(cacheManager.exportsDir, "${proj.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.cineforge.json")
        file.writeText(ProjectJsonSerializer.toJson(proj))
        showStatus("Exported open JSON to ${file.name}.")
        return file
    }

    fun exportSubtitles(format: String): File {
        val proj = historyManager.currentProject
        val content = if (format.equals("vtt", ignoreCase = true)) {
            SubtitleExporter.toVtt(proj.captions)
        } else {
            SubtitleExporter.toSrt(proj.captions)
        }
        val ext = if (format.equals("vtt", ignoreCase = true)) "vtt" else "srt"
        val file = File(cacheManager.exportsDir, "${proj.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.$ext")
        file.writeText(content)
        showStatus("Exported ${proj.captions.size} subtitle cue(s) to ${file.name}.")
        return file
    }

    fun buildShareIntent(file: File, mimeType: String): Intent {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    // --- Command Dispatch & Timeline Controls ---

    fun dispatch(command: TimelineCommand) {
        val updated = historyManager.execute(command)
        viewModelScope.launch { repository.saveProject(updated) }
    }

    fun undo() {
        historyManager.undo()?.let { restored ->
            viewModelScope.launch { repository.saveProject(restored) }
        }
    }

    fun redo() {
        historyManager.redo()?.let { reapplied ->
            viewModelScope.launch { repository.saveProject(reapplied) }
        }
    }

    fun addTrack(type: TrackType) = dispatch(AddTrackCommand(type))
    fun toggleTrackMute(trackId: String) = dispatch(ToggleTrackMuteCommand(trackId))
    fun toggleTrackLock(trackId: String) = dispatch(ToggleTrackLockCommand(trackId))

    fun importMediaClipToTimeline(uri: Uri, label: String, trackType: TrackType = TrackType.VIDEO) {
        val proj = historyManager.currentProject
        val targetTrack = proj.tracks.firstOrNull { it.type == trackType }
            ?: proj.tracks.firstOrNull()
            ?: return
        val startMs = targetTrack.clips.maxOfOrNull { it.timelineEndMs } ?: 0L
        val clip = TimelineClip(
            trackId = targetTrack.id,
            name = label.ifBlank { "Clip ${targetTrack.clips.size + 1}" },
            mediaUri = uri.toString(),
            isAiGenerated = false,
            sourceDurationMs = 6000L,
            timelineStartMs = startMs,
            trimInMs = 0L,
            trimOutMs = 6000L,
            accentHex = when (trackType) {
                TrackType.VIDEO -> "#F5A623"
                TrackType.AUDIO -> "#4CC9F0"
                TrackType.TEXT -> "#A78BFA"
                TrackType.OVERLAY -> "#34D399"
            },
            audioConfig = AudioClipConfig(waveformPeaks = defaultWaveformPeaks(seed = targetTrack.clips.size + 5))
        )
        dispatch(AddClipCommand(clip))
        _editorUi.update { it.copy(selectedClipId = clip.id) }
        showStatus("Added \"${clip.name}\" to ${targetTrack.name}.")
    }

    fun addTitleClipAtPlayhead(text: String = "OPENING SEQUENCE") {
        val proj = historyManager.currentProject
        val textTrack = proj.tracks.firstOrNull { it.type == TrackType.TEXT }
        val trackId = if (textTrack != null) {
            textTrack.id
        } else {
            val newId = UUID.randomUUID().toString()
            dispatch(AddTrackCommand(TrackType.TEXT, trackId = newId))
            newId
        }
        val clip = TimelineClip(
            trackId = trackId,
            name = text.take(24),
            sourceDurationMs = 4000L,
            timelineStartMs = _editorUi.value.playheadMs,
            trimInMs = 0L,
            trimOutMs = 4000L,
            accentHex = "#A78BFA",
            textOverlay = TextOverlayConfig(text = text)
        )
        dispatch(AddClipCommand(clip))
        _editorUi.update { it.copy(selectedClipId = clip.id) }
    }

    fun selectClip(clipId: String?) {
        _editorUi.update { it.copy(selectedClipId = clipId) }
    }

    fun setActiveTool(tool: EditToolMode) {
        _editorUi.update { it.copy(activeTool = tool) }
    }

    fun setZoomScale(scale: Float) {
        _editorUi.update { it.copy(zoomScale = scale.coerceIn(0.4f, 4.0f)) }
    }

    fun scrubTo(timeMs: Long) {
        val maxMs = historyManager.currentProject.totalDurationMs
        _editorUi.update { it.copy(playheadMs = timeMs.coerceIn(0L, maxMs)) }
    }

    fun stepFrames(frameDelta: Int) {
        val fps = historyManager.currentProject.fps.coerceAtLeast(1)
        val deltaMs = (frameDelta * 1000L) / fps
        scrubTo(_editorUi.value.playheadMs + deltaMs)
    }

    fun togglePlayPause() {
        if (_editorUi.value.isPlaying) {
            pausePlayback()
        } else {
            startPlayback(1f)
        }
    }

    fun shuttleSpeed(speed: Float) {
        if (speed == 0f) pausePlayback() else startPlayback(speed)
    }

    private fun startPlayback(speed: Float) {
        playbackJob?.cancel()
        _editorUi.update { it.copy(isPlaying = true, playbackSpeed = speed) }
        playbackJob = viewModelScope.launch {
            val tickMs = 33L // smooth ~30-60Hz UI scrub cadence
            while (isActive) {
                delay(tickMs)
                val maxMs = historyManager.currentProject.totalDurationMs
                val next = _editorUi.value.playheadMs + (tickMs * speed).toLong()
                if (next >= maxMs || next < 0L) {
                    _editorUi.update { it.copy(playheadMs = next.coerceIn(0L, maxMs), isPlaying = false) }
                    break
                } else {
                    _editorUi.update { it.copy(playheadMs = next) }
                }
            }
        }
    }

    fun pausePlayback() {
        playbackJob?.cancel()
        _editorUi.update { it.copy(isPlaying = false, playbackSpeed = 1f) }
    }

    fun splitSelectedAtPlayhead() {
        val clipId = _editorUi.value.selectedClipId ?: return
        dispatch(SplitClipCommand(clipId, _editorUi.value.playheadMs))
    }

    fun rippleDeleteSelected() {
        val clipId = _editorUi.value.selectedClipId ?: return
        dispatch(RippleDeleteClipCommand(clipId))
        _editorUi.update { it.copy(selectedClipId = null) }
    }

    fun trimSelectedBy(deltaInMs: Long, deltaOutMs: Long) {
        val clip = findSelectedClip() ?: return
        dispatch(TrimClipCommand(clip.id, clip.trimInMs + deltaInMs, clip.trimOutMs + deltaOutMs))
    }

    fun slipSelectedBy(deltaSourceMs: Long) {
        val clip = findSelectedClip() ?: return
        dispatch(SlipClipCommand(clip.id, deltaSourceMs))
    }

    fun slideSelectedBy(deltaTimelineMs: Long) {
        val clip = findSelectedClip() ?: return
        dispatch(SlideClipCommand(clip.id, deltaTimelineMs))
    }

    fun rollSelectedBy(deltaMs: Long) {
        val clip = findSelectedClip() ?: return
        dispatch(RollEditCommand(clip.id, deltaMs))
    }

    fun upsertKeyframeOnSelected(keyframe: ClipKeyframe) {
        val clip = findSelectedClip() ?: return
        dispatch(UpsertKeyframeCommand(clip.id, keyframe))
    }

    fun updateColorGradeOnSelected(grade: ColorGradeConfig) {
        val clip = findSelectedClip() ?: return
        dispatch(UpdateColorGradeCommand(clip.id, grade))
    }

    fun importCubeLutToSelected(uri: Uri, fileName: String) {
        val clip = findSelectedClip() ?: return
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Cannot read .cube file")
                }
                val parsed = CubeLutParser.parse(raw, fileName)
                dispatch(
                    UpdateColorGradeCommand(
                        clip.id,
                        clip.colorGrade.copy(
                            lutName = "${parsed.title} (${parsed.size}³)",
                            lutIntensity = 0.85f,
                            lutSampleRgb = parsed.sampleRgbBias
                        )
                    )
                )
                showStatus("Applied 3D LUT \"${parsed.title}\".")
            }.onFailure { err ->
                showStatus("LUT parse failed: ${err.localizedMessage}")
            }
        }
    }

    fun updateEffectsOnSelected(effects: EffectsConfig) {
        val clip = findSelectedClip() ?: return
        dispatch(UpdateEffectsCommand(clip.id, effects))
    }

    fun updateSpeedOnSelected(speed: SpeedConfig) {
        val clip = findSelectedClip() ?: return
        dispatch(UpdateSpeedCommand(clip.id, speed))
    }

    fun updateTransitionOnSelected(isIncoming: Boolean, transition: TransitionConfig) {
        val clip = findSelectedClip() ?: return
        dispatch(UpdateTransitionCommand(clip.id, isIncoming, transition))
    }

    fun updateTextOnSelected(textOverlay: TextOverlayConfig) {
        val clip = findSelectedClip() ?: return
        dispatch(UpdateTextOverlayCommand(clip.id, textOverlay))
    }

    fun updateAudioOnSelected(audioConfig: AudioClipConfig) {
        val clip = findSelectedClip() ?: return
        dispatch(UpdateAudioConfigCommand(clip.id, audioConfig))
    }

    fun detectBeatsAndOptionalAutoCut(autoCutVideo: Boolean) {
        val proj = historyManager.currentProject
        val audioClip = proj.tracks
            .filter { it.type == TrackType.AUDIO }
            .flatMap { it.clips }
            .firstOrNull()
            ?: findSelectedClip()
        val peaks = audioClip?.audioConfig?.waveformPeaks ?: defaultWaveformPeaks()
        val startMs = audioClip?.timelineStartMs ?: 0L
        val durMs = audioClip?.effectiveDurationMs ?: proj.totalDurationMs
        val markers = AudioBeatDetector.detectBeats(peaks, startMs, durMs)
        dispatch(SetBeatMarkersCommand(markers))
        if (autoCutVideo) {
            proj.tracks.firstOrNull { it.type == TrackType.VIDEO }?.let { vTrack ->
                dispatch(AutoCutToBeatsCommand(vTrack.id))
            }
            showStatus("Detected ${markers.size} beats and auto-cut V1.")
        } else {
            showStatus("Detected ${markers.size} beat markers on timeline.")
        }
    }

    fun upsertCaptionCue(cue: CaptionCue) = dispatch(UpsertCaptionCueCommand(cue))
    fun deleteCaptionCue(cueId: String) = dispatch(DeleteCaptionCueCommand(cueId))

    fun toggleBeforeAfterSplit() {
        _editorUi.update { it.copy(splitBeforeAfterEnabled = !it.splitBeforeAfterEnabled) }
    }

    fun setBeforeAfterPosition(pos: Float) {
        _editorUi.update { it.copy(splitBeforeAfterPosition = pos.coerceIn(0.05f, 0.95f)) }
    }

    fun updateProjectSettings(
        name: String? = null,
        fps: Int? = null,
        aspectRatio: AspectRatio? = null,
        resolution: ResolutionPreset? = null,
        cinematicMotionBlur: Boolean? = null,
        filmLookPreset: FilmLookPreset? = null
    ) {
        dispatch(UpdateProjectSettingsCommand(name, fps, aspectRatio, resolution, cinematicMotionBlur, filmLookPreset))
    }

    fun addContinuityCharacter(name: String, traits: String, wardrobe: String) {
        val bible = historyManager.currentProject.continuityBible
        dispatch(
            UpdateContinuityBibleCommand(
                bible.copy(characters = bible.characters + ContinuityCharacter(name = name, visualTraits = traits, wardrobe = wardrobe))
            )
        )
    }

    fun addContinuityLocation(name: String, lighting: String, notes: String) {
        val bible = historyManager.currentProject.continuityBible
        dispatch(
            UpdateContinuityBibleCommand(
                bible.copy(locations = bible.locations + ContinuityLocation(name = name, lightingAndMood = lighting, architecturalNotes = notes))
            )
        )
    }

    fun updateGlobalStyleNotes(notes: String) {
        val bible = historyManager.currentProject.continuityBible
        dispatch(UpdateContinuityBibleCommand(bible.copy(globalStyleNotes = notes)))
    }

    fun findSelectedClip(): TimelineClip? {
        val id = _editorUi.value.selectedClipId ?: return null
        return historyManager.currentProject.tracks.flatMap { it.clips }.firstOrNull { it.id == id }
    }

    // --- AI Generation Studio, Gemini Prompt Assistant & Batch Queue ---

    fun updateGeneratorForm(transform: (GeneratorFormState) -> GeneratorFormState) {
        _generatorForm.update(transform)
    }

    fun evaluateCurrentSafety(): SafetyCheckResult {
        val f = _generatorForm.value
        return PromptSafetyGuardrail.evaluateLocal(f.prompt, f.negativePrompt)
    }

    fun estimateCurrentCost(): CostEstimate {
        val form = _generatorForm.value
        val provider = providerRegistry.byId(form.selectedProviderId)
        return provider.estimateCost(form.toRequest())
    }

    fun setFaceConsentForCurrentMedia(granted: Boolean) {
        val uri = _generatorForm.value.referenceMediaUri ?: return
        faceConsentStore.setConsent(uri, granted)
    }

    fun expandPromptWithGemini() {
        val form = _generatorForm.value
        if (form.keepOriginalPrompt) {
            showStatus("Keep Original Prompt is enabled — prompt left unchanged.")
            return
        }
        if (form.prompt.isBlank()) {
            _promptExpandState.value = PromptExpandUiState.Error("Enter a short scene idea before expanding with Gemini.")
            return
        }
        val safety = evaluateCurrentSafety()
        if (safety.verdict == SafetyVerdict.BLOCK_PUBLIC_FIGURE_ABUSE) {
            _promptExpandState.value = PromptExpandUiState.Error(safety.reason)
            return
        }

        viewModelScope.launch {
            _promptExpandState.value = PromptExpandUiState.Loading
            try {
                val result = geminiAssistant.expandShotPrompt(
                    shortPrompt = form.prompt,
                    style = form.stylePreset,
                    shotTemplate = form.shotTemplate,
                    cameraControl = form.cameraControl,
                    continuityBible = historyManager.currentProject.continuityBible
                )
                _promptExpandState.value = PromptExpandUiState.Success(result)
                _generatorForm.update {
                    it.copy(
                        prompt = result.expandedPrompt,
                        negativePrompt = result.suggestedNegativePrompt.ifBlank { it.negativePrompt }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini prompt expansion failed", e)
                _promptExpandState.value = PromptExpandUiState.Error(
                    e.localizedMessage ?: "Prompt expansion failed. Check connection and try again."
                )
            }
        }
    }

    fun suggestContinuityShotWithGemini() {
        val sceneGoal = _generatorForm.value.prompt.ifBlank { "Continue the narrative into the next dramatic beat" }
        viewModelScope.launch {
            _promptExpandState.value = PromptExpandUiState.Loading
            try {
                val (nextPrompt, notes) = geminiAssistant.suggestContinuityFollowUp(
                    sceneGoal = sceneGoal,
                    continuityBible = historyManager.currentProject.continuityBible
                )
                _generatorForm.update { it.copy(prompt = nextPrompt) }
                _promptExpandState.value = PromptExpandUiState.Idle
                showStatus("Continuity shot drafted: $notes")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Continuity suggestion failed", e)
                _promptExpandState.value = PromptExpandUiState.Error(e.localizedMessage ?: "Continuity helper failed.")
            }
        }
    }

    fun enqueueGenerationJob() {
        val form = _generatorForm.value
        if (form.prompt.isBlank()) {
            showStatus("Enter a scene prompt first.")
            return
        }
        val safety = evaluateCurrentSafety()
        if (safety.verdict == SafetyVerdict.BLOCK_PUBLIC_FIGURE_ABUSE) {
            showStatus(safety.reason)
            return
        }
        if (form.referenceMediaUri != null && form.referenceContainsRealPerson && !faceConsentStore.hasConsent(form.referenceMediaUri)) {
            showStatus("Please confirm the session-only face consent checkbox before submitting an image with a real person.")
            return
        }

        val provider = providerRegistry.byId(form.selectedProviderId)
        val req = form.toRequest()
        val estimate = provider.estimateCost(req)
        val jobId = UUID.randomUUID().toString()
        val reqJson = JSONObject().apply {
            put("providerId", req.providerId)
            put("mode", req.mode.name)
            put("prompt", req.prompt)
            put("negativePrompt", req.negativePrompt)
            put("resolution", req.resolution.name)
            put("aspectRatio", req.aspectRatio.name)
            put("durationSec", req.durationSec)
            put("fps", req.fps)
            req.seed?.let { put("seed", it) }
        }.toString()

        val entity = GenerationJobEntity(
            id = jobId,
            projectId = historyManager.currentProject.id,
            providerId = provider.capabilities.id,
            mode = req.mode.name,
            prompt = req.prompt,
            status = "QUEUED",
            progress = 0.05f,
            priority = 10,
            estimatedCostUsd = estimate.estimatedUsd,
            requestJson = reqJson
        )

        viewModelScope.launch {
            repository.upsertGenerationJob(entity)
            runGenerationWorker(entity, req)
        }
    }

    private fun runGenerationWorker(entity: GenerationJobEntity, req: VideoGenerationRequest) {
        activeGenJobs[entity.id]?.cancel()
        activeGenJobs[entity.id] = viewModelScope.launch {
            val provider = providerRegistry.byId(entity.providerId)
            val apiKey = secretVault.getKey(provider.capabilities.id)
            val localUrl = appPreferences.value.localServerUrl
            repository.upsertGenerationJob(entity.copy(status = "RUNNING", progress = 0.15f, errorMessage = null))

            try {
                val submitted = provider.submitJob(req, apiKey, endpointOverride = if (provider.capabilities.isLocal) localUrl else null)
                var current = submitted
                repository.upsertGenerationJob(
                    entity.copy(status = "RUNNING", progress = current.progress, remoteJobId = current.remoteJobId)
                )

                var pollAttempts = 0
                while (current.state == RemoteJobState.QUEUED || current.state == RemoteJobState.PROCESSING) {
                    delay(4_000L)
                    pollAttempts++
                    current = provider.pollStatus(current.remoteJobId, apiKey, if (provider.capabilities.isLocal) localUrl else null)
                    repository.upsertGenerationJob(
                        entity.copy(
                            status = if (current.state == RemoteJobState.SUCCEEDED) "COMPLETED" else "RUNNING",
                            progress = current.progress,
                            remoteJobId = current.remoteJobId,
                            outputMediaUri = current.outputVideoUrl
                        )
                    )
                    if (pollAttempts >= 40) break
                }

                if (current.state == RemoteJobState.SUCCEEDED) {
                    repository.upsertGenerationJob(
                        entity.copy(
                            status = "COMPLETED",
                            progress = 1f,
                            remoteJobId = current.remoteJobId,
                            outputMediaUri = current.outputVideoUrl
                        )
                    )
                    showStatus("${provider.capabilities.displayName} generation completed.")
                } else if (current.state == RemoteJobState.FAILED) {
                    repository.upsertGenerationJob(
                        entity.copy(status = "FAILED", errorMessage = current.message ?: "Provider reported failure.")
                    )
                }
            } catch (e: CancellationException) {
                repository.upsertGenerationJob(entity.copy(status = "CANCELLED", errorMessage = "Cancelled by user"))
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Provider generation failed for ${entity.providerId}", e)
                repository.upsertGenerationJob(
                    entity.copy(
                        status = "FAILED",
                        progress = 0f,
                        errorMessage = e.localizedMessage ?: "Provider request failed."
                    )
                )
            }
        }
    }

    fun cancelGenerationJob(job: GenerationJobEntity) {
        activeGenJobs[job.id]?.cancel()
        viewModelScope.launch {
            repository.upsertGenerationJob(job.copy(status = "CANCELLED", errorMessage = "Cancelled"))
        }
    }

    fun retryGenerationJob(job: GenerationJobEntity) {
        val form = _generatorForm.value.copy(
            selectedProviderId = job.providerId,
            prompt = job.prompt
        )
        viewModelScope.launch {
            runGenerationWorker(job.copy(status = "QUEUED", progress = 0f, errorMessage = null), form.toRequest())
        }
    }

    fun bumpGenerationPriority(job: GenerationJobEntity, delta: Int) {
        viewModelScope.launch {
            repository.updateGenerationPriority(job.id, (job.priority + delta).coerceIn(0, 100))
        }
    }

    fun insertCompletedGenerationToTimeline(job: GenerationJobEntity) {
        val proj = historyManager.currentProject
        val track = proj.tracks.firstOrNull { it.type == TrackType.VIDEO } ?: return
        val startMs = track.clips.maxOfOrNull { it.timelineEndMs } ?: 0L
        val provider = providerRegistry.byId(job.providerId)
        val clip = TimelineClip(
            trackId = track.id,
            name = job.prompt.take(28).ifBlank { "AI Shot" },
            mediaUri = job.outputMediaUri,
            isAiGenerated = true,
            sourceDurationMs = 5000L,
            timelineStartMs = startMs,
            trimInMs = 0L,
            trimOutMs = 5000L,
            accentHex = "#F5A623",
            provenance = C2paClipProvenance(
                providerId = provider.capabilities.id,
                modelName = provider.capabilities.defaultModelName,
                promptSha256 = _generatorForm.value.copy(prompt = job.prompt).toRequest().promptSha256(),
                createdAtIso = C2paProvenanceBuilder.isoUtcNow()
            )
        )
        dispatch(AddClipCommand(clip))
        _editorUi.update { it.copy(selectedClipId = clip.id) }
        showStatus("Inserted AI shot onto ${track.name} with C2PA provenance.")
    }

    // --- Export Render Queue ---

    fun enqueueExport(format: ExportFormat, preset: SocialExportPreset, includeVisibleAiLabel: Boolean) {
        val proj = historyManager.currentProject
        val jobId = UUID.randomUUID().toString()
        val initial = RenderJobEntity(
            id = jobId,
            projectId = proj.id,
            projectName = proj.name,
            formatLabel = format.label,
            presetLabel = preset.label,
            status = "QUEUED",
            progress = 0f,
            hardwareAccelerated = _hardwareReport.value.h264HardwareAvailable,
            includesAiLabel = includeVisibleAiLabel
        )
        activeRenderJobs[jobId] = viewModelScope.launch {
            repository.upsertRenderJob(initial.copy(status = "ENCODING", progress = 0.05f))
            try {
                val result = exportEngine.exportProject(
                    project = proj,
                    request = ExportRequest(
                        format = format,
                        preset = preset,
                        includeVisibleAiLabel = includeVisibleAiLabel,
                        includeC2paCredentials = true,
                        saveToGallery = true
                    ),
                    outputDir = cacheManager.exportsDir,
                    onProgress = { p ->
                        viewModelScope.launch {
                            repository.upsertRenderJob(initial.copy(status = "ENCODING", progress = p))
                        }
                    }
                )
                repository.upsertRenderJob(
                    initial.copy(
                        status = "COMPLETED",
                        progress = 1f,
                        hardwareAccelerated = result.hardwareAccelerated,
                        outputFilePath = result.outputFile.absolutePath,
                        c2paManifestPath = result.c2paSidecarFile?.absolutePath
                    )
                )
                showStatus("Exported ${result.outputFile.name} with C2PA credentials.")
                refreshCacheUsage()
            } catch (e: CancellationException) {
                repository.upsertRenderJob(initial.copy(status = "CANCELLED", errorMessage = "Cancelled"))
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Render export failed", e)
                repository.upsertRenderJob(initial.copy(status = "FAILED", errorMessage = e.localizedMessage ?: "Export failed"))
            }
        }
    }

    fun cancelRenderJob(job: RenderJobEntity) {
        activeRenderJobs[job.id]?.cancel()
        viewModelScope.launch {
            repository.upsertRenderJob(job.copy(status = "CANCELLED", errorMessage = "Cancelled"))
        }
    }

    // --- Vault, Local Server Hardware Probe, Cache, Keymap & Policy Reports ---

    fun saveProviderApiKey(providerId: String, rawKey: String) {
        secretVault.saveKey(providerId, rawKey)
        showStatus("Encrypted key saved in Android Keystore.")
    }

    fun deleteProviderApiKey(providerId: String) {
        secretVault.deleteKey(providerId)
        showStatus("Removed API key from Keystore vault.")
    }

    fun saveLocalServerUrlAndProbe(url: String) {
        viewModelScope.launch {
            settingsStore.setLocalServerUrl(url)
            val token = secretVault.getKey("local_server")
            val report = providerRegistry.localServer.probeHardware(url, token)
            _localServerReport.value = report
            showStatus(report.statusMessage)
        }
    }

    fun refreshCacheUsage() {
        viewModelScope.launch {
            _cacheUsageBytes.value = cacheManager.getCacheUsageBytes()
        }
    }

    fun updateCacheLimitMb(mb: Int) {
        viewModelScope.launch {
            settingsStore.setCacheLimitMb(mb)
            cacheManager.enforceLimitMb(mb)
            _cacheUsageBytes.value = cacheManager.getCacheUsageBytes()
        }
    }

    fun clearMediaCache() {
        viewModelScope.launch {
            val freed = cacheManager.clearAllCaches()
            _cacheUsageBytes.value = cacheManager.getCacheUsageBytes()
            showStatus("Cleared ${freed / 1024} KB of local media cache.")
        }
    }

    fun setProxyPreview(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setProxyPreview(enabled) }
    }

    fun setSafeGuides(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setSafeGuides(enabled) }
    }

    fun setTelemetryOptIn(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setTelemetryOptIn(enabled) }
    }

    fun updateCustomKeymap(playPause: String, split: String, select: String, ripple: String) {
        viewModelScope.launch {
            settingsStore.updateKeymap(playPause, split, select, ripple)
            showStatus("Saved custom NLE keymap.")
        }
    }

    fun submitPolicyReport(projectRef: String, category: String, details: String) {
        if (details.isBlank()) {
            showStatus("Please include report details.")
            return
        }
        viewModelScope.launch {
            repository.submitPolicyReport(
                PolicyReportEntity(
                    id = UUID.randomUUID().toString(),
                    projectRef = projectRef.ifBlank { historyManager.currentProject.name },
                    category = category,
                    details = details.trim()
                )
            )
            showStatus("Policy report recorded locally for review.")
        }
    }
}
