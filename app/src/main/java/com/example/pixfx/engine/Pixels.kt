package com.example.pixfx.engine

import kotlin.math.max
import kotlin.math.roundToInt

/** Gambar ARGB non-premultiplied (sama seperti Bitmap.getPixels). Tanpa dependensi Android agar bisa diuji di JVM. */
class Img(val w: Int, val h: Int, val px: IntArray = IntArray(w * h)) {
    fun copy() = Img(w, h, px.copyOf())
}

internal fun A(p: Int) = p ushr 24
internal fun R(p: Int) = (p shr 16) and 255
internal fun G(p: Int) = (p shr 8) and 255
internal fun B(p: Int) = p and 255
internal fun pk(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b
internal fun c8(v: Float): Int = if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()
internal fun c8i(v: Int): Int = if (v < 0) 0 else if (v > 255) 255 else v
internal fun lum(r: Int, g: Int, b: Int) = 0.299f * r + 0.587f * g + 0.114f * b
internal fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun smooth(e0: Float, e1: Float, x: Float): Float {
    if (e1 <= e0) return if (x >= e0) 1f else 0f
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun mixRgb(c1: Int, c2: Int, t: Float): Int =
    pk(255, c8(lerpF(R(c1).toFloat(), R(c2).toFloat(), t)), c8(lerpF(G(c1).toFloat(), G(c2).toFloat(), t)), c8(lerpF(B(c1).toFloat(), B(c2).toFloat(), t)))

internal fun hsv(h: Float, s: Float, v: Float): Int {
    val hh = (((h % 360f) + 360f) % 360f) / 60f
    val i = hh.toInt()
    val f = hh - i
    val p = v * (1 - s); val q = v * (1 - s * f); val t = v * (1 - s * (1 - f))
    val (r, g, b) = when (i) {
        0 -> Triple(v, t, p); 1 -> Triple(q, v, p); 2 -> Triple(p, v, t)
        3 -> Triple(p, q, v); 4 -> Triple(t, p, v); else -> Triple(v, p, q)
    }
    return pk(255, c8(r * 255f), c8(g * 255f), c8(b * 255f))
}

internal fun premulArr(img: Img): IntArray {
    val o = IntArray(img.px.size)
    for (i in o.indices) {
        val p = img.px[i]; val a = p ushr 24
        o[i] = if (a == 255) p else if (a == 0) 0 else pk(a, (R(p) * a + 127) / 255, (G(p) * a + 127) / 255, (B(p) * a + 127) / 255)
    }
    return o
}

internal fun unpremul(p: IntArray, w: Int, h: Int): Img {
    val o = IntArray(p.size)
    for (i in o.indices) {
        val q = p[i]; val a = q ushr 24
        o[i] = if (a == 255) q else if (a == 0) 0 else pk(a, c8i(R(q) * 255 / a), c8i(G(q) * 255 / a), c8i(B(q) * 255 / a))
    }
    return Img(w, h, o)
}

/** top over bottom, keduanya premultiplied. */
internal fun overP(top: IntArray, bottom: IntArray): IntArray {
    val o = IntArray(top.size)
    for (i in o.indices) {
        val t = top[i]; val b = bottom[i]; val inv = 255 - (t ushr 24)
        o[i] = pk(c8i(A(t) + A(b) * inv / 255), c8i(R(t) + R(b) * inv / 255), c8i(G(t) + G(b) * inv / 255), c8i(B(t) + B(b) * inv / 255))
    }
    return o
}

/** a + b * k (premultiplied, saturasi). */
internal fun addP(a: IntArray, b: IntArray, k: Float): IntArray {
    val o = IntArray(a.size)
    for (i in o.indices) {
        val x = a[i]; val y = b[i]
        o[i] = pk(c8(A(x) + A(y) * k), c8(R(x) + R(y) * k), c8(G(x) + G(y) * k), c8(B(x) + B(y) * k))
    }
    return o
}

private fun boxH(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val n = 2 * r + 1
    for (y in 0 until h) {
        val row = y * w
        var sa = 0; var sr = 0; var sg = 0; var sb = 0
        for (x in 0..minOf(r, w - 1)) { val p = src[row + x]; sa += A(p); sr += R(p); sg += G(p); sb += B(p) }
        for (x in 0 until w) {
            dst[row + x] = pk(sa / n, sr / n, sg / n, sb / n)
            val xo = x - r; val xi = x + r + 1
            if (xo >= 0) { val p = src[row + xo]; sa -= A(p); sr -= R(p); sg -= G(p); sb -= B(p) }
            if (xi < w) { val p = src[row + xi]; sa += A(p); sr += R(p); sg += G(p); sb += B(p) }
        }
    }
}

private fun boxV(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val n = 2 * r + 1
    for (x in 0 until w) {
        var sa = 0; var sr = 0; var sg = 0; var sb = 0
        for (y in 0..minOf(r, h - 1)) { val p = src[y * w + x]; sa += A(p); sr += R(p); sg += G(p); sb += B(p) }
        for (y in 0 until h) {
            dst[y * w + x] = pk(sa / n, sr / n, sg / n, sb / n)
            val yo = y - r; val yi = y + r + 1
            if (yo >= 0) { val p = src[yo * w + x]; sa -= A(p); sr -= R(p); sg -= G(p); sb -= B(p) }
            if (yi < h) { val p = src[yi * w + x]; sa += A(p); sr += R(p); sg += G(p); sb += B(p) }
        }
    }
}

/** Blur mendekati Gaussian pada array premultiplied (di luar tepi dianggap transparan). */
internal fun blurP(p: IntArray, w: Int, h: Int, radius: Float, passes: Int = 3): IntArray {
    if (radius < 0.5f) return p
    val r = max(1, (radius * (if (passes == 1) 1f else 0.6f)).roundToInt())
    var cur = p
    val t = IntArray(p.size)
    var o = IntArray(p.size)
    repeat(passes) {
        boxH(cur, t, w, h, r); boxV(t, o, w, h, r)
        val x = cur; cur = o; o = if (x === p) IntArray(p.size) else x
    }
    return cur
}

/** Blur satu kanal (nilai 0..255). */
internal fun blurMask(m: IntArray, w: Int, h: Int, radius: Float): IntArray {
    if (radius < 0.5f) return m
    val a = IntArray(m.size) { m[it] shl 24 }
    val b = blurP(a, w, h, radius)
    return IntArray(m.size) { b[it] ushr 24 }
}

internal fun alphaMask(img: Img) = IntArray(img.px.size) { img.px[it] ushr 24 }
