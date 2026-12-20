@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.pixfx.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import com.example.pixfx.engine.Solid3DKind
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pixfx.EditorViewModel
import com.example.pixfx.R
import com.example.pixfx.Tool
import com.example.pixfx.data.Exporter
import com.example.pixfx.engine.Cat
import com.example.pixfx.model.LayerType
import com.example.pixfx.model.Layer
import com.example.pixfx.model.Stickers
import com.example.pixfx.model.TemplateDef
import com.example.pixfx.model.Templates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
private fun ratioLabel(w: Int, h: Int): String {
    val g = gcd(w, h); val a = w / g; val b = h / g
    return if (a <= 32 && b <= 32) "$a:$b" else "$w×$h"
}

/** Alat yang muncul untuk layer terpilih (mirip Alight Motion). */
private enum class EditTool(val label: Int) {
    TRANSFORM(R.string.tab_transform), STYLE(R.string.tab_text_graphics), ADJUST(R.string.tab_adjust), REMOVEBG(R.string.tab_removebg),
    EFFECTS(R.string.tab_effects), SOLID(R.string.tab_3d), ACTIONS(R.string.tab_layer_actions),
}

private fun toolsFor(l: Layer): List<EditTool> = when (l.type) {
    LayerType.GROUP -> listOf(EditTool.TRANSFORM, EditTool.ACTIONS)
    LayerType.IMAGE -> listOf(EditTool.TRANSFORM, EditTool.ADJUST, EditTool.REMOVEBG, EditTool.STYLE, EditTool.EFFECTS, EditTool.ACTIONS)
    LayerType.SOLID3D -> listOf(EditTool.TRANSFORM, EditTool.SOLID, EditTool.STYLE, EditTool.EFFECTS, EditTool.ACTIONS)
    else -> listOf(EditTool.TRANSFORM, EditTool.STYLE, EditTool.EFFECTS, EditTool.ACTIONS)
}

/**
 * Workspace: kanvas selebar mungkin. Strip alat + panel hanya muncul saat sebuah layer dipilih;
 * daftar layer dibuka dari ikon di bar atas.
 */
@Composable
fun EditorScreen(vm: EditorViewModel, onBack: () -> Unit, onOpenFonts: () -> Unit, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val view = remember { ViewState() }
    var activeTool by rememberSaveable { mutableStateOf<String?>(null) }
    var showLayers by rememberSaveable { mutableStateOf(false) }
    var showExport by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf(0) }   // 0 -, 1 bentuk, 2 template, 3 lainnya, 4 pengaturan proyek, 5 filter, 6 objek 3D
    var showCrop by remember { mutableStateOf(false) }
    var pendingTemplate by remember { mutableStateOf<TemplateDef?>(null) }
    val snack = remember { SnackbarHostState() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris -> if (uris.isNotEmpty()) vm.addImages(uris) }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { it?.let(vm::saveProject) }
    LaunchedEffect(vm.messageRes) { vm.messageRes?.let { snack.showSnackbar(ctx.getString(it)); vm.messageRes = null } }
    val sel = vm.state.selected
    val available = sel?.let { toolsFor(it) } ?: emptyList()
    val shown = activeTool?.let { n -> runCatching { EditTool.valueOf(n) }.getOrNull() }?.takeIf { it in available }

    if (showExport) {
        BackHandler { showExport = false }
        ExportScreen(vm, onBack = { showExport = false }, onHome = onBack)
    } else {
        BackHandler(enabled = showLayers) { showLayers = false }
        Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snack) }) { pad ->
            val panel: @Composable () -> Unit = {
                if (sel != null) when (shown) {
                    EditTool.TRANSFORM -> TransformPanel(vm, sel)
                    EditTool.STYLE -> PropsPanel(vm, sel, onOpenFonts)
                    EditTool.ADJUST -> AdjustPanel(vm, sel) { showCrop = true }
                    EditTool.REMOVEBG -> RemoveBgPanel(vm, sel)
                    EditTool.EFFECTS -> EffectsPanel(vm, sel)
                    EditTool.SOLID -> SolidPanel(vm, sel)
                    EditTool.ACTIONS -> LayerActions(vm, sel)
                    null -> {}
                }
            }
            val strip: @Composable () -> Unit = {
                AnimatedVisibility(
                    visible = sel != null,
                    enter = slideInVertically(spring(dampingRatio = 0.6f, stiffness = 400f)) { it } + fadeIn(),
                    exit = ExitTransition.None,
                ) { ToolStrip(available, shown) { t -> activeTool = if (t == shown) null else t.name } }
            }
            Box(Modifier.padding(pad).fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    TopBar(vm, onBack, onDone = { showExport = true }, onProject = { sheet = 4 }, layersOpen = showLayers, onLayers = { showLayers = !showLayers })
                    if (landscape) {
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            Column(Modifier.weight(1f).fillMaxHeight()) {
                                EditorCanvas(vm, view, Modifier.weight(1f).fillMaxWidth())
                                if (vm.tool == Tool.PEN) PenBar(vm)
                                ZoomRow(vm, view)
                                strip()
                            }
                            AnimatedVisibility(
                                visible = shown != null,
                                enter = slideInVertically(spring(dampingRatio = 0.7f, stiffness = 380f)) { it / 3 } + fadeIn(),
                                exit = ExitTransition.None,
                            ) { PanelCard(Modifier.width(350.dp).fillMaxHeight().padding(end = 12.dp), panel) }
                        }
                    } else {
                        EditorCanvas(vm, view, Modifier.weight(1f).fillMaxWidth())
                        if (vm.tool == Tool.PEN) PenBar(vm)
                        ZoomRow(vm, view)
                        strip()
                        AnimatedVisibility(
                            visible = shown != null,
                            enter = slideInVertically(spring(dampingRatio = 0.7f, stiffness = 380f)) { it / 2 } + fadeIn(),
                            exit = ExitTransition.None,
                        ) { PanelCard(Modifier.fillMaxWidth().height(250.dp), panel) }
                        if (sel == null && vm.state.layers.isNotEmpty() && vm.tool != Tool.PEN) {
                            Text(
                                stringResource(R.string.tap_layer_hint), Modifier.fillMaxWidth().padding(vertical = 4.dp), textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    BottomToolbar(
                        onPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onText = { vm.addText(); activeTool = EditTool.STYLE.name },
                        onShape = { sheet = 1 },
                        onCrop = { if (sel?.type == LayerType.IMAGE) { showCrop = true } else { vm.messageRes = R.string.select_image_layer } },
                        onFilter = { if (sel != null && sel.type != LayerType.GROUP) { sheet = 5 } else { vm.messageRes = R.string.effects_select } },
                        onTemplate = { sheet = 2 },
                        onMore = { sheet = 3 },
                    )
                }
                LayersOverlay(vm, showLayers) { showLayers = false }
            }
        }
    }

    when (sheet) {
        1 -> ShapesSheet(vm) { sheet = 0; activeTool = EditTool.STYLE.name }
        2 -> TemplatesSheet(onPick = { pendingTemplate = it; sheet = 0 }, onDismiss = { sheet = 0 })
        3 -> MoreSheet(
            vm,
            onShapes = { sheet = 1 }, onSolid = { sheet = 6 }, onFonts = { sheet = 0; onOpenFonts() },
            onProject = { sheet = 4 }, onBackup = { sheet = 0; backup.launch("project.vpx") }, onSettings = { sheet = 0; onOpenSettings() },
            onDismiss = { sheet = 0 },
        )
        4 -> ProjectSettingsSheet(vm) { sheet = 0 }
        5 -> AddEffectSheet(vm) { sheet = 0; activeTool = EditTool.EFFECTS.name }
        6 -> SolidPickerSheet(vm, onPicked = { sheet = 0; activeTool = EditTool.SOLID.name }, onDismiss = { sheet = 0 })
    }
    val img = sel?.bitmap
    if (showCrop && img != null) CropDialog(img, { a, b, c, d -> vm.cropSelected(a, b, c, d); showCrop = false }, { showCrop = false })
    pendingTemplate?.let { t ->
        AlertDialog(
            onDismissRequest = { pendingTemplate = null },
            title = { Text(stringResource(R.string.template_apply_title)) },
            text = { Text(stringResource(R.string.template_apply_msg)) },
            confirmButton = { TextButton(onClick = { vm.applyTemplate(t); pendingTemplate = null }) { Text(stringResource(R.string.apply)) } },
            dismissButton = { TextButton(onClick = { pendingTemplate = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ---------------------------------------------------------------- bagian-bagian

@Composable
private fun TopBar(vm: EditorViewModel, onBack: () -> Unit, onDone: () -> Unit, onProject: () -> Unit, layersOpen: Boolean, onLayers: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val s = vm.state
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.springClick(onClick = onBack).padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Close, null, Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.cancel), fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.springClick { menu = true }) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${stringResource(R.string.canvas_edit)} · ${ratioLabel(s.docW, s.docH)}", style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp))
                }
            }
            DropdownMenu(menu, { menu = false }) {
                listOf("1:1" to (1080 to 1080), "4:5" to (1080 to 1350), "9:16" to (1080 to 1920), "16:9" to (1920 to 1080), "A4" to (1240 to 1754)).forEach { (l, wh) ->
                    DropdownMenuItem(text = { Text("$l  ·  ${wh.first}×${wh.second}") }, onClick = { menu = false; vm.setCanvas(wh.first, wh.second, true) })
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.project_settings)) }, onClick = { menu = false; onProject() })
            }
        }
        PxIconButton(Icons.Default.Layers, stringResource(R.string.tab_layers), tint = if (layersOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) { onLayers() }
        Button(onClick = onDone, shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
            Icon(Icons.Default.Check, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.done), fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** Daftar layer lengkap: turun dari atas saat ikon layer ditekan. */
@Composable
private fun LayersOverlay(vm: EditorViewModel, visible: Boolean, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() })
        }
        AnimatedVisibility(
            visible, modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically(spring(dampingRatio = 0.7f, stiffness = 380f)) { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
        ) {
            Surface(
                Modifier.padding(top = 64.dp).padding(horizontal = 10.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 12.dp,
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${stringResource(R.string.tab_layers)} (${vm.state.layers.size})", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        PxIconButton(Icons.Default.Close, stringResource(R.string.close)) { onClose() }
                    }
                    Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) { LayersPanel(vm) }
                }
            }
        }
    }
}

@Composable
private fun ZoomRow(vm: EditorViewModel, view: ViewState) {
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                PxIconButton(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo), vm.canUndo) { vm.undo() }
                PxIconButton(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.redo), vm.canRedo) { vm.redo() }
                Box {
                    TextButton(onClick = { menu = true }) {
                        Text("${(view.zoom * 100).toInt()}%", color = MaterialTheme.colorScheme.onSurface)
                        Icon(Icons.Default.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurface)
                    }
                    DropdownMenu(menu, { menu = false }) {
                        listOf(25, 50, 100, 200, 400).forEach { z -> DropdownMenuItem(text = { Text("$z%") }, onClick = { view.zoom = z / 100f; menu = false }) }
                    }
                }
                PxIconButton(Icons.Default.CenterFocusStrong, stringResource(R.string.zoom_fit)) { view.fit() }
            }
        }
    }
}

@Composable
private fun ToolStrip(tools: List<EditTool>, active: EditTool?, onPick: (EditTool) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tools.forEach { t ->
            val on = t == active
            Box(
                Modifier.springClick { onPick(t) }.clip(RoundedCornerShape(14.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    stringResource(t.label), Modifier.bounceWhen(on), maxLines = 1, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PanelCard(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(modifier.padding(horizontal = 12.dp, vertical = 4.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) { content() }
    }
}

@Composable
private fun BottomToolbar(onPhoto: () -> Unit, onText: () -> Unit, onShape: () -> Unit, onCrop: () -> Unit, onFilter: () -> Unit, onTemplate: () -> Unit, onMore: () -> Unit) {
    val items: List<Triple<ImageVector, String, () -> Unit>> = listOf(
        Triple(Icons.Default.Image, stringResource(R.string.tool_photo), onPhoto),
        Triple(Icons.Default.TextFields, stringResource(R.string.text), onText),
        Triple(Icons.Default.Category, stringResource(R.string.tool_shape), onShape),
        Triple(Icons.Default.Crop, stringResource(R.string.crop), onCrop),
        Triple(Icons.Default.AutoAwesome, stringResource(R.string.tool_filter), onFilter),
        Triple(Icons.Default.Dashboard, stringResource(R.string.tool_template), onTemplate),
        Triple(Icons.Default.MoreHoriz, stringResource(R.string.tool_more), onMore),
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 6.dp).width(34.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
                items.forEach { (icon, label, action) ->
                    Column(Modifier.weight(1f).springClick(onClick = action).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, label, Modifier.size(24.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun PenBar(vm: EditorViewModel) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pen_mode), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0xFFFFFFFF, 0xFF000000, 0xFF2563FF, 0xFFFF4D4D, 0xFFFFD54F).map { it.toInt() }.forEach { c ->
                    Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color(c)).springClick { vm.penColor = c })
                }
            }
            Spacer(Modifier.width(10.dp))
            Button(onClick = { vm.tool = Tool.SELECT }, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { Text(stringResource(R.string.done)) }
        }
    }
}

// ---------------------------------------------------------------- sheet

@Composable
private fun GlyphTile(glyph: String, index: Int, onClick: () -> Unit) {
    Box(
        Modifier.staggerIn(index).size(58.dp).springClick(onClick = onClick).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, fontSize = 26.sp) }
}

@Composable
private fun ShapesSheet(vm: EditorViewModel, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.tool_shape), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                var i = 0
                GlyphTile("▭", i++) { vm.addBasicShape(LayerType.RECT, 520f, 340f); onDismiss() }
                GlyphTile("▢", i++) { vm.addBasicShape(LayerType.RECT, 440f, 440f, 100f); onDismiss() }
                GlyphTile("○", i++) { vm.addBasicShape(LayerType.ELLIPSE, 420f, 420f); onDismiss() }
                GlyphTile("⬭", i++) { vm.addBasicShape(LayerType.ELLIPSE, 560f, 340f); onDismiss() }
                GlyphTile("★", i++) { vm.addShape(LayerType.STAR); onDismiss() }
                GlyphTile("─", i++) { vm.addShape(LayerType.LINE); onDismiss() }
                Stickers.shapes.forEach { sh -> GlyphTile(sh.label, i++) { vm.addVectorSticker(sh); onDismiss() } }
                Stickers.vectors.forEach { sh -> GlyphTile(sh.label, i++) { vm.addVectorSticker(sh); onDismiss() } }
            }
            Text(stringResource(R.string.stickers_emoji), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow {
                Stickers.emojis.forEach { e -> Text(e, fontSize = 32.sp, modifier = Modifier.springClick { vm.addEmoji(e); onDismiss() }.padding(7.dp)) }
            }
        }
    }
}

@Composable
private fun TemplatesSheet(onPick: (TemplateDef) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.tool_template), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Templates.all.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { t ->
                        val thumb by produceState<ImageBitmap?>(null, t) { value = withContext(Dispatchers.Default) { Exporter.thumbnail(t.build(ctx), 360).asImageBitmap() } }
                        Column(Modifier.weight(1f).springClick { onPick(t) }.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                            Box(Modifier.fillMaxWidth().height(150.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(8.dp), contentAlignment = Alignment.Center) {
                                thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                            }
                            Text(stringResource(t.nameRes), Modifier.padding(10.dp), fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MoreRow(icon: ImageVector, text: String, index: Int, onClick: () -> Unit) {
    Row(
        Modifier.staggerIn(index).fillMaxWidth().springClick(onClick = onClick).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Icon(icon, null, Modifier.size(22.dp)); Spacer(Modifier.width(14.dp)); Text(text, fontWeight = FontWeight.Medium) }
}

@Composable
private fun MoreSheet(
    vm: EditorViewModel, onShapes: () -> Unit, onSolid: () -> Unit, onFonts: () -> Unit,
    onProject: () -> Unit, onBackup: () -> Unit, onSettings: () -> Unit, onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.tool_more), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            MoreRow(Icons.Default.Category, stringResource(R.string.more_shapes), 0) { onShapes() }
            MoreRow(Icons.Default.AutoAwesome, stringResource(R.string.more_3d), 1) { onSolid() }
            MoreRow(Icons.Default.Crop, stringResource(R.string.more_pen), 2) { vm.tool = Tool.PEN; onDismiss() }
            MoreRow(Icons.Default.TextFields, stringResource(R.string.get_fonts), 3) { onFonts() }
            MoreRow(Icons.Default.Dashboard, stringResource(R.string.project_settings), 4) { onProject() }
            MoreRow(Icons.Default.Check, stringResource(R.string.save_project), 5) { onBackup() }
            MoreRow(Icons.Default.MoreHoriz, stringResource(R.string.settings), 6) { onSettings() }
        }
    }
}

@Composable
private fun SolidPickerSheet(vm: EditorViewModel, onPicked: () -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.more_3d), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Solid3DKind.values().forEachIndexed { i, k ->
                    Box(
                        Modifier.staggerIn(i).springClick { vm.addSolid(k); onPicked() }.clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 10.dp),
                    ) { Text(k.title, fontWeight = FontWeight.Medium) }
                }
            }
        }
    }
}
