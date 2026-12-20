package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Hardware-authentic 7-segment LED/VFD digital tube clock display with beveled hexagonal segments,
 * faint unlit ghost segments ("88:88"), subtle -6° tube slant, and calm colon blink.
 */
@Composable
fun SevenSegmentClockRow(
    hourText: String,
    minuteText: String,
    secondText: String,
    amPmLabel: String,
    showSeconds: Boolean,
    digitColor: Color,
    accentColor: Color,
    ghostColor: Color,
    colonAlpha: Float,
    digitSize: TextUnit,
    secondarySize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val mainHeightDp = (digitSize.value * 0.94f).dp
    val mainDigitW = mainHeightDp * 0.54f
    val mainGap = mainHeightDp * 0.11f
    val colonW = mainHeightDp * 0.22f

    val secHeightDp = (secondarySize.value * 0.92f).dp
    val secDigitW = secHeightDp * 0.54f
    val secGap = secHeightDp * 0.11f

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (amPmLabel.isNotEmpty()) {
            Text(
                text = amPmLabel,
                color = accentColor,
                fontSize = (secondarySize.value * 0.56f).sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(end = 8.dp, bottom = (mainHeightDp.value * 0.08f).dp),
            )
        }

        SegmentTextCanvas(
            text = "${hourText}:${minuteText}",
            heightDp = mainHeightDp,
            digitWidthDp = mainDigitW,
            gapDp = mainGap,
            colonWidthDp = colonW,
            activeColor = digitColor,
            colonColor = accentColor.copy(alpha = colonAlpha),
            ghostColor = ghostColor,
            colonGhostColor = ghostColor,
        )

        if (showSeconds) {
            Spacer(modifier = Modifier.width((mainHeightDp.value * 0.10f).dp))
            SegmentTextCanvas(
                text = secondText,
                heightDp = secHeightDp,
                digitWidthDp = secDigitW,
                gapDp = secGap,
                colonWidthDp = 0.dp,
                activeColor = accentColor,
                colonColor = accentColor,
                ghostColor = ghostColor,
                colonGhostColor = ghostColor,
                modifier = Modifier.padding(bottom = (mainHeightDp.value * 0.03f).dp),
            )
        }
    }
}

@Composable
private fun SegmentTextCanvas(
    text: String,
    heightDp: Dp,
    digitWidthDp: Dp,
    gapDp: Dp,
    colonWidthDp: Dp,
    activeColor: Color,
    colonColor: Color,
    ghostColor: Color,
    colonGhostColor: Color,
    modifier: Modifier = Modifier,
) {
    val totalUnits = text.fold(0f) { acc, ch ->
        acc + if (ch == ':') colonWidthDp.value else digitWidthDp.value
    } + gapDp.value * (text.length - 1).coerceAtLeast(0)

    Canvas(
        modifier = modifier
            .width(totalUnits.dp)
            .height(heightDp),
    ) {
        val h = size.height
        val digitW = digitWidthDp.toPx()
        val gap = gapDp.toPx()
        val colonW = colonWidthDp.toPx()
        val thick = (digitW * 0.185f).coerceAtLeast(2.5f)
        val segGap = (thick * 0.24f).coerceAtLeast(1.0f)
        val skew = 0.085f // Subtle -5° classic LED tube tilt

        var x = 0f
        for (idx in text.indices) {
            val ch = text[idx]
            if (ch == ':') {
                val r = (thick * 0.56f).coerceAtLeast(2.2f)
                val cx = x + colonW * 0.5f
                val topY = h * 0.30f
                val botY = h * 0.70f
                drawCircle(
                    color = colonGhostColor,
                    radius = r,
                    center = Offset(cx + (h * 0.5f - topY) * skew, topY),
                )
                drawCircle(
                    color = colonGhostColor,
                    radius = r,
                    center = Offset(cx + (h * 0.5f - botY) * skew, botY),
                )
                drawCircle(
                    color = colonColor,
                    radius = r,
                    center = Offset(cx + (h * 0.5f - topY) * skew, topY),
                )
                drawCircle(
                    color = colonColor,
                    radius = r,
                    center = Offset(cx + (h * 0.5f - botY) * skew, botY),
                )
                x += colonW + gap
            } else {
                val mask = if (ch in '0'..'9') SEGMENT_MASKS[ch - '0'] else 0
                drawSevenSegDigit(
                    left = x,
                    top = 0f,
                    w = digitW,
                    h = h,
                    t = thick,
                    g = segGap,
                    skew = skew,
                    mask = mask,
                    activeColor = activeColor,
                    ghostColor = ghostColor,
                )
                x += digitW + gap
            }
        }
    }
}

// Bit order: A(top), B(top-right), C(bot-right), D(bot), E(bot-left), F(top-left), G(mid)
private val SEGMENT_MASKS = intArrayOf(
    0b0111111, // 0
    0b0000110, // 1
    0b1011011, // 2
    0b1001111, // 3
    0b1100110, // 4
    0b1101101, // 5
    0b1111101, // 6
    0b0000111, // 7
    0b1111111, // 8
    0b1101111, // 9
)

private fun DrawScope.drawSevenSegDigit(
    left: Float,
    top: Float,
    w: Float,
    h: Float,
    t: Float,
    g: Float,
    skew: Float,
    mask: Int,
    activeColor: Color,
    ghostColor: Color,
) {
    val halfT = t * 0.5f
    val midY = top + h * 0.5f

    // Horizontal segments A, G, D
    drawHSeg(left + halfT + g, top, w - t - 2 * g, t, h, skew, if ((mask and 1) != 0) activeColor else ghostColor)
    drawHSeg(left + halfT + g, midY - halfT, w - t - 2 * g, t, h, skew, if ((mask and 64) != 0) activeColor else ghostColor)
    drawHSeg(left + halfT + g, top + h - t, w - t - 2 * g, t, h, skew, if ((mask and 8) != 0) activeColor else ghostColor)

    // Vertical segments F, B, E, C
    val vTop = top + halfT + g
    val vLen = (h * 0.5f) - halfT - 2 * g
    val vBot = midY + g
    drawVSeg(left, vTop, t, vLen, h, skew, if ((mask and 32) != 0) activeColor else ghostColor)
    drawVSeg(left + w - t, vTop, t, vLen, h, skew, if ((mask and 2) != 0) activeColor else ghostColor)
    drawVSeg(left, vBot, t, vLen, h, skew, if ((mask and 16) != 0) activeColor else ghostColor)
    drawVSeg(left + w - t, vBot, t, vLen, h, skew, if ((mask and 4) != 0) activeColor else ghostColor)
}

private fun DrawScope.drawHSeg(
    x: Float,
    y: Float,
    len: Float,
    t: Float,
    totalH: Float,
    skew: Float,
    color: Color,
) {
    if (len <= 2f) return
    val bevel = t * 0.5f
    val path = Path().apply {
        fun sx(px: Float, py: Float) = px + (totalH * 0.5f - py) * skew
        moveTo(sx(x, y + bevel), y + bevel)
        lineTo(sx(x + bevel, y), y)
        lineTo(sx(x + len - bevel, y), y)
        lineTo(sx(x + len, y + bevel), y + bevel)
        lineTo(sx(x + len - bevel, y + t), y + t)
        lineTo(sx(x + bevel, y + t), y + t)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawVSeg(
    x: Float,
    y: Float,
    t: Float,
    len: Float,
    totalH: Float,
    skew: Float,
    color: Color,
) {
    if (len <= 2f) return
    val bevel = t * 0.5f
    val path = Path().apply {
        fun sx(px: Float, py: Float) = px + (totalH * 0.5f - py) * skew
        moveTo(sx(x + bevel, y), y)
        lineTo(sx(x + t, y + bevel), y + bevel)
        lineTo(sx(x + t, y + len - bevel), y + len - bevel)
        lineTo(sx(x + bevel, y + len), y + len)
        lineTo(sx(x, y + len - bevel), y + len - bevel)
        lineTo(sx(x, y + bevel), y + bevel)
        close()
    }
    drawPath(path, color = color)
}
