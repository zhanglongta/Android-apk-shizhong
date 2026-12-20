package com.example.data

import android.content.Context
import android.content.SharedPreferences

enum class RotationMode(val label: String) {
    AUTO("自动横竖"),
    PORTRAIT("锁定竖屏"),
    LANDSCAPE("锁定横屏"),
}

enum class ChimeMode(val label: String) {
    OFF("关闭"),
    HOURLY("整点"),
    HALF_HOUR("半点/整点"),
}

enum class VoicePackOption(val label: String, val desc: String) {
    FEMALE_HOST("女主持人", "温暖端庄播音女声"),
    MALE_HOST("男主持人", "沉稳大气新闻男声"),
    SWEET_FEMALE("甜美女声", "柔和亲切伴睡女声"),
    SUNNY_MALE("阳光男声", "清爽自然活力男声"),
}

enum class AnnounceFormat(val label: String) {
    CONCISE_24H("24小时简洁"),
    FULL_12H("12小时完整"),
}

enum class ClockThemeMode(val label: String) {
    OLED_NIGHT("曜石黑"),
    WARM_PAPER("暖纸白"),
    RETRO_VFD("翠荧绿"),
}

enum class ClockFontStyle(val label: String) {
    SEVEN_SEGMENT("数码管"),
    MONO("等宽"),
    CONDENSED("瘦高"),
    TECH("科技"),
    SERIF("衬线"),
    SYSTEM("跟随系统"),
}

enum class ClockDigitColor(val label: String, val argb: Long) {
    THEME_DEFAULT("默认", 0L),
    PURE_WHITE("纯白", 0xFFF7F5F0L),
    AMBER("暖琥珀", 0xFFFFA94DL),
    VFD_MINT("翠荧绿", 0xFF56F2BAL),
    ICE_BLUE("冰海蓝", 0xFF63D2FFL),
    CORAL_RED("珊瑚红", 0xFFFF6B6BL),
    SOFT_GRAY("柔雾灰", 0xFFB0B7C3L),
}

enum class UnlockMethod(val label: String) {
    LONG_PRESS("长按2秒"),
    PIN("4位密码"),
}

data class ClockSettings(
    val is24Hour: Boolean = true,
    val showSeconds: Boolean = true,
    val keepScreenOn: Boolean = true,
    val fullscreenMode: Boolean = true,
    val backgroundRunning: Boolean = false,
    val autoStartOnBoot: Boolean = false,
    val showOnLockScreen: Boolean = true,
    val rotationMode: RotationMode = RotationMode.LANDSCAPE,
    val autoTimeSync: Boolean = true,
    val timeOffsetMs: Long = 0L,
    val lastSyncMillis: Long = 0L,
    val chimeMode: ChimeMode = ChimeMode.HOURLY,
    val voicePack: VoicePackOption = VoicePackOption.FEMALE_HOST,
    val announceFormat: AnnounceFormat = AnnounceFormat.CONCISE_24H,
    val quietHoursEnabled: Boolean = true,
    val chimeStartHour: Int = 7,
    val chimeEndHour: Int = 22,
    val speechRate: Float = 1.0f,
    val themeMode: ClockThemeMode = ClockThemeMode.OLED_NIGHT,
    val fontStyle: ClockFontStyle = ClockFontStyle.SEVEN_SEGMENT,
    val fontSizeScale: Float = 1.0f,
    val digitColor: ClockDigitColor = ClockDigitColor.THEME_DEFAULT,
    val dimMode: Boolean = false,
    val blockVolumeKeysWhenLocked: Boolean = true,
    val unlockMethod: UnlockMethod = UnlockMethod.LONG_PRESS,
    val unlockPin: String = "",
    val cityName: String = "北京",
    val cityLat: Double = 39.9042,
    val cityLon: Double = 116.4074,
    val useAutoLocation: Boolean = false,
) {
    fun isWithinChimeWindow(hour: Int, minute: Int): Boolean {
        if (!quietHoursEnabled) return true
        val start = chimeStartHour.coerceIn(0, 23)
        val end = chimeEndHour.coerceIn(0, 23)
        return if (start <= end) {
            (hour in start until end) || (hour == end && minute == 0)
        } else {
            hour >= start || hour < end || (hour == end && minute == 0)
        }
    }
}

data class CachedWeather(
    val cityName: String,
    val tempC: Int,
    val tempMinC: Int,
    val tempMaxC: Int,
    val humidity: Int,
    val windKmh: Int,
    val weatherCode: Int,
    val conditionText: String,
    val updatedAtMillis: Long,
)

/**
 * Lightweight SharedPreferences storage for clock settings & cached weather.
 * Zero DataStore/Room overhead to keep APK size minimal.
 */
class ClockPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): ClockSettings = ClockSettings(
        is24Hour = prefs.getBoolean(KEY_24H, true),
        showSeconds = prefs.getBoolean(KEY_SHOW_SECONDS, true),
        keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
        fullscreenMode = prefs.getBoolean(KEY_FULLSCREEN, true),
        backgroundRunning = prefs.getBoolean(KEY_BG_RUNNING, false),
        autoStartOnBoot = prefs.getBoolean(KEY_AUTO_START_BOOT, false),
        showOnLockScreen = prefs.getBoolean(KEY_SHOW_ON_LOCK, true),
        rotationMode = runCatching {
            RotationMode.valueOf(prefs.getString(KEY_ROTATION, RotationMode.LANDSCAPE.name)!!)
        }.getOrDefault(RotationMode.LANDSCAPE),
        autoTimeSync = prefs.getBoolean(KEY_AUTO_SYNC, true),
        timeOffsetMs = prefs.getLong(KEY_TIME_OFFSET_MS, 0L),
        lastSyncMillis = prefs.getLong(KEY_LAST_SYNC_MS, 0L),
        chimeMode = runCatching {
            ChimeMode.valueOf(prefs.getString(KEY_CHIME_MODE, ChimeMode.HOURLY.name)!!)
        }.getOrDefault(ChimeMode.HOURLY),
        voicePack = runCatching {
            VoicePackOption.valueOf(prefs.getString(KEY_VOICE_PACK, VoicePackOption.FEMALE_HOST.name)!!)
        }.getOrDefault(VoicePackOption.FEMALE_HOST),
        announceFormat = runCatching {
            AnnounceFormat.valueOf(prefs.getString(KEY_ANNOUNCE_FORMAT, AnnounceFormat.CONCISE_24H.name)!!)
        }.getOrDefault(AnnounceFormat.CONCISE_24H),
        quietHoursEnabled = prefs.getBoolean(KEY_QUIET_HOURS, true),
        chimeStartHour = prefs.getInt(KEY_CHIME_START_HOUR, 7).coerceIn(0, 23),
        chimeEndHour = prefs.getInt(KEY_CHIME_END_HOUR, 22).coerceIn(0, 23),
        speechRate = prefs.getFloat(KEY_SPEECH_RATE, 1.0f).coerceIn(0.75f, 1.5f),
        themeMode = runCatching {
            ClockThemeMode.valueOf(prefs.getString(KEY_THEME, ClockThemeMode.OLED_NIGHT.name)!!)
        }.getOrDefault(ClockThemeMode.OLED_NIGHT),
        fontStyle = runCatching {
            ClockFontStyle.valueOf(prefs.getString(KEY_FONT_STYLE, ClockFontStyle.SEVEN_SEGMENT.name)!!)
        }.getOrDefault(ClockFontStyle.SEVEN_SEGMENT),
        fontSizeScale = prefs.getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.7f, 1.35f),
        digitColor = runCatching {
            ClockDigitColor.valueOf(prefs.getString(KEY_DIGIT_COLOR, ClockDigitColor.THEME_DEFAULT.name)!!)
        }.getOrDefault(ClockDigitColor.THEME_DEFAULT),
        dimMode = prefs.getBoolean(KEY_DIM_MODE, false),
        blockVolumeKeysWhenLocked = prefs.getBoolean(KEY_BLOCK_VOL, true),
        unlockMethod = runCatching {
            UnlockMethod.valueOf(prefs.getString(KEY_UNLOCK_METHOD, UnlockMethod.LONG_PRESS.name)!!)
        }.getOrDefault(UnlockMethod.LONG_PRESS),
        unlockPin = prefs.getString(KEY_UNLOCK_PIN, "") ?: "",
        cityName = prefs.getString(KEY_CITY_NAME, "北京") ?: "北京",
        cityLat = prefs.getString(KEY_CITY_LAT, "39.9042")?.toDoubleOrNull() ?: 39.9042,
        cityLon = prefs.getString(KEY_CITY_LON, "116.4074")?.toDoubleOrNull() ?: 116.4074,
        useAutoLocation = prefs.getBoolean(KEY_USE_AUTO_LOC, false),
    )

    fun saveSettings(s: ClockSettings) {
        prefs.edit()
            .putBoolean(KEY_24H, s.is24Hour)
            .putBoolean(KEY_SHOW_SECONDS, s.showSeconds)
            .putBoolean(KEY_KEEP_SCREEN_ON, s.keepScreenOn)
            .putBoolean(KEY_FULLSCREEN, s.fullscreenMode)
            .putBoolean(KEY_BG_RUNNING, s.backgroundRunning)
            .putBoolean(KEY_AUTO_START_BOOT, s.autoStartOnBoot)
            .putBoolean(KEY_SHOW_ON_LOCK, s.showOnLockScreen)
            .putString(KEY_ROTATION, s.rotationMode.name)
            .putBoolean(KEY_AUTO_SYNC, s.autoTimeSync)
            .putLong(KEY_TIME_OFFSET_MS, s.timeOffsetMs)
            .putLong(KEY_LAST_SYNC_MS, s.lastSyncMillis)
            .putString(KEY_CHIME_MODE, s.chimeMode.name)
            .putString(KEY_VOICE_PACK, s.voicePack.name)
            .putString(KEY_ANNOUNCE_FORMAT, s.announceFormat.name)
            .putBoolean(KEY_QUIET_HOURS, s.quietHoursEnabled)
            .putInt(KEY_CHIME_START_HOUR, s.chimeStartHour.coerceIn(0, 23))
            .putInt(KEY_CHIME_END_HOUR, s.chimeEndHour.coerceIn(0, 23))
            .putFloat(KEY_SPEECH_RATE, s.speechRate.coerceIn(0.75f, 1.5f))
            .putString(KEY_THEME, s.themeMode.name)
            .putString(KEY_FONT_STYLE, s.fontStyle.name)
            .putFloat(KEY_FONT_SCALE, s.fontSizeScale.coerceIn(0.7f, 1.35f))
            .putString(KEY_DIGIT_COLOR, s.digitColor.name)
            .putBoolean(KEY_DIM_MODE, s.dimMode)
            .putBoolean(KEY_BLOCK_VOL, s.blockVolumeKeysWhenLocked)
            .putString(KEY_UNLOCK_METHOD, s.unlockMethod.name)
            .putString(KEY_UNLOCK_PIN, s.unlockPin)
            .putString(KEY_CITY_NAME, s.cityName)
            .putString(KEY_CITY_LAT, s.cityLat.toString())
            .putString(KEY_CITY_LON, s.cityLon.toString())
            .putBoolean(KEY_USE_AUTO_LOC, s.useAutoLocation)
            .apply()
    }

    fun saveWeather(w: CachedWeather) {
        prefs.edit()
            .putString(KEY_W_CITY, w.cityName)
            .putInt(KEY_W_TEMP, w.tempC)
            .putInt(KEY_W_MIN, w.tempMinC)
            .putInt(KEY_W_MAX, w.tempMaxC)
            .putInt(KEY_W_HUM, w.humidity)
            .putInt(KEY_W_WIND, w.windKmh)
            .putInt(KEY_W_CODE, w.weatherCode)
            .putString(KEY_W_TEXT, w.conditionText)
            .putLong(KEY_W_TIME, w.updatedAtMillis)
            .apply()
    }

    fun loadWeather(): CachedWeather? {
        val updatedAt = prefs.getLong(KEY_W_TIME, 0L)
        if (updatedAt == 0L) return null
        return CachedWeather(
            cityName = prefs.getString(KEY_W_CITY, "北京") ?: "北京",
            tempC = prefs.getInt(KEY_W_TEMP, 0),
            tempMinC = prefs.getInt(KEY_W_MIN, 0),
            tempMaxC = prefs.getInt(KEY_W_MAX, 0),
            humidity = prefs.getInt(KEY_W_HUM, 0),
            windKmh = prefs.getInt(KEY_W_WIND, 0),
            weatherCode = prefs.getInt(KEY_W_CODE, 0),
            conditionText = prefs.getString(KEY_W_TEXT, "晴") ?: "晴",
            updatedAtMillis = updatedAt,
        )
    }

    companion object {
        private const val PREFS_NAME = "lite_clock_prefs"
        private const val KEY_24H = "is_24h"
        private const val KEY_SHOW_SECONDS = "show_seconds"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_FULLSCREEN = "fullscreen_mode"
        private const val KEY_BG_RUNNING = "bg_running"
        private const val KEY_AUTO_START_BOOT = "auto_start_boot"
        private const val KEY_SHOW_ON_LOCK = "show_on_lock_screen"
        private const val KEY_ROTATION = "rotation_mode_v2"
        private const val KEY_AUTO_SYNC = "auto_sync"
        private const val KEY_TIME_OFFSET_MS = "time_offset_ms"
        private const val KEY_LAST_SYNC_MS = "last_sync_ms"
        private const val KEY_CHIME_MODE = "chime_mode"
        private const val KEY_VOICE_PACK = "voice_pack"
        private const val KEY_ANNOUNCE_FORMAT = "announce_format"
        private const val KEY_QUIET_HOURS = "quiet_hours"
        private const val KEY_CHIME_START_HOUR = "chime_start_hour"
        private const val KEY_CHIME_END_HOUR = "chime_end_hour"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_FONT_STYLE = "font_style"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_DIGIT_COLOR = "digit_color"
        private const val KEY_DIM_MODE = "dim_mode"
        private const val KEY_BLOCK_VOL = "block_vol"
        private const val KEY_UNLOCK_METHOD = "unlock_method"
        private const val KEY_UNLOCK_PIN = "unlock_pin"
        private const val KEY_CITY_NAME = "city_name"
        private const val KEY_CITY_LAT = "city_lat"
        private const val KEY_CITY_LON = "city_lon"
        private const val KEY_USE_AUTO_LOC = "use_auto_loc"

        private const val KEY_W_CITY = "w_city"
        private const val KEY_W_TEMP = "w_temp"
        private const val KEY_W_MIN = "w_min"
        private const val KEY_W_MAX = "w_max"
        private const val KEY_W_HUM = "w_hum"
        private const val KEY_W_WIND = "w_wind"
        private const val KEY_W_CODE = "w_code"
        private const val KEY_W_TEXT = "w_text"
        private const val KEY_W_TIME = "w_time"
    }
}
