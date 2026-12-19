package com.example.pixfx.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Pemroses efek piksel. [s] = skala raster layer (parameter px dikalikan s agar preview == export). */
object Fx {
    fun apply(src: Img, e: Effect, s: Float): Img {
        if (!e.enabled) return src
        val w = src.w; val h = src.h
        return when (e.kind) {
            EffectKind.COLORING -> coloring(src, e.col("color"), e.f("amount") / 100f)
            EffectKind.BLUR, EffectKind.GAUSSIAN_BLUR -> blur(src, e.f("radius") * s)
            EffectKind.GLOW -> glow(src, e.f("radius") * s, e.f("intensity") / 100f, null)
            EffectKind.INNER_GLOW -> innerGlow(src, e.f("radius") * s, e.f("intensity") / 100f, e.col("color"))
            EffectKind.HALFTONE -> halftone(src, e.f("size") * s, e.f("angle"))
            EffectKind.THRESHOLD -> map(src) { p -> val v = if (lum(R(p), G(p), B(p)) >= e.f("level")) 255 else 0; pk(A(p), v, v, v) }
            EffectKind.GRADIENT_OVERLAY -> gradientOverlay(src, e)
            EffectKind.GRADIENT_OVERLAY4 -> gradient4(src, e)
            EffectKind.BRIGHTNESS_CONTRAST -> brightnessContrast(src, e.f("brightness"), e.f("contrast"))
            EffectKind.EXPOSURE_GAMMA -> exposureGamma(src, e.f("exposure"), e.f("gamma"))
            EffectKind.RGB_SPLIT -> rgbSplit(src, e.f("distance") * s, e.f("angle"))
            EffectKind.LIGHT_GLOW -> glow(src, e.f("radius") * s, e.f("intensity") / 100f, e.f("threshold"))
            EffectKind.DARK_GLOW -> darkGlow(src, e.f("radius") * s, e.f("intensity") / 100f, e.f("threshold"))
            EffectKind.INVERT -> { val k = e.f("amount") / 100f; map(src) { p -> pk(A(p), c8(lerpF(R(p).toFloat(), 255f - R(p), k)), c8(lerpF(G(p).toFloat(), 255f - G(p), k)), c8(lerpF(B(p).toFloat(), 255f - B(p), k))) } }
            EffectKind.SATURATION -> saturation(src, 1f + e.f("amount") / 100f)
            EffectKind.VIBRANCE -> vibrance(src, e.f("amount") / 100f)
            EffectKind.RAYS -> rays(src, e, s)
            EffectKind.SOLID_COLOR -> { val k = e.f("opacity") / 100f; val c = e.col("color"); map(src) { p -> pk(A(p), c8(lerpF(R(p).toFloat(), R(c).toFloat(), k)), c8(lerpF(G(p).toFloat(), G(c).toFloat(), k)), c8(lerpF(B(p).toFloat(), B(c).toFloat(), k))) } }
            EffectKind.GRADIENT_MAP -> gradientMap(src, e)
            EffectKind.GRADIENT_SPECTRAL -> { val off = e.f("offset"); val rg = e.f("range"); val sat = e.f("saturation") / 100f
                map(src) { p -> val l = lum(R(p), G(p), B(p)) / 255f; (hsv(off + l * rg, sat, 0.35f + 0.65f * l) and 0xFFFFFF) or (A(p) shl 24) } }
            EffectKind.POSTERIZE -> { val n = e.f("levels").toInt().coerceAtLeast(2) - 1
                map(src) { p -> pk(A(p), post(R(p), n), post(G(p), n), post(B(p), n)) } }

            EffectKind.DIRECTIONAL_BLUR -> directional(src, e.f("distance") * s, e.f("angle"))
            EffectKind.BOX_BLUR -> { val r = e.f("radius") * s; unpremul(blurP(premulArr(src), w, h, r, 1), w, h) }
            EffectKind.SPIN_BLUR -> spin(src, e.f("angle"), e.f("x") * w, e.f("y") * h)
            EffectKind.ZOOM_BLUR -> unpremul(zoomP(premulArr(src), w, h, e.f("strength") / 100f, e.f("x") * w, e.f("y") * h), w, h)
            EffectKind.MOSAIC_BLUR -> mosaic(src, (e.f("size") * s).toInt().coerceAtLeast(1))

            EffectKind.CHROMA_KEY -> chroma(src, e.col("color"), e.f("tolerance"), e.f("softness"))
            EffectKind.LUMA_KEY -> lumaKey(src, e.f("level"), e.f("softness"), e.f("invert") >= 0.5f)
            EffectKind.VIGNETTE -> vignette(src, e.f("size") / 100f, e.f("softness") / 100f, e.f("darkness") / 100f)
            EffectKind.SOLID_MATTE -> solidMatte(src, e.col("color"), e.f("opacity") / 100f)
            EffectKind.MATTE_CHOKER -> choker(src, e.f("amount") * s)
            EffectKind.COPY_BACKGROUND -> src   // ditangani oleh renderer (butuh komposisi di bawah layer)

            EffectKind.FILM_GRAIN -> grain(src, e.f("amount") / 100f, (e.f("size") * s).coerceAtLeast(1f), e.f("seed").toInt())
            EffectKind.SCANLINES -> scanlines(src, e.f("opacity") / 100f, (e.f("spacing") * s).coerceAtLeast(2f))
            EffectKind.CRT_CURVE -> crt(src, e.f("amount") / 100f)
            EffectKind.GLITCH -> glitch(src, e.f("amount") / 100f, e.f("slices").toInt(), e.f("seed").toInt())
            EffectKind.VHS_WOBBLE -> wobble(src, e.f("amount") * s, e.f("frequency"), e.f("seed").toInt())

            EffectKind.CARTOON_OUTLINE -> cartoon(src, e.f("thickness") * s, e.f("threshold") / 100f, e.f("levels").toInt())
            EffectKind.EDGE_COLORIZE -> edgeColorize(src, e.col("color"), e.f("strength") / 100f, e.f("threshold") / 100f, e.f("thickness") * s)
            EffectKind.EDGE_LINE -> edgeLine(src, e.col("color"), e.f("thickness") * s, e.f("threshold") / 100f, e.f("keep") >= 0.5f)
            EffectKind.GRADIENT_SHADOWS -> gradientShadow(src, e, s)
            EffectKind.SABER -> saber(src, e.col("color"), e.f("radius") * s, e.f("intensity") / 100f, e.f("thickness") * s)
            EffectKind.SOFT_BORDER -> softBorder(src, e.f("feather") * s)
            EffectKind.CHROME_3D -> chrome(src, e.f("strength") / 100f, e.f("smooth") * s, e.col("c1"), e.col("c2"))

            EffectKind.CINEMATIC_FILTER -> cinematicFilter(src, e.f("strength") / 100f, e.f("contrast") / 100f)
            EffectKind.CINEMATIC_GRADE -> cinematicGrade(src, e)
            EffectKind.ADVANCED_GRADING -> advanced(src, e)
            EffectKind.SHARPEN -> sharpen(src, e.f("amount") / 100f, e.f("radius") * s)
            EffectKind.QUALITY_ENHANCER -> enhancer(src, e.f("strength") / 100f, s)
            EffectKind.COLOR_TEMPERATURE -> temperature(src, e.f("temperature"), e.f("tint"))
        }
    }

    // ------------------------------------------------------------------ util
    private inline fun map(src: Img, f: (Int) -> Int): Img {
        val o = IntArray(src.px.size)
        for (i in o.indices) o[i] = f(src.px[i])
        return Img(src.w, src.h, o)
    }

    private fun post(v: Int, n: Int) = c8i((v * n / 255f).let { Math.round(it) } * 255 / n)

    private fun noise(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535f
    }

    private fun gradT(x: Int, y: Int, w: Int, h: Int, angleDeg: Float): Float {
        val a = Math.toRadians(angleDeg.toDouble())
        val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
        val d = w * abs(ca) + h * abs(sa)
        return 0.5f + ((x - w / 2f) * ca + (y - h / 2f) * sa) / max(d, 1f)
    }

    private fun blur(src: Img, r: Float) = if (r < 0.5f) src else unpremul(blurP(premulArr(src), src.w, src.h, r), src.w, src.h)

    // ------------------------------------------------------------------ color & light
    private fun coloring(src: Img, c: Int, k: Float) = map(src) { p ->
        val l = lum(R(p), G(p), B(p)) / 255f
        val t = if (l < 0.5f) l * 2f else 1f
        val tr = if (l < 0.5f) R(c) * t else lerpF(R(c).toFloat(), 255f, (l - 0.5f) * 2f)
        val tg = if (l < 0.5f) G(c) * t else lerpF(G(c).toFloat(), 255f, (l - 0.5f) * 2f)
        val tb = if (l < 0.5f) B(c) * t else lerpF(B(c).toFloat(), 255f, (l - 0.5f) * 2f)
        pk(A(p), c8(lerpF(R(p).toFloat(), tr, k)), c8(lerpF(G(p).toFloat(), tg, k)), c8(lerpF(B(p).toFloat(), tb, k)))
    }

    private fun glow(src: Img, r: Float, k: Float, threshold: Float?): Img {
        val w = src.w; val h = src.h
        val pm = premulArr(src)
        val seed = if (threshold == null) pm else IntArray(pm.size) { i ->
            val p = pm[i]; val a = A(p)
            if (a == 0) 0 else {
                val l = lum(R(p) * 255 / a, G(p) * 255 / a, B(p) * 255 / a)
                val f = smooth(threshold - 20f, threshold + 20f, l)
                pk(c8(a * f), c8(R(p) * f), c8(G(p) * f), c8(B(p) * f))
            }
        }
        return unpremul(addP(pm, blurP(seed, w, h, r), k), w, h)
    }

    private fun darkGlow(src: Img, r: Float, k: Float, threshold: Float): Img {
        val w = src.w; val h = src.h
        val m = IntArray(src.px.size) { i ->
            val p = src.px[i]
            val l = lum(R(p), G(p), B(p))
            c8(A(p) * (1f - smooth(threshold - 30f, threshold + 30f, l)))
        }
        val bm = blurMask(m, w, h, r)
        return Img(w, h, IntArray(src.px.size) { i ->
            val p = src.px[i]; val f = 1f - (bm[i] / 255f * k).coerceIn(0f, 1f)
            pk(A(p), c8(R(p) * f), c8(G(p) * f), c8(B(p) * f))
        })
    }

    private fun innerGlow(src: Img, r: Float, k: Float, c: Int): Img {
        val w = src.w; val h = src.h
        val inv = IntArray(src.px.size) { 255 - A(src.px[it]) }
        val b = blurMask(inv, w, h, r)
        return Img(w, h, IntArray(src.px.size) { i ->
            val p = src.px[i]; val g = (b[i] / 255f * k).coerceIn(0f, 1f) * (A(p) / 255f)
            pk(A(p), c8(lerpF(R(p).toFloat(), R(c).toFloat(), g)), c8(lerpF(G(p).toFloat(), G(c).toFloat(), g)), c8(lerpF(B(p).toFloat(), B(c).toFloat(), g)))
        })
    }

    private fun halftone(src: Img, cell: Float, angle: Float): Img {
        val w = src.w; val h = src.h
        val a = Math.toRadians(angle.toDouble()); val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
        val cs = max(cell, 3f)
        val o = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val u = x * ca + y * sa; val v = -x * sa + y * ca
            val cu = (floor(u / cs) + 0.5f) * cs; val cv = (floor(v / cs) + 0.5f) * cs
            val cx = (cu * ca - cv * sa).toInt().coerceIn(0, w - 1); val cy = (cu * sa + cv * ca).toInt().coerceIn(0, h - 1)
            val sp = src.px[cy * w + cx]
            val rad = cs * 0.55f * sqrt(lum(R(sp), G(sp), B(sp)) / 255f)
            val cov = (rad - hypot(u - cu, v - cv) + 0.5f).coerceIn(0f, 1f)
            if (cov > 0f && A(sp) > 0) o[y * w + x] = pk(c8(A(sp) * cov), R(sp), G(sp), B(sp))
        }
        return Img(w, h, o)
    }

    private fun gradientOverlay(src: Img, e: Effect): Img {
        val c1 = e.col("c1"); val c2 = e.col("c2"); val op = e.f("opacity") / 100f; val ang = e.f("angle")
        val w = src.w; val h = src.h
        val o = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val p = src.px[y * w + x]
            val g = mixRgb(c1, c2, gradT(x, y, w, h, ang).coerceIn(0f, 1f))
            o[y * w + x] = pk(A(p), c8(lerpF(R(p).toFloat(), R(g).toFloat(), op)), c8(lerpF(G(p).toFloat(), G(g).toFloat(), op)), c8(lerpF(B(p).toFloat(), B(g).toFloat(), op)))
        }
        return Img(w, h, o)
    }

    private fun gradient4(src: Img, e: Effect): Img {
        val tl = e.col("c1"); val tr = e.col("c2"); val bl = e.col("c3"); val br = e.col("c4"); val op = e.f("opacity") / 100f
        val w = src.w; val h = src.h
        val o = IntArray(w * h)
        for (y in 0 until h) {
            val ty = y / max(h - 1f, 1f)
            for (x in 0 until w) {
                val p = src.px[y * w + x]
                val g = mixRgb(mixRgb(tl, tr, x / max(w - 1f, 1f)), mixRgb(bl, br, x / max(w - 1f, 1f)), ty)
                o[y * w + x] = pk(A(p), c8(lerpF(R(p).toFloat(), R(g).toFloat(), op)), c8(lerpF(G(p).toFloat(), G(g).toFloat(), op)), c8(lerpF(B(p).toFloat(), B(g).toFloat(), op)))
            }
        }
        return Img(w, h, o)
    }

    private fun brightnessContrast(src: Img, br: Float, ct: Float): Img {
        val c = 1f + ct / 100f; val b = br * 2.55f
        return map(src) { p -> pk(A(p), c8((R(p) - 128f) * c + 128f + b), c8((G(p) - 128f) * c + 128f + b), c8((B(p) - 128f) * c + 128f + b)) }
    }

    private fun exposureGamma(src: Img, ev: Float, gamma: Float): Img {
        val m = 2f.pow(ev); val ig = 1f / gamma.coerceAtLeast(0.05f)
        val lut = IntArray(256) { c8(255f * (it / 255f * m).coerceIn(0f, 1f).pow(ig)) }
        return map(src) { p -> pk(A(p), lut[R(p)], lut[G(p)], lut[B(p)]) }
    }

    private fun rgbSplit(src: Img, d: Float, angle: Float): Img {
        val w = src.w; val h = src.h
        val a = Math.toRadians(angle.toDouble()); val dx = (cos(a) * d).toInt(); val dy = (sin(a) * d).toInt()
        val pm = premulArr(src); val o = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val r = pm.getOrElse(clampIdx(x - dx, y - dy, w, h)) { 0 }
            val g = pm[y * w + x]
            val b = pm.getOrElse(clampIdx(x + dx, y + dy, w, h)) { 0 }
            o[y * w + x] = pk(max(A(r), max(A(g), A(b))), R(r), G(g), B(b))
        }
        return unpremul(o, w, h)
    }

    private fun clampIdx(x: Int, y: Int, w: Int, h: Int): Int = if (x < 0 || y < 0 || x >= w || y >= h) -1 else y * w + x

    private fun saturation(src: Img, k: Float) = map(src) { p ->
        val l = lum(R(p), G(p), B(p)); pk(A(p), c8(l + (R(p) - l) * k), c8(l + (G(p) - l) * k), c8(l + (B(p) - l) * k))
    }

    private fun vibrance(src: Img, amt: Float) = map(src) { p ->
        val l = lum(R(p), G(p), B(p)); val sat = (max(R(p), max(G(p), B(p))) - min(R(p), min(G(p), B(p)))) / 255f
        val k = 1f + amt * (1f - sat)
        pk(A(p), c8(l + (R(p) - l) * k), c8(l + (G(p) - l) * k), c8(l + (B(p) - l) * k))
    }

    private fun rays(src: Img, e: Effect, s: Float): Img {
        val w = src.w; val h = src.h
        val thr = e.f("threshold"); val tint = e.col("tint")
        val pm = premulArr(src)
        val hi = IntArray(pm.size) { i ->
            val p = pm[i]; val a = A(p)
            if (a == 0) 0 else {
                val f = smooth(thr - 25f, thr + 25f, lum(R(p) * 255 / a, G(p) * 255 / a, B(p) * 255 / a))
                pk(c8(a * f), c8(R(p) * f * R(tint) / 255f), c8(G(p) * f * G(tint) / 255f), c8(B(p) * f * B(tint) / 255f))
            }
        }
        val z = zoomP(hi, w, h, e.f("length") / 100f * 0.9f, e.f("x") * w, e.f("y") * h)
        return unpremul(addP(pm, z, e.f("intensity") / 100f), w, h)
    }

    private fun gradientMap(src: Img, e: Effect): Img {
        val c1 = e.col("c1"); val c2 = e.col("c2"); val c3 = e.col("c3"); val k = e.f("amount") / 100f
        return map(src) { p ->
            val l = lum(R(p), G(p), B(p)) / 255f
            val g = if (l < 0.5f) mixRgb(c1, c2, l * 2f) else mixRgb(c2, c3, (l - 0.5f) * 2f)
            pk(A(p), c8(lerpF(R(p).toFloat(), R(g).toFloat(), k)), c8(lerpF(G(p).toFloat(), G(g).toFloat(), k)), c8(lerpF(B(p).toFloat(), B(g).toFloat(), k)))
        }
    }

    // ------------------------------------------------------------------ blur
    private fun directional(src: Img, d: Float, angle: Float): Img {
        if (d < 1f) return src
        val w = src.w; val h = src.h; val pm = premulArr(src)
        val n = d.toInt().coerceIn(3, 40)
        val a = Math.toRadians(angle.toDouble()); val dx = cos(a).toFloat() * d; val dy = sin(a).toFloat() * d
        val o = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (i in 0 until n) {
                val t = i / (n - 1f) - 0.5f
                val xx = (x + dx * t).toInt(); val yy = (y + dy * t).toInt()
                if (xx in 0 until w && yy in 0 until h) { val p = pm[yy * w + xx]; sa += A(p); sr += R(p); sg += G(p); sb += B(p) }
            }
            o[y * w + x] = pk(sa / n, sr / n, sg / n, sb / n)
        }
        return unpremul(o, w, h)
    }

    internal fun zoomP(pm: IntArray, w: Int, h: Int, strength: Float, cx: Float, cy: Float): IntArray {
        if (strength <= 0.001f) return pm
        val n = 18; val o = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (i in 0 until n) {
                val t = strength * i / (n - 1f)
                val xx = (x + (cx - x) * t).toInt(); val yy = (y + (cy - y) * t).toInt()
                if (xx in 0 until w && yy in 0 until h) { val p = pm[yy * w + xx]; sa += A(p); sr += R(p); sg += G(p); sb += B(p) }
            }
            o[y * w + x] = pk(sa / n, sr / n, sg / n, sb / n)
        }
        return o
    }

    private fun spin(src: Img, angleDeg: Float, cx: Float, cy: Float): Img {
        if (angleDeg < 0.5f) return src
        val w = src.w; val h = src.h; val pm = premulArr(src); val n = 18
        val o = IntArray(w * h)
        val span = Math.toRadians(angleDeg.toDouble())
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - cx; val dy = y - cy
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (i in 0 until n) {
                val t = (i / (n - 1f) - 0.5f) * span
                val c = cos(t).toFloat(); val s = sin(t).toFloat()
                val xx = (cx + dx * c - dy * s).toInt(); val yy = (cy + dx * s + dy * c).toInt()
                if (xx in 0 until w && yy in 0 until h) { val p = pm[yy * w + xx]; sa += A(p); sr += R(p); sg += G(p); sb += B(p) }
            }
            o[y * w + x] = pk(sa / n, sr / n, sg / n, sb / n)
        }
        return unpremul(o, w, h)
    }

    private fun mosaic(src: Img, m: Int): Img {
        if (m <= 1) return src
        val w = src.w; val h = src.h; val pm = premulArr(src); val o = IntArray(w * h)
        var by = 0
        while (by < h) {
            var bx = 0
            while (bx < w) {
                var sa = 0L; var sr = 0L; var sg = 0L; var sb = 0L; var n = 0
                for (y in by until min(by + m, h)) for (x in bx until min(bx + m, w)) { val p = pm[y * w + x]; sa += A(p); sr += R(p); sg += G(p); sb += B(p); n++ }
                val v = pk((sa / n).toInt(), (sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt())
                for (y in by until min(by + m, h)) for (x in bx until min(bx + m, w)) o[y * w + x] = v
                bx += m
            }
            by += m
        }
        return unpremul(o, w, h)
    }

    // ------------------------------------------------------------------ matte / key
    private fun chroma(src: Img, key: Int, tol: Float, soft: Float) = map(src) { p ->
        val d = sqrt(((R(p) - R(key)) * (R(p) - R(key)) + (G(p) - G(key)) * (G(p) - G(key)) + (B(p) - B(key)) * (B(p) - B(key))).toFloat()) / 441f * 100f
        val k = smooth(tol, tol + soft + 0.5f, d)
        // redam tumpahan warna kunci pada tepi
        val spill = 1f - k
        val g = if (key.let { G(it) > R(it) && G(it) > B(it) }) c8(G(p) - (G(p) - max(R(p), B(p))).coerceAtLeast(0) * spill) else G(p)
        pk(c8(A(p) * k), R(p), g, B(p))
    }

    private fun lumaKey(src: Img, level: Float, soft: Float, invert: Boolean) = map(src) { p ->
        val k = smooth(level - soft * 0.5f, level + soft * 1.5f + 0.5f, lum(R(p), G(p), B(p)))
        pk(c8(A(p) * (if (invert) 1f - k else k)), R(p), G(p), B(p))
    }

    private fun vignette(src: Img, size: Float, soft: Float, dark: Float): Img {
        val w = src.w; val h = src.h; val o = IntArray(w * h)
        val e0 = size * 0.8f; val e1 = e0 + soft * 0.9f + 0.05f
        for (y in 0 until h) for (x in 0 until w) {
            val nx = (x - w / 2f) / (w / 2f); val ny = (y - h / 2f) / (h / 2f)
            val d = sqrt(nx * nx + ny * ny) / 1.4142f
            val f = 1f - dark * smooth(e0, e1, d)
            val p = src.px[y * w + x]
            o[y * w + x] = pk(A(p), c8(R(p) * f), c8(G(p) * f), c8(B(p) * f))
        }
        return Img(w, h, o)
    }

    private fun solidMatte(src: Img, c: Int, op: Float): Img {
        val bottom = IntArray(src.px.size) { val a = c8(255f * op); pk(a, R(c) * a / 255, G(c) * a / 255, B(c) * a / 255) }
        return unpremul(overP(premulArr(src), bottom), src.w, src.h)
    }

    private fun choker(src: Img, amount: Float): Img {
        if (abs(amount) < 0.5f) return src
        val w = src.w; val h = src.h
        val b = blurMask(alphaMask(src), w, h, abs(amount))
        return Img(w, h, IntArray(w * h) { i ->
            val p = src.px[i]; val t = b[i] / 255f
            if (amount < 0f) { // spread / dilate
                val a = c8(max(A(p).toFloat(), (t * 4f).coerceIn(0f, 1f) * 255f))
                if (A(p) == 0) { pk(a, R(p), G(p), B(p)) } else p
            } else pk(c8(A(p) * smooth(0.55f, 0.95f, t)), R(p), G(p), B(p))
        })
    }

    // ------------------------------------------------------------------ effect+ blocks
    private fun grain(src: Img, amt: Float, size: Float, seed: Int): Img {
        val sz = size.toInt().coerceAtLeast(1)
        return Img(src.w, src.h, IntArray(src.px.size) { i ->
            val p = src.px[i]
            if (A(p) == 0) p else {
                val x = i % src.w; val y = i / src.w
                val n = (noise(x / sz, y / sz, seed) - 0.5f) * 2f * amt * 90f
                pk(A(p), c8(R(p) + n), c8(G(p) + n), c8(B(p) + n))
            }
        })
    }

    private fun scanlines(src: Img, op: Float, spacing: Float): Img {
        val per = spacing.toInt().coerceAtLeast(2)
        return Img(src.w, src.h, IntArray(src.px.size) { i ->
            val p = src.px[i]; val y = i / src.w
            if (y % per < max(1, per / 2)) { val f = 1f - op; pk(A(p), c8(R(p) * f), c8(G(p) * f), c8(B(p) * f)) } else p
        })
    }

    private fun crt(src: Img, amt: Float): Img {
        val w = src.w; val h = src.h; val k = amt * 0.35f
        val o = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val u = (x + 0.5f) / w * 2f - 1f; val v = (y + 0.5f) / h * 2f - 1f
            val f = 1f + k * (u * u + v * v)
            val su = u * f; val sv = v * f
            if (abs(su) <= 1f && abs(sv) <= 1f) {
                val sx = ((su + 1f) / 2f * w).toInt().coerceIn(0, w - 1); val sy = ((sv + 1f) / 2f * h).toInt().coerceIn(0, h - 1)
                val p = src.px[sy * w + sx]
                val edge = 1f - 0.35f * amt * smooth(0.7f, 1f, max(abs(su), abs(sv)))
                o[y * w + x] = pk(A(p), c8(R(p) * edge), c8(G(p) * edge), c8(B(p) * edge))
            }
        }
        return Img(w, h, o)
    }

    private fun glitch(src: Img, amt: Float, slices: Int, seed: Int): Img {
        val w = src.w; val h = src.h; val o = src.px.copyOf()
        for (i in 0 until slices) {
            val ry = noise(i, 7, seed); val rh = noise(i, 11, seed); val rs = noise(i, 13, seed) - 0.5f
            val y0 = (ry * h).toInt(); val hh = ((0.02f + rh * 0.12f * amt) * h).toInt().coerceAtLeast(1)
            val shift = (rs * 2f * amt * 0.25f * w).toInt()
            val split = (amt * 14f).toInt()
            for (y in y0 until min(y0 + hh, h)) for (x in 0 until w) {
                val sx = ((x - shift) % w + w) % w
                val r = src.px[y * w + ((sx - split + w) % w)]; val g = src.px[y * w + sx]; val b = src.px[y * w + ((sx + split) % w)]
                o[y * w + x] = pk(max(A(r), max(A(g), A(b))), R(r), G(g), B(b))
            }
        }
        return Img(w, h, o)
    }

    private fun wobble(src: Img, amt: Float, freq: Float, seed: Int): Img {
        val w = src.w; val h = src.h; val o = IntArray(w * h)
        for (y in 0 until h) {
            var dx = sin(y * freq * 0.04f + seed) * amt * 0.5f + (noise(y / 2, 5, seed) - 0.5f) * amt
            if (y > h * 0.92f) dx += (y - h * 0.92f) / (h * 0.08f) * amt * 3f
            val d = dx.toInt()
            for (x in 0 until w) { val sx = x - d; if (sx in 0 until w) o[y * w + x] = src.px[y * w + sx] }
        }
        return Img(w, h, o)
    }

    // ------------------------------------------------------------------ edge family
    private fun edgeMag(src: Img): FloatArray {
        val w = src.w; val h = src.h
        val f = FloatArray(w * h) { i -> val p = src.px[i]; val a = A(p) / 255f; a * (0.55f + 0.45f * lum(R(p), G(p), B(p)) / 255f) }
        val m = FloatArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val gx = -f[i - w - 1] - 2 * f[i - 1] - f[i + w - 1] + f[i - w + 1] + 2 * f[i + 1] + f[i + w + 1]
            val gy = -f[i - w - 1] - 2 * f[i - w] - f[i - w + 1] + f[i + w - 1] + 2 * f[i + w] + f[i + w + 1]
            m[i] = min(1f, sqrt(gx * gx + gy * gy))
        }
        return m
    }

    private fun edgeMask(src: Img, thr: Float, thick: Float): IntArray {
        val m = edgeMag(src)
        val raw = IntArray(m.size) { c8(smooth(thr, thr + 0.2f, m[it]) * 255f) }
        return if (thick < 0.6f) raw else {
            val b = blurMask(raw, src.w, src.h, thick)
            IntArray(raw.size) { c8(smooth(20f, 110f, b[it].toFloat()) * 255f) }
        }
    }

    private fun cartoon(src: Img, thick: Float, thr: Float, levels: Int): Img {
        val mask = edgeMask(src, thr, thick)
        val n = levels.coerceAtLeast(2) - 1
        return Img(src.w, src.h, IntArray(src.px.size) { i ->
            val p = src.px[i]; val k = 1f - mask[i] / 255f
            val a = max(A(p), mask[i])
            pk(a, c8(post(R(p), n) * k), c8(post(G(p), n) * k), c8(post(B(p), n) * k))
        })
    }

    private fun edgeColorize(src: Img, c: Int, strength: Float, thr: Float, thick: Float): Img {
        val mask = edgeMask(src, thr, thick)
        return Img(src.w, src.h, IntArray(src.px.size) { i ->
            val p = src.px[i]; val k = mask[i] / 255f * strength
            val a = max(A(p), c8(255f * k))
            if (k <= 0f) p else pk(a, c8(lerpF(R(p).toFloat(), R(c).toFloat(), k)), c8(lerpF(G(p).toFloat(), G(c).toFloat(), k)), c8(lerpF(B(p).toFloat(), B(c).toFloat(), k)))
        })
    }

    private fun edgeLine(src: Img, c: Int, thick: Float, thr: Float, keep: Boolean): Img {
        val mask = edgeMask(src, thr, thick)
        val lines = IntArray(src.px.size) { val a = mask[it]; pk(a, R(c) * a / 255, G(c) * a / 255, B(c) * a / 255) }
        val base = if (keep) premulArr(src) else IntArray(src.px.size)
        return unpremul(overP(lines, base), src.w, src.h)
    }

    private fun gradientShadow(src: Img, e: Effect, s: Float): Img {
        val w = src.w; val h = src.h
        val d = e.f("distance") * s; val a = Math.toRadians(e.f("angle").toDouble())
        val dx = (cos(a) * d).toInt(); val dy = (sin(a) * d).toInt()
        val shifted = IntArray(w * h) { i -> val x = i % w - dx; val y = i / w - dy; if (x in 0 until w && y in 0 until h) A(src.px[y * w + x]) else 0 }
        val bm = blurMask(shifted, w, h, e.f("blur") * s)
        val c1 = e.col("c1"); val c2 = e.col("c2"); val op = e.f("opacity") / 100f
        val ang = e.f("angle")
        val sh = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val g = mixRgb(c1, c2, gradT(x, y, w, h, ang).coerceIn(0f, 1f))
            val al = c8(bm[i] * op)
            pk(al, R(g) * al / 255, G(g) * al / 255, B(g) * al / 255)
        }
        return unpremul(overP(premulArr(src), sh), w, h)
    }

    private fun saber(src: Img, c: Int, r: Float, k: Float, thick: Float): Img {
        val w = src.w; val h = src.h
        val mask = edgeMask(Img(w, h, IntArray(w * h) { it2 -> val a = A(src.px[it2]); pk(a, 255, 255, 255) }), 0.25f, max(thick, 1f))
        val core = IntArray(w * h) { val a = mask[it]; pk(a, 255 * a / 255, 245 * a / 255, 245 * a / 255) }
        val tinted = IntArray(w * h) { val a = mask[it]; pk(a, R(c) * a / 255, G(c) * a / 255, B(c) * a / 255) }
        val glow = blurP(tinted, w, h, r)
        val base = addP(premulArr(src), glow, k)
        return unpremul(overP(core, base), w, h)
    }

    private fun softBorder(src: Img, feather: Float): Img {
        val w = src.w; val h = src.h
        val b = blurMask(alphaMask(src), w, h, feather * 0.5f)
        return Img(w, h, IntArray(w * h) { i -> val p = src.px[i]; pk(c8(A(p) * (b[i] / 255f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }), R(p), G(p), B(p)) })
    }

    private fun chrome(src: Img, str: Float, sm: Float, c1: Int, c2: Int): Img {
        val w = src.w; val h = src.h
        val ht = blurMask(alphaMask(src), w, h, max(sm, 1f))
        val o = IntArray(w * h)
        val kk = 0.045f * max(sm, 1f)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x; val p = src.px[i]
            if (A(p) == 0) continue
            val gx = (ht[i + 1] - ht[i - 1]) / 255f * kk * 20f; val gy = (ht[i + w] - ht[i - w]) / 255f * kk * 20f
            val len = sqrt(gx * gx + gy * gy + 1f)
            val nx = -gx / len; val ny = -gy / len; val nz = 1f / len
            val t = 0.5f + 0.5f * (nx * -0.55f + ny * -0.75f + nz * 0.37f)
            val band = (sin(t * PI.toFloat() * 3.2f + ny * 2f) * 0.5f + 0.5f)
            val spec = (max(0f, nx * -0.4f + ny * -0.6f + nz * 0.69f)).pow(18f)
            val col = mixRgb(c1, c2, (band * 0.85f + spec * 0.6f).coerceIn(0f, 1f))
            o[i] = pk(A(p), c8(lerpF(R(p).toFloat(), R(col).toFloat(), str)), c8(lerpF(G(p).toFloat(), G(col).toFloat(), str)), c8(lerpF(B(p).toFloat(), B(col).toFloat(), str)))
        }
        return Img(w, h, o)
    }

    // ------------------------------------------------------------------ grading
    private fun cinematicFilter(src: Img, k: Float, ct: Float) = map(src) { p ->
        val l = lum(R(p), G(p), B(p)) / 255f
        val sh = (1f - l).pow(1.5f) * k; val hi = l.pow(1.5f) * k
        var r = R(p) + hi * 34f - sh * 18f; var g = G(p) + hi * 10f + sh * 8f; var b = B(p) - hi * 26f + sh * 30f
        val c = 1f + ct * 0.6f
        r = (r - 128f) * c + 128f; g = (g - 128f) * c + 128f; b = (b - 128f) * c + 128f
        pk(A(p), c8(r), c8(g), c8(b))
    }

    private fun cinematicGrade(src: Img, e: Effect): Img {
        val sc = e.col("shadow"); val hc = e.col("highlight"); val bal = e.f("balance") / 100f
        val ct = 1f + e.f("contrast") / 100f; val sat = 1f + e.f("saturation") / 100f; val fade = e.f("fade") / 100f * 40f
        return map(src) { p ->
            val l = lum(R(p), G(p), B(p)) / 255f
            val ws = (1f - smooth(0.0f, 0.6f + bal * 0.3f, l)) * 0.5f; val wh = smooth(0.4f + bal * 0.3f, 1f, l) * 0.5f
            var r = R(p) + (R(sc) - R(p)) * ws + (R(hc) - R(p)) * wh
            var g = G(p) + (G(sc) - G(p)) * ws + (G(hc) - G(p)) * wh
            var b = B(p) + (B(sc) - B(p)) * ws + (B(hc) - B(p)) * wh
            val ll = lum(r.toInt(), g.toInt(), b.toInt())
            r = ll + (r - ll) * sat; g = ll + (g - ll) * sat; b = ll + (b - ll) * sat
            r = (r - 128f) * ct + 128f + fade; g = (g - 128f) * ct + 128f + fade; b = (b - 128f) * ct + 128f + fade
            pk(A(p), c8(r), c8(g), c8(b))
        }
    }

    private fun advanced(src: Img, e: Effect): Img {
        val m = 2f.pow(e.f("exposure")); val ct = 1f + e.f("contrast") / 100f
        val hl = e.f("highlights") / 100f * 60f; val sd = e.f("shadows") / 100f * 60f
        val sat = 1f + e.f("saturation") / 100f; val vib = e.f("vibrance") / 100f
        val tp = e.f("temperature") * 0.5f; val tn = e.f("tint") * 0.35f
        return map(src) { p ->
            var r = R(p) * m; var g = G(p) * m; var b = B(p) * m
            val l = lum(r.toInt(), g.toInt(), b.toInt()) / 255f
            val add = hl * smooth(0.5f, 1f, l) + sd * (1f - smooth(0f, 0.5f, l))
            r += add + tp; g += add - tn; b += add - tp
            r = (r - 128f) * ct + 128f; g = (g - 128f) * ct + 128f; b = (b - 128f) * ct + 128f
            val ll = lum(c8(r), c8(g), c8(b)); val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
            val k = sat * (1f + vib * (1f - ((mx - mn) / 255f).coerceIn(0f, 1f)))
            pk(A(p), c8(ll + (r - ll) * k), c8(ll + (g - ll) * k), c8(ll + (b - ll) * k))
        }
    }

    private fun sharpen(src: Img, amt: Float, r: Float): Img {
        if (amt <= 0f) return src
        val bl = blur(src, max(r, 0.6f))
        return Img(src.w, src.h, IntArray(src.px.size) { i ->
            val p = src.px[i]; val b = bl.px[i]
            pk(A(p), c8(R(p) + (R(p) - R(b)) * amt), c8(G(p) + (G(p) - G(b)) * amt), c8(B(p) + (B(p) - B(b)) * amt))
        })
    }

    private fun enhancer(src: Img, k: Float, s: Float): Img {
        var o = sharpen(src, 0.9f * k, 1.2f * s)
        o = brightnessContrast(o, 0f, 8f * k)
        return vibrance(o, 0.25f * k)
    }

    private fun temperature(src: Img, t: Float, tint: Float): Img {
        val a = t * 0.6f; val b = tint * 0.4f
        return map(src) { p -> pk(A(p), c8(R(p) + a), c8(G(p) - b), c8(B(p) - a)) }
    }
}
