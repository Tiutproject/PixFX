package com.example.pixfx.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import com.example.pixfx.engine.Effect
import com.example.pixfx.engine.EffectKind
import com.example.pixfx.engine.Solid3DKind
import com.example.pixfx.engine.Solid3DSpec
import com.example.pixfx.model.Blend
import com.example.pixfx.model.EditorState
import com.example.pixfx.model.GroupType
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
                put("fill", l.fill); put("stroke", l.stroke); put("strokeWidth", l.strokeWidth.toDouble()); put("brush", l.brush)
                put("corner", l.corner.toDouble()); put("shadow", l.shadow); put("visible", l.visible)
                put("text", l.text); put("textSize", l.textSize.toDouble()); put("bold", l.bold); put("italic", l.italic)
                put("fontFile", l.fontPath?.let { File(it).name } ?: JSONObject.NULL)
                put("fontName", l.fontName ?: JSONObject.NULL)
                put("pathData", l.pathData)
                put("points", JSONArray().also { a -> l.points.forEach { p -> a.put(p.x.toDouble()); a.put(p.y.toDouble()) } })
                put("sx", l.sx.toDouble()); put("sy", l.sy.toDouble()); put("flipH", l.flipH); put("flipV", l.flipV); put("blend", l.blend.name); put("locked", l.locked); put("parentId", l.parentId ?: JSONObject.NULL); put("groupType", l.groupType.name)
                put("shadowColor", l.shadowColor); put("shadowBlur", l.shadowBlur.toDouble()); put("shadowDistance", l.shadowDistance.toDouble())
                put("shadowAngle", l.shadowAngle.toDouble()); put("shadowSpread", l.shadowSpread.toDouble())
                put("borderWidth", l.borderWidth.toDouble()); put("borderColor", l.borderColor); put("borderOpacity", l.borderOpacity.toDouble())
                put("borderBlur", l.borderBlur.toDouble()); put("borderInside", l.borderInside)
                put("textAlign", l.textAlign); put("letterSpacing", l.letterSpacing.toDouble()); put("lineSpacing", l.lineSpacing.toDouble())
                put("textCaps", l.textCaps); put("textBgColor", l.textBgColor); put("textBgPadding", l.textBgPadding.toDouble())
                put("effects", JSONArray().also { arr -> l.effects.forEach { e -> arr.put(JSONObject().apply {
                    put("id", e.id); put("kind", e.kind.name); put("enabled", e.enabled)
                    put("p", JSONObject().also { o -> e.p.forEach { (k, v) -> o.put(k, v.toDouble()) } })
                    put("c", JSONObject().also { o -> e.c.forEach { (k, v) -> o.put(k, v) } })
                }) } })
                l.solid?.let { sp -> put("solid", JSONObject().apply {
                    put("kind", sp.kind.name); put("rotX", sp.rotX.toDouble()); put("rotY", sp.rotY.toDouble()); put("rotZ", sp.rotZ.toDouble())
                    put("color", sp.color); put("shine", sp.shine.toDouble()); put("metal", sp.metal.toDouble()); put("lightAngle", sp.lightAngle.toDouble())
                    put("lightElev", sp.lightElev.toDouble()); put("shadow", sp.shadow.toDouble()); put("ambient", sp.ambient.toDouble())
                }) }
                put("filter", JSONObject().apply {
                    put("b", l.filter.brightness.toDouble()); put("c", l.filter.contrast.toDouble())
                    put("s", l.filter.saturation.toDouble()); put("g", l.filter.grayscale); put("sep", l.filter.sepia)
                })
            })
        }
        val root = JSONObject().apply {
            put("version", 2); put("docW", s.docW); put("docH", s.docH); put("background", s.background); put("layers", layers)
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
                fill = o.getInt("fill"), stroke = o.getInt("stroke"), strokeWidth = o.getDouble("strokeWidth").toFloat(), brush = o.optInt("brush", 0),
                corner = o.getDouble("corner").toFloat(), visible = o.getBoolean("visible"),
                text = o.getString("text"), textSize = o.getDouble("textSize").toFloat(),
                bold = o.getBoolean("bold"), italic = o.getBoolean("italic"),
                fontPath = if (o.isNull("fontFile")) null else fontPath(o.getString("fontFile")),
                fontName = if (o.isNull("fontName")) null else o.getString("fontName"),
                pathData = o.optString("pathData", ""),
                points = (0 until pts.length() / 2).map { k -> PointF(pts.getDouble(2 * k).toFloat(), pts.getDouble(2 * k + 1).toFloat()) },
                bitmap = files["images/$id.png"]?.let { BitmapFactory.decodeByteArray(it, 0, it.size) },
                filter = ImageFilter(f.getDouble("b").toFloat(), f.getDouble("c").toFloat(), f.getDouble("s").toFloat(), f.getBoolean("g"), f.getBoolean("sep")),
                blend = runCatching { Blend.valueOf(o.optString("blend", "NORMAL")) }.getOrDefault(Blend.NORMAL),
                locked = o.optBoolean("locked", false), sx = o.optDouble("sx", 1.0).toFloat(), sy = o.optDouble("sy", 1.0).toFloat(), flipH = o.optBoolean("flipH", false), flipV = o.optBoolean("flipV", false),
                parentId = if (o.isNull("parentId") || !o.has("parentId")) null else o.getLong("parentId"),
                groupType = runCatching { GroupType.valueOf(o.optString("groupType", "NORMAL")) }.getOrDefault(GroupType.NORMAL),
                shadow = o.getBoolean("shadow"),
                shadowColor = o.optInt("shadowColor", 0x99000000.toInt()), shadowBlur = o.optDouble("shadowBlur", 12.0).toFloat(),
                shadowDistance = o.optDouble("shadowDistance", 10.0).toFloat(), shadowAngle = o.optDouble("shadowAngle", 45.0).toFloat(),
                shadowSpread = o.optDouble("shadowSpread", 0.0).toFloat(),
                borderWidth = o.optDouble("borderWidth", 0.0).toFloat(), borderColor = o.optInt("borderColor", -1),
                borderOpacity = o.optDouble("borderOpacity", 1.0).toFloat(), borderBlur = o.optDouble("borderBlur", 0.0).toFloat(),
                borderInside = o.optBoolean("borderInside", false),
                textAlign = o.optInt("textAlign", 0), letterSpacing = o.optDouble("letterSpacing", 0.0).toFloat(),
                lineSpacing = o.optDouble("lineSpacing", 1.0).toFloat(), textCaps = o.optInt("textCaps", 0),
                textBgColor = o.optInt("textBgColor", 0), textBgPadding = o.optDouble("textBgPadding", 20.0).toFloat(),
                effects = o.optJSONArray("effects")?.let { arr -> (0 until arr.length()).mapNotNull { k ->
                    val eo = arr.getJSONObject(k)
                    val kind = runCatching { EffectKind.valueOf(eo.getString("kind")) }.getOrNull() ?: return@mapNotNull null
                    val po = eo.getJSONObject("p"); val co = eo.getJSONObject("c")
                    Effect(eo.getLong("id"), kind, eo.optBoolean("enabled", true),
                        po.keys().asSequence().associateWith { key -> po.getDouble(key).toFloat() },
                        co.keys().asSequence().associateWith { key -> co.getInt(key) })
                } } ?: emptyList(),
                solid = o.optJSONObject("solid")?.let { so -> Solid3DSpec(
                    runCatching { Solid3DKind.valueOf(so.getString("kind")) }.getOrDefault(Solid3DKind.CUBE),
                    so.getDouble("rotX").toFloat(), so.getDouble("rotY").toFloat(), so.getDouble("rotZ").toFloat(), so.getInt("color"),
                    so.getDouble("shine").toFloat(), so.getDouble("metal").toFloat(), so.getDouble("lightAngle").toFloat(),
                    so.getDouble("lightElev").toFloat(), so.getDouble("shadow").toFloat(), so.getDouble("ambient").toFloat()) },
            )
        }
        return EditorState(layers, null, root.getInt("docW"), root.getInt("docH"), root.getInt("background"))
    }
}
