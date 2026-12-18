package com.example.pixfx.data

import android.content.Context
import androidx.core.text.HtmlCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.zip.ZipInputStream

data class FontItem(val slug: String, val name: String)
data class InstalledFont(val name: String, val path: String)

/**
 * dafont.com tidak punya API resmi. Daftar font diambil dengan membaca HTML halaman pencarian,
 * dan file ZIP diunduh dari dl.dafont.com. Jika dafont mengubah markup-nya, perbarui [LINK_REGEX].
 */
class DafontRepository(ctx: Context) {
    private val client = OkHttpClient()
    val dir = File(ctx.filesDir, "fonts").apply { mkdirs() }

    private fun get(url: String) = client.newCall(
        Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
            .header("Referer", "https://www.dafont.com/")
            .build()
    ).execute()

    suspend fun search(query: String): List<FontItem> = withContext(Dispatchers.IO) {
        val url = if (query.isBlank()) "https://www.dafont.com/top.php"
        else "https://www.dafont.com/search.php?q=${URLEncoder.encode(query.trim(), "UTF-8")}"
        val html = get(url).use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body!!.string()
        }
        LINK_REGEX.findAll(html)
            .map { FontItem(it.groupValues[1], HtmlCompat.fromHtml(it.groupValues[2], 0).toString().trim()) }
            .filter { it.name.isNotBlank() }
            .distinctBy { it.slug }
            .take(60)
            .toList()
    }

    /** Unduh ZIP, ekstrak semua .ttf/.otf ke penyimpanan internal aplikasi. */
    suspend fun download(item: FontItem): List<File> = withContext(Dispatchers.IO) {
        val saved = mutableListOf<File>()
        get("https://dl.dafont.com/dl/?f=${item.slug}").use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            ZipInputStream(r.body!!.byteStream()).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    val base = File(e.name).name // hanya nama file -> aman dari zip-slip
                    val ext = base.substringAfterLast('.', "").lowercase()
                    if (!e.isDirectory && (ext == "ttf" || ext == "otf")) {
                        val out = File(dir, "${item.slug}__$base")
                        out.outputStream().use { zip.copyTo(it) }
                        saved += out
                    }
                    e = zip.nextEntry
                }
            }
        }
        if (saved.isEmpty()) throw IOException("No font file in archive")
        saved
    }

    fun fontPath(file: String): String? = File(dir, File(file).name).takeIf { it.exists() }?.absolutePath

    fun installed(): List<InstalledFont> =
        (dir.listFiles() ?: emptyArray())
            .filter { it.extension.lowercase() in setOf("ttf", "otf") }
            .sortedBy { it.name.lowercase() }
            .map { InstalledFont(it.nameWithoutExtension.substringAfter("__"), it.absolutePath) }

    fun delete(font: InstalledFont) { File(font.path).delete() }

    companion object {
        private val LINK_REGEX = Regex("""<a[^>]+href="/([a-z0-9_\-]+)\.font"[^>]*>([^<]+)</a>""", RegexOption.IGNORE_CASE)
    }
}
