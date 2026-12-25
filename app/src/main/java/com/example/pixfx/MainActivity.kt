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

    private fun isController(event: KeyEvent): Boolean {
        val sources = event.device?.sources ?: event.source
        return sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK ||
            event.keyCode in setOf(
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
                KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
                KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
                KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
                KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
            )
    }

    /** Kirim tombol navigasi sintetis dengan source gamepad agar Compose mengenalinya
     * sebagai input controller, bukan input keyboard biasa. */
    private fun dispatchControllerKey(keyCode: Int) {
        val now = System.currentTimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0).apply {
            source = InputDevice.SOURCE_GAMEPAD
        }
        val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0).apply {
            source = InputDevice.SOURCE_GAMEPAD
        }
        super.dispatchKeyEvent(down)
        super.dispatchKeyEvent(up)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isController(event) && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_THUMBL -> {
                    controllerMode = if (controllerMode == ControllerMode.UI) ControllerMode.CANVAS else ControllerMode.UI
                    Toast.makeText(this, if (controllerMode == ControllerMode.UI) "Controller: UI" else "Controller: Canvas", Toast.LENGTH_SHORT).show()
                    return true
                }
                // PS Cross: activate the currently focused Compose control in UI mode.
                KeyEvent.KEYCODE_BUTTON_A -> {
                    if (vm.currentId != null) {
                        if (controllerMode == ControllerMode.CANVAS) vm.commitLive()
                        else {
                            dispatchControllerKey(KeyEvent.KEYCODE_DPAD_CENTER)
                        }
                        return true
                    }
                }
                // PlayStation Circle = Android BUTTON_B (back/cancel)
                KeyEvent.KEYCODE_BUTTON_B -> {
                    onBackPressedDispatcher.onBackPressed()
                    return true
                }
                // PlayStation Square = Android BUTTON_X (redo)
                // PS Square = Android BUTTON_X -> redo
                KeyEvent.KEYCODE_BUTTON_X -> {
                    if (vm.currentId != null) { vm.redo(); return true }
                }
                // PS Triangle = Android BUTTON_Y -> undo
                KeyEvent.KEYCODE_BUTTON_Y -> {
                    if (vm.currentId != null) { vm.undo(); return true }
                }
                KeyEvent.KEYCODE_BUTTON_R1 -> {
                    if (vm.currentId != null) { vm.selectAdjacentLayer(1); return true }
                }
                KeyEvent.KEYCODE_BUTTON_R2 -> {
                    if (vm.currentId != null) { vm.selectAdjacentLayer(-1); return true }
                }
                KeyEvent.KEYCODE_BUTTON_SELECT -> {
                    if (vm.currentId != null) {
                        vm.saveNow()
                        Toast.makeText(this, "Proyek disimpan", Toast.LENGTH_SHORT).show()
                        return true
                    }
                }
                KeyEvent.KEYCODE_BUTTON_START -> {
                    vm.controllerSettingsRequested = true
                    return true
                }
                // D-pad navigates the real Compose focus tree (tool buttons, panels, layer controls).
                // Do not consume it here: swallowing it made the controller guide appear but do nothing.
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val isPad = event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK ||
            event.source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
        if (isPad && event.action == MotionEvent.ACTION_MOVE && vm.currentId != null) {
            val device = event.device
            val lx = event.getAxisValue(MotionEvent.AXIS_X)
            val ly = event.getAxisValue(MotionEvent.AXIS_Y)
            val hx = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            // DS4 Bluetooth Android reports right stick as RZ/ Z on some ROMs,
            // and RX/RY on others. Prefer whichever axis has the stronger signal.
            val ry = listOf(
                event.getAxisValue(MotionEvent.AXIS_RY),
                event.getAxisValue(MotionEvent.AXIS_RZ),
                event.getAxisValue(MotionEvent.AXIS_Z)
            ).maxByOrNull { abs(it) } ?: 0f
            val dead = 0.20f

            // Left stick emits DPAD focus navigation in UI mode. Canvas mode reserves right stick for zoom.
            val navX = if (abs(lx) > abs(hx)) lx else hx
            val navY = if (abs(ly) > abs(hy)) ly else hy
            if (controllerMode == ControllerMode.UI && (abs(navX) > 0.65f || abs(navY) > 0.65f)) {
                val now = System.currentTimeMillis()
                if (now - lastUiMove > 240) {
                    lastUiMove = now
                    val code = if (abs(navY) > abs(navX)) {
                        if (navY < 0f) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
                    } else {
                        if (navX < 0f) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
                    }
                    dispatchControllerKey(code)
                }
                return true
            }

            // Right stick vertical axis controls workspace canvas zoom, not the selected layer size.
            if (abs(ry) > dead) {
                vm.controllerZoom = (vm.controllerZoom * (1f - ry * 0.018f)).coerceIn(0.2f, 16f)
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
