package com.example.pixfx.ui
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.clip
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
import kotlin.math.min

private class Viewport(val scale: Float, val ox: Float, val oy: Float) {
    fun toDoc(o: Offset) = Offset((o.x - ox) / scale, (o.y - oy) / scale)
}

private fun viewport(w: Float, h: Float, docW: Int, docH: Int): Viewport {
    val pad = 24f
    val s = min((w - pad * 2) / docW, (h - pad * 2) / docH).coerceAtLeast(0.01f)
    return Viewport(s, (w - docW * s) / 2, (h - docH * s) / 2)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: EditorViewModel, onBack: () -> Unit, onOpenFonts: () -> Unit, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::addImage) }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { it?.let(vm::saveProject) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var exportMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(vm.messageRes) {
        vm.messageRes?.let { snack.showSnackbar(ctx.getString(it)); vm.messageRes = null }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = { Text(vm.currentName.ifBlank { stringResource(R.string.app_name) }, maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = vm::undo, enabled = vm.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo)) }
                    IconButton(onClick = vm::redo, enabled = vm.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.redo)) }
                    Box {
                        IconButton(onClick = { exportMenu = true }) { Icon(Icons.Default.Share, stringResource(R.string.export)) }
                        DropdownMenu(exportMenu, { exportMenu = false }) {
                            listOf(ExportFormat.PNG to R.string.export_png, ExportFormat.JPG to R.string.export_jpg, ExportFormat.SVG to R.string.export_svg)
                                .forEach { (fmt, label) ->
                                    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { exportMenu = false; vm.export(fmt) })
                                }
                        }
                    }
                    Box {
                        IconButton(onClick = { moreMenu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(moreMenu, { moreMenu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.save_project)) }, onClick = { moreMenu = false; saveLauncher.launch("project.vpx") })
                            DropdownMenuItem(text = { Text(stringResource(R.string.settings)) }, onClick = { moreMenu = false; onOpenSettings() })
                        }
                    }
                },
            )
        },
    ) { pad ->
        val pickImage = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        if (landscape) {
            Row(Modifier.padding(pad).fillMaxSize()) {
                EditorCanvas(vm, Modifier.weight(1f).fillMaxHeight())
                ToolPanel(vm, tab, { tab = it }, Modifier.width(360.dp).fillMaxHeight(), onOpenFonts, pickImage)
            }
        } else {
            Column(Modifier.padding(pad).fillMaxSize()) {
                EditorCanvas(vm, Modifier.weight(1f).fillMaxWidth())
                ToolPanel(vm, tab, { tab = it }, Modifier.fillMaxWidth().height(280.dp), onOpenFonts, pickImage)
            }
        }
    }
}

@Composable
private fun ToolPanel(vm: EditorViewModel, tab: Int, onTab: (Int) -> Unit, modifier: Modifier, onOpenFonts: () -> Unit, pickImage: () -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp, containerColor = Color.Transparent) {
            listOf(R.string.tab_add, R.string.tab_stickers, R.string.tab_props, R.string.tab_image, R.string.tab_layers).forEachIndexed { i, r ->
                Tab(selected = tab == i, onClick = { onTab(i) }, text = { Text(stringResource(r)) })
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
            val sel = vm.state.selected
            when (tab) {
                0 -> AddPanel(vm, pickImage)
                1 -> StickersPanel(vm)
                2 -> if (sel == null) Hint(R.string.select_layer) else PropsPanel(vm, sel, onOpenFonts)
                3 -> if (sel?.type != LayerType.IMAGE) Hint(R.string.select_image_layer) else PhotoPanel(vm, sel)
                4 -> LayersPanel(vm)
            }
        }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StickersPanel(vm: EditorViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.stickers_vector), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stickers.vectors.forEach { v ->
                AssistChip(onClick = { vm.addVectorSticker(v) }, label = { Text(v.label, fontSize = 22.sp) })
            }
        }
        Text(stringResource(R.string.stickers_emoji), style = MaterialTheme.typography.labelLarge)
        FlowRow {
            Stickers.emojis.forEach { e ->
                Text(e, fontSize = 32.sp, modifier = Modifier.bounceClick { vm.addEmoji(e) }.padding(6.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CropDialog(bmp: Bitmap, onApply: (Float, Float, Float, Float) -> Unit, onDismiss: () -> Unit) {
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
                LabeledSlider(R.string.crop_left, l, 0f..0.9f, { l = it.coerceAtMost(0.95f - r) }, {})
                LabeledSlider(R.string.crop_top, t, 0f..0.9f, { t = it.coerceAtMost(0.95f - b) }, {})
                LabeledSlider(R.string.crop_right, r, 0f..0.9f, { r = it.coerceAtMost(0.95f - l) }, {})
                LabeledSlider(R.string.crop_bottom, b, 0f..0.9f, { b = it.coerceAtMost(0.95f - t) }, {})
            }
        },
    )
}

@Composable
private fun EditorCanvas(vm: EditorViewModel, modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val vp = viewport(size.width.toFloat(), size.height.toFloat(), vm.state.docW, vm.state.docH)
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
                        vm.pickAt(p0.x, p0.y)
                        do {
                            val ev = awaitPointerEvent()
                            val zoom = ev.calculateZoom(); val rot = ev.calculateRotation(); val pan = ev.calculatePan()
                            if (zoom != 1f || rot != 0f || pan != Offset.Zero) {
                                vm.transformSelected(pan.x / vp.scale, pan.y / vp.scale, zoom, rot)
                                ev.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (ev.changes.any { it.pressed })
                        vm.commitLive()
                    }
                }
            }
        ) {
            val s = vm.state
            val vp = viewport(size.width, size.height, s.docW, s.docH)
            drawIntoCanvas { cv ->
                val c = cv.nativeCanvas
                c.save()
                c.translate(vp.ox, vp.oy)
                c.scale(vp.scale, vp.scale)
                c.clipRect(0f, 0f, s.docW.toFloat(), s.docH.toFloat())
                c.drawColor(0xFFCCCCCC.toInt())
                c.drawColor(s.background)
                LayerRenderer.drawAll(c, s.layers)
                if (vm.draft.size >= 2) {
                    val path = Path().apply { moveTo(vm.draft[0].x, vm.draft[0].y); vm.draft.drop(1).forEach { lineTo(it.x, it.y) } }
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE; color = vm.penColor; strokeWidth = vm.penWidth
                        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                    }
                    c.drawPath(path, p)
                }
                s.selected?.let { LayerRenderer.drawSelection(c, it, vp.scale) }
                c.restore()
            }
        }
    }
}

// ---------------------------------------------------------------- panel

@Composable
private fun Hint(@StringRes r: Int) = Text(stringResource(r), color = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPanel(vm: EditorViewModel, pickImage: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = vm::addText, label = { Text(stringResource(R.string.text)) })
            AssistChip(onClick = { vm.addShape(LayerType.RECT) }, label = { Text(stringResource(R.string.rectangle)) })
            AssistChip(onClick = { vm.addShape(LayerType.ELLIPSE) }, label = { Text(stringResource(R.string.ellipse)) })
            AssistChip(onClick = { vm.addShape(LayerType.STAR) }, label = { Text(stringResource(R.string.star)) })
            AssistChip(onClick = { vm.addShape(LayerType.LINE) }, label = { Text(stringResource(R.string.line)) })
            AssistChip(onClick = pickImage, label = { Text(stringResource(R.string.add_image)) })
            FilterChip(selected = vm.tool == Tool.PEN, onClick = { vm.tool = if (vm.tool == Tool.PEN) Tool.SELECT else Tool.PEN },
                label = { Text(stringResource(R.string.pen)) })
        }
        if (vm.tool == Tool.PEN) {
            ColorRow(R.string.stroke, vm.penColor, { vm.penColor = it }, {})
            LabeledSlider(R.string.stroke_width, vm.penWidth, 1f..80f, { vm.penWidth = it }, {})
        }
        Text(stringResource(R.string.canvas_size), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("1:1" to (1080 to 1080), "9:16" to (1080 to 1920), "16:9" to (1920 to 1080), "4:5" to (1080 to 1350)).forEach { (label, wh) ->
                FilterChip(selected = vm.state.docW == wh.first && vm.state.docH == wh.second,
                    onClick = { vm.setCanvas(wh.first, wh.second) }, label = { Text(label) })
            }
        }
        ColorRow(R.string.background, vm.state.background, { vm.setBackground(it) }, {}, allowTransparent = true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PropsPanel(vm: EditorViewModel, l: Layer, onFonts: () -> Unit) {
    val done = vm::commitLive
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (l.type == LayerType.TEXT) {
            OutlinedTextField(l.text, { t -> vm.live { it.copy(text = t) } }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.text)) })
            LabeledSlider(R.string.size, l.textSize, 20f..400f, { v -> vm.live { it.copy(textSize = v) } }, done)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(l.bold, { vm.live { it.copy(bold = !it.bold) }; done() }, { Text(stringResource(R.string.bold)) })
                FilterChip(l.italic, { vm.live { it.copy(italic = !it.italic) }; done() }, { Text(stringResource(R.string.italic)) })
            }
            Text(stringResource(R.string.font), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(l.fontPath == null, { vm.applyFont(null) }, { Text(stringResource(R.string.font_default)) })
                vm.fonts.forEach { f -> FilterChip(l.fontPath == f.path, { vm.applyFont(f) }, { Text(f.name) }) }
                AssistChip(onClick = onFonts, label = { Text(stringResource(R.string.get_fonts)) })
            }
        }
        if (l.type != LayerType.IMAGE) {
            if (l.type != LayerType.LINE && l.type != LayerType.PATH)
                ColorRow(R.string.fill, l.fill, { c -> vm.live { it.copy(fill = c) } }, done)
            ColorRow(R.string.stroke, l.stroke, { c -> vm.live { it.copy(stroke = c) } }, done)
            LabeledSlider(R.string.stroke_width, l.strokeWidth, 0f..60f, { v -> vm.live { it.copy(strokeWidth = v) } }, done)
        }
        if (l.type == LayerType.RECT) LabeledSlider(R.string.corner, l.corner, 0f..200f, { v -> vm.live { it.copy(corner = v) } }, done)
        LabeledSlider(R.string.opacity, l.opacity, 0f..1f, { v -> vm.live { it.copy(opacity = v) } }, done)
        LabeledSlider(R.string.rotation, l.rotation, -180f..180f, { v -> vm.live { it.copy(rotation = v) } }, done)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.shadow), Modifier.weight(1f))
            Switch(l.shadow, { s -> vm.live { it.copy(shadow = s) }; done() })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = vm::duplicateSelected, label = { Text(stringResource(R.string.duplicate)) })
            AssistChip(onClick = { vm.moveOrder(1) }, label = { Text(stringResource(R.string.bring_forward)) })
            AssistChip(onClick = { vm.moveOrder(-1) }, label = { Text(stringResource(R.string.send_backward)) })
            AssistChip(onClick = vm::deleteSelected, label = { Text(stringResource(R.string.delete)) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoPanel(vm: EditorViewModel, l: Layer) {
    val f = l.filter
    val done = vm::commitLive
    var showCrop by remember { mutableStateOf(false) }
    l.bitmap?.let { bmp ->
        if (showCrop) CropDialog(bmp, { a, b, c, d -> vm.cropSelected(a, b, c, d); showCrop = false }, { showCrop = false })
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LabeledSlider(R.string.brightness, f.brightness, -1f..1f, { v -> vm.setFilter { it.copy(brightness = v) } }, done)
        LabeledSlider(R.string.contrast, f.contrast, 0f..2f, { v -> vm.setFilter { it.copy(contrast = v) } }, done)
        LabeledSlider(R.string.saturation, f.saturation, 0f..2f, { v -> vm.setFilter { it.copy(saturation = v) } }, done)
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

@Composable
private fun LayersPanel(vm: EditorViewModel) {
    val s = vm.state
    if (s.layers.isEmpty()) { Hint(R.string.no_layers); return }
    Column {
        s.layers.asReversed().forEach { l ->
            Row(
                Modifier.fillMaxWidth().bounceClick { vm.select(l.id) }
                    .background(if (l.id == s.selectedId) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (l.type == LayerType.TEXT) l.text.take(24) else l.name, Modifier.weight(1f))
                IconButton(onClick = { vm.toggleVisible(l.id) }) {
                    Icon(if (l.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- komponen kecil

@Composable
private fun LabeledSlider(@StringRes label: Int, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
        Slider(value.coerceIn(range.start, range.endInclusive), onChange, valueRange = range, onValueChangeFinished = onDone)
    }
}

private val palette = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFFF44336, 0xFFE91E63, 0xFF9C27B0, 0xFF3F51B5, 0xFF2196F3, 0xFF00BCD4,
    0xFF4CAF50, 0xFFCDDC39, 0xFFFFEB3B, 0xFFFF9800, 0xFF795548, 0xFF9E9E9E,
).map { it.toInt() }

@Composable
private fun ColorRow(@StringRes label: Int, color: Int, onPick: (Int) -> Unit, onDone: () -> Unit, allowTransparent: Boolean = false) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (if (allowTransparent) listOf(0) + palette else palette).forEach { c ->
                Box(
                    Modifier.size(32.dp).clip(CircleShape)
                        .background(if (c == 0) Color.LightGray else Color(c))
                        .border(if (c == color) 3.dp else 1.dp, if (c == color) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .bounceClick { onPick(c); onDone() }
                )
            }
        }
        val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }
        Slider(hsv[0], { h -> onPick(android.graphics.Color.HSVToColor(floatArrayOf(h, 1f, 1f))) }, valueRange = 0f..360f, onValueChangeFinished = onDone)
    }
}
