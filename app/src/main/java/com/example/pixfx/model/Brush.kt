package com.example.pixfx.model

import android.graphics.BlurMaskFilter
import android.graphics.DashPathEffect
import android.graphics.DiscretePathEffect
import android.graphics.Paint

val BrushNames = listOf("Pena", "Marker", "Pensil", "Airbrush", "Putus", "Titik")

/** Terapkan style brush ke Paint garis (strokeWidth dan color sudah diisi). */
fun Paint.applyBrush(style: Int) {
    val w = strokeWidth.coerceAtLeast(1f)
    when (style) {
        1 -> { strokeCap = Paint.Cap.SQUARE; alpha = (alpha * 0.55f).toInt() }
        2 -> pathEffect = DiscretePathEffect(3f, w * 0.18f)
        3 -> maskFilter = BlurMaskFilter(w * 0.45f, BlurMaskFilter.Blur.NORMAL)
        4 -> pathEffect = DashPathEffect(floatArrayOf(w * 2.5f, w * 2f), 0f)
        5 -> pathEffect = DashPathEffect(floatArrayOf(0.1f, w * 1.8f), 0f)
    }
}
