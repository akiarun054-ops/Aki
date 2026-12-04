package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.export.TimelineFrameCompositor
import com.example.model.CineProject
import com.example.model.EditToolMode
import com.example.model.TimecodeFormatter
import com.example.model.TimelineClip
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoTimecodeStyle
import com.example.ui.theme.StudioSignalGreen
import com.example.ui.theme.TrackAudioAccent
import com.example.ui.theme.TrackOverlayAccent
import com.example.ui.theme.TrackTextAccent
import com.example.ui.theme.TrackVideoAccent
import com.example.ui.theme.TungstenAmber
import com.example.viewmodel.CineForgeViewModel
import com.example.viewmodel.EditorUiState

@Composable
fun TimelineEditorScreen(viewModel: CineForgeViewModel) {
    val history by viewModel.historyState.collectAsStateWithLifecycle()
    val editorUi by viewModel.editorUi.collectAsStateWithLifecycle()
    val prefs by viewModel.appPreferences.collectAsStateWithLifecycle()
    val project = history.project
    val selectedClip = remember(project, editorUi.selectedClipId) {
        project.tracks.flatMap { it.clips }.firstOrNull { it.id == editorUi.selectedClipId }
    }

    var showAddTrackMenu by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importMediaClipToTimeline(uri, "Media Clip", TrackType.VIDEO)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isExpanded = maxWidth >= 780.dp

        Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Top Editor Action Bar (Undo/Redo, Import, Title, Add Track, Proxy & Safe Guides)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { viewModel.undo() },
                    enabled = history.canUndo,
                    modifier = Modifier.testTag("undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
                IconButton(
                    onClick = { viewModel.redo() },
                    enabled = history.canRedo,
                    modifier = Modifier.testTag("redo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${history.lastActionLabel} • ${editorUi.lastAutosaveTimeLabel}",
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    modifier = Modifier.testTag("import_media_clip_button")
                ) {
                    Icon(Icons.Default.VideoLibrary, contentDescription = "Import media clip")
                }
                IconButton(
                    onClick = { viewModel.addTitleClipAtPlayhead() },
                    modifier = Modifier.testTag("add_title_clip_button")
                ) {
                    Icon(Icons.Default.Title, contentDescription = "Add title overlay")
                }
                Box {
                    IconButton(
                        onClick = { showAddTrackMenu = true },
                        modifier = Modifier.testTag("add_track_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add track")
                    }
                    DropdownMenu(expanded = showAddTrackMenu, onDismissRequest = { showAddTrackMenu = false }) {
                        TrackType.entries.forEach { t ->
                            DropdownMenuItem(
                                text = { Text("Add ${t.label} Track") },
                                onClick = {
                                    viewModel.addTrack(t)
                                    showAddTrackMenu = false
                                }
                            )
                        }
                    }
                }
            }

            if (isExpanded) {
                // Tablet / ChromeOS Canonical 3-Pane NLE Layout
                Row(
                    modifier = Modifier.weight(0.52f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PreviewMonitorPane(
                        project = project,
                        editorUi = editorUi,
                        proxyEnabled = prefs.proxyPreviewEnabled,
                        safeGuidesEnabled = prefs.safeAreaGuidesEnabled,
                        viewModel = viewModel,
                        modifier = Modifier.weight(0.58f).fillMaxHeight()
                    )
                    EditorInspectorPanel(
                        viewModel = viewModel,
                        project = project,
                        editorUi = editorUi,
                        selectedClip = selectedClip,
                        modifier = Modifier.weight(0.42f).fillMaxHeight()
                    )
                }
                TimelineTracksDock(
                    project = project,
                    editorUi = editorUi,
                    selectedClip = selectedClip,
                    viewModel = viewModel,
                    modifier = Modifier.weight(0.48f).fillMaxWidth()
                )
            } else {
                // Compact Handheld Layout: Preview + Multi-Track Timeline + Inspector
                PreviewMonitorPane(
                    project = project,
                    editorUi = editorUi,
                    proxyEnabled = prefs.proxyPreviewEnabled,
                    safeGuidesEnabled = prefs.safeAreaGuidesEnabled,
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxWidth()
                )
                TimelineTracksDock(
                    project = project,
                    editorUi = editorUi,
                    selectedClip = selectedClip,
                    viewModel = viewModel,
                    modifier = Modifier.weight(0.54f).fillMaxWidth()
                )
                EditorInspectorPanel(
                    viewModel = viewModel,
                    project = project,
                    editorUi = editorUi,
                    selectedClip = selectedClip,
                    modifier = Modifier.weight(0.46f).fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PreviewMonitorPane(
    project: CineProject,
    editorUi: EditorUiState,
    proxyEnabled: Boolean,
    safeGuidesEnabled: Boolean,
    viewModel: CineForgeViewModel,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Real-time Canvas Preview Monitor
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF07090C))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            val ratio = (project.aspectRatio.widthRatio.toFloat() / project.aspectRatio.heightRatio.toFloat()).coerceIn(0.56f, 1.85f)
            Canvas(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(ratio)
            ) {
                drawIntoCanvas { canvas ->
                    val w = size.width.toInt().coerceAtLeast(1)
                    val h = size.height.toInt().coerceAtLeast(1)
                    if (editorUi.splitBeforeAfterEnabled) {
                        val splitX = (w * editorUi.splitBeforeAfterPosition).toInt()
                        // Left: Un-graded original preview
                        val ungradedProject = project.copy(
                            tracks = project.tracks.map { t ->
                                t.copy(clips = t.clips.map { it.copy(colorGrade = com.example.model.ColorGradeConfig()) })
                            }
                        )
                        canvas.nativeCanvas.save()
                        canvas.nativeCanvas.clipRect(0, 0, splitX, h)
                        TimelineFrameCompositor.renderFrame(canvas.nativeCanvas, w, h, ungradedProject, editorUi.playheadMs, false)
                        canvas.nativeCanvas.restore()

                        // Right: Graded preview
                        canvas.nativeCanvas.save()
                        canvas.nativeCanvas.clipRect(splitX, 0, w, h)
                        TimelineFrameCompositor.renderFrame(canvas.nativeCanvas, w, h, project, editorUi.playheadMs, true)
                        canvas.nativeCanvas.restore()
                    } else {
                        TimelineFrameCompositor.renderFrame(canvas.nativeCanvas, w, h, project, editorUi.playheadMs, true)
                    }
                }

                // Split Wipe Divider Line
                if (editorUi.splitBeforeAfterEnabled) {
                    val splitPx = size.width * editorUi.splitBeforeAfterPosition
                    drawLine(
                        color = TungstenAmber,
                        start = Offset(splitPx, 0f),
                        end = Offset(splitPx, size.height),
                        strokeWidth = 3f
                    )
                }

                // Action (90%) & Title (80%) Safe Area Guides
                if (safeGuidesEnabled) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    drawRect(
                        color = CinemaCyan.copy(alpha = 0.65f),
                        topLeft = Offset(size.width * 0.05f, size.height * 0.05f),
                        size = Size(size.width * 0.90f, size.height * 0.90f),
                        style = Stroke(width = 1.5f, pathEffect = dash)
                    )
                    drawRect(
                        color = TungstenAmber.copy(alpha = 0.65f),
                        topLeft = Offset(size.width * 0.10f, size.height * 0.10f),
                        size = Size(size.width * 0.80f, size.height * 0.80f),
                        style = Stroke(width = 1.5f, pathEffect = dash)
                    )
                }
            }

            // Status Badges
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(color = Color.Black.copy(alpha = 0.72f), shape = RoundedCornerShape(4.dp)) {
                    Text(
                        text = "${project.fps}fps • ${project.aspectRatio.label}",
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (proxyEnabled) {
                    Surface(color = StudioSignalGreen.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) {
                        Text(
                            text = "PROXY 60FPS",
                            style = MonoBadgeStyle,
                            color = StudioSignalGreen,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Before/After split slider when active
        if (editorUi.splitBeforeAfterEnabled) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Before", style = MonoBadgeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = editorUi.splitBeforeAfterPosition,
                    onValueChange = { viewModel.setBeforeAfterPosition(it) },
                    valueRange = 0.05f..0.95f,
                    modifier = Modifier.weight(1f).height(28.dp)
                )
                Text("Graded", style = MonoBadgeStyle, color = MaterialTheme.colorScheme.primary)
            }
        }

        // Transport & Timecode Bar (J/K/L, Frame Step, Play/Pause, Safe Guides)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${TimecodeFormatter.format(editorUi.playheadMs, project.fps)} / ${TimecodeFormatter.format(project.totalDurationMs, project.fps)}",
                style = MonoTimecodeStyle,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("editor_timecode_text")
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.shuttleSpeed(-2f) }) {
                    Icon(Icons.Default.FastRewind, contentDescription = "Shuttle Reverse (J)")
                }
                IconButton(onClick = { viewModel.stepFrames(-1) }) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous frame")
                }
                IconButton(
                    onClick = { viewModel.togglePlayPause() },
                    modifier = Modifier.testTag("play_pause_button")
                ) {
                    Icon(
                        if (editorUi.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (editorUi.isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = { viewModel.stepFrames(+1) }) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next frame")
                }
                IconButton(onClick = { viewModel.shuttleSpeed(2f) }) {
                    Icon(Icons.Default.FastForward, contentDescription = "Shuttle Forward (L)")
                }
            }
        }
    }
}

@Composable
private fun TimelineTracksDock(
    project: CineProject,
    editorUi: EditorUiState,
    selectedClip: TimelineClip?,
    viewModel: CineForgeViewModel,
    modifier: Modifier = Modifier
) {
    val pxPerSecond = 44f * editorUi.zoomScale
    val timelineScroll = rememberScrollState()

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // NLE Edit Tool Rail (Select, Trim, Split, Ripple Delete, Slip, Slide, Roll + Zoom)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(EditToolMode.entries) { tool ->
                    FilterChip(
                        selected = editorUi.activeTool == tool,
                        onClick = { viewModel.setActiveTool(tool) },
                        label = { Text("${tool.label} (${tool.shortcutKey})", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("tool_${tool.name}")
                    )
                }
            }
            IconButton(onClick = { viewModel.setZoomScale(editorUi.zoomScale - 0.25f) }) {
                Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out timeline", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { viewModel.setZoomScale(editorUi.zoomScale + 0.25f) }) {
                Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in timeline", modifier = Modifier.size(18.dp))
            }
        }

        // Contextual Quick-Action Strip for the Selected Clip & Active Edit Mode
        if (selectedClip != null) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    OutlinedButton(
                        onClick = { viewModel.splitSelectedAtPlayhead() },
                        modifier = Modifier.height(34.dp).testTag("split_clip_button")
                    ) {
                        Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Split", style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { viewModel.rippleDeleteSelected() },
                        modifier = Modifier.height(34.dp).testTag("ripple_delete_button")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ripple Del", style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            when (editorUi.activeTool) {
                                EditToolMode.SLIP -> viewModel.slipSelectedBy(-500L)
                                EditToolMode.SLIDE -> viewModel.slideSelectedBy(-500L)
                                EditToolMode.ROLL -> viewModel.rollSelectedBy(-400L)
                                else -> viewModel.trimSelectedBy(deltaInMs = 300L, deltaOutMs = 0L)
                            }
                        },
                        modifier = Modifier.height(34.dp).testTag("edit_nudge_left_button")
                    ) {
                        Text("${editorUi.activeTool.label} -0.5s", style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            when (editorUi.activeTool) {
                                EditToolMode.SLIP -> viewModel.slipSelectedBy(+500L)
                                EditToolMode.SLIDE -> viewModel.slideSelectedBy(+500L)
                                EditToolMode.ROLL -> viewModel.rollSelectedBy(+400L)
                                else -> viewModel.trimSelectedBy(deltaInMs = 0L, deltaOutMs = -300L)
                            }
                        },
                        modifier = Modifier.height(34.dp).testTag("edit_nudge_right_button")
                    ) {
                        Text("${editorUi.activeTool.label} +0.5s", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Playhead Scrubber Slider
        Slider(
            value = editorUi.playheadMs.toFloat(),
            onValueChange = { viewModel.scrubTo(it.toLong()) },
            valueRange = 0f..project.totalDurationMs.coerceAtLeast(1000L).toFloat(),
            modifier = Modifier.fillMaxWidth().height(26.dp).testTag("timeline_scrubber_slider")
        )

        // Multi-Track Lanes
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(project.tracks, key = { it.id }) { track ->
                TimelineTrackRow(
                    track = track,
                    project = project,
                    selectedClipId = editorUi.selectedClipId,
                    playheadMs = editorUi.playheadMs,
                    pxPerSecond = pxPerSecond,
                    scrollState = timelineScroll,
                    onSelectClip = { viewModel.selectClip(it) },
                    onToggleMute = { viewModel.toggleTrackMute(track.id) },
                    onToggleLock = { viewModel.toggleTrackLock(track.id) }
                )
            }
        }
    }
}

@Composable
private fun TimelineTrackRow(
    track: TimelineTrack,
    project: CineProject,
    selectedClipId: String?,
    playheadMs: Long,
    pxPerSecond: Float,
    scrollState: androidx.compose.foundation.ScrollState,
    onSelectClip: (String) -> Unit,
    onToggleMute: () -> Unit,
    onToggleLock: () -> Unit
) {
    val trackAccent = when (track.type) {
        TrackType.VIDEO -> TrackVideoAccent
        TrackType.AUDIO -> TrackAudioAccent
        TrackType.TEXT -> TrackTextAccent
        TrackType.OVERLAY -> TrackOverlayAccent
    }
    val totalWidthDp = ((project.totalDurationMs / 1000f) * pxPerSecond).coerceAtLeast(320f).dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Track Header Controls
        Column(
            modifier = Modifier
                .width(96.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = track.name,
                style = MonoBadgeStyle,
                color = trackAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Icon(
                    imageVector = if (track.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                    contentDescription = "Mute track",
                    tint = if (track.isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp).clickable(onClick = onToggleMute)
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = if (track.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = "Lock track",
                    tint = if (track.isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp).clickable(onClick = onToggleLock)
                )
            }
        }

        // Scrollable Clip Lane + Playhead Needle + Beat Markers
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(scrollState)
        ) {
            Box(modifier = Modifier.width(totalWidthDp).fillMaxHeight()) {
                // Beat Markers
                project.beatMarkers.forEach { beat ->
                    val xDp = ((beat.timeMs / 1000f) * pxPerSecond).dp
                    Box(
                        modifier = Modifier
                            .offset(x = xDp)
                            .width(1.5.dp)
                            .fillMaxHeight()
                            .background(CinemaCyan.copy(alpha = 0.45f))
                    )
                }

                // Clips
                track.clips.forEach { clip ->
                    val startDp = ((clip.timelineStartMs / 1000f) * pxPerSecond).dp
                    val widthDp = ((clip.effectiveDurationMs / 1000f) * pxPerSecond).coerceAtLeast(48f).dp
                    val isSelected = clip.id == selectedClipId
                    Box(
                        modifier = Modifier
                            .offset(x = startDp, y = 4.dp)
                            .width(widthDp)
                            .height(46.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(trackAccent.copy(alpha = if (isSelected) 0.34f else 0.18f))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) TungstenAmber else trackAccent.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { onSelectClip(clip.id) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                            .testTag("timeline_clip_${clip.id}")
                    ) {
                        // Audio waveform bars for audio/video clips
                        if (track.type == TrackType.AUDIO || track.type == TrackType.VIDEO) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val peaks = clip.audioConfig.waveformPeaks
                                if (peaks.isNotEmpty()) {
                                    val barW = size.width / peaks.size
                                    peaks.forEachIndexed { idx, amp ->
                                        val h = size.height * 0.55f * amp
                                        drawLine(
                                            color = trackAccent.copy(alpha = 0.35f),
                                            start = Offset(idx * barW, size.height),
                                            end = Offset(idx * barW, size.height - h),
                                            strokeWidth = (barW * 0.5f).coerceAtLeast(1.5f)
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = clip.name,
                                style = MonoBadgeStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (clip.isAiGenerated) {
                                    Text("AI", style = MonoBadgeStyle, color = TungstenAmber)
                                }
                                if (clip.keyframes.isNotEmpty()) {
                                    Text("◆${clip.keyframes.size}", style = MonoBadgeStyle, color = CinemaCyan)
                                }
                                if (clip.speedConfig.rate != 1f) {
                                    Text("${"%.1f".format(clip.speedConfig.rate)}x", style = MonoBadgeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                // Magnetic Playhead Needle
                val playheadDp = ((playheadMs / 1000f) * pxPerSecond).dp
                Box(
                    modifier = Modifier
                        .offset(x = playheadDp)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(TungstenAmber)
                )
            }
        }
    }
}
