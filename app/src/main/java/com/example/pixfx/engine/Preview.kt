package com.example.pixfx.engine

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pembuat gambar pratinjau efek (murni piksel, tanpa Android). Efek biasa diterapkan pada gambar contoh bertransparansi;
 * efek yang memakai Copy Background (Visual Buffer) diperagakan di atas latar warna-warni agar hasilnya terlihat.
 */
object Preview {
    private fun sdRoundRect(px: Float, py: Float, c: Float, half: Float, r: Float): Float {
        val qx = abs(px - c) - (half - r); val qy = abs(py - c) - (half - r)
        return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - r
    }
    private fun cov(d: Float) = (0.5f - d).coerceIn(0f, 1f)

    /** Kartu gradasi + lingkaran putih + garis gelap, bertransparansi di luar kartu. */
    fun sample(n: Int, pad: Int): Img {
        val o = IntArray(n * n)
        val inner = (n - 2 * pad).toFloat(); val c = n / 2f; val x0 = pad.toFloat()
        for (y in 0 until n) for (x in 0 until n) {
            val fx = x + 0.5f; val fy = y + 0.5f
            val a = cov(sdRoundRect(fx, fy, c, inner / 2f, inner * 0.25f))
            if (a <= 0f) continue
            val t = (((fx - x0) + (fy - x0)) / (2f * inner)).coerceIn(0f, 1f)
            var r = lerpF(255f, 70f, t); var g = lerpF(120f, 90f, t); var b = lerpF(90f, 255f, t)
            val ca = cov(hypot(fx - c, fy - c) - inner * 0.2f)
            r = lerpF(r, 255f, ca); g = lerpF(g, 255f, ca); b = lerpF(b, 255f, ca)
            val ys = (fy - (x0 + inner * 0.66f)) / (inner * 0.055f)
            if (ys >= 0f && ys < 8f && ys.toInt() % 2 == 0 && fx > x0 + inner * 0.1f && fx < x0 + inner * 0.9f) { r = 20f; g = 20f; b = 30f }
            o[y * n + x] = pk(c8(a * 255f), c8(r), c8(g), c8(b))
        }
        return Img(n, n, o)
    }

    /** Latar ramai (gradasi + garis + lingkaran) supaya blur / distorsi dari Copy Background jelas terlihat. */
    fun background(n: Int): Img {
        val o = IntArray(n * n)
        val c = n / 2f
        for (y in 0 until n) for (x in 0 until n) {
            val t = (x + y) / (2f * n)
            var col = hsv(210f + 150f * t, 0.75f, 0.85f)
            var r = R(col).toFloat(); var g = G(col).toFloat(); var b = B(col).toFloat()
            val stripe = (((x - y) / (n / 9f)).toInt() and 1) == 0
            if (stripe) { r = r * 0.45f + 120f; g = g * 0.45f + 120f; b = b * 0.45f + 120f } else { r *= 0.8f; g *= 0.8f; b *= 0.8f }
            val d1 = hypot(x - n * 0.28f, y - n * 0.3f); if (d1 < n * 0.16f) { r = 255f; g = 230f; b = 120f }
            val d2 = hypot(x - n * 0.75f, y - n * 0.72f); if (d2 < n * 0.14f) { r = 30f; g = 30f; b = 60f }
            o[y * n + x] = pk(255, c8(r + 6f * sin(x * 0.4f)), c8(g), c8(b))
        }
        return Img(n, n, o)
    }

    private fun glassShape(n: Int): Img {
        val o = IntArray(n * n); val c = n / 2f; val half = n * 0.29f
        for (y in 0 until n) for (x in 0 until n) {
            val a = cov(sdRoundRect(x + 0.5f, y + 0.5f, c, half, half * 0.45f))
            if (a > 0f) o[y * n + x] = pk(c8(a * 255f), 255, 255, 255)
        }
        return Img(n, n, o)
    }

    /** Ganti isi layer dengan latar di bawahnya (hanya di dalam bentuk layer), seperti Copy Background. */
    private fun takeBackground(shape: Img, bg: Img, opacity: Float): Img =
        Img(shape.w, shape.h, IntArray(shape.px.size) { i -> val a = A(shape.px[i]); if (a == 0) 0 else (bg.px[i] and 0xFFFFFF) or (c8(a * opacity) shl 24) })

    fun render(effects: List<Effect>, n: Int = 112): Img {
        val s = n / 400f
        val needsBg = effects.any { it.enabled && it.kind == EffectKind.COPY_BACKGROUND }
        if (!needsBg) {
            var img = sample(n, n / 7)
            for (e in effects) img = Fx.apply(img, e, s)
            return img
        }
        val bg = background(n)
        var img = glassShape(n)
        for (e in effects) img = if (e.enabled && e.kind == EffectKind.COPY_BACKGROUND) takeBackground(img, bg, e.f("opacity") / 100f) else Fx.apply(img, e, s)
        val out = overP(premulArr(img), premulArr(bg))
        return unpremul(out, n, n)
    }
}
