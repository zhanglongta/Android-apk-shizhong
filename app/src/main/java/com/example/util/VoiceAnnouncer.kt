package com.example.util

import android.content.Context
import android.media.AudioManager
import com.example.data.AnnounceFormat
import com.example.data.CachedWeather
import com.example.data.VoicePackOption
import java.util.Calendar

data class AnnounceResult(
    val spokenText: String,
    val statusNotice: String? = null,
)

/**
 * Fully offline broadcast voice announcer supporting 4 distinct FVP2 offline host voice packs
 * and both concise 24-hour ("现在是20点30分，今日天气晴，气温12度。") and full 12-hour modes.
 */
class VoiceAnnouncer(context: Context) {

    private val appContext = context.applicationContext
    private val femalePlayer = FemaleVoicePlayer(appContext)

    fun announceTime(
        calendar: Calendar,
        weather: CachedWeather?,
        voicePack: VoicePackOption = VoicePackOption.FEMALE_HOST,
        announceFormat: AnnounceFormat = AnnounceFormat.CONCISE_24H,
        speechRate: Float = 1.0f,
    ): AnnounceResult {
        val speech = buildSpeechText(calendar, weather, announceFormat)
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val musicVol = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1
        if (musicVol <= 0) {
            return AnnounceResult(
                spokenText = speech,
                statusNotice = "媒体音量为 0，请调大音量后再报时",
            )
        }

        val ok = femalePlayer.speakTime(
            calendar = calendar,
            weather = weather,
            voicePackOption = voicePack,
            announceFormat = announceFormat,
            speechRate = speechRate,
            includeChimeIntro = true,
        )
        return if (ok) {
            AnnounceResult(speech, "${voicePack.label}：$speech")
        } else {
            AnnounceResult(speech, "语音包读取失败，请重试")
        }
    }

    fun release() {
        femalePlayer.release()
    }

    companion object {
        fun buildSpeechText(
            calendar: Calendar,
            weather: CachedWeather?,
            format: AnnounceFormat,
        ): String {
            val hour24 = calendar.get(Calendar.HOUR_OF_DAY)
            val minute = calendar.get(Calendar.MINUTE)
            val sb = StringBuilder("现在是")

            if (format == AnnounceFormat.CONCISE_24H) {
                val minText = when (minute) {
                    0 -> "整"
                    in 1..9 -> "零${minute}分"
                    else -> "${minute}分"
                }
                sb.append(hour24).append("点").append(minText)
            } else {
                val period = when (hour24) {
                    in 0..5 -> "凌晨"
                    in 6..11 -> "上午"
                    12 -> "中午"
                    in 13..17 -> "下午"
                    else -> "晚上"
                }
                val hour12 = when {
                    hour24 == 0 -> 12
                    hour24 > 12 -> hour24 - 12
                    else -> hour24
                }
                val minText = when (minute) {
                    0 -> "整"
                    30 -> "半"
                    in 1..9 -> "零${minute}分"
                    else -> "${minute}分"
                }
                val month = calendar.get(Calendar.MONTH) + 1
                val day = calendar.get(Calendar.DAY_OF_MONTH)
                val weekday = LunarCalendar.weekdayName(calendar)
                sb.append(period).append(hour12).append("点").append(minText)
                    .append("，今天是").append(month).append("月").append(day).append("日，").append(weekday)
            }

            weather?.let {
                sb.append("，今日天气").append(it.conditionText)
                    .append("，气温").append(it.tempC).append("度")
            }
            sb.append("。")
            return sb.toString()
        }
    }
}
