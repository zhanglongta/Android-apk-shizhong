package com.example

import android.app.ActivityManager
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.RotationMode
import com.example.ui.ClockScreen
import com.example.ui.theme.LiteClockTheme
import com.example.viewmodel.ClockViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: ClockViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val s = uiState.settings

            // Keep screen awake toggle
            LaunchedEffect(s.keepScreenOn) {
                if (s.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            // Show above lock screen without unlocking (bedside clock mode)
            LaunchedEffect(s.showOnLockScreen) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    setShowWhenLocked(s.showOnLockScreen)
                    setTurnScreenOn(s.showOnLockScreen)
                } else {
                    @Suppress("DEPRECATION")
                    if (s.showOnLockScreen) {
                        window.addFlags(
                            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
                        )
                    } else {
                        window.clearFlags(
                            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
                        )
                    }
                }
            }

            // Dim mode low screen brightness for bedside night-stand
            LaunchedEffect(s.dimMode) {
                val lp = window.attributes
                lp.screenBrightness = if (s.dimMode) 0.08f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
            }

            // Portrait / Landscape auto-rotation or locked orientation
            LaunchedEffect(s.rotationMode) {
                requestedOrientation = when (s.rotationMode) {
                    RotationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    RotationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    RotationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            }

            // Immersive sticky fullscreen when fullscreen switch or display lock is active
            LaunchedEffect(uiState.isLocked, s.fullscreenMode, s.themeMode) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                val darkBg = s.themeMode != com.example.data.ClockThemeMode.WARM_PAPER
                controller.isAppearanceLightStatusBars = !darkBg
                controller.isAppearanceLightNavigationBars = !darkBg

                if (uiState.isLocked || s.fullscreenMode) {
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }

            LiteClockTheme(themeMode = s.themeMode) {
                ClockScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onRequestScreenPin = { enable -> toggleScreenPinning(enable) },
                    onBlockedBack = {
                        // Gently inform user without exiting
                    },
                )
            }
        }
    }

    private fun toggleScreenPinning(enable: Boolean) {
        runCatching {
            if (enable) {
                startLockTask()
                viewModel.setScreenPinnedActive(true)
            } else {
                stopLockTask()
                viewModel.setScreenPinnedActive(false)
            }
        }.onFailure {
            Toast.makeText(this, "当前系统不支持屏幕固定", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        val am = getSystemService(ActivityManager::class.java)
        val pinned = am?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        viewModel.setScreenPinnedActive(pinned)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val state = viewModel.uiState.value
        if (state.isLocked) {
            val shouldBlock = when (keyCode) {
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_MENU,
                KeyEvent.KEYCODE_SEARCH,
                KeyEvent.KEYCODE_CAMERA,
                KeyEvent.KEYCODE_FOCUS -> true
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE -> state.settings.blockVolumeKeysWhenLocked
                else -> false
            }
            if (shouldBlock) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        val state = viewModel.uiState.value
        if (state.isLocked) {
            val shouldBlock = when (keyCode) {
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_MENU,
                KeyEvent.KEYCODE_SEARCH,
                KeyEvent.KEYCODE_CAMERA,
                KeyEvent.KEYCODE_FOCUS -> true
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE -> state.settings.blockVolumeKeysWhenLocked
                else -> false
            }
            if (shouldBlock) return true
        }
        return super.onKeyUp(keyCode, event)
    }
}
