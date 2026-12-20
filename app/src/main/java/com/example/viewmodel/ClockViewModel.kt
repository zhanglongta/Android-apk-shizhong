package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnnounceFormat
import com.example.data.CachedWeather
import com.example.data.ChimeMode
import com.example.data.CityOption
import com.example.data.ClockDigitColor
import com.example.data.ClockFontStyle
import com.example.data.ClockPreferences
import com.example.data.ClockSettings
import com.example.data.ClockThemeMode
import com.example.data.RotationMode
import com.example.data.TimeSyncClient
import com.example.data.UnlockMethod
import com.example.data.VoicePackOption
import com.example.data.WeatherClient
import com.example.service.ClockBackgroundService
import com.example.util.LunarCalendar
import com.example.util.LunarInfo
import com.example.util.VoiceAnnouncer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

data class ClockTick(
    val hourText: String = "00",
    val minuteText: String = "00",
    val secondText: String = "00",
    val amPmLabel: String = "",
    val dateLabel: String = "",
    val weekdayLabel: String = "",
    val lunarInfo: LunarInfo = LunarCalendar.fromCalendar(Calendar.getInstance()),
    val minuteIndex: Int = 0,
    val rawCalendar: Calendar = Calendar.getInstance(),
)

data class ClockUiState(
    val tick: ClockTick = ClockTick(),
    val settings: ClockSettings = ClockSettings(),
    val weather: CachedWeather? = null,
    val weatherLoading: Boolean = false,
    val weatherError: String? = null,
    val syncingTime: Boolean = false,
    val syncStatusText: String = "未校时",
    val isLocked: Boolean = false,
    val showSettings: Boolean = false,
    val showCityPicker: Boolean = false,
    val showPinSetup: Boolean = false,
    val citySearchResults: List<CityOption> = WeatherClient.PRESET_CITIES,
    val searchingCity: Boolean = false,
    val toastMessage: String? = null,
    val screenPinnedActive: Boolean = false,
)

class ClockViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = ClockPreferences(application)
    private val announcer = VoiceAnnouncer(application)
    private var lastChimeKey: String = ""

    private val _uiState = MutableStateFlow(
        ClockUiState(
            settings = prefs.loadSettings(),
            weather = prefs.loadWeather(),
            syncStatusText = formatInitialSyncStatus(prefs.loadSettings()),
        )
    )
    val uiState: StateFlow<ClockUiState> = _uiState.asStateFlow()

    init {
        startClockTicker()
        val initial = _uiState.value.settings
        if (initial.autoTimeSync) {
            syncTimeNow(silent = true)
        }
        refreshWeather(silent = true)
        if (initial.backgroundRunning) {
            runCatching { ClockBackgroundService.start(application) }
        }
    }

    private fun formatInitialSyncStatus(s: ClockSettings): String {
        if (!s.autoTimeSync) return "自动校时已关"
        if (s.lastSyncMillis == 0L) return "待校时"
        val sign = if (s.timeOffsetMs >= 0) "+" else ""
        return "已校时 (${sign}${s.timeOffsetMs}ms)"
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                val settings = _uiState.value.settings
                val effectiveOffset = if (settings.autoTimeSync) settings.timeOffsetMs else 0L
                val nowMs = System.currentTimeMillis() + effectiveOffset
                val cal = Calendar.getInstance().apply { timeInMillis = nowMs }

                val hour24 = cal.get(Calendar.HOUR_OF_DAY)
                val minute = cal.get(Calendar.MINUTE)
                val second = cal.get(Calendar.SECOND)
                val displayHour = if (settings.is24Hour) {
                    hour24
                } else {
                    when {
                        hour24 == 0 -> 12
                        hour24 > 12 -> hour24 - 12
                        else -> hour24
                    }
                }
                val amPm = if (settings.is24Hour) {
                    ""
                } else if (hour24 < 12) "上午" else "下午"

                val month = cal.get(Calendar.MONTH) + 1
                val day = cal.get(Calendar.DAY_OF_MONTH)
                val year = cal.get(Calendar.YEAR)

                val tick = ClockTick(
                    hourText = displayHour.toString().padStart(2, '0'),
                    minuteText = minute.toString().padStart(2, '0'),
                    secondText = second.toString().padStart(2, '0'),
                    amPmLabel = amPm,
                    dateLabel = "${year}年${month}月${day}日",
                    weekdayLabel = LunarCalendar.weekdayName(cal),
                    lunarInfo = LunarCalendar.fromCalendar(cal),
                    minuteIndex = hour24 * 60 + minute,
                    rawCalendar = cal,
                )

                _uiState.update { it.copy(tick = tick) }

                // Foreground voice chime trigger (when background service is not running to avoid double speak)
                if (!settings.backgroundRunning && second <= 2) {
                    checkVoiceChime(cal, settings)
                }

                // Periodically refresh weather every 30 minutes & re-sync NTP every 6 hours
                if (second == 0 && minute % 30 == 0) {
                    val lastWeather = _uiState.value.weather?.updatedAtMillis ?: 0L
                    if (System.currentTimeMillis() - lastWeather > 25 * 60_000L) {
                        refreshWeather(silent = true)
                    }
                    if (settings.autoTimeSync &&
                        System.currentTimeMillis() - settings.lastSyncMillis > 6 * 3600_000L
                    ) {
                        syncTimeNow(silent = true)
                    }
                }

                // Sleep precisely until next whole second tick for silky smooth zero-drift display
                val elapsedMod = (System.currentTimeMillis() + effectiveOffset) % 1000L
                val sleepMs = (1000L - elapsedMod).coerceIn(50L, 1050L)
                delay(sleepMs)
            }
        }
    }

    private fun checkVoiceChime(cal: Calendar, settings: ClockSettings) {
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val inWindow = settings.isWithinChimeWindow(hour, minute)
        val shouldChime = inWindow && when (settings.chimeMode) {
            ChimeMode.OFF -> false
            ChimeMode.HOURLY -> minute == 0
            ChimeMode.HALF_HOUR -> minute == 0 || minute == 30
        }
        val key = "${cal.get(Calendar.DAY_OF_YEAR)}-$hour-$minute"
        if (shouldChime && key != lastChimeKey) {
            lastChimeKey = key
            announcer.announceTime(
                calendar = cal,
                weather = _uiState.value.weather,
                voicePack = settings.voicePack,
                announceFormat = settings.announceFormat,
                speechRate = settings.speechRate,
            )
        }
    }

    fun speakNow() {
        val state = _uiState.value
        val result = announcer.announceTime(
            calendar = state.tick.rawCalendar,
            weather = state.weather,
            voicePack = state.settings.voicePack,
            announceFormat = state.settings.announceFormat,
            speechRate = state.settings.speechRate,
        )
        val notice = result.statusNotice
        if (notice != null) {
            showToast(notice)
        } else {
            showToast("正在报时：${result.spokenText}")
        }
    }

    fun syncTimeNow(silent: Boolean = false) {
        if (_uiState.value.syncingTime) return
        viewModelScope.launch {
            _uiState.update { it.copy(syncingTime = true, syncStatusText = "校时中…") }
            val result = TimeSyncClient.sync()
            result.onSuccess { res ->
                val updated = _uiState.value.settings.copy(
                    autoTimeSync = true,
                    timeOffsetMs = res.offsetMs,
                    lastSyncMillis = res.syncedAtMillis,
                )
                prefs.saveSettings(updated)
                val sign = if (res.offsetMs >= 0) "+" else ""
                _uiState.update {
                    it.copy(
                        settings = updated,
                        syncingTime = false,
                        syncStatusText = "${res.source} (${sign}${res.offsetMs}ms)",
                    )
                }
                if (!silent) showToast("校时完成，误差 ${sign}${res.offsetMs}ms")
            }.onFailure {
                _uiState.update {
                    it.copy(
                        syncingTime = false,
                        syncStatusText = "校时失败（离线）",
                    )
                }
                if (!silent) showToast("无法连接校时服务器，当前使用系统时间")
            }
        }
    }

    fun refreshWeather(silent: Boolean = false) {
        if (_uiState.value.weatherLoading) return
        val s = _uiState.value.settings
        viewModelScope.launch {
            _uiState.update { it.copy(weatherLoading = true, weatherError = null) }
            val targetCoords = if (s.useAutoLocation) {
                WeatherClient.getLastKnownLocation(getApplication())
            } else null

            val lat = targetCoords?.first ?: s.cityLat
            val lon = targetCoords?.second ?: s.cityLon
            val label = if (targetCoords != null) "当前位置" else s.cityName

            WeatherClient.fetchWeather(label, lat, lon)
                .onSuccess { w ->
                    prefs.saveWeather(w)
                    _uiState.update {
                        it.copy(weather = w, weatherLoading = false, weatherError = null)
                    }
                    if (!silent) showToast("${w.cityName}天气已更新：${w.conditionText} ${w.tempC}°C")
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(weatherLoading = false, weatherError = err.message)
                    }
                    if (!silent) showToast(err.message ?: "天气更新失败")
                }
        }
    }

    fun searchCities(query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(searchingCity = true) }
            val res = WeatherClient.searchCity(query)
            res.onSuccess { list ->
                _uiState.update { it.copy(citySearchResults = list, searchingCity = false) }
            }.onFailure {
                _uiState.update { it.copy(searchingCity = false) }
            }
        }
    }

    fun selectCity(city: CityOption) {
        updateSettings {
            it.copy(
                cityName = city.name,
                cityLat = city.lat,
                cityLon = city.lon,
                useAutoLocation = false,
            )
        }
        setCityPickerVisible(false)
        refreshWeather(silent = false)
    }

    fun enableAutoLocationWeather() {
        val loc = WeatherClient.getLastKnownLocation(getApplication())
        if (loc == null) {
            showToast("未获取到定位信息，可手动选择城市")
            return
        }
        updateSettings {
            it.copy(
                cityName = "当前位置",
                cityLat = loc.first,
                cityLon = loc.second,
                useAutoLocation = true,
            )
        }
        setCityPickerVisible(false)
        refreshWeather(silent = false)
    }

    fun toggleAutoTimeSync(enabled: Boolean) {
        updateSettings { it.copy(autoTimeSync = enabled) }
        if (enabled) {
            syncTimeNow(silent = false)
        } else {
            _uiState.update { it.copy(syncStatusText = "自动校时已关") }
            showToast("已切换为系统本地时间")
        }
    }

    fun toggleKeepScreenOn() {
        val next = !_uiState.value.settings.keepScreenOn
        updateSettings { it.copy(keepScreenOn = next) }
        showToast(if (next) "已开启屏幕常亮" else "已关闭屏幕常亮")
    }

    fun cycleRotationMode() {
        val next = when (_uiState.value.settings.rotationMode) {
            RotationMode.AUTO -> RotationMode.LANDSCAPE
            RotationMode.LANDSCAPE -> RotationMode.PORTRAIT
            RotationMode.PORTRAIT -> RotationMode.AUTO
        }
        updateSettings { it.copy(rotationMode = next) }
        showToast("屏幕方向：${next.label}")
    }

    fun setRotationMode(mode: RotationMode) {
        updateSettings { it.copy(rotationMode = mode) }
    }

    fun setChimeMode(mode: ChimeMode) {
        updateSettings { it.copy(chimeMode = mode) }
        showToast("语音报时：${mode.label}")
    }

    fun setVoicePack(pack: VoicePackOption) {
        updateSettings { it.copy(voicePack = pack) }
        showToast("已切换语音包：${pack.label}")
    }

    fun setAnnounceFormat(format: AnnounceFormat) {
        updateSettings { it.copy(announceFormat = format) }
        showToast("播报格式：${format.label}")
    }

    fun setSpeechRate(rate: Float) {
        updateSettings { it.copy(speechRate = rate.coerceIn(0.75f, 1.5f)) }
    }

    fun setQuietHours(enabled: Boolean) {
        updateSettings { it.copy(quietHoursEnabled = enabled) }
    }

    fun setChimeStartHour(hour: Int) {
        updateSettings { it.copy(chimeStartHour = hour.coerceIn(0, 23), quietHoursEnabled = true) }
    }

    fun setChimeEndHour(hour: Int) {
        updateSettings { it.copy(chimeEndHour = hour.coerceIn(0, 23), quietHoursEnabled = true) }
    }

    fun setChimeWindow(startHour: Int, endHour: Int) {
        updateSettings {
            it.copy(
                chimeStartHour = startHour.coerceIn(0, 23),
                chimeEndHour = endHour.coerceIn(0, 23),
                quietHoursEnabled = true,
            )
        }
        val label = String.format("%02d:00–%02d:00", startHour.coerceIn(0, 23), endHour.coerceIn(0, 23))
        showToast("已设置报时时段：$label")
    }

    fun set24Hour(enabled: Boolean) {
        updateSettings { it.copy(is24Hour = enabled) }
    }

    fun setShowSeconds(enabled: Boolean) {
        updateSettings { it.copy(showSeconds = enabled) }
    }

    fun setDimMode(enabled: Boolean) {
        updateSettings { it.copy(dimMode = enabled) }
        showToast(if (enabled) "夜间微光模式已开启（防烧屏偏移）" else "已恢复标准亮度")
    }

    fun setFullscreenMode(enabled: Boolean) {
        updateSettings { it.copy(fullscreenMode = enabled) }
        showToast(if (enabled) "已开启全屏（隐藏系统状态栏）" else "已恢复显示系统状态栏")
    }

    fun setThemeMode(mode: ClockThemeMode) {
        updateSettings { it.copy(themeMode = mode) }
    }

    fun setFontStyle(style: ClockFontStyle) {
        updateSettings { it.copy(fontStyle = style) }
    }

    fun setFontSizeScale(scale: Float) {
        updateSettings { it.copy(fontSizeScale = scale.coerceIn(0.7f, 1.35f)) }
    }

    fun setDigitColor(color: ClockDigitColor) {
        updateSettings { it.copy(digitColor = color) }
    }

    fun setBackgroundRunning(enabled: Boolean) {
        updateSettings { it.copy(backgroundRunning = enabled) }
        val ctx = getApplication<Application>()
        if (enabled) {
            runCatching {
                ClockBackgroundService.start(ctx)
                showToast("后台运行已开启（通知栏常驻）")
            }.onFailure {
                updateSettings { it.copy(backgroundRunning = false) }
                showToast("无法启动后台服务")
            }
        } else {
            ClockBackgroundService.stop(ctx)
            showToast("已停止后台运行")
        }
    }

    fun setAutoStartOnBoot(enabled: Boolean) {
        updateSettings { it.copy(autoStartOnBoot = enabled) }
        showToast(
            if (enabled) "已开启开机自启（部分新系统需在系统设置允许自启/后台弹出）"
            else "已关闭开机自启",
        )
    }

    fun setShowOnLockScreen(enabled: Boolean) {
        updateSettings { it.copy(showOnLockScreen = enabled) }
        showToast(
            if (enabled) "已开启锁屏上显示（不解锁也能当床头钟）"
            else "已关闭锁屏上显示",
        )
    }

    fun setBlockVolumeKeysWhenLocked(enabled: Boolean) {
        updateSettings { it.copy(blockVolumeKeysWhenLocked = enabled) }
    }

    fun setUnlockMethod(method: UnlockMethod) {
        if (method == UnlockMethod.PIN && _uiState.value.settings.unlockPin.length != 4) {
            _uiState.update { it.copy(showPinSetup = true) }
        } else {
            updateSettings { it.copy(unlockMethod = method) }
        }
    }

    fun openPinSetup() {
        _uiState.update { it.copy(showPinSetup = true) }
    }

    fun saveUnlockPin(pin: String) {
        if (pin.length == 4 && pin.all { it.isDigit() }) {
            updateSettings { it.copy(unlockPin = pin, unlockMethod = UnlockMethod.PIN) }
            _uiState.update { it.copy(showPinSetup = false) }
            showToast("已设置 4 位解锁密码")
        }
    }

    fun dismissPinSetup() {
        _uiState.update { it.copy(showPinSetup = false) }
    }

    fun setLocked(locked: Boolean) {
        _uiState.update { it.copy(isLocked = locked, showSettings = if (locked) false else it.showSettings) }
        if (locked) {
            showToast("已锁定显示，不解锁无法退出")
        } else {
            showToast("已解除锁定")
        }
    }

    fun setScreenPinnedActive(active: Boolean) {
        _uiState.update { it.copy(screenPinnedActive = active) }
    }

    fun setSettingsVisible(visible: Boolean) {
        _uiState.update { it.copy(showSettings = visible) }
    }

    fun setCityPickerVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                showCityPicker = visible,
                citySearchResults = if (visible) WeatherClient.PRESET_CITIES else it.citySearchResults,
            )
        }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    private fun updateSettings(transform: (ClockSettings) -> ClockSettings) {
        val next = transform(_uiState.value.settings)
        prefs.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
    }

    override fun onCleared() {
        announcer.release()
        super.onCleared()
    }
}
