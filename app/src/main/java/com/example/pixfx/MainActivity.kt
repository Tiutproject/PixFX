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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import com.example.pixfx.data.Prefs
import com.example.pixfx.ui.LocalReducedMotion
import com.example.pixfx.ui.rememberReducedMotion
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
              CompositionLocalProvider(LocalReducedMotion provides rememberReducedMotion()) {
                val screen = when { showFonts -> 2; inEditor && vm.currentId != null -> 1; else -> 0 }
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = { (fadeIn(spring(stiffness = 300f)) + scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.6f, stiffness = 300f))) togetherWith fadeOut(tween(120)) },
                    label = "screen",
                ) { sc ->
                    when (sc) {
                        2 -> {
                            BackHandler { showFonts = false }
                            FontsScreen(vm) { showFonts = false }
                        }
                        1 -> {
                            val back = { vm.closeProject { inEditor = false } }
                            BackHandler { back() }
                            EditorScreen(vm, onBack = { back() }, onOpenFonts = { showFonts = true }, onOpenSettings = { showSettings = true })
                        }
                        else -> HomeScreen(vm, onOpenEditor = { inEditor = true }, onSettings = { showSettings = true })
                    }
                }
                if (showSettings) {
                    SettingsDialog(themeMode, onTheme = { themeMode = it; prefs.themeMode = it }) { showSettings = false }
                }
              }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        vm.saveNow()   // simpan otomatis saat aplikasi ke latar belakang
    }
}
