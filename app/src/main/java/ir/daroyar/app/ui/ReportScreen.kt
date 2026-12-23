package ir.daroyar.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.daroyar.app.alarm.Notifier
import ir.daroyar.app.app
import ir.daroyar.app.data.Dose
import ir.daroyar.app.data.DoseStatus
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.logic.Jalali
import ir.daroyar.app.logic.Schedule
import ir.daroyar.app.logic.fa
import ir.daroyar.app.logic.faDate
import ir.daroyar.app.logic.faTime

@Composable
fun ReportScreen(onDay: (Long) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val today = app.repo.today()
    var month by remember { mutableStateOf(Jalali.ofEpochDay(today).copy(day = 1)) }
    val meds by remember { app.repo.store.medicinesFlow() }.collectAsStateWithLifecycle(emptyList())
    val recent by remember { app.repo.store.dosesFlow(today - 29, today) }.collectAsStateWithLifecycle(emptyList())
    val first = month.toEpochDay()
    val inMonth by remember(first) { app.repo.store.dosesFlow(first, first + 30) }.collectAsStateWithLifecycle(emptyList())
    val byDay = inMonth.groupBy { it.day }

    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("گزارش مصرف", style = MaterialTheme.typography.headlineMedium) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("۷ روز اخیر", Schedule.adherence(recent.filter { it.day >= today - 6 }), Modifier.weight(1f))
                Stat("۳۰ روز اخیر", Schedule.adherence(recent), Modifier.weight(1f))
            }
        }
        item {
            Panel {
                MonthGrid(month, { month = it }) { epoch, day ->
                    val percent = Schedule.adherence(byDay[epoch].orEmpty())
                    val color = when {
                        percent == null -> Color.Transparent
                        percent == 100 -> MaterialTheme.colorScheme.primary
                        percent > 0 -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.errorContainer
                    }
                    val text = when {
                        percent == null -> MaterialTheme.colorScheme.onSurface
                        percent == 100 -> MaterialTheme.colorScheme.onPrimary
                        percent > 0 -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onErrorContainer
                    }
                    Box(
                        Modifier.fillMaxSize().clip(CircleShape).background(color).clickable(epoch <= today) { onDay(epoch) }
                            .semantics { contentDescription = faDate(epoch) + (percent?.let { "، ${it.fa()} درصد" } ?: "") },
                        Alignment.Center,
                    ) { Text(day.fa(), color = text) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Legend(MaterialTheme.colorScheme.primary, "کامل")
                    Legend(MaterialTheme.colorScheme.tertiaryContainer, "ناقص")
                    Legend(MaterialTheme.colorScheme.errorContainer, "مصرف نشده")
                }
            }
        }
        val perMed = meds.mapNotNull { m -> Schedule.adherence(recent.filter { it.medId == m.id })?.let { m to it } }
        if (perMed.isNotEmpty()) item {
            Panel {
                Text("هر دارو در ۳۰ روز اخیر", style = MaterialTheme.typography.titleMedium)
                perMed.forEach { (m, p) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MedPicture(m, 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(m.name); Text("${p.fa()}٪") }
                            LinearProgressIndicator({ p / 100f }, Modifier.fillMaxWidth(), drawStopIndicator = {})
                        }
                    }
                }
            }
        }
        if (recent.isNotEmpty()) item {
            Button({
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, reportText(meds, recent, today))
                context.startActivity(Intent.createChooser(send, "فرستادن گزارش"))
            }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Share, null)
                Text("فرستادن گزارش ۳۰ روزه برای دکتر", Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun Stat(label: String, percent: Int?, modifier: Modifier) = Panel(modifier) {
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
    Text(percent?.let { "${it.fa()}٪" } ?: "—", style = MaterialTheme.typography.headlineMedium)
}

@Composable
private fun Legend(color: Color, label: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(12.dp).clip(CircleShape).background(color))
    Text(label, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
}

fun reportText(meds: List<Medicine>, doses: List<Dose>, today: Long): String = buildString {
    appendLine("گزارش مصرف دارو از ${faDate(today - 29, true)} تا ${faDate(today, true)}")
    meds.forEach { m ->
        val own = doses.filter { it.medId == m.id && it.status != DoseStatus.PENDING }
        if (own.isEmpty()) return@forEach
        appendLine()
        appendLine("▪ ${m.name} ${m.strength}".trimEnd())
        appendLine("  برنامه: ${describeSchedule(m)}")
        val needed = own.filter { it.asNeeded }
        if (needed.isNotEmpty()) appendLine("  مصرف در صورت نیاز: ${needed.size.fa()} بار (هر بار ${Notifier.describe(m, needed.last().amount)})")
        val planned = own - needed.toSet()
        if (planned.isEmpty()) return@forEach
        appendLine(
            "  مصرف‌شده ${planned.count { it.status == DoseStatus.TAKEN }.fa()} از ${planned.size.fa()} نوبت (${Schedule.adherence(planned)!!.fa()}٪)",
        )
        val notTaken = planned.filter { it.status != DoseStatus.TAKEN }
        if (notTaken.isNotEmpty()) appendLine("  مصرف‌نشده: " + notTaken.joinToString("، ") { "${faDate(it.day)} ${faTime(it.minute)}" })
    }
}
