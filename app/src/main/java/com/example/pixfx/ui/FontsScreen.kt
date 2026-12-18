package com.example.pixfx.ui

import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pixfx.EditorViewModel
import com.example.pixfx.R
import com.example.pixfx.data.FontItem
import kotlinx.coroutines.launch
import java.io.File

private fun familyOf(path: String): FontFamily =
    runCatching { FontFamily(Typeface.createFromFile(File(path))) }.getOrDefault(FontFamily.Default)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontsScreen(vm: EditorViewModel, onBack: () -> Unit) {
    val repo = vm.fontRepo
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<FontItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var busySlug by remember { mutableStateOf<String?>(null) }

    fun search() {
        scope.launch {
            loading = true; error = false
            runCatching { repo.search(query) }.onSuccess { results = it }.onFailure { error = true }
            loading = false
        }
    }
    LaunchedEffect(Unit) { search() }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.fonts_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(stringResource(R.string.font_license_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.search_fonts)) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                )
            }
            if (vm.fonts.isNotEmpty()) {
                item { Text(stringResource(R.string.installed_fonts), style = MaterialTheme.typography.titleSmall) }
                items(vm.fonts, key = { it.path }) { f ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(f.name, style = MaterialTheme.typography.labelMedium)
                                Text(stringResource(R.string.preview_text), fontFamily = remember(f.path) { familyOf(f.path) }, fontSize = 26.sp)
                            }
                            IconButton(onClick = { repo.delete(f); vm.refreshFonts() }) { Icon(Icons.Default.Close, stringResource(R.string.delete)) }
                        }
                    }
                }
            }
            item { Text("dafont.com", style = MaterialTheme.typography.titleSmall) }
            if (loading) item { CircularProgressIndicator() }
            if (error) item { Text(stringResource(R.string.network_error), color = MaterialTheme.colorScheme.error) }
            if (!loading && !error && results.isEmpty()) item { Text(stringResource(R.string.no_results)) }
            items(results, key = { it.slug }) { item ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(item.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        if (busySlug == item.slug) CircularProgressIndicator(Modifier.padding(8.dp))
                        else TextButton(onClick = {
                            scope.launch {
                                busySlug = item.slug
                                val ok = runCatching { repo.download(item) }.isSuccess
                                busySlug = null
                                vm.refreshFonts()
                                Toast.makeText(ctx, if (ok) R.string.downloaded else R.string.download_failed, Toast.LENGTH_SHORT).show()
                            }
                        }) { Text(stringResource(R.string.download)) }
                    }
                }
            }
        }
    }
}
