package com.liteclock.legacy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.PowerManager;

/**
 * Auto-launches LiteClock after device boot on Android 2.3+ (API 9) for bedside clock use.
 * Works directly over the lock screen when show_on_lock_screen is enabled.
 */
public class BootReceiver extends BroadcastReceiver {

    private static final String ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON";
    private static final String ACTION_HTC_QUICKBOOT_POWERON = "com.htc.intent.action.QUICKBOOT_POWERON";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        boolean isBoot = Intent.ACTION_BOOT_COMPLETED.equals(action)
            || ACTION_QUICKBOOT_POWERON.equals(action)
            || ACTION_HTC_QUICKBOOT_POWERON.equals(action);
        if (!isBoot) return;

        SharedPreferences sp = context.getSharedPreferences("lite_clock", Context.MODE_PRIVATE);
        if (!sp.getBoolean("auto_start_boot", false)) return;

        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                @SuppressWarnings("deprecation")
                PowerManager.WakeLock wl = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "LiteClock:BootWake"
                );
                wl.acquire(5000L);
            }
        } catch (Throwable ignored) {
        }

        if (sp.getBoolean("bg_run", false)) {
            try {
                context.startService(new Intent(context, ClockService.class));
            } catch (Throwable ignored) {
            }
        }

        try {
            Intent launch = new Intent(context, MainActivity.class);
            launch.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP
            );
            context.startActivity(launch);
        } catch (Throwable ignored) {
        }
    }
}
