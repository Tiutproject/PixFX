package com.example.pixfx.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import com.example.pixfx.model.EditorState
import com.example.pixfx.model.ImageFilter
import com.example.pixfx.model.Layer
import com.example.pixfx.model.LayerType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Format proyek `.vpx`: ZIP berisi project.json + images/<id>.png. */
object ProjectIO {
    fun write(s: EditorState, out: OutputStream) {
        val layers = JSONArray()
        s.layers.forEach { l ->
            layers.put(JSONObject().apply {
                put("id", l.id); put("type", l.type.name); put("name", l.name)
                put("x", l.x.toDouble()); put("y", l.y.toDouble()); put("w", l.w.toDouble()); put("h", l.h.toDouble())
                put("rotation", l.rotation.toDouble()); put("scale", l.scale.toDouble()); put("opacity", l.opacity.toDouble())
                put("fill", l.fill); put("stroke", l.stroke); put("strokeWidth", l.strokeWidth.toDouble())
                put("corner", l.corner.toDouble()); put("shadow", l.shadow); put("visible", l.visible)
                put("text", l.text); put("textSize", l.textSize.toDouble()); put("bold", l.bold); put("italic", l.italic)
                put("fontFile", l.fontPath?.let { File(it).name } ?: JSONObject.NULL)
                put("fontName", l.fontName ?: JSONObject.NULL)
                put("pathData", l.pathData)
                put("points", JSONArray().also { a -> l.points.forEach { p -> a.put(p.x.toDouble()); a.put(p.y.toDouble()) } })
                put("filter", JSONObject().apply {
                    put("b", l.filter.brightness.toDouble()); put("c", l.filter.contrast.toDouble())
                    put("s", l.filter.saturation.toDouble()); put("g", l.filter.grayscale); put("sep", l.filter.sepia)
                })
            })
        }
        val root = JSONObject().apply {
            put("version", 1); put("docW", s.docW); put("docH", s.docH); put("background", s.background); put("layers", layers)
        }
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("project.json")); z.write(root.toString().toByteArray()); z.closeEntry()
            s.layers.forEach { l ->
                l.bitmap?.let { b ->
                    z.putNextEntry(ZipEntry("images/${l.id}.png"))
                    b.compress(Bitmap.CompressFormat.PNG, 100, z)
                    z.closeEntry()
                }
            }
        }
    }

    fun read(input: InputStream, fontPath: (String) -> String?): EditorState {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(input).use { z ->
            var e = z.nextEntry
            while (e != null) { if (!e.isDirectory) files[e.name] = z.readBytes(); e = z.nextEntry }
        }
        val root = JSONObject(String(files["project.json"] ?: error("project.json missing")))
        val arr = root.getJSONArray("layers")
        val layers = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val id = o.getLong("id")
            val pts = o.getJSONArray("points")
            val f = o.getJSONObject("filter")
            Layer(
                id = id, type = LayerType.valueOf(o.getString("type")), name = o.getString("name"),
                x = o.getDouble("x").toFloat(), y = o.getDouble("y").toFloat(),
                w = o.getDouble("w").toFloat(), h = o.getDouble("h").toFloat(),
                rotation = o.getDouble("rotation").toFloat(), scale = o.getDouble("scale").toFloat(),
                opacity = o.getDouble("opacity").toFloat(),
                fill = o.getInt("fill"), stroke = o.getInt("stroke"), strokeWidth = o.getDouble("strokeWidth").toFloat(),
                corner = o.getDouble("corner").toFloat(), shadow = o.getBoolean("shadow"), visible = o.getBoolean("visible"),
                text = o.getString("text"), textSize = o.getDouble("textSize").toFloat(),
                bold = o.getBoolean("bold"), italic = o.getBoolean("italic"),
                fontPath = if (o.isNull("fontFile")) null else fontPath(o.getString("fontFile")),
                fontName = if (o.isNull("fontName")) null else o.getString("fontName"),
                pathData = o.optString("pathData", ""),
                points = (0 until pts.length() / 2).map { k -> PointF(pts.getDouble(2 * k).toFloat(), pts.getDouble(2 * k + 1).toFloat()) },
                bitmap = files["images/$id.png"]?.let { BitmapFactory.decodeByteArray(it, 0, it.size) },
                filter = ImageFilter(f.getDouble("b").toFloat(), f.getDouble("c").toFloat(), f.getDouble("s").toFloat(), f.getBoolean("g"), f.getBoolean("sep")),
            )
        }
        return EditorState(layers, null, root.getInt("docW"), root.getInt("docH"), root.getInt("background"))
    }
}
