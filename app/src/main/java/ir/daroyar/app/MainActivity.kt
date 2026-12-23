package ir.daroyar.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.daroyar.app.ui.DaroyarTheme
import ir.daroyar.app.ui.MedicineForm
import ir.daroyar.app.ui.MedsScreen
import ir.daroyar.app.ui.PickMedicine
import ir.daroyar.app.ui.ReminderForm
import ir.daroyar.app.ui.RemindersScreen
import ir.daroyar.app.ui.ReportScreen
import ir.daroyar.app.ui.SettingsScreen
import ir.daroyar.app.ui.TodayScreen
import ir.daroyar.app.ui.isDark
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme = app.prefs.theme
            val dark = isDark(theme)
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val style = SystemBarStyle.auto(clear, clear) { dark }
                enableEdgeToEdge(style, style)
            }
            DaroyarTheme(theme) { MainScreen() }
        }
    }

    override fun onResume() {
        super.onResume()
        app.scope.launch { app.reminders.refresh() }
    }
}

private const val CLOSED = -1L
private const val NEW = 0L

private const val TODAY = 0
private const val MEDICINES = 1
private const val REMINDERS = 2
private const val REPORT = 3
private const val SETTINGS = 4

@Composable
fun MainScreen(startTab: Int = TODAY) {
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    var medicine by rememberSaveable { mutableLongStateOf(CLOSED) }
    var reminder by rememberSaveable { mutableLongStateOf(CLOSED) }
    var picking by rememberSaveable { mutableStateOf(false) }
    /** Counts "save and add another", so each medicine starts with an empty form. */
    var form by rememberSaveable { mutableIntStateOf(0) }
    val today = LocalContext.current.app.repo.today()
    var day by rememberSaveable { mutableLongStateOf(today) }

    val addMedicine = { tab = MEDICINES; medicine = NEW }
    if (medicine != CLOSED) {
        key(form) { MedicineForm(medicine, onClose = { medicine = CLOSED; form++ }, onNext = { form++ }) }
        return
    }
    if (reminder != CLOSED) {
        ReminderForm(reminder) { reminder = CLOSED }
        return
    }
    if (picking) {
        PickMedicine({ tab = REMINDERS; picking = false; reminder = it }, { picking = false; addMedicine() }) { picking = false }
        return
    }
    BackHandler(tab != TODAY) { tab = TODAY }
    Scaffold(
        bottomBar = {
            NavigationBar {
                listOf(
                    "امروز" to Icons.Default.Home, "داروها" to Icons.AutoMirrored.Filled.List, "یادآوری" to Icons.Default.Notifications,
                    "گزارش" to Icons.Default.DateRange, "تنظیمات" to Icons.Default.Settings,
                ).forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(tab == i, { tab = i; if (i == TODAY) day = today }, { Icon(icon, null) }, label = { Text(label, maxLines = 1) })
                }
            }
        },
        floatingActionButton = {
            if (tab == MEDICINES) Fab("داروی جدید", addMedicine)
            if (tab == REMINDERS) Fab("یادآوری جدید") { picking = true }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            when (tab) {
                TODAY -> TodayScreen(day, { day = it }, onAdd = addMedicine, onAddReminder = { picking = true }, onOpenSettings = { tab = SETTINGS })
                MEDICINES -> MedsScreen({ medicine = it }, { reminder = it })
                REMINDERS -> RemindersScreen({ reminder = it }, { picking = true }, addMedicine)
                REPORT -> ReportScreen { day = it; tab = TODAY }
                else -> SettingsScreen()
            }
        }
    }
}

@Composable
private fun Fab(label: String, onClick: () -> Unit) =
    ExtendedFloatingActionButton({ Text(label) }, { Icon(Icons.Default.Add, label) }, onClick)
