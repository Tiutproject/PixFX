package com.example.pixfx.ui

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.example.pixfx.R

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

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        title = {
            Column {
                Text(stringResource(R.string.settings))
                Text(stringResource(R.string.app_version, appVersionName(androidx.compose.ui.platform.LocalContext.current)),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            }
        },
    )
}
