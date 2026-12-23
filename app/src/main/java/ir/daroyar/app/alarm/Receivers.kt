package ir.daroyar.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ir.daroyar.app.app
import ir.daroyar.app.data.DoseStatus
import kotlinx.coroutines.launch

private fun BroadcastReceiver.async(context: Context, work: suspend () -> Unit) {
    val result = goAsync()
    context.app.scope.launch { try { work() } finally { result?.finish() } }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ids = intent.getLongArrayExtra(EXTRA_IDS)?.toList().orEmpty()
        val reminders = context.app.reminders
        when (intent.action) {
            TEST -> context.app.notifier.test(context.app.prefs.alarmStyle)
            TAKE -> async(context) { reminders.answer(ids, DoseStatus.TAKEN, onlyIfPending = true) }
            SNOOZE -> async(context) { reminders.snooze(ids) }
            else -> async(context) { reminders.refresh() }
        }
    }

    companion object {
        const val RING = "ring"
        const val QUIET = "quiet"
        const val UPKEEP = "upkeep"
        const val TEST = "test"
        const val TAKE = "take"
        const val SNOOZE = "snooze"
        const val EXTRA_IDS = "ids"
    }
}

/** Alarms are lost on reboot and wrong after a clock change, so they are set again. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = async(context) { context.app.reminders.refresh() }
}
