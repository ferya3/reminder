package ir.daroyar.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.daroyar.app.app
import ir.daroyar.app.data.Food
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.logic.fa
import ir.daroyar.app.logic.faDate
import kotlinx.coroutines.launch

@Composable
fun RemindersScreen(onEdit: (Long) -> Unit, onPick: () -> Unit, onAddMedicine: () -> Unit) {
    val app = LocalContext.current.app
    val all = remember { app.repo.store.medicinesFlow() }.collectAsStateWithLifecycle(null).value ?: return
    val without = all.count { !it.hasReminder }
    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("یادآوری‌ها", style = MaterialTheme.typography.headlineMedium) }
        if (all.isEmpty()) item {
            Column(Modifier.padding(top = 24.dp), Arrangement.spacedBy(16.dp)) {
                Text("هنوز دارویی نداری. اول داروهایت را اضافه کن، بعد اینجا برایشان یادآوری بگذار.")
                Button(onAddMedicine) { Text("افزودن دارو") }
            }
        } else if (without > 0) item {
            Panel(Modifier.clickable(onClick = onPick), MaterialTheme.colorScheme.tertiaryContainer) {
                Text("${without.fa()} دارو هنوز یادآوری ندارد؛ برای انتخاب بزن.", color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
        items(all.filter { it.hasReminder }, { it.id }) { m -> ReminderCard(m) { onEdit(m.id) } }
    }
}

@Composable
private fun ReminderCard(m: Medicine, onEdit: () -> Unit) {
    val app = LocalContext.current.app
    val ended = m.endDay != null && m.endDay < app.repo.today()
    Panel(Modifier.clickable(onClickLabel = "ویرایش یادآوری", onClick = onEdit)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MedPicture(m, 64.dp, zoomable = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.title, style = MaterialTheme.typography.titleMedium)
                Text(describeSchedule(m), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                if (m.food != Food.ANY) Text(m.food.label, style = MaterialTheme.typography.bodySmall)
                if (m.notes.isNotBlank()) Text(m.notes, style = MaterialTheme.typography.bodySmall)
                if (m.paused || ended) Text(if (ended) "دوره تمام شده" else "متوقف شده", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelLarge)
                else if (m.endDay != null) Text("تا ${faDate(m.endDay)}", style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Default.Edit, "ویرایش یادآوری", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!ended) TextButton({ app.scope.launch { app.reminders.edit { setPaused(m.id, !m.paused) } } }) { Text(if (m.paused) "ادامه بده" else "توقف موقت") }
    }
}

/** Choosing the medicine a new reminder is for; those without one come first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickMedicine(onPick: (Long) -> Unit, onAddMedicine: () -> Unit, onClose: () -> Unit) {
    val app = LocalContext.current.app
    val all = remember { app.repo.store.medicinesFlow() }.collectAsStateWithLifecycle(emptyList()).value
    BackHandler(onBack = onClose)
    Scaffold(topBar = {
        TopAppBar({ Text("برای کدام دارو؟") }, navigationIcon = { IconButton(onClose) { Icon(Icons.Default.Close, "بستن") } })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(all.sortedBy { it.hasReminder }, { it.id }) { m ->
                Panel(Modifier.clickable { onPick(m.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MedPicture(m, 64.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(m.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (m.hasReminder) "یادآوری دارد؛ برای ویرایش بزن" else describeSchedule(m),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            item { OutlinedButton(onAddMedicine) { Text("دارویم در فهرست نیست") } }
        }
    }
}
