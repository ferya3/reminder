package ir.daroyar.app.alarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.daroyar.app.app
import ir.daroyar.app.data.Dose
import ir.daroyar.app.data.DoseStatus
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.logic.fa
import ir.daroyar.app.logic.faTime
import ir.daroyar.app.ui.DaroyarTheme
import ir.daroyar.app.ui.LATE_ADVICE
import ir.daroyar.app.ui.MedPicture
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** The full-screen alarm, shown over the lock screen. */
class AlarmActivity : ComponentActivity() {
    private var test by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        test = intent.getBooleanExtra(EXTRA_TEST, false)
        // Going back leaves the dose open but stops the sound.
        onBackPressedDispatcher.addCallback(this) {
            if (test) app.notifier.cancelTest() else app.scope.launch { app.reminders.refresh() }
            finish()
        }
        setContent {
            // An unanswered alarm must not keep the screen lit all night.
            LaunchedEffect(Unit) { delay(120_000); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            DaroyarTheme(app.prefs.theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (test) TestScreen { app.notifier.cancelTest(); finish() } else Waiting()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        test = intent.getBooleanExtra(EXTRA_TEST, false)
    }

    @Composable
    private fun Waiting() {
        val flow = remember {
            val store = app.repo.store
            combine(store.waitingFlow(), store.medicinesFlow()) { doses, meds ->
                doses.mapNotNull { d -> meds.firstOrNull { it.id == d.medId }?.let { it to d } }
            }
        }
        val list by flow.collectAsStateWithLifecycle(null)
        LaunchedEffect(list) { if (list?.isEmpty() == true) finish() }
        list?.takeIf { it.isNotEmpty() }?.let { l ->
            AlarmScreen(
                l, app.repo.nowMillis(), app.prefs.snoozeMinutes,
                onAnswer = { ids, status -> app.scope.launch { app.reminders.answer(ids, status, onlyIfPending = true) } },
                onSnooze = { ids -> app.scope.launch { app.reminders.snooze(ids) } },
            )
        }
    }

    companion object { const val EXTRA_TEST = "test" }
}

@Composable
private fun TestScreen(onClose: () -> Unit) = Column(
    Modifier.safeDrawingPadding().fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally,
) {
    Text("زنگ آزمایشی", style = MaterialTheme.typography.headlineMedium)
    Text("همه‌چیز درست کار می‌کند. وقت دارو که برسد، نام و عکسش همین‌جا می‌آید.", Modifier.padding(vertical = 16.dp), textAlign = TextAlign.Center)
    Button(onClose, Modifier.fillMaxWidth().height(60.dp)) { Text("فهمیدم") }
}

@Composable
fun AlarmScreen(
    list: List<Pair<Medicine, Dose>>, now: Long, snoozeMinutes: Int,
    onAnswer: (List<Long>, DoseStatus) -> Unit, onSnooze: (List<Long>) -> Unit,
) = Column(Modifier.safeDrawingPadding().fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val ids = list.map { it.second.id }
    Text(faTime(list.maxOf { it.second.minute }), style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
    Text("وقت داروست", style = MaterialTheme.typography.headlineSmall)
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        if (list.size == 1) {
            val (m, d) = list[0]
            MedPicture(m, 220.dp)
            Text(listOf(m.name, m.strength).filter { it.isNotBlank() }.joinToString(" "), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(Notifier.describe(m, d.amount), style = MaterialTheme.typography.titleLarge)
            if (m.notes.isNotBlank()) Text(m.notes, textAlign = TextAlign.Center)
        } else list.forEach { (m, d) ->
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MedPicture(m, 84.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(listOf(m.name, m.strength).filter { it.isNotBlank() }.joinToString(" "), style = MaterialTheme.typography.titleLarge)
                            Text("${Notifier.describe(m, d.amount)} • ساعت ${faTime(d.minute)}")
                            if (m.notes.isNotBlank()) Text(m.notes, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({ onAnswer(listOf(d.id), DoseStatus.TAKEN) }) { Text("مصرف کردم") }
                        TextButton({ onAnswer(listOf(d.id), DoseStatus.SKIPPED) }) { Text("رد کردن") }
                    }
                }
            }
        }
        if (list.any { now - it.second.dueMillis() > 120 * 60_000L }) {
            Text(LATE_ADVICE, color = MaterialTheme.colorScheme.tertiary, textAlign = TextAlign.Center)
        }
    }
    Button({ onAnswer(ids, DoseStatus.TAKEN) }, Modifier.fillMaxWidth().height(64.dp)) {
        Text(if (list.size == 1) "مصرف کردم" else "همه را مصرف کردم", style = MaterialTheme.typography.titleLarge)
    }
    Spacer(Modifier.height(10.dp))
    OutlinedButton({ onSnooze(ids) }, Modifier.fillMaxWidth().height(52.dp)) { Text("${snoozeMinutes.fa()} دقیقه دیگر یادآوری کن") }
    if (list.size == 1) TextButton({ onAnswer(ids, DoseStatus.SKIPPED) }) { Text("این نوبت را رد می‌کنم") }
}
