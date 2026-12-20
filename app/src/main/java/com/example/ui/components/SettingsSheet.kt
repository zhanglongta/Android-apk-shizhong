package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AnnounceFormat
import com.example.data.ChimeMode
import com.example.data.ClockDigitColor
import com.example.data.ClockFontStyle
import com.example.data.ClockSettings
import com.example.data.ClockThemeMode
import com.example.data.RotationMode
import com.example.data.UnlockMethod
import com.example.data.VoicePackOption
import com.example.ui.theme.LocalClockPalette
import com.example.ui.theme.paletteFor
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: ClockSettings,
    syncStatusText: String,
    syncingTime: Boolean,
    weatherLoading: Boolean,
    onDismiss: () -> Unit,
    onLockNow: () -> Unit,
    onFullscreenChange: (Boolean) -> Unit,
    onThemeChange: (ClockThemeMode) -> Unit,
    onFontStyleChange: (ClockFontStyle) -> Unit,
    onFontSizeScaleChange: (Float) -> Unit,
    onDigitColorChange: (ClockDigitColor) -> Unit,
    on24HourChange: (Boolean) -> Unit,
    onShowSecondsChange: (Boolean) -> Unit,
    onDimModeChange: (Boolean) -> Unit,
    onChimeModeChange: (ChimeMode) -> Unit,
    onVoicePackChange: (VoicePackOption) -> Unit,
    onAnnounceFormatChange: (AnnounceFormat) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onQuietHoursChange: (Boolean) -> Unit,
    onChimeStartHourChange: (Int) -> Unit,
    onChimeEndHourChange: (Int) -> Unit,
    onChimeWindowPreset: (Int, Int) -> Unit,
    onSpeakNow: () -> Unit,
    onAutoSyncChange: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onBackgroundChange: (Boolean) -> Unit,
    onAutoStartBootChange: (Boolean) -> Unit,
    onShowOnLockScreenChange: (Boolean) -> Unit,
    onRotationChange: (RotationMode) -> Unit,
    onBlockVolumeChange: (Boolean) -> Unit,
    onUnlockMethodChange: (UnlockMethod) -> Unit,
    onResetPin: () -> Unit,
    onOpenCityPicker: () -> Unit,
    onRefreshWeather: () -> Unit,
) {
    val palette = LocalClockPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        contentColor = palette.primaryText,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "时钟设置",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.primaryText,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭设置",
                        tint = palette.secondaryText,
                    )
                }
            }
            HorizontalDivider(color = palette.outline)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Quick Controls
                SectionCard(title = "常用控制") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QuickActionButton(
                            label = "立即报时",
                            iconRes = R.drawable.ic_volume_up,
                            onClick = onSpeakNow,
                            testTag = "settings_quick_speak",
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionButton(
                            label = "锁定显示",
                            iconRes = R.drawable.ic_lock,
                            onClick = onLockNow,
                            testTag = "settings_quick_lock",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    ToggleRow("全屏显示", "隐藏系统状态栏与导航栏", settings.fullscreenMode, onFullscreenChange)
                    ToggleRow("屏幕常亮", "作为桌面/床头钟保持亮屏不休眠", settings.keepScreenOn, onKeepScreenOnChange)
                    ToggleRow("后台运行", "通知栏常驻并支持后台定时报时", settings.backgroundRunning, onBackgroundChange)
                    ToggleRow("开机自启", "开机后自动打开时钟（床头摆件推荐）", settings.autoStartOnBoot, onAutoStartBootChange)
                    ToggleRow("锁屏上显示", "不解锁也显示在锁屏上方并自动亮屏", settings.showOnLockScreen, onShowOnLockScreenChange)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "横竖屏方向",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                    )
                    Spacer(Modifier.height(8.dp))
                    SegmentRow(
                        options = RotationMode.entries.map { it to it.label },
                        selected = settings.rotationMode,
                        onSelect = onRotationChange,
                    )
                }

                // 2. Voice Announcement (4 offline broadcast packs, 24h concise / 12h full)
                SectionCard(title = "语音报时（4 款离线播音包）") {
                    SegmentRow(
                        options = ChimeMode.entries.map { it to it.label },
                        selected = settings.chimeMode,
                        onSelect = onChimeModeChange,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "播音员语音包",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoicePackOption.entries.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEach { pack ->
                                    val selected = settings.voicePack == pack
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("voice_pack_${pack.name.lowercase()}")
                                            .clickable { onVoicePackChange(pack) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.surfaceAlt,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) palette.accent else palette.outline,
                                        ),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        ) {
                                            Text(
                                                text = pack.label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = if (selected) palette.accent else palette.primaryText,
                                            )
                                            Text(
                                                text = pack.desc,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.secondaryText,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "播报格式",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                    )
                    Spacer(Modifier.height(6.dp))
                    SegmentRow(
                        options = AnnounceFormat.entries.map { it to it.label },
                        selected = settings.announceFormat,
                        onSelect = onAnnounceFormatChange,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (settings.announceFormat == AnnounceFormat.CONCISE_24H) {
                            "示例：现在是20点30分，今日天气晴，气温12度。（逗号自然停顿）"
                        } else {
                            "示例：现在是晚上8点半，今天是12月19日，星期六，今日天气晴，气温12度。"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryText,
                    )
                    Spacer(Modifier.height(12.dp))
                    val speedPct = (settings.speechRate * 100f).roundToInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "播报语速（不变调）",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.secondaryText,
                        )
                        Text(
                            text = String.format("%.2fx（%d%%）", settings.speechRate, speedPct),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent,
                        )
                    }
                    Slider(
                        value = settings.speechRate,
                        onValueChange = { raw ->
                            val snapped = (raw * 20f).roundToInt() / 20f
                            onSpeechRateChange(snapped)
                        },
                        valueRange = 0.75f..1.50f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_speech_rate_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent,
                            inactiveTrackColor = palette.surfaceAlt,
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0.85f to "慢 0.85x", 1.0f to "标准 1.0x", 1.2f to "快 1.2x", 1.35f to "极快 1.35x")
                            .forEach { (preset, label) ->
                                val selected = kotlin.math.abs(settings.speechRate - preset) < 0.03f
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSpeechRateChange(preset) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceAlt,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) palette.accent else palette.outline,
                                    ),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) palette.accent else palette.primaryText,
                                        )
                                    }
                                }
                            }
                    }
                    Spacer(Modifier.height(10.dp))
                    val startLabel = String.format("%02d:00", settings.chimeStartHour)
                    val endLabel = String.format("%02d:00", settings.chimeEndHour)
                    ToggleRow(
                        title = "限制报时时段（避免扰民）",
                        subtitle = if (settings.quietHoursEnabled) {
                            "仅在 $startLabel–$endLabel 自动报时（含首尾整点），其余时段静音"
                        } else {
                            "已关闭时段限制，全天 24 小时均自动报时"
                        },
                        checked = settings.quietHoursEnabled,
                        onCheckedChange = onQuietHoursChange,
                    )
                    if (settings.quietHoursEnabled) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HourStepperBox(
                                label = "开始时间",
                                hour = settings.chimeStartHour,
                                onDecrement = { onChimeStartHourChange((settings.chimeStartHour + 23) % 24) },
                                onIncrement = { onChimeStartHourChange((settings.chimeStartHour + 1) % 24) },
                                testTagPrefix = "chime_start",
                                modifier = Modifier.weight(1f),
                            )
                            HourStepperBox(
                                label = "结束时间",
                                hour = settings.chimeEndHour,
                                onDecrement = { onChimeEndHourChange((settings.chimeEndHour + 23) % 24) },
                                onIncrement = { onChimeEndHourChange((settings.chimeEndHour + 1) % 24) },
                                testTagPrefix = "chime_end",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                Triple(7, 22, "7–22点"),
                                Triple(8, 22, "8–22点"),
                                Triple(8, 21, "8–21点"),
                                Triple(9, 20, "9–20点"),
                            ).forEach { (st, ed, label) ->
                                val selected = settings.chimeStartHour == st && settings.chimeEndHour == ed
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("chime_preset_${st}_$ed")
                                        .clickable { onChimeWindowPreset(st, ed) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceAlt,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) palette.accent else palette.outline,
                                    ),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            ),
                                            color = if (selected) palette.accent else palette.primaryText,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionRow(
                        label = "立即试听（${settings.voicePack.label}）",
                        sublabel = "语句级自然裁切，逗号停顿舒缓清晰",
                        actionText = "试听",
                        iconRes = R.drawable.ic_volume_up,
                        onClick = onSpeakNow,
                        testTag = "settings_speak_now_button",
                    )
                }

                // 3. Appearance & Clock Typography
                SectionCard(title = "外观与字体") {
                    Text(
                        text = "配色主题",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ClockThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            val preview = paletteFor(mode)
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_${mode.name.lowercase()}")
                                    .clickable { onThemeChange(mode) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.surfaceAlt,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) palette.accent else palette.outline,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(preview.bg),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .align(Alignment.Center)
                                                .clip(CircleShape)
                                                .background(preview.accent),
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) palette.accent else palette.primaryText,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "字体样式",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ClockFontStyle.entries.chunked(3).forEach { rowItems ->
                            SegmentRow(
                                options = rowItems.map { it to it.label },
                                selected = settings.fontStyle,
                                onSelect = onFontStyleChange,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "时间字体大小",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.secondaryText,
                        )
                        Text(
                            text = "${(settings.fontSizeScale * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent,
                        )
                    }
                    Slider(
                        value = settings.fontSizeScale,
                        onValueChange = { raw ->
                            val snapped = (raw * 20f).roundToInt() / 20f
                            onFontSizeScaleChange(snapped)
                        },
                        valueRange = 0.70f..1.35f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_font_size_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent,
                            inactiveTrackColor = palette.surfaceAlt,
                        ),
                    )

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "字体颜色",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ClockDigitColor.entries.forEach { colorOpt ->
                            val selected = settings.digitColor == colorOpt
                            val swatchColor = if (colorOpt == ClockDigitColor.THEME_DEFAULT) {
                                palette.primaryText
                            } else {
                                Color(colorOpt.argb)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("digit_color_${colorOpt.name.lowercase()}")
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onDigitColorChange(colorOpt) }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) palette.accent.copy(alpha = 0.25f) else Color.Transparent)
                                        .padding(3.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Surface(
                                        modifier = Modifier.size(24.dp),
                                        shape = CircleShape,
                                        color = swatchColor,
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) palette.accent else palette.outline,
                                        ),
                                    ) {}
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = colorOpt.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) palette.accent else palette.secondaryText,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    ToggleRow("24 小时制", "关闭后显示上午/下午", settings.is24Hour, on24HourChange)
                    ToggleRow("显示秒数", "精确到秒级跳动", settings.showSeconds, onShowSecondsChange)
                    ToggleRow("夜间微光防烧屏", "降低亮度并每分钟微移位置", settings.dimMode, onDimModeChange)
                }

                // 4. Auto Time Calibration
                SectionCard(title = "网络自动校时") {
                    ToggleRow("开启自动校时", "使用 NTP 网络标准时间校准显示", settings.autoTimeSync, onAutoSyncChange)
                    Spacer(Modifier.height(4.dp))
                    ActionRow(
                        label = "当前状态：$syncStatusText",
                        sublabel = "优先阿里云 NTP，失败自动切换 HTTP 校时",
                        actionText = if (syncingTime) "校时中…" else "立即校时",
                        iconRes = R.drawable.ic_sync,
                        onClick = onSyncNow,
                        testTag = "settings_sync_now_button",
                    )
                }

                // 5. Weather City
                SectionCard(title = "天气与城市") {
                    ActionRow(
                        label = "当前城市：${settings.cityName}",
                        sublabel = "点击切换城市或开启自动定位",
                        actionText = "切换城市",
                        iconRes = R.drawable.ic_location,
                        onClick = onOpenCityPicker,
                        testTag = "settings_city_button",
                    )
                    Spacer(Modifier.height(6.dp))
                    ActionRow(
                        label = "实时气象数据",
                        sublabel = "来源 Open-Meteo 免费气象接口",
                        actionText = if (weatherLoading) "更新中…" else "刷新天气",
                        iconRes = R.drawable.ic_weather_sun,
                        onClick = onRefreshWeather,
                        testTag = "settings_refresh_weather_button",
                    )
                }

                // 6. Display Lock Settings
                SectionCard(title = "锁定设置（防误触退出）") {
                    ToggleRow("锁定时屏蔽音量键", "防止误按音量键打扰休息", settings.blockVolumeKeysWhenLocked, onBlockVolumeChange)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "解锁方式",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                    )
                    Spacer(Modifier.height(8.dp))
                    SegmentRow(
                        options = UnlockMethod.entries.map { it to it.label },
                        selected = settings.unlockMethod,
                        onSelect = onUnlockMethodChange,
                    )
                    if (settings.unlockMethod == UnlockMethod.PIN || settings.unlockPin.length == 4) {
                        Spacer(Modifier.height(8.dp))
                        ActionRow(
                            label = if (settings.unlockPin.length == 4) "已设置 4 位解锁密码" else "未设置密码",
                            sublabel = "用于解锁显示屏幕",
                            actionText = "修改密码",
                            iconRes = R.drawable.ic_lock,
                            onClick = onResetPin,
                            testTag = "settings_reset_pin_button",
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "提示：锁定后返回键与屏幕按钮全部屏蔽；如需同时屏蔽 Home/多任务键，可在锁定界面点击“开启系统屏幕固定”。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                    )
                }

                // Compact compatibility & footprint note
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.surfaceAlt.copy(alpha = 0.65f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "精简架构说明",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.primaryText,
                        )
                        Text(
                            text = "已内置 4 款紧凑型 IMA-ADPCM 播音语音包（女主持人 / 男主持人 / 甜美女声 / 阳光男声，合计约 1.36MB），按语句自然裁切与逗号停顿播报，支持 Android 2.3+（legacy-android2/）全离线运行。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.secondaryText,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalClockPalette.current
    Surface(
        modifier = modifier
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = palette.accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = palette.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accent,
            )
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val palette = LocalClockPalette.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = palette.bg.copy(alpha = if (palette.isDark) 0.45f else 0.55f),
        border = BorderStroke(1.dp, palette.outline),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accent,
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun HourStepperBox(
    label: String,
    hour: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalClockPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = palette.surfaceAlt,
        border = BorderStroke(1.dp, palette.outline),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondaryText,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_minus")
                        .clip(CircleShape)
                        .clickable(onClick = onDecrement)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.accent,
                    )
                }
                Text(
                    text = String.format("%02d:00", hour),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.primaryText,
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_plus")
                        .clip(CircleShape)
                        .clickable(onClick = onIncrement)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalClockPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.primaryText,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
                uncheckedThumbColor = palette.secondaryText,
                uncheckedTrackColor = palette.surfaceAlt,
                uncheckedBorderColor = palette.outline,
            ),
        )
    }
}

@Composable
private fun <T> SegmentRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val palette = LocalClockPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(value) },
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) palette.accent else palette.surfaceAlt,
                border = BorderStroke(1.dp, if (isSelected) palette.accent else palette.outline),
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (isSelected) palette.onAccent else palette.primaryText,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionRow(
    label: String,
    sublabel: String,
    actionText: String,
    iconRes: Int,
    onClick: () -> Unit,
    testTag: String,
) {
    val palette = LocalClockPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = palette.secondaryText,
                modifier = Modifier.size(18.dp),
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.primaryText,
                )
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondaryText,
                )
            }
        }
        Surface(
            modifier = Modifier
                .testTag(testTag)
                .clickable(onClick = onClick),
            shape = RoundedCornerShape(10.dp),
            color = palette.accent.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
        ) {
            Text(
                text = actionText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accent,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}
