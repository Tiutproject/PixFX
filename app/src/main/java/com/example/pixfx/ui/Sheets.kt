@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.pixfx.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.pixfx.EditorViewModel
import com.example.pixfx.R
import com.example.pixfx.data.ExportFormat
import com.example.pixfx.data.ExportOptions
import com.example.pixfx.data.ExportResult
import com.example.pixfx.data.Exporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

@Composable
fun ExportSheet(vm: EditorViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val s = vm.state
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var format by remember { mutableStateOf(ExportFormat.PNG) }
    var longSide by remember { mutableStateOf(max(s.docW, s.docH)) }
    var custom by remember { mutableStateOf(false) }
    var cw by remember { mutableStateOf(s.docW.toString()) }
    var ch by remember { mutableStateOf(s.docH.toString()) }
    var quality by remember { mutableFloatStateOf(95f) }
    var transparent by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<ExportResult?>(null) }

    val ratio = s.docW.toFloat() / s.docH
    var (w, h) = if (custom) (cw.toIntOrNull() ?: s.docW).coerceIn(16, 8192) to (ch.toIntOrNull() ?: s.docH).coerceIn(16, 8192)
    else if (s.docW >= s.docH) longSide to (longSide / ratio).toInt().coerceAtLeast(1) else (longSide * ratio).toInt().coerceAtLeast(1) to longSide
    val maxPixels = 36_000_000L
    if (w.toLong() * h > maxPixels) { val k = Math.sqrt(maxPixels.toDouble() / (w.toLong() * h)); w = (w * k).toInt(); h = (h * k).toInt() }

    val preview by produceState<ImageBitmap?>(null, s) {
        value = withContext(Dispatchers.Default) { runCatching { Exporter.thumbnail(s, 420).asImageBitmap() }.getOrNull() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.export), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                preview?.let { Image(it, null, Modifier.padding(8.dp), contentScale = ContentScale.Fit) } ?: CircularProgressIndicator()
            }
            Text(stringResource(R.string.export_format), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ExportFormat.PNG to "PNG", ExportFormat.JPG to "JPG", ExportFormat.WEBP to "WebP", ExportFormat.SVG to "SVG").forEach { (f, n) ->
                    FilterChip(format == f, { format = f }, { Text(n) })
                }
            }
            if (format != ExportFormat.SVG) {
                Text(stringResource(R.string.export_size) + ": $w × $h px", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(R.string.original to max(s.docW, s.docH), R.string.res_hd to 1280, R.string.res_fhd to 1920, R.string.res_2k to 2560, R.string.res_4k to 3840).forEach { (r, v) ->
                        FilterChip(!custom && longSide == v, { custom = false; longSide = v }, { Text(stringResource(r)) })
                    }
                    FilterChip(custom, { custom = true }, { Text(stringResource(R.string.custom)) })
                }
                if (custom) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(cw, { cw = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.width)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(16.dp))
                    OutlinedTextField(ch, { ch = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.height)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(16.dp))
                }
                if (format == ExportFormat.JPG || format == ExportFormat.WEBP) LabeledSlider(stringResource(R.string.quality), quality, 10f..100f, { quality = it }, {})
                if (format != ExportFormat.JPG) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.transparent_bg), Modifier.weight(1f))
                    Switch(transparent, { transparent = it })
                } else Text(stringResource(R.string.jpg_flatten), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(
                onClick = { result = null; vm.exportWith(ExportOptions(format, w, h, quality.toInt(), transparent, android.graphics.Color.WHITE)) { result = it } },
                enabled = !vm.exporting, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp),
            ) { if (vm.exporting) CircularProgressIndicator(Modifier.height(22.dp)) else Text(stringResource(R.string.export), fontWeight = FontWeight.Bold) }
            result?.let { r ->
                Text(stringResource(R.string.saved_to, "Pictures/PixFX"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        try { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(r.uri, r.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {}
                    }, Modifier.weight(1f)) { Text(stringResource(R.string.open)) }
                    OutlinedButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType(r.mime).putExtra(Intent.EXTRA_STREAM, r.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        try { ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {}
                    }, Modifier.weight(1f)) { Text(stringResource(R.string.share)) }
                }
            }
        }
    }
}

@Composable
fun ProjectSettingsSheet(vm: EditorViewModel, onDismiss: () -> Unit) {
    val s = vm.state
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(vm.currentName) }
    var cw by remember { mutableStateOf(s.docW.toString()) }
    var ch by remember { mutableStateOf(s.docH.toString()) }
    var scaleContent by remember { mutableStateOf(true) }
    var bg by remember { mutableStateOf(s.background) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.project_settings), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.project_name)) }, shape = RoundedCornerShape(16.dp))
            Text(stringResource(R.string.canvas_size), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("1:1" to (1080 to 1080), "4:5" to (1080 to 1350), "9:16" to (1080 to 1920), "16:9" to (1920 to 1080), "A4" to (1240 to 1754), "2K" to (2048 to 2048), "4K" to (3840 to 2160)).forEach { (l, wh) ->
                    AssistChip(onClick = { cw = wh.first.toString(); ch = wh.second.toString() }, label = { Text(l) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(cw, { cw = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.width)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(16.dp))
                OutlinedTextField(ch, { ch = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.height)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(16.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.scale_content), Modifier.weight(1f))
                Switch(scaleContent, { scaleContent = it })
            }
            ColorRow(stringResource(R.string.background), bg, { bg = it }, { vm.setBackground(bg) }, allowTransparent = true)
            Button(
                onClick = {
                    vm.renameProject(vm.currentId ?: "", name)
                    val nw = (cw.toIntOrNull() ?: s.docW).coerceIn(16, 8192); val nh = (ch.toIntOrNull() ?: s.docH).coerceIn(16, 8192)
                    if (nw != s.docW || nh != s.docH) vm.setCanvas(nw, nh, scaleContent)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp),
            ) { Text(stringResource(R.string.apply), fontWeight = FontWeight.Bold) }
        }
    }
}
