package com.example.pixfx.data

import android.content.Context
import android.graphics.Bitmap
import com.example.pixfx.model.EditorState
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ProjectMeta(val id: String, val name: String, val w: Int, val h: Int, val modified: Long, val sizeBytes: Long)

/** Proyek disimpan di penyimpanan internal aplikasi: <id>.vpx (data), <id>.png (thumbnail), <id>.json (info). */
class ProjectStore(ctx: Context) {
    private val dir = File(ctx.filesDir, "projects").apply { mkdirs() }

    private fun vpx(id: String) = File(dir, "$id.vpx")
    private fun meta(id: String) = File(dir, "$id.json")
    fun thumbnailFile(id: String) = File(dir, "$id.png")

    @Synchronized
    fun create(name: String, s: EditorState): String {
        val id = UUID.randomUUID().toString().take(8)
        save(id, name, s)
        return id
    }

    @Synchronized
    fun save(id: String, name: String, s: EditorState) {
        val tmp = File(dir, "$id.vpx.tmp")
        tmp.outputStream().use { ProjectIO.write(s, it) }
        tmp.renameTo(vpx(id))
        thumbnailFile(id).outputStream().use { Exporter.thumbnail(s).compress(Bitmap.CompressFormat.PNG, 90, it) }
        meta(id).writeText(
            JSONObject().put("name", name).put("w", s.docW).put("h", s.docH)
                .put("modified", System.currentTimeMillis()).toString()
        )
    }

    @Synchronized
    fun list(): List<ProjectMeta> =
        (dir.listFiles { f -> f.extension == "json" } ?: emptyArray()).mapNotNull { f ->
            runCatching {
                val id = f.nameWithoutExtension
                val o = JSONObject(f.readText())
                ProjectMeta(id, o.getString("name"), o.getInt("w"), o.getInt("h"), o.getLong("modified"), vpx(id).length())
            }.getOrNull()
        }.sortedByDescending { it.modified }

    fun load(id: String, fontPath: (String) -> String?): EditorState? =
        runCatching { vpx(id).inputStream().use { ProjectIO.read(it, fontPath) } }.getOrNull()

    @Synchronized
    fun rename(id: String, name: String) {
        val f = meta(id)
        val o = JSONObject(f.readText()).put("name", name)
        f.writeText(o.toString())
    }

    @Synchronized
    fun duplicate(id: String, newName: String): String {
        val nid = UUID.randomUUID().toString().take(8)
        vpx(id).copyTo(vpx(nid), overwrite = true)
        if (thumbnailFile(id).exists()) thumbnailFile(id).copyTo(thumbnailFile(nid), overwrite = true)
        val o = JSONObject(meta(id).readText()).put("name", newName).put("modified", System.currentTimeMillis())
        meta(nid).writeText(o.toString())
        return nid
    }

    @Synchronized
    fun delete(id: String) {
        vpx(id).delete(); thumbnailFile(id).delete(); meta(id).delete()
    }
}
