package ir.daroyar.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.daroyar.app.alarm.Notifier
import ir.daroyar.app.app
import ir.daroyar.app.data.Dose
import ir.daroyar.app.data.DoseStatus
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.data.Repeat
import ir.daroyar.app.logic.Schedule
import ir.daroyar.app.logic.WEEKDAYS_SHORT
import ir.daroyar.app.logic.Jalali
import ir.daroyar.app.logic.fa
import ir.daroyar.app.logic.faDate
import ir.daroyar.app.logic.faDayTitle
import ir.daroyar.app.logic.faDuration
import ir.daroyar.app.logic.faMoment
import ir.daroyar.app.logic.faNumber
import ir.daroyar.app.logic.faTime
import ir.daroyar.app.logic.weekdayIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TodayScreen(day: Long, onDay: (Long) -> Unit, onAdd: () -> Unit, onAddReminder: () -> Unit, onOpenSettings: () -> Unit) {
    val app = LocalContext.current.app
    val store = app.repo.store
    val meds by remember { store.medicinesFlow() }.collectAsStateWithLifecycle(null)
    val stored by remember(day) { store.dosesFlow(day, day) }.collectAsStateWithLifecycle(emptyList())
    val lastUse by remember { store.lastUseFlow() }.collectAsStateWithLifecycle(emptyList())
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); now = System.currentTimeMillis() } }
    var allowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        now = System.currentTimeMillis()
        allowed = app.notifier.remindersAllowed(app.prefs.alarmStyle) && app.reminders.canBeExact()
        onPauseOrDispose { }
    }
    val today = remember(now) { app.repo.today() }
    val all = meds ?: return
    val byId = all.associateBy { it.id }
    // Days ahead are a preview computed from the schedule; they cannot be answered yet.
    val doses = if (day > today) all.flatMap { Schedule.planDay(it, day) }.sortedBy { it.minute } else stored

    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(faDayTitle(day, today), style = MaterialTheme.typography.headlineMedium)
            Text(faDate(day, year = true), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!allowed) item {
            Panel(Modifier.clickable(onClick = onOpenSettings), MaterialTheme.colorScheme.errorContainer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(12.dp))
                    Text("یادآوری‌ها زنگ نمی‌زنند! برای دادن اجازه اینجا بزن.", color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
                }
            }
        }
        item { DayStrip(day, today, onDay) }
        val planned = doses.filter { !it.asNeeded }
        if (planned.isNotEmpty() && day <= today) item { Progress(planned, byId, now, day == today) }

        if (doses.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val noReminder = all.none { it.hasReminder }
                Text(if (all.isEmpty()) "هنوز دارویی ثبت نکرده‌ای" else if (noReminder) "حالا یادآوری بگذار" else "برای این روز نوبتی نیست", style = MaterialTheme.typography.titleMedium)
                if (noReminder) Text(
                    if (all.isEmpty()) "اول همهٔ داروهایت را اضافه کن؛ بعد برای هر کدام دستور مصرف می‌نویسی." else "داروهایت ثبت شده‌اند. قرص را انتخاب کن و ساعت و دستور مصرفش را بنویس.",
                    Modifier.padding(top = 6.dp), MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
                if (noReminder) Button(if (all.isEmpty()) onAdd else onAddReminder, Modifier.padding(top = 20.dp)) { Text(if (all.isEmpty()) "افزودن دارو" else "یادآوری جدید") }
            }
        }
        doses.groupBy { it.minute }.forEach { (minute, group) ->
            item { Text(faTime(minute), Modifier.padding(top = 8.dp, start = 4.dp), style = MaterialTheme.typography.titleMedium) }
            items(group) { d ->
                byId[d.medId]?.let { m -> DoseCard(m, d, now, answerable = day <= today) }
            }
        }

        val asNeeded = all.filter { it.repeat == Repeat.AS_NEEDED && !it.paused }
        if (day == today && asNeeded.isNotEmpty()) {
            item { Text("در صورت نیاز", Modifier.padding(top = 12.dp, start = 4.dp), style = MaterialTheme.typography.titleMedium) }
            items(asNeeded, { "need${it.id}" }) { m -> AsNeededCard(m, lastUse.firstOrNull { it.medId == m.id }?.at, now) }
        }
    }
}

@Composable
private fun DayStrip(day: Long, today: Long, onDay: (Long) -> Unit) {
    val days = (today - 30..today + 14).toList()
    val state = rememberLazyListState((day - days.first() - 2).toInt().coerceIn(0, days.lastIndex))
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(days, { it }) { d ->
            val selected = d == day
            Column(
                Modifier.width(50.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primary else if (d == today) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { onDay(d) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                Text(WEEKDAYS_SHORT[weekdayIndex(d)], color = color, style = MaterialTheme.typography.labelMedium)
                Text(Jalali.ofEpochDay(d).day.fa(), color = color, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Progress(planned: List<Dose>, meds: Map<Long, Medicine>, now: Long, isToday: Boolean) {
    val taken = planned.count { it.status == DoseStatus.TAKEN }
    Panel(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                { taken.toFloat() / planned.size }, Modifier.size(52.dp), strokeWidth = 7.dp,
                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .15f),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                val color = MaterialTheme.colorScheme.onPrimaryContainer
                Text("${taken.fa()} از ${planned.size.fa()} نوبت مصرف شده", color = color, style = MaterialTheme.typography.titleMedium)
                val next = planned.firstOrNull { it.status == DoseStatus.PENDING && it.dueMillis() > now }
                if (isToday) Text(
                    when {
                        next != null -> "بعدی: ${meds[next.medId]?.name.orEmpty()}، ${faDuration((next.dueMillis() - now) / 60_000 + 1)} دیگر"
                        taken == planned.size -> "همه را سر وقت ثبت کردی 👏"
                        else -> "نوبت دیگری برای امروز نمانده"
                    }, color = color, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun DoseCard(m: Medicine, d: Dose, now: Long, answerable: Boolean) {
    val app = LocalContext.current.app
    fun answer(s: DoseStatus) { app.scope.launch { app.reminders.answer(listOf(d.id), s) } }
    var confirmEarly by remember { mutableStateOf(false) }
    val minutesLate = (now - d.dueMillis()) / 60_000
    val overdue = d.status == DoseStatus.PENDING && minutesLate > 0

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MedPicture(m, 58.dp, zoomable = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.title, style = MaterialTheme.typography.titleMedium)
                Text(Notifier.describe(m, d.amount), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                val (label, color) = when {
                    d.status == DoseStatus.TAKEN -> "مصرف شد • ${d.actedAt?.let(::faMoment).orEmpty()}" to MaterialTheme.colorScheme.primary
                    d.status == DoseStatus.SKIPPED -> "رد شد" to MaterialTheme.colorScheme.onSurfaceVariant
                    d.status == DoseStatus.MISSED -> "از دست رفت" to MaterialTheme.colorScheme.error
                    d.nextRing != null && d.rings == 0 && d.nextRing > now -> "یادآوری دوباره ${faDuration((d.nextRing - now) / 60_000 + 1)} دیگر" to MaterialTheme.colorScheme.tertiary
                    overdue -> "${faDuration(minutesLate)} گذشته" to MaterialTheme.colorScheme.tertiary
                    else -> "" to Color.Unspecified
                }
                if (label.isNotEmpty()) Text(label, color = color, style = MaterialTheme.typography.labelLarge)
            }
            if (d.status == DoseStatus.TAKEN) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
        }
        if (m.notes.isNotBlank() && d.status == DoseStatus.PENDING) Text(m.notes, style = MaterialTheme.typography.bodySmall)
        if (minutesLate >= 120 && overdue) Text(LATE_ADVICE, color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
        if (answerable) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (d.status) {
                DoseStatus.PENDING -> {
                    Button({ if (minutesLate < -60) confirmEarly = true else answer(DoseStatus.TAKEN) }, Modifier.weight(1f)) { Text("مصرف کردم") }
                    OutlinedButton({ answer(DoseStatus.SKIPPED) }) { Text("رد کردن") }
                }
                DoseStatus.MISSED -> TextButton({ answer(DoseStatus.TAKEN) }) { Text("مصرف کرده بودم") }
                else -> TextButton({ answer(DoseStatus.PENDING) }) { Text("برگرداندن") }
            }
        }
    }
    if (confirmEarly) Confirm(
        "هنوز وقتش نشده", "این نوبت برای ساعت ${faTime(d.minute)} است. مطمئنی الان مصرفش کرده‌ای؟", "بله، مصرف کردم", { confirmEarly = false },
    ) { answer(DoseStatus.TAKEN) }
}

@Composable
private fun AsNeededCard(m: Medicine, last: Long?, now: Long) {
    val app = LocalContext.current.app
    var confirm by remember { mutableStateOf(false) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MedPicture(m, 48.dp, zoomable = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (last == null) "هنوز مصرف نشده" else "آخرین بار: ${faMoment(last)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
            }
            OutlinedButton({ confirm = true }) { Text("ثبت مصرف") }
        }
    }
    if (confirm) Confirm(
        "ثبت مصرف ${m.name}",
        "${faNumber(m.asNeededAmount)} ${m.form.unit} برای همین الان ثبت شود؟" +
            (last?.let { "\nآخرین مصرف: ${faDuration((now - it) / 60_000)} پیش".replace("الان پیش", "همین الان") } ?: ""),
        "ثبت کن", { confirm = false },
    ) { app.scope.launch { app.reminders.logAsNeeded(m) } }
}

const val LATE_ADVICE = "خیلی دیر شده؟ دوز را دو برابر نکن و اگر مطمئن نیستی از دکتر یا داروساز بپرس."
