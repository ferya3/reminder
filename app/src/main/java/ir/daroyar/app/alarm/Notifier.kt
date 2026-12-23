package ir.daroyar.app.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ir.daroyar.app.MainActivity
import ir.daroyar.app.R
import ir.daroyar.app.app
import ir.daroyar.app.data.Dose
import ir.daroyar.app.data.Food
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.logic.faNumber
import ir.daroyar.app.logic.faTime

@SuppressLint("MissingPermission") // Without the permission notify() is a no-op; the home screen warns about it.
class Notifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        val vibration = longArrayOf(0, 600, 400, 600, 400, 600)
        manager.createNotificationChannel(NotificationChannel(ALARM, "زنگ دارو", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "زنگ بلند سر وقت دارو، با صدای آلارم گوشی"
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            enableVibration(true)
            vibrationPattern = vibration
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        manager.createNotificationChannel(NotificationChannel(SIMPLE, "اعلان ساده", NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        manager.createNotificationChannel(NotificationChannel(QUIET, "داروی خورده‌نشده (بی‌صدا)", NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel(STOCK, "کمبود موجودی", NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun doses(list: List<Pair<Medicine, Dose>>, loud: Boolean, alarmStyle: Boolean) {
        val ids = list.map { it.second.id }.toLongArray()
        val lines = list.map { (m, d) -> "${faTime(d.minute)}  ${m.name} — ${describe(m, d.amount)}" }
        val title = if (list.size == 1) "وقت ${list[0].first.name}" else "وقت داروهایت رسیده"
        val b = reminder(loud, alarmStyle, title, false)
            .setContentText(if (list.size == 1) describe(list[0].first, list[0].second.amount) else list.joinToString("، ") { it.first.name })
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setLargeIcon(context.app.repo.photos.thumbnail(list.firstNotNullOfOrNull { it.first.photo }))
            .addAction(0, if (list.size == 1) "مصرف کردم" else "همه را مصرف کردم", action(AlarmReceiver.TAKE, ids))
            .addAction(0, "بعداً یادآوری کن", action(AlarmReceiver.SNOOZE, ids))
        show(DOSES_ID, b, loud && alarmStyle)
    }

    fun test(alarmStyle: Boolean) {
        val b = reminder(true, alarmStyle, "زنگ آزمایشی", true).setContentText("یادآوری دارو به این شکل زنگ می‌زند.")
            .setOngoing(false).setTimeoutAfter(60_000)
        show(TEST_ID, b, alarmStyle)
    }

    private fun reminder(loud: Boolean, alarmStyle: Boolean, title: String, test: Boolean): NotificationCompat.Builder {
        val screen = PendingIntent.getActivity(
            context, if (test) 1 else 0,
            Intent(context, AlarmActivity::class.java).putExtra(AlarmActivity.EXTRA_TEST, test).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, if (!loud) QUIET else if (alarmStyle) ALARM else SIMPLE)
            .setSmallIcon(R.drawable.ic_pill).setColor(context.getColor(R.color.brand))
            .setContentTitle(title)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(if (loud) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(screen)
            .apply { if (loud && alarmStyle) setFullScreenIntent(screen, true) }
    }

    private fun show(id: Int, b: NotificationCompat.Builder, insist: Boolean) {
        val n = b.build()
        // Keeps the sound looping until the user answers or the quiet version replaces it.
        if (insist) n.flags = n.flags or Notification.FLAG_INSISTENT
        // A fresh notification rather than an update: a loud one rings again, a quiet one stops the ringing.
        manager.cancel(id)
        manager.notify(id, n)
    }

    fun lowStock(m: Medicine) {
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            STOCK_ID_BASE + m.id.toInt(),
            NotificationCompat.Builder(context, STOCK).setSmallIcon(R.drawable.ic_pill).setColor(context.getColor(R.color.brand))
                .setContentTitle(if (m.stock == 0.0) "${m.name} تمام شد" else "${m.name} رو به اتمام است")
                .setContentText("فقط ${faNumber(m.stock ?: 0.0)} ${m.form.unit} مانده؛ برای تهیه‌اش اقدام کن.")
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    fun cancelDoses() = manager.cancel(DOSES_ID)
    fun cancelTest() = manager.cancel(TEST_ID)

    /** False when the user or system blocks reminders altogether. */
    fun remindersAllowed(alarmStyle: Boolean): Boolean = manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(if (alarmStyle) ALARM else SIMPLE)?.importance != NotificationManager.IMPORTANCE_NONE

    fun fullScreenAllowed(): Boolean =
        Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    private fun action(name: String, ids: LongArray) = PendingIntent.getBroadcast(
        context, 0, Intent(context, AlarmReceiver::class.java).setAction(name).putExtra(AlarmReceiver.EXTRA_IDS, ids),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val ALARM = "alarm"
        const val SIMPLE = "simple"
        const val QUIET = "quiet"
        const val STOCK = "stock"
        const val DOSES_ID = 1
        const val TEST_ID = 2
        const val STOCK_ID_BASE = 1000

        fun describe(m: Medicine, amount: Double) =
            "${faNumber(amount)} ${m.form.unit}" + if (m.food == Food.ANY) "" else "، ${m.food.label}"
    }
}
