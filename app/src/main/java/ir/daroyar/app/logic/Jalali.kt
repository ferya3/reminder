package ir.daroyar.app.logic

import java.time.LocalDate

/** Solar Hijri (Jalali) date, converted with the Borkowski leap-year table. */
data class Jalali(val year: Int, val month: Int, val day: Int) {
    fun toEpochDay(): Long {
        val firstDay = LocalDate.of(year + 621, 3, marchDay(year)).toEpochDay()
        return firstDay + (month - 1) * 31 - (month / 7) * (month - 7) + day - 1
    }

    fun monthLength(): Int = when {
        month <= 6 -> 31
        month <= 11 -> 30
        else -> if (isLeap(year)) 30 else 29
    }

    fun plusMonths(n: Int): Jalali {
        val i = year * 12 + (month - 1) + n
        return Jalali(i.floorDiv(12), i.mod(12) + 1, 1)
    }

    val monthName get() = MONTHS[month - 1]

    companion object {
        val MONTHS = listOf(
            "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
        )
        private val BREAKS = intArrayOf(
            -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210,
            1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
        )

        fun ofEpochDay(epochDay: Long): Jalali {
            var year = LocalDate.ofEpochDay(epochDay).year - 621
            if (epochDay < Jalali(year, 1, 1).toEpochDay()) year--
            val offset = (epochDay - Jalali(year, 1, 1).toEpochDay()).toInt()
            return if (offset < 186) Jalali(year, offset / 31 + 1, offset % 31 + 1)
            else Jalali(year, (offset - 186) / 30 + 7, (offset - 186) % 30 + 1)
        }

        fun isLeap(year: Int): Boolean =
            LocalDate.of(year + 622, 3, marchDay(year + 1)).toEpochDay() -
                LocalDate.of(year + 621, 3, marchDay(year)).toEpochDay() == 366L

        /** Day in March on which 1 Farvardin of [jy] falls. */
        private fun marchDay(jy: Int): Int {
            var leapJ = -14
            var jp = BREAKS[0]
            var jump = 0
            for (i in 1 until BREAKS.size) {
                val jm = BREAKS[i]
                jump = jm - jp
                if (jy < jm) break
                leapJ += jump / 33 * 8 + jump % 33 / 4
                jp = jm
            }
            val n = jy - jp
            leapJ += n / 33 * 8 + (n % 33 + 3) / 4
            if (jump % 33 == 4 && jump - n == 4) leapJ++
            val gy = jy + 621
            val leapG = gy / 4 - (gy / 100 + 1) * 3 / 4 - 150
            return 20 + leapJ - leapG
        }
    }
}
