package com.nmsd.clipforge.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** File-backed project store. Each project lives in filesDir/projects/<id>/ with a project.json. */
object ProjectRepository {
    private lateinit var root: File
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    private val lock = Any()
    private val _projects = MutableStateFlow<List<Project>>(emptyList())
    val projects: StateFlow<List<Project>> get() = _projects

    fun init(context: Context) {
        if (::root.isInitialized) return
        root = File(context.filesDir, "projects").apply { mkdirs() }
        val loaded = root.listFiles()?.mapNotNull { dir ->
            val f = File(dir, "project.json")
            if (!f.exists()) null else runCatching { json.decodeFromString<Project>(f.readText()) }.getOrNull()
        } ?: emptyList()
        // Anything that was mid-flight when the app died is marked as interrupted so it can be resumed.
        _projects.value = loaded.map {
            if (it.status != ProjectStatus.DONE && it.status != ProjectStatus.FAILED && it.status != ProjectStatus.QUEUED)
                it.copy(status = ProjectStatus.FAILED, error = "Interrupted - tap Resume to continue", statusText = "Interrupted")
            else it
        }.sortedByDescending { it.createdAt }
    }

    fun dir(projectId: String): File = File(root, projectId).apply { mkdirs() }

    fun get(id: String): Project? = _projects.value.firstOrNull { it.id == id }

    fun create(sourceType: String, url: String?, uri: String?, settings: ProjectSettings, title: String): Project {
        val p = Project(
            id = UUID.randomUUID().toString().take(12),
            createdAt = System.currentTimeMillis(),
            sourceType = sourceType, sourceUrl = url, sourceUri = uri,
            settings = settings, title = title,
        )
        save(p)
        return p
    }

    fun update(id: String, block: (Project) -> Project): Project? = synchronized(lock) {
        val current = get(id) ?: return null
        val next = block(current)
        save(next)
        next
    }

    fun updateClip(projectId: String, clipId: String, block: (Clip) -> Clip): Project? =
        update(projectId) { p -> p.copy(clips = p.clips.map { if (it.id == clipId) block(it) else it }) }

    private fun save(p: Project) = synchronized(lock) {
        val d = dir(p.id)
        val tmp = File(d, "project.json.tmp")
        tmp.writeText(json.encodeToString(p))
        tmp.renameTo(File(d, "project.json"))
        _projects.value = (_projects.value.filter { it.id != p.id } + p).sortedByDescending { it.createdAt }
    }

    fun delete(id: String) = synchronized(lock) {
        File(root, id).deleteRecursively()
        _projects.value = _projects.value.filter { it.id != id }
    }
}
