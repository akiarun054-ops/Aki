package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.export.ExportFormat
import com.example.export.SocialExportPreset
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.StudioSignalGreen
import com.example.viewmodel.CineForgeViewModel
import java.io.File

@Composable
fun ExportStudioScreen(viewModel: CineForgeViewModel) {
    val context = LocalContext.current
    val history by viewModel.historyState.collectAsStateWithLifecycle()
    val hwReport by viewModel.hardwareReport.collectAsStateWithLifecycle()
    val renderJobs by viewModel.renderJobs.collectAsStateWithLifecycle()
    val prefs by viewModel.appPreferences.collectAsStateWithLifecycle()

    var selectedPreset by remember { mutableStateOf(SocialExportPreset.YOUTUBE_1080) }
    var selectedFormat by remember { mutableStateOf(ExportFormat.MP4_H264) }
    var burnAiLabel by remember(prefs.defaultVisibleAiLabel) { mutableStateOf(prefs.defaultVisibleAiLabel) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(stringResource(R.string.export_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Hardware Encoders: ${hwReport.summary} • Zero paywall watermarks",
                style = MonoBadgeStyle,
                color = StudioSignalGreen
            )
        }

        // Social Platform Presets
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Platform Presets", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SocialExportPreset.entries) { preset ->
                            FilterChip(
                                selected = selectedPreset == preset,
                                onClick = {
                                    selectedPreset = preset
                                    selectedFormat = preset.recommendedFormat
                                },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("export_preset_${preset.name}")
                            )
                        }
                    }

                    Text("Container & Codec", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ExportFormat.entries) { fmt ->
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt },
                                label = { Text(fmt.label) },
                                modifier = Modifier.testTag("export_format_${fmt.name}")
                            )
                        }
                    }

                    // C2PA & Responsible AI Disclosure
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.export_c2pa_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.export_ai_label_toggle), style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = burnAiLabel,
                            onCheckedChange = { burnAiLabel = it },
                            modifier = Modifier.testTag("visible_ai_label_switch")
                        )
                    }

                    Button(
                        onClick = { viewModel.enqueueExport(selectedFormat, selectedPreset, burnAiLabel) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("start_export_button")
                    ) {
                        Icon(Icons.Default.MovieFilter, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("${stringResource(R.string.export_start_render)} (${selectedFormat.label})")
                    }
                }
            }
        }

        // Open Portable JSON & Subtitles Export
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Portable Project & Subtitles", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(
                        onClick = {
                            val file = viewModel.exportProjectJsonFile()
                            val share = viewModel.buildShareIntent(file, "application/json")
                            context.startActivity(Intent.createChooser(share, "Share CineForge JSON Project"))
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_json_button")
                    ) {
                        Icon(Icons.Default.Code, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_json_project))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val file = viewModel.exportSubtitles("srt")
                                context.startActivity(Intent.createChooser(viewModel.buildShareIntent(file, "text/plain"), "Share SRT"))
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_srt_button")
                        ) {
                            Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("SRT (${history.project.captions.size})")
                        }
                        OutlinedButton(
                            onClick = {
                                val file = viewModel.exportSubtitles("vtt")
                                context.startActivity(Intent.createChooser(viewModel.buildShareIntent(file, "text/vtt"), "Share VTT"))
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_vtt_button")
                        ) {
                            Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("VTT (${history.project.captions.size})")
                        }
                    }
                }
            }
        }

        // Background Render Queue
        item {
            Text("Background Render Queue (${renderJobs.size})", style = MaterialTheme.typography.headlineSmall)
        }

        if (renderJobs.isEmpty()) {
            item {
                Text(
                    text = "No exports yet. Choose a platform preset and start a hardware-accelerated render above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(renderJobs, key = { it.id }) { job ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${job.projectName} • ${job.formatLabel}",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = job.status,
                                style = MonoBadgeStyle,
                                color = if (job.status == "COMPLETED") StudioSignalGreen else MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "${job.presetLabel} • ${if (job.hardwareAccelerated) "HW Accel" else "Software"} • C2PA Attached",
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (job.status == "ENCODING" || job.status == "QUEUED") {
                            LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth())
                            OutlinedButton(onClick = { viewModel.cancelRenderJob(job) }) {
                                Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel Render")
                            }
                        }
                        if (job.status == "COMPLETED" && job.outputFilePath != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val file = File(job.outputFilePath)
                                        if (file.exists()) {
                                            context.startActivity(
                                                Intent.createChooser(viewModel.buildShareIntent(file, "video/*"), "Share Exported Video")
                                            )
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share Video")
                                }
                                job.c2paManifestPath?.let { c2paPath ->
                                    OutlinedButton(
                                        onClick = {
                                            val f = File(c2paPath)
                                            if (f.exists()) {
                                                context.startActivity(
                                                    Intent.createChooser(viewModel.buildShareIntent(f, "application/json"), "Share C2PA Credentials")
                                                )
                                            }
                                        }
                                    ) {
                                        Text("C2PA JSON")
                                    }
                                }
                            }
                        }
                        job.errorMessage?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsVaultScreen(viewModel: CineForgeViewModel) {
    val configuredProviders by viewModel.configuredProviders.collectAsStateWithLifecycle()
    val prefs by viewModel.appPreferences.collectAsStateWithLifecycle()
    val localReport by viewModel.localServerReport.collectAsStateWithLifecycle()
    val cacheBytes by viewModel.cacheUsageBytes.collectAsStateWithLifecycle()
    val reports by viewModel.policyReports.collectAsStateWithLifecycle()

    var localUrlInput by remember(prefs.localServerUrl) { mutableStateOf(prefs.localServerUrl) }
    var playKey by remember(prefs.keymap.playPause) { mutableStateOf(prefs.keymap.playPause) }
    var splitKey by remember(prefs.keymap.razorSplit) { mutableStateOf(prefs.keymap.razorSplit) }
    var selectKey by remember(prefs.keymap.selectTool) { mutableStateOf(prefs.keymap.selectTool) }
    var rippleKey by remember(prefs.keymap.rippleDelete) { mutableStateOf(prefs.keymap.rippleDelete) }
    var reportProjectRef by remember { mutableStateOf("") }
    var reportCategory by remember { mutableStateOf("Likeness / Non-consensual") }
    var reportDetails by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
        }

        // Transparent Free Cost Model & Privacy Pledge
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.settings_cost_model_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(stringResource(R.string.settings_cost_model_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(stringResource(R.string.settings_privacy_pledge), style = MonoBadgeStyle, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Encrypted Android Keystore Provider API Key Vault
        item {
            Text("Android Keystore API Key Vault (AES-256-GCM)", style = MaterialTheme.typography.titleMedium)
        }
        items(viewModel.providerRegistry.allProviders.filter { it.capabilities.requiresApiKey }) { provider ->
            val caps = provider.capabilities
            val isSaved = configuredProviders.contains(caps.id)
            val masked = viewModel.secretVault.getMaskedPreview(caps.id)
            var keyDraft by remember(caps.id) { mutableStateOf("") }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = if (isSaved) StudioSignalGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(caps.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(if (isSaved) "Encrypted in Keystore ($masked)" else caps.pricingSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (isSaved) {
                            IconButton(onClick = { viewModel.deleteProviderApiKey(caps.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete API key")
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = keyDraft,
                            onValueChange = { keyDraft = it },
                            label = { Text("Paste ${caps.displayName} key") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("vault_key_input_${caps.id}")
                        )
                        Button(
                            onClick = {
                                if (keyDraft.isNotBlank()) {
                                    viewModel.saveProviderApiKey(caps.id, keyDraft)
                                    keyDraft = ""
                                }
                            },
                            modifier = Modifier.testTag("save_key_button_${caps.id}")
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }

        // Local Open-Source Inference Runner & GPU/VRAM Model Recommendations
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(8.dp))
                        Text("Local Inference Server (ComfyUI / Diffusers)", style = MaterialTheme.typography.titleSmall)
                    }
                    OutlinedTextField(
                        value = localUrlInput,
                        onValueChange = { localUrlInput = it },
                        label = { Text("Local Worker Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("local_server_url_input")
                    )
                    Button(
                        onClick = { viewModel.saveLocalServerUrlAndProbe(localUrlInput) },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("probe_local_server_button")
                    ) {
                        Text("Detect GPU & Recommend Open Models")
                    }
                    val recs = localReport?.recommendations ?: viewModel.providerRegistry.localServer.recommendModelsForVram(12)
                    localReport?.let { rep ->
                        Text(
                            text = rep.statusMessage,
                            style = MonoBadgeStyle,
                            color = if (rep.reachable) StudioSignalGreen else MaterialTheme.colorScheme.primary
                        )
                    }
                    recs.forEach { rec ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                Text("${rec.modelName} • ${rec.minVramGb}GB+ VRAM (${rec.recommendedResolution})", style = MaterialTheme.typography.labelLarge)
                                Text(rec.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Local Media Cache Management & Editor Preferences
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Local Media Cache & Performance", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Disk Usage: ${"%.2f".format(cacheBytes / (1024f * 1024f))} MB / Cap: ${prefs.cacheLimitMb} MB",
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Slider(
                        value = prefs.cacheLimitMb.toFloat(),
                        onValueChange = { viewModel.updateCacheLimitMb(it.toInt()) },
                        valueRange = 128f..4096f
                    )
                    OutlinedButton(
                        onClick = { viewModel.clearMediaCache() },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("clear_cache_button")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Clear Media & Proxy Cache")
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Proxy Media Preview (60 fps scrubbing)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = prefs.proxyPreviewEnabled, onCheckedChange = { viewModel.setProxyPreview(it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Title & Action Safe-Area Guides", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = prefs.safeAreaGuidesEnabled, onCheckedChange = { viewModel.setSafeGuides(it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Anonymous Diagnostics Telemetry (Opt-in, default OFF)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = prefs.telemetryOptIn, onCheckedChange = { viewModel.setTelemetryOptIn(it) })
                    }
                }
            }
        }

        // Customizable NLE Keyboard Shortcuts (ChromeOS & External Keyboards)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Customizable NLE Keymap (Tablets & ChromeOS)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = playKey, onValueChange = { playKey = it }, label = { Text("Play/Pause") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = splitKey, onValueChange = { splitKey = it }, label = { Text("Razor Split") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = selectKey, onValueChange = { selectKey = it }, label = { Text("Select Tool") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = rippleKey, onValueChange = { rippleKey = it }, label = { Text("Ripple Del") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Button(
                        onClick = { viewModel.updateCustomKeymap(playKey, splitKey, selectKey, rippleKey) },
                        modifier = Modifier.testTag("save_keymap_button")
                    ) {
                        Text("Save Keymap")
                    }
                }
            }
        }

        // Responsible Use, Content Policy, Open-Source Licenses & Report Form
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_report_title), style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "Content Policy: CineForge prohibits generating real identifiable public figures in sexual, violent, or defamatory contexts, warns on real-person likenesses, requires session-only face consent on uploaded photos, and attaches C2PA Content Credentials to AI-generated exports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = reportProjectRef,
                        onValueChange = { reportProjectRef = it },
                        label = { Text("Shared Project ID or Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Likeness / Non-consensual", "Public Figure Abuse", "Missing C2PA / Misleading", "Other")) { cat ->
                            FilterChip(selected = reportCategory == cat, onClick = { reportCategory = cat }, label = { Text(cat) })
                        }
                    }
                    OutlinedTextField(
                        value = reportDetails,
                        onValueChange = { reportDetails = it },
                        label = { Text("Report Details") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("policy_report_details_input")
                    )
                    Button(
                        onClick = {
                            viewModel.submitPolicyReport(reportProjectRef, reportCategory, reportDetails)
                            reportProjectRef = ""; reportDetails = ""
                        },
                        modifier = Modifier.testTag("submit_policy_report_button")
                    ) {
                        Text(stringResource(R.string.settings_report_submit))
                    }
                    if (reports.isNotEmpty()) {
                        Text("Recorded Reports: ${reports.size}", style = MonoBadgeStyle, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }

        // Open-Source Licenses Notice
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Open-Source Third-Party Licenses", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "• Jetpack Compose, Navigation, Room, DataStore (Apache 2.0)\n" +
                            "• Kotlin Coroutines & Standard Library (Apache 2.0)\n" +
                            "• OkHttp, Retrofit, Moshi (Apache 2.0)\n" +
                            "• Coil Image Loader (Apache 2.0)\n" +
                            "• Firebase AI Logic & App Check Android SDK (Apache 2.0)\n" +
                            "• Space Grotesk, Plus Jakarta Sans, JetBrains Mono Fonts (SIL OFL 1.1)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
