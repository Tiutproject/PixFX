package com.example.pixfx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Latar area di luar kanvas: selalu gelap, supaya batas kanvas jelas di tema terang maupun gelap. */
val PreviewBg = Color(0xFF060911)

/** Panel "dark glassmorphism": translusen, gradasi halus, garis glow biru tipis. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(20.dp), alpha: Float = 0.74f): Modifier = composed {
    val cs = MaterialTheme.colorScheme
    val glow = cs.primary
    this.clip(shape)
        .background(Brush.verticalGradient(listOf(cs.surfaceContainerHigh.copy(alpha = alpha), cs.surfaceContainer.copy(alpha = alpha * 0.82f))), shape)
        .border(1.dp, Brush.linearGradient(listOf(glow.copy(alpha = 0.55f), glow.copy(alpha = 0.08f), glow.copy(alpha = 0.30f))), shape)
}

/** Latar workspace: gradasi navy dengan pendar biru lembut di pojok kanan atas. */
@Composable
fun WorkspaceBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val base = if (dark) listOf(Color(0xFF05070D), Color(0xFF0A1226), Color(0xFF05070D)) else listOf(Color(0xFFE9EEFB), Color(0xFFDCE6FF), Color(0xFFEFF3FC))
    val glow = cs.primary.copy(alpha = if (dark) 0.22f else 0.14f)
    Box(
        modifier.background(Brush.verticalGradient(base)).drawBehind {
            val c = Offset(size.width * 0.86f, size.height * 0.10f)
            val r = size.minDimension * 0.85f
            drawCircle(brush = Brush.radialGradient(listOf(glow, Color.Transparent), center = c, radius = r), radius = r, center = c)
        },
        content = content,
    )
}
