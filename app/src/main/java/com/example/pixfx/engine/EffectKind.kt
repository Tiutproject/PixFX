package com.example.pixfx.engine

/** Parameter angka (slider) dan warna. Nilai spasial (px) dihitung pada skala layer 1:1. */
class P(val key: String, val label: String, val min: Float, val max: Float, val def: Float)
class CP(val key: String, val label: String, val def: Int)

enum class Cat(val title: String) {
    COLOR("Color & Light"), BLUR("Blur"), MATTE("Matte / Key"), FX("Retro & Glitch"),
    EDGE("Stroke / Bevel / Shadow"), GRADE("Coloring"),
}

private fun cx() = P("x", "Center X", 0f, 1f, 0.5f)
private fun cy() = P("y", "Center Y", 0f, 1f, 0.5f)
private const val WHITE = 0xFFFFFFFF.toInt()
private const val BLACK = 0xFF000000.toInt()

enum class EffectKind(val title: String, val cat: Cat, val ps: List<P> = emptyList(), val cs: List<CP> = emptyList()) {
    // ---- Color & Light ----
    COLORING("Coloring", Cat.COLOR, listOf(P("amount", "Amount", 0f, 100f, 100f)), listOf(CP("color", "Color", 0xFF4FC3F7.toInt()))),
    BLUR("Blur", Cat.COLOR, listOf(P("radius", "Radius", 0f, 100f, 12f))),
    GLOW("Glow", Cat.COLOR, listOf(P("radius", "Radius", 0f, 100f, 18f), P("intensity", "Intensity", 0f, 300f, 100f))),
    INNER_GLOW("Inner Glow", Cat.COLOR, listOf(P("radius", "Radius", 1f, 80f, 16f), P("intensity", "Intensity", 0f, 300f, 100f)), listOf(CP("color", "Color", WHITE))),
    HALFTONE("Halftone Dots", Cat.COLOR, listOf(P("size", "Dot size", 4f, 60f, 14f), P("angle", "Angle", 0f, 90f, 45f))),
    THRESHOLD("Threshold", Cat.COLOR, listOf(P("level", "Level", 0f, 255f, 128f))),
    GRADIENT_OVERLAY("Gradient Overlay", Cat.COLOR, listOf(P("angle", "Angle", 0f, 360f, 90f), P("opacity", "Opacity", 0f, 100f, 100f)),
        listOf(CP("c1", "Color 1", 0xFFFF6A88.toInt()), CP("c2", "Color 2", 0xFF4A6CF7.toInt()))),
    GRADIENT_OVERLAY4("Gradient Overlay 4 Colors", Cat.COLOR, listOf(P("opacity", "Opacity", 0f, 100f, 100f)),
        listOf(CP("c1", "Top left", 0xFFFF5F6D.toInt()), CP("c2", "Top right", 0xFFFFC371.toInt()), CP("c3", "Bottom left", 0xFF4A6CF7.toInt()), CP("c4", "Bottom right", 0xFF43E97B.toInt()))),
    BRIGHTNESS_CONTRAST("Brightness & Contrast", Cat.COLOR, listOf(P("brightness", "Brightness", -100f, 100f, 15f), P("contrast", "Contrast", -100f, 100f, 15f))),
    EXPOSURE_GAMMA("Exposure & Gamma", Cat.COLOR, listOf(P("exposure", "Exposure", -3f, 3f, 0.5f), P("gamma", "Gamma", 0.2f, 3f, 1f))),
    RGB_SPLIT("RGB Split", Cat.COLOR, listOf(P("distance", "Distance", 0f, 60f, 8f), P("angle", "Angle", 0f, 360f, 0f))),
    LIGHT_GLOW("Light Glow", Cat.COLOR, listOf(P("radius", "Radius", 1f, 100f, 24f), P("intensity", "Intensity", 0f, 300f, 110f), P("threshold", "Threshold", 0f, 255f, 150f))),
    DARK_GLOW("Dark Glow", Cat.COLOR, listOf(P("radius", "Radius", 1f, 100f, 24f), P("intensity", "Intensity", 0f, 300f, 100f), P("threshold", "Threshold", 0f, 255f, 110f))),
    INVERT("Invert", Cat.COLOR, listOf(P("amount", "Amount", 0f, 100f, 100f))),
    SATURATION("Saturation", Cat.COLOR, listOf(P("amount", "Amount", -100f, 100f, 40f))),
    VIBRANCE("Vibrance", Cat.COLOR, listOf(P("amount", "Amount", -100f, 100f, 50f))),
    RAYS("Rays", Cat.COLOR, listOf(P("length", "Length", 0f, 100f, 70f), P("intensity", "Intensity", 0f, 300f, 120f), P("threshold", "Threshold", 0f, 255f, 170f), cx(), cy()), listOf(CP("tint", "Tint", WHITE))),
    SOLID_COLOR("Solid Color", Cat.COLOR, listOf(P("opacity", "Opacity", 0f, 100f, 100f)), listOf(CP("color", "Color", WHITE))),
    GRADIENT_MAP("Gradient Map", Cat.COLOR, listOf(P("amount", "Amount", 0f, 100f, 100f)),
        listOf(CP("c1", "Shadows", 0xFF0B0B2B.toInt()), CP("c2", "Midtones", 0xFFB5179E.toInt()), CP("c3", "Highlights", 0xFFFFE6A7.toInt()))),
    GRADIENT_SPECTRAL("Gradient Spectral", Cat.COLOR, listOf(P("offset", "Hue offset", 0f, 360f, 200f), P("range", "Hue range", 0f, 360f, 280f), P("saturation", "Saturation", 0f, 100f, 90f))),
    POSTERIZE("Posterize", Cat.COLOR, listOf(P("levels", "Levels", 2f, 16f, 5f))),

    // ---- Blur ----
    DIRECTIONAL_BLUR("Directional Blur", Cat.BLUR, listOf(P("distance", "Distance", 0f, 120f, 30f), P("angle", "Angle", 0f, 360f, 0f))),
    BOX_BLUR("Box Blur", Cat.BLUR, listOf(P("radius", "Radius", 0f, 60f, 8f))),
    SPIN_BLUR("Spin Blur", Cat.BLUR, listOf(P("angle", "Angle", 0f, 90f, 20f), cx(), cy())),
    ZOOM_BLUR("Zoom Blur", Cat.BLUR, listOf(P("strength", "Strength", 0f, 100f, 30f), cx(), cy())),
    GAUSSIAN_BLUR("Gaussian Blur", Cat.BLUR, listOf(P("radius", "Radius", 0f, 100f, 14f))),
    MOSAIC_BLUR("Mosaic Blur", Cat.BLUR, listOf(P("size", "Block size", 2f, 80f, 16f))),

    // ---- Matte / Mask / Key ----
    CHROMA_KEY("Chroma Key", Cat.MATTE, listOf(P("tolerance", "Tolerance", 0f, 100f, 35f), P("softness", "Softness", 0f, 100f, 15f)), listOf(CP("color", "Key color", 0xFF00B140.toInt()))),
    LUMA_KEY("Luma Key", Cat.MATTE, listOf(P("level", "Level", 0f, 255f, 40f), P("softness", "Softness", 0f, 100f, 20f), P("invert", "Invert (0/1)", 0f, 1f, 0f))),
    VIGNETTE("Vignette", Cat.MATTE, listOf(P("size", "Size", 0f, 100f, 55f), P("softness", "Softness", 0f, 100f, 60f), P("darkness", "Darkness", 0f, 100f, 70f))),
    SOLID_MATTE("Solid Matte", Cat.MATTE, listOf(P("opacity", "Opacity", 0f, 100f, 100f)), listOf(CP("color", "Color", BLACK))),
    MATTE_CHOKER("Matte Choker", Cat.MATTE, listOf(P("amount", "Choke / Spread", -40f, 40f, 6f))),
    COPY_BACKGROUND("Copy Background", Cat.MATTE, listOf(P("opacity", "Opacity", 0f, 100f, 100f))),

    // ---- Effect+ building blocks ----
    FILM_GRAIN("Film Grain", Cat.FX, listOf(P("amount", "Amount", 0f, 100f, 30f), P("size", "Grain size", 1f, 8f, 2f), P("seed", "Seed", 0f, 100f, 1f))),
    SCANLINES("Scanlines", Cat.FX, listOf(P("opacity", "Opacity", 0f, 100f, 35f), P("spacing", "Spacing", 2f, 16f, 4f))),
    CRT_CURVE("CRT Curve", Cat.FX, listOf(P("amount", "Curvature", 0f, 100f, 35f))),
    GLITCH("Glitch", Cat.FX, listOf(P("amount", "Amount", 0f, 100f, 40f), P("slices", "Slices", 1f, 30f, 8f), P("seed", "Seed", 0f, 100f, 3f))),
    VHS_WOBBLE("VHS Wobble", Cat.FX, listOf(P("amount", "Amount", 0f, 60f, 8f), P("frequency", "Frequency", 1f, 40f, 12f), P("seed", "Seed", 0f, 100f, 2f))),

    // ---- Stroke / Bevel / Shadow ----
    CARTOON_OUTLINE("Cartoon Outline", Cat.EDGE, listOf(P("thickness", "Thickness", 0f, 10f, 2f), P("threshold", "Threshold", 0f, 100f, 30f), P("levels", "Color levels", 2f, 10f, 5f))),
    EDGE_COLORIZE("Edge Colorize", Cat.EDGE, listOf(P("strength", "Strength", 0f, 100f, 100f), P("threshold", "Threshold", 0f, 100f, 25f), P("thickness", "Thickness", 0f, 10f, 1.5f)), listOf(CP("color", "Color", 0xFF00E5FF.toInt()))),
    EDGE_LINE("Edge Line", Cat.EDGE, listOf(P("thickness", "Thickness", 0f, 10f, 2f), P("threshold", "Threshold", 0f, 100f, 25f), P("keep", "Keep image (0/1)", 0f, 1f, 0f)), listOf(CP("color", "Color", WHITE))),
    GRADIENT_SHADOWS("Gradient Shadows", Cat.EDGE, listOf(P("distance", "Distance", 0f, 120f, 30f), P("angle", "Angle", 0f, 360f, 60f), P("blur", "Blur", 0f, 80f, 14f), P("opacity", "Opacity", 0f, 100f, 75f)),
        listOf(CP("c1", "Near color", 0xFFFF5F6D.toInt()), CP("c2", "Far color", 0xFF4A6CF7.toInt()))),
    SABER("Saber", Cat.EDGE, listOf(P("radius", "Glow radius", 1f, 80f, 20f), P("intensity", "Intensity", 0f, 300f, 150f), P("thickness", "Core thickness", 0f, 12f, 3f)), listOf(CP("color", "Color", 0xFF29B6F6.toInt()))),
    SOFT_BORDER("Soft Border", Cat.EDGE, listOf(P("feather", "Feather", 1f, 80f, 14f))),
    CHROME_3D("3D Chrome", Cat.EDGE, listOf(P("strength", "Strength", 0f, 100f, 90f), P("smooth", "Smoothness", 1f, 40f, 6f)), listOf(CP("c1", "Dark", 0xFF10131A.toInt()), CP("c2", "Light", 0xFFF4F7FF.toInt()))),

    // ---- Coloring ----
    CINEMATIC_FILTER("Cinematic Filter", Cat.GRADE, listOf(P("strength", "Strength", 0f, 100f, 70f), P("contrast", "Contrast", 0f, 100f, 25f))),
    CINEMATIC_GRADE("Cinematic Color Grade", Cat.GRADE, listOf(P("balance", "Balance", -100f, 100f, 0f), P("contrast", "Contrast", -100f, 100f, 15f), P("saturation", "Saturation", -100f, 100f, 10f), P("fade", "Fade", 0f, 100f, 8f)),
        listOf(CP("shadow", "Shadow tint", 0xFF1B6F8A.toInt()), CP("highlight", "Highlight tint", 0xFFFFB067.toInt()))),
    ADVANCED_GRADING("Advanced Color Grading", Cat.GRADE, listOf(
        P("exposure", "Exposure", -2f, 2f, 0f), P("contrast", "Contrast", -100f, 100f, 10f), P("highlights", "Highlights", -100f, 100f, 0f), P("shadows", "Shadows", -100f, 100f, 0f),
        P("saturation", "Saturation", -100f, 100f, 10f), P("vibrance", "Vibrance", -100f, 100f, 10f), P("temperature", "Temperature", -100f, 100f, 0f), P("tint", "Tint", -100f, 100f, 0f))),
    SHARPEN("Sharpen", Cat.GRADE, listOf(P("amount", "Amount", 0f, 300f, 100f), P("radius", "Radius", 0.5f, 10f, 1.5f))),
    QUALITY_ENHANCER("Quality Enhancer", Cat.GRADE, listOf(P("strength", "Strength", 0f, 100f, 60f))),
    COLOR_TEMPERATURE("Color Temperature", Cat.GRADE, listOf(P("temperature", "Temperature", -100f, 100f, 30f), P("tint", "Tint", -100f, 100f, 0f))),
}

/** Satu efek pada tumpukan efek sebuah layer. Parameter yang tidak ada memakai nilai default. */
data class Effect(
    val id: Long,
    val kind: EffectKind,
    val enabled: Boolean = true,
    val p: Map<String, Float> = emptyMap(),
    val c: Map<String, Int> = emptyMap(),
) {
    fun f(key: String): Float = p[key] ?: kind.ps.first { it.key == key }.def
    fun col(key: String): Int = c[key] ?: kind.cs.first { it.key == key }.def
    fun with(key: String, v: Float) = copy(p = p + (key to v))
    fun withColor(key: String, v: Int) = copy(c = c + (key to v))
}
