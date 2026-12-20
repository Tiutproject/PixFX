package com.example.pixfx.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import com.example.pixfx.model.LayerRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

data class InstalledFont(val name: String, val path: String)

/**
 * Pengelola font. TIDAK menyalin (scraping) daftar font dafont.com: pengguna menjelajah situs lewat WebView,
 * lalu setelah menyetujui, ZIP yang dipilihnya diunduh dari domain dafont.com saja dan font TTF/OTF di dalamnya dipasang.
 * Font juga bisa diimpor dari berkas (.ttf, .otf, atau .zip). Setiap berkas divalidasi sebagai font sebelum dipasang.
 */
class DafontRepository(private val ctx: Context) {
    val dir = File(ctx.filesDir, "fonts").apply { mkdirs() }

    private val client = OkHttpClient.Builder()
        // setiap lompatan (termasuk redirect) harus tetap di domain dafont.com
        .addNetworkInterceptor(Interceptor { chain ->
            val h = chain.request().url.host
            if (!isDafont(h)) throw IOException("Blocked host: $h")
            chain.proceed(chain.request())
        })
        .build()

    private fun isDafont(host: String?) = host != null && (host == "dafont.com" || host.endsWith(".dafont.com"))

    private fun isFontMagic(b: ByteArray): Boolean {
        if (b.size < 12) return false
        val tag = String(b, 0, 4, Charsets.ISO_8859_1)
        return (b[0] == 0.toByte() && b[1] == 1.toByte() && b[2] == 0.toByte() && b[3] == 0.toByte()) || tag == "OTTO" || tag == "true" || tag == "ttcf"
    }

    private fun isZipMagic(b: ByteArray) = b.size > 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte()

    private fun readLimited(input: InputStream, limit: Int = 16 * 1024 * 1024): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw IOException("File too large")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** Simpan jika benar-benar font yang bisa dimuat Android; selain itu dibuang. */
    private fun saveFont(prefix: String, rawName: String, bytes: ByteArray): File? {
        if (!isFontMagic(bytes)) return null
        val base = File(rawName).name.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        val ext = base.substringAfterLast('.', "").lowercase()
        val fileName = if (ext == "ttf" || ext == "otf") base else base + (if (String(bytes, 0, 4, Charsets.ISO_8859_1) == "OTTO") ".otf" else ".ttf")
        val f = File(dir, "${prefix}__$fileName")
        f.writeBytes(bytes)
        LayerRenderer.clearFont(f.absolutePath)
        return try {
            Typeface.createFromFile(f)
            f
        } catch (e: Exception) {
            f.delete(); null
        }
    }

    private fun installZip(input: InputStream, prefix: String): List<File> {
        val saved = mutableListOf<File>()
        ZipInputStream(input).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                val ext = File(e.name).extension.lowercase()
                if (!e.isDirectory && (ext == "ttf" || ext == "otf")) {
                    saveFont(prefix, e.name, readLimited(zip))?.let { saved += it }
                }
                e = zip.nextEntry
            }
        }
        return saved
    }

    /** Unduh ZIP font dari dafont.com (hanya setelah pengguna menyetujui di UI). */
    suspend fun downloadFromUrl(url: String, userAgent: String?, cookie: String?): List<File> = withContext(Dispatchers.IO) {
        val uri = Uri.parse(url)
        if (!isDafont(uri.host)) throw IOException("Domain not allowed")
        val slug = (uri.getQueryParameter("f") ?: uri.lastPathSegment ?: "dafont").replace(Regex("[^A-Za-z0-9_-]"), "_").take(40)
        val req = Request.Builder().url(url)
            .header("User-Agent", userAgent ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
            .header("Referer", "https://www.dafont.com/")
            .apply { if (!cookie.isNullOrBlank()) header("Cookie", cookie) }
            .build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            val body = r.body ?: throw IOException("Empty response")
            val saved = installZip(body.byteStream(), slug)
            if (saved.isEmpty()) throw IOException("No usable font in archive")
            saved
        }
    }

    /** Impor dari berkas yang dipilih pengguna: .ttf, .otf, atau .zip berisi font. */
    suspend fun importUri(uri: Uri): List<File> = withContext(Dispatchers.IO) {
        val cr = ctx.contentResolver
        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "font"
        val ins = cr.openInputStream(uri) ?: throw IOException("Cannot open file")
        val saved: List<File> = ins.use { s ->
            val bytes = readLimited(s)
            if (isZipMagic(bytes)) installZip(ByteArrayInputStream(bytes), "imp") else listOfNotNull(saveFont("imp", name, bytes))
        }
        if (saved.isEmpty()) throw IOException("Not a valid font")
        saved
    }

    fun fontPath(file: String): String? = File(dir, File(file).name).takeIf { it.exists() }?.absolutePath

    fun installed(): List<InstalledFont> =
        (dir.listFiles() ?: emptyArray())
            .filter { it.extension.lowercase() in setOf("ttf", "otf") }
            .sortedBy { it.name.lowercase() }
            .map { InstalledFont(it.nameWithoutExtension.substringAfter("__").replace('_', ' '), it.absolutePath) }

    fun delete(font: InstalledFont) {
        File(font.path).delete()
        LayerRenderer.clearFont(font.path)
    }
}
