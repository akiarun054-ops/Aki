package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.engine.ProjectJsonSerializer
import com.example.model.CineProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val updatedAtMs: Long,
    val durationMs: Long,
    val trackCount: Int,
    val fps: Int,
    val aspectRatioLabel: String,
    val projectJson: String
)

@Entity(tableName = "autosave_snapshots")
data class AutosaveSnapshotEntity(
    @PrimaryKey val projectId: String,
    val projectName: String,
    val savedAtMs: Long,
    val snapshotJson: String,
    val uncleanShutdown: Boolean
)

@Entity(tableName = "generation_jobs")
data class GenerationJobEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val providerId: String,
    val mode: String, // T2V, I2V, V2V
    val prompt: String,
    val status: String, // QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED
    val progress: Float,
    val priority: Int,
    val estimatedCostUsd: Double,
    val requestJson: String,
    val outputMediaUri: String? = null,
    val remoteJobId: String? = null,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "render_jobs")
data class RenderJobEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val formatLabel: String,
    val presetLabel: String,
    val status: String, // QUEUED, ENCODING, COMPLETED, FAILED, CANCELLED
    val progress: Float,
    val hardwareAccelerated: Boolean,
    val includesAiLabel: Boolean,
    val outputFilePath: String? = null,
    val c2paManifestPath: String? = null,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "policy_reports")
data class PolicyReportEntity(
    @PrimaryKey val id: String,
    val projectRef: String,
    val category: String,
    val details: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface AutosaveDao {
    @Query("SELECT * FROM autosave_snapshots WHERE uncleanShutdown = 1 ORDER BY savedAtMs DESC LIMIT 1")
    fun observeCrashRecoverySnapshot(): Flow<AutosaveSnapshotEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(snapshot: AutosaveSnapshotEntity)

    @Query("UPDATE autosave_snapshots SET uncleanShutdown = 0 WHERE projectId = :projectId")
    suspend fun markCleanShutdown(projectId: String)

    @Query("DELETE FROM autosave_snapshots WHERE projectId = :projectId")
    suspend fun clearSnapshot(projectId: String)
}

@Dao
interface GenerationJobDao {
    @Query("SELECT * FROM generation_jobs ORDER BY priority DESC, createdAtMs DESC")
    fun observeJobs(): Flow<List<GenerationJobEntity>>

    @Query("SELECT * FROM generation_jobs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): GenerationJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(job: GenerationJobEntity)

    @Query("UPDATE generation_jobs SET priority = :priority WHERE id = :id")
    suspend fun updatePriority(id: String, priority: Int)

    @Query("DELETE FROM generation_jobs WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface RenderJobDao {
    @Query("SELECT * FROM render_jobs ORDER BY createdAtMs DESC")
    fun observeJobs(): Flow<List<RenderJobEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(job: RenderJobEntity)

    @Query("DELETE FROM render_jobs WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PolicyReportDao {
    @Query("SELECT * FROM policy_reports ORDER BY createdAtMs DESC")
    fun observeReports(): Flow<List<PolicyReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(report: PolicyReportEntity)
}

@Database(
    entities = [
        ProjectEntity::class,
        AutosaveSnapshotEntity::class,
        GenerationJobEntity::class,
        RenderJobEntity::class,
        PolicyReportEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class CineForgeDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun autosaveDao(): AutosaveDao
    abstract fun generationJobDao(): GenerationJobDao
    abstract fun renderJobDao(): RenderJobDao
    abstract fun policyReportDao(): PolicyReportDao

    companion object {
        @Volatile
        private var INSTANCE: CineForgeDatabase? = null

        fun getInstance(context: Context): CineForgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CineForgeDatabase::class.java,
                    "cineforge_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class LocalProjectRepository(
    private val context: Context,
    private val db: CineForgeDatabase
) {
    val projects: Flow<List<ProjectEntity>> = db.projectDao().observeProjects()
    val crashRecoverySnapshot: Flow<AutosaveSnapshotEntity?> = db.autosaveDao().observeCrashRecoverySnapshot()
    val generationJobs: Flow<List<GenerationJobEntity>> = db.generationJobDao().observeJobs()
    val renderJobs: Flow<List<RenderJobEntity>> = db.renderJobDao().observeJobs()
    val policyReports: Flow<List<PolicyReportEntity>> = db.policyReportDao().observeReports()

    private val projectsDir: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    suspend fun saveProject(project: CineProject): File = withContext(Dispatchers.IO) {
        val json = ProjectJsonSerializer.toJson(project)
        val file = File(projectsDir, "${project.id}.cineforge.json")
        file.writeText(json)
        db.projectDao().upsert(
            ProjectEntity(
                id = project.id,
                name = project.name,
                updatedAtMs = project.updatedAtMs,
                durationMs = project.totalDurationMs,
                trackCount = project.tracks.size,
                fps = project.fps,
                aspectRatioLabel = project.aspectRatio.label,
                projectJson = json
            )
        )
        file
    }

    suspend fun loadProject(id: String): CineProject? = withContext(Dispatchers.IO) {
        val entity = db.projectDao().getById(id) ?: return@withContext null
        runCatching { ProjectJsonSerializer.fromJson(entity.projectJson) }.getOrNull()
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        db.projectDao().deleteById(id)
        db.autosaveDao().clearSnapshot(id)
        File(projectsDir, "$id.cineforge.json").delete()
    }

    suspend fun saveAutosaveSnapshot(project: CineProject, unclean: Boolean = true) = withContext(Dispatchers.IO) {
        val json = ProjectJsonSerializer.toJson(project)
        db.autosaveDao().upsertSnapshot(
            AutosaveSnapshotEntity(
                projectId = project.id,
                projectName = project.name,
                savedAtMs = System.currentTimeMillis(),
                snapshotJson = json,
                uncleanShutdown = unclean
            )
        )
    }

    suspend fun markCleanShutdown(projectId: String) = withContext(Dispatchers.IO) {
        db.autosaveDao().markCleanShutdown(projectId)
    }

    suspend fun clearRecoverySnapshot(projectId: String) = withContext(Dispatchers.IO) {
        db.autosaveDao().clearSnapshot(projectId)
    }

    suspend fun upsertGenerationJob(job: GenerationJobEntity) = db.generationJobDao().upsert(job)
    suspend fun updateGenerationPriority(id: String, priority: Int) = db.generationJobDao().updatePriority(id, priority)
    suspend fun deleteGenerationJob(id: String) = db.generationJobDao().deleteById(id)

    suspend fun upsertRenderJob(job: RenderJobEntity) = db.renderJobDao().upsert(job)
    suspend fun deleteRenderJob(id: String) = db.renderJobDao().deleteById(id)

    suspend fun submitPolicyReport(report: PolicyReportEntity) = db.policyReportDao().insert(report)
}

/**
 * Manages disk-backed media & proxy caches with configurable size caps and LRU eviction.
 */
class MediaCacheManager(private val context: Context) {
    val mediaCacheDir: File
        get() = File(context.cacheDir, "cineforge_media_cache").apply { mkdirs() }

    val proxyCacheDir: File
        get() = File(context.cacheDir, "cineforge_proxy_cache").apply { mkdirs() }

    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    suspend fun getCacheUsageBytes(): Long = withContext(Dispatchers.IO) {
        directorySize(mediaCacheDir) + directorySize(proxyCacheDir)
    }

    suspend fun getExportsUsageBytes(): Long = withContext(Dispatchers.IO) {
        directorySize(exportsDir)
    }

    suspend fun enforceLimitMb(maxMegabytes: Int): Long = withContext(Dispatchers.IO) {
        val maxBytes = maxMegabytes.coerceAtLeast(64).toLong() * 1024L * 1024L
        val files = (mediaCacheDir.listFiles()?.toList().orEmpty() + proxyCacheDir.listFiles()?.toList().orEmpty())
            .filter { it.isFile }
            .sortedBy { it.lastModified() }
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= maxBytes) break
            val len = file.length()
            if (file.delete()) total -= len
        }
        total
    }

    suspend fun clearAllCaches(): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        listOf(mediaCacheDir, proxyCacheDir).forEach { dir ->
            dir.listFiles()?.forEach { file ->
                val len = file.length()
                if (file.deleteRecursively()) freed += len
            }
        }
        freed
    }

    private fun directorySize(dir: File): Long =
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
