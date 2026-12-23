package ir.daroyar.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.daroyar.app.app
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.data.Repeat
import ir.daroyar.app.logic.Schedule
import ir.daroyar.app.logic.WEEKDAYS
import ir.daroyar.app.logic.fa
import ir.daroyar.app.logic.faDate
import ir.daroyar.app.logic.faNumber
import ir.daroyar.app.logic.faTime
import ir.daroyar.app.logic.parseAmount
import kotlinx.coroutines.launch

fun describeSchedule(m: Medicine): String {
    val days = when (m.repeat) {
        Repeat.WEEKDAYS -> WEEKDAYS.filterIndexed { i, _ -> m.weekdays shr i and 1 == 1 }.joinToString("، ")
        Repeat.INTERVAL -> "هر ${m.intervalDays.fa()} روز"
        Repeat.CYCLE -> "${m.cycleOn.fa()} روز مصرف، ${m.cycleOff.fa()} روز استراحت"
        else -> m.repeat.label
    }
    return if (m.repeat == Repeat.AS_NEEDED) days else "$days • ساعت " + m.times.sortedBy { it.minute }.joinToString("، ") { faTime(it.minute) }
}

@Composable
fun MedsScreen(onEdit: (Long) -> Unit) {
    val app = LocalContext.current.app
    val meds by remember { app.repo.store.medicinesFlow() }.collectAsStateWithLifecycle(null)
    val list = meds ?: return
    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("داروهای من", style = MaterialTheme.typography.headlineMedium) }
        if (list.isEmpty()) item { Text("هنوز دارویی اضافه نکرده‌ای.", Modifier.padding(top = 24.dp)) }
        items(list, { it.id }) { MedCard(it) { onEdit(it.id) } }
    }
}

@Composable
private fun MedCard(m: Medicine, onEdit: () -> Unit) {
    val app = LocalContext.current.app
    var refill by remember { mutableStateOf(false) }
    val ended = m.endDay != null && m.endDay < app.repo.today()
    Panel(Modifier.clickable(onClickLabel = "ویرایش", onClick = onEdit)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MedPicture(m, 64.dp, zoomable = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(listOf(m.name, m.strength).filter { it.isNotBlank() }.joinToString(" "), style = MaterialTheme.typography.titleMedium)
                Text(describeSchedule(m), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                if (m.paused || ended) Text(if (ended) "دوره تمام شده" else "متوقف شده", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelLarge)
                else if (m.endDay != null) Text("تا ${faDate(m.endDay)}", style = MaterialTheme.typography.bodySmall)
                if (m.stock != null) {
                    val use = Schedule.dailyUse(m)
                    val left = if (use > 0 && !m.paused && !ended) " (حدود ${(m.stock / use).toInt().fa()} روز)" else ""
                    Text(
                        "موجودی: ${faNumber(m.stock)} ${m.form.unit}$left",
                        color = if (m.stock <= m.lowStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Icon(Icons.Default.Edit, "ویرایش", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row {
            if (!ended) TextButton({ app.scope.launch { app.reminders.edit { setPaused(m.id, !m.paused) } } }) { Text(if (m.paused) "ادامه بده" else "توقف موقت") }
            if (m.stock != null) TextButton({ refill = true }) { Text("افزودن موجودی") }
        }
    }
    if (refill) {
        var text by remember { mutableStateOf("") }
        val amount = parseAmount(text)
        AlertDialog(
            onDismissRequest = { refill = false },
            title = { Text("افزودن موجودی ${m.name}") },
            text = {
                OutlinedTextField(
                    text, { text = it }, label = { Text("چند ${m.form.unit} خریدی؟") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = text.isNotEmpty() && amount == null,
                )
            },
            confirmButton = {
                TextButton({ refill = false; app.scope.launch { app.reminders.edit { addStock(m.id, amount!!) } } }, enabled = amount != null) { Text("اضافه کن") }
            },
            dismissButton = { TextButton({ refill = false }) { Text("انصراف") } },
        )
    }
}
