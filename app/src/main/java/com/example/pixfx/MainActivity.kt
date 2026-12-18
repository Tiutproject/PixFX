package com.example.pixfx

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.pixfx.data.Prefs
import com.example.pixfx.ui.AppTheme
import com.example.pixfx.ui.EditorScreen
import com.example.pixfx.ui.FontsScreen
import com.example.pixfx.ui.HomeScreen
import com.example.pixfx.ui.SettingsDialog

// AppCompatActivity diperlukan agar AppCompatDelegate.setApplicationLocales() (ganti bahasa per-aplikasi) berfungsi.
class MainActivity : AppCompatActivity() {
    private val vm: EditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        setContent {
            var themeMode by rememberSaveable { mutableIntStateOf(prefs.themeMode) }
            var inEditor by rememberSaveable { mutableStateOf(false) }
            var showFonts by rememberSaveable { mutableStateOf(false) }
            var showSettings by rememberSaveable { mutableStateOf(false) }

            AppTheme(themeMode) {
                when {
                    showFonts -> {
                        BackHandler { showFonts = false }
                        FontsScreen(vm) { showFonts = false }
                    }
                    inEditor && vm.currentId != null -> {
                        val back = { vm.closeProject { inEditor = false } }
                        BackHandler { back() }
                        EditorScreen(vm, onBack = { back() }, onOpenFonts = { showFonts = true }, onOpenSettings = { showSettings = true })
                    }
                    else -> HomeScreen(vm, onOpenEditor = { inEditor = true }, onSettings = { showSettings = true })
                }
                if (showSettings) {
                    SettingsDialog(themeMode, onTheme = { themeMode = it; prefs.themeMode = it }) { showSettings = false }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        vm.saveNow()   // simpan otomatis saat aplikasi ke latar belakang
    }
}
