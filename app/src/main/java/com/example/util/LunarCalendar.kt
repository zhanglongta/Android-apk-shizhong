package com.example.util

import java.util.Calendar

data class LunarInfo(
    val lunarYear: Int,
    val lunarMonth: Int,
    val lunarDay: Int,
    val isLeapMonth: Boolean,
    val ganzhiYear: String,
    val zodiac: String,
    val monthText: String,
    val dayText: String,
    val solarTerm: String?,
    val festival: String?,
) {
    /** Compact display label, e.g. "农历腊月廿六" or "农历正月初一 · 春节" */
    val shortLabel: String
        get() = "农历${monthText}${dayText}"

    /** Highlighted tag (festival takes precedence over solar term) */
    val highlightTag: String?
        get() = festival ?: solarTerm

    val fullLabel: String
        get() = buildString {
            append(ganzhiYear)
            append("年(")
            append(zodiac)
            append(") ")
            append(monthText)
            append(dayText)
            highlightTag?.let {
                append(" · ")
                append(it)
            }
        }
}

/**
 * Pure Kotlin Chinese Lunar Calendar engine (1900–2100).
 * Zero external dependencies, fully offline, tiny footprint.
 */
object LunarCalendar {

    // Packed bit table for lunar years 1900..2100 (201 entries)
    // Bits 0..3: leap month (1..12, 0 = none)
    // Bits 4..15: 12 normal months (1 = 30 days, 0 = 29 days)
    // Bit 16: leap month days (1 = 30 days, 0 = 29 days)
    private val LUNAR_INFO = longArrayOf(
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
    )

    private val HEAVENLY_STEMS = arrayOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    private val EARTHLY_BRANCHES = arrayOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    private val ZODIAC = arrayOf("鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪")
    private val LUNAR_MONTHS = arrayOf("正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊")
    private val LUNAR_DAYS_PREFIX = arrayOf("初", "十", "廿", "卅")
    private val NUM_CHARS = arrayOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十")

    private val SOLAR_TERM_NAMES = arrayOf(
        "小寒", "大寒", "立春", "雨水", "惊蛰", "春分",
        "清明", "谷雨", "立夏", "小满", "芒种", "夏至",
        "小暑", "大暑", "立秋", "处暑", "白露", "秋分",
        "寒露", "霜降", "立冬", "小雪", "大雪", "冬至"
    )

    // C-constants for 21st century (2000-2099) solar term approximation
    private val SOLAR_TERM_C_21 = doubleArrayOf(
        5.4055, 20.12, 3.87, 18.73, 5.63, 20.646,
        4.81, 20.1, 5.52, 21.04, 5.678, 21.37,
        7.108, 22.83, 7.5, 23.13, 7.646, 23.042,
        8.318, 23.438, 7.438, 22.36, 7.18, 21.94
    )

    private val WEEKDAY_CN = arrayOf("", "星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")

    fun weekdayName(calendar: Calendar): String {
        val idx = calendar.get(Calendar.DAY_OF_WEEK)
        return WEEKDAY_CN.getOrElse(idx) { "" }
    }

    fun fromCalendar(calendar: Calendar): LunarInfo {
        val solarYear = calendar.get(Calendar.YEAR)
        val solarMonth = calendar.get(Calendar.MONTH) + 1
        val solarDay = calendar.get(Calendar.DAY_OF_MONTH)
        return fromSolarDate(solarYear, solarMonth, solarDay)
    }

    fun fromSolarDate(solarYear: Int, solarMonth: Int, solarDay: Int): LunarInfo {
        val baseCal = Calendar.getInstance().apply {
            clear()
            set(1900, Calendar.JANUARY, 31, 0, 0, 0)
        }
        val targetCal = Calendar.getInstance().apply {
            clear()
            set(solarYear, solarMonth - 1, solarDay, 0, 0, 0)
        }

        // Round to whole days to avoid DST drift
        var offset = Math.round((targetCal.timeInMillis - baseCal.timeInMillis) / 86_400_000.0).toInt()
        if (offset < 0) offset = 0

        var lunarYear = 1900
        var daysInYear = 0
        while (lunarYear < 2100 && offset > 0) {
            daysInYear = lunarYearDays(lunarYear)
            if (offset < daysInYear) break
            offset -= daysInYear
            lunarYear++
        }

        val leapMonth = leapMonthOf(lunarYear)
        var isLeap = false
        var lunarMonth = 1
        while (lunarMonth <= 12 && offset >= 0) {
            val daysInMonth = if (isLeap) {
                leapDaysOf(lunarYear)
            } else {
                monthDaysOf(lunarYear, lunarMonth)
            }
            if (offset < daysInMonth) break
            offset -= daysInMonth

            if (leapMonth > 0 && lunarMonth == leapMonth && !isLeap) {
                isLeap = true
            } else {
                if (isLeap) isLeap = false
                lunarMonth++
            }
        }

        val lunarDay = offset + 1
        val ganzhiIdx = ((lunarYear - 1864) % 60 + 60) % 60
        val ganzhi = HEAVENLY_STEMS[ganzhiIdx % 10] + EARTHLY_BRANCHES[ganzhiIdx % 12]
        val zodiac = ZODIAC[(lunarYear - 1900) % 12]
        val monthText = (if (isLeap) "闰" else "") + LUNAR_MONTHS.getOrElse(lunarMonth - 1) { "正" } + "月"
        val dayText = formatLunarDay(lunarDay)

        val solarTerm = findSolarTerm(solarYear, solarMonth, solarDay)
        val festival = findFestival(lunarYear, lunarMonth, lunarDay, isLeap, solarMonth, solarDay)

        return LunarInfo(
            lunarYear = lunarYear,
            lunarMonth = lunarMonth,
            lunarDay = lunarDay,
            isLeapMonth = isLeap,
            ganzhiYear = ganzhi,
            zodiac = zodiac,
            monthText = monthText,
            dayText = dayText,
            solarTerm = solarTerm,
            festival = festival,
        )
    }

    private fun lunarYearDays(year: Int): Int {
        var sum = 348
        var bit = 0x8000L
        val info = LUNAR_INFO.getOrElse(year - 1900) { return 354 }
        while (bit > 0x8L) {
            if ((info and bit) != 0L) sum += 1
            bit = bit shr 1
        }
        return sum + leapDaysOf(year)
    }

    private fun leapMonthOf(year: Int): Int {
        val info = LUNAR_INFO.getOrElse(year - 1900) { return 0 }
        return (info and 0xfL).toInt()
    }

    private fun leapDaysOf(year: Int): Int {
        if (leapMonthOf(year) == 0) return 0
        val info = LUNAR_INFO[year - 1900]
        return if ((info and 0x10000L) != 0L) 30 else 29
    }

    private fun monthDaysOf(year: Int, month: Int): Int {
        val info = LUNAR_INFO.getOrElse(year - 1900) { return 29 }
        val mask = 0x10000L shr month
        return if ((info and mask) != 0L) 30 else 29
    }

    private fun formatLunarDay(day: Int): String = when (day) {
        10 -> "初十"
        20 -> "二十"
        30 -> "三十"
        in 1..9 -> LUNAR_DAYS_PREFIX[0] + NUM_CHARS[day - 1]
        in 11..19 -> LUNAR_DAYS_PREFIX[1] + NUM_CHARS[day - 11]
        in 21..29 -> LUNAR_DAYS_PREFIX[2] + NUM_CHARS[day - 21]
        else -> "初一"
    }

    private fun findSolarTerm(year: Int, month: Int, day: Int): String? {
        if (year !in 2000..2099) return null
        val y = year - 2000
        val idx1 = (month - 1) * 2
        val idx2 = idx1 + 1
        val d1 = ((y * 0.2422 + SOLAR_TERM_C_21[idx1]).toInt()) - (y / 4)
        val d2 = ((y * 0.2422 + SOLAR_TERM_C_21[idx2]).toInt()) - (y / 4)
        return when (day) {
            d1 -> SOLAR_TERM_NAMES[idx1]
            d2 -> SOLAR_TERM_NAMES[idx2]
            else -> null
        }
    }

    private fun findFestival(
        lunarYear: Int,
        lunarMonth: Int,
        lunarDay: Int,
        isLeap: Boolean,
        solarMonth: Int,
        solarDay: Int,
    ): String? {
        if (!isLeap) {
            when (lunarMonth to lunarDay) {
                1 to 1 -> return "春节"
                1 to 15 -> return "元宵"
                5 to 5 -> return "端午"
                7 to 7 -> return "七夕"
                8 to 15 -> return "中秋"
                9 to 9 -> return "重阳"
                12 to 8 -> return "腊八"
                12 to 23 -> return "小年"
                12 to 29, 12 to 30 -> {
                    val lastDay = monthDaysOf(lunarYear, 12)
                    if (lunarDay == lastDay) return "除夕"
                }
            }
        }
        return when (solarMonth to solarDay) {
            1 to 1 -> "元旦"
            5 to 1 -> "劳动节"
            10 to 1 -> "国庆节"
            else -> null
        }
    }
}
