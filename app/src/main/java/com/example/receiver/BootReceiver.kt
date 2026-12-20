package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.data.ClockPreferences
import com.example.service.ClockBackgroundService

/**
 * Launches the bedside clock automatically after device boot when enabled in settings.
 * Note: On Android 10+ devices, some OEM ROMs also require enabling "Auto-start" /
 * "Display pop-up windows while running in the background" in system settings.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val isBoot = action == Intent.ACTION_BOOT_COMPLETED ||
            action == ACTION_QUICKBOOT_POWERON ||
            action == ACTION_HTC_QUICKBOOT_POWERON
        if (!isBoot) return

        val settings = runCatching { ClockPreferences(context).loadSettings() }.getOrNull() ?: return
        if (!settings.autoStartOnBoot) return

        if (settings.backgroundRunning) {
            runCatching { ClockBackgroundService.start(context) }
        }

        val launch = Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        }
        runCatching { context.startActivity(launch) }
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
        private const val ACTION_HTC_QUICKBOOT_POWERON = "com.htc.intent.action.QUICKBOOT_POWERON"
    }
}
