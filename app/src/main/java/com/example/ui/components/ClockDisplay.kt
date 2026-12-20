package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CachedWeather
import com.example.data.ClockFontStyle
import com.example.ui.theme.ClockCondensedFamily
import com.example.ui.theme.ClockMonoFamily
import com.example.ui.theme.ClockSerifFamily
import com.example.ui.theme.ClockTechFamily
import com.example.ui.theme.LocalClockPalette
import com.example.viewmodel.ClockTick

@Composable
fun BigClockDigits(
    tick: ClockTick,
    showSeconds: Boolean,
    digitSize: TextUnit,
    secondarySize: TextUnit,
    fontStyle: ClockFontStyle = ClockFontStyle.SEVEN_SEGMENT,
    digitColor: Color = LocalClockPalette.current.primaryText,
    accentColor: Color = LocalClockPalette.current.accent,
    modifier: Modifier = Modifier,
) {
    val palette = LocalClockPalette.current
    // Subtle calm colon blink on even/odd seconds without extra animation loop overhead
    val secInt = tick.secondText.toIntOrNull() ?: 0
    val colonAlpha = if (secInt % 2 == 0) 1f else 0.30f

    if (fontStyle == ClockFontStyle.SEVEN_SEGMENT) {
        SevenSegmentClockRow(
            hourText = tick.hourText,
            minuteText = tick.minuteText,
            secondText = tick.secondText,
            amPmLabel = tick.amPmLabel,
            showSeconds = showSeconds,
            digitColor = digitColor,
            accentColor = accentColor,
            ghostColor = digitColor.copy(alpha = if (palette.isDark) 0.09f else 0.08f),
            colonAlpha = colonAlpha,
            digitSize = digitSize,
            secondarySize = secondarySize,
            modifier = modifier,
        )
        return
    }

    val fontFamily = when (fontStyle) {
        ClockFontStyle.MONO -> ClockMonoFamily
        ClockFontStyle.CONDENSED -> ClockCondensedFamily
        ClockFontStyle.TECH -> ClockTechFamily
        ClockFontStyle.SERIF -> ClockSerifFamily
        ClockFontStyle.SYSTEM -> FontFamily.Default
        ClockFontStyle.SEVEN_SEGMENT -> ClockMonoFamily
    }
    val letterSpacing = when (fontStyle) {
        ClockFontStyle.CONDENSED -> 1.sp
        ClockFontStyle.TECH -> 1.5.sp
        ClockFontStyle.SERIF -> (-1).sp
        ClockFontStyle.SYSTEM -> 0.sp
        else -> (-2).sp
    }
    val fontWeight = when (fontStyle) {
        ClockFontStyle.CONDENSED -> FontWeight.Bold
        ClockFontStyle.TECH -> FontWeight.SemiBold
        else -> FontWeight.Medium
    }

    val digitTextStyle = TextStyle(
        color = digitColor,
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontSize = digitSize,
        lineHeight = digitSize,
        fontFeatureSettings = "tnum",
    )
    val secTextStyle = TextStyle(
        color = accentColor,
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontSize = secondarySize,
        lineHeight = secondarySize,
        fontFeatureSettings = "tnum",
    )

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val mainSlotWidth = remember(fontFamily, fontWeight, digitSize, density) {
        var maxPx = 0
        for (d in '0'..'9') {
            val w = textMeasurer.measure(d.toString(), style = digitTextStyle).size.width
            if (w > maxPx) maxPx = w
        }
        with(density) { maxPx.toDp() }
    }
    val secSlotWidth = remember(fontFamily, fontWeight, secondarySize, density) {
        var maxPx = 0
        for (d in '0'..'9') {
            val w = textMeasurer.measure(d.toString(), style = secTextStyle).size.width
            if (w > maxPx) maxPx = w
        }
        with(density) { maxPx.toDp() }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (tick.amPmLabel.isNotEmpty()) {
            Text(
                text = tick.amPmLabel,
                color = accentColor,
                fontSize = (secondarySize.value * 0.62f).sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .padding(end = 10.dp, bottom = (digitSize.value * 0.14f).dp),
            )
        }

        FixedDigitGroup(
            text = tick.hourText,
            style = digitTextStyle,
            slotWidth = mainSlotWidth,
            extraSpacing = letterSpacing,
        )
        Text(
            text = ":",
            color = accentColor,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = digitSize,
            lineHeight = digitSize,
            modifier = Modifier
                .alpha(colonAlpha)
                .padding(horizontal = 2.dp),
        )
        FixedDigitGroup(
            text = tick.minuteText,
            style = digitTextStyle,
            slotWidth = mainSlotWidth,
            extraSpacing = letterSpacing,
        )

        if (showSeconds) {
            Spacer(modifier = Modifier.width(8.dp))
            FixedDigitGroup(
                text = tick.secondText,
                style = secTextStyle,
                slotWidth = secSlotWidth,
                extraSpacing = 0.sp,
                modifier = Modifier.padding(bottom = (digitSize.value * 0.1f).dp),
            )
        }
    }
}

@Composable
private fun FixedDigitGroup(
    text: String,
    style: TextStyle,
    slotWidth: androidx.compose.ui.unit.Dp,
    extraSpacing: TextUnit,
    modifier: Modifier = Modifier,
) {
    val gap = if (extraSpacing.value > 0f) extraSpacing.value.dp else 0.dp
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        text.forEach { ch ->
            Box(
                modifier = Modifier.width(slotWidth),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ch.toString(),
                    style = style,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun DateLunarBlock(
    tick: ClockTick,
    centered: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalClockPalette.current
    val lunar = tick.lunarInfo
    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = tick.dateLabel,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.5.sp,
                ),
                color = palette.primaryText,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.surfaceAlt)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = tick.weekdayLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.secondaryText,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${lunar.ganzhiYear}${lunar.zodiac}年 · ${lunar.shortLabel}",
                style = MaterialTheme.typography.bodyLarge,
                color = palette.secondaryText,
            )
            lunar.highlightTag?.let { tag ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.accent.copy(alpha = 0.18f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.accent,
                    )
                }
            }
        }
    }
}

@Composable
fun WeatherCard(
    weather: CachedWeather?,
    cityName: String,
    loading: Boolean,
    error: String?,
    compact: Boolean,
    onRefreshClick: () -> Unit,
    onCityClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalClockPalette.current
    Surface(
        modifier = modifier
            .testTag("weather_card")
            .clickable(onClick = onCityClick),
        shape = RoundedCornerShape(20.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.outline),
    ) {
        if (weather == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_weather_cloud),
                        contentDescription = null,
                        tint = palette.secondaryText,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = if (loading) "正在获取${cityName}天气…" else (error ?: "点击获取实时天气"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = palette.accent,
                    )
                } else {
                    Text(
                        text = "重试",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onRefreshClick)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        } else if (compact) {
            // Compact card for landscape side rail
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(weatherIconRes(weather.weatherCode)),
                            contentDescription = weather.conditionText,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = weather.cityName,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.secondaryText,
                        )
                    }
                    Text(
                        text = weather.conditionText,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.primaryText,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = "${weather.tempC}°",
                        fontFamily = ClockMonoFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 30.sp,
                        color = palette.primaryText,
                    )
                    Text(
                        text = "${weather.tempMinC}°/${weather.tempMaxC}°  湿度${weather.humidity}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryText,
                    )
                }
            }
        } else {
            // Full card for portrait layout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(weatherIconRes(weather.weatherCode)),
                            contentDescription = weather.conditionText,
                            tint = palette.accent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = weather.cityName,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primaryText,
                            )
                            Text(
                                text = weather.conditionText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.accent,
                            )
                        }
                        Text(
                            text = "${weather.tempMinC}°~${weather.tempMaxC}° · 湿度 ${weather.humidity}% · 风速 ${weather.windKmh}km/h",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondaryText,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(14.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent,
                        )
                    }
                    Text(
                        text = "${weather.tempC}°",
                        fontFamily = ClockMonoFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 32.sp,
                        color = palette.primaryText,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusBadgeRow(
    syncStatusText: String,
    syncing: Boolean,
    keepScreenOn: Boolean,
    backgroundRunning: Boolean,
    autoTimeSync: Boolean,
    chimeEnabled: Boolean,
    onSyncTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        StatusPill(
            text = if (syncing) "校时中" else if (autoTimeSync) syncStatusText.take(14) else "本地时间",
            active = autoTimeSync && !syncStatusText.contains("失败"),
            iconRes = R.drawable.ic_sync,
            onClick = onSyncTap,
            testTag = "status_sync_pill",
        )
        if (keepScreenOn) {
            TinyIndicator(text = "常亮")
        }
        if (backgroundRunning) {
            TinyIndicator(text = "后台")
        }
        if (chimeEnabled) {
            TinyIndicator(text = "报时")
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    active: Boolean,
    iconRes: Int,
    onClick: () -> Unit,
    testTag: String,
) {
    val palette = LocalClockPalette.current
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (active) palette.accent.copy(alpha = 0.14f) else palette.surface,
        border = BorderStroke(1.dp, if (active) palette.accent.copy(alpha = 0.35f) else palette.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (active) palette.accent else palette.secondaryText,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) palette.accent else palette.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TinyIndicator(text: String) {
    val palette = LocalClockPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.surface)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = palette.secondaryText,
        )
    }
}

private fun weatherIconRes(code: Int): Int = when (code) {
    0, 1 -> R.drawable.ic_weather_sun
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99 -> R.drawable.ic_weather_rain
    71, 73, 75, 77, 85, 86 -> R.drawable.ic_weather_snow
    else -> R.drawable.ic_weather_cloud
}
