package com.liteclock.legacy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Ultra-lightweight pure native View clock Activity compatible with Android 2.3 (API 9).
 * Uses exclusively the bundled IMA-ADPCM broadcast voice packs with single-AudioTrack
 * sequential playback and WSOLA pitch-preserving speech rate control.
 * Supports 7-segment LED digital tube ("数码管") + native/system fonts, size scale, color presets.
 */
public class MainActivity extends Activity {

    private static final String[] FONT_LABELS = {"数码管（LED）", "等宽极简", "无衬线", "经典衬线", "跟随系统"};
    private static final String[] COLOR_LABELS = {"跟随主题", "纯白", "暖琥珀", "翠荧绿", "冰海蓝", "珊瑚红", "柔雾灰"};
    private static final int[] COLOR_VALUES = {
        0,
        0xFFF7F5F0,
        0xFFFFA94D,
        0xFF56F2BA,
        0xFF63D2FF,
        0xFFFF6B6B,
        0xFFB0B7C3
    };

    private SharedPreferences sp;
    private final Handler handler = new Handler();
    private FemaleVoicePlayer femalePlayer;

    private SevenSegmentClockView sevenSegClock;
    private TextView tvHour, tvColon, tvMinute, tvSeconds, tvAmPm, tvDate, tvLunar, tvWeather, tvStatus;
    private View lockOverlay, rootFrame, clockContent, btnUnlock;
    private ImageButton btnSettings;

    private AlertDialog settingsDialog;
    private ArrayAdapter<String> settingsAdapter;
    private final List<String> settingsItems = new ArrayList<String>();

    private boolean isLocked = false;
    private String lastChimeKey = "";
    private boolean holdingUnlock = false;
    private int basePadLeft, basePadTop, basePadRight, basePadBottom;
    private int lastDriftMinute = -1;
    private int currentAccentColor = 0xFFFF9F43;

    private final Runnable unlockRunnable = new Runnable() {
        @Override
        public void run() {
            if (holdingUnlock) {
                setLocked(false);
                Toast.makeText(MainActivity.this, "已解除锁定", Toast.LENGTH_SHORT).show();
            }
        }
    };

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            updateClock();
            long offset = sp.getBoolean("auto_sync", true) ? sp.getLong("ntp_offset", 0L) : 0L;
            long mod = (System.currentTimeMillis() + offset) % 1000L;
            handler.postDelayed(this, Math.max(50L, 1000L - mod));
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = getSharedPreferences("lite_clock", MODE_PRIVATE);
        setContentView(R.layout.activity_main);

        bindViews();
        applyPreferences();
        femalePlayer = new FemaleVoicePlayer(this);

        if (sp.getBoolean("auto_sync", true)) syncNtpAsync(true);
        refreshWeatherAsync(true);
        if (sp.getBoolean("bg_run", false)) startService(new Intent(this, ClockService.class));
    }

    private void bindViews() {
        rootFrame = findViewById(R.id.root_frame);
        clockContent = findViewById(R.id.clock_content);
        if (clockContent != null) {
            basePadLeft = clockContent.getPaddingLeft();
            basePadTop = clockContent.getPaddingTop();
            basePadRight = clockContent.getPaddingRight();
            basePadBottom = clockContent.getPaddingBottom();
        }
        sevenSegClock = (SevenSegmentClockView) findViewById(R.id.seven_seg_clock);
        tvHour = (TextView) findViewById(R.id.tv_hour);
        tvColon = (TextView) findViewById(R.id.tv_colon);
        tvMinute = (TextView) findViewById(R.id.tv_minute);
        tvSeconds = (TextView) findViewById(R.id.tv_seconds);
        tvAmPm = (TextView) findViewById(R.id.tv_ampm);
        tvDate = (TextView) findViewById(R.id.tv_date);
        tvLunar = (TextView) findViewById(R.id.tv_lunar);
        tvWeather = (TextView) findViewById(R.id.tv_weather);
        tvStatus = (TextView) findViewById(R.id.tv_status);
        btnSettings = (ImageButton) findViewById(R.id.btn_settings);
        lockOverlay = findViewById(R.id.lock_overlay);
        btnUnlock = findViewById(R.id.btn_unlock);

        String cachedWeather = sp.getString("weather_text", "");
        if (cachedWeather.length() > 0) tvWeather.setText(cachedWeather);

        tvStatus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { syncNtpAsync(false); }
        });
        tvWeather.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showCityDialog(null); }
        });
        btnSettings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showSettingsDialog(); }
        });

        lockOverlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                btnUnlock.setVisibility(View.VISIBLE);
            }
        });
        btnUnlock.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                String pin = sp.getString("unlock_pin", "");
                if (pin.length() == 4) {
                    if (event.getAction() == MotionEvent.ACTION_UP) showPinUnlockDialog(pin);
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    holdingUnlock = true;
                    ((TextView) btnUnlock).setText("继续按住 2 秒…");
                    handler.postDelayed(unlockRunnable, 2000L);
                } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                    holdingUnlock = false;
                    handler.removeCallbacks(unlockRunnable);
                    ((TextView) btnUnlock).setText("长按 2 秒解锁");
                }
                return true;
            }
        });
    }

    private void applyPreferences() {
        applyKeepScreenOn(sp.getBoolean("keep_on", true));
        applyShowOnLockScreen(sp.getBoolean("show_on_lock_screen", true));
        applyFullscreen(sp.getBoolean("fullscreen", true));
        applyRotation(sp.getInt("rot_mode", 1)); // default landscape
        applyAppearance();
        updateStatusLabel();
    }

    private void applyShowOnLockScreen(boolean enabled) {
        if (enabled) {
            getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            );
        } else {
            getWindow().clearFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            );
        }
    }

    private void applyKeepScreenOn(boolean keepOn) {
        if (keepOn) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void applyFullscreen(boolean full) {
        if (full || isLocked) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
    }

    private void applyRotation(int mode) {
        if (mode == 1) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        } else if (mode == 2) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        }
    }

    private int getEffectiveDigitColor() {
        int theme = sp.getInt("theme_mode", 0);
        int colorIdx = sp.getInt("digit_color_idx", 0);
        if (colorIdx > 0 && colorIdx < COLOR_VALUES.length) {
            return COLOR_VALUES[colorIdx];
        }
        return theme == 1 ? 0xFF56F2BA : 0xFFF5F2EB;
    }

    private int getEffectiveAccentColor() {
        int theme = sp.getInt("theme_mode", 0);
        int colorIdx = sp.getInt("digit_color_idx", 0);
        if (colorIdx > 0 && colorIdx < COLOR_VALUES.length) {
            int c = COLOR_VALUES[colorIdx];
            return Color.argb(210, Color.red(c), Color.green(c), Color.blue(c));
        }
        return theme == 1 ? 0xFF3E9C7E : 0xFFFF9F43;
    }

    private void applyDimMode(boolean dim) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = dim ? 0.08f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);
        if (!dim && clockContent != null) {
            lastDriftMinute = -1;
            clockContent.setPadding(basePadLeft, basePadTop, basePadRight, basePadBottom);
        }
    }

    private static int dimColor(int color, float factor) {
        int a = Color.alpha(color);
        int r = Math.round(Color.red(color) * factor);
        int g = Math.round(Color.green(color) * factor);
        int b = Math.round(Color.blue(color) * factor);
        return Color.argb(a, r, g, b);
    }

    private void applyAppearance() {
        int theme = sp.getInt("theme_mode", 0);
        boolean dim = sp.getBoolean("dim_mode", false);
        float factor = dim ? 0.58f : 1.0f;

        applyDimMode(dim);
        rootFrame.setBackgroundColor(dim ? 0xFF000000 : (theme == 1 ? 0xFF040B0A : 0xFF000000));

        int mainColor = dimColor(getEffectiveDigitColor(), factor);
        int accentColor = dimColor(getEffectiveAccentColor(), factor);
        int dateColor = dimColor(theme == 1 ? 0xFF56F2BA : 0xFFF5F2EB, factor);
        int lunarColor = dimColor(0xFF9AA2B0, factor);
        int weatherColor = dimColor(0xFFF5F2EB, factor);
        int statusColor = dimColor(theme == 1 ? 0xFF3E9C7E : 0xFFFF9F43, factor);
        int panelBg = dim ? 0xFF090C10 : 0xFF12161D;
        int statusBg = dim ? 0xFF0A0D12 : 0xFF14181E;

        int fontStyle = sp.getInt("font_style", 0); // 0=7-seg, 1=mono, 2=sans, 3=serif
        int scalePct = sp.getInt("font_scale", 100);
        if (scalePct < 70) scalePct = 70;
        else if (scalePct > 135) scalePct = 135;
        float scale = scalePct / 100f;
        boolean showSec = sp.getBoolean("show_sec", true);

        boolean isLand = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        float baseSp = isLand ? 106f : 76f;
        float scaledSp = baseSp * scale;
        float scaledSecSp = scaledSp * 0.38f;
        float pxMain = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, scaledSp, getResources().getDisplayMetrics());

        tvAmPm.setTextColor(accentColor);
        tvDate.setTextColor(dateColor);
        tvLunar.setTextColor(lunarColor);
        tvWeather.setTextColor(weatherColor);
        tvWeather.setBackgroundColor(panelBg);
        tvStatus.setTextColor(statusColor);
        tvStatus.setBackgroundColor(statusBg);
        if (btnSettings != null && btnSettings.getDrawable() != null) {
            btnSettings.getDrawable().mutate().setAlpha(dim ? 110 : 255);
        }

        currentAccentColor = accentColor;
        if (fontStyle == 0) {
            sevenSegClock.setVisibility(View.VISIBLE);
            tvHour.setVisibility(View.GONE);
            tvColon.setVisibility(View.GONE);
            tvMinute.setVisibility(View.GONE);
            tvSeconds.setVisibility(View.GONE);
            sevenSegClock.setColors(mainColor, accentColor);
            sevenSegClock.setDigitHeightPx(pxMain * 0.92f);
        } else {
            sevenSegClock.setVisibility(View.GONE);
            tvHour.setVisibility(View.VISIBLE);
            tvColon.setVisibility(View.VISIBLE);
            tvMinute.setVisibility(View.VISIBLE);
            tvSeconds.setVisibility(showSec ? View.VISIBLE : View.GONE);
            Typeface tf;
            if (fontStyle == 2) tf = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
            else if (fontStyle == 3) tf = Typeface.create(Typeface.SERIF, Typeface.NORMAL);
            else if (fontStyle == 4) tf = Typeface.create(Typeface.DEFAULT, Typeface.BOLD);
            else tf = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);

            tvHour.setTypeface(tf);
            tvColon.setTypeface(tf);
            tvMinute.setTypeface(tf);
            tvSeconds.setTypeface(tf);
            tvHour.setTextColor(mainColor);
            tvColon.setTextColor(accentColor);
            tvMinute.setTextColor(mainColor);
            tvSeconds.setTextColor(accentColor);
            tvHour.setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledSp);
            tvColon.setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledSp);
            tvMinute.setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledSp);
            tvSeconds.setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledSecSp);

            // Lock 2-digit pair widths & colon width so proportional fonts never shift every second
            float maxMainW = 0f;
            for (int d = 0; d <= 9; d++) {
                float w = tvHour.getPaint().measureText(String.valueOf(d));
                if (w > maxMainW) maxMainW = w;
            }
            int pairMainW = (int) Math.ceil(maxMainW * 2f) + 4;
            tvHour.setWidth(pairMainW);
            tvMinute.setWidth(pairMainW);
            tvHour.setGravity(Gravity.CENTER);
            tvMinute.setGravity(Gravity.CENTER);

            int colonW = (int) Math.ceil(tvColon.getPaint().measureText(":")) + 6;
            tvColon.setWidth(colonW);
            tvColon.setGravity(Gravity.CENTER);

            float maxSecW = 0f;
            for (int d = 0; d <= 9; d++) {
                float w = tvSeconds.getPaint().measureText(String.valueOf(d));
                if (w > maxSecW) maxSecW = w;
            }
            int pairSecW = (int) Math.ceil(maxSecW * 2f) + 4;
            tvSeconds.setWidth(pairSecW);
            tvSeconds.setGravity(Gravity.CENTER);
        }
    }

    private void setLocked(boolean lock) {
        isLocked = lock;
        lockOverlay.setVisibility(lock ? View.VISIBLE : View.GONE);
        btnSettings.setVisibility(lock ? View.GONE : View.VISIBLE);
        applyFullscreen(sp.getBoolean("fullscreen", true));
        if (lock) {
            String pin = sp.getString("unlock_pin", "");
            ((TextView) btnUnlock).setText(pin.length() == 4 ? "点击输入密码解锁" : "长按 2 秒解锁");
            Toast.makeText(this, "已锁定显示，不解锁无法退出", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onBackPressed() {
        if (isLocked) {
            btnUnlock.setVisibility(View.VISIBLE);
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (isLocked) {
            int k = event.getKeyCode();
            if (k == KeyEvent.KEYCODE_BACK
                || k == KeyEvent.KEYCODE_MENU
                || k == KeyEvent.KEYCODE_SEARCH
                || k == KeyEvent.KEYCODE_CAMERA
                || k == KeyEvent.KEYCODE_VOLUME_UP
                || k == KeyEvent.KEYCODE_VOLUME_DOWN) {
                btnUnlock.setVisibility(View.VISIBLE);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void updateClock() {
        boolean autoSync = sp.getBoolean("auto_sync", true);
        long offset = autoSync ? sp.getLong("ntp_offset", 0L) : 0L;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(System.currentTimeMillis() + offset);

        boolean is24 = sp.getBoolean("is_24h", true);
        boolean showSec = sp.getBoolean("show_sec", true);
        int fontStyle = sp.getInt("font_style", 0);
        int h24 = cal.get(Calendar.HOUR_OF_DAY);
        int h = is24 ? h24 : (h24 == 0 ? 12 : (h24 > 12 ? h24 - 12 : h24));
        int m = cal.get(Calendar.MINUTE);
        int s = cal.get(Calendar.SECOND);

        String hStr = two(h);
        String mStr = two(m);
        String sStr = two(s);

        if (fontStyle == 0) {
            sevenSegClock.setTime(hStr, mStr, sStr, showSec, s % 2 == 0);
        } else {
            tvHour.setText(hStr);
            tvMinute.setText(mStr);
            int baseA = Color.alpha(currentAccentColor);
            int colonA = (s % 2 == 0) ? baseA : Math.max(45, Math.round(baseA * 0.28f));
            tvColon.setTextColor(Color.argb(
                colonA,
                Color.red(currentAccentColor),
                Color.green(currentAccentColor),
                Color.blue(currentAccentColor)
            ));
            tvSeconds.setText(sStr);
            tvSeconds.setVisibility(showSec ? View.VISIBLE : View.GONE);
        }

        if (is24) {
            tvAmPm.setVisibility(View.GONE);
        } else {
            tvAmPm.setVisibility(View.VISIBLE);
            tvAmPm.setText(h24 < 12 ? "上午" : "下午");
        }

        tvDate.setText(cal.get(Calendar.YEAR) + "年" + (cal.get(Calendar.MONTH) + 1) + "月"
            + cal.get(Calendar.DAY_OF_MONTH) + "日  " + LunarCalendar.weekday(cal));
        tvLunar.setText(LunarCalendar.formatLunar(cal));

        // Subtle anti-burn-in drift every minute when night dim mode is enabled (API 1 safe via padding)
        boolean dim = sp.getBoolean("dim_mode", false);
        if (dim && clockContent != null) {
            int minIdx = h24 * 60 + m;
            if (minIdx != lastDriftMinute) {
                lastDriftMinute = minIdx;
                float density = getResources().getDisplayMetrics().density;
                int dx = Math.round(((minIdx % 5) - 2) * 3 * density);
                int dy = Math.round((((minIdx / 5) % 5) - 2) * 3 * density);
                clockContent.setPadding(
                    Math.max(0, basePadLeft + dx),
                    Math.max(0, basePadTop + dy),
                    Math.max(0, basePadRight - dx),
                    Math.max(0, basePadBottom - dy)
                );
            }
        } else if (!dim && lastDriftMinute != -1 && clockContent != null) {
            lastDriftMinute = -1;
            clockContent.setPadding(basePadLeft, basePadTop, basePadRight, basePadBottom);
        }

        // Foreground chime when background service is off
        if (!sp.getBoolean("bg_run", false) && s <= 2) {
            int chime = sp.getInt("chime_mode", 1);
            boolean limitEnabled = sp.getBoolean("quiet_hours", true);
            int startH = sp.getInt("chime_start_hour", 7);
            int endH = sp.getInt("chime_end_hour", 22);
            boolean inWindow = ClockService.isWithinChimeWindow(limitEnabled, h24, m, startH, endH);
            String key = cal.get(Calendar.DAY_OF_YEAR) + "-" + h24 + "-" + m;
            boolean trigger = inWindow && ((chime == 1 && m == 0) || (chime == 2 && (m == 0 || m == 30)));
            if (trigger && !key.equals(lastChimeKey)) {
                lastChimeKey = key;
                speakNow();
            }
        }
    }

    private void updateStatusLabel() {
        if (!sp.getBoolean("auto_sync", true)) {
            tvStatus.setText("本地时间（未校时）");
        } else if (sp.getLong("last_sync", 0L) == 0L) {
            tvStatus.setText("待校时（点击立即校时）");
        } else {
            long off = sp.getLong("ntp_offset", 0L);
            tvStatus.setText("NTP 已校时 (" + (off >= 0 ? "+" : "") + off + "ms)");
        }
    }

    private void syncNtpAsync(final boolean silent) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Long offset = NetworkHelper.fetchNtpOffsetMs();
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (offset != null) {
                            sp.edit().putLong("ntp_offset", offset)
                                .putLong("last_sync", System.currentTimeMillis()).apply();
                            updateStatusLabel();
                            if (!silent) Toast.makeText(MainActivity.this, "校时完成：" + offset + "ms", Toast.LENGTH_SHORT).show();
                        } else if (!silent) {
                            Toast.makeText(MainActivity.this, "校时失败，请检查网络", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void refreshWeatherAsync(final boolean silent) {
        final String city = sp.getString("city_name", "北京");
        final double lat = Double.parseDouble(sp.getString("city_lat", "39.9042"));
        final double lon = Double.parseDouble(sp.getString("city_lon", "116.4074"));
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String text = NetworkHelper.fetchWeatherText(city, lat, lon);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (text != null) {
                            sp.edit().putString("weather_text", text).apply();
                            tvWeather.setText(text);
                            if (!silent) Toast.makeText(MainActivity.this, "天气已更新：" + city, Toast.LENGTH_SHORT).show();
                        } else if (!silent) {
                            Toast.makeText(MainActivity.this, "天气更新失败，请检查网络", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void speakNow() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am != null && am.getStreamVolume(AudioManager.STREAM_MUSIC) <= 0) {
            Toast.makeText(this, "媒体音量为 0，请调大音量后再报时", Toast.LENGTH_LONG).show();
            return;
        }

        long offset = sp.getBoolean("auto_sync", true) ? sp.getLong("ntp_offset", 0L) : 0L;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(System.currentTimeMillis() + offset);
        String weatherText = sp.getString("weather_text", "");
        int packIdx = sp.getInt("voice_pack_idx", 0);
        boolean concise24h = sp.getBoolean("announce_24h", true);
        String msg = ClockService.buildSpeech(cal, weatherText, concise24h);
        float rate = sp.getInt("speech_rate_pct", 100) / 100f;
        String packName = (packIdx >= 0 && packIdx < FemaleVoicePlayer.PACK_LABELS.length)
            ? FemaleVoicePlayer.PACK_LABELS[packIdx] : FemaleVoicePlayer.PACK_LABELS[0];

        if (femalePlayer != null && femalePlayer.speakTime(cal, weatherText, packIdx, concise24h, rate, true)) {
            Toast.makeText(this, packName + "：" + msg, Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "语音包读取失败，请重试", Toast.LENGTH_SHORT).show();
        }
    }

    private void showVoicePackDialog() {
        int current = sp.getInt("voice_pack_idx", 0);
        new AlertDialog.Builder(this)
            .setTitle("选择播音员语音包")
            .setSingleChoiceItems(FemaleVoicePlayer.PACK_LABELS, current, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    sp.edit().putInt("voice_pack_idx", which).apply();
                    refreshSettingsItems();
                    dialog.dismiss();
                    speakNow();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void showAnnounceFormatDialog() {
        int current = sp.getBoolean("announce_24h", true) ? 0 : 1;
        new AlertDialog.Builder(this)
            .setTitle("选择播报格式")
            .setSingleChoiceItems(FemaleVoicePlayer.FORMAT_LABELS, current, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    sp.edit().putBoolean("announce_24h", which == 0).apply();
                    refreshSettingsItems();
                    dialog.dismiss();
                    speakNow();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void showChimeWindowDialog() {
        final String[] options = {
            "白天 07:00–22:00（推荐，防晚上扰民）",
            "早8晚10（08:00–22:00）",
            "作息 08:00–21:00",
            "精简 09:00–20:00",
            "自定义开始 / 结束整点",
            "关闭时段限制（全天 24 小时报时）"
        };
        new AlertDialog.Builder(this)
            .setTitle("报时时段设置（含首尾整点）")
            .setItems(options, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    switch (which) {
                        case 0:
                            saveChimeWindow(true, 7, 22);
                            break;
                        case 1:
                            saveChimeWindow(true, 8, 22);
                            break;
                        case 2:
                            saveChimeWindow(true, 8, 21);
                            break;
                        case 3:
                            saveChimeWindow(true, 9, 20);
                            break;
                        case 4:
                            showCustomHourPicker(true);
                            break;
                        case 5:
                            sp.edit().putBoolean("quiet_hours", false).apply();
                            refreshSettingsItems();
                            Toast.makeText(MainActivity.this, "已关闭时段限制（全天报时）", Toast.LENGTH_SHORT).show();
                            break;
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void showCustomHourPicker(final boolean pickingStart) {
        final String[] hours = new String[24];
        for (int i = 0; i < 24; i++) hours[i] = two(i) + ":00";
        int current = pickingStart ? sp.getInt("chime_start_hour", 7) : sp.getInt("chime_end_hour", 22);
        new AlertDialog.Builder(this)
            .setTitle(pickingStart ? "选择开始报时整点" : "选择结束报时整点（含）")
            .setSingleChoiceItems(hours, Math.max(0, Math.min(23, current)), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    dialog.dismiss();
                    if (pickingStart) {
                        sp.edit().putInt("chime_start_hour", which).putBoolean("quiet_hours", true).apply();
                        showCustomHourPicker(false);
                    } else {
                        int st = sp.getInt("chime_start_hour", 7);
                        saveChimeWindow(true, st, which);
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void saveChimeWindow(boolean enabled, int startH, int endH) {
        sp.edit()
            .putBoolean("quiet_hours", enabled)
            .putInt("chime_start_hour", startH)
            .putInt("chime_end_hour", endH)
            .apply();
        refreshSettingsItems();
        Toast.makeText(this, "报时时段：" + two(startH) + ":00–" + two(endH) + ":00", Toast.LENGTH_SHORT).show();
    }

    private void showSpeechRateDialog() {
        final int currentPct = sp.getInt("speech_rate_pct", 100);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(18f * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad / 2);

        final TextView tv = new TextView(this);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        tv.setText(String.format("当前语速：%.2fx（%d%%）", currentPct / 100f, currentPct));
        box.addView(tv);

        final SeekBar sb = new SeekBar(this);
        sb.setMax(75); // 75% .. 150%
        sb.setProgress(Math.max(0, Math.min(75, currentPct - 75)));
        sb.setPadding(0, pad / 2, 0, pad / 2);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int pct = 75 + progress;
                tv.setText(String.format("当前语速：%.2fx（%d%%）", pct / 100f, pct));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        box.addView(sb);

        new AlertDialog.Builder(this)
            .setTitle("女声语速调节（不变调）")
            .setView(box)
            .setPositiveButton("保存并试听", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    int pct = 75 + sb.getProgress();
                    sp.edit().putInt("speech_rate_pct", pct).apply();
                    refreshSettingsItems();
                    speakNow();
                }
            })
            .setNeutralButton("恢复标准", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    sp.edit().putInt("speech_rate_pct", 100).apply();
                    refreshSettingsItems();
                    Toast.makeText(MainActivity.this, "语速已恢复 1.00x 标准", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void showFontSizeDialog() {
        final int currentPct = sp.getInt("font_scale", 100);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(18f * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad / 2);

        final TextView tv = new TextView(this);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        tv.setText("当前大小：" + currentPct + "%");
        box.addView(tv);

        final SeekBar sb = new SeekBar(this);
        sb.setMax(65); // 70% .. 135%
        sb.setProgress(Math.max(0, Math.min(65, currentPct - 70)));
        sb.setPadding(0, pad / 2, 0, pad / 2);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int pct = 70 + progress;
                tv.setText("当前大小：" + pct + "%");
                sp.edit().putInt("font_scale", pct).apply();
                applyAppearance();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        box.addView(sb);

        new AlertDialog.Builder(this)
            .setTitle("时间字体大小调节")
            .setView(box)
            .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    refreshSettingsItems();
                }
            })
            .setNeutralButton("恢复默认", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    sp.edit().putInt("font_scale", 100).apply();
                    applyAppearance();
                    refreshSettingsItems();
                }
            })
            .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    sp.edit().putInt("font_scale", currentPct).apply();
                    applyAppearance();
                    refreshSettingsItems();
                }
            })
            .show();
    }

    private void showFontStyleDialog() {
        int current = sp.getInt("font_style", 0);
        new AlertDialog.Builder(this)
            .setTitle("选择字体样式")
            .setSingleChoiceItems(FONT_LABELS, current, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    sp.edit().putInt("font_style", which).apply();
                    applyAppearance();
                    updateClock();
                    refreshSettingsItems();
                    dialog.dismiss();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void showDigitColorDialog() {
        int current = sp.getInt("digit_color_idx", 0);
        new AlertDialog.Builder(this)
            .setTitle("选择字体颜色")
            .setSingleChoiceItems(COLOR_LABELS, current, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    sp.edit().putInt("digit_color_idx", which).apply();
                    applyAppearance();
                    refreshSettingsItems();
                    dialog.dismiss();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void showCityDialog(final List<NetworkHelper.City> customList) {
        final NetworkHelper.City[] list;
        if (customList != null && customList.size() > 0) {
            list = customList.toArray(new NetworkHelper.City[customList.size()]);
        } else {
            list = NetworkHelper.PRESET_CITIES;
        }
        final String[] labels = new String[list.length];
        for (int i = 0; i < list.length; i++) labels[i] = list[i].displayLabel();

        String title = (customList != null)
            ? ("搜索结果（" + list.length + " 个）")
            : ("选择城市（" + list.length + " 个热门城市，点下方搜索全国）");

        new AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(labels, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    NetworkHelper.City c = list[which];
                    sp.edit()
                        .putString("city_name", c.name)
                        .putString("city_lat", String.valueOf(c.lat))
                        .putString("city_lon", String.valueOf(c.lon))
                        .apply();
                    refreshSettingsItems();
                    refreshWeatherAsync(false);
                }
            })
            .setPositiveButton("搜索更多城市", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    showCitySearchInput();
                }
            })
            .setNegativeButton("关闭", null)
            .show();
    }

    private void showCitySearchInput() {
        final EditText et = new EditText(this);
        et.setHint("输入城市或省份，如 南京 / 温州 / 桂林");
        new AlertDialog.Builder(this)
            .setTitle("搜索全国任意城市")
            .setView(et)
            .setPositiveButton("搜索", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    final String q = et.getText().toString().trim();
                    if (q.length() == 0) {
                        showCityDialog(null);
                        return;
                    }
                    Toast.makeText(MainActivity.this, "正在搜索：" + q, Toast.LENGTH_SHORT).show();
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            final List<NetworkHelper.City> results = NetworkHelper.searchCities(q);
                            handler.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (results.size() == 0) {
                                        Toast.makeText(MainActivity.this, "未找到匹配城市", Toast.LENGTH_SHORT).show();
                                        showCityDialog(null);
                                    } else {
                                        showCityDialog(results);
                                    }
                                }
                            });
                        }
                    }).start();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void buildSettingsItems(List<String> out) {
        out.clear();
        boolean full = sp.getBoolean("fullscreen", true);
        boolean keepOn = sp.getBoolean("keep_on", true);
        int rot = sp.getInt("rot_mode", 1);
        boolean autoSync = sp.getBoolean("auto_sync", true);
        boolean bgRun = sp.getBoolean("bg_run", false);
        boolean autoBoot = sp.getBoolean("auto_start_boot", false);
        boolean showOnLock = sp.getBoolean("show_on_lock_screen", true);
        boolean is24 = sp.getBoolean("is_24h", true);
        boolean showSec = sp.getBoolean("show_sec", true);
        int chime = sp.getInt("chime_mode", 1);
        boolean limitEnabled = sp.getBoolean("quiet_hours", true);
        int startH = sp.getInt("chime_start_hour", 7);
        int endH = sp.getInt("chime_end_hour", 22);
        int packIdx = sp.getInt("voice_pack_idx", 0);
        boolean concise24h = sp.getBoolean("announce_24h", true);
        int ratePct = sp.getInt("speech_rate_pct", 100);
        int theme = sp.getInt("theme_mode", 0);
        boolean dimMode = sp.getBoolean("dim_mode", false);
        int fontStyle = sp.getInt("font_style", 0);
        int fontScale = sp.getInt("font_scale", 100);
        int colorIdx = sp.getInt("digit_color_idx", 0);
        String pin = sp.getString("unlock_pin", "");
        String city = sp.getString("city_name", "北京");

        String rotLabel = rot == 0 ? "自动横竖屏" : (rot == 1 ? "锁定横屏" : "锁定竖屏");
        String fontLabel = (fontStyle >= 0 && fontStyle < FONT_LABELS.length) ? FONT_LABELS[fontStyle] : FONT_LABELS[0];
        String colorLabel = (colorIdx >= 0 && colorIdx < COLOR_LABELS.length) ? COLOR_LABELS[colorIdx] : COLOR_LABELS[0];
        String packLabel = (packIdx >= 0 && packIdx < FemaleVoicePlayer.PACK_LABELS.length)
            ? FemaleVoicePlayer.PACK_LABELS[packIdx] : FemaleVoicePlayer.PACK_LABELS[0];
        String windowLabel = limitEnabled ? (two(startH) + ":00–" + two(endH) + ":00（其余静音）") : "全天 24 小时";

        out.add("立即播报（" + packLabel + "）");
        out.add("播音员语音包：" + packLabel);
        out.add("播报格式：" + (concise24h ? "24小时简洁（时间+天气+气温）" : "12小时完整（含日期星期）"));
        out.add(String.format("播报语速：%.2fx（点击调节）", ratePct / 100f));
        out.add("自动报时：" + (chime == 0 ? "关闭" : (chime == 1 ? "整点" : "半点/整点")));
        out.add("报时时段：" + windowLabel);
        out.add("字体样式：" + fontLabel);
        out.add("字体大小：" + fontScale + "%（点击调节）");
        out.add("字体颜色：" + colorLabel);
        out.add("背景配色：" + (theme == 0 ? "曜石黑" : "翠荧绿"));
        out.add("夜间微光防烧屏：" + (dimMode ? "开（低亮+微移）" : "关"));
        out.add("锁定显示（防误触退出）");
        out.add("全屏显示（隐藏状态栏）：" + (full ? "开" : "关"));
        out.add("屏幕常亮：" + (keepOn ? "开" : "关"));
        out.add("屏幕方向：" + rotLabel);
        out.add("天气城市：" + city + "（点击切换/搜索）");
        out.add("刷新天气");
        out.add("自动校时：" + (autoSync ? "开" : "关"));
        out.add("立即 NTP 校时");
        out.add("后台运行：" + (bgRun ? "开" : "关"));
        out.add("开机自启（开机自动打开）：" + (autoBoot ? "开" : "关"));
        out.add("锁屏上显示（不解锁也显示）：" + (showOnLock ? "开" : "关"));
        out.add("24小时制：" + (is24 ? "开" : "关"));
        out.add("显示秒数：" + (showSec ? "开" : "关"));
        out.add("锁定密码：" + (pin.length() == 4 ? "已设置（点击修改）" : "未设置（长按解锁）"));
    }

    private void refreshSettingsItems() {
        if (settingsAdapter != null) {
            buildSettingsItems(settingsItems);
            settingsAdapter.notifyDataSetChanged();
        }
    }

    private void showSettingsDialog() {
        if (settingsDialog != null && settingsDialog.isShowing()) {
            refreshSettingsItems();
            return;
        }
        buildSettingsItems(settingsItems);
        settingsAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, settingsItems);

        ListView lv = new ListView(this);
        lv.setCacheColorHint(Color.TRANSPARENT);
        lv.setAdapter(settingsAdapter);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int which, long id) {
                boolean full = sp.getBoolean("fullscreen", true);
                boolean keepOn = sp.getBoolean("keep_on", true);
                int rot = sp.getInt("rot_mode", 1);
                boolean autoSync = sp.getBoolean("auto_sync", true);
                boolean bgRun = sp.getBoolean("bg_run", false);
                boolean autoBoot = sp.getBoolean("auto_start_boot", false);
                boolean showOnLock = sp.getBoolean("show_on_lock_screen", true);
                boolean is24 = sp.getBoolean("is_24h", true);
                boolean showSec = sp.getBoolean("show_sec", true);
                int chime = sp.getInt("chime_mode", 1);
                int theme = sp.getInt("theme_mode", 0);
                boolean dimMode = sp.getBoolean("dim_mode", false);

                switch (which) {
                    case 0:
                        speakNow();
                        break;
                    case 1:
                        showVoicePackDialog();
                        break;
                    case 2:
                        showAnnounceFormatDialog();
                        break;
                    case 3:
                        showSpeechRateDialog();
                        break;
                    case 4:
                        sp.edit().putInt("chime_mode", (chime + 1) % 3).apply();
                        break;
                    case 5:
                        showChimeWindowDialog();
                        break;
                    case 6:
                        showFontStyleDialog();
                        break;
                    case 7:
                        showFontSizeDialog();
                        break;
                    case 8:
                        showDigitColorDialog();
                        break;
                    case 9:
                        sp.edit().putInt("theme_mode", theme == 0 ? 1 : 0).apply();
                        applyAppearance();
                        break;
                    case 10:
                        boolean nextDim = !dimMode;
                        sp.edit().putBoolean("dim_mode", nextDim).apply();
                        lastDriftMinute = -1;
                        applyAppearance();
                        Toast.makeText(MainActivity.this,
                            nextDim ? "夜间微光模式已开启（防烧屏偏移）" : "已恢复标准亮度",
                            Toast.LENGTH_SHORT).show();
                        break;
                    case 11:
                        if (settingsDialog != null && settingsDialog.isShowing()) settingsDialog.dismiss();
                        setLocked(true);
                        return;
                    case 12:
                        boolean nextFull = !full;
                        sp.edit().putBoolean("fullscreen", nextFull).apply();
                        applyFullscreen(nextFull);
                        break;
                    case 13:
                        boolean nextKeep = !keepOn;
                        sp.edit().putBoolean("keep_on", nextKeep).apply();
                        applyKeepScreenOn(nextKeep);
                        break;
                    case 14:
                        int nextRot = (rot + 1) % 3;
                        sp.edit().putInt("rot_mode", nextRot).apply();
                        applyRotation(nextRot);
                        break;
                    case 15:
                        showCityDialog(null);
                        break;
                    case 16:
                        refreshWeatherAsync(false);
                        break;
                    case 17:
                        sp.edit().putBoolean("auto_sync", !autoSync).apply();
                        updateStatusLabel();
                        if (!autoSync) syncNtpAsync(false);
                        break;
                    case 18:
                        syncNtpAsync(false);
                        break;
                    case 19:
                        boolean nextBg = !bgRun;
                        sp.edit().putBoolean("bg_run", nextBg).apply();
                        if (nextBg) startService(new Intent(MainActivity.this, ClockService.class));
                        else stopService(new Intent(MainActivity.this, ClockService.class));
                        break;
                    case 20:
                        boolean nextBoot = !autoBoot;
                        sp.edit().putBoolean("auto_start_boot", nextBoot).apply();
                        Toast.makeText(MainActivity.this,
                            nextBoot ? "已开启开机自启（床头摆件推荐）" : "已关闭开机自启",
                            Toast.LENGTH_SHORT).show();
                        break;
                    case 21:
                        boolean nextLockShow = !showOnLock;
                        sp.edit().putBoolean("show_on_lock_screen", nextLockShow).apply();
                        applyShowOnLockScreen(nextLockShow);
                        Toast.makeText(MainActivity.this,
                            nextLockShow ? "已开启锁屏上显示（不解锁也显示）" : "已关闭锁屏上显示",
                            Toast.LENGTH_SHORT).show();
                        break;
                    case 22:
                        sp.edit().putBoolean("is_24h", !is24).apply();
                        break;
                    case 23:
                        sp.edit().putBoolean("show_sec", !showSec).apply();
                        applyAppearance();
                        break;
                    case 24:
                        showSetPinDialog();
                        break;
                }
                refreshSettingsItems();
                updateClock();
            }
        });

        settingsDialog = new AlertDialog.Builder(this)
            .setTitle("极简时钟设置（Android 2.3+）")
            .setView(lv)
            .setPositiveButton("完成", null)
            .create();
        settingsDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialog) {
                settingsDialog = null;
                settingsAdapter = null;
            }
        });
        settingsDialog.show();
    }

    private void showSetPinDialog() {
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        et.setHint("留空清除，或输入4位数字");
        new AlertDialog.Builder(this)
            .setTitle("设置解锁密码")
            .setView(et)
            .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    String val = et.getText().toString().trim();
                    if (val.length() == 0) {
                        sp.edit().putString("unlock_pin", "").apply();
                        refreshSettingsItems();
                        Toast.makeText(MainActivity.this, "已改为长按 2 秒解锁", Toast.LENGTH_SHORT).show();
                    } else if (val.length() == 4) {
                        sp.edit().putString("unlock_pin", val).apply();
                        refreshSettingsItems();
                        Toast.makeText(MainActivity.this, "已设置 4 位解锁密码", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(MainActivity.this, "请输入 4 位数字", Toast.LENGTH_SHORT).show();
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void showPinUnlockDialog(final String expected) {
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        new AlertDialog.Builder(this)
            .setTitle("输入 4 位密码解锁")
            .setView(et)
            .setPositiveButton("解锁", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    if (expected.equals(et.getText().toString().trim())) {
                        setLocked(false);
                    } else {
                        Toast.makeText(MainActivity.this, "密码错误", Toast.LENGTH_SHORT).show();
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyAppearance();
        handler.post(tickRunnable);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tickRunnable);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (settingsDialog != null && settingsDialog.isShowing()) {
            settingsDialog.dismiss();
        }
        settingsDialog = null;
        if (femalePlayer != null) {
            femalePlayer.release();
            femalePlayer = null;
        }
        super.onDestroy();
    }

    private static String two(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }
}
