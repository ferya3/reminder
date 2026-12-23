package ir.daroyar.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import ir.daroyar.app.MainActivity
import ir.daroyar.app.NextDoseWidget
import ir.daroyar.app.data.DoseStatus
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.data.Prefs
import ir.daroyar.app.data.Repository
import ir.daroyar.app.logic.Schedule
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

/**
 * The reminder engine. [refresh] is idempotent: whatever woke the app (alarm, reboot, clock change,
 * the user), it rings what is due, updates the notification and arms the next alarm.
 */
class Reminders(
    private val context: Context,
    private val repo: Repository,
    private val prefs: Prefs,
    private val notifier: Notifier,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val lock = Mutex()

    suspend fun refresh() = lock.withLock { refreshLocked() }

    suspend fun answer(ids: Collection<Long>, status: DoseStatus, onlyIfPending: Boolean = false) = lock.withLock {
        ids.forEach { id -> repo.setStatus(id, status, onlyIfPending)?.let(notifier::lowStock) }
        refreshLocked()
    }

    suspend fun snooze(ids: Collection<Long>) = lock.withLock {
        repo.snooze(ids, prefs.snoozeMinutes)
        refreshLocked()
    }

    suspend fun logAsNeeded(m: Medicine) = lock.withLock {
        repo.logAsNeeded(m)?.let(notifier::lowStock)
        refreshLocked()
    }

    /** Runs [change] on the data without racing a ringing alarm, then re-arms. */
    suspend fun edit(change: suspend Repository.() -> Unit) = lock.withLock {
        try { repo.change() } finally { refreshLocked() }
    }

    private suspend fun refreshLocked() {
        var open = repo.sync()
        val now = repo.nowMillis()
        val due = open.filter { d -> Schedule.ringAt(d)?.let { it <= now } == true }
        // Arm the next alarm before anything that could fail in between.
        if (due.isNotEmpty()) {
            repo.markRung(due, prefs.repeatMinutes, prefs.repeatCount)
            open = repo.store.pending()
        }
        arm(open.mapNotNull { Schedule.ringAt(it) }.filter { it > now }.minOrNull())

        val meds = repo.store.medicines().associateBy { it.id }
        val waiting = open.filter { it.rings > 0 }.mapNotNull { d -> meds[d.medId]?.let { it to d } }
        if (waiting.isEmpty()) notifier.cancelDoses()
        else {
            val loud = due.isNotEmpty()
            notifier.doses(waiting, loud, prefs.alarmStyle)
            if (loud && prefs.alarmStyle) {
                alarms.setExactOrClosest(now + RING_MILLIS, broadcast(AlarmReceiver.QUIET))
            }
        }
        val next = open.filter { it.dueMillis() > now }.minByOrNull { it.dueMillis() }
        NextDoseWidget.update(context, waiting, next?.let { d -> meds[d.medId]?.let { it to d } })
    }

    private fun arm(at: Long?) {
        val ring = broadcast(AlarmReceiver.RING)
        if (at == null) alarms.cancel(ring)
        else if (canBeExact()) {
            // An alarm clock is the one kind of alarm Doze never delays.
            val show = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), ring)
        } else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring)

        // Daily upkeep creates the coming days' doses even when no dose is near.
        val midnight = LocalDate.now().plusDays(1).atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, midnight, broadcast(AlarmReceiver.UPKEEP))
    }

    /** Rings once in ten seconds, through the same path as a real dose. */
    fun scheduleTest() = alarms.setExactOrClosest(System.currentTimeMillis() + 10_000, broadcast(AlarmReceiver.TEST))

    fun canBeExact() = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    private fun AlarmManager.setExactOrClosest(at: Long, pi: PendingIntent) =
        if (canBeExact()) setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)

    private fun broadcast(action: String) = PendingIntent.getBroadcast(
        context, 0, Intent(context, AlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object { const val RING_MILLIS = 60_000L }
}
