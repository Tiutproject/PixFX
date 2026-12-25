package com.example.pixfx.model

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.PointF
import com.example.pixfx.engine.Effect
import com.example.pixfx.engine.Solid3DSpec

enum class LayerType { TEXT, RECT, ELLIPSE, STAR, LINE, PATH, IMAGE, SHAPE, GROUP, SOLID3D }

enum class GroupType { NORMAL, MASK_ON, MASK_OFF }

enum class Blend(val title: String, val mode: BlendMode?) {
    NORMAL("Normal", null), MULTIPLY("Multiply", BlendMode.MULTIPLY), SCREEN("Screen", BlendMode.SCREEN), OVERLAY("Overlay", BlendMode.OVERLAY),
    DARKEN("Darken", BlendMode.DARKEN), LIGHTEN("Lighten", BlendMode.LIGHTEN), COLOR_DODGE("Color Dodge", BlendMode.COLOR_DODGE),
    COLOR_BURN("Color Burn", BlendMode.COLOR_BURN), HARD_LIGHT("Hard Light", BlendMode.HARD_LIGHT), SOFT_LIGHT("Soft Light", BlendMode.SOFT_LIGHT),
    DIFFERENCE("Difference", BlendMode.DIFFERENCE), EXCLUSION("Exclusion", BlendMode.EXCLUSION), ADD("Add", BlendMode.PLUS),
}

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
    val textAlign: Int = 0,            // 0 kiri, 1 tengah, 2 kanan
    val letterSpacing: Float = 0f,     // em
    val lineSpacing: Float = 1f,       // pengali tinggi baris
    val textCaps: Int = 0,             // 0 normal, 1 HURUF BESAR, 2 huruf kecil, 3 Judul
    val textBgColor: Int = 0,          // 0 = tanpa latar
    val textBgPadding: Float = 20f,
    // path bebas (relatif terhadap pusat layer)
    val points: List<PointF> = emptyList(),
    val brush: Int = 0,
    // stiker vektor (path 0..100)
    val pathData: String = "",
    // gambar
    val bitmap: Bitmap? = null,
    val filter: ImageFilter = ImageFilter(),
    val visible: Boolean = true,
    // sistem layer v2
    val blend: Blend = Blend.NORMAL,
    val locked: Boolean = false,
    val parentId: Long? = null,
    val groupType: GroupType = GroupType.NORMAL,
    val effects: List<Effect> = emptyList(),
    val solid: Solid3DSpec? = null,
    // shadow
    val shadowColor: Int = 0x99000000.toInt(),
    val shadowBlur: Float = 12f,
    val shadowDistance: Float = 10f,
    val shadowAngle: Float = 45f,
    val shadowSpread: Float = 0f,
    // border (dari siluet)
    val borderWidth: Float = 0f,
    val borderColor: Int = Color.WHITE,
    val borderOpacity: Float = 1f,
    val borderBlur: Float = 0f,
    val borderInside: Boolean = false,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val sx: Float = 1f,   // stretch horizontal (di atas scale)
    val sy: Float = 1f,   // stretch vertikal
)

data class EditorState(
    val layers: List<Layer> = emptyList(),
    val selectedId: Long? = null,
    val docW: Int = 1080,
    val docH: Int = 1080,
    val background: Int = Color.WHITE,
) {
    val selected: Layer? get() = layers.firstOrNull { it.id == selectedId }
    fun childrenOf(id: Long) = layers.filter { it.parentId == id }
    fun descendantsOf(id: Long): List<Layer> = childrenOf(id).flatMap { listOf(it) + if (it.type == LayerType.GROUP) descendantsOf(it.id) else emptyList() }
}
