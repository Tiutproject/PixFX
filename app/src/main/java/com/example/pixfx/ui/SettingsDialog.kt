package com.example.pixfx.ui

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.example.pixfx.R

const val DEVELOPER_NAME = "Tiut"
const val DONATION_URL = "https://sociabuzz.com/nowra"

fun appVersionName(ctx: android.content.Context): String = runCatching {
    val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    "${pi.versionName} (${pi.longVersionCode})"
}.getOrDefault("")

@Composable
fun SettingsDialog(themeMode: Int, onTheme: (Int) -> Unit, onDismiss: () -> Unit) {
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore(',')
    val langs = listOf(
        "" to stringResource(R.string.language_system),
        "en" to "English",
        "id" to "Bahasa Indonesia",
        "es" to "Español",
    )
    val themes = listOf(0 to R.string.theme_system, 1 to R.string.theme_light, 2 to R.string.theme_dark)
    var showAbout by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        title = {
            Column {
                Text(stringResource(R.string.settings))
                Text(stringResource(R.string.app_version, appVersionName(LocalContext.current)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleSmall)
                themes.forEach { (mode, label) ->
                    Row(Modifier.fillMaxWidth().clickable { onTheme(mode) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = themeMode == mode, onClick = null)
                        Text(stringResource(label), Modifier.padding(start = 12.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.language), style = MaterialTheme.typography.titleSmall)
                langs.forEach { (tag, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            // Mengganti bahasa akan membuat Activity dibuat ulang otomatis.
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                        }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = current == tag, onClick = null)
                        Text(label, Modifier.padding(start = 12.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .springClick { showAbout = true }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Info, null, Modifier.size(22.dp))
                    Text(stringResource(R.string.about), Modifier.padding(start = 12.dp), fontWeight = FontWeight.SemiBold)
                }
            }
        },
    )
    if (showAbout) AboutDialog { showAbout = false }
}

/** Tentang aplikasi: versi, developer, dan dukungan donasi. */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Image(painterResource(R.drawable.pixfx_logo), "PixFX", Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)))
                Text("PixFX", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                Text(stringResource(R.string.about_tagline), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                AboutRow(stringResource(R.string.about_version), appVersionName(ctx))
                AboutRow(stringResource(R.string.about_developer), DEVELOPER_NAME)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.about_support_title), fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.about_support_msg), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { uri.openUri(DONATION_URL) }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Default.Favorite, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.about_donate), Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
                }
                Text(DONATION_URL.removePrefix("https://"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}
