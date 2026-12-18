package com.example.pixfx.model

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.PointF

enum class LayerType { TEXT, RECT, ELLIPSE, STAR, LINE, PATH, IMAGE, SHAPE }

data class ImageFilter(
    val brightness: Float = 0f,   // -1..1
    val contrast: Float = 1f,     // 0..2
    val saturation: Float = 1f,   // 0..2
    val grayscale: Boolean = false,
    val sepia: Boolean = false,
) {
    val isIdentity: Boolean
        get() = brightness == 0f && contrast == 1f && saturation == 1f && !grayscale && !sepia

    fun toColorMatrix(): ColorMatrix {
        val m = ColorMatrix()
        m.setSaturation(if (grayscale) 0f else saturation)
        if (sepia) {
            m.postConcat(ColorMatrix(floatArrayOf(
                .393f, .769f, .189f, 0f, 0f,
                .349f, .686f, .168f, 0f, 0f,
                .272f, .534f, .131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f)))
        }
        val c = contrast
        val t = (-.5f * c + .5f + brightness) * 255f
        m.postConcat(ColorMatrix(floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f)))
        return m
    }
}

/** Satu layer. (x, y) = titik pusat di koordinat dokumen; w/h = ukuran dasar sebelum [scale]. */
data class Layer(
    val id: Long,
    val type: LayerType,
    val name: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rotation: Float = 0f,
    val scale: Float = 1f,
    val opacity: Float = 1f,
    val fill: Int = Color.WHITE,
    val stroke: Int = Color.BLACK,
    val strokeWidth: Float = 0f,
    val corner: Float = 0f,
    val shadow: Boolean = false,
    // teks
    val text: String = "",
    val fontPath: String? = null,
    val fontName: String? = null,
    val textSize: Float = 120f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    // path bebas (relatif terhadap pusat layer)
    val points: List<PointF> = emptyList(),
    // stiker vektor (path 0..100)
    val pathData: String = "",
    // gambar
    val bitmap: Bitmap? = null,
    val filter: ImageFilter = ImageFilter(),
    val visible: Boolean = true,
)

data class EditorState(
    val layers: List<Layer> = emptyList(),
    val selectedId: Long? = null,
    val docW: Int = 1080,
    val docH: Int = 1080,
    val background: Int = Color.WHITE,
) {
    val selected: Layer? get() = layers.firstOrNull { it.id == selectedId }
}
