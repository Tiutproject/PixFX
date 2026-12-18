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
import com.example.pixfx.model.EditorState
import com.example.pixfx.model.LayerRenderer
import com.example.pixfx.model.LayerType
import java.io.ByteArrayOutputStream

enum class ExportFormat(val ext: String, val mime: String) {
    PNG("png", "image/png"), JPG("jpg", "image/jpeg"), SVG("svg", "image/svg+xml")
}

object Exporter {
    fun render(s: EditorState, opaque: Boolean): Bitmap {
        val b = Bitmap.createBitmap(s.docW, s.docH, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        if (opaque) c.drawColor(Color.WHITE)
        c.drawColor(s.background)
        LayerRenderer.drawAll(c, s.layers)
        return b
    }

    /** Gambar kecil untuk daftar proyek / template. */
    fun thumbnail(s: EditorState, maxSide: Int = 360): Bitmap {
        val k = maxSide / maxOf(s.docW, s.docH).toFloat()
        val b = Bitmap.createBitmap((s.docW * k).toInt().coerceAtLeast(1), (s.docH * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(k, k)
        c.drawColor(Color.WHITE)
        c.drawColor(s.background)
        LayerRenderer.drawAll(c, s.layers)
        return b
    }

    /** Menyimpan ke Pictures/VectorPixel (PNG/JPG) atau Download/VectorPixel (SVG) lewat MediaStore. */
    fun save(ctx: Context, s: EditorState, f: ExportFormat): Uri {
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
                    ExportFormat.PNG -> render(s, false).compress(Bitmap.CompressFormat.PNG, 100, out)
                    ExportFormat.JPG -> render(s, true).compress(Bitmap.CompressFormat.JPEG, 95, out)
                    ExportFormat.SVG -> out.write(SvgExporter.toSvg(s).toByteArray())
                }
            }
            cv.clear()
            cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
            r.update(uri, cv, null, null)
        } catch (e: Exception) {
            r.delete(uri, null, null)
            throw e
        }
        return uri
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
            if (!l.visible) continue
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
                LayerType.TEXT -> {
                    val (asc, lh) = LayerRenderer.lineMetrics(l)
                    val fam = esc(l.fontName ?: "sans-serif")
                    sb.append("""<text font-family="$fam, sans-serif" font-size="${l.textSize}" font-weight="${if (l.bold) "bold" else "normal"}" font-style="${if (l.italic) "italic" else "normal"}" ${fillAttr(l.fill)} ${strokeAttr(l.stroke, l.strokeWidth)} xml:space="preserve">""")
                    l.text.split("\n").forEachIndexed { i, line ->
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
