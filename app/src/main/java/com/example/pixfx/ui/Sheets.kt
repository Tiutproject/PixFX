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
