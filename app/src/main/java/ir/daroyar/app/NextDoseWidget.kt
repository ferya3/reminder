package ir.daroyar.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import ir.daroyar.app.alarm.Notifier
import ir.daroyar.app.data.Dose
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.logic.faDayTitle
import ir.daroyar.app.logic.faTime
import kotlinx.coroutines.launch

class NextDoseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val result = goAsync()
        context.app.scope.launch { try { context.app.reminders.refresh() } finally { result?.finish() } }
    }

    companion object {
        fun update(context: Context, waiting: List<Pair<Medicine, Dose>>, next: Pair<Medicine, Dose>?) {
            val views = RemoteViews(context.packageName, R.layout.widget_next)
            val shown = waiting.firstOrNull() ?: next
            views.setTextViewText(R.id.title, when {
                waiting.isNotEmpty() -> "الان: " + waiting.joinToString("، ") { it.first.name }
                next != null -> next.first.name
                else -> "دارویار"
            })
            views.setTextViewText(R.id.text, shown?.let { (m, d) ->
                "${faDayTitle(d.day, context.app.repo.today())} ساعت ${faTime(d.minute)} • ${Notifier.describe(m, d.amount)}"
            } ?: "نوبت نزدیکی نداری")
            views.setOnClickPendingIntent(
                R.id.root,
                PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            AppWidgetManager.getInstance(context)?.updateAppWidget(ComponentName(context, NextDoseWidget::class.java), views)
        }
    }
}
