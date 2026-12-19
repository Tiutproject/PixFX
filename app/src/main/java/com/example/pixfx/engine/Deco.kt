package com.example.pixfx.engine

import kotlin.math.max

/** Border (dari siluet alpha) dan shadow, murni piksel. Semua nilai dalam piksel raster. */
object Deco {
    private fun dilate(mask: IntArray, w: Int, h: Int, r: Float): IntArray {
        val b = blurMask(mask, w, h, r * 0.55f)
        return IntArray(mask.size) { c8(smooth(6f, 70f, b[it].toFloat()) * 255f) }
    }

    fun border(src: Img, width: Float, color: Int, opacity: Float, blur: Float, inside: Boolean): Img {
        if (width < 0.5f || opacity <= 0f) return src
        val w = src.w; val h = src.h
        val a = alphaMask(src)
        val ring: IntArray = if (!inside) dilate(a, w, h, width) else {
            val inv = IntArray(a.size) { 255 - a[it] }
            val er = dilate(inv, w, h, width)
            IntArray(a.size) { c8i(a[it] - (255 - er[it])) }
        }
        val soft = blurMask(ring, w, h, blur)
        val col = IntArray(soft.size) { val al = c8(soft[it] * opacity); pk(al, R(color) * al / 255, G(color) * al / 255, B(color) * al / 255) }
        val s = premulArr(src)
        return unpremul(if (inside) overP(col, s) else overP(s, col), w, h)
    }

    fun shadow(src: Img, color: Int, blur: Float, dx: Int, dy: Int, spread: Float): Img {
        val w = src.w; val h = src.h
        var m = IntArray(w * h) { i -> val x = i % w - dx; val y = i / w - dy; if (x in 0 until w && y in 0 until h) A(src.px[y * w + x]) else 0 }
        if (spread > 0.5f) m = dilate(m, w, h, spread)
        else if (spread < -0.5f) { val inv = IntArray(m.size) { 255 - m[it] }; val d = dilate(inv, w, h, -spread); m = IntArray(m.size) { 255 - d[it] } }
        val b = blurMask(m, w, h, blur)
        val ca = A(color)
        val sh = IntArray(b.size) { val al = b[it] * ca / 255; pk(al, R(color) * al / 255, G(color) * al / 255, B(color) * al / 255) }
        return unpremul(overP(premulArr(src), sh), w, h)
    }

    /** Perkiraan ekstensi (px) yang dibutuhkan efek agar glow/blur tidak terpotong. */
    fun extent(e: Effect): Float {
        if (!e.enabled) return 0f
        var m = 0f
        for (p in e.kind.ps) when (p.key) {
            "radius", "distance", "feather", "blur", "size" -> if (e.kind != EffectKind.HALFTONE && e.kind != EffectKind.MOSAIC_BLUR && e.kind != EffectKind.INNER_GLOW) m = max(m, e.f(p.key))
        }
        return when (e.kind) {
            EffectKind.RAYS -> 80f
            EffectKind.GLITCH, EffectKind.VHS_WOBBLE -> 40f
            EffectKind.GRADIENT_SHADOWS -> e.f("distance") + e.f("blur") * 2f
            EffectKind.SABER -> e.f("radius") * 2f
            EffectKind.GLOW, EffectKind.LIGHT_GLOW -> e.f("radius") * 2f
            EffectKind.MATTE_CHOKER -> max(0f, -e.f("amount")) * 2f
            else -> m * 2f
        }
    }
}
