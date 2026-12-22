package com.example.pixfx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.Image
import com.example.pixfx.EditorViewModel
import com.example.pixfx.R
import com.example.pixfx.model.Compositor
import com.example.pixfx.model.Layer
import com.example.pixfx.model.LayerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val LONG_PRESS_MS = 700L

@Composable
private fun StripThumb(l: Layer) {
    val keyLayer = l.copy(x = 0f, y = 0f, rotation = 0f, scale = 1f, opacity = 1f, effects = emptyList(), visible = true, locked = false, name = "", parentId = null, sx = 1f, sy = 1f)
    val bmp by produceState<ImageBitmap?>(null, keyLayer) {
        value = withContext(Dispatchers.Default) { runCatching { Compositor.layerThumb(l, 80).asImageBitmap() }.getOrNull() }
    }
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (l.type == LayerType.GROUP) Icon(Icons.Outlined.Folder, null, Modifier.size(20.dp)) else bmp?.let { Image(it, null, Modifier.size(36.dp).padding(2.dp)) }
    }
}

/**
 * Sistem layer yang selalu tampak di bawah workspace (seperti Alight Motion).
 * Ketuk = pilih layer. Tahan 0,7 detik lalu geser naik/turun = ubah urutan tumpukan.
 */
@Composable
fun LayerStrip(vm: EditorViewModel, modifier: Modifier, onMinimize: (() -> Unit)? = null) {
    val s = vm.state
    val haptic = LocalHapticFeedback.current
    val rowH = 46.dp
    val rowPx = with(LocalDensity.current) { (rowH + 4.dp).toPx() }   // tinggi baris + jarak antarbaris
    var dragId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }

    fun flat(parent: Long?, depth: Int): List<Pair<Layer, Int>> =
        s.layers.filter { it.parentId == parent }.asReversed().flatMap { listOf(it to depth) + if (it.type == LayerType.GROUP) flat(it.id, depth + 1) else emptyList() }

    Surface(modifier.glass(RoundedCornerShape(18.dp)), shape = RoundedCornerShape(18.dp), color = androidx.compose.ui.graphics.Color.Transparent) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${stringResource(R.string.tab_layers)} (${s.layers.size})", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    stringResource(R.string.layer_reorder_hint), Modifier.weight(if (onMinimize != null) 1.6f else 1.2f), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
                if (onMinimize != null) Box(Modifier.size(32.dp).springClick(onClick = onMinimize), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ChevronRight, stringResource(R.string.sidebar_minimize), Modifier.size(22.dp))
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (s.layers.isEmpty()) Text(stringResource(R.string.no_layers), Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                flat(null, 0).forEach { (l, depth) ->
                    key(l.id) {
                        val dragging = dragId == l.id
                        val selected = l.id == s.selectedId
                        val shape = RoundedCornerShape(12.dp)
                        Row(
                            Modifier.fillMaxWidth().height(rowH).padding(start = (depth * 16).dp).zIndex(if (dragging) 1f else 0f)
                                .graphicsLayer { translationY = if (dragging) dragOffset else 0f; val k = if (dragging) 1.03f else 1f; scaleX = k; scaleY = k; shadowElevation = if (dragging) 24f else 0f }
                                .clip(shape)
                                .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                Modifier.weight(1f).height(rowH).pointerInput(l.id) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val slop = viewConfiguration.touchSlop
                                        // 0 = ketuk, 1 = bergerak (biarkan daftar menggulir); null = tahan 0,7 dtk (long press)
                                        val outcome = withTimeoutOrNull(LONG_PRESS_MS) {
                                            var res = 1
                                            while (true) {
                                                val ev = awaitPointerEvent()
                                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!ch.pressed) { res = 0; break }
                                                if ((ch.position - down.position).getDistance() > slop) { res = 1; break }
                                            }
                                            res
                                        }
                                        when (outcome) {
                                            0 -> vm.select(l.id)
                                            null -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                vm.select(l.id)
                                                dragId = l.id; dragOffset = 0f
                                                var acc = 0f
                                                do {
                                                    val ev = awaitPointerEvent()
                                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (ch.positionChanged()) {
                                                        acc += ch.position.y - ch.previousPosition.y
                                                        ch.consume()
                                                        while (acc < -rowPx * 0.55f) {            // geser ke atas -> naik di tumpukan
                                                            val moved = vm.moveLayerLive(l.id, +1)
                                                            if (moved == 0) { acc = -rowPx * 0.55f; break }
                                                            acc += moved * rowPx
                                                        }
                                                        while (acc > rowPx * 0.55f) {             // geser ke bawah -> turun di tumpukan
                                                            val moved = vm.moveLayerLive(l.id, -1)
                                                            if (moved == 0) { acc = rowPx * 0.55f; break }
                                                            acc -= moved * rowPx
                                                        }
                                                        dragOffset = acc
                                                    }
                                                } while (ev.changes.any { it.pressed })
                                                vm.commitLive()
                                                dragId = null; dragOffset = 0f
                                            }
                                            else -> {}
                                        }
                                    }
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Spacer(Modifier.width(6.dp))
                                StripThumb(l)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    if (l.type == LayerType.TEXT) l.text.take(24) else l.name, Modifier.weight(1f), maxLines = 1,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Box(Modifier.size(40.dp).springClick { vm.toggleLock(l.id) }, contentAlignment = Alignment.Center) {
                                Icon(if (l.locked) Icons.Default.Lock else Icons.Default.LockOpen, stringResource(R.string.lock_layer), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Box(Modifier.size(40.dp).springClick { vm.toggleVisible(l.id) }, contentAlignment = Alignment.Center) {
                                Icon(if (l.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, stringResource(R.string.visible), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
