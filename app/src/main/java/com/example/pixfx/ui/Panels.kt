package com.example.pixfx.ui

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pixfx.EditorViewModel
import com.example.pixfx.R
import com.example.pixfx.engine.Effect
import com.example.pixfx.engine.Solid3DKind
import com.example.pixfx.model.Blend
import com.example.pixfx.model.Compositor
import com.example.pixfx.model.GroupType
import com.example.pixfx.model.Layer
import com.example.pixfx.model.LayerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

// ---------------------------------------------------------------- komponen dasar

@Composable
internal fun Hint(@StringRes r: Int) = Text(stringResource(r), color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
internal fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            val v = value.coerceIn(range.start, range.endInclusive)
            Text(if (range.endInclusive - range.start <= 6f) "%.2f".format(v) else "%.0f".format(v), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value.coerceIn(range.start, range.endInclusive), onChange, valueRange = range, onValueChangeFinished = onDone)
    }
}

private fun hexOf(c: Int) = "#%06X".format(c and 0xFFFFFF)

/** Roda warna HSV: putar = hue, jarak dari pusat = saturasi. Menampilkan seluruh spektrum warna. */
@Composable
internal fun ColorWheel(h: Float, s: Float, v: Float, onChange: (Float, Float) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Canvas(
        modifier.aspectRatio(1f).pointerInput(Unit) {
            fun update(o: Offset) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val d = o - c
                val r = min(size.width, size.height) / 2f
                var ang = Math.toDegrees(kotlin.math.atan2(d.y.toDouble(), d.x.toDouble())).toFloat()
                if (ang < 0f) ang += 360f
                onChange(ang, (kotlin.math.hypot(d.x, d.y) / r).coerceIn(0f, 1f))
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                update(down.position); down.consume()
                do {
                    val ev = awaitPointerEvent()
                    ev.changes.forEach { if (it.positionChanged()) { update(it.position); it.consume() } }
                } while (ev.changes.any { it.pressed })
                onDone()
            }
        },
    ) {
        val r = size.minDimension / 2f
        val c = center
        val spectrum = listOf(0f, 60f, 120f, 180f, 240f, 300f, 360f).map { Color.hsv(it % 360f, 1f, 1f) }
        drawCircle(brush = androidx.compose.ui.graphics.Brush.sweepGradient(spectrum, center = c), radius = r, center = c)
        drawCircle(brush = androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color.White, Color.Transparent), center = c, radius = r), radius = r, center = c)
        drawCircle(color = Color.Black.copy(alpha = 1f - v), radius = r, center = c)
        val a = Math.toRadians(h.toDouble())
        val pt = Offset(c.x + (kotlin.math.cos(a) * s * r).toFloat(), c.y + (kotlin.math.sin(a) * s * r).toFloat())
        drawCircle(color = Color.hsv(h, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)), radius = 9.dp.toPx(), center = pt)
        drawCircle(color = Color.White, radius = 11.dp.toPx(), center = pt, style = Stroke(width = 3.dp.toPx()))
        drawCircle(color = Color.Black.copy(alpha = 0.35f), radius = 12.5.dp.toPx(), center = pt, style = Stroke(width = 1.dp.toPx()))
    }
}

/** Baris warna: label + contoh warna + kode hex. Ketuk untuk membuka roda warna dan slider kecerahan. */
@Composable
internal fun ColorRow(label: String, color: Int, onPick: (Int) -> Unit, onDone: () -> Unit, allowTransparent: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    fun hsvOf(c: Int): FloatArray = FloatArray(3).also { android.graphics.Color.colorToHSV(c, it) }
    val init = remember { hsvOf(color) }
    var h by remember { mutableFloatStateOf(init[0]) }
    var sat by remember { mutableFloatStateOf(init[1]) }
    var v by remember { mutableFloatStateOf(init[2]) }
    // sinkron bila warna berubah dari luar (undo, ganti layer)
    LaunchedEffect(color) {
        val cur = android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)) and 0xFFFFFF
        if ((color ushr 24) != 0 && cur != (color and 0xFFFFFF)) { val n = hsvOf(color); h = n[0]; sat = n[1]; v = n[2] }
    }
    val transparent = (color ushr 24) == 0
    fun emit() = onPick(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)))

    Column {
        Row(Modifier.fillMaxWidth().springClick { open = !open }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text(if (transparent) stringResource(R.string.transparent) else hexOf(color), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(if (transparent) Color.LightGray else Color(color))
                    .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, Modifier.size(22.dp))
        }
        androidx.compose.animation.AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ColorWheel(h, sat, v, { nh, ns -> h = nh; sat = ns; emit() }, onDone, Modifier.size(200.dp))
                Text(stringResource(R.string.brightness), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(v, { v = it; emit() }, valueRange = 0f..1f, onValueChangeFinished = onDone)
                if (allowTransparent) AssistChip(onClick = { onPick(0); onDone() }, label = { Text(stringResource(R.string.transparent)) })
            }
        }
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
internal fun PxIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean = true, tint: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).springClick(enabled, onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = if (enabled) tint else tint.copy(alpha = 0.35f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CropDialog(bmp: Bitmap, onApply: (Float, Float, Float, Float) -> Unit, onDismiss: () -> Unit) {
    var l by remember { mutableFloatStateOf(0f) }
    var t by remember { mutableFloatStateOf(0f) }
    var r by remember { mutableFloatStateOf(0f) }
    var b by remember { mutableFloatStateOf(0f) }
    val img = remember(bmp) { bmp.asImageBitmap() }

    fun ratio(target: Float) {
        val ar = bmp.width.toFloat() / bmp.height
        if (target < ar) { l = (1 - target / ar) / 2; r = l; t = 0f; b = 0f }
        else { t = (1 - ar / target) / 2; b = t; l = 0f; r = 0f }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.crop)) },
        confirmButton = { TextButton(onClick = { onApply(l, t, r, b) }) { Text(stringResource(R.string.apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                    val sc = min(size.width / img.width, size.height / img.height)
                    val dw = img.width * sc; val dh = img.height * sc
                    val ox = (size.width - dw) / 2; val oy = (size.height - dh) / 2
                    drawImage(img, dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()))
                    val dim = Color(0x99000000)
                    drawRect(dim, Offset(ox, oy), Size(dw, dh * t))
                    drawRect(dim, Offset(ox, oy + dh * (1 - b)), Size(dw, dh * b))
                    drawRect(dim, Offset(ox, oy + dh * t), Size(dw * l, dh * (1 - t - b)))
                    drawRect(dim, Offset(ox + dw * (1 - r), oy + dh * t), Size(dw * r, dh * (1 - t - b)))
                    drawRect(Color.White, Offset(ox + dw * l, oy + dh * t), Size(dw * (1 - l - r), dh * (1 - t - b)), style = Stroke(3f))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { ratio(1f) }, label = { Text("1:1") })
                    AssistChip(onClick = { ratio(16f / 9f) }, label = { Text("16:9") })
                    AssistChip(onClick = { ratio(4f / 5f) }, label = { Text("4:5") })
                    AssistChip(onClick = { l = 0f; t = 0f; r = 0f; b = 0f }, label = { Text(stringResource(R.string.reset)) })
                }
                LabeledSlider(stringResource(R.string.crop_left), l, 0f..0.9f, { l = it.coerceAtMost(0.95f - r) }, {})
                LabeledSlider(stringResource(R.string.crop_top), t, 0f..0.9f, { t = it.coerceAtMost(0.95f - b) }, {})
                LabeledSlider(stringResource(R.string.crop_right), r, 0f..0.9f, { r = it.coerceAtMost(0.95f - l) }, {})
                LabeledSlider(stringResource(R.string.crop_bottom), b, 0f..0.9f, { b = it.coerceAtMost(0.95f - t) }, {})
            }
        },
    )
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhotoPanel(vm: EditorViewModel, l: Layer) {
    val f = l.filter
    val done = vm::commitLive
    var showCrop by remember { mutableStateOf(false) }
    l.bitmap?.let { bmp ->
        if (showCrop) CropDialog(bmp, { a, b, c, d -> vm.cropSelected(a, b, c, d); showCrop = false }, { showCrop = false })
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LabeledSlider(stringResource(R.string.brightness), f.brightness, -1f..1f, { v -> vm.setFilter { it.copy(brightness = v) } }, done)
        LabeledSlider(stringResource(R.string.contrast), f.contrast, 0f..2f, { v -> vm.setFilter { it.copy(contrast = v) } }, done)
        LabeledSlider(stringResource(R.string.saturation), f.saturation, 0f..2f, { v -> vm.setFilter { it.copy(saturation = v) } }, done)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(f.grayscale, { vm.setFilter { it.copy(grayscale = !it.grayscale) }; done() }, { Text(stringResource(R.string.grayscale)) })
            FilterChip(f.sepia, { vm.setFilter { it.copy(sepia = !it.sepia) }; done() }, { Text(stringResource(R.string.sepia)) })
            AssistChip(onClick = { vm.transformBitmap(rotate90 = true, flipH = false) }, label = { Text(stringResource(R.string.rotate_90)) })
            AssistChip(onClick = { vm.transformBitmap(rotate90 = false, flipH = true) }, label = { Text(stringResource(R.string.flip)) })
            AssistChip(onClick = { showCrop = true }, label = { Text(stringResource(R.string.crop)) })
            AssistChip(onClick = vm::resetFilter, label = { Text(stringResource(R.string.reset)) })
        }
    }
}


// ---------------------------------------------------------------- layer

@Composable
private fun LayerThumb(l: Layer) {
    val key = l.copy(x = 0f, y = 0f, rotation = 0f, scale = 1f, opacity = 1f, effects = emptyList(), visible = true, locked = false, name = "", parentId = null)
    val bmp by produceState<ImageBitmap?>(null, key) {
        value = withContext(Dispatchers.Default) { runCatching { Compositor.layerThumb(l, 96).asImageBitmap() }.getOrNull() }
    }
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (l.type == LayerType.GROUP) Icon(Icons.Outlined.Folder, null, Modifier.size(24.dp))
        else bmp?.let { Image(it, null, Modifier.fillMaxSize().padding(3.dp)) }
    }
}

/** Aksi untuk layer terpilih: duplikat, salin/tempel, ganti nama, urutan, hapus, grup & mask. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LayerActions(vm: EditorViewModel, sel: Layer) {
    val s = vm.state
    var renaming by remember { mutableStateOf<Layer?>(null) }
    var menu by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip(onClick = vm::duplicateSelected, label = { Text(stringResource(R.string.duplicate)) })
            AssistChip(onClick = vm::copySelected, label = { Text(stringResource(R.string.copy_layer)) })
            AssistChip(onClick = vm::pasteLayer, enabled = vm.hasClipboard, label = { Text(stringResource(R.string.paste_layer)) })
            AssistChip(onClick = { renaming = sel }, label = { Text(stringResource(R.string.rename)) })
            AssistChip(onClick = { vm.toggleLock(sel.id) }, label = { Text(stringResource(if (sel.locked) R.string.unlock_layer else R.string.lock_layer)) })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (sel.type == LayerType.GROUP) {
                GroupType.values().forEach { t -> FilterChip(sel.groupType == t, { vm.setGroupType(sel.id, t) }, { Text(stringResource(groupLabel(t))) }) }
                AssistChip(onClick = vm::ungroupSelected, label = { Text(stringResource(R.string.ungroup)) })
            } else {
                GroupType.values().forEach { t -> AssistChip(onClick = { vm.groupSelected(t) }, label = { Text(stringResource(groupLabel(t))) }) }
            }
            if (sel.parentId != null) AssistChip(onClick = { vm.setParent(sel.id, null) }, label = { Text(stringResource(R.string.move_out)) })
            val targets = s.layers.filter { it.type == LayerType.GROUP && it.id != sel.id && it.id != sel.parentId && s.descendantsOf(sel.id).none { d -> d.id == it.id } }
            if (targets.isNotEmpty()) Box {
                AssistChip(onClick = { menu = true }, label = { Text(stringResource(R.string.move_into)) })
                DropdownMenu(menu, { menu = false }) {
                    targets.forEach { g -> DropdownMenuItem(text = { Text(g.name) }, onClick = { menu = false; vm.setParent(sel.id, g.id) }) }
                }
            }
        }
        Text(stringResource(R.string.mask_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    renaming?.let { l ->
        var name by remember(l.id) { mutableStateOf(l.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(stringResource(R.string.rename)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.renameLayer(l.id, name); renaming = null }) { Text(stringResource(R.string.apply)) } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Daftar seluruh layer (dibuka dari ikon di bar atas). */
@Composable
internal fun LayersPanel(vm: EditorViewModel) {
    val s = vm.state
    fun flat(parent: Long?, depth: Int): List<Pair<Layer, Int>> =
        s.layers.filter { it.parentId == parent }.asReversed().flatMap { listOf(it to depth) + if (it.type == LayerType.GROUP) flat(it.id, depth + 1) else emptyList() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.layers.isEmpty()) { Hint(R.string.no_layers); return@Column }
        flat(null, 0).forEach { (l, depth) ->
            val shape = RoundedCornerShape(14.dp)
            Row(
                Modifier.fillMaxWidth().padding(start = (depth * 18).dp).selectGlow(l.id == s.selectedId, shape)
                    .background(MaterialTheme.colorScheme.surfaceContainer, shape).springClick { vm.select(l.id) }.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LayerThumb(l)
                Spacer(Modifier.width(10.dp))
                Text(if (l.type == LayerType.TEXT) l.text.take(24) else l.name, Modifier.weight(1f), maxLines = 1, fontWeight = if (l.id == s.selectedId) FontWeight.Bold else FontWeight.Normal)
                PxIconButton(if (l.locked) Icons.Default.Lock else Icons.Default.LockOpen, stringResource(R.string.lock_layer)) { vm.toggleLock(l.id) }
                PxIconButton(if (l.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, stringResource(R.string.visible)) { vm.toggleVisible(l.id) }
            }
        }
    }
}

private fun groupLabel(t: GroupType) = when (t) { GroupType.NORMAL -> R.string.group; GroupType.MASK_ON -> R.string.mask_on; GroupType.MASK_OFF -> R.string.mask_off }

// ---------------------------------------------------------------- style tambahan (blend, shadow, border, teks)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StyleExtras(vm: EditorViewModel, l: Layer) {
    val done = vm::commitLive
    var blendMenu by remember { mutableStateOf(false) }
    Section(stringResource(R.string.blend_mode)) {
        Box {
            AssistChip(onClick = { blendMenu = true }, label = { Text(l.blend.title) })
            DropdownMenu(blendMenu, { blendMenu = false }) {
                Blend.values().forEach { b -> DropdownMenuItem(text = { Text(b.title) }, onClick = { blendMenu = false; vm.live { it.copy(blend = b) }; done() }) }
            }
        }
    }
    if (l.type != LayerType.GROUP) {
        Section(stringResource(R.string.border)) {
            LabeledSlider(stringResource(R.string.stroke_width), l.borderWidth, 0f..80f, { v -> vm.live { it.copy(borderWidth = v) } }, done)
            if (l.borderWidth > 0f) {
                ColorRow(stringResource(R.string.stroke), l.borderColor, { c -> vm.live { it.copy(borderColor = c) } }, done)
                LabeledSlider(stringResource(R.string.opacity), l.borderOpacity, 0f..1f, { v -> vm.live { it.copy(borderOpacity = v) } }, done)
                LabeledSlider(stringResource(R.string.blur), l.borderBlur, 0f..40f, { v -> vm.live { it.copy(borderBlur = v) } }, done)
                FilterChip(l.borderInside, { vm.live { it.copy(borderInside = !it.borderInside) }; done() }, { Text(stringResource(R.string.inside)) })
            }
        }
        if (l.shadow) Section(stringResource(R.string.shadow)) {
            ColorRow(stringResource(R.string.fill), l.shadowColor or 0xFF000000.toInt(), { c -> vm.live { it.copy(shadowColor = (it.shadowColor and 0xFF000000.toInt()) or (c and 0xFFFFFF)) } }, done)
            LabeledSlider(stringResource(R.string.opacity), (l.shadowColor ushr 24) / 255f, 0f..1f, { v -> vm.live { it.copy(shadowColor = ((v * 255).toInt() shl 24) or (it.shadowColor and 0xFFFFFF)) } }, done)
            LabeledSlider(stringResource(R.string.blur), l.shadowBlur, 0f..80f, { v -> vm.live { it.copy(shadowBlur = v) } }, done)
            LabeledSlider(stringResource(R.string.distance), l.shadowDistance, 0f..150f, { v -> vm.live { it.copy(shadowDistance = v) } }, done)
            LabeledSlider(stringResource(R.string.angle), l.shadowAngle, 0f..360f, { v -> vm.live { it.copy(shadowAngle = v) } }, done)
            LabeledSlider(stringResource(R.string.spread), l.shadowSpread, -30f..60f, { v -> vm.live { it.copy(shadowSpread = v) } }, done)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TextExtras(vm: EditorViewModel, l: Layer) {
    val done = vm::commitLive
    if (l.fontName != null && l.fontPath == null) Text(stringResource(R.string.font_missing, l.fontName), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(R.string.align_left, R.string.align_center, R.string.align_right).forEachIndexed { i, r ->
            FilterChip(l.textAlign == i, { vm.live { it.copy(textAlign = i) }; done() }, { Text(stringResource(r)) })
        }
        listOf(R.string.caps_none, R.string.caps_upper, R.string.caps_lower, R.string.caps_title).forEachIndexed { i, r ->
            FilterChip(l.textCaps == i, { vm.live { it.copy(textCaps = i) }; done() }, { Text(stringResource(r)) })
        }
    }
    LabeledSlider(stringResource(R.string.letter_spacing), l.letterSpacing, -0.1f..1f, { v -> vm.live { it.copy(letterSpacing = v) } }, done)
    LabeledSlider(stringResource(R.string.line_spacing), l.lineSpacing, 0.6f..2.5f, { v -> vm.live { it.copy(lineSpacing = v) } }, done)
    FilterChip((l.textBgColor ushr 24) > 0, { vm.live { it.copy(textBgColor = if ((it.textBgColor ushr 24) > 0) 0 else 0xFF000000.toInt()) }; done() }, { Text(stringResource(R.string.text_background)) })
    if ((l.textBgColor ushr 24) > 0) {
        ColorRow(stringResource(R.string.fill), l.textBgColor, { c -> vm.live { it.copy(textBgColor = c) } }, done)
        LabeledSlider(stringResource(R.string.padding), l.textBgPadding, 0f..80f, { v -> vm.live { it.copy(textBgPadding = v) } }, done)
    }
}

// ---------------------------------------------------------------- 3D

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SolidPanel(vm: EditorViewModel, l: Layer?) {
    val done = vm::commitLive
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.solid_add), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Solid3DKind.values().forEach { k -> AssistChip(onClick = { vm.addSolid(k) }, label = { Text(k.title) }) }
        }
        val sp = l?.solid
        if (l != null && sp != null) {
            Section(stringResource(R.string.solid_edit)) {
                LabeledSlider("X", sp.rotX, -180f..180f, { v -> vm.updateSolid { it.copy(rotX = v) } }, done)
                LabeledSlider("Y", sp.rotY, -180f..180f, { v -> vm.updateSolid { it.copy(rotY = v) } }, done)
                LabeledSlider("Z", sp.rotZ, -180f..180f, { v -> vm.updateSolid { it.copy(rotZ = v) } }, done)
                ColorRow(stringResource(R.string.fill), sp.color, { c -> vm.updateSolid { it.copy(color = c) } }, done)
                LabeledSlider(stringResource(R.string.shine), sp.shine, 0f..1f, { v -> vm.updateSolid { it.copy(shine = v) } }, done)
                LabeledSlider(stringResource(R.string.metal), sp.metal, 0f..1f, { v -> vm.updateSolid { it.copy(metal = v) } }, done)
                LabeledSlider(stringResource(R.string.light_angle), sp.lightAngle, -180f..180f, { v -> vm.updateSolid { it.copy(lightAngle = v) } }, done)
                LabeledSlider(stringResource(R.string.light_height), sp.lightElev, 0f..90f, { v -> vm.updateSolid { it.copy(lightElev = v) } }, done)
                LabeledSlider(stringResource(R.string.shadow), sp.shadow, 0f..1f, { v -> vm.updateSolid { it.copy(shadow = v) } }, done)
                LabeledSlider(stringResource(R.string.ambient), sp.ambient, 0f..0.8f, { v -> vm.updateSolid { it.copy(ambient = v) } }, done)
            }
        }
    }
}

// ---------------------------------------------------------------- efek

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EffectsPanel(vm: EditorViewModel, l: Layer) {
    var showAdd by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { showAdd = true }, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.effects_add)) }
        if (l.effects.isEmpty()) Hint(R.string.effects_empty)
        l.effects.forEachIndexed { i, e -> EffectCard(vm, e, i, l.effects.size) }
    }
    if (showAdd) AddEffectSheet(vm) { showAdd = false }
}

@Composable
internal fun EffectCard(vm: EditorViewModel, e: Effect, index: Int, count: Int) {
    var open by remember(e.id) { mutableStateOf(false) }
    val done = vm::commitLive
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(e.enabled, { vm.toggleEffect(e.id) })
                Spacer(Modifier.width(8.dp))
                Text(e.kind.title, Modifier.weight(1f).springClick { open = !open }, fontWeight = FontWeight.SemiBold, maxLines = 1)
                PxIconButton(Icons.Default.ArrowUpward, "up", index > 0) { vm.moveEffect(e.id, -1) }
                PxIconButton(Icons.Default.ArrowDownward, "down", index < count - 1) { vm.moveEffect(e.id, 1) }
                PxIconButton(Icons.Default.Close, stringResource(R.string.delete)) { vm.removeEffect(e.id) }
                PxIconButton(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, "expand") { open = !open }
            }
            if (open) {
                if (e.kind == com.example.pixfx.engine.EffectKind.COPY_BACKGROUND) Text(stringResource(R.string.copybg_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                e.kind.ps.forEach { p ->
                    LabeledSlider(p.label, e.f(p.key), p.min..p.max, { v -> vm.updateEffect(e.id) { it.with(p.key, v) } }, done)
                }
                e.kind.cs.forEach { c -> ColorRow(c.label, e.col(c.key), { v -> vm.updateEffect(e.id) { it.withColor(c.key, v) } }, done) }
            }
        }
    }
}

private val thumbCache = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

/** Pratinjau kecil sebuah efek/preset (dibuat di thread latar, di-cache agar buka-tutup sheet cepat). */
@Composable
private fun rememberEffectThumb(key: String, build: () -> List<Effect>): ImageBitmap? {
    val t by produceState<ImageBitmap?>(thumbCache[key], key) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                runCatching {
                    val n = 112
                    val img = com.example.pixfx.engine.Preview.render(build(), n)
                    Bitmap.createBitmap(img.px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
                }.getOrNull()
            }?.also { thumbCache[key] = it }
        }
    }
    return t
}

@Composable
private fun EffectTile(label: String, thumb: ImageBitmap?, index: Int, onClick: () -> Unit) {
    Column(Modifier.width(96.dp).staggerIn(index.coerceAtMost(10)).springClick(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            thumb?.let { Image(it, null, Modifier.fillMaxSize()) }
        }
        Text(label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Efek tunggal untuk pratinjau. Copy Background polos tidak terlihat sendirian, jadi diperagakan bersama blur. */
private fun previewEffects(kind: com.example.pixfx.engine.EffectKind): List<Effect> =
    if (kind == com.example.pixfx.engine.EffectKind.COPY_BACKGROUND)
        listOf(Effect(1, kind), Effect(2, com.example.pixfx.engine.EffectKind.GAUSSIAN_BLUR, true, mapOf("radius" to 14f)))
    else listOf(Effect(1, kind))

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun AddEffectSheet(vm: EditorViewModel, onDismiss: () -> Unit) {
    val sheet = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cats = com.example.pixfx.engine.Cat.values().toList()
    var tab by remember { mutableStateOf(-1) }   // -1 = preset Effect+
    var query by remember { mutableStateOf("") }
    val kinds = com.example.pixfx.engine.EffectKind.values()
    val presets = com.example.pixfx.engine.Presets.all
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.effects_add), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.search_effects)) }, shape = RoundedCornerShape(16.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(tab == -1 && query.isBlank(), { tab = -1; query = "" }, { Text(stringResource(R.string.effects_presets)) })
                cats.forEachIndexed { i, c -> FilterChip(tab == i && query.isBlank(), { tab = i; query = "" }, { Text(c.title) }) }
            }
            val showPresets = query.isBlank() && tab == -1
            val kindList = when {
                query.isNotBlank() -> kinds.filter { it.title.contains(query, true) }
                tab >= 0 -> kinds.filter { it.cat == cats[tab] }
                else -> emptyList()
            }
            val presetList = when {
                query.isNotBlank() -> presets.filter { it.name.contains(query, true) }
                showPresets -> presets
                else -> emptyList()
            }
            if (presetList.isEmpty() && kindList.isEmpty()) Hint(R.string.no_results)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                var i = 0
                presetList.forEach { pr ->
                    var counter = 1L
                    val thumb = rememberEffectThumb("preset:" + pr.name) { pr.build { counter++ } }
                    EffectTile(pr.name, thumb, i++) { vm.addPreset(pr); onDismiss() }
                }
                kindList.forEach { k ->
                    val thumb = rememberEffectThumb("kind:" + k.name) { previewEffects(k) }
                    EffectTile(k.title, thumb, i++) { vm.addEffect(k); onDismiss() }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- panel gaya desain baru

@Composable
internal fun SettingCard(title: String?, icon: androidx.compose.ui.graphics.vector.ImageVector?, collapsible: Boolean = false, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(true) }
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (title != null) Row(
                Modifier.fillMaxWidth().then(if (collapsible) Modifier.springClick { open = !open } else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) { Icon(icon, null, Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (collapsible) Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            if (open || !collapsible) content()
        }
    }
}

@Composable
internal fun StepSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, display: String, step: Float,
    onChange: (Float) -> Unit, onDone: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null, showPlus: Boolean = false,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.width(8.dp)) }
        Text(label, Modifier.width(76.dp), style = MaterialTheme.typography.bodySmall, maxLines = 1)
        Slider(value.coerceIn(range.start, range.endInclusive), onChange, Modifier.weight(1f), valueRange = range, onValueChangeFinished = onDone)
        Box(Modifier.width(62.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
            Text(display, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        if (showPlus) PxIconButton(Icons.Default.Add, "+") { onChange((value + step).coerceAtMost(range.endInclusive)); onDone() }
    }
}

private fun signed(v: Float) = (if (v > 0.5f) "+" else "") + v.toInt()

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransformPanel(vm: EditorViewModel, l: Layer?) {
    if (l == null) { Hint(R.string.select_layer); return }
    val done = vm::commitLive
    val doc = vm.state
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingCard(stringResource(R.string.transform), Icons.Default.OpenWith) {
            StepSlider(stringResource(R.string.scale), l.scale * 100f, 5f..600f, "${(l.scale * 100).toInt()}%", 5f, { v -> vm.live { it.copy(scale = v / 100f) } }, done, showPlus = true)
            StepSlider(stringResource(R.string.rotation), l.rotation, -180f..180f, "${l.rotation.toInt()}°", 1f, { v -> vm.live { it.copy(rotation = v) } }, done, showPlus = true)
            StepSlider(stringResource(R.string.stretch_w), l.sx * 100f, 5f..500f, "${(l.sx * 100).toInt()}%", 5f, { v -> vm.setStretchLive(sx = v / 100f) }, done, showPlus = true)
            StepSlider(stringResource(R.string.stretch_h), l.sy * 100f, 5f..500f, "${(l.sy * 100).toInt()}%", 5f, { v -> vm.setStretchLive(sy = v / 100f) }, done, showPlus = true)
            StepSlider(stringResource(R.string.position_x), l.x - doc.docW / 2f, -doc.docW / 2f..doc.docW / 2f, "${(l.x - doc.docW / 2f).toInt()} px", 1f,
                { v -> vm.live { it.copy(x = v + doc.docW / 2f) } }, done)
            StepSlider(stringResource(R.string.position_y), l.y - doc.docH / 2f, -doc.docH / 2f..doc.docH / 2f, "${(l.y - doc.docH / 2f).toInt()} px", 1f,
                { v -> vm.live { it.copy(y = v + doc.docH / 2f) } }, done)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.material3.OutlinedButton(onClick = { vm.setFlip(!l.flipH, null) }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Default.SwapHoriz, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.flip_h), maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
            androidx.compose.material3.OutlinedButton(onClick = { vm.setFlip(null, !l.flipV) }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Default.SwapVert, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.flip_v), maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
        }
        androidx.compose.material3.FilledTonalButton(onClick = vm::resetTransform, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Default.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.reset_transform))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdjustPanel(vm: EditorViewModel, l: Layer?, onCrop: () -> Unit) {
    if (l == null || l.type != LayerType.IMAGE) { Hint(R.string.select_image_layer); return }
    val f = l.filter
    val done = vm::commitLive
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingCard(stringResource(R.string.adjust_photo), Icons.Default.Tune, collapsible = true) {
            StepSlider(stringResource(R.string.brightness), f.brightness * 100f, -100f..100f, signed(f.brightness * 100f), 1f, { v -> vm.setFilter { it.copy(brightness = v / 100f) } }, done, Icons.Default.WbSunny)
            StepSlider(stringResource(R.string.contrast), (f.contrast - 1f) * 100f, -100f..100f, signed((f.contrast - 1f) * 100f), 1f, { v -> vm.setFilter { it.copy(contrast = 1f + v / 100f) } }, done, Icons.Default.Contrast)
            StepSlider(stringResource(R.string.saturation), (f.saturation - 1f) * 100f, -100f..100f, signed((f.saturation - 1f) * 100f), 1f, { v -> vm.setFilter { it.copy(saturation = 1f + v / 100f) } }, done, Icons.Default.WaterDrop)
            androidx.compose.material3.FilledTonalButton(onClick = vm::resetFilter, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Default.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.reset_all))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(f.grayscale, { vm.setFilter { it.copy(grayscale = !it.grayscale) }; done() }, { Text(stringResource(R.string.grayscale)) })
            FilterChip(f.sepia, { vm.setFilter { it.copy(sepia = !it.sepia) }; done() }, { Text(stringResource(R.string.sepia)) })
            AssistChip(onClick = { vm.transformBitmap(rotate90 = true, flipH = false) }, label = { Text(stringResource(R.string.rotate_90)) })
            AssistChip(onClick = onCrop, label = { Text(stringResource(R.string.crop)) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RemoveBgPanel(vm: EditorViewModel, l: Layer?) {
    if (l == null || l.type == LayerType.GROUP) { Hint(R.string.effects_select); return }
    val kinds = setOf(com.example.pixfx.engine.EffectKind.CHROMA_KEY, com.example.pixfx.engine.EffectKind.LUMA_KEY,
        com.example.pixfx.engine.EffectKind.SOFT_BORDER, com.example.pixfx.engine.EffectKind.MATTE_CHOKER)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.removebg_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = { vm.addEffect(com.example.pixfx.engine.EffectKind.CHROMA_KEY) }, label = { Text(stringResource(R.string.removebg_chroma)) })
            AssistChip(onClick = { vm.addEffect(com.example.pixfx.engine.EffectKind.LUMA_KEY) }, label = { Text(stringResource(R.string.removebg_luma)) })
            AssistChip(onClick = { vm.addEffect(com.example.pixfx.engine.EffectKind.MATTE_CHOKER) }, label = { Text(stringResource(R.string.removebg_choke)) })
            AssistChip(onClick = { vm.addEffect(com.example.pixfx.engine.EffectKind.SOFT_BORDER) }, label = { Text(stringResource(R.string.removebg_soft)) })
        }
        l.effects.forEachIndexed { i, e -> if (e.kind in kinds) EffectCard(vm, e, i, l.effects.size) }
        Text(stringResource(R.string.removebg_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
