package com.example.pixfx.model

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.util.LruCache
import com.example.pixfx.engine.Deco
import com.example.pixfx.engine.Effect
import com.example.pixfx.engine.EffectKind
import com.example.pixfx.engine.Fx
import com.example.pixfx.engine.Img
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Konteks render. outScale = piksel keluaran per satuan dokumen. preview=true -> raster di-cache & dihitung async. */
class RenderCtx(val docW: Int, val docH: Int, val bg: Int, val preview: Boolean, val outScale: Float, val sync: Boolean = !preview)

/** Hasil raster + skala raster yang dipakai membuatnya (penting saat raster lama dipakai sementara). */
class Raster(val bmp: Bitmap, val rs: Float)

/**
 * Pipeline render: setiap layer dirasterisasi (isi -> efek -> border -> shadow) ke bitmap, lalu dikomposisikan
 * dengan blend mode, grup, dan mask. Raster di-cache dan diproses di thread latar saat preview.
 */
object Compositor {
    /** Dipanggil (dari thread latar) saat raster baru siap, agar UI menggambar ulang. */
    @Volatile var onInvalidate: (() -> Unit)? = null

    private val cache = object : LruCache<String, Raster>(140 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Raster) = value.bmp.byteCount
    }
    private val lastGood = ConcurrentHashMap<Long, Raster>()
    private val latestKey = ConcurrentHashMap<Long, String>()
    private val pending: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "pixfx-raster").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }

    fun clearCache() { cache.evictAll(); lastGood.clear() }

    private class Walk(val stopAt: Long?) { var stopped = false }

    fun drawAll(c: Canvas, layers: List<Layer>, ctx: RenderCtx, stopAt: Long? = null) {
        drawChildren(c, layers, null, ctx, Walk(stopAt))
    }

    private fun drawChildren(c: Canvas, all: List<Layer>, parent: Long?, ctx: RenderCtx, w: Walk) {
        for (l in all) {
            if (w.stopped) return
            if (l.parentId != parent) continue
            drawNode(c, all, l, ctx, w, null)
        }
    }

    private fun drawNode(c: Canvas, all: List<Layer>, l: Layer, ctx: RenderCtx, w: Walk, override: BlendMode?) {
        if (l.id == w.stopAt) { w.stopped = true; return }
        if (!l.visible) return
        if (l.type == LayerType.GROUP) drawGroup(c, all, l, ctx, w, override) else drawLeaf(c, all, l, ctx, override)
    }

    private fun drawGroup(c: Canvas, all: List<Layer>, g: Layer, ctx: RenderCtx, w: Walk, override: BlendMode?) {
        val kids = all.filter { it.parentId == g.id }
        if (kids.isEmpty()) return
        val needsLayer = g.groupType != GroupType.NORMAL || g.opacity < 1f || g.blend != Blend.NORMAL || override != null
        if (!needsLayer) { drawChildren(c, all, g.id, ctx, w); return }
        val p = Paint().apply { alpha = (g.opacity.coerceIn(0f, 1f) * 255).toInt(); blendMode = override ?: g.blend.mode ?: BlendMode.SRC_OVER }
        val sc = c.saveLayer(0f, 0f, ctx.docW.toFloat(), ctx.docH.toFloat(), p)
        if (g.groupType == GroupType.NORMAL) {
            drawChildren(c, all, g.id, ctx, w)
        } else {
            // Mask group: layer paling bawah di dalam grup = bentuk mask; sisanya = konten yang dipotong.
            val mask = kids.first()
            for (k in kids.drop(1)) { if (w.stopped) break; drawNode(c, all, k, ctx, w, null) }
            if (!w.stopped) drawNode(c, all, mask, ctx, w, if (g.groupType == GroupType.MASK_ON) BlendMode.DST_IN else BlendMode.DST_OUT)
        }
        c.restoreToCount(sc)
    }

    private fun drawLeaf(c: Canvas, all: List<Layer>, l: Layer, ctx: RenderCtx, override: BlendMode?) {
        val rsWanted = rasterScale(l, ctx)
        val r = rasterFor(l, rsWanted, all, ctx) ?: return
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
            alpha = (l.opacity.coerceIn(0f, 1f) * 255).toInt()
            blendMode = override ?: l.blend.mode ?: BlendMode.SRC_OVER
        }
        c.save()
        c.translate(l.x, l.y)
        c.rotate(l.rotation)
        // gunakan rs milik raster itu sendiri: raster sementara (lama) tetap digambar dengan ukuran yang benar
        c.scale(l.scale * l.sx / r.rs * (if (l.flipH) -1f else 1f), l.scale * l.sy / r.rs * (if (l.flipV) -1f else 1f))
        c.drawBitmap(r.bmp, -r.bmp.width / 2f, -r.bmp.height / 2f, p)
        c.restore()
    }

    // ------------------------------------------------------------------ raster
    private fun rasterScale(l: Layer, ctx: RenderCtx): Float {
        var rs = (ctx.outScale * l.scale * max(max(l.sx, l.sy), 1f)).coerceIn(0.1f, 8f)
        if (ctx.preview) { // kuantisasi agar kunci cache stabil saat pinch-zoom
            rs = 1.25f.pow((ln(rs.toDouble()) / ln(1.25)).roundToInt().toFloat())
            rs = min(rs, 1.6f)
        }
        val side = max(l.w, l.h).coerceAtLeast(1f)
        return min(rs, 3600f / side)
    }

    private fun keyFor(l: Layer, rs: Float, all: List<Layer>, ctx: RenderCtx): String {
        val vis = l.copy(x = 0f, y = 0f, rotation = 0f, scale = 1f, opacity = 1f, blend = Blend.NORMAL, locked = false,
            visible = true, name = "", parentId = null, groupType = GroupType.NORMAL, flipH = false, flipV = false, sx = 1f, sy = 1f).hashCode()
        var key = "${l.id}|${(rs * 1000).toInt()}|$vis"
        if (l.effects.any { it.enabled && it.kind == EffectKind.COPY_BACKGROUND }) {
            key += "|${l.x},${l.y},${l.rotation},${l.scale},${l.sx},${l.sy}|${all.takeWhile { it.id != l.id }.hashCode()}|${ctx.bg}|${ctx.docW}x${ctx.docH}"
        }
        return key
    }

    private fun rasterFor(l: Layer, rs: Float, all: List<Layer>, ctx: RenderCtx): Raster? {
        val key = keyFor(l, rs, all, ctx)
        cache.get(key)?.let { lastGood[l.id] = it; return it }
        if (ctx.sync || !ctx.preview) {
            val r = produce(l, rs, all, ctx, true)
            cache.put(key, r); lastGood[l.id] = r
            return r
        }
        latestKey[l.id] = key
        if (pending.add(key)) {
            val bgCtx = RenderCtx(ctx.docW, ctx.docH, ctx.bg, true, ctx.outScale, true)
            val snapshot = all
            exec.execute {
                try {
                    if (latestKey[l.id] == key) {
                        val r = produce(l, rs, snapshot, bgCtx, true)
                        cache.put(key, r); lastGood[l.id] = r
                        onInvalidate?.invoke()
                    }
                } catch (_: Throwable) {
                } finally { pending.remove(key) }
            }
        }
        // sambil menunggu: tampilkan raster terakhir, atau raster cepat tanpa efek
        lastGood[l.id]?.let { return it }
        return if (l.type == LayerType.SOLID3D) null else produce(l.copy(effects = emptyList(), shadow = false, borderWidth = 0f), rs, all, ctx, false)
    }

    private fun padFor(l: Layer, rs: Float): Int {
        var m = 2f
        if (l.type == LayerType.TEXT && (l.textBgColor ushr 24) > 0) m += l.textBgPadding * 1.5f
        m += l.strokeWidth
        if (l.borderWidth > 0f) m += l.borderWidth + l.borderBlur * 2f
        if (l.shadow) m += l.shadowDistance + l.shadowBlur * 2f + max(0f, l.shadowSpread)
        for (e in l.effects) m += Deco.extent(e)
        return (m * rs).toInt().coerceIn(0, 700)
    }

    private fun produce(l: Layer, rsIn: Float, all: List<Layer>, ctx: RenderCtx, full: Boolean): Raster {
        var rs = rsIn
        var pad = if (full) padFor(l, rs) else 2
        val maxSide = 4096f
        val needed = max(l.w, l.h) * rs + 2 * pad
        if (needed > maxSide) { rs *= (maxSide - 2 * pad) / (max(l.w, l.h) * rs); pad = if (full) padFor(l, rs) else 2 }
        val rw = (Math.ceil((l.w * rs).toDouble()).toInt() + 2 * pad).coerceAtLeast(2)
        val rh = (Math.ceil((l.h * rs).toDouble()).toInt() + 2 * pad).coerceAtLeast(2)
        var bmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.translate(rw / 2f, rh / 2f)
        cv.scale(rs, rs)
        LayerRenderer.drawBody(cv, l, rs)
        if (!full || (l.effects.none { it.enabled } && !l.shadow && l.borderWidth <= 0f)) return Raster(bmp, rs)

        var img = toImg(bmp)
        bmp.recycle()
        for (e in l.effects) {
            if (!e.enabled) continue
            img = if (e.kind == EffectKind.COPY_BACKGROUND) copyBackground(img, l, rs, all, ctx, e) else Fx.apply(img, e, rs)
        }
        if (l.borderWidth > 0f) img = Deco.border(img, l.borderWidth * rs, l.borderColor, l.borderOpacity, l.borderBlur * rs, l.borderInside)
        if (l.shadow) {
            val a = Math.toRadians(l.shadowAngle.toDouble())
            img = Deco.shadow(img, l.shadowColor, l.shadowBlur * rs, (cos(a) * l.shadowDistance * rs).toInt(), (sin(a) * l.shadowDistance * rs).toInt(), l.shadowSpread * rs)
        }
        return Raster(Bitmap.createBitmap(img.px, img.w, img.h, Bitmap.Config.ARGB_8888), rs)
    }

    private fun toImg(b: Bitmap): Img {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return Img(b.width, b.height, px)
    }

    /** Copy Background: ambil hasil komposisi semua layer di bawah, potong sesuai siluet layer ini. */
    private fun copyBackground(img: Img, l: Layer, rs: Float, all: List<Layer>, ctx: RenderCtx, e: Effect): Img {
        val kb = min(max(ctx.outScale, 0.25f), 4096f / max(ctx.docW, ctx.docH)).coerceAtMost(2f)
        val below = Bitmap.createBitmap((ctx.docW * kb).toInt().coerceAtLeast(1), (ctx.docH * kb).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val bc = Canvas(below)
        bc.scale(kb, kb)
        bc.drawColor(ctx.bg)
        // hanya layer di bawah layer ini (stopAt) -> tidak mungkin rekursi melingkar
        drawAll(bc, all, RenderCtx(ctx.docW, ctx.docH, ctx.bg, ctx.preview, kb, true), stopAt = l.id)
        val out = Bitmap.createBitmap(img.w, img.h, Bitmap.Config.ARGB_8888)
        val oc = Canvas(out)
        oc.save()
        oc.translate(img.w / 2f, img.h / 2f)
        oc.scale(rs / (l.scale * l.sx), rs / (l.scale * l.sy))
        oc.rotate(-l.rotation)
        oc.translate(-l.x, -l.y)
        oc.scale(1f / kb, 1f / kb)
        oc.drawBitmap(below, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (e.f("opacity") / 100f * 255).toInt().coerceIn(0, 255) })
        oc.restore()
        val shape = Bitmap.createBitmap(img.px, img.w, img.h, Bitmap.Config.ARGB_8888)
        oc.drawBitmap(shape, 0f, 0f, Paint().apply { blendMode = BlendMode.DST_IN })
        below.recycle(); shape.recycle()
        val r = toImg(out)
        out.recycle()
        return r
    }

    /** Thumbnail kecil satu layer (tanpa efek) untuk panel layer. */
    fun layerThumb(l: Layer, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        if (l.type == LayerType.GROUP) return bmp
        val c = Canvas(bmp)
        val side = max(max(l.w, l.h), 1f)
        val k = (size - 6f) / side
        c.translate(size / 2f, size / 2f)
        c.scale(k, k)
        LayerRenderer.drawBody(c, l.copy(shadow = false), k)
        return bmp
    }
}
