@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.pixfx.ui

import android.graphics.BitmapFactory
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pixfx.EditorViewModel
import com.example.pixfx.R
import com.example.pixfx.data.Exporter
import com.example.pixfx.data.ProjectMeta
import com.example.pixfx.model.TemplateDef
import com.example.pixfx.model.Templates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(vm: EditorViewModel, onOpenEditor: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortByName by rememberSaveable { mutableStateOf(false) }
    var showNew by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ProjectMeta?>(null) }
    var deleting by remember { mutableStateOf<ProjectMeta?>(null) }
    val snack = remember { SnackbarHostState() }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importProject(it, onOpenEditor) }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isNotEmpty()) vm.createFromImages(uris, onOpenEditor)
    }
    LaunchedEffect(Unit) { vm.refreshProjects() }
    LaunchedEffect(vm.messageRes) {
        vm.messageRes?.let { snack.showSnackbar(ctx.getString(it)); vm.messageRes = null }
    }

    val list = remember(vm.projects, query, sortByName) {
        vm.projects
            .filter { it.name.contains(query.trim(), ignoreCase = true) }
            .let { if (sortByName) it.sortedBy { p -> p.name.lowercase() } else it }
    }
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.LONG, Locale.getDefault()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showNew = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(stringResource(R.string.new_project), fontWeight = FontWeight.SemiBold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(28.dp),
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp,
                top = pad.calculateTopPadding() + 8.dp,
                bottom = pad.calculateBottomPadding() + 110.dp,
            ),
        ) {
            // ---- header ----
            item(key = "header") {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PixFXBadge(44.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("PixFX", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.FolderOpen, stringResource(R.string.open_project))
                    }
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, stringResource(R.string.settings)) }
                }
            }
            item(key = "tabs") {
                Spacer(Modifier.height(12.dp))
                SegmentedTabs(tab, listOf(stringResource(R.string.home_projects), stringResource(R.string.home_templates))) { tab = it }
                Spacer(Modifier.height(16.dp))
            }

            if (tab == 0) {
                item(key = "quick") {
                    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { galleryLauncher.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.import_gallery), maxLines = 1) }
                        androidx.compose.material3.OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) },
                            Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.open_project), maxLines = 1) }
                    }
                }
                item(key = "search") {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.search_projects)) },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        shape = RoundedCornerShape(18.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                    Spacer(Modifier.height(12.dp))
                }
                item(key = "sort") {
                    var menu by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.home_projects), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Box {
                            TextButton(onClick = { menu = true }) {
                                Text(stringResource(if (sortByName) R.string.sort_name else R.string.sort_date))
                                Icon(Icons.Default.ArrowDropDown, null)
                            }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.sort_date)) }, onClick = { sortByName = false; menu = false })
                                DropdownMenuItem(text = { Text(stringResource(R.string.sort_name)) }, onClick = { sortByName = true; menu = false })
                            }
                        }
                    }
                }
                if (list.isEmpty()) {
                    item(key = "empty") { EmptyState(query.isBlank()) { showNew = true } }
                } else {
                    var lastHeader: String? = null
                    list.forEach { p ->
                        val h = if (sortByName) null else dateFmt.format(Date(p.modified))
                        if (h != null && h != lastHeader) {
                            item(key = "h_$h") {
                                Text(h, Modifier.padding(top = 14.dp, bottom = 8.dp), style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            lastHeader = h
                        }
                        item(key = p.id) {
                            ProjectCard(p, vm, { vm.openProject(p, onOpenEditor) }, { renaming = p }, { vm.duplicateProject(p) }, { deleting = p })
                        }
                    }
                }
            } else {
                items(Templates.all.chunked(2), key = { row -> row.first().nameRes }) { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { t ->
                            TemplateCard(t, Modifier.weight(1f)) {
                                vm.createProject(ctx.getString(t.nameRes), t.w, t.h, t, onOpenEditor)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (showNew) {
        NewProjectSheet(
            defaultName = stringResource(R.string.untitled) + " " + (vm.projects.size + 1),
            onDismiss = { showNew = false },
        ) { name, w, h ->
            showNew = false
            vm.createProject(name, w, h, null, onOpenEditor)
        }
    }

    renaming?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(stringResource(R.string.rename)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.project_name)) }) },
            confirmButton = { TextButton(onClick = { vm.renameProject(p.id, name); renaming = null }) { Text(stringResource(R.string.apply)) } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_project_title)) },
            text = { Text(p.name + "\n\n" + stringResource(R.string.delete_project_msg)) },
            confirmButton = {
                TextButton(onClick = { vm.deleteProject(p); deleting = null }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ------------------------------------------------------------------ komponen

/** Lencana logo: huruf P besar dengan "FX" kecil di sampingnya (hitam-putih, sama dengan ikon aplikasi). */
@Composable
fun PixFXBadge(size: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(MaterialTheme.colorScheme.onBackground),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("P", color = MaterialTheme.colorScheme.background, fontSize = (size.value * 0.58f).sp, fontWeight = FontWeight.Black)
            Text(
                "FX", color = MaterialTheme.colorScheme.background, fontSize = (size.value * 0.2f).sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = (size.value * 0.12f).dp),
            )
        }
    }
}

@Composable
private fun SegmentedTabs(selected: Int, labels: List<String>, onSelect: (Int) -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(5.dp)) {
            labels.forEachIndexed { i, label ->
                val sel = i == selected
                Box(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (sel) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                        .springClick { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProjectCard(p: ProjectMeta, vm: EditorViewModel, onOpen: () -> Unit, onRename: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val thumb by produceState<ImageBitmap?>(null, p.id, p.modified) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(vm.store.thumbnailFile(p.id).path)?.asImageBitmap() }
    }
    var menu by remember { mutableStateOf(false) }
    Surface(
        onClick = onOpen, shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(88.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                thumb?.let { Image(it, null, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                InfoRow(Icons.Outlined.AspectRatio, "${p.w} × ${p.h}")
                InfoRow(Icons.Outlined.Folder, Formatter.formatShortFileSize(ctx, p.sizeBytes))
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, null) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, leadingIcon = { Icon(Icons.Default.Edit, null) },
                        onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.duplicate)) }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                        onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { Icon(Icons.Default.Delete, null) },
                        onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(t: TemplateDef, modifier: Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val thumb by produceState<ImageBitmap?>(null, t) {
        value = withContext(Dispatchers.Default) { Exporter.thumbnail(t.build(ctx), 400).asImageBitmap() }
    }
    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        Column {
            Box(
                Modifier.fillMaxWidth().height(190.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
            Column(Modifier.padding(12.dp)) {
                Text(stringResource(t.nameRes), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${t.w} × ${t.h}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EmptyState(noQuery: Boolean, onCreate: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Folder, null, Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(if (noQuery) R.string.empty_title else R.string.no_results), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (noQuery) {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.empty_sub), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            Button(onClick = onCreate, shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.new_project)) }
        }
    }
}

private data class Preset(val label: String, val w: Int, val h: Int)

@Composable
private fun NewProjectSheet(defaultName: String, onDismiss: () -> Unit, onCreate: (String, Int, Int) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val presets = remember {
        listOf(Preset("1:1", 1080, 1080), Preset("4:5", 1080, 1350), Preset("9:16", 1080, 1920), Preset("16:9", 1920, 1080), Preset("A4", 1240, 1754))
    }
    var name by remember { mutableStateOf(defaultName) }
    var selected by remember { mutableIntStateOf(0) }
    var cw by remember { mutableStateOf("1080") }
    var ch by remember { mutableStateOf("1080") }
    val custom = selected == presets.size

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.new_project), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.project_name)) }, shape = RoundedCornerShape(16.dp),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                presets.forEachIndexed { i, p -> PresetCard(p.label, "${p.w}×${p.h}", p.w, p.h, selected == i) { selected = i } }
                PresetCard(stringResource(R.string.custom), "…", 1, 1, custom) { selected = presets.size }
            }
            if (custom) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(cw, { cw = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), singleLine = true,
                        label = { Text(stringResource(R.string.width)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(16.dp))
                    OutlinedTextField(ch, { ch = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), singleLine = true,
                        label = { Text(stringResource(R.string.height)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(16.dp))
                }
            }
            Button(
                onClick = {
                    val (w, h) = if (custom) (cw.toIntOrNull() ?: 1080).coerceIn(64, 4096) to (ch.toIntOrNull() ?: 1080).coerceIn(64, 4096)
                    else presets[selected].let { it.w to it.h }
                    onCreate(name.trim().ifBlank { defaultName }, w, h)
                },
                modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp),
            ) { Text(stringResource(R.string.create), fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun PresetCard(label: String, sub: String, w: Int, h: Int, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val bw = if (w >= h) 44f else 44f * w / h
    val bh = if (w >= h) 44f * h / w else 44f
    Column(
        Modifier.width(92.dp).clip(shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
            .clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(bw.dp, bh.dp).border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(4.dp)))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontWeight = FontWeight.Bold)
        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
