package com.liteclock.legacy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/**
 * Pure Android 2.3 (API 9+) 7-segment LED/VFD digital tube clock View.
 * Draws beveled hexagonal segments with faint ghost "88:88" unlit segments and subtle slant.
 */
public class SevenSegmentClockView extends View {

    // Bit order: A(top), B(top-right), C(bot-right), D(bot), E(bot-left), F(top-left), G(mid)
    private static final int[] SEGMENT_MASKS = {
        0x3F, // 0
        0x06, // 1
        0x5B, // 2
        0x4F, // 3
        0x66, // 4
        0x6D, // 5
        0x7D, // 6
        0x07, // 7
        0x7F, // 8
        0x6F  // 9
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private String hourText = "00";
    private String minuteText = "00";
    private String secondText = "00";
    private boolean showSeconds = true;
    private boolean colonBright = true;

    private int digitColor = Color.parseColor("#FFF5F2EB");
    private int accentColor = Color.parseColor("#FFFF9F43");
    private int ghostColor = Color.parseColor("#18F5F2EB");
    private float mainHeightPx = 120f;

    public SevenSegmentClockView(Context context) {
        super(context);
        init();
    }

    public SevenSegmentClockView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SevenSegmentClockView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        init();
    }

    private void init() {
        paint.setStyle(Paint.Style.FILL);
    }

    public void setTime(String hour, String minute, String second, boolean showSec, boolean colonOn) {
        this.hourText = (hour != null && hour.length() >= 2) ? hour.substring(0, 2) : "00";
        this.minuteText = (minute != null && minute.length() >= 2) ? minute.substring(0, 2) : "00";
        this.secondText = (second != null && second.length() >= 2) ? second.substring(0, 2) : "00";
        this.showSeconds = showSec;
        this.colonBright = colonOn;
        requestLayoutIfNeeded();
        invalidate();
    }

    public void setColors(int mainColor, int secAndColonColor) {
        this.digitColor = mainColor;
        this.accentColor = secAndColonColor;
        this.ghostColor = Color.argb(24, Color.red(mainColor), Color.green(mainColor), Color.blue(mainColor));
        invalidate();
    }

    public void setDigitHeightPx(float px) {
        if (px < 24f) px = 24f;
        if (Math.abs(this.mainHeightPx - px) > 0.5f) {
            this.mainHeightPx = px;
            requestLayout();
            invalidate();
        }
    }

    private boolean lastShowSec = true;
    private void requestLayoutIfNeeded() {
        if (lastShowSec != showSeconds) {
            lastShowSec = showSeconds;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float h = mainHeightPx;
        float w = computeTotalWidth(h);
        int desiredW = Math.round(w) + getPaddingLeft() + getPaddingRight() + 8;
        int desiredH = Math.round(h) + getPaddingTop() + getPaddingBottom() + 4;
        setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec), resolveSize(desiredH, heightMeasureSpec));
    }

    private float computeTotalWidth(float h) {
        float dW = h * 0.54f;
        float gap = h * 0.11f;
        float colonW = h * 0.22f;
        float mainW = dW * 4f + colonW + gap * 4f;
        if (!showSeconds) return mainW;
        float secH = h * 0.42f;
        float secW = secH * 0.54f;
        float secGap = secH * 0.11f;
        return mainW + h * 0.12f + secW * 2f + secGap;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float availW = getWidth() - getPaddingLeft() - getPaddingRight() - 8;
        float availH = getHeight() - getPaddingTop() - getPaddingBottom() - 4;
        float h = Math.min(mainHeightPx, availH > 0 ? availH : mainHeightPx);
        float neededW = computeTotalWidth(h);
        if (availW > 0 && neededW > availW) {
            h = h * (availW / neededW);
            neededW = availW;
        }
        float startX = getPaddingLeft() + ((getWidth() - getPaddingLeft() - getPaddingRight() - neededW) * 0.5f);
        float startY = getPaddingTop() + ((getHeight() - getPaddingTop() - getPaddingBottom() - h) * 0.5f);

        float dW = h * 0.54f;
        float gap = h * 0.11f;
        float colonW = h * 0.22f;
        float thick = Math.max(2.5f, dW * 0.185f);
        float segGap = Math.max(1.0f, thick * 0.24f);
        float skew = 0.085f;

        float x = startX;
        drawChar(canvas, hourText.charAt(0), x, startY, dW, h, thick, segGap, skew, digitColor);
        x += dW + gap;
        drawChar(canvas, hourText.charAt(1), x, startY, dW, h, thick, segGap, skew, digitColor);
        x += dW + gap;

        // Colon dots
        float r = Math.max(2.2f, thick * 0.56f);
        float cx = x + colonW * 0.5f;
        float topY = startY + h * 0.30f;
        float botY = startY + h * 0.70f;
        float tx = cx + (h * 0.5f - (topY - startY)) * skew;
        float bx = cx + (h * 0.5f - (botY - startY)) * skew;
        paint.setColor(ghostColor);
        canvas.drawCircle(tx, topY, r, paint);
        canvas.drawCircle(bx, botY, r, paint);
        int colAlpha = colonBright ? 255 : 80;
        paint.setColor(Color.argb(colAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
        canvas.drawCircle(tx, topY, r, paint);
        canvas.drawCircle(bx, botY, r, paint);
        x += colonW + gap;

        drawChar(canvas, minuteText.charAt(0), x, startY, dW, h, thick, segGap, skew, digitColor);
        x += dW + gap;
        drawChar(canvas, minuteText.charAt(1), x, startY, dW, h, thick, segGap, skew, digitColor);
        x += dW;

        if (showSeconds) {
            float secH = h * 0.42f;
            float secW = secH * 0.54f;
            float secGap = secH * 0.11f;
            float secT = Math.max(2.0f, secW * 0.185f);
            float secSegGap = Math.max(0.8f, secT * 0.24f);
            float secY = startY + h - secH;
            x += h * 0.12f;
            drawChar(canvas, secondText.charAt(0), x, secY, secW, secH, secT, secSegGap, skew, accentColor);
            x += secW + secGap;
            drawChar(canvas, secondText.charAt(1), x, secY, secW, secH, secT, secSegGap, skew, accentColor);
        }
    }

    private void drawChar(Canvas canvas, char ch, float left, float top, float w, float h, float t, float g, float skew, int activeColor) {
        int mask = (ch >= '0' && ch <= '9') ? SEGMENT_MASKS[ch - '0'] : 0;
        float halfT = t * 0.5f;
        float midY = top + h * 0.5f;
        float hLen = w - t - 2f * g;
        float vTop = top + halfT + g;
        float vLen = (h * 0.5f) - halfT - 2f * g;
        float vBot = midY + g;

        drawHSeg(canvas, left + halfT + g, top, hLen, t, top, h, skew, (mask & 1) != 0 ? activeColor : ghostColor);
        drawHSeg(canvas, left + halfT + g, midY - halfT, hLen, t, top, h, skew, (mask & 64) != 0 ? activeColor : ghostColor);
        drawHSeg(canvas, left + halfT + g, top + h - t, hLen, t, top, h, skew, (mask & 8) != 0 ? activeColor : ghostColor);

        drawVSeg(canvas, left, vTop, t, vLen, top, h, skew, (mask & 32) != 0 ? activeColor : ghostColor);
        drawVSeg(canvas, left + w - t, vTop, t, vLen, top, h, skew, (mask & 2) != 0 ? activeColor : ghostColor);
        drawVSeg(canvas, left, vBot, t, vLen, top, h, skew, (mask & 16) != 0 ? activeColor : ghostColor);
        drawVSeg(canvas, left + w - t, vBot, t, vLen, top, h, skew, (mask & 4) != 0 ? activeColor : ghostColor);
    }

    private void drawHSeg(Canvas canvas, float x, float y, float len, float t, float boxTop, float boxH, float skew, int color) {
        if (len <= 2f) return;
        float b = t * 0.5f;
        float mid = boxTop + boxH * 0.5f;
        path.reset();
        path.moveTo(x + (mid - (y + b)) * skew, y + b);
        path.lineTo(x + b + (mid - y) * skew, y);
        path.lineTo(x + len - b + (mid - y) * skew, y);
        path.lineTo(x + len + (mid - (y + b)) * skew, y + b);
        path.lineTo(x + len - b + (mid - (y + t)) * skew, y + t);
        path.lineTo(x + b + (mid - (y + t)) * skew, y + t);
        path.close();
        paint.setColor(color);
        canvas.drawPath(path, paint);
    }

    private void drawVSeg(Canvas canvas, float x, float y, float t, float len, float boxTop, float boxH, float skew, int color) {
        if (len <= 2f) return;
        float b = t * 0.5f;
        float mid = boxTop + boxH * 0.5f;
        path.reset();
        path.moveTo(x + b + (mid - y) * skew, y);
        path.lineTo(x + t + (mid - (y + b)) * skew, y + b);
        path.lineTo(x + t + (mid - (y + len - b)) * skew, y + len - b);
        path.lineTo(x + b + (mid - (y + len)) * skew, y + len);
        path.lineTo(x + (mid - (y + len - b)) * skew, y + len - b);
        path.lineTo(x + (mid - (y + b)) * skew, y + b);
        path.close();
        paint.setColor(color);
        canvas.drawPath(path, paint);
    }
}
