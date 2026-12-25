package com.example.pixfx.model

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.util.LruCache
import androidx.core.graphics.PathParser
import com.example.pixfx.engine.Solid3D
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Menggambar isi sebuah layer (tanpa efek/shadow). Dipakai oleh [Compositor] dan oleh thumbnail. */
object LayerRenderer {
    private val fontCache = ConcurrentHashMap<String, Typeface>()
    private val solidCache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun resolveTypeface(path: String?, bold: Boolean, italic: Boolean): Typeface {
        val base = if (path == null) Typeface.DEFAULT else fontCache.getOrPut(path) {
            runCatching { Typeface.createFromFile(path) }.getOrDefault(Typeface.DEFAULT)
        }
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return Typeface.create(base, style)
    }

    fun clearFont(path: String) { fontCache.remove(path) }

    private fun textPaint(l: Layer) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resolveTypeface(l.fontPath, l.bold, l.italic)
        textSize = l.textSize
        letterSpacing = l.letterSpacing
    }

    fun displayText(l: Layer): String = when (l.textCaps) {
        1 -> l.text.uppercase()
        2 -> l.text.lowercase()
        3 -> l.text.split(" ").joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }
        else -> l.text
    }

    /** (jarak baseline dari atas baris, tinggi baris termasuk jarak antarbaris) */
    fun lineMetrics(l: Layer): Pair<Float, Float> {
        val fm = textPaint(l).fontMetrics
        val natural = fm.descent - fm.ascent
        val lh = natural * l.lineSpacing
        return (lh - natural) / 2f - fm.ascent to lh
    }

    fun measureText(l: Layer): Layer {
        val p = textPaint(l)
        val lines = displayText(l).split("\n")
        val w = lines.maxOf { p.measureText(it) }.coerceAtLeast(20f)
        val lh = lineMetrics(l).second
        return l.copy(w = w, h = lh * lines.size)
    }

    private fun f(v: Float) = (Math.round(v * 100) / 100f).toString()

    fun starPoints(w: Float, h: Float): List<PointF> = (0 until 10).map { i ->
        val a = -PI / 2 + i * PI / 5
        val r = if (i % 2 == 0) 1.0 else 0.42
        PointF((cos(a) * r * w / 2).toFloat(), (sin(a) * r * h / 2).toFloat())
    }

    /** Data path SVG (koordinat lokal layer). Dipakai juga oleh eksportir SVG. */
    fun svgPathData(l: Layer): String? = when (l.type) {
        LayerType.STAR -> "M" + starPoints(l.w, l.h).joinToString("L") { "${f(it.x)} ${f(it.y)}" } + "Z"
        LayerType.LINE -> "M${f(-l.w / 2)} 0L${f(l.w / 2)} 0"
        LayerType.PATH -> {
            val p = l.points
            if (p.size < 2) null else {
                val sb = StringBuilder("M${f(p[0].x)} ${f(p[0].y)}")
                for (i in 1 until p.size - 1) {
                    val mx = (p[i].x + p[i + 1].x) / 2
                    val my = (p[i].y + p[i + 1].y) / 2
                    sb.append("Q${f(p[i].x)} ${f(p[i].y)} ${f(mx)} ${f(my)}")
                }
                sb.append("L${f(p.last().x)} ${f(p.last().y)}")
                sb.toString()
            }
        }
        else -> null
    }

    private fun shapePath(l: Layer): Path {
        val r = RectF(-l.w / 2, -l.h / 2, l.w / 2, l.h / 2)
        return when (l.type) {
            LayerType.RECT -> Path().apply { addRoundRect(r, l.corner, l.corner, Path.Direction.CW) }
            LayerType.ELLIPSE -> Path().apply { addOval(r, Path.Direction.CW) }
            LayerType.SHAPE -> PathParser.createPathFromPathData(l.pathData).apply {
                transform(Matrix().apply { setTranslate(-50f, -50f); postScale(l.w / 100f, l.h / 100f) })
            }
            else -> svgPathData(l)?.let { PathParser.createPathFromPathData(it) } ?: Path()
        }
    }

    fun solidBitmap(l: Layer, detail: Float): Bitmap? {
        val spec = l.solid ?: return null
        val px = (((max(l.w, l.h) * detail).toInt().coerceIn(96, 768) + 31) / 32) * 32
        val key = "${spec.hashCode()}|$px"
        solidCache.get(key)?.let { return it }
        val img = Solid3D.render(spec, px)
        val bmp = Bitmap.createBitmap(img.px, img.w, img.h, Bitmap.Config.ARGB_8888)
        solidCache.put(key, bmp)
        return bmp
    }

    /** Menggambar isi layer di titik (0,0) = pusat layer. [detail] = piksel raster per satuan layer. */
    fun drawBody(c: Canvas, l: Layer, detail: Float = 1f) {
        when (l.type) {
            LayerType.GROUP -> {}
            LayerType.TEXT -> {
                val p = textPaint(l)
                val (asc, lh) = lineMetrics(l)
                val lines = displayText(l).split("\n")
                if (Color_alpha(l.textBgColor) > 0) {
                    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = l.textBgColor }
                    val pad = l.textBgPadding
                    c.drawRoundRect(-l.w / 2 - pad, -l.h / 2 - pad * 0.5f, l.w / 2 + pad, l.h / 2 + pad * 0.5f, pad, pad, bg)
                }
                lines.forEachIndexed { i, line ->
                    val lw = p.measureText(line)
                    val x = when (l.textAlign) { 1 -> -lw / 2; 2 -> l.w / 2 - lw; else -> -l.w / 2 }
                    val y = -l.h / 2 + asc + i * lh
                    if (l.strokeWidth > 0f) {
                        p.style = Paint.Style.STROKE; p.strokeWidth = l.strokeWidth; p.strokeJoin = Paint.Join.ROUND; p.color = l.stroke
                        c.drawText(line, x, y, p)
                    }
                    p.style = Paint.Style.FILL; p.color = l.fill
                    c.drawText(line, x, y, p)
                }
            }
            LayerType.IMAGE -> {
                val b = l.bitmap ?: return
                val dst = RectF(-l.w / 2, -l.h / 2, l.w / 2, l.h / 2)
                val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                if (!l.filter.isIdentity) p.colorFilter = ColorMatrixColorFilter(l.filter.toColorMatrix())
                c.drawBitmap(b, null, dst, p)
            }
            LayerType.SOLID3D -> {
                val b = solidBitmap(l, detail) ?: return
                c.drawBitmap(b, null, RectF(-l.w / 2, -l.h / 2, l.w / 2, l.h / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            }
            else -> {
                val path = shapePath(l)
                val open = l.type == LayerType.LINE || l.type == LayerType.PATH
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                if (!open) { p.style = Paint.Style.FILL; p.color = l.fill; c.drawPath(path, p) }
                val sw = if (open) max(l.strokeWidth, 1f) else l.strokeWidth
                if (sw > 0f) {
                    p.style = Paint.Style.STROKE; p.strokeWidth = sw; p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.ROUND; p.color = l.stroke
                    if (l.type == LayerType.PATH) p.applyBrush(l.brush)
                    c.drawPath(path, p)
                }
            }
        }
    }

    private fun Color_alpha(c: Int) = c ushr 24

    /** Setengah ukuran kotak seleksi (satuan dokumen, bingkai layer yang diputar) + sedikit jarak. */
    private fun halfExtents(l: Layer, viewScale: Float): Pair<Float, Float> =
        (max(l.w, 40f) / 2f * l.scale * l.sx + 5f / viewScale) to (max(l.h, 40f) / 2f * l.scale * l.sy + 5f / viewScale)

    /** Urutan handle: 0 KiriAtas, 1 Atas, 2 KananAtas, 3 Kanan, 4 KananBawah, 5 Bawah, 6 KiriBawah, 7 Kiri. */
    private fun handlePoints(hw: Float, hh: Float) = listOf(
        -hw to -hh, 0f to -hh, hw to -hh, hw to 0f, hw to hh, 0f to hh, -hw to hh, -hw to 0f)

    /** Kotak seleksi putih + 8 handle bulat. Digambar tanpa skala layer agar bulatan tidak terdistorsi saat stretch. */
    fun drawSelection(c: Canvas, l: Layer, viewScale: Float, handles: Boolean = true) {
        c.save()
        c.translate(l.x, l.y)
        c.rotate(l.rotation)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFFFFFFF.toInt(); strokeWidth = 2f / viewScale }
        val (hw, hh) = halfExtents(l, viewScale)
        c.drawRect(-hw, -hh, hw, hh, line)
        if (handles) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
            val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF0A1020.toInt(); strokeWidth = 1.2f / viewScale }
            for ((x, y) in handlePoints(hw, hh)) { c.drawCircle(x, y, 7f / viewScale, fill); c.drawCircle(x, y, 7f / viewScale, rim) }
        }
        c.restore()
    }

    /** Indeks handle yang disentuh (0..7) atau -1. */
    fun handleIndexAt(l: Layer, px: Float, py: Float, viewScale: Float): Int {
        if (l.type == LayerType.GROUP) return -1
        val a = Math.toRadians(l.rotation.toDouble())
        val dx = px - l.x; val dy = py - l.y
        val lx = (dx * cos(a) + dy * sin(a)).toFloat()
        val ly = (-dx * sin(a) + dy * cos(a)).toFloat()
        val (hw, hh) = halfExtents(l, viewScale)
        val reach = 30f / viewScale
        var best = -1; var bestD = Float.MAX_VALUE
        handlePoints(hw, hh).forEachIndexed { i, (x, y) ->
            val d = kotlin.math.hypot(lx - x, ly - y)
            if (d < reach && d < bestD) { best = i; bestD = d }
        }
        return best
    }

    fun hit(l: Layer, px: Float, py: Float): Boolean {
        if (l.type == LayerType.GROUP) return false
        val a = Math.toRadians(l.rotation.toDouble())
        val dx = px - l.x
        val dy = py - l.y
        val lx = (dx * cos(a) + dy * sin(a)).toFloat() / (l.scale * l.sx)
        val ly = (-dx * sin(a) + dy * cos(a)).toFloat() / (l.scale * l.sy)
        return abs(lx) <= max(l.w, 40f) / 2 && abs(ly) <= max(l.h, 40f) / 2
    }

    fun bakeFilter(src: Bitmap, filter: ImageFilter): Bitmap {
        if (filter.isIdentity) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(filter.toColorMatrix()) }
        Canvas(out).drawBitmap(src, 0f, 0f, p)
        return out
    }
}
