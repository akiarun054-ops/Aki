package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToQueue
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.SafetyVerdict
import com.example.data.local.GenerationJobEntity
import com.example.model.AspectRatio
import com.example.model.ResolutionPreset
import com.example.providers.CameraControl
import com.example.providers.GenerationMode
import com.example.providers.ShotTemplate
import com.example.providers.StylePreset
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoTimecodeStyle
import com.example.ui.theme.StudioSignalGreen
import com.example.viewmodel.CineForgeViewModel
import com.example.viewmodel.PromptExpandUiState

@Composable
fun GenerateStudioScreen(
    viewModel: CineForgeViewModel,
    onOpenVaultSettings: () -> Unit,
    onInsertedToTimeline: () -> Unit
) {
    val form by viewModel.generatorForm.collectAsStateWithLifecycle()
    val expandState by viewModel.promptExpandState.collectAsStateWithLifecycle()
    val jobs by viewModel.generationJobs.collectAsStateWithLifecycle()
    val configuredProviders by viewModel.configuredProviders.collectAsStateWithLifecycle()
    val consentedUris by viewModel.consentedFaceUris.collectAsStateWithLifecycle()

    val selectedProvider = viewModel.providerRegistry.byId(form.selectedProviderId)
    val costEstimate = viewModel.estimateCurrentCost()
    val safetyCheck = viewModel.evaluateCurrentSafety()
    var showCostConfirmDialog by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.updateGeneratorForm { it.copy(referenceMediaUri = uri.toString()) }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Mode Selector
        item {
            Text(
                text = stringResource(R.string.gen_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(GenerationMode.entries) { mode ->
                    FilterChip(
                        selected = form.mode == mode,
                        onClick = { viewModel.updateGeneratorForm { it.copy(mode = mode) } },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("mode_chip_${mode.name}")
                    )
                }
            }
        }

        // Provider Selector Cards (BYO API Key + Local Server)
        item {
            Text("Generation Provider", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(viewModel.providerRegistry.allProviders) { provider ->
                    val caps = provider.capabilities
                    val isSelected = form.selectedProviderId == caps.id
                    val isConfigured = caps.isLocal || configuredProviders.contains(caps.id)
                    Card(
                        onClick = { viewModel.updateGeneratorForm { it.copy(selectedProviderId = caps.id) } },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
                        ),
                        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .width(216.dp)
                            .testTag("provider_card_${caps.id}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = caps.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = if (isConfigured) StudioSignalGreen.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = if (caps.isLocal) "LOCAL" else if (isConfigured) "KEY SET" else "ADD KEY",
                                        style = MonoBadgeStyle,
                                        color = if (isConfigured) StudioSignalGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = caps.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            if (!selectedProvider.capabilities.isLocal && !configuredProviders.contains(selectedProvider.capabilities.id)) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onOpenVaultSettings,
                    modifier = Modifier.testTag("configure_provider_key_button")
                ) {
                    Text("No API key saved for ${selectedProvider.capabilities.displayName}. Configure in Keystore Vault →")
                }
            }
        }

        // Reference Media Upload for I2V / V2V + Session-Only Face Consent
        if (form.mode != GenerationMode.TEXT_TO_VIDEO) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (form.mode == GenerationMode.IMAGE_TO_VIDEO) Icons.Default.Image else Icons.Default.Movie,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (form.mode == GenerationMode.IMAGE_TO_VIDEO) "Source Still Image" else "Reference Video Clip",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    val type = if (form.mode == GenerationMode.IMAGE_TO_VIDEO) {
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    } else {
                                        ActivityResultContracts.PickVisualMedia.VideoOnly
                                    }
                                    mediaPicker.launch(PickVisualMediaRequest(type))
                                },
                                modifier = Modifier.testTag("pick_reference_media_button")
                            ) {
                                Text(if (form.referenceMediaUri == null) "Pick Media" else "Change")
                            }
                        }

                        if (form.referenceMediaUri != null) {
                            Text(
                                text = "Selected: ${form.referenceMediaUri}",
                                style = MonoBadgeStyle,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = form.referenceContainsRealPerson,
                                    onCheckedChange = { checked ->
                                        viewModel.updateGeneratorForm { it.copy(referenceContainsRealPerson = checked) }
                                    },
                                    modifier = Modifier.testTag("contains_real_person_checkbox")
                                )
                                Text("This image/clip depicts a real person", style = MaterialTheme.typography.bodySmall)
                            }
                            if (form.referenceContainsRealPerson) {
                                val consented = consentedUris.contains(form.referenceMediaUri)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                        .padding(8.dp)
                                ) {
                                    Checkbox(
                                        checked = consented,
                                        onCheckedChange = { viewModel.setFaceConsentForCurrentMedia(it) },
                                        modifier = Modifier.testTag("face_consent_checkbox")
                                    )
                                    Text(
                                        text = stringResource(R.string.gen_face_consent_label),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        if (form.mode == GenerationMode.IMAGE_TO_VIDEO) {
                            Text(
                                text = "Motion Strength: ${(form.motionStrength * 100).toInt()}% • Direction: ${form.motionDirection}",
                                style = MonoBadgeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = form.motionStrength,
                                onValueChange = { v -> viewModel.updateGeneratorForm { it.copy(motionStrength = v) } },
                                valueRange = 0.1f..1.0f
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(listOf("Forward", "Left Pan", "Right Pan", "Tilt Up", "Orbit")) { dir ->
                                    FilterChip(
                                        selected = form.motionDirection == dir,
                                        onClick = { viewModel.updateGeneratorForm { it.copy(motionDirection = dir) } },
                                        label = { Text(dir) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Prompt Input + Gemini Prompt Assistant + Safety Guardrail
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = form.prompt,
                        onValueChange = { text -> viewModel.updateGeneratorForm { it.copy(prompt = text) } },
                        label = { Text(stringResource(R.string.gen_prompt_label)) },
                        placeholder = { Text(stringResource(R.string.gen_prompt_hint)) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generation_prompt_input")
                    )

                    OutlinedTextField(
                        value = form.negativePrompt,
                        onValueChange = { text -> viewModel.updateGeneratorForm { it.copy(negativePrompt = text) } },
                        label = { Text(stringResource(R.string.gen_negative_prompt_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("negative_prompt_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.gen_keep_original_prompt),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = form.keepOriginalPrompt,
                            onCheckedChange = { checked -> viewModel.updateGeneratorForm { it.copy(keepOriginalPrompt = checked) } },
                            modifier = Modifier.testTag("keep_original_prompt_switch")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.expandPromptWithGemini() },
                            enabled = !form.keepOriginalPrompt && expandState !is PromptExpandUiState.Loading,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("expand_gemini_button")
                        ) {
                            if (expandState is PromptExpandUiState.Loading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.gen_expanding), maxLines = 1)
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.gen_expand_gemini), maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = { viewModel.suggestContinuityShotWithGemini() },
                            enabled = expandState !is PromptExpandUiState.Loading,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("continuity_shot_button")
                        ) {
                            Text("Continuity")
                        }
                    }

                    when (val st = expandState) {
                        is PromptExpandUiState.Success -> {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Gemini Cinematography Breakdown", style = MonoBadgeStyle, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                    Text("Lighting: ${st.result.lighting}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                    Text("Lens: ${st.result.lensAndCamera}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                    Text("Grade & Mood: ${st.result.colorGrade} • ${st.result.mood}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                }
                            }
                        }
                        is PromptExpandUiState.Error -> {
                            Text(
                                text = st.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> Unit
                    }

                    // Safety & Likeness Feedback Banner
                    when (safetyCheck.verdict) {
                        SafetyVerdict.BLOCK_PUBLIC_FIGURE_ABUSE -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.width(8.dp))
                                    Text(safetyCheck.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            }
                        }
                        SafetyVerdict.WARN_LIKENESS -> {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(safetyCheck.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                        }
                        SafetyVerdict.ALLOW -> Unit
                    }
                }
            }
        }

        // Style Presets, Shot Templates & Camera Controls
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Style Preset", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StylePreset.entries) { style ->
                            FilterChip(
                                selected = form.stylePreset == style,
                                onClick = { viewModel.updateGeneratorForm { it.copy(stylePreset = style) } },
                                label = { Text(style.label) }
                            )
                        }
                    }

                    Text("Shot Template", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ShotTemplate.entries) { shot ->
                            FilterChip(
                                selected = form.shotTemplate == shot,
                                onClick = { viewModel.updateGeneratorForm { it.copy(shotTemplate = shot) } },
                                label = { Text(shot.label) }
                            )
                        }
                    }

                    Text("Camera Movement", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CameraControl.entries) { cam ->
                            FilterChip(
                                selected = form.cameraControl == cam,
                                onClick = { viewModel.updateGeneratorForm { it.copy(cameraControl = cam) } },
                                label = { Text(cam.label) }
                            )
                        }
                    }

                    // Technical Video Settings
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ResolutionPreset.entries.forEach { res ->
                            FilterChip(
                                selected = form.resolution == res,
                                onClick = { viewModel.updateGeneratorForm { it.copy(resolution = res) } },
                                label = { Text(res.label) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AspectRatio.entries.forEach { ar ->
                            FilterChip(
                                selected = form.aspectRatio == ar,
                                onClick = { viewModel.updateGeneratorForm { it.copy(aspectRatio = ar) } },
                                label = { Text(ar.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(24, 30, 60).forEach { fps ->
                            FilterChip(
                                selected = form.fps == fps,
                                onClick = { viewModel.updateGeneratorForm { it.copy(fps = fps) } },
                                label = { Text("${fps}fps") }
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        OutlinedTextField(
                            value = form.seedText,
                            onValueChange = { s -> viewModel.updateGeneratorForm { it.copy(seedText = s.filter(Char::isDigit)) } },
                            label = { Text("Seed") },
                            placeholder = { Text("Auto") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "Clip Duration: ${form.durationSec}s",
                        style = MonoTimecodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = form.durationSec.toFloat(),
                        onValueChange = { v -> viewModel.updateGeneratorForm { it.copy(durationSec = v.toInt()) } },
                        valueRange = 4f..12f,
                        steps = 7
                    )
                }
            }
        }

        // Cost Estimate Bar & Enqueue CTA
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Estimated Provider Cost", style = MaterialTheme.typography.labelLarge)
                            Text(costEstimate.breakdown, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = if (costEstimate.isLocalFree) "$0.00" else "$${"%.2f".format(costEstimate.estimatedUsd)}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (costEstimate.isLocalFree) StudioSignalGreen else MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(
                        onClick = {
                            if (costEstimate.isLocalFree) {
                                viewModel.enqueueGenerationJob()
                            } else {
                                showCostConfirmDialog = true
                            }
                        },
                        enabled = safetyCheck.verdict != SafetyVerdict.BLOCK_PUBLIC_FIGURE_ABUSE,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("enqueue_generation_button")
                    ) {
                        Icon(Icons.Default.AddToQueue, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.gen_enqueue_button))
                    }
                }
            }
        }

        // Batch Generation Queue
        item {
            Text(
                text = "${stringResource(R.string.gen_queue_title)} (${jobs.size})",
                style = MaterialTheme.typography.headlineSmall
            )
        }

        if (jobs.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.gen_queue_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(jobs, key = { it.id }) { job ->
                GenerationJobCard(
                    job = job,
                    onPriorityUp = { viewModel.bumpGenerationPriority(job, +5) },
                    onPriorityDown = { viewModel.bumpGenerationPriority(job, -5) },
                    onCancel = { viewModel.cancelGenerationJob(job) },
                    onRetry = { viewModel.retryGenerationJob(job) },
                    onInsertTimeline = {
                        viewModel.insertCompletedGenerationToTimeline(job)
                        onInsertedToTimeline()
                    }
                )
            }
        }
    }

    if (showCostConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showCostConfirmDialog = false },
            title = { Text("Confirm Provider Generation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Provider: ${selectedProvider.capabilities.displayName}")
                    Text("Estimated Direct Cost: $${"%.2f".format(costEstimate.estimatedUsd)} (${costEstimate.breakdown})")
                    Text(
                        text = "CineForge charges $0. This request uses your own API key and is billed directly by your provider.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCostConfirmDialog = false
                        viewModel.enqueueGenerationJob()
                    },
                    modifier = Modifier.testTag("confirm_paid_generation_button")
                ) {
                    Text("Confirm & Queue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCostConfirmDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun GenerationJobCard(
    job: GenerationJobEntity,
    onPriorityUp: () -> Unit,
    onPriorityDown: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onInsertTimeline: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = when (job.status) {
                        "COMPLETED" -> StudioSignalGreen.copy(alpha = 0.2f)
                        "FAILED" -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.primaryContainer
                    },
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "${job.status} • P${job.priority}",
                        style = MonoBadgeStyle,
                        color = when (job.status) {
                            "COMPLETED" -> StudioSignalGreen
                            "FAILED" -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${job.providerId} • ${job.mode}",
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onPriorityUp) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = "Increase priority", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onPriorityDown) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = "Decrease priority", modifier = Modifier.size(18.dp))
                }
            }

            Text(
                text = job.prompt,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (job.status == "RUNNING" || job.status == "QUEUED") {
                LinearProgressIndicator(
                    progress = { job.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            job.errorMessage?.let { err ->
                Text(text = err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (job.status == "RUNNING" || job.status == "QUEUED") {
                    OutlinedButton(onClick = onCancel) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel")
                    }
                }
                if (job.status == "FAILED" || job.status == "CANCELLED") {
                    OutlinedButton(onClick = onRetry) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry")
                    }
                }
                if (job.status == "COMPLETED") {
                    Button(onClick = onInsertTimeline) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add to Timeline")
                    }
                }
            }
        }
    }
}
