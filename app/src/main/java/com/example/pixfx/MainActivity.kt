package com.example.pixfx

import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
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
import kotlin.math.abs

// AppCompatActivity diperlukan agar AppCompatDelegate.setApplicationLocales() (ganti bahasa per-aplikasi) berfungsi.
class MainActivity : AppCompatActivity() {
    private val vm: EditorViewModel by viewModels()
    private var controllerMode = ControllerMode.UI
    private var lastUiMove = 0L

    private enum class ControllerMode { UI, CANVAS }

    private fun isController(event: KeyEvent): Boolean =
        event.source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
        event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isController(event) && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_THUMBL -> {
                    controllerMode = if (controllerMode == ControllerMode.UI) ControllerMode.CANVAS else ControllerMode.UI
                    Toast.makeText(this, if (controllerMode == ControllerMode.UI) "Controller: UI" else "Controller: Canvas", Toast.LENGTH_SHORT).show()
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_A -> {
                    if (controllerMode == ControllerMode.CANVAS && vm.currentId != null) {
                        vm.commitLive()
                        return true
                    }
                }
                KeyEvent.KEYCODE_BUTTON_B -> {
                    if (vm.currentId != null) { vm.commitLive(); return true }
                }
                KeyEvent.KEYCODE_BUTTON_X -> {
                    if (vm.currentId != null) { vm.duplicateSelected(); return true }
                }
                KeyEvent.KEYCODE_BUTTON_Y -> {
                    if (vm.currentId != null) { vm.resetTransform(); return true }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val isPad = event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK ||
            event.source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
        if (isPad && event.action == MotionEvent.ACTION_MOVE && vm.currentId != null) {
            val lx = event.getAxisValue(MotionEvent.AXIS_X)
            val ly = event.getAxisValue(MotionEvent.AXIS_Y)
            val rx = event.getAxisValue(MotionEvent.AXIS_RX)
            val ry = event.getAxisValue(MotionEvent.AXIS_RY)
            if (controllerMode == ControllerMode.CANVAS) {
                val dead = 0.18f
                val dx = if (abs(lx) > dead) lx * 12f else 0f
                val dy = if (abs(ly) > dead) ly * 12f else 0f
                val zoom = if (abs(ry) > dead) (1f - ry * 0.012f).coerceIn(0.97f, 1.03f) else 1f
                val rot = if (abs(rx) > dead) rx * 1.5f else 0f
                if (dx != 0f || dy != 0f || zoom != 1f || rot != 0f) {
                    vm.transformSelected(dx, dy, zoom, rot)
                    vm.commitLive()
                    return true
                }
            } else if (abs(lx) > 0.65f || abs(ly) > 0.65f) {
                val now = System.currentTimeMillis()
                if (now - lastUiMove > 240) {
                    lastUiMove = now
                    val code = if (abs(ly) > abs(lx)) {
                        if (ly < 0f) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
                    } else {
                        if (lx < 0f) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
                    }
                    super.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
                    super.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
                }
                return true
            }
        }
        return super.dispatchGenericMotionEvent(event)
    }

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
        vm.saveNow()
    }
}
