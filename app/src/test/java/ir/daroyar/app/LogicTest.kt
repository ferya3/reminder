package ir.daroyar.app

import ir.daroyar.app.data.Dose
import ir.daroyar.app.data.DoseTime
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.data.Repeat
import ir.daroyar.app.logic.Jalali
import ir.daroyar.app.logic.Schedule
import ir.daroyar.app.logic.faNumber
import ir.daroyar.app.logic.parseAmount
import ir.daroyar.app.logic.weekdayIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class LogicTest {
    private val start = LocalDate.of(2026, 12, 23).toEpochDay()
    private fun med(vararg minutes: Int) = Medicine(id = 1, repeat = Repeat.DAILY, startDay = start, times = minutes.map { DoseTime(it, 1.0) })

    @Test fun `jalali known dates`() {
        fun check(g: LocalDate, y: Int, m: Int, d: Int) {
            assertEquals(Jalali(y, m, d), Jalali.ofEpochDay(g.toEpochDay()))
            assertEquals(g.toEpochDay(), Jalali(y, m, d).toEpochDay())
        }
        check(LocalDate.of(1979, 2, 11), 1357, 11, 22)
        check(LocalDate.of(2024, 3, 20), 1403, 1, 1)
        check(LocalDate.of(2025, 3, 20), 1403, 12, 30)
        check(LocalDate.of(2025, 3, 21), 1404, 1, 1)
        check(LocalDate.of(2026, 12, 23), 1405, 10, 2)
    }

    @Test fun `jalali is continuous for a century`() {
        var previous = Jalali.ofEpochDay(0)
        for (day in 1L..36_500L) {
            val j = Jalali.ofEpochDay(day)
            assertEquals(day, j.toEpochDay())
            val expected = if (previous.day < previous.monthLength()) previous.copy(day = previous.day + 1) else previous.plusMonths(1)
            assertEquals(expected, j)
            previous = j
        }
    }

    @Test fun `week starts on Saturday`() = assertEquals(0, weekdayIndex(LocalDate.of(2026, 12, 26).toEpochDay()))

    @Test fun `ambiguous amounts are rejected`() {
        assertEquals(0.5, parseAmount("۰٫۵")!!, 0.0)
        assertEquals(1.5, parseAmount("1,5")!!, 0.0)
        listOf("1/2", "1,000", "0", "-1", "", "1.2.3", "abc").forEach { assertNull(it, parseAmount(it)) }
        assertEquals("۲٫۵", faNumber(2.5))
        assertEquals("۱۰", faNumber(10.0))
    }

    @Test fun `repeat rules`() {
        val every3 = med(480).copy(repeat = Repeat.INTERVAL, intervalDays = 3)
        assertEquals(listOf(0L, 3L, 6L), (0L..8L).filter { Schedule.occursOn(every3, start + it) })
        val cycle = med(480).copy(repeat = Repeat.CYCLE, cycleOn = 2, cycleOff = 1)
        assertEquals(listOf(0L, 1L, 3L, 4L, 6L), (0L..6L).filter { Schedule.occursOn(cycle, start + it) })
        val wednesdays = med(480).copy(repeat = Repeat.WEEKDAYS, weekdays = 1 shl 4) // start is a Wednesday
        assertEquals(listOf(0L, 7L), (0L..13L).filter { Schedule.occursOn(wednesdays, start + it) })
        val course = med(480).copy(endDay = start + 1)
        assertFalse(Schedule.occursOn(course, start - 1))
        assertTrue(Schedule.occursOn(course, start + 1))
        assertFalse(Schedule.occursOn(course, start + 2))
    }

    @Test fun `a medicine without a reminder is never planned`() =
        assertTrue(Schedule.planDay(Medicine(id = 1, startDay = start), start).isEmpty())

    @Test fun `every eight hours wraps around midnight`() =
        assertEquals(listOf(360, 840, 1320), Schedule.everyHours(8, 840, 1.0).map { it.minute })

    @Test fun `moving an already taken time does not repeat the dose today`() {
        assertTrue(Schedule.planRestOfToday(med(540), start, 510, alreadyToday = 1).isEmpty())
        assertEquals(listOf(1320), Schedule.planRestOfToday(med(480, 840, 1320), start, 900, alreadyToday = 2).map { it.minute })
        assertEquals(listOf(1320), Schedule.planRestOfToday(med(480, 1320), start, 900, alreadyToday = 0).map { it.minute })
    }

    @Test fun `next dose closes the previous one`() {
        val a = Dose(id = 1, medId = 1, day = start, minute = 480, amount = 1.0)
        val b = a.copy(id = 2, minute = 840)
        val other = a.copy(id = 3, medId = 2)
        val at = b.dueMillis(ZoneOffset.UTC)
        assertEquals(listOf(a), Schedule.expired(listOf(a, b, other), at, ZoneOffset.UTC))
        assertEquals(emptyList<Dose>(), Schedule.expired(listOf(a, b, other), at - 1, ZoneOffset.UTC))
        assertEquals(listOf(other), Schedule.expired(listOf(other), other.dueMillis(ZoneOffset.UTC) + Schedule.EXPIRE_MILLIS + 1, ZoneOffset.UTC))
    }
}
