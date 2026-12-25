package com.example.pixfx

import android.os.Bundle
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import android.view.Choreographer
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
        val dpad = event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT
        if (dpad && isController(event)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (controllerMode == ControllerMode.CANVAS && vm.currentId != null) {
                    val n = vm.state.docW * 0.005f
                    val dx = when (event.keyCode) { KeyEvent.KEYCODE_DPAD_LEFT -> -n; KeyEvent.KEYCODE_DPAD_RIGHT -> n; else -> 0f }
                    val dy = when (event.keyCode) { KeyEvent.KEYCODE_DPAD_UP -> -n; KeyEvent.KEYCODE_DPAD_DOWN -> n; else -> 0f }
                    vm.transformSelected(dx, dy, 1f, 0f)
                    vm.commitLive()
                } else navigate(event.keyCode)
            }
            return true
        }
        if (isController(event) && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_THUMBL -> {
                    controllerMode = if (controllerMode == ControllerMode.UI) ControllerMode.CANVAS else ControllerMode.UI
                    Toast.makeText(this, if (controllerMode == ControllerMode.UI) "Controller: UI" else "Controller: Canvas", Toast.LENGTH_SHORT).show()
                    return true
                }
                // PS Cross: activate the currently focused Compose control in UI mode.
                KeyEvent.KEYCODE_BUTTON_A -> {
                    if (controllerMode == ControllerMode.CANVAS && vm.currentId != null) vm.commitLive()
                    else dispatchControllerKey(KeyEvent.KEYCODE_DPAD_CENTER)
                    return true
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
                KeyEvent.KEYCODE_BUTTON_L1 -> {
                    if (vm.currentId != null) { vm.selectAdjacentLayer(-1); return true }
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

    private var moveX = 0f
    private var moveY = 0f
    private var turn = 0f
    private var zoomAxis = 0f
    private var looping = false
    private var lastFrame = 0L

    private var focusManager: FocusManager? = null
    private var navCode = 0
    private var nextNav = 0L

    /** Pindahkan fokus Compose langsung. Keluar dari mode sentuh dulu, kalau tidak tombol tidak bisa difokus. */
    private fun navigate(code: Int) {
        val root = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) ?: return
        if (root.isInTouchMode || !root.hasFocus()) root.requestFocusFromTouch()
        val direction = when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> FocusDirection.Up
            KeyEvent.KEYCODE_DPAD_DOWN -> FocusDirection.Down
            KeyEvent.KEYCODE_DPAD_LEFT -> FocusDirection.Left
            else -> FocusDirection.Right
        }
        val fm = focusManager ?: return
        if (!fm.moveFocus(direction)) {
            // Belum ada fokus / tidak ada tetangga di arah itu: pakai urutan berikutnya.
            val back = direction == FocusDirection.Up || direction == FocusDirection.Left
            fm.moveFocus(if (back) FocusDirection.Previous else FocusDirection.Next)
        }
    }

    private fun deadZone(v: Float) = if (abs(v) < 0.20f) 0f else v

    /** Berjalan tiap frame selama analog ditahan, karena MotionEvent hanya datang saat nilai berubah. */
    private val stickLoop = object : Choreographer.FrameCallback {
        override fun doFrame(time: Long) {
            val step = if (lastFrame == 0L) 1f else ((time - lastFrame) / 16_666_667f).coerceIn(0f, 3f)
            lastFrame = time
            if (navCode != 0 && SystemClock.uptimeMillis() >= nextNav) {
                navigate(navCode)
                nextNav = SystemClock.uptimeMillis() + 220
            }
            val active = navCode != 0 || vm.currentId != null && (moveX != 0f || moveY != 0f || turn != 0f || zoomAxis != 0f)
            if (!active) { stopSticks(); return }
            if (moveX != 0f || moveY != 0f || turn != 0f) {
                val speed = vm.state.docW * 0.006f * step
                vm.transformSelected(moveX * speed, moveY * speed, 1f, turn * 2f * step)
            }
            if (zoomAxis != 0f) vm.controllerZoom *= 1f - zoomAxis * 0.02f * step
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun stopSticks() {
        if (!looping) return
        looping = false
        navCode = 0
        Choreographer.getInstance().removeFrameCallback(stickLoop)
        vm.commitLive() // satu gerakan analog = satu langkah undo
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val isPad = event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
        if (isPad && event.action == MotionEvent.ACTION_MOVE) {
            val lx = event.getAxisValue(MotionEvent.AXIS_X)
            val ly = event.getAxisValue(MotionEvent.AXIS_Y)
            val hx = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            // Analog kanan: Z/RZ; RX/RY hanya dipakai bila perangkat tidak punya Z/RZ
            // (pada DS4, RX/RY bisa berarti L2/R2).
            val hasZ = event.device?.getMotionRange(MotionEvent.AXIS_Z) != null &&
                event.device?.getMotionRange(MotionEvent.AXIS_RZ) != null
            val rx = event.getAxisValue(if (hasZ) MotionEvent.AXIS_Z else MotionEvent.AXIS_RX)
            val ry = event.getAxisValue(if (hasZ) MotionEvent.AXIS_RZ else MotionEvent.AXIS_RY)

            val canvas = controllerMode == ControllerMode.CANVAS && vm.currentId != null
            moveX = if (canvas) deadZone(if (hx != 0f) hx * 0.35f else lx) else 0f
            moveY = if (canvas) deadZone(if (hy != 0f) hy * 0.35f else ly) else 0f
            turn = if (canvas && abs(rx) > abs(ry)) deadZone(rx) else 0f
            zoomAxis = if (vm.currentId != null && abs(ry) >= abs(rx)) deadZone(ry) else 0f

            val navX = if (abs(hx) > 0.5f) hx else lx
            val navY = if (abs(hy) > 0.5f) hy else ly
            val code = when {
                canvas || (abs(navX) <= 0.5f && abs(navY) <= 0.5f) -> 0
                abs(navY) > abs(navX) -> if (navY < 0f) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
                else -> if (navX < 0f) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            }
            if (code != navCode) {
                navCode = code
                if (code != 0) {
                    navigate(code)
                    nextNav = SystemClock.uptimeMillis() + 400
                }
            }

            if (navCode != 0 || moveX != 0f || moveY != 0f || turn != 0f || zoomAxis != 0f) {
                if (!looping) {
                    looping = true
                    lastFrame = 0L
                    Choreographer.getInstance().postFrameCallback(stickLoop)
                }
            } else stopSticks()
            // Selalu konsumsi agar sistem tidak membuat tombol D-pad tambahan (gerak dobel).
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        setContent {
            focusManager = LocalFocusManager.current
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
        stopSticks()
        vm.saveNow()
    }
}
