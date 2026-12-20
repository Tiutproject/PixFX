@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.pixfx.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

private fun shareResult(ctx: Context, r: ExportResult) {
    val send = Intent(Intent.ACTION_SEND).setType(r.mime).putExtra(Intent.EXTRA_STREAM, r.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {}
}

@Composable
private fun <T> DropdownChip(valueLabel: String, options: List<Pair<String, T>>, enabled: Boolean = true, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.springClick(enabled) { open = true }) {
            Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(Icons.Default.ArrowDropDown, null, Modifier.size(20.dp))
            }
        }
        DropdownMenu(open, { open = false }) {
            options.forEach { (label, v) -> DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onSelect(v) }) }
        }
    }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, subtitle: String?, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

/** Layar ekspor penuh sesuai desain: pratinjau, pengaturan, opsi tambahan, Ekspor Sekarang, Bagikan. */
@Composable
fun ExportScreen(vm: EditorViewModel, onBack: () -> Unit, onHome: () -> Unit) {
    val ctx = LocalContext.current
    val s = vm.state
    var format by rememberSaveable { mutableStateOf(ExportFormat.PNG) }
    var quality by rememberSaveable { mutableStateOf(100) }
    var longSide by rememberSaveable { mutableStateOf(0) }          // 0 = asli
    var custom by rememberSaveable { mutableStateOf(false) }
    var cw by rememberSaveable { mutableStateOf(s.docW.toString()) }
    var ch by rememberSaveable { mutableStateOf(s.docH.toString()) }
    var watermark by rememberSaveable { mutableStateOf(false) }
    var shareAfter by rememberSaveable { mutableStateOf(true) }
    var result by remember { mutableStateOf<ExportResult?>(null) }

    val ratio = s.docW.toFloat() / s.docH
    val base = max(s.docW, s.docH)
    val ls = if (longSide == 0) base else longSide
    var (w, h) = if (custom) (cw.toIntOrNull() ?: s.docW).coerceIn(16, 8192) to (ch.toIntOrNull() ?: s.docH).coerceIn(16, 8192)
    else if (s.docW >= s.docH) ls to (ls / ratio).toInt().coerceAtLeast(1) else (ls * ratio).toInt().coerceAtLeast(1) to ls
    val maxPixels = 36_000_000L
    if (w.toLong() * h > maxPixels) { val k = Math.sqrt(maxPixels.toDouble() / (w.toLong() * h)); w = (w * k).toInt(); h = (h * k).toInt() }

    val preview by produceState<ImageBitmap?>(null, s) {
        value = withContext(Dispatchers.Default) { runCatching { Exporter.thumbnail(s, 640).asImageBitmap() }.getOrNull() }
    }

    fun doExport(thenShare: Boolean) {
        vm.exportWith(ExportOptions(format, w, h, quality, true, android.graphics.Color.WHITE, watermark)) { r ->
            result = r
            if (r != null && thenShare) shareResult(ctx, r)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PxIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) { onBack() }
            Text(stringResource(R.string.export), Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            PxIconButton(Icons.Default.Home, "home") { onHome() }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)).padding(6.dp),
                contentAlignment = Alignment.Center,
            ) { preview?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: CircularProgressIndicator() }

            Text(stringResource(R.string.export_settings), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            SettingCard(null, null) {
                SettingRow(Icons.Default.Image, stringResource(R.string.file_format), null) {
                    DropdownChip(when (format) { ExportFormat.PNG -> "PNG"; ExportFormat.JPG -> "JPG"; ExportFormat.WEBP -> "WebP"; ExportFormat.SVG -> "SVG" },
                        listOf("PNG" to ExportFormat.PNG, "JPG" to ExportFormat.JPG, "WebP" to ExportFormat.WEBP, "SVG (vektor)" to ExportFormat.SVG)) { format = it }
                }
                SettingRow(Icons.Default.Layers, stringResource(R.string.quality),
                    stringResource(if (format == ExportFormat.JPG || format == ExportFormat.WEBP) R.string.quality_sub else R.string.quality_lossless)) {
                    DropdownChip("$quality%", listOf(100, 90, 80, 60, 40).map { "$it%" to it }, enabled = format == ExportFormat.JPG || format == ExportFormat.WEBP) { quality = it }
                }
                SettingRow(Icons.Default.Crop, stringResource(R.string.resolution),
                    if (custom) "$w × $h px" else if (longSide == 0) stringResource(R.string.resolution_sub) else "$w × $h px") {
                    DropdownChip(
                        if (custom) stringResource(R.string.custom) else when (longSide) { 0 -> stringResource(R.string.original); 1280 -> "HD"; 1920 -> "Full HD"; 2560 -> "2K"; else -> "4K" },
                        listOf(stringResource(R.string.original) to 0, "HD" to 1280, "Full HD" to 1920, "2K" to 2560, "4K" to 3840, stringResource(R.string.custom) to -1),
                        enabled = format != ExportFormat.SVG,
                    ) { if (it == -1) { custom = true } else { custom = false; longSide = it } }
                }
                if (custom) Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(cw, { cw = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.width)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(ch, { ch = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.height)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(14.dp))
                }
            }

            Text(stringResource(R.string.extra_options), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            SettingCard(null, null) {
                SettingRow(Icons.Default.AccountBox, stringResource(R.string.add_watermark), null) { Switch(watermark, { watermark = it }) }
                SettingRow(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.share_after), null) { Switch(shareAfter, { shareAfter = it }) }
            }
            result?.let { r ->
                Text(stringResource(R.string.saved_to, "Pictures/PixFX"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = {
                    try { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(r.uri, r.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {}
                }, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.open)) }
            }
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { doExport(shareAfter) }, enabled = !vm.exporting, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) {
                if (vm.exporting) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else { Icon(Icons.Default.Download, null); Spacer(Modifier.width(10.dp)); Text(stringResource(R.string.export_now), fontWeight = FontWeight.Bold) }
            }
            OutlinedButton(
                onClick = { val r = result; if (r != null) shareResult(ctx, r) else doExport(true) },
                enabled = !vm.exporting, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
            ) { Icon(Icons.Default.Share, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Text(stringResource(R.string.share)) }
        }
    }
}
