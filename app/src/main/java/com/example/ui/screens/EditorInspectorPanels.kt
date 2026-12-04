package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.export.TimelineFrameCompositor
import com.example.model.CaptionCue
import com.example.model.CineProject
import com.example.model.ClipKeyframe
import com.example.model.FilmLookPreset
import com.example.model.MaskShape
import com.example.model.SpeedRampPoint
import com.example.model.TextAnimation
import com.example.model.TextOverlayConfig
import com.example.model.TextTemplate
import com.example.model.TimecodeFormatter
import com.example.model.TimelineClip
import com.example.model.TitleFontChoice
import com.example.model.TransitionType
import com.example.ui.theme.MonoBadgeStyle
import com.example.viewmodel.CineForgeViewModel
import com.example.viewmodel.EditorUiState

@Composable
fun EditorInspectorPanel(
    viewModel: CineForgeViewModel,
    project: CineProject,
    editorUi: EditorUiState,
    selectedClip: TimelineClip?,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Transform", "Color & LUT", "FX & Mask", "Speed & Trans", "Text & Subs", "Audio & Beats")

    val lutPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importCubeLutToSelected(uri, uri.lastPathSegment ?: "Cinema.cube")
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 8.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("inspector_tab_$idx")
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> TransformKeyframeInspector(viewModel, editorUi, selectedClip)
                    1 -> ColorLutInspector(viewModel, project, editorUi, selectedClip) {
                        lutPicker.launch(arrayOf("*/*"))
                    }
                    2 -> EffectsMaskInspector(viewModel, selectedClip)
                    3 -> SpeedTransitionInspector(viewModel, selectedClip)
                    4 -> TextAndCaptionsInspector(viewModel, project, editorUi, selectedClip)
                    5 -> AudioBeatsInspector(viewModel, project, selectedClip)
                }
            }
        }
    }
}

@Composable
private fun TransformKeyframeInspector(
    viewModel: CineForgeViewModel,
    editorUi: EditorUiState,
    clip: TimelineClip?
) {
    if (clip == null) {
        Text("Select a clip on the timeline to edit keyframes and transforms.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val localOffsetMs = (editorUi.playheadMs - clip.timelineStartMs).coerceIn(0L, clip.effectiveDurationMs)
    val interpolated = TimelineFrameCompositor.interpolateKeyframe(clip, localOffsetMs)

    var posX by remember(clip.id, localOffsetMs) { mutableFloatStateOf(interpolated.positionX) }
    var posY by remember(clip.id, localOffsetMs) { mutableFloatStateOf(interpolated.positionY) }
    var scale by remember(clip.id, localOffsetMs) { mutableFloatStateOf(interpolated.scale) }
    var rotation by remember(clip.id, localOffsetMs) { mutableFloatStateOf(interpolated.rotationDeg) }
    var opacity by remember(clip.id, localOffsetMs) { mutableFloatStateOf(interpolated.opacity) }
    var volume by remember(clip.id, localOffsetMs) { mutableFloatStateOf(interpolated.volume) }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Keyframes (${clip.keyframes.size}) • ${TimecodeFormatter.format(localOffsetMs)}", style = MonoBadgeStyle, color = MaterialTheme.colorScheme.primary)
        Button(
            onClick = {
                viewModel.upsertKeyframeOnSelected(
                    ClipKeyframe(
                        timeOffsetMs = localOffsetMs,
                        positionX = posX,
                        positionY = posY,
                        scale = scale,
                        rotationDeg = rotation,
                        opacity = opacity,
                        volume = volume
                    )
                )
            },
            modifier = Modifier.testTag("add_keyframe_button")
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Keyframe")
        }
    }

    LabeledSlider("Position X", posX, -1f..1f, "%.2f".format(posX)) { posX = it }
    LabeledSlider("Position Y", posY, -1f..1f, "%.2f".format(posY)) { posY = it }
    LabeledSlider("Scale", scale, 0.25f..3.0f, "${(scale * 100).toInt()}%") { scale = it }
    LabeledSlider("Rotation", rotation, -180f..180f, "${rotation.toInt()}°") { rotation = it }
    LabeledSlider("Opacity", opacity, 0f..1f, "${(opacity * 100).toInt()}%") { opacity = it }
    LabeledSlider("Keyframed Volume", volume, 0f..2f, "${(volume * 100).toInt()}%") { volume = it }
}

@Composable
private fun ColorLutInspector(
    viewModel: CineForgeViewModel,
    project: CineProject,
    editorUi: EditorUiState,
    clip: TimelineClip?,
    onImportLut: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Film Look & Split Compare", style = MaterialTheme.typography.titleSmall)
        OutlinedButton(
            onClick = { viewModel.toggleBeforeAfterSplit() },
            modifier = Modifier.testTag("toggle_before_after_button")
        ) {
            Text(if (editorUi.splitBeforeAfterEnabled) "Split: ON" else "Split: OFF")
        }
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(FilmLookPreset.entries) { preset ->
            FilterChip(
                selected = project.filmLookPreset == preset,
                onClick = { viewModel.updateProjectSettings(filmLookPreset = preset) },
                label = { Text(preset.label) }
            )
        }
    }

    if (clip == null) {
        Text("Select a video clip to grade exposure, curves, and .cube LUTs.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    val g = clip.colorGrade
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("3D LUT: ${g.lutName ?: "None loaded"}", style = MonoBadgeStyle, color = MaterialTheme.colorScheme.secondary)
        OutlinedButton(onClick = onImportLut, modifier = Modifier.testTag("import_cube_lut_button")) {
            Icon(Icons.Default.Palette, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Import .cube")
        }
    }

    LabeledSlider("Exposure", g.exposure, -2f..2f, "%+.2f EV".format(g.exposure)) {
        viewModel.updateColorGradeOnSelected(g.copy(exposure = it))
    }
    LabeledSlider("Contrast", g.contrast, 0.5f..2.0f, "%.2f".format(g.contrast)) {
        viewModel.updateColorGradeOnSelected(g.copy(contrast = it))
    }
    LabeledSlider("Saturation", g.saturation, 0f..2.0f, "%.2f".format(g.saturation)) {
        viewModel.updateColorGradeOnSelected(g.copy(saturation = it))
    }
    LabeledSlider("Temperature", g.temperature, -1f..1f, "%+.2f".format(g.temperature)) {
        viewModel.updateColorGradeOnSelected(g.copy(temperature = it))
    }
    LabeledSlider("Tint", g.tint, -1f..1f, "%+.2f".format(g.tint)) {
        viewModel.updateColorGradeOnSelected(g.copy(tint = it))
    }
    LabeledSlider("Tone Curve: Shadows", g.curveShadows, -0.5f..0.5f, "%+.2f".format(g.curveShadows)) {
        viewModel.updateColorGradeOnSelected(g.copy(curveShadows = it))
    }
    LabeledSlider("Tone Curve: Midtones", g.curveMidtones, -0.5f..0.5f, "%+.2f".format(g.curveMidtones)) {
        viewModel.updateColorGradeOnSelected(g.copy(curveMidtones = it))
    }
    LabeledSlider("Tone Curve: Highlights", g.curveHighlights, -0.5f..0.5f, "%+.2f".format(g.curveHighlights)) {
        viewModel.updateColorGradeOnSelected(g.copy(curveHighlights = it))
    }
    LabeledSlider("Vignette", g.vignette, 0f..1f, "${(g.vignette * 100).toInt()}%") {
        viewModel.updateColorGradeOnSelected(g.copy(vignette = it))
    }
}

@Composable
private fun EffectsMaskInspector(viewModel: CineForgeViewModel, clip: TimelineClip?) {
    if (clip == null) {
        Text("Select a clip to apply filters, chroma key, or masking.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val fx = clip.effects
    LabeledSlider("Gaussian Blur", fx.blur, 0f..1f, "${(fx.blur * 100).toInt()}%") {
        viewModel.updateEffectsOnSelected(fx.copy(blur = it))
    }
    LabeledSlider("Sharpen", fx.sharpen, 0f..1f, "${(fx.sharpen * 100).toInt()}%") {
        viewModel.updateEffectsOnSelected(fx.copy(sharpen = it))
    }
    LabeledSlider("35mm Film Grain", fx.filmGrain, 0f..1f, "${(fx.filmGrain * 100).toInt()}%") {
        viewModel.updateEffectsOnSelected(fx.copy(filmGrain = it))
    }
    LabeledSlider("Chromatic Aberration", fx.chromaticAberration, 0f..1f, "${(fx.chromaticAberration * 100).toInt()}%") {
        viewModel.updateEffectsOnSelected(fx.copy(chromaticAberration = it))
    }
    LabeledSlider("Optical Stabilization", fx.stabilization, 0f..1f, "${(fx.stabilization * 100).toInt()}%") {
        viewModel.updateEffectsOnSelected(fx.copy(stabilization = it))
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("AI Subject Background Removal", style = MaterialTheme.typography.bodySmall)
        Switch(
            checked = fx.backgroundRemoval,
            onCheckedChange = { viewModel.updateEffectsOnSelected(fx.copy(backgroundRemoval = it)) }
        )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Chroma Key (Green Screen)", style = MaterialTheme.typography.bodySmall)
        Switch(
            checked = fx.chromaKeyEnabled,
            onCheckedChange = { viewModel.updateEffectsOnSelected(fx.copy(chromaKeyEnabled = it)) },
            modifier = Modifier.testTag("chroma_key_switch")
        )
    }
    if (fx.chromaKeyEnabled) {
        LabeledSlider("Chroma Tolerance", fx.chromaKeyTolerance, 0.05f..0.8f, "${(fx.chromaKeyTolerance * 100).toInt()}%") {
            viewModel.updateEffectsOnSelected(fx.copy(chromaKeyTolerance = it))
        }
    }

    Text("Mask Shape", style = MaterialTheme.typography.labelLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(MaskShape.entries) { shape ->
            FilterChip(
                selected = fx.maskShape == shape,
                onClick = { viewModel.updateEffectsOnSelected(fx.copy(maskShape = shape)) },
                label = { Text(shape.label) }
            )
        }
    }
}

@Composable
private fun SpeedTransitionInspector(viewModel: CineForgeViewModel, clip: TimelineClip?) {
    if (clip == null) {
        Text("Select a clip to adjust speed, reverse, freeze frame, or transitions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val sp = clip.speedConfig
    LabeledSlider("Constant Speed", sp.rate, 0.25f..4.0f, "%.2fx".format(sp.rate)) {
        viewModel.updateSpeedOnSelected(sp.copy(rate = it))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = sp.isReversed,
            onClick = { viewModel.updateSpeedOnSelected(sp.copy(isReversed = !sp.isReversed)) },
            label = { Text("Reverse") }
        )
        FilterChip(
            selected = sp.freezeFrameAtMs != null,
            onClick = {
                val target = if (sp.freezeFrameAtMs == null) clip.effectiveDurationMs / 2 else null
                viewModel.updateSpeedOnSelected(sp.copy(freezeFrameAtMs = target))
            },
            label = { Text("Freeze Frame") }
        )
        FilterChip(
            selected = sp.rampPoints.isNotEmpty(),
            onClick = {
                val ramp = if (sp.rampPoints.isEmpty()) {
                    listOf(SpeedRampPoint(0f, 1f), SpeedRampPoint(0.45f, 0.35f), SpeedRampPoint(1f, 2.0f))
                } else {
                    emptyList()
                }
                viewModel.updateSpeedOnSelected(sp.copy(rampPoints = ramp))
            },
            label = { Text("Hero Speed Ramp") }
        )
    }

    Text("Incoming Transition (${clip.transitionIn.durationMs}ms)", style = MaterialTheme.typography.labelLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(TransitionType.entries) { type ->
            FilterChip(
                selected = clip.transitionIn.type == type,
                onClick = { viewModel.updateTransitionOnSelected(true, clip.transitionIn.copy(type = type)) },
                label = { Text(type.label) }
            )
        }
    }
    Text("Outgoing Transition", style = MaterialTheme.typography.labelLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(TransitionType.entries) { type ->
            FilterChip(
                selected = clip.transitionOut.type == type,
                onClick = { viewModel.updateTransitionOnSelected(false, clip.transitionOut.copy(type = type)) },
                label = { Text(type.label) }
            )
        }
    }
}

@Composable
private fun TextAndCaptionsInspector(
    viewModel: CineForgeViewModel,
    project: CineProject,
    editorUi: EditorUiState,
    clip: TimelineClip?
) {
    if (clip?.textOverlay != null) {
        val overlay = clip.textOverlay
        var textValue by remember(clip.id) { mutableStateOf(overlay.text) }
        OutlinedTextField(
            value = textValue,
            onValueChange = {
                textValue = it
                viewModel.updateTextOnSelected(overlay.copy(text = it))
            },
            label = { Text("Title Text") },
            modifier = Modifier.fillMaxWidth()
        )
        Text("Title Template", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(TextTemplate.entries) { tmpl ->
                FilterChip(
                    selected = overlay.template == tmpl,
                    onClick = { viewModel.updateTextOnSelected(overlay.copy(template = tmpl)) },
                    label = { Text(tmpl.label) }
                )
            }
        }
        Text("Animation & Font", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(TextAnimation.entries) { anim ->
                FilterChip(
                    selected = overlay.animation == anim,
                    onClick = { viewModel.updateTextOnSelected(overlay.copy(animation = anim)) },
                    label = { Text(anim.label) }
                )
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(TitleFontChoice.entries) { font ->
                FilterChip(
                    selected = overlay.fontChoice == font,
                    onClick = { viewModel.updateTextOnSelected(overlay.copy(fontChoice = font)) },
                    label = { Text(font.label) }
                )
            }
        }
    } else {
        OutlinedButton(onClick = { viewModel.addTitleClipAtPlayhead() }) {
            Text("Add Animated Title Clip at Playhead")
        }
    }

    // Editable Auto-Captions / Subtitles
    var newCaptionText by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Subtitles, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
        Spacer(Modifier.width(6.dp))
        Text("Editable Subtitles (${project.captions.size})", style = MaterialTheme.typography.titleSmall)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = newCaptionText,
            onValueChange = { newCaptionText = it },
            label = { Text("Subtitle cue at playhead") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("caption_input")
        )
        Button(
            onClick = {
                if (newCaptionText.isNotBlank()) {
                    viewModel.upsertCaptionCue(
                        CaptionCue(
                            startMs = editorUi.playheadMs,
                            endMs = editorUi.playheadMs + 2500L,
                            text = newCaptionText.trim()
                        )
                    )
                    newCaptionText = ""
                }
            },
            modifier = Modifier.testTag("add_caption_button")
        ) {
            Text("Add")
        }
    }
    project.captions.forEach { cue ->
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${TimecodeFormatter.format(cue.startMs, project.fps)} → ${TimecodeFormatter.format(cue.endMs, project.fps)}",
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(cue.text, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { viewModel.deleteCaptionCue(cue.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete caption")
                }
            }
        }
    }
}

@Composable
private fun AudioBeatsInspector(
    viewModel: CineForgeViewModel,
    project: CineProject,
    clip: TimelineClip?
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
        Text("Beat Markers (${project.beatMarkers.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { viewModel.detectBeatsAndOptionalAutoCut(autoCutVideo = false) },
            modifier = Modifier.weight(1f).testTag("detect_beats_button")
        ) {
            Text("Detect Beats")
        }
        Button(
            onClick = { viewModel.detectBeatsAndOptionalAutoCut(autoCutVideo = true) },
            modifier = Modifier.weight(1f).testTag("auto_cut_beats_button")
        ) {
            Text("Auto-Cut to Music")
        }
    }

    if (clip != null) {
        val audio = clip.audioConfig
        LabeledSlider("Clip Volume", audio.volume, 0f..2f, "${(audio.volume * 100).toInt()}%") {
            viewModel.updateAudioOnSelected(audio.copy(volume = it))
        }
        LabeledSlider("Fade In", audio.fadeInMs.toFloat(), 0f..3000f, "${audio.fadeInMs} ms") {
            viewModel.updateAudioOnSelected(audio.copy(fadeInMs = it.toLong()))
        }
        LabeledSlider("Fade Out", audio.fadeOutMs.toFloat(), 0f..3000f, "${audio.fadeOutMs} ms") {
            viewModel.updateAudioOnSelected(audio.copy(fadeOutMs = it.toLong()))
        }
        LabeledSlider("Noise Reduction", audio.noiseReduction, 0f..1f, "${(audio.noiseReduction * 100).toInt()}%") {
            viewModel.updateAudioOnSelected(audio.copy(noiseReduction = it))
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueLabel, style = MonoBadgeStyle, color = MaterialTheme.colorScheme.onSurface)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(34.dp)
        )
    }
}
