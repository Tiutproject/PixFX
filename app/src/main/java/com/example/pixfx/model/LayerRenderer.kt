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
import androidx.core.graphics.PathParser
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Satu-satunya kode penggambaran: dipakai untuk tampilan layar DAN ekspor, jadi hasilnya identik. */
object LayerRenderer {
    private val fontCache = HashMap<String, Typeface>()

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

    private fun textPaint(l: Layer) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resolveTypeface(l.fontPath, l.bold, l.italic)
        textSize = l.textSize
    }

    /** (jarak baseline dari atas baris, tinggi baris) */
    fun lineMetrics(l: Layer): Pair<Float, Float> {
        val fm = textPaint(l).fontMetrics
        return -fm.ascent to (fm.descent - fm.ascent)
    }

    fun measureText(l: Layer): Layer {
        val p = textPaint(l)
        val lines = l.text.split("\n")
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

    fun drawAll(c: Canvas, layers: List<Layer>) {
        layers.forEach { if (it.visible) drawLayer(c, it) }
    }

    fun drawLayer(c: Canvas, l: Layer) {
        c.save()
        c.translate(l.x, l.y)
        c.rotate(l.rotation)
        c.scale(l.scale, l.scale)
        val pad = l.strokeWidth + 40f
        val sc = c.saveLayerAlpha(
            -l.w / 2 - pad, -l.h / 2 - pad, l.w / 2 + pad, l.h / 2 + pad,
            (l.opacity.coerceIn(0f, 1f) * 255).toInt()
        )
        if (l.shadow) {
            c.save()
            c.translate(10f, 10f)
            body(c, l, 0x66000000, 0x66000000, true)
            c.restore()
        }
        body(c, l, l.fill, l.stroke, false)
        c.restoreToCount(sc)
        c.restore()
    }

    private fun body(c: Canvas, l: Layer, fill: Int, stroke: Int, shadowPass: Boolean) {
        when (l.type) {
            LayerType.TEXT -> {
                val p = textPaint(l)
                val (asc, lh) = lineMetrics(l)
                l.text.split("\n").forEachIndexed { i, line ->
                    val x = -l.w / 2
                    val y = -l.h / 2 + asc + i * lh
                    if (l.strokeWidth > 0f) {
                        p.style = Paint.Style.STROKE
                        p.strokeWidth = l.strokeWidth
                        p.strokeJoin = Paint.Join.ROUND
                        p.color = stroke
                        c.drawText(line, x, y, p)
                    }
                    p.style = Paint.Style.FILL
                    p.color = fill
                    c.drawText(line, x, y, p)
                }
            }
            LayerType.IMAGE -> {
                val b = l.bitmap ?: return
                val dst = RectF(-l.w / 2, -l.h / 2, l.w / 2, l.h / 2)
                val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                if (shadowPass) {
                    p.color = fill
                    c.drawRect(dst, p)
                } else {
                    if (!l.filter.isIdentity) p.colorFilter = ColorMatrixColorFilter(l.filter.toColorMatrix())
                    c.drawBitmap(b, null, dst, p)
                }
            }
            else -> {
                val path = shapePath(l)
                val open = l.type == LayerType.LINE || l.type == LayerType.PATH
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                if (!open) {
                    p.style = Paint.Style.FILL
                    p.color = fill
                    c.drawPath(path, p)
                }
                val sw = if (open) max(l.strokeWidth, 1f) else l.strokeWidth
                if (sw > 0f) {
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = sw
                    p.strokeJoin = Paint.Join.ROUND
                    p.strokeCap = Paint.Cap.ROUND
                    p.color = stroke
                    c.drawPath(path, p)
                }
            }
        }
    }

    fun drawSelection(c: Canvas, l: Layer, viewScale: Float) {
        c.save()
        c.translate(l.x, l.y)
        c.rotate(l.rotation)
        c.scale(l.scale, l.scale)
        val k = viewScale * l.scale
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0xFF2196F3.toInt()
            strokeWidth = 3f / k
            pathEffect = DashPathEffect(floatArrayOf(12f / k, 8f / k), 0f)
        }
        val hw = max(l.w, 40f) / 2 + 6f / k
        val hh = max(l.h, 40f) / 2 + 6f / k
        c.drawRect(-hw, -hh, hw, hh, p)
        c.restore()
    }

    fun hit(l: Layer, px: Float, py: Float): Boolean {
        val a = Math.toRadians(l.rotation.toDouble())
        val dx = px - l.x
        val dy = py - l.y
        val lx = (dx * cos(a) + dy * sin(a)).toFloat() / l.scale
        val ly = (-dx * sin(a) + dy * cos(a)).toFloat() / l.scale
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
