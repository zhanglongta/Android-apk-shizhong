package com.liteclock.legacy;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.IBinder;
import java.util.Calendar;

/**
 * Lightweight background clock service for Android 2.3 (API 9) - 5.x (API 22).
 * Supports 4 offline FVP2 host voice packs and concise 24h / full 12h broadcast formats.
 */
public class ClockService extends Service {

    private static final int NOTIF_ID = 1001;
    private final Handler handler = new Handler();
    private FemaleVoicePlayer femalePlayer;
    private String lastKey = "";

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            SharedPreferences sp = getSharedPreferences("lite_clock", MODE_PRIVATE);
            if (!sp.getBoolean("bg_run", false)) {
                stopSelf();
                return;
            }
            long offset = sp.getBoolean("auto_sync", true) ? sp.getLong("ntp_offset", 0L) : 0L;
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(System.currentTimeMillis() + offset);
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            int min = cal.get(Calendar.MINUTE);
            int chime = sp.getInt("chime_mode", 1); // 0=off, 1=hourly, 2=half-hour
            int packIdx = sp.getInt("voice_pack_idx", 0);
            boolean concise24h = sp.getBoolean("announce_24h", true);
            float rate = sp.getInt("speech_rate_pct", 100) / 100f;
            boolean limitEnabled = sp.getBoolean("quiet_hours", true);
            int startH = sp.getInt("chime_start_hour", 7);
            int endH = sp.getInt("chime_end_hour", 22);
            boolean inWindow = isWithinChimeWindow(limitEnabled, hour, min, startH, endH);

            String key = cal.get(Calendar.DAY_OF_YEAR) + "-" + hour + "-" + min;
            boolean trigger = inWindow && ((chime == 1 && min == 0) || (chime == 2 && (min == 0 || min == 30)));
            if (trigger && !key.equals(lastKey)) {
                lastKey = key;
                String weatherText = sp.getString("weather_text", "");
                if (femalePlayer != null) {
                    femalePlayer.speakTime(cal, weatherText, packIdx, concise24h, rate, true);
                }
            }

            long msIntoMin = cal.getTimeInMillis() % 60000L;
            handler.postDelayed(this, Math.max(1000L, 60000L - msIntoMin));
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        femalePlayer = new FemaleVoicePlayer(this);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int onStartCommand(Intent intent, int flags, int startId) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, 0);

        Notification notif = new Notification(android.R.drawable.ic_lock_idle_alarm, "极简时钟运行中", System.currentTimeMillis());
        notif.flags |= Notification.FLAG_ONGOING_EVENT | Notification.FLAG_NO_CLEAR;
        notif.setLatestEventInfo(this, "极简时钟", "后台运行中（支持定时语音报时）", pi);
        startForeground(NOTIF_ID, notif);

        handler.removeCallbacks(tickRunnable);
        handler.post(tickRunnable);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (femalePlayer != null) {
            femalePlayer.release();
            femalePlayer = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    static boolean isWithinChimeWindow(boolean limitEnabled, int hour, int minute, int startHour, int endHour) {
        if (!limitEnabled) return true;
        int start = Math.max(0, Math.min(23, startHour));
        int end = Math.max(0, Math.min(23, endHour));
        if (start <= end) {
            return (hour >= start && hour < end) || (hour == end && minute == 0);
        } else {
            return hour >= start || hour < end || (hour == end && minute == 0);
        }
    }

    static String buildSpeech(Calendar cal, String weather, boolean concise24h) {
        int h24 = cal.get(Calendar.HOUR_OF_DAY);
        int m = cal.get(Calendar.MINUTE);
        StringBuilder sb = new StringBuilder("现在是");

        if (concise24h) {
            String minStr = m == 0 ? "整" : (m < 10 ? "零" + m + "分" : m + "分");
            sb.append(h24).append("点").append(minStr);
        } else {
            String period = h24 < 6 ? "凌晨" : h24 < 12 ? "上午" : h24 == 12 ? "中午" : h24 < 18 ? "下午" : "晚上";
            int h12 = h24 == 0 ? 12 : (h24 > 12 ? h24 - 12 : h24);
            String minStr = m == 0 ? "整" : (m == 30 ? "半" : (m < 10 ? "零" + m + "分" : m + "分"));
            sb.append(period).append(h12).append("点").append(minStr)
                .append("，今天是").append(cal.get(Calendar.MONTH) + 1).append("月")
                .append(cal.get(Calendar.DAY_OF_MONTH)).append("日，").append(LunarCalendar.weekday(cal));
        }

        if (weather != null && weather.length() > 0 && !weather.contains("点击")) {
            String cond = weather.contains("雷") ? "雷阵雨"
                : weather.contains("雪") ? "有雪"
                : weather.contains("雨") ? "有雨"
                : weather.contains("雾") ? "有雾"
                : weather.contains("阴") ? "阴"
                : weather.contains("云") ? "多云" : "晴";
            sb.append("，今日天气").append(cond);
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(-?\\d{1,2})\\s*°").matcher(weather);
            if (matcher.find()) {
                sb.append("，气温").append(matcher.group(1)).append("度");
            }
        }
        sb.append("。");
        return sb.toString();
    }
}
