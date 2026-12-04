package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.ProjectEntity
import com.example.model.AspectRatio
import com.example.model.FilmLookPreset
import com.example.model.ResolutionPreset
import com.example.model.TimecodeFormatter
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoTimecodeStyle
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.StudioSignalGreen
import com.example.viewmodel.CineForgeViewModel

@Composable
fun StudioHubScreen(
    viewModel: CineForgeViewModel,
    onOpenEditor: () -> Unit,
    onOpenGenerator: () -> Unit
) {
    val history by viewModel.historyState.collectAsStateWithLifecycle()
    val projects by viewModel.savedProjects.collectAsStateWithLifecycle()
    val recovery by viewModel.crashRecoverySnapshot.collectAsStateWithLifecycle()

    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showContinuityDialog by remember { mutableStateOf(false) }

    val jsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importProjectFromUri(uri)
            onOpenEditor()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Atmospheric Cinema Hero Banner
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero_1796353595796),
                        contentDescription = "CineForge dark cinema mastering suite",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        ObsidianBackground.copy(alpha = 0.72f),
                                        ObsidianBackground.copy(alpha = 0.96f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "FREE • ZERO SUBSCRIPTIONS • LOCAL-FIRST",
                                style = MonoBadgeStyle,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.studio_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.tagline_zero_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Crash Recovery Banner
        recovery?.let { snap ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Crash recovery",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.studio_crash_recovery_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Snapshot for \"${snap.projectName}\" available from 30s autosave.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        TextButton(
                            onClick = { viewModel.dismissCrashRecovery(snap.projectId) },
                            modifier = Modifier.testTag("dismiss_recovery_button")
                        ) {
                            Text(stringResource(R.string.studio_crash_recovery_dismiss))
                        }
                        Button(
                            onClick = {
                                viewModel.restoreCrashRecovery(snap)
                                onOpenEditor()
                            },
                            modifier = Modifier.testTag("restore_recovery_button")
                        ) {
                            Text(stringResource(R.string.studio_crash_recovery_restore))
                        }
                    }
                }
            }
        }

        // Primary Studio Action Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showNewProjectDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("new_project_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.studio_new_project), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { jsonImportLauncher.launch(arrayOf("application/json", "*/*")) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("import_json_button")
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.studio_import_json), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Active Sequence Quick Card + Continuity Bible
        item {
            val active = history.project
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.MovieCreation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE SEQUENCE",
                                style = MonoBadgeStyle,
                                color = StudioSignalGreen
                            )
                            Text(
                                text = active.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${active.fps}fps • ${active.aspectRatio.label}",
                            style = MonoTimecodeStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "${active.tracks.size} tracks • ${active.tracks.sumOf { it.clips.size }} clips • ${active.filmLookPreset.label} • Continuity: ${active.continuityBible.characters.size} characters, ${active.continuityBible.locations.size} locations",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenEditor,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_active_editor_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.studio_open_editor))
                        }
                        OutlinedButton(
                            onClick = onOpenGenerator,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_ai_generator_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Generate Clip")
                        }
                        OutlinedButton(
                            onClick = { showContinuityDialog = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("open_continuity_bible_button")
                        ) {
                            Icon(Icons.Default.Book, contentDescription = stringResource(R.string.studio_continuity_bible))
                        }
                    }
                }
            }
        }

        // Local Projects Library Header
        item {
            Text(
                text = "Local Projects (${projects.size})",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (projects.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = stringResource(R.string.studio_empty_projects),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(projects, key = { it.id }) { proj ->
                ProjectListCard(
                    entity = proj,
                    isActive = proj.id == history.project.id,
                    onOpen = {
                        viewModel.openProject(proj.id)
                        onOpenEditor()
                    },
                    onDelete = { viewModel.deleteProject(proj.id) }
                )
            }
        }
    }

    if (showNewProjectDialog) {
        NewProjectDialog(
            onDismiss = { showNewProjectDialog = false },
            onCreate = { name, fps, aspect, res, look ->
                viewModel.createNewProject(name, fps, aspect, res, look)
                showNewProjectDialog = false
                onOpenEditor()
            }
        )
    }

    if (showContinuityDialog) {
        ContinuityBibleDialog(
            viewModel = viewModel,
            onDismiss = { showContinuityDialog = false }
        )
    }
}

@Composable
private fun ProjectListCard(
    entity: ProjectEntity,
    isActive: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            1.dp,
            if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${entity.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = entity.aspectRatioLabel,
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entity.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${entity.fps} fps • ${entity.trackCount} tracks • ${TimecodeFormatter.format(entity.durationMs, entity.fps)}",
                    style = MonoTimecodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_project_${entity.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete project",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun NewProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Int, AspectRatio, ResolutionPreset, FilmLookPreset) -> Unit
) {
    var name by remember { mutableStateOf("Cinema Sequence 01") }
    var fps by remember { mutableIntStateOf(24) }
    var aspect by remember { mutableStateOf(AspectRatio.RATIO_16_9) }
    var res by remember { mutableStateOf(ResolutionPreset.FHD_1080P) }
    var look by remember { mutableStateOf(FilmLookPreset.KODAK_2383) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Local Project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_name_input")
                )
                Text("Frame Rate", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(24, 30, 60).forEach { candidate ->
                        FilterChip(
                            selected = fps == candidate,
                            onClick = { fps = candidate },
                            label = { Text("$candidate fps") }
                        )
                    }
                }
                Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AspectRatio.entries) { ar ->
                        FilterChip(
                            selected = aspect == ar,
                            onClick = { aspect = ar },
                            label = { Text(ar.label) }
                        )
                    }
                }
                Text("Film Look Preset", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FilmLookPreset.entries) { preset ->
                        FilterChip(
                            selected = look == preset,
                            onClick = { look = preset },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, fps, aspect, res, look) },
                modifier = Modifier.testTag("confirm_new_project_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ContinuityBibleDialog(
    viewModel: CineForgeViewModel,
    onDismiss: () -> Unit
) {
    val history by viewModel.historyState.collectAsStateWithLifecycle()
    val bible = history.project.continuityBible
    var styleNotes by remember(bible.globalStyleNotes) { mutableStateOf(bible.globalStyleNotes) }
    var charName by remember { mutableStateOf("") }
    var charTraits by remember { mutableStateOf("") }
    var charWardrobe by remember { mutableStateOf("") }
    var locName by remember { mutableStateOf("") }
    var locLighting by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Project Continuity Bible") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text(
                        text = "Keep character appearance, wardrobe, and location lighting locked across generated shots.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                item {
                    OutlinedTextField(
                        value = styleNotes,
                        onValueChange = { styleNotes = it },
                        label = { Text("Global Cinematography & Color Notes") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = { viewModel.updateGlobalStyleNotes(styleNotes) }) {
                        Text("Save Global Style")
                    }
                }
                item {
                    Text("Characters (${bible.characters.size})", style = MaterialTheme.typography.titleSmall)
                    bible.characters.forEach { c ->
                        Text("• ${c.name}: ${c.visualTraits} | ${c.wardrobe}", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = charName,
                        onValueChange = { charName = it },
                        label = { Text("Character Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = charTraits,
                        onValueChange = { charTraits = it },
                        label = { Text("Visual Traits & Age") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = charWardrobe,
                        onValueChange = { charWardrobe = it },
                        label = { Text("Wardrobe & Props") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (charName.isNotBlank()) {
                                viewModel.addContinuityCharacter(charName, charTraits, charWardrobe)
                                charName = ""; charTraits = ""; charWardrobe = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Text("Add Character")
                    }
                }
                item {
                    Text("Locations (${bible.locations.size})", style = MaterialTheme.typography.titleSmall)
                    bible.locations.forEach { l ->
                        Text("• ${l.name}: ${l.lightingAndMood}", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = locName,
                        onValueChange = { locName = it },
                        label = { Text("Location Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = locLighting,
                        onValueChange = { locLighting = it },
                        label = { Text("Lighting & Atmosphere") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (locName.isNotBlank()) {
                                viewModel.addContinuityLocation(locName, locLighting, "")
                                locName = ""; locLighting = ""
                            }
                        }
                    ) {
                        Text("Add Location")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
