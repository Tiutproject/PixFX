package com.example.pixfx.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** True bila pengguna mematikan animasi sistem (Pengaturan > Opsi pengembang / Aksesibilitas). */
val LocalReducedMotion = staticCompositionLocalOf { false }

@Composable
fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
}

/** Spring "bouncy" standar PixFX. */
fun <T> pixSpring(damping: Float = 0.5f, stiffness: Float = 420f) = spring<T>(dampingRatio = damping, stiffness = stiffness)

/** Tekan: mengecil ~0.93 lalu memantul kembali dengan spring. Tanpa ripple (diganti feedback skala). */
fun Modifier.springClick(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.93f else 1f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.4f, stiffness = 520f), label = "press",
    )
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent
    this.graphicsLayer { scaleX = scale; scaleY = scale }
        .onFocusChanged { focused = it.isFocused }
        .border(2.dp, ring, RoundedCornerShape(14.dp))
        .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

/** Item terpilih: membesar sedikit + bingkai dan glow putih lembut (spring). */
fun Modifier.selectGlow(selected: Boolean, shape: Shape = RoundedCornerShape(16.dp)): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val t by animateFloatAsState(if (selected) 1f else 0f, if (reduced) snap() else spring(dampingRatio = 0.5f, stiffness = 380f), label = "sel")
    val c = MaterialTheme.colorScheme.onSurface
    val m = this.graphicsLayer { val s = 1f + 0.035f * t; scaleX = s; scaleY = s }
    if (t > 0.01f) m
        .shadow((12f * t).dp, shape, clip = false, ambientColor = c.copy(alpha = 0.55f), spotColor = c.copy(alpha = 0.85f))
        .border((1.5f * t).dp, c.copy(alpha = 0.55f * t), shape)
    else m
}

/** Pantulan kecil saat sebuah ikon/tool menjadi aktif. */
fun Modifier.bounceWhen(active: Boolean): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val s = remember { Animatable(1f) }
    LaunchedEffect(active) {
        if (active && !reduced) { s.snapTo(1.22f); s.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 420f)) } else s.snapTo(1f)
    }
    this.graphicsLayer { scaleX = s.value; scaleY = s.value }
}

/** Muncul berurutan (staggered) dengan spring: dipakai pada menu Tambah (+). */
fun Modifier.staggerIn(index: Int): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val a = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) { delay(index * 45L); a.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 300f)) } }
    this.graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1f - a.value) * 36f; scaleX = 0.85f + 0.15f * a.value; scaleY = 0.85f + 0.15f * a.value }
}

/** Rotasi halus (mis. tombol + menjadi ×). */
fun Modifier.springRotate(target: Float): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val r by animateFloatAsState(target, if (reduced) snap() else spring(dampingRatio = 0.5f, stiffness = 300f), label = "rot")
    this.graphicsLayer { rotationZ = r }
}
