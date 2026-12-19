package com.example.pixfx.engine

import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class Solid3DKind(val title: String) {
    CAPSULE("Capsule"), CONE("Cone"), CUBE_FRAME("Cube Frame"), CUBE("Cube"), ROUNDED_CUBE("Rounded Cube"), LENS("Lens"),
    ANVIL("Anvil"), ARROW("Arrow"), BARREL("Barrel"), BOWL("Bowl"), BULLET("Bullet"), CHAIN_LINK("Chain Link"), COIN("Coin"),
    CRYSTAL("Crystal"), DIAMOND("Diamond"), EGG("Egg"), GEM("Gem"), HEX_NUT("Hex Nut"), MUSHROOM("Mushroom"), SAUCER("Saucer"), TEARDROP("Teardrop"),
}

data class Solid3DSpec(
    val kind: Solid3DKind = Solid3DKind.CUBE,
    val rotX: Float = -25f, val rotY: Float = 35f, val rotZ: Float = 0f,
    val color: Int = 0xFFC9CDD6.toInt(),
    val shine: Float = 0.6f, val metal: Float = 0.35f,
    val lightAngle: Float = 40f, val lightElev: Float = 50f,
    val shadow: Float = 0.5f, val ambient: Float = 0.22f,
)

/** Generator objek 3D: raymarching SDF di CPU (multi-thread). Mengembalikan gambar transparan. */
object Solid3D {
    private class V(val x: Float, val y: Float, val z: Float)

    fun defaultFor(kind: Solid3DKind): Solid3DSpec = when (kind) {
        Solid3DKind.COIN, Solid3DKind.LENS -> Solid3DSpec(kind, rotX = 62f, rotY = 0f, rotZ = 20f)
        Solid3DKind.ARROW -> Solid3DSpec(kind, rotX = -15f, rotY = 25f, rotZ = -40f)
        Solid3DKind.CAPSULE -> Solid3DSpec(kind, rotZ = 35f)
        Solid3DKind.CHAIN_LINK -> Solid3DSpec(kind, rotX = 20f, rotY = 55f)
        Solid3DKind.BARREL, Solid3DKind.BULLET, Solid3DKind.TEARDROP, Solid3DKind.EGG, Solid3DKind.MUSHROOM, Solid3DKind.BOWL, Solid3DKind.ANVIL, Solid3DKind.CONE ->
            Solid3DSpec(kind, rotX = -18f, rotY = 28f)
        else -> Solid3DSpec(kind)
    }

    // ---------------- SDF primitif ----------------
    private fun len2(a: Float, b: Float) = sqrt(a * a + b * b)
    private fun len3(a: Float, b: Float, c: Float) = sqrt(a * a + b * b + c * c)
    private fun sdSphere(x: Float, y: Float, z: Float, r: Float) = len3(x, y, z) - r
    private fun sdBox(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float): Float {
        val qx = abs(x) - bx; val qy = abs(y) - by; val qz = abs(z) - bz
        return len3(max(qx, 0f), max(qy, 0f), max(qz, 0f)) + min(max(qx, max(qy, qz)), 0f)
    }
    private fun sdRoundBox(x: Float, y: Float, z: Float, b: Float, r: Float) = sdBox(x, y, z, b - r, b - r, b - r) - r
    private fun sdBoxFrame(px: Float, py: Float, pz: Float, b: Float, e: Float): Float {
        val x = abs(px) - b; val y = abs(py) - b; val z = abs(pz) - b
        val qx = abs(x + e) - e; val qy = abs(y + e) - e; val qz = abs(z + e) - e
        val d1 = len3(max(x, 0f), max(qy, 0f), max(qz, 0f)) + min(max(x, max(qy, qz)), 0f)
        val d2 = len3(max(qx, 0f), max(y, 0f), max(qz, 0f)) + min(max(qx, max(y, qz)), 0f)
        val d3 = len3(max(qx, 0f), max(qy, 0f), max(z, 0f)) + min(max(qx, max(qy, z)), 0f)
        return min(min(d1, d2), d3)
    }
    private fun sdCapsule(x: Float, y: Float, z: Float, h: Float, r: Float) = len3(x, y - y.coerceIn(-h, h), z) - r
    private fun sdCylinder(x: Float, y: Float, z: Float, h: Float, r: Float): Float {
        val dx = len2(x, z) - r; val dy = abs(y) - h
        return min(max(dx, dy), 0f) + len2(max(dx, 0f), max(dy, 0f))
    }
    private fun sdRoundCyl(x: Float, y: Float, z: Float, h: Float, r: Float, rb: Float): Float {
        val dx = len2(x, z) - r + rb; val dy = abs(y) - h + rb
        return min(max(dx, dy), 0f) + len2(max(dx, 0f), max(dy, 0f)) - rb
    }
    private fun sdTorus(x: Float, y: Float, z: Float, big: Float, r: Float) = len2(len2(x, z) - big, y) - r
    private fun sdLink(x: Float, y: Float, z: Float, le: Float, r1: Float, r2: Float): Float {
        val qy = max(abs(y) - le, 0f)
        return len2(len2(x, qy) - r1, z) - r2
    }
    private fun sdOct(x: Float, y: Float, z: Float, s: Float) = (abs(x) + abs(y) + abs(z) - s) * 0.57735027f
    private fun sdEllipsoid(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float): Float {
        val k0 = len3(x / rx, y / ry, z / rz); val k1 = len3(x / (rx * rx), y / (ry * ry), z / (rz * rz))
        return if (k1 < 1e-6f) -min(rx, min(ry, rz)) else k0 * (k0 - 1f) / k1
    }
    private fun sdRoundCone(x: Float, y: Float, z: Float, r1: Float, r2: Float, h: Float): Float {
        val b = (r1 - r2) / h; val a = sqrt(1f - b * b)
        val qx = len2(x, z); val qy = y
        val k = qx * -b + qy * a
        return if (k < 0f) len2(qx, qy) - r1 else if (k > a * h) len2(qx, qy - h) - r2 else qx * a + qy * b - r1
    }
    private fun sdCone(x: Float, y: Float, z: Float, sa: Float, ca: Float, h: Float): Float {
        val qx = h * sa / ca; val qy = -h
        val wx = len2(x, z); val wy = y
        val t1 = ((wx * qx + wy * qy) / (qx * qx + qy * qy)).coerceIn(0f, 1f)
        val ax = wx - qx * t1; val ay = wy - qy * t1
        val t2 = (wx / qx).coerceIn(0f, 1f)
        val bx = wx - qx * t2; val by = wy - qy * 1f
        val d = min(ax * ax + ay * ay, bx * bx + by * by)
        val k = -1f
        val s = max(k * (wx * qy - wy * qx), k * (wy - qy))
        return sqrt(d) * (if (s > 0f) 1f else -1f)
    }
    private fun sdHexPrismY(x: Float, y: Float, z: Float, r: Float, hh: Float): Float {
        // prisma segi enam dengan sumbu Y (iq sdHexPrism dengan sumbu dipertukarkan)
        var px = abs(x); var py = abs(z); val pz = abs(y)
        val kx = -0.8660254f; val ky = 0.5f; val kz = 0.57735f
        val d0 = min(kx * px + ky * py, 0f)
        px -= 2f * d0 * kx; py -= 2f * d0 * ky
        val dx = len2(px - px.coerceIn(-kz * r, kz * r), py - r) * (if (py - r >= 0f) 1f else -1f)
        val dy = pz - hh
        return min(max(dx, dy), 0f) + len2(max(dx, 0f), max(dy, 0f))
    }
    private fun smin(a: Float, b: Float, k: Float): Float { val h = (0.5f + 0.5f * (b - a) / k).coerceIn(0f, 1f); return b + (a - b) * h - k * h * (1f - h) }

    private fun sdf(kind: Solid3DKind, x: Float, y: Float, z: Float): Float = when (kind) {
        Solid3DKind.CAPSULE -> sdCapsule(x, y, z, 0.45f, 0.4f)
        Solid3DKind.CONE -> sdCone(x, y - 0.7f, z, 0.479f, 0.878f, 1.4f)
        Solid3DKind.CUBE_FRAME -> sdBoxFrame(x, y, z, 0.7f, 0.09f)
        Solid3DKind.CUBE -> sdRoundBox(x, y, z, 0.62f, 0.025f)
        Solid3DKind.ROUNDED_CUBE -> sdRoundBox(x, y, z, 0.64f, 0.2f)
        Solid3DKind.LENS -> max(sdSphere(x, y, z - 1.5f, 1.7f), sdSphere(x, y, z + 1.5f, 1.7f))
        Solid3DKind.ANVIL -> min(min(sdBox(x, y + 0.6f, z, 0.62f, 0.13f, 0.38f), sdBox(x, y + 0.25f, z, 0.26f, 0.25f, 0.24f)),
            min(sdBox(x, y - 0.18f, z, 0.62f, 0.18f, 0.4f), sdRoundCone(y - 0.18f, x - 0.55f, z, 0.2f, 0.05f, 0.65f)))
        Solid3DKind.ARROW -> min(sdBox(x, y + 0.4f, z, 0.17f, 0.45f, 0.17f), sdCone(x, y - 1.0f, z, 0.5f, 0.866f, 0.95f))
        Solid3DKind.BARREL -> { val r = 0.68f * (1f - 0.22f * (y / 0.8f) * (y / 0.8f)); max(len2(x, z) - r, abs(y) - 0.8f) }
        Solid3DKind.BOWL -> max(abs(len3(x, y - 0.1f, z) - 0.85f) - 0.07f, y - 0.4f)
        Solid3DKind.BULLET -> min(sdCylinder(x, y + 0.35f, z, 0.45f, 0.4f), sdRoundCone(x, y - 0.1f, z, 0.4f, 0.1f, 0.75f))
        Solid3DKind.CHAIN_LINK -> sdLink(x, y, z, 0.32f, 0.4f, 0.14f)
        Solid3DKind.COIN -> sdRoundCyl(x, y, z, 0.11f, 0.85f, 0.045f)
        Solid3DKind.CRYSTAL -> max(sdHexPrismY(x, y, z, 0.45f, 1.1f), sdOct(x, y * 0.55f, z, 0.95f) * 0.9f)
        Solid3DKind.DIAMOND -> { val yy = if (y < 0f) y * 0.62f else y * 1.15f; max(sdOct(x, yy, z, 1.0f) * 0.9f, y - 0.36f) }
        Solid3DKind.EGG -> { val px = len2(x, z); val py = y + 0.05f; val ra = 0.62f; val rb = 0.22f; val r = ra - rb; val k = 1.7320508f
            (if (py < 0f) len2(px, py) - r else if (k * (px + r) < py) len2(px, py - k * r) else len2(px + r, py) - 2f * r) - rb }
        Solid3DKind.GEM -> { val c = 0.7071f; val rx = x * c - z * c; val rz = x * c + z * c
            max(max(sdOct(x, y, z, 0.95f), sdOct(rx, y, rz, 0.95f)), y - 0.5f) * 0.9f }
        Solid3DKind.HEX_NUT -> max(max(sdHexPrismY(x, y, z, 0.78f, 0.28f), -sdCylinder(x, y, z, 1f, 0.36f)), len3(x, y * 1.6f, z) - 1.02f)
        Solid3DKind.MUSHROOM -> smin(max(sdEllipsoid(x, y - 0.2f, z, 0.9f, 0.62f, 0.9f), -(y - 0.2f)), sdCylinder(x, y + 0.25f, z, 0.45f, 0.2f + 0.04f * (y + 0.7f)), 0.06f)
        Solid3DKind.SAUCER -> min(sdEllipsoid(x, y, z, 1.05f, 0.2f, 1.05f), max(sdEllipsoid(x, y - 0.12f, z, 0.5f, 0.38f, 0.5f), -(y - 0.1f)))
        Solid3DKind.TEARDROP -> sdRoundCone(x, y + 0.5f, z, 0.5f, 0.05f, 1.15f)
    }

    // ---------------- render ----------------
    fun render(spec: Solid3DSpec, size: Int): Img {
        val n = size.coerceIn(32, 1024)
        val out = IntArray(n * n)
        val rx = Math.toRadians(spec.rotX.toDouble()); val ry = Math.toRadians(spec.rotY.toDouble()); val rz = Math.toRadians(spec.rotZ.toDouble())
        val cx = cos(rx).toFloat(); val sx = sin(rx).toFloat(); val cy = cos(ry).toFloat(); val sy = sin(ry).toFloat(); val cz = cos(rz).toFloat(); val sz = sin(rz).toFloat()
        // R = Rz * Ry * Rx ; objek dirotasi dengan R; titik dunia -> lokal memakai R^T
        val m = floatArrayOf(
            cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx,
            sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx,
            -sy, cy * sx, cy * cx)
        fun lx(x: Float, y: Float, z: Float) = m[0] * x + m[3] * y + m[6] * z
        fun ly(x: Float, y: Float, z: Float) = m[1] * x + m[4] * y + m[7] * z
        fun lz(x: Float, y: Float, z: Float) = m[2] * x + m[5] * y + m[8] * z
        fun d(x: Float, y: Float, z: Float) = sdf(spec.kind, lx(x, y, z), ly(x, y, z), lz(x, y, z))

        val la = Math.toRadians(spec.lightAngle.toDouble()); val le = Math.toRadians(spec.lightElev.toDouble())
        val lxv = (cos(le) * sin(la)).toFloat(); val lyv = sin(le).toFloat(); val lzv = (-cos(le) * cos(la)).toFloat()
        val ext = 1.25f; val px = 2f * ext / n
        val cr = R(spec.color) / 255f; val cg = G(spec.color) / 255f; val cb = B(spec.color) / 255f
        val shin = spec.shine.coerceIn(0f, 1f); val metal = spec.metal.coerceIn(0f, 1f)

        IntStream.range(0, n).parallel().forEach { j ->
            for (i in 0 until n) {
                val ox = (i + 0.5f) / n * 2f * ext - ext; val oy = ext - (j + 0.5f) / n * 2f * ext
                var t = 0f; var minD = 1e9f; var hit = false
                for (step in 0 until 80) {
                    val dd = d(ox, oy, -3f + t)
                    if (dd < minD) minD = dd
                    if (dd < 0.0012f) { hit = true; break }
                    t += dd * 0.85f
                    if (t > 6f) break
                }
                if (!hit) {
                    val a = (1f - minD / (px * 1.1f)).coerceIn(0f, 1f)
                    if (a > 0.01f) out[j * n + i] = pk((a * 200f).toInt(), (cr * 255).toInt(), (cg * 255).toInt(), (cb * 255).toInt())
                    continue
                }
                val hz = -3f + t; val e = 0.0025f
                val nx = d(ox + e, oy, hz) - d(ox - e, oy, hz); val ny = d(ox, oy + e, hz) - d(ox, oy - e, hz); val nz = d(ox, oy, hz + e) - d(ox, oy, hz - e)
                val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
                val Nx = nx / nl; val Ny = ny / nl; val Nz = nz / nl
                val diff = max(0f, Nx * lxv + Ny * lyv + Nz * lzv)
                // bayangan lembut
                var sh = 1f
                if (spec.shadow > 0.01f) {
                    var tt = 0.03f
                    for (k in 0 until 22) {
                        val dd = d(ox + lxv * tt, oy + lyv * tt, hz + lzv * tt)
                        sh = min(sh, 6f * dd / tt); if (sh < 0.02f) break
                        tt += dd.coerceIn(0.02f, 0.25f)
                    }
                    sh = 1f - spec.shadow * (1f - sh.coerceIn(0f, 1f))
                }
                val hx = lxv; val hy = lyv; val hzv = lzv - 1f
                val hl = sqrt(hx * hx + hy * hy + hzv * hzv).coerceAtLeast(1e-6f)
                val spec1 = max(0f, Nx * hx / hl + Ny * hy / hl + Nz * hzv / hl).pow(6f + shin * 120f) * shin
                // refleksi lingkungan sederhana (langit gelap-terang)
                val rvz = -1f - 2f * Nz * (-1f) * -1f   // r = d - 2(n.d)n dengan d=(0,0,1)
                val ry2 = -2f * Nz * Ny; val rx2 = -2f * Nz * Nx
                val env = (0.5f + 0.5f * ry2 + 0.15f * rx2).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
                val rim = (1f - abs(Nz)).pow(3f) * 0.25f
                val dl = spec.ambient + (1f - spec.ambient) * diff * sh
                val er = lerpF(0.10f, 1f, env); val eg = lerpF(0.11f, 1f, env); val eb = lerpF(0.14f, 1f, env)
                var rr = lerpF(cr * dl, cr * er * (0.35f + 0.65f * sh), metal)
                var gg = lerpF(cg * dl, cg * eg * (0.35f + 0.65f * sh), metal)
                var bb = lerpF(cb * dl, cb * eb * (0.35f + 0.65f * sh), metal)
                val sp = spec1 * sh
                rr += sp + rim; gg += sp + rim; bb += sp + rim
                out[j * n + i] = pk(255, c8(rr * 255f), c8(gg * 255f), c8(bb * 255f))
            }
        }
        return Img(n, n, out)
    }
}
