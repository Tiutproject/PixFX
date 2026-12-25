package com.example.pixfx.ui

import com.example.pixfx.model.applyBrush
import android.graphics.Paint
import android.graphics.Path
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.pixfx.EditorViewModel
import com.example.pixfx.R
import com.example.pixfx.Tool
import com.example.pixfx.data.ExportFormat
import com.example.pixfx.model.Layer
import com.example.pixfx.model.LayerRenderer
import com.example.pixfx.model.LayerType
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.example.pixfx.model.Stickers
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.ui.graphics.toArgb
import com.example.pixfx.model.Compositor
import com.example.pixfx.model.RenderCtx
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import kotlin.math.hypot
import kotlin.math.min

private class Viewport(val scale: Float, val ox: Float, val oy: Float) {
    fun toDoc(o: Offset) = Offset((o.x - ox) / scale, (o.y - oy) / scale)
}

private fun viewport(w: Float, h: Float, docW: Int, docH: Int, zoom: Float = 1f, panX: Float = 0f, panY: Float = 0f): Viewport {
    val pad = 24f
    val base = min((w - pad * 2) / docW, (h - pad * 2) / docH).coerceAtLeast(0.01f)
    val sc = base * zoom
    return Viewport(sc, (w - docW * sc) / 2 + panX, (h - docH * sc) / 2 + panY)
}

/** Jaga agar kanvas tidak bisa digeser sampai hilang dari area preview (selalu tersisa bagian yang terlihat). */
private fun clampPan(view: ViewState, w: Float, h: Float, docW: Int, docH: Int) {
    val base = min((w - 48f) / docW, (h - 48f) / docH).coerceAtLeast(0.01f)
    val sc = base * view.zoom
    val mx = ((docW * sc + w) / 2f - 64f).coerceAtLeast(0f)
    val my = ((docH * sc + h) / 2f - 64f).coerceAtLeast(0f)
    view.panX = view.panX.coerceIn(-mx, mx)
    view.panY = view.panY.coerceIn(-my, my)
}

internal class ViewState {
    var zoom by mutableStateOf(1f)
    var panX by mutableStateOf(0f)
    var panY by mutableStateOf(0f)
    fun fit() { zoom = 1f; panX = 0f; panY = 0f }
}

@Composable
internal fun EditorCanvas(vm: EditorViewModel, view: ViewState, modifier: Modifier) {
    val checkA = MaterialTheme.colorScheme.surfaceContainerHighest.toArgb()
    val checkB = MaterialTheme.colorScheme.surfaceContainer.toArgb()
    val frameColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val glow = MaterialTheme.colorScheme.primary
    val panel = RoundedCornerShape(20.dp)
    // area preview tetap: panel gelap berbingkai; kanvas selalu di tengah dan dipotong di dalam area ini
    Box(
        modifier.padding(horizontal = 10.dp, vertical = 2.dp).clip(panel).background(PreviewBg)
            .border(1.dp, Brush.linearGradient(listOf(glow.copy(alpha = 0.45f), glow.copy(alpha = 0.06f), glow.copy(alpha = 0.25f))), panel),
    ) {
        Canvas(
            Modifier.fillMaxSize().clipToBounds().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val vp = viewport(size.width.toFloat(), size.height.toFloat(), vm.state.docW, vm.state.docH, view.zoom, view.panX, view.panY)
                    if (vm.tool == Tool.PEN) {
                        val p0 = vp.toDoc(down.position)
                        vm.penStart(p0.x, p0.y)
                        do {
                            val ev = awaitPointerEvent()
                            ev.changes.forEach { if (it.positionChanged()) { val p = vp.toDoc(it.position); vm.penMove(p.x, p.y); it.consume() } }
                        } while (ev.changes.any { it.pressed })
                        vm.penEnd()
                    } else {
                        val p0 = vp.toDoc(down.position)
                        val sel0 = vm.state.selected
                        val hIdx = if (sel0 != null && !sel0.locked) LayerRenderer.handleIndexAt(sel0, p0.x, p0.y, vp.scale) else -1
                        if (sel0 != null && hIdx >= 0) {
                            // tarik handle: sudut = skala proporsional, sisi = stretch satu sumbu
                            do {
                                val ev = awaitPointerEvent()
                                ev.changes.firstOrNull()?.let { ch ->
                                    if (ch.positionChanged()) { val q = vp.toDoc(ch.position); vm.dragHandle(sel0, hIdx, q.x, q.y, vp.scale); ch.consume() }
                                }
                            } while (ev.changes.any { it.pressed })
                            vm.commitLive()
                            return@awaitEachGesture
                        }
                        vm.pickAt(p0.x, p0.y)
                        val layerMode = vm.state.selected?.let { !it.locked } == true
                        val center = Offset(size.width / 2f, size.height / 2f)
                        do {
                            val ev = awaitPointerEvent()
                            val zoom = ev.calculateZoom(); val rot = ev.calculateRotation(); val pan = ev.calculatePan()
                            if (zoom != 1f || rot != 0f || pan != Offset.Zero) {
                                if (layerMode) {
                                    vm.transformSelected(pan.x / vp.scale, pan.y / vp.scale, zoom, rot)
                                } else {
                                    val z = (view.zoom * zoom).coerceIn(0.2f, 16f); val k = z / view.zoom
                                    val c = ev.calculateCentroid(useCurrent = true) - center
                                    view.panX = c.x - (c.x - view.panX) * k + pan.x
                                    view.panY = c.y - (c.y - view.panY) * k + pan.y
                                    view.zoom = z
                                    clampPan(view, size.width.toFloat(), size.height.toFloat(), vm.state.docW, vm.state.docH)
                                }
                                ev.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (ev.changes.any { it.pressed })
                        vm.commitLive()
                    }
                }
            }
        ) {
            val s = vm.state
            @Suppress("UNUSED_VARIABLE") val tick = vm.renderTick   // berlangganan: kanvas digambar ulang saat raster latar selesai
            val vp = viewport(size.width, size.height, s.docW, s.docH, view.zoom, view.panX, view.panY)
            drawIntoCanvas { cv ->
                val c = cv.nativeCanvas
                c.save()
                c.translate(vp.ox, vp.oy)
                c.scale(vp.scale, vp.scale)
                c.clipRect(0f, 0f, s.docW.toFloat(), s.docH.toFloat())
                // papan catur transparansi
                val cell = 22f / vp.scale
                val pa = Paint().apply { color = checkA }; val pb = Paint().apply { color = checkB }
                c.drawRect(0f, 0f, s.docW.toFloat(), s.docH.toFloat(), pb)
                var yy = 0f; var row = 0
                while (yy < s.docH) { var xx = if (row % 2 == 0) 0f else cell; while (xx < s.docW) { c.drawRect(xx, yy, xx + cell, yy + cell, pa); xx += cell * 2 }; yy += cell; row++ }
                val sc = c.saveLayer(0f, 0f, s.docW.toFloat(), s.docH.toFloat(), null)
                c.drawColor(s.background)
                Compositor.drawAll(c, s.layers, RenderCtx(s.docW, s.docH, s.background, true, vp.scale))
                if (vm.draft.size >= 2) {
                    val path = Path().apply { moveTo(vm.draft[0].x, vm.draft[0].y); vm.draft.drop(1).forEach { lineTo(it.x, it.y) } }
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE; color = vm.penColor; strokeWidth = vm.penWidth
                        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                        alpha = (alpha * vm.penOpacity).toInt()
                        applyBrush(vm.penStyle)
                    }
                    c.drawPath(path, p)
                }
                c.restoreToCount(sc)
                s.selected?.let { sel ->
                    if (sel.type == LayerType.GROUP) s.descendantsOf(sel.id).forEach { LayerRenderer.drawSelection(c, it, vp.scale, handles = false) }
                    else LayerRenderer.drawSelection(c, sel, vp.scale)
                }
                c.restore()
            }
            // batas workspace = ukuran resolusi yang dipilih
            drawRect(
                color = frameColor.copy(alpha = 0.22f), topLeft = androidx.compose.ui.geometry.Offset(vp.ox - 3.dp.toPx(), vp.oy - 3.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(s.docW * vp.scale + 6.dp.toPx(), s.docH * vp.scale + 6.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 5.dp.toPx()),
            )
            drawRect(
                color = frameColor, topLeft = androidx.compose.ui.geometry.Offset(vp.ox, vp.oy),
                size = androidx.compose.ui.geometry.Size(s.docW * vp.scale, s.docH * vp.scale),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()),
            )
            if (vp.oy > 22.dp.toPx()) drawIntoCanvas { cv ->
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = labelColor; textSize = 11.dp.toPx() }
                cv.nativeCanvas.drawText("${s.docW} × ${s.docH} px", vp.ox, vp.oy - 6.dp.toPx(), tp)
            }
        }
    }
}

// ---------------------------------------------------------------- panel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PropsPanel(vm: EditorViewModel, l: Layer, onFonts: () -> Unit) {
    val done = vm::commitLive
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (l.type == LayerType.TEXT) {
            OutlinedTextField(l.text, { t -> vm.live { it.copy(text = t) } }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.text)) })
            LabeledSlider(stringResource(R.string.size), l.textSize, 20f..400f, { v -> vm.live { it.copy(textSize = v) } }, done)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(l.bold, { vm.live { it.copy(bold = !it.bold) }; done() }, { Text(stringResource(R.string.bold)) })
                FilterChip(l.italic, { vm.live { it.copy(italic = !it.italic) }; done() }, { Text(stringResource(R.string.italic)) })
            }
            TextExtras(vm, l)
            Text(stringResource(R.string.font), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(l.fontPath == null, { vm.applyFont(null) }, { Text(stringResource(R.string.font_default)) })
                vm.fonts.forEach { f -> FilterChip(l.fontPath == f.path, { vm.applyFont(f) }, { Text(f.name) }) }
                AssistChip(onClick = onFonts, label = { Text(stringResource(R.string.get_fonts)) })
            }
        }
        if (l.type != LayerType.IMAGE) {
            if (l.type != LayerType.LINE && l.type != LayerType.PATH)
                ColorRow(stringResource(R.string.fill), l.fill, { c -> vm.live { it.copy(fill = c) } }, done)
            ColorRow(stringResource(R.string.stroke), l.stroke, { c -> vm.live { it.copy(stroke = c) } }, done)
            LabeledSlider(stringResource(R.string.stroke_width), l.strokeWidth, 0f..60f, { v -> vm.live { it.copy(strokeWidth = v) } }, done)
        }
        if (l.type == LayerType.RECT) LabeledSlider(stringResource(R.string.corner), l.corner, 0f..200f, { v -> vm.live { it.copy(corner = v) } }, done)
        LabeledSlider(stringResource(R.string.opacity), l.opacity, 0f..1f, { v -> vm.live { it.copy(opacity = v) } }, done)
        LabeledSlider(stringResource(R.string.rotation), l.rotation, -180f..180f, { v -> vm.live { it.copy(rotation = v) } }, done)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.shadow), Modifier.weight(1f))
            Switch(l.shadow, { s -> vm.live { it.copy(shadow = s) }; done() })
        }
        StyleExtras(vm, l)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = vm::duplicateSelected, label = { Text(stringResource(R.string.duplicate)) })
            AssistChip(onClick = { vm.moveOrder(1) }, label = { Text(stringResource(R.string.bring_forward)) })
            AssistChip(onClick = { vm.moveOrder(-1) }, label = { Text(stringResource(R.string.send_backward)) })
            AssistChip(onClick = vm::deleteSelected, label = { Text(stringResource(R.string.delete)) })
        }
    }
}

