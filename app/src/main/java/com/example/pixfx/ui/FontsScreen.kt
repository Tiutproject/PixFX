@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.pixfx.ui

import android.graphics.Typeface
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.pixfx.EditorViewModel
import com.example.pixfx.R
import com.example.pixfx.data.InstalledFont
import com.example.pixfx.model.LayerType
import kotlinx.coroutines.launch
import java.io.File

private const val DAFONT_HOME = "https://www.dafont.com/"

private fun familyOf(path: String): FontFamily =
    runCatching { FontFamily(Typeface.createFromFile(File(path))) }.getOrDefault(FontFamily.Default)

private class PendingDownload(val url: String, val userAgent: String?, val cookie: String?) {
    val label: String get() = Uri.parse(url).getQueryParameter("f") ?: "dafont"
}

@Composable
fun FontsScreen(vm: EditorViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val repo = vm.fontRepo
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(1) }            // 0 = font saya, 1 = DaFont
    var pending by remember { mutableStateOf<PendingDownload?>(null) }
    var busy by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var canBack by remember { mutableStateOf(false) }

    fun toast(res: Int) = Toast.makeText(ctx, res, Toast.LENGTH_SHORT).show()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val ok = runCatching { repo.importUri(uri) }.isSuccess
            busy = false
            vm.refreshFonts()
            toast(if (ok) R.string.fonts_import_ok else R.string.fonts_import_fail)
            if (ok) tab = 0
        }
    }

    BackHandler { if (tab == 1 && canBack) web?.goBack() else onBack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.fonts_title), fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = { IconButton(onClick = { picker.launch(arrayOf("*/*")) }) { Icon(Icons.Default.FolderOpen, stringResource(R.string.fonts_import)) } },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.fonts_tab_mine, R.string.fonts_tab_dafont).forEachIndexed { i, r ->
                    val on = tab == i
                    Box(
                        Modifier.weight(1f).springClick { tab = i }.clip(RoundedCornerShape(14.dp))
                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer).padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(r), fontWeight = FontWeight.SemiBold, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (tab == 0) {
                InstalledList(
                    vm = vm,
                    onImport = { picker.launch(arrayOf("*/*")) },
                    onUse = { f ->
                        if (vm.state.selected?.type != LayerType.TEXT) vm.addText()
                        vm.applyFont(f)
                        onBack()
                    },
                    onDelete = { f -> repo.delete(f); vm.refreshFonts() },
                )
            } else {
                Text(stringResource(R.string.fonts_web_hint), Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DafontWeb(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onWebView = { web = it },
                    onCanGoBack = { canBack = it },
                    onDownload = { url, ua, cookie -> pending = PendingDownload(url, ua, cookie) },
                )
            }
        }
    }

    pending?.let { p ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.fonts_download_title)) },
            text = { Text(stringResource(R.string.fonts_download_msg, p.label)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    scope.launch {
                        busy = true
                        val ok = runCatching { repo.downloadFromUrl(p.url, p.userAgent, p.cookie) }.isSuccess
                        busy = false
                        vm.refreshFonts()
                        toast(if (ok) R.string.fonts_installed_ok else R.string.download_failed)
                        if (ok) tab = 0
                    }
                }) { Text(stringResource(R.string.download)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun InstalledList(vm: EditorViewModel, onImport: () -> Unit, onUse: (InstalledFont) -> Unit, onDelete: (InstalledFont) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "import") {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.fonts_import), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.fonts_import_hint), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton(onClick = onImport, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.fonts_choose_file)) }
                }
            }
        }
        item(key = "note") {
            Text(stringResource(R.string.font_license_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (vm.fonts.isEmpty()) item(key = "empty") {
            Text(stringResource(R.string.fonts_empty), Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(vm.fonts, key = { it.path }) { f ->
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(f.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text(stringResource(R.string.preview_text), fontFamily = remember(f.path) { familyOf(f.path) }, fontSize = 30.sp, maxLines = 1)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(onClick = { onUse(f) }, shape = RoundedCornerShape(12.dp)) { Text(stringResource(R.string.fonts_use)) }
                        OutlinedButton(onClick = { onDelete(f) }, shape = RoundedCornerShape(12.dp)) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}

/** Situs dafont.com di dalam aplikasi. Navigasi ke domain lain diblokir; tautan "Download" ditangkap dan diminta persetujuan. */
@Composable
private fun DafontWeb(modifier: Modifier, onWebView: (WebView?) -> Unit, onCanGoBack: (Boolean) -> Unit, onDownload: (String, String?, String?) -> Unit) {
    var progress by remember { mutableStateOf(0) }
    var lastUrl by rememberSaveable { mutableStateOf(DAFONT_HOME) }
    fun allowed(host: String?) = host != null && (host == "dafont.com" || host.endsWith(".dafont.com"))
    Column(modifier) {
        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.setSupportMultipleWindows(false)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val u = request.url
                            if (!allowed(u.host)) return true                       // blokir situs lain
                            if (u.host == "dl.dafont.com" || (u.path ?: "").startsWith("/dl")) {
                                onDownload(u.toString(), view.settings.userAgentString, CookieManager.getInstance().getCookie(u.toString()))
                                return true
                            }
                            return false
                        }
                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            onCanGoBack(view.canGoBack())
                            if (url != null) lastUrl = url
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                    }
                    setDownloadListener { url, ua, _, _, _ ->
                        if (allowed(Uri.parse(url).host)) onDownload(url, ua, CookieManager.getInstance().getCookie(url))
                    }
                    loadUrl(lastUrl)
                    onWebView(this)
                }
            },
            onRelease = { it.destroy(); onWebView(null) },
        )
    }
}
