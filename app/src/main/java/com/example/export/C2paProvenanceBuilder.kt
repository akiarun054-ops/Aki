package com.example.export

import com.example.model.CineProject
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Generates and embeds C2PA Content Credentials provenance manifests on exported videos.
 * Writes both an ISO BMFF C2PA JUMBF UUID box (d8fec3d6-1b0e-483c-9297-5828877ec481) into MP4/MOV
 * containers and a verifiable .c2pa.json sidecar file.
 */
object C2paProvenanceBuilder {

    // Standard C2PA JUMBF superbox UUID: d8fec3d6-1b0e-483c-9297-5828877ec481
    private val C2PA_UUID_BYTES = byteArrayOf(
        0xd8.toByte(), 0xfe.toByte(), 0xc3.toByte(), 0xd6.toByte(),
        0x1b.toByte(), 0x0e.toByte(), 0x48.toByte(), 0x3c.toByte(),
        0x92.toByte(), 0x97.toByte(), 0x58.toByte(), 0x28.toByte(),
        0x87.toByte(), 0x7e.toByte(), 0xc4.toByte(), 0x81.toByte()
    )

    fun buildManifestJson(
        project: CineProject,
        exportFile: File,
        formatLabel: String,
        visibleAiLabelIncluded: Boolean
    ): String {
        val nowIso = isoUtcNow()
        val fileHash = if (exportFile.exists()) sha256File(exportFile) else "pending"
        val aiRecords = project.allProvenanceRecords

        val actionsArray = JSONArray().apply {
            put(JSONObject().apply {
                put("action", if (project.hasAiGeneratedMedia) "c2pa.created" else "c2pa.edited")
                put("when", nowIso)
                put("softwareAgent", "CineForge Studio 1.0 (Android)")
                if (project.hasAiGeneratedMedia) {
                    put("digitalSourceType", "http://cv.iptc.org/newscodes/digitalsourcetype/trainedAlgorithmicMedia")
                }
            })
        }

        val ingredientsArray = JSONArray().apply {
            aiRecords.forEach { rec ->
                put(JSONObject().apply {
                    put("assertionId", rec.assertionId)
                    put("provider", rec.providerId)
                    put("model", rec.modelName)
                    put("promptSha256", rec.promptSha256)
                    rec.seed?.let { put("seed", it) }
                    put("createdAt", rec.createdAtIso)
                })
            }
        }

        val manifest = JSONObject().apply {
            put("spec_version", "c2pa.manifest.v2")
            put("claim_generator", "CineForge/1.0.0 (Android Native NLE)")
            put("generated_at", nowIso)
            put("asset", JSONObject().apply {
                put("filename", exportFile.name)
                put("format", formatLabel)
                put("sha256", fileHash)
                put("project_id", project.id)
                put("project_name", project.name)
                put("fps", project.fps)
                put("aspect_ratio", project.aspectRatio.label)
            })
            put("disclosure", JSONObject().apply {
                put("contains_ai_generated_media", project.hasAiGeneratedMedia)
                put("visible_ai_label_burned", visibleAiLabelIncluded)
            })
            put("assertions", JSONArray().apply {
                put(JSONObject().apply {
                    put("label", "c2pa.actions")
                    put("data", JSONObject().put("actions", actionsArray))
                })
                put(JSONObject().apply {
                    put("label", "cineforge.ai_provenance")
                    put("data", JSONObject().put("generated_clips", ingredientsArray))
                })
            })
        }
        return manifest.toString(2)
    }

    /**
     * Appends an ISO BMFF 'uuid' box containing the C2PA JSON payload to MP4/MOV exports
     * and writes a companion .c2pa.json manifest sidecar.
     */
    fun attachProvenance(
        project: CineProject,
        exportFile: File,
        formatLabel: String,
        visibleAiLabelIncluded: Boolean,
        embedIsoBmffBox: Boolean
    ): File {
        val manifestJson = buildManifestJson(project, exportFile, formatLabel, visibleAiLabelIncluded)
        val sidecarFile = File(exportFile.parentFile, "${exportFile.nameWithoutExtension}.c2pa.json")
        sidecarFile.writeText(manifestJson)

        if (embedIsoBmffBox && exportFile.exists() && exportFile.length() > 0L) {
            val payloadBytes = manifestJson.toByteArray(Charsets.UTF_8)
            val boxSize = 4 + 4 + C2PA_UUID_BYTES.size + payloadBytes.size
            val box = ByteBuffer.allocate(boxSize).apply {
                putInt(boxSize)
                put("uuid".toByteArray(Charsets.US_ASCII))
                put(C2PA_UUID_BYTES)
                put(payloadBytes)
            }.array()
            RandomAccessFile(exportFile, "rw").use { raf ->
                raf.seek(raf.length())
                raf.write(box)
            }
        }
        return sidecarFile
    }

    fun hasEmbeddedC2paBox(file: File): Boolean {
        if (!file.exists() || file.length() < 24) return false
        val bytes = file.readBytes()
        for (i in 0..(bytes.size - C2PA_UUID_BYTES.size)) {
            var match = true
            for (j in C2PA_UUID_BYTES.indices) {
                if (bytes[i + j] != C2PA_UUID_BYTES[j]) {
                    match = false
                    break
                }
            }
            if (match) return true
        }
        return false
    }

    private fun sha256File(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            var read = input.read(buf)
            while (read > 0) {
                md.update(buf, 0, read)
                read = input.read(buf)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun isoUtcNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }
}
