package com.example.pixfx.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.os.Build
import com.example.pixfx.model.Compositor
import com.example.pixfx.model.EditorState
import com.example.pixfx.model.LayerRenderer
import com.example.pixfx.model.LayerType
import com.example.pixfx.model.RenderCtx
import java.io.ByteArrayOutputStream

enum class ExportFormat(val ext: String, val mime: String) {
    PNG("png", "image/png"), JPG("jpg", "image/jpeg"), WEBP("webp", "image/webp"), SVG("svg", "image/svg+xml")
}

/** Pengaturan ekspor. width/height = ukuran keluaran (gambar di-"contain" jika rasio berbeda). */
data class ExportOptions(
    val format: ExportFormat = ExportFormat.PNG,
    val width: Int = 1080,
    val height: Int = 1080,
    val quality: Int = 95,
    val transparent: Boolean = true,     // hanya PNG/WebP
    val flattenColor: Int = Color.WHITE, // latar untuk JPG / bila transparansi dimatikan
    val watermark: Boolean = false,
)

class ExportResult(val uri: Uri, val mime: String, val width: Int, val height: Int)

object Exporter {
    /** Render penuh (sinkron, kualitas penuh). Dipakai ekspor dan thumbnail. */
    fun render(s: EditorState, outW: Int, outH: Int, flatten: Int?, watermark: Boolean = false): Bitmap {
        val k = minOf(outW / s.docW.toFloat(), outH / s.docH.toFloat())
        val b = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        if (flatten != null) c.drawColor(flatten)
        c.save()
        c.translate((outW - s.docW * k) / 2f, (outH - s.docH * k) / 2f)
        c.scale(k, k)
        val sc = c.saveLayer(0f, 0f, s.docW.toFloat(), s.docH.toFloat(), null)
        c.drawColor(s.background)
        Compositor.drawAll(c, s.layers, RenderCtx(s.docW, s.docH, s.background, false, k))
        c.restoreToCount(sc)
        c.restore()
        if (watermark) drawWatermark(c, outW, outH)
        return b
    }

    private fun drawWatermark(c: Canvas, w: Int, h: Int) {
        val size = minOf(w, h) * 0.034f
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            color = 0xE6FFFFFF.toInt(); textAlign = android.graphics.Paint.Align.RIGHT
            setShadowLayer(size * 0.18f, 0f, size * 0.06f, 0xAA000000.toInt())
        }
        c.drawText("PixFX", w - size, h - size, p)
    }

    fun render(s: EditorState, opaque: Boolean): Bitmap = render(s, s.docW, s.docH, if (opaque) Color.WHITE else null)

    /** Gambar kecil untuk daftar proyek / template. */
    fun thumbnail(s: EditorState, maxSide: Int = 360): Bitmap {
        val k = maxSide / maxOf(s.docW, s.docH).toFloat()
        return render(s, (s.docW * k).toInt().coerceAtLeast(1), (s.docH * k).toInt().coerceAtLeast(1), Color.WHITE)
    }

    /** Menyimpan ke Pictures/PixFX (PNG/JPG/WebP) atau Download/PixFX (SVG) lewat MediaStore. */
    fun save(ctx: Context, s: EditorState, o: ExportOptions): ExportResult {
        val f = o.format
        val img = f != ExportFormat.SVG
        val name = "PixFX_${System.currentTimeMillis()}.${f.ext}"
        val collection = if (img) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val dir = if (img) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, f.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/PixFX")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val r = ctx.contentResolver
        val uri = r.insert(collection, cv) ?: error("MediaStore insert failed")
        try {
            r.openOutputStream(uri)!!.use { out ->
                when (f) {
                    ExportFormat.SVG -> out.write(SvgExporter.toSvg(s).toByteArray())
                    else -> {
                        val flatten = if (f == ExportFormat.JPG || !o.transparent) o.flattenColor else null
                        val bmp = render(s, o.width, o.height, flatten, o.watermark)
                        val fmt = when (f) {
                            ExportFormat.PNG -> Bitmap.CompressFormat.PNG
                            ExportFormat.JPG -> Bitmap.CompressFormat.JPEG
                            else -> if (Build.VERSION.SDK_INT >= 30) (if (o.quality >= 100) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY)
                            else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                        }
                        val ok = bmp.compress(fmt, o.quality.coerceIn(1, 100), out)
                        bmp.recycle()
                        if (!ok) error("compress failed")
                    }
                }
            }
            cv.clear()
            cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
            r.update(uri, cv, null, null)
        } catch (e: Exception) {
            r.delete(uri, null, null)
            throw e
        }
        return ExportResult(uri, f.mime, o.width, o.height)
    }
}

object SvgExporter {
    private fun col(c: Int) = "#%06X".format(c and 0xFFFFFF)
    private fun a(c: Int) = Color.alpha(c) / 255f
    private fun fillAttr(c: Int) = "fill=\"${col(c)}\" fill-opacity=\"${a(c)}\""
    private fun strokeAttr(c: Int, w: Float) =
        if (w > 0f) "stroke=\"${col(c)}\" stroke-opacity=\"${a(c)}\" stroke-width=\"$w\" stroke-linejoin=\"round\" stroke-linecap=\"round\"" else ""
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun toSvg(s: EditorState): String {
        val sb = StringBuilder()
        sb.append("""<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="${s.docW}" height="${s.docH}" viewBox="0 0 ${s.docW} ${s.docH}">""")
        sb.append("""<defs><filter id="sh" x="-20%" y="-20%" width="150%" height="150%"><feDropShadow dx="10" dy="10" stdDeviation="0" flood-color="#000" flood-opacity="0.4"/></filter></defs>""")
        if (Color.alpha(s.background) > 0) sb.append("""<rect width="100%" height="100%" ${fillAttr(s.background)}/>""")
        for (l in s.layers) {
            if (!l.visible || l.type == LayerType.GROUP) continue
            val sh = if (l.shadow) " filter=\"url(#sh)\"" else ""
            sb.append("""<g transform="translate(${l.x} ${l.y}) rotate(${l.rotation}) scale(${l.scale})" opacity="${l.opacity}"$sh>""")
            val open = l.type == LayerType.LINE || l.type == LayerType.PATH
            when (l.type) {
                LayerType.RECT -> sb.append("""<rect x="${-l.w / 2}" y="${-l.h / 2}" width="${l.w}" height="${l.h}" rx="${l.corner}" ${fillAttr(l.fill)} ${strokeAttr(l.stroke, l.strokeWidth)}/>""")
                LayerType.ELLIPSE -> sb.append("""<ellipse rx="${l.w / 2}" ry="${l.h / 2}" ${fillAttr(l.fill)} ${strokeAttr(l.stroke, l.strokeWidth)}/>""")
                LayerType.STAR, LayerType.LINE, LayerType.PATH -> {
                    val d = LayerRenderer.svgPathData(l)
                    if (d != null) {
                        val fill = if (open) "fill=\"none\"" else fillAttr(l.fill)
                        val sw = if (open) maxOf(l.strokeWidth, 1f) else l.strokeWidth
                        sb.append("""<path d="$d" $fill ${strokeAttr(l.stroke, sw)}/>""")
                    }
                }
                LayerType.SHAPE -> sb.append("""<path transform="scale(${l.w / 100} ${l.h / 100}) translate(-50 -50)" d="${l.pathData}" ${fillAttr(l.fill)} ${strokeAttr(l.stroke, l.strokeWidth / maxOf(l.w / 100f, 0.01f))}/>""")
                LayerType.GROUP -> {}
                LayerType.SOLID3D -> LayerRenderer.solidBitmap(l, 2f)?.let { bmp ->
                    val bos = ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
                    sb.append("""<image x="${-l.w / 2}" y="${-l.h / 2}" width="${l.w}" height="${l.h}" xlink:href="data:image/png;base64,${Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)}"/>""")
                }
                LayerType.TEXT -> {
                    val (asc, lh) = LayerRenderer.lineMetrics(l)
                    val fam = esc(l.fontName ?: "sans-serif")
                    sb.append("""<text font-family="$fam, sans-serif" font-size="${l.textSize}" font-weight="${if (l.bold) "bold" else "normal"}" font-style="${if (l.italic) "italic" else "normal"}" ${fillAttr(l.fill)} ${strokeAttr(l.stroke, l.strokeWidth)} xml:space="preserve">""")
                    LayerRenderer.displayText(l).split("\n").forEachIndexed { i, line ->
                        sb.append("""<tspan x="${-l.w / 2}" y="${-l.h / 2 + asc + i * lh}">${esc(line)}</tspan>""")
                    }
                    sb.append("</text>")
                }
                LayerType.IMAGE -> l.bitmap?.let { bmp ->
                    val baked = LayerRenderer.bakeFilter(bmp, l.filter)
                    val bos = ByteArrayOutputStream()
                    baked.compress(Bitmap.CompressFormat.PNG, 100, bos)
                    val b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                    sb.append("""<image x="${-l.w / 2}" y="${-l.h / 2}" width="${l.w}" height="${l.h}" xlink:href="data:image/png;base64,$b64"/>""")
                }
            }
            sb.append("</g>")
        }
        sb.append("</svg>")
        return sb.toString()
    }
}
