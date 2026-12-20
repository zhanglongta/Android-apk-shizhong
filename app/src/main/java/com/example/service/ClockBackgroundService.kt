package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ChimeMode
import com.example.data.ClockPreferences
import com.example.util.LunarCalendar
import com.example.util.VoiceAnnouncer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Lightweight ForegroundService keeping the clock ticking in the background
 * for persistent notification time display and scheduled voice chimes.
 */
class ClockBackgroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickerJob: Job? = null
    private lateinit var prefs: ClockPreferences
    private lateinit var announcer: VoiceAnnouncer
    private var lastChimeKey: String = ""

    override fun onCreate() {
        super.onCreate()
        prefs = ClockPreferences(this)
        announcer = VoiceAnnouncer(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                val updated = prefs.loadSettings().copy(backgroundRunning = false)
                prefs.saveSettings(updated)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SPEAK_NOW -> {
                val settings = prefs.loadSettings()
                val cal = Calendar.getInstance().apply {
                    timeInMillis = System.currentTimeMillis() + settings.timeOffsetMs
                }
                announcer.announceTime(
                    calendar = cal,
                    weather = prefs.loadWeather(),
                    voicePack = settings.voicePack,
                    announceFormat = settings.announceFormat,
                    speechRate = settings.speechRate,
                )
            }
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                },
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }

        startMinuteLoop()
        return START_STICKY
    }

    private fun startMinuteLoop() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                val settings = prefs.loadSettings()
                val nowCalibrated = System.currentTimeMillis() + settings.timeOffsetMs
                val cal = Calendar.getInstance().apply { timeInMillis = nowCalibrated }

                updateNotification(cal)

                // Scheduled voice chime (hourly / half-hour)
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                val minute = cal.get(Calendar.MINUTE)
                val key = "${cal.get(Calendar.DAY_OF_YEAR)}-$hour-$minute"
                val inWindow = settings.isWithinChimeWindow(hour, minute)
                val shouldChime = inWindow && when (settings.chimeMode) {
                    ChimeMode.OFF -> false
                    ChimeMode.HOURLY -> minute == 0
                    ChimeMode.HALF_HOUR -> minute == 0 || minute == 30
                }
                if (shouldChime && key != lastChimeKey) {
                    lastChimeKey = key
                    announcer.announceTime(
                        calendar = cal,
                        weather = prefs.loadWeather(),
                        voicePack = settings.voicePack,
                        announceFormat = settings.announceFormat,
                        speechRate = settings.speechRate,
                    )
                }

                // Sleep cleanly until the start of the next minute
                val msIntoMinute = nowCalibrated % 60_000L
                val waitMs = (60_000L - msIntoMinute).coerceIn(1_000L, 60_500L)
                delay(waitMs)
            }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(cal: Calendar = Calendar.getInstance()): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val speakIntent = Intent(this, ClockBackgroundService::class.java).apply {
            action = ACTION_SPEAK_NOW
        }
        val speakPi = PendingIntent.getService(
            this, 1, speakIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, ClockBackgroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this, 2, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val fmt = SimpleDateFormat("HH:mm · yyyy年M月d日", Locale.CHINA)
        val lunar = LunarCalendar.fromCalendar(cal)
        val weather = prefs.loadWeather()
        val subtitle = buildString {
            append(lunar.shortLabel)
            lunar.highlightTag?.let { append(" ").append(it) }
            weather?.let { append(" · ").append(it.conditionText).append(" ").append(it.tempC).append("°C") }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sync)
            .setContentTitle(fmt.format(cal.time))
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentPi)
            .addAction(R.drawable.ic_volume_up, getString(R.string.notif_action_speak), speakPi)
            .addAction(0, getString(R.string.notif_action_stop), stopPi)
            .build()
    }

    private fun updateNotification(cal: Calendar) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIF_ID, buildNotification(cal))
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        announcer.release()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "lite_clock_bg_channel"
        private const val NOTIF_ID = 1001
        const val ACTION_START = "com.example.action.START_BG_CLOCK"
        const val ACTION_STOP = "com.example.action.STOP_BG_CLOCK"
        const val ACTION_SPEAK_NOW = "com.example.action.SPEAK_NOW"

        fun start(context: Context) {
            val intent = Intent(context, ClockBackgroundService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ClockBackgroundService::class.java))
        }
    }
}
