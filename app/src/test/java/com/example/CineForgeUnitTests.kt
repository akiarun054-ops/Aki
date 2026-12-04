package com.example

import com.example.ai.PromptSafetyGuardrail
import com.example.ai.SafetyVerdict
import com.example.engine.AddClipCommand
import com.example.engine.AddTrackCommand
import com.example.engine.AudioBeatDetector
import com.example.engine.AutoCutToBeatsCommand
import com.example.engine.CommandHistoryManager
import com.example.engine.CubeLutParser
import com.example.engine.ProjectJsonSerializer
import com.example.engine.RippleDeleteClipCommand
import com.example.engine.RollEditCommand
import com.example.engine.SetBeatMarkersCommand
import com.example.engine.SlideClipCommand
import com.example.engine.SlipClipCommand
import com.example.engine.SplitClipCommand
import com.example.engine.SubtitleExporter
import com.example.engine.TrimClipCommand
import com.example.engine.UpsertKeyframeCommand
import com.example.export.C2paProvenanceBuilder
import com.example.export.TimelineFrameCompositor
import com.example.model.AspectRatio
import com.example.model.C2paClipProvenance
import com.example.model.CaptionCue
import com.example.model.CineProject
import com.example.model.ClipKeyframe
import com.example.model.ResolutionPreset
import com.example.model.TimecodeFormatter
import com.example.model.TimelineClip
import com.example.model.TrackType
import com.example.providers.GenerationMode
import com.example.providers.ProviderRegistry
import com.example.providers.VideoGenerationRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CineForgeUnitTests {

    @Test
    fun timelineCommandEngine_supportsSplitRippleSlipSlideRollAndUnlimitedUndoRedo() {
        val project = CineProject(name = "Test Cinema Cut", fps = 24)
        val trackId = project.tracks.first().id
        val manager = CommandHistoryManager(project)

        val clipA = TimelineClip(
            id = "clip_a",
            trackId = trackId,
            name = "Establishing Shot",
            sourceDurationMs = 10_000L,
            timelineStartMs = 0L,
            trimInMs = 1000L,
            trimOutMs = 6000L
        )
        val clipB = TimelineClip(
            id = "clip_b",
            trackId = trackId,
            name = "Close-Up",
            sourceDurationMs = 10_000L,
            timelineStartMs = 5000L,
            trimInMs = 1000L,
            trimOutMs = 5000L
        )

        manager.execute(AddClipCommand(clipA))
        manager.execute(AddClipCommand(clipB))
        assertEquals(2, manager.currentProject.tracks.first().clips.size)

        // Split clipA at 2500ms -> 3 clips total
        manager.execute(SplitClipCommand("clip_a", 2500L, secondClipId = "clip_a_b"))
        assertEquals(3, manager.currentProject.tracks.first().clips.size)

        // Slip edit preserves duration & timeline start while shifting source trimIn/trimOut
        manager.execute(SlipClipCommand("clip_b", 500L))
        val slipped = manager.currentProject.tracks.first().clips.first { it.id == "clip_b" }
        assertEquals(1500L, slipped.trimInMs)
        assertEquals(5500L, slipped.trimOutMs)
        assertEquals(5000L, slipped.timelineStartMs)

        // Roll edit shifts shared cut point between clip_a_b and clip_b
        manager.execute(RollEditCommand("clip_a_b", -400L))
        val rolledB = manager.currentProject.tracks.first().clips.first { it.id == "clip_b" }
        assertEquals(4600L, rolledB.timelineStartMs)

        // Slide edit shifts clip_a_b along timeline
        manager.execute(SlideClipCommand("clip_a_b", 200L))

        // Ripple delete removes clip_a and shifts subsequent clips left to close the gap
        manager.execute(RippleDeleteClipCommand("clip_a"))
        val afterRipple = manager.currentProject.tracks.first().clips
        assertEquals(2, afterRipple.size)
        assertEquals(0L, afterRipple.first().timelineStartMs)

        // Trim clip
        manager.execute(TrimClipCommand(afterRipple.first().id, 200L, 1800L))

        // Unlimited undo back to empty track, then redo forward
        assertTrue(manager.state.value.undoDepth >= 7)
        while (manager.state.value.canUndo) {
            manager.undo()
        }
        assertEquals(0, manager.currentProject.tracks.first().clips.size)
        assertTrue(manager.state.value.canRedo)

        manager.redo()
        assertEquals(1, manager.currentProject.tracks.first().clips.size)
    }

    @Test
    fun keyframeInterpolationAndAutoCutToBeats_workDeterministically() {
        val project = CineProject(name = "Music Video")
        val videoTrackId = project.tracks.first { it.type == TrackType.VIDEO }.id
        val manager = CommandHistoryManager(project)
        val clip = TimelineClip(
            id = "mv_1",
            trackId = videoTrackId,
            name = "Performance",
            sourceDurationMs = 8000L,
            timelineStartMs = 0L,
            trimInMs = 0L,
            trimOutMs = 8000L
        )
        manager.execute(AddClipCommand(clip))
        manager.execute(UpsertKeyframeCommand("mv_1", ClipKeyframe(timeOffsetMs = 0L, scale = 1.0f, opacity = 0.0f)))
        manager.execute(UpsertKeyframeCommand("mv_1", ClipKeyframe(timeOffsetMs = 2000L, scale = 2.0f, opacity = 1.0f)))

        val updatedClip = manager.currentProject.tracks.first().clips.first()
        val mid = TimelineFrameCompositor.interpolateKeyframe(updatedClip, 1000L)
        assertEquals(1.5f, mid.scale, 0.01f)
        assertEquals(0.5f, mid.opacity, 0.01f)

        val beats = AudioBeatDetector.detectBeats(
            waveformPeaks = listOf(0.2f, 0.9f, 0.2f, 0.2f, 0.95f, 0.2f, 0.2f, 0.92f, 0.2f),
            clipStartMs = 0L,
            clipDurationMs = 8000L
        )
        assertTrue(beats.isNotEmpty())
        manager.execute(SetBeatMarkersCommand(beats))
        manager.execute(AutoCutToBeatsCommand(videoTrackId))
        assertTrue(manager.currentProject.tracks.first().clips.size > 1)
    }

    @Test
    fun openJsonSerialization_cubeLutParser_andSubtitleExports_roundTripCleanly() {
        val manager = CommandHistoryManager(CineProject(name = "Portable Project", fps = 24))
        manager.execute(AddTrackCommand(TrackType.VIDEO, customName = "V3 • B-Roll"))
        val json = ProjectJsonSerializer.toJson(manager.currentProject)
        val restored = ProjectJsonSerializer.fromJson(json)
        assertEquals("Portable Project", restored.name)
        assertEquals(manager.currentProject.tracks.size, restored.tracks.size)
        assertEquals("cineforge.project.v1", restored.formatIdentifier)

        val cubeText = """
            TITLE "Kodak Warm Test"
            LUT_3D_SIZE 2
            0.0 0.0 0.0
            1.0 0.9 0.8
        """.trimIndent()
        val parsedLut = CubeLutParser.parse(cubeText)
        assertEquals("Kodak Warm Test", parsedLut.title)
        assertEquals(2, parsedLut.size)
        assertEquals(3, parsedLut.sampleRgbBias.size)

        val cues = listOf(CaptionCue(startMs = 1000L, endMs = 3500L, text = "Lights, camera, action.", speaker = "Director"))
        val srt = SubtitleExporter.toSrt(cues)
        val vtt = SubtitleExporter.toVtt(cues)
        assertTrue(srt.contains("00:00:01,000 --> 00:00:03,500"))
        assertTrue(vtt.startsWith("WEBVTT"))
        assertTrue(vtt.contains("00:00:01.000 --> 00:00:03.500"))
        assertEquals("00:01:05:12", TimecodeFormatter.format(65_500L, 24))
    }

    @Test
    fun providerAdapters_costEstimation_localVramRecommendations_andSafetyGuardrail() {
        val registry = ProviderRegistry()
        assertEquals(5, registry.allProviders.size)

        val req = VideoGenerationRequest(
            providerId = "google_veo",
            mode = GenerationMode.TEXT_TO_VIDEO,
            prompt = "A lone astronaut walking across sunlit obsidian dunes",
            resolution = ResolutionPreset.FHD_1080P,
            aspectRatio = AspectRatio.RATIO_16_9,
            durationSec = 5,
            fps = 24
        )
        val veoCost = registry.googleVeo.estimateCost(req)
        assertTrue(veoCost.estimatedUsd > 0.0)
        assertFalse(veoCost.isLocalFree)

        val localCost = registry.localServer.estimateCost(req)
        assertEquals(0.0, localCost.estimatedUsd, 0.0001)
        assertTrue(localCost.isLocalFree)

        val recs24Gb = registry.localServer.recommendModelsForVram(24)
        assertTrue(recs24Gb.any { it.modelName.contains("HunyuanVideo") })

        val blocked = PromptSafetyGuardrail.evaluateLocal("A graphic violent video of Senator Smith in a fake arrest scandal")
        assertEquals(SafetyVerdict.BLOCK_PUBLIC_FIGURE_ABUSE, blocked.verdict)

        val warned = PromptSafetyGuardrail.evaluateLocal("Documentary interview style portrait of celebrity chef cooking")
        assertEquals(SafetyVerdict.WARN_LIKENESS, warned.verdict)

        val allowed = PromptSafetyGuardrail.evaluateLocal("Rainy Tokyo street reflected in neon puddles, 35mm lens")
        assertEquals(SafetyVerdict.ALLOW, allowed.verdict)
    }

    @Test
    fun c2paProvenanceBuilder_embedsIsoBoxAndWritesValidSidecar() {
        val tempDir = java.nio.file.Files.createTempDirectory("cineforge_c2pa_test").toFile()
        try {
            val mockMp4 = File(tempDir, "test_export.mp4").apply {
                writeBytes(byteArrayOf(0, 0, 0, 8, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()))
            }
            val baseProject = CineProject(name = "AI Short Film")
            val vTrack = baseProject.tracks.first()
            val aiClip = TimelineClip(
                trackId = vTrack.id,
                name = "AI Opening",
                isAiGenerated = true,
                provenance = C2paClipProvenance(
                    providerId = "google_veo",
                    modelName = "veo-2.0-generate-001",
                    promptSha256 = "abc123",
                    seed = 42L,
                    createdAtIso = "2026-12-03T18:00:00Z"
                )
            )
            val project = baseProject.copy(
                tracks = baseProject.tracks.map { if (it.id == vTrack.id) it.copy(clips = listOf(aiClip)) else it }
            )
            val sidecar = C2paProvenanceBuilder.attachProvenance(
                project = project,
                exportFile = mockMp4,
                formatLabel = "MP4 (H.264)",
                visibleAiLabelIncluded = true,
                embedIsoBmffBox = true
            )
            assertTrue(sidecar.exists())
            assertTrue(sidecar.readText().contains("c2pa.manifest.v2"))
            assertTrue(sidecar.readText().contains("trainedAlgorithmicMedia"))
            assertTrue(C2paProvenanceBuilder.hasEmbeddedC2paBox(mockMp4))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
