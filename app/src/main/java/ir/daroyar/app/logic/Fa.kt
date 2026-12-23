package ir.daroyar.app.logic

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.math.BigDecimal
import java.math.RoundingMode

/** Saturday-first weekday index, 0..6. */
fun weekdayIndex(epochDay: Long): Int = (LocalDate.ofEpochDay(epochDay).dayOfWeek.value + 1) % 7

val WEEKDAYS = listOf("شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه")
val WEEKDAYS_SHORT = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")

fun String.fa(): String = map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")
fun Int.fa(): String = toString().fa()

fun faNumber(v: Double): String =
    BigDecimal(v).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', '٫').fa()

fun toLatinDigits(s: String): String = s.map {
    when (it) {
        in '۰'..'۹' -> '0' + (it - '۰')
        in '٠'..'٩' -> '0' + (it - '٠')
        else -> it
    }
}.joinToString("")

/**
 * Parses a positive amount. Ambiguous input ("1/2", "1,000") is rejected instead of guessed,
 * because a misread number here is a wrong dose.
 */
fun parseAmount(s: String): Double? {
    val t = toLatinDigits(s.trim()).replace('٫', '.')
    val normal = if (Regex("""\d+,\d{1,2}""").matches(t)) t.replace(',', '.') else t
    if (!Regex("""\d{1,6}(\.\d{1,2})?""").matches(normal)) return null
    return normal.toDouble().takeIf { it > 0 }
}

fun faTime(minute: Int): String = "%d:%02d".format(java.util.Locale.ROOT, minute / 60, minute % 60).fa()

fun faDate(epochDay: Long, year: Boolean = false): String {
    val j = Jalali.ofEpochDay(epochDay)
    return "${j.day.fa()} ${j.monthName}" + if (year) " ${j.year.fa()}" else ""
}

fun faDayTitle(epochDay: Long, today: Long): String = when (epochDay - today) {
    0L -> "امروز"
    1L -> "فردا"
    -1L -> "دیروز"
    else -> WEEKDAYS[weekdayIndex(epochDay)]
}

fun faMoment(millis: Long): String {
    val t = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), ZoneId.systemDefault())
    return "${faDate(t.toLocalDate().toEpochDay())} ${faTime(t.hour * 60 + t.minute)}"
}

fun faDuration(minutes: Long): String = when {
    minutes < 1 -> "الان"
    minutes < 60 -> "${minutes.toInt().fa()} دقیقه"
    minutes < 24 * 60 -> {
        val h = (minutes / 60).toInt()
        val m = (minutes % 60).toInt()
        "${h.fa()} ساعت" + if (m > 0) " و ${m.fa()} دقیقه" else ""
    }
    else -> "${(minutes / (24 * 60)).toInt().fa()} روز"
}
