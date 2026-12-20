package com.liteclock.legacy;

import java.util.Calendar;

/**
 * Pure Java Chinese Lunar Calendar (1900-2100), compatible with Android 2.3 (API 9).
 */
public final class LunarCalendar {

    private static final long[] LUNAR_INFO = {
        0x04bd8, 0x04ae0, 0x0a570, 0x054d5, 0x0d260, 0x0d950, 0x16554, 0x056a0, 0x09ad0, 0x055d2,
        0x04ae0, 0x0a5b6, 0x0a4d0, 0x0d250, 0x1d255, 0x0b540, 0x0d6a0, 0x0ada2, 0x095b0, 0x14977,
        0x04970, 0x0a4b0, 0x0b4b5, 0x06a50, 0x06d40, 0x1ab54, 0x02b60, 0x09570, 0x052f2, 0x04970,
        0x06566, 0x0d4a0, 0x0ea50, 0x06e95, 0x05ad0, 0x02b60, 0x186e3, 0x092e0, 0x1c8d7, 0x0c950,
        0x0d4a0, 0x1d8a6, 0x0b550, 0x056a0, 0x1a5b4, 0x025d0, 0x092d0, 0x0d2b2, 0x0a950, 0x0b557,
        0x06ca0, 0x0b550, 0x15355, 0x04da0, 0x0a5b0, 0x14573, 0x052b0, 0x0a9a8, 0x0e950, 0x06aa0,
        0x0aea6, 0x0ab50, 0x04b60, 0x0aae4, 0x0a570, 0x05260, 0x0f263, 0x0d950, 0x05b57, 0x056a0,
        0x096d0, 0x04dd5, 0x04ad0, 0x0a4d0, 0x0d4d4, 0x0d250, 0x0d558, 0x0b540, 0x0b6a0, 0x195a6,
        0x095b0, 0x049b0, 0x0a974, 0x0a4b0, 0x0b27a, 0x06a50, 0x06d40, 0x0af46, 0x0ab60, 0x09570,
        0x04af5, 0x04970, 0x064b0, 0x074a3, 0x0ea50, 0x06b58, 0x055c0, 0x0ab60, 0x096d5, 0x092e0,
        0x0c960, 0x0d954, 0x0d4a0, 0x0da50, 0x07552, 0x056a0, 0x0abb7, 0x025d0, 0x092d0, 0x0cab5,
        0x0a950, 0x0b4a0, 0x0baa4, 0x0ad50, 0x055d9, 0x04ba0, 0x0a5b0, 0x15176, 0x052b0, 0x0a930,
        0x07954, 0x06aa0, 0x0ad50, 0x05b52, 0x04b60, 0x0a6e6, 0x0a4e0, 0x0d260, 0x0ea65, 0x0d530,
        0x05aa0, 0x076a3, 0x096d0, 0x04afb, 0x04ad0, 0x0a4d0, 0x1d0b6, 0x0d250, 0x0d520, 0x0dd45,
        0x0b5a0, 0x056d0, 0x055b2, 0x049b0, 0x0a577, 0x0a4b0, 0x0aa50, 0x1b255, 0x06d20, 0x0ada0,
        0x14b63, 0x09370, 0x049f8, 0x04970, 0x064b0, 0x168a6, 0x0ea50, 0x06b20, 0x1a6c4, 0x0aae0,
        0x0a2e0, 0x0d2e3, 0x0c960, 0x0d557, 0x0d4a0, 0x0da50, 0x05d55, 0x056a0, 0x0a6d0, 0x055d4,
        0x052d0, 0x0a9b8, 0x0a950, 0x0b4a0, 0x0b6a6, 0x0ad50, 0x055a0, 0x0aba4, 0x0a5b0, 0x052b0,
        0x0b273, 0x06930, 0x07337, 0x06aa0, 0x0ad50, 0x14b55, 0x04b60, 0x0a570, 0x054e4, 0x0d160,
        0x0e968, 0x0d520, 0x0daa0, 0x16aa6, 0x056d0, 0x04ae0, 0x0a9d4, 0x0a2d0, 0x0d150, 0x0f252,
        0x0d520
    };

    private static final String[] STEMS = {"甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸"};
    private static final String[] BRANCHES = {"子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥"};
    private static final String[] ZODIAC = {"鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪"};
    private static final String[] MONTHS = {"正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊"};
    private static final String[] NUMS = {"一", "二", "三", "四", "五", "六", "七", "八", "九", "十"};
    private static final String[] WEEKDAYS = {"", "星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
    private static final String[] SOLAR_TERMS = {
        "小寒", "大寒", "立春", "雨水", "惊蛰", "春分",
        "清明", "谷雨", "立夏", "小满", "芒种", "夏至",
        "小暑", "大暑", "立秋", "处暑", "白露", "秋分",
        "寒露", "霜降", "立冬", "小雪", "大雪", "冬至"
    };
    private static final double[] TERM_C21 = {
        5.4055, 20.12, 3.87, 18.73, 5.63, 20.646,
        4.81, 20.1, 5.52, 21.04, 5.678, 21.37,
        7.108, 22.83, 7.5, 23.13, 7.646, 23.042,
        8.318, 23.438, 7.438, 22.36, 7.18, 21.94
    };

    private LunarCalendar() {}

    public static String weekday(Calendar cal) {
        int i = cal.get(Calendar.DAY_OF_WEEK);
        return (i >= 1 && i <= 7) ? WEEKDAYS[i] : "";
    }

    public static String formatLunar(Calendar target) {
        int sy = target.get(Calendar.YEAR);
        int sm = target.get(Calendar.MONTH) + 1;
        int sd = target.get(Calendar.DAY_OF_MONTH);

        Calendar base = Calendar.getInstance();
        base.clear();
        base.set(1900, Calendar.JANUARY, 31, 0, 0, 0);

        Calendar t = Calendar.getInstance();
        t.clear();
        t.set(sy, sm - 1, sd, 0, 0, 0);

        int offset = (int) Math.round((t.getTimeInMillis() - base.getTimeInMillis()) / 86400000.0);
        if (offset < 0) offset = 0;

        int ly = 1900;
        while (ly < 2100 && offset > 0) {
            int days = yearDays(ly);
            if (offset < days) break;
            offset -= days;
            ly++;
        }

        int leap = leapMonth(ly);
        boolean isLeap = false;
        int lm = 1;
        while (lm <= 12 && offset >= 0) {
            int d = isLeap ? leapDays(ly) : monthDays(ly, lm);
            if (offset < d) break;
            offset -= d;
            if (leap > 0 && lm == leap && !isLeap) {
                isLeap = true;
            } else {
                if (isLeap) isLeap = false;
                lm++;
            }
        }
        int ld = offset + 1;

        int gz = ((ly - 1864) % 60 + 60) % 60;
        StringBuilder sb = new StringBuilder();
        sb.append(STEMS[gz % 10]).append(BRANCHES[gz % 12]).append(ZODIAC[(ly - 1900) % 12]).append("年 ");
        sb.append("农历").append(isLeap ? "闰" : "").append(MONTHS[(lm - 1) % 12]).append("月").append(dayText(ld));

        String fest = festival(ly, lm, ld, isLeap, sm, sd);
        String term = solarTerm(sy, sm, sd);
        String tag = fest != null ? fest : term;
        if (tag != null) {
            sb.append(" · ").append(tag);
        }
        return sb.toString();
    }

    private static int yearDays(int y) {
        int sum = 348;
        long info = LUNAR_INFO[y - 1900];
        for (long bit = 0x8000L; bit > 0x8L; bit >>= 1) {
            if ((info & bit) != 0) sum++;
        }
        return sum + leapDays(y);
    }

    private static int leapMonth(int y) {
        return (int) (LUNAR_INFO[y - 1900] & 0xfL);
    }

    private static int leapDays(int y) {
        if (leapMonth(y) == 0) return 0;
        return (LUNAR_INFO[y - 1900] & 0x10000L) != 0 ? 30 : 29;
    }

    private static int monthDays(int y, int m) {
        return (LUNAR_INFO[y - 1900] & (0x10000L >> m)) != 0 ? 30 : 29;
    }

    private static String dayText(int d) {
        if (d == 10) return "初十";
        if (d == 20) return "二十";
        if (d == 30) return "三十";
        if (d < 10) return "初" + NUMS[d - 1];
        if (d < 20) return "十" + NUMS[d - 11];
        if (d < 30) return "廿" + NUMS[d - 21];
        return "初一";
    }

    private static String solarTerm(int y, int m, int d) {
        if (y < 2000 || y > 2099) return null;
        int yy = y - 2000;
        int i1 = (m - 1) * 2;
        int i2 = i1 + 1;
        int d1 = (int) (yy * 0.2422 + TERM_C21[i1]) - (yy / 4);
        int d2 = (int) (yy * 0.2422 + TERM_C21[i2]) - (yy / 4);
        if (d == d1) return SOLAR_TERMS[i1];
        if (d == d2) return SOLAR_TERMS[i2];
        return null;
    }

    private static String festival(int ly, int lm, int ld, boolean isLeap, int sm, int sd) {
        if (!isLeap) {
            if (lm == 1 && ld == 1) return "春节";
            if (lm == 1 && ld == 15) return "元宵";
            if (lm == 5 && ld == 5) return "端午";
            if (lm == 7 && ld == 7) return "七夕";
            if (lm == 8 && ld == 15) return "中秋";
            if (lm == 9 && ld == 9) return "重阳";
            if (lm == 12 && ld == 8) return "腊八";
            if (lm == 12 && ld == monthDays(ly, 12)) return "除夕";
        }
        if (sm == 1 && sd == 1) return "元旦";
        if (sm == 5 && sd == 1) return "劳动节";
        if (sm == 10 && sd == 1) return "国庆节";
        return null;
    }
}
