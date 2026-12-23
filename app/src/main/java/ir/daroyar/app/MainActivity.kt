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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.daroyar.app.ui.DaroyarTheme
import ir.daroyar.app.ui.EditScreen
import ir.daroyar.app.ui.MedsScreen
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

@Composable
fun MainScreen(startTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    var editing by rememberSaveable { mutableLongStateOf(CLOSED) }
    val today = LocalContext.current.app.repo.today()
    var day by rememberSaveable { mutableLongStateOf(today) }

    if (editing != CLOSED) {
        EditScreen(editing) { editing = CLOSED }
        return
    }
    BackHandler(tab != 0) { tab = 0 }
    Scaffold(
        bottomBar = {
            NavigationBar {
                listOf(
                    "امروز" to Icons.Default.Home, "داروها" to Icons.AutoMirrored.Filled.List,
                    "گزارش" to Icons.Default.DateRange, "تنظیمات" to Icons.Default.Settings,
                ).forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(tab == i, { tab = i; if (i == 0) day = today }, { Icon(icon, null) }, label = { Text(label) })
                }
            }
        },
        floatingActionButton = {
            if (tab == 1) ExtendedFloatingActionButton({ Text("داروی جدید") }, { Icon(Icons.Default.Add, "داروی جدید") }, { editing = NEW })
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            when (tab) {
                0 -> TodayScreen(day, { day = it }, onAdd = { editing = NEW }, onOpenSettings = { tab = 3 })
                1 -> MedsScreen { editing = it }
                2 -> ReportScreen { day = it; tab = 0 }
                else -> SettingsScreen()
            }
        }
    }
}
