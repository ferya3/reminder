package ir.daroyar.app.logic

import ir.daroyar.app.data.Dose
import ir.daroyar.app.data.DoseStatus
import ir.daroyar.app.data.DoseTime
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.data.Repeat
import java.time.ZoneId

/** Pure scheduling rules; no Android here so they can be tested exhaustively. */
object Schedule {
    /** After this long an unanswered dose is recorded as missed and no longer rings. */
    const val EXPIRE_MILLIS = 12 * 60 * 60 * 1000L

    fun occursOn(m: Medicine, day: Long): Boolean {
        if (day < m.startDay || (m.endDay != null && day > m.endDay)) return false
        val n = day - m.startDay
        return when (m.repeat) {
            Repeat.DAILY -> true
            Repeat.WEEKDAYS -> m.weekdays shr weekdayIndex(day) and 1 == 1
            Repeat.INTERVAL -> n % m.intervalDays.coerceAtLeast(1) == 0L
            Repeat.CYCLE -> n % (m.cycleOn + m.cycleOff).coerceAtLeast(1) < m.cycleOn
            Repeat.AS_NEEDED, Repeat.NONE -> false
        }
    }

    fun planDay(m: Medicine, day: Long): List<Dose> =
        if (m.paused || !occursOn(m, day)) emptyList()
        else m.times.sortedBy { it.minute }.map { Dose(medId = m.id, day = day, minute = it.minute, amount = it.amount) }

    /**
     * What is left of today after the medicine was created or edited at [nowMinute].
     * [alreadyToday] doses exist already; the day never grows beyond the prescribed count, so moving
     * a time that was already taken cannot ask for the same dose twice.
     */
    fun planRestOfToday(m: Medicine, today: Long, nowMinute: Int, alreadyToday: Int): List<Dose> {
        val rest = planDay(m, today).filter { it.minute > nowMinute }
        return rest.takeLast((m.times.size - alreadyToday).coerceAtLeast(0))
    }

    fun ringAt(d: Dose, zone: ZoneId = ZoneId.systemDefault()): Long? = when {
        d.status != DoseStatus.PENDING -> null
        d.nextRing != null -> d.nextRing
        d.rings == 0 -> d.dueMillis(zone)
        else -> null
    }

    /**
     * Pending doses that must be closed as missed: too old, or overtaken by the next dose of the
     * same medicine. The latter stops the app from asking for two doses at once.
     */
    fun expired(pending: List<Dose>, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<Dose> =
        pending.filter { it.dueMillis(zone) <= now }.groupBy { it.medId }.values.flatMap { list ->
            val sorted = list.sortedBy { it.dueMillis(zone) }
            sorted.filter { it !== sorted.last() || now - it.dueMillis(zone) > EXPIRE_MILLIS }
        }

    /** Times spread over 24 hours, starting at [first]. */
    fun everyHours(hours: Int, first: Int, amount: Double): List<DoseTime> =
        List(24 / hours) { DoseTime((first + it * hours * 60) % (24 * 60), amount) }.sortedBy { it.minute }

    /** Average use per day, for the "days left" estimate. */
    fun dailyUse(m: Medicine): Double {
        val perDay = m.times.sumOf { it.amount }
        return when (m.repeat) {
            Repeat.DAILY -> perDay
            Repeat.WEEKDAYS -> perDay * Integer.bitCount(m.weekdays and 127) / 7
            Repeat.INTERVAL -> perDay / m.intervalDays.coerceAtLeast(1)
            Repeat.CYCLE -> perDay * m.cycleOn / (m.cycleOn + m.cycleOff).coerceAtLeast(1)
            Repeat.AS_NEEDED, Repeat.NONE -> 0.0
        }
    }

    /** Share of finished doses that were taken, 0..100, or null when nothing is finished yet. */
    fun adherence(doses: List<Dose>): Int? {
        val done = doses.filter { !it.asNeeded && it.status != DoseStatus.PENDING }
        return if (done.isEmpty()) null else done.count { it.status == DoseStatus.TAKEN } * 100 / done.size
    }
}
