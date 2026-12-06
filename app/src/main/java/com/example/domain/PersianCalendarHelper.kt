package com.example.domain

import java.util.Calendar
import java.util.TimeZone

data class PersianDateTimeInfo(
    val jalaliYear: Int,
    val jalaliMonth: Int,
    val jalaliDay: Int,
    val jalaliMonthName: String,
    val weekdayName: String,
    val seasonName: String,
    val gregorianFormatted: String,
    val hour24: Int,
    val minute: Int,
    val second: Int,
    val periodOfDay: String,
    val timeFormatted24: String,
    val timeSpokenPersian: String,
    val jalaliFormatted: String,
    val timeZoneName: String
)

object PersianCalendarHelper {

    private val jalaliMonths = listOf(
        "فروردین", "اردیبهشت", "خرداد",
        "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر",
        "دی", "بهمن", "اسفند"
    )

    private val gregorianMonthsPersian = listOf(
        "ژانویه", "فوریه", "مارس", "آوریل", "مه", "ژوئن",
        "ژوئیه", "اوت", "سپتامبر", "اکتبر", "نوامبر", "دسامبر"
    )

    private val gregorianDaysOffset = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)

    fun toPersianDigits(input: String): String {
        val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(persianDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toPersianDigits(number: Int): String = toPersianDigits(number.toString())

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) +
            gd + gregorianDaysOffset[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm = if (days < 186) 1 + (days / 31) else 7 + ((days - 186) / 30)
        val jd = 1 + if (days < 186) (days % 31) else ((days - 186) % 30)
        return Triple(jy, jm, jd)
    }

    fun now(calendar: Calendar = Calendar.getInstance()): PersianDateTimeInfo {
        val gy = calendar.get(Calendar.YEAR)
        val gm = calendar.get(Calendar.MONTH) + 1
        val gd = calendar.get(Calendar.DAY_OF_MONTH)
        val (jy, jm, jd) = gregorianToJalali(gy, gm, gd)

        val weekdayName = when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SATURDAY -> "شنبه"
            Calendar.SUNDAY -> "یکشنبه"
            Calendar.MONDAY -> "دوشنبه"
            Calendar.TUESDAY -> "سه‌شنبه"
            Calendar.WEDNESDAY -> "چهارشنبه"
            Calendar.THURSDAY -> "پنج‌شنبه"
            Calendar.FRIDAY -> "جمعه"
            else -> ""
        }

        val monthName = jalaliMonths.getOrElse(jm - 1) { "" }
        val seasonName = when (jm) {
            in 1..3 -> "بهار"
            in 4..6 -> "تابستان"
            in 7..9 -> "پاییز"
            else -> "زمستان"
        }

        val hour24 = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val second = calendar.get(Calendar.SECOND)

        val periodOfDay = when (hour24) {
            in 0..4 -> "بامداد"
            in 5..11 -> "صبح"
            12 -> "ظهر"
            in 13..16 -> "بعدازظهر"
            in 17..19 -> "عصر"
            else -> "شب"
        }

        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }

        val rawTime24 = String.format("%02d:%02d", hour24, minute)
        val timeFormatted24 = toPersianDigits(rawTime24)
        val timeSpokenPersian = if (minute == 0) {
            "ساعت ${toPersianDigits(hour12)} $periodOfDay"
        } else {
            "ساعت ${toPersianDigits(hour12)} و ${toPersianDigits(minute)} دقیقه $periodOfDay"
        }

        val jalaliFormatted = "$weekdayName، ${toPersianDigits(jd)} $monthName ${toPersianDigits(jy)}"
        val gregorianMonthName = gregorianMonthsPersian.getOrElse(gm - 1) { "" }
        val gregorianFormatted = "${toPersianDigits(gd)} $gregorianMonthName ${toPersianDigits(gy)}"

        val tz = TimeZone.getDefault()
        val timeZoneName = tz.getDisplayName(false, TimeZone.SHORT) ?: tz.id

        return PersianDateTimeInfo(
            jalaliYear = jy,
            jalaliMonth = jm,
            jalaliDay = jd,
            jalaliMonthName = monthName,
            weekdayName = weekdayName,
            seasonName = seasonName,
            gregorianFormatted = gregorianFormatted,
            hour24 = hour24,
            minute = minute,
            second = second,
            periodOfDay = periodOfDay,
            timeFormatted24 = timeFormatted24,
            timeSpokenPersian = timeSpokenPersian,
            jalaliFormatted = jalaliFormatted,
            timeZoneName = timeZoneName
        )
    }
}
