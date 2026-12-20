package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.ChimeMode
import com.example.data.ClockDigitColor
import com.example.data.ClockFontStyle
import com.example.ui.components.BigClockDigits
import com.example.ui.components.CityPickerDialog
import com.example.ui.components.DateLunarBlock
import com.example.ui.components.LockOverlay
import com.example.ui.components.PinEntryDialog
import com.example.ui.components.SettingsSheet
import com.example.ui.components.StatusBadgeRow
import com.example.ui.components.WeatherCard
import com.example.ui.theme.LocalClockPalette
import com.example.viewmodel.ClockUiState
import com.example.viewmodel.ClockViewModel
import kotlinx.coroutines.delay

@Composable
fun ClockScreen(
    uiState: ClockUiState,
    viewModel: ClockViewModel,
    onRequestScreenPin: (Boolean) -> Unit,
    onBlockedBack: () -> Unit,
) {
    val palette = LocalClockPalette.current
    val context = LocalContext.current
    val s = uiState.settings

    // Runtime permission launchers (Android 6+ location, Android 13+ notifications)
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.enableAutoLocationWeather()
        } else {
            viewModel.setCityPickerVisible(true)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.setBackgroundRunning(true)
    }

    // Subtle anti-burn-in drift when dim night mode is enabled
    val driftX = if (s.dimMode) ((uiState.tick.minuteIndex % 5) - 2) * 3 else 0
    val driftY = if (s.dimMode) (((uiState.tick.minuteIndex / 5) % 5) - 2) * 3 else 0
    val contentAlpha = if (s.dimMode) 0.58f else 1f

    // Auto-dismiss transient toast banner
    LaunchedEffect(uiState.toastMessage) {
        if (uiState.toastMessage != null) {
            delay(2400)
            viewModel.consumeToast()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .drawBehind {
                if (!s.dimMode) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(palette.glow, Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.52f),
                            radius = size.maxDimension * 0.65f,
                        )
                    )
                }
            },
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .alpha(contentAlpha)
                .offset { IntOffset(driftX, driftY) },
        ) {
            val isLandscape = maxWidth > maxHeight
            val availableWidth = maxWidth.value
            val availableHeight = maxHeight.value

            if (isLandscape) {
                LandscapeClockLayout(
                    uiState = uiState,
                    availableWidth = availableWidth,
                    availableHeight = availableHeight,
                    onSyncTap = { viewModel.syncTimeNow(silent = false) },
                    onRefreshWeather = { viewModel.refreshWeather(silent = false) },
                    onCityClick = { viewModel.setCityPickerVisible(true) },
                )
            } else {
                PortraitClockLayout(
                    uiState = uiState,
                    availableWidth = availableWidth,
                    onSyncTap = { viewModel.syncTimeNow(silent = false) },
                    onRefreshWeather = { viewModel.refreshWeather(silent = false) },
                    onCityClick = { viewModel.setCityPickerVisible(true) },
                )
            }

            // Minimal top-right Settings icon (hidden while locked)
            if (!uiState.isLocked) {
                IconButton(
                    onClick = { viewModel.setSettingsVisible(true) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .testTag("action_settings"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "打开设置",
                        tint = palette.secondaryText.copy(alpha = 0.85f),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        // Transient floating toast pill
        AnimatedVisibility(
            visible = uiState.toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.surfaceAlt.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.4f)),
            ) {
                Text(
                    text = uiState.toastMessage.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.primaryText,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        // Tamper-resistant full-screen lock overlay
        if (uiState.isLocked) {
            LockOverlay(
                unlockMethod = s.unlockMethod,
                expectedPin = s.unlockPin,
                screenPinnedActive = uiState.screenPinnedActive,
                onUnlock = {
                    if (uiState.screenPinnedActive) {
                        onRequestScreenPin(false)
                    }
                    viewModel.setLocked(false)
                },
                onRequestScreenPin = onRequestScreenPin,
                onBlockedBack = onBlockedBack,
            )
        }
    }

    // Settings Bottom Sheet (contains chime, keep-awake, rotation, fullscreen, lock, etc.)
    if (uiState.showSettings && !uiState.isLocked) {
        SettingsSheet(
            settings = s,
            syncStatusText = uiState.syncStatusText,
            syncingTime = uiState.syncingTime,
            weatherLoading = uiState.weatherLoading,
            onDismiss = { viewModel.setSettingsVisible(false) },
            onLockNow = {
                viewModel.setSettingsVisible(false)
                viewModel.setLocked(true)
            },
            onFullscreenChange = viewModel::setFullscreenMode,
            onThemeChange = viewModel::setThemeMode,
            onFontStyleChange = viewModel::setFontStyle,
            onFontSizeScaleChange = viewModel::setFontSizeScale,
            onDigitColorChange = viewModel::setDigitColor,
            on24HourChange = viewModel::set24Hour,
            onShowSecondsChange = viewModel::setShowSeconds,
            onDimModeChange = viewModel::setDimMode,
            onChimeModeChange = viewModel::setChimeMode,
            onVoicePackChange = viewModel::setVoicePack,
            onAnnounceFormatChange = viewModel::setAnnounceFormat,
            onSpeechRateChange = viewModel::setSpeechRate,
            onQuietHoursChange = viewModel::setQuietHours,
            onChimeStartHourChange = viewModel::setChimeStartHour,
            onChimeEndHourChange = viewModel::setChimeEndHour,
            onChimeWindowPreset = viewModel::setChimeWindow,
            onSpeakNow = viewModel::speakNow,
            onAutoSyncChange = viewModel::toggleAutoTimeSync,
            onSyncNow = { viewModel.syncTimeNow(silent = false) },
            onKeepScreenOnChange = { enabled ->
                if (enabled != s.keepScreenOn) viewModel.toggleKeepScreenOn()
            },
            onBackgroundChange = { enabled ->
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        viewModel.setBackgroundRunning(true)
                    } else {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                } else {
                    viewModel.setBackgroundRunning(enabled)
                }
            },
            onAutoStartBootChange = viewModel::setAutoStartOnBoot,
            onShowOnLockScreenChange = viewModel::setShowOnLockScreen,
            onRotationChange = viewModel::setRotationMode,
            onBlockVolumeChange = viewModel::setBlockVolumeKeysWhenLocked,
            onUnlockMethodChange = viewModel::setUnlockMethod,
            onResetPin = viewModel::openPinSetup,
            onOpenCityPicker = { viewModel.setCityPickerVisible(true) },
            onRefreshWeather = { viewModel.refreshWeather(silent = false) },
        )
    }

    // City Picker Dialog
    if (uiState.showCityPicker) {
        CityPickerDialog(
            results = uiState.citySearchResults,
            searching = uiState.searchingCity,
            onSearch = viewModel::searchCities,
            onSelectCity = viewModel::selectCity,
            onAutoLocate = {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    viewModel.enableAutoLocationWeather()
                } else {
                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            },
            onDismiss = { viewModel.setCityPickerVisible(false) },
        )
    }

    // 4-Digit PIN Setup Dialog
    if (uiState.showPinSetup) {
        PinEntryDialog(
            title = "设置 4 位解锁密码",
            subtitle = "锁定显示后需输入此密码才能退出",
            expectedPin = null,
            onDismiss = viewModel::dismissPinSetup,
            onPinConfirmed = viewModel::saveUnlockPin,
        )
    }
}

@Composable
private fun PortraitClockLayout(
    uiState: ClockUiState,
    availableWidth: Float,
    onSyncTap: () -> Unit,
    onRefreshWeather: () -> Unit,
    onCityClick: () -> Unit,
) {
    val palette = LocalClockPalette.current
    val s = uiState.settings
    val styleFactor = if (s.fontStyle == ClockFontStyle.TECH) 0.84f else if (s.fontStyle == ClockFontStyle.CONDENSED) 1.08f else 1.0f
    val baseDigit = if (s.showSeconds) {
        (availableWidth * 0.21f).coerceIn(60f, 118f)
    } else {
        (availableWidth * 0.255f).coerceIn(72f, 140f)
    }
    val digitSp = (baseDigit * s.fontSizeScale * styleFactor).coerceIn(44f, 168f).sp
    val secSp = (digitSp.value * 0.42f).sp
    val digitColor = if (s.digitColor == ClockDigitColor.THEME_DEFAULT) palette.primaryText else Color(s.digitColor.argb)
    val accentColor = if (s.digitColor == ClockDigitColor.THEME_DEFAULT) palette.accent else digitColor.copy(alpha = 0.82f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top status strip with right inset so it clears the top-right settings icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 44.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusBadgeRow(
                syncStatusText = uiState.syncStatusText,
                syncing = uiState.syncingTime,
                keepScreenOn = s.keepScreenOn,
                backgroundRunning = s.backgroundRunning,
                autoTimeSync = s.autoTimeSync,
                chimeEnabled = s.chimeMode != ChimeMode.OFF,
                onSyncTap = onSyncTap,
            )
        }

        // Center hero clock + date/lunar + weather
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DateLunarBlock(
                tick = uiState.tick,
                centered = true,
            )

            Spacer(Modifier.height(20.dp))

            BigClockDigits(
                tick = uiState.tick,
                showSeconds = s.showSeconds,
                digitSize = digitSp,
                secondarySize = secSp,
                fontStyle = s.fontStyle,
                digitColor = digitColor,
                accentColor = accentColor,
            )

            Spacer(Modifier.height(22.dp))
            HorizontalDivider(
                modifier = Modifier.width(64.dp),
                thickness = 1.dp,
                color = palette.outline,
            )
            Spacer(Modifier.height(22.dp))

            WeatherCard(
                weather = uiState.weather,
                cityName = s.cityName,
                loading = uiState.weatherLoading,
                error = uiState.weatherError,
                compact = false,
                onRefreshClick = onRefreshWeather,
                onCityClick = onCityClick,
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun LandscapeClockLayout(
    uiState: ClockUiState,
    availableWidth: Float,
    availableHeight: Float,
    onSyncTap: () -> Unit,
    onRefreshWeather: () -> Unit,
    onCityClick: () -> Unit,
) {
    val palette = LocalClockPalette.current
    val s = uiState.settings
    val styleFactor = if (s.fontStyle == ClockFontStyle.TECH) 0.84f else if (s.fontStyle == ClockFontStyle.CONDENSED) 1.08f else 1.0f

    // Full-width hero digits strictly centered vertically & horizontally
    val baseDigit = if (s.showSeconds) {
        minOf(availableWidth * 0.21f, availableHeight * 0.50f).coerceIn(64f, 180f)
    } else {
        minOf(availableWidth * 0.26f, availableHeight * 0.56f).coerceIn(76f, 204f)
    }
    val digitSp = (baseDigit * s.fontSizeScale * styleFactor).coerceIn(48f, 240f).sp
    val secSp = (digitSp.value * 0.4f).sp
    val digitColor = if (s.digitColor == ClockDigitColor.THEME_DEFAULT) palette.primaryText else Color(s.digitColor.argb)
    val accentColor = if (s.digitColor == ClockDigitColor.THEME_DEFAULT) palette.accent else digitColor.copy(alpha = 0.82f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 14.dp),
    ) {
        // Top band: Date & Lunar + Weather right above the clock (cleared from top-right settings icon)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(end = 48.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DateLunarBlock(
                tick = uiState.tick,
                centered = false,
                modifier = Modifier.weight(1.25f),
            )
            Spacer(Modifier.width(16.dp))
            WeatherCard(
                weather = uiState.weather,
                cityName = s.cityName,
                loading = uiState.weatherLoading,
                error = uiState.weatherError,
                compact = true,
                onRefreshClick = onRefreshWeather,
                onCityClick = onCityClick,
                modifier = Modifier.weight(1f),
            )
        }

        // Main hero band: Giant digital clock strictly centered both vertically and horizontally
        BigClockDigits(
            tick = uiState.tick,
            showSeconds = s.showSeconds,
            digitSize = digitSp,
            secondarySize = secSp,
            fontStyle = s.fontStyle,
            digitColor = digitColor,
            accentColor = accentColor,
            modifier = Modifier.align(Alignment.Center),
        )

        // Minimal bottom status pills
        StatusBadgeRow(
            syncStatusText = uiState.syncStatusText,
            syncing = uiState.syncingTime,
            keepScreenOn = s.keepScreenOn,
            backgroundRunning = s.backgroundRunning,
            autoTimeSync = s.autoTimeSync,
            chimeEnabled = s.chimeMode != ChimeMode.OFF,
            onSyncTap = onSyncTap,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp),
        )
    }
}
