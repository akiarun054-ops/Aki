package com.example.engine

import com.example.model.BeatMarker
import com.example.model.CaptionCue
import com.example.model.CineProject
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlin.math.abs

/**
 * Portable, human-readable open JSON format (.cineforge.json, schema v1).
 */
object ProjectJsonSerializer {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(CineProject::class.java).indent("  ")

    fun toJson(project: CineProject): String = adapter.toJson(project)

    fun fromJson(json: String): CineProject {
        return adapter.fromJson(json)
            ?: throw IllegalArgumentException("Invalid CineForge JSON project file.")
    }
}

/**
 * Parses standard DaVinci / Adobe 3D .cube LUT files and computes a compact RGB color bias
 * summary suitable for real-time preview and color pipeline evaluation.
 */
data class ParsedCubeLut(
    val title: String,
    val size: Int,
    val sampleRgbBias: List<Float> // [rShift, gShift, bShift]
)

object CubeLutParser {
    fun parse(content: String, fallbackName: String = "Custom.cube"): ParsedCubeLut {
        var title = fallbackName.removeSuffix(".cube")
        var size = 0
        var rDeltaSum = 0.0
        var gDeltaSum = 0.0
        var bDeltaSum = 0.0
        var count = 0

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            when {
                line.startsWith("TITLE", ignoreCase = true) -> {
                    title = line.substringAfter("TITLE").trim().trim('"').ifBlank { title }
                }
                line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                    size = line.substringAfter("LUT_3D_SIZE").trim().toIntOrNull() ?: 0
                }
                line.first().isDigit() || line.first() == '-' || line.first() == '.' -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3) {
                        val r = parts[0].toDoubleOrNull()
                        val g = parts[1].toDoubleOrNull()
                        val b = parts[2].toDoubleOrNull()
                        if (r != null && g != null && b != null) {
                            val avg = (r + g + b) / 3.0
                            rDeltaSum += (r - avg)
                            gDeltaSum += (g - avg)
                            bDeltaSum += (b - avg)
                            count++
                        }
                    }
                }
            }
        }
        val denom = count.coerceAtLeast(1).toDouble()
        val rBias = (rDeltaSum / denom).toFloat().coerceIn(-0.4f, 0.4f)
        val gBias = (gDeltaSum / denom).toFloat().coerceIn(-0.4f, 0.4f)
        val bBias = (bDeltaSum / denom).toFloat().coerceIn(-0.4f, 0.4f)
        return ParsedCubeLut(
            title = title,
            size = if (size > 0) size else 17,
            sampleRgbBias = listOf(rBias, gBias, bBias)
        )
    }
}

/**
 * Exports editable subtitle tracks to standard SubRip (.srt) and WebVTT (.vtt).
 */
object SubtitleExporter {
    fun toSrt(captions: List<CaptionCue>): String {
        val sorted = captions.sortedBy { it.startMs }
        return buildString {
            sorted.forEachIndexed { index, cue ->
                appendLine(index + 1)
                appendLine("${formatSrtTime(cue.startMs)} --> ${formatSrtTime(cue.endMs)}")
                if (cue.speaker.isNotBlank()) {
                    appendLine("${cue.speaker}: ${cue.text}")
                } else {
                    appendLine(cue.text)
                }
                appendLine()
            }
        }
    }

    fun toVtt(captions: List<CaptionCue>): String {
        val sorted = captions.sortedBy { it.startMs }
        return buildString {
            appendLine("WEBVTT")
            appendLine()
            sorted.forEach { cue ->
                appendLine("${formatVttTime(cue.startMs)} --> ${formatVttTime(cue.endMs)}")
                if (cue.speaker.isNotBlank()) {
                    appendLine("<v ${cue.speaker}>${cue.text}")
                } else {
                    appendLine(cue.text)
                }
                appendLine()
            }
        }
    }

    private fun formatSrtTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val h = safe / 3_600_000L
        val m = (safe % 3_600_000L) / 60_000L
        val s = (safe % 60_000L) / 1000L
        val milli = safe % 1000L
        return "%02d:%02d:%02d,%03d".format(h, m, s, milli)
    }

    private fun formatVttTime(ms: Long): String = formatSrtTime(ms).replace(',', '.')
}

/**
 * Computes transient energy peaks across clip audio waveform buckets for beat snapping & auto-cut.
 */
object AudioBeatDetector {
    fun detectBeats(
        waveformPeaks: List<Float>,
        clipStartMs: Long,
        clipDurationMs: Long,
        sensitivity: Float = 0.68f
    ): List<BeatMarker> {
        if (waveformPeaks.size < 3 || clipDurationMs <= 0L) return emptyList()
        val avg = waveformPeaks.average().toFloat()
        val threshold = (avg * (1.5f - sensitivity * 0.6f)).coerceIn(0.35f, 0.92f)
        val stepMs = clipDurationMs.toFloat() / waveformPeaks.size
        val markers = mutableListOf<BeatMarker>()
        var lastBeatMs = -500L
        for (i in 1 until waveformPeaks.lastIndex) {
            val cur = waveformPeaks[i]
            val prev = waveformPeaks[i - 1]
            val next = waveformPeaks[i + 1]
            if (cur >= threshold && cur >= prev && cur >= next && abs(cur - prev) > 0.04f) {
                val tMs = clipStartMs + (i * stepMs).toLong()
                if (tMs - lastBeatMs >= 350L) {
                    markers.add(BeatMarker(timeMs = tMs, strength = cur.coerceIn(0f, 1f)))
                    lastBeatMs = tMs
                }
            }
        }
        return markers
    }
}
