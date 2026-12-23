package ir.daroyar.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ir.daroyar.app.alarm.Notifier
import ir.daroyar.app.app
import ir.daroyar.app.logic.Jalali
import ir.daroyar.app.logic.fa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@SuppressLint("BatteryLife", "InlinedApi") // Personal, sideloaded reminder: late alarms are the worse problem.
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val app = context.app
    val prefs = app.prefs
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    val pkg = Uri.parse("package:${context.packageName}")
    fun open(action: String, data: Uri? = pkg, extras: Intent.() -> Unit = {}) {
        runCatching { context.startActivity(Intent(action, data).apply(extras)) }
            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) } }
    }
    fun openNotifications() = open(Settings.ACTION_APP_NOTIFICATION_SETTINGS, null) { putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> resumed++; if (!ok) openNotifications() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(2.dp))
        Text("تنظیمات", style = MaterialTheme.typography.headlineMedium)

        Panel {
            Text("سلامت یادآوری", style = MaterialTheme.typography.titleMedium)
            Text("برای اینکه زنگ همیشه سر وقت بیاید، همهٔ این‌ها باید تیک داشته باشند.", style = MaterialTheme.typography.bodySmall)
            remember(resumed, prefs.alarmStyle) { app.notifier.remindersAllowed(prefs.alarmStyle) }.let {
                Check(it, "نمایش اعلان") { if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotifications() }
            }
            Check(remember(resumed) { app.reminders.canBeExact() }, "زنگ در دقیقهٔ دقیق") { open(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) }
            Check(remember(resumed) { app.notifier.fullScreenAllowed() }, "نمایش تمام‌صفحه روی قفل") { open(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT) }
            Check(
                remember(resumed) { context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) },
                "آزاد از محدودیت باتری",
            ) { open(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) }
            Text(
                "در گوشی‌های شیائومی، هواوی، اوپو و ویوو، «اجرای خودکار» (Autostart) را هم در تنظیمات برنامه روشن کن و برنامه را Force stop نکن.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row {
                TextButton({ open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) }) { Text("تنظیمات برنامه") }
                TextButton({
                    app.reminders.scheduleTest()
                    Toast.makeText(context, "تا ۱۰ ثانیه دیگر زنگ می‌زند؛ گوشی را قفل کن.", Toast.LENGTH_LONG).show()
                }) { Text("زنگ آزمایشی") }
            }
        }

        Panel {
            Text("یادآوری", style = MaterialTheme.typography.titleMedium)
            Chips(listOf(true, false), prefs.alarmStyle, { if (it) "زنگ آلارم" else "اعلان ساده" }) { prefs.alarmStyle = it }
            Text("«بعداً یادآوری کن» یعنی", style = MaterialTheme.typography.labelLarge)
            Chips(listOf(5, 10, 15, 30, 60), prefs.snoozeMinutes, { "${it.fa()} دقیقه" }) { prefs.snoozeMinutes = it }
            Text("اگر جواب ندادم، دوباره زنگ بزن", style = MaterialTheme.typography.labelLarge)
            Chips(listOf(0, 1, 3, 5, 10), prefs.repeatCount, { if (it == 0) "نزن" else "${it.fa()} بار" }) { prefs.repeatCount = it }
            if (prefs.repeatCount > 0) {
                Text("با فاصلهٔ", style = MaterialTheme.typography.labelLarge)
                Chips(listOf(3, 5, 10, 15), prefs.repeatMinutes, { "${it.fa()} دقیقه" }) { prefs.repeatMinutes = it }
            }
            TextButton({
                open(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, null) {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    putExtra(Settings.EXTRA_CHANNEL_ID, if (prefs.alarmStyle) Notifier.ALARM else Notifier.SIMPLE)
                }
            }) { Text("تغییر صدا و لرزش") }
        }

        Panel {
            Text("ظاهر", style = MaterialTheme.typography.titleMedium)
            Chips(listOf(0, 1, 2), prefs.theme, { listOf("مثل گوشی", "روشن", "تیره")[it] }) { prefs.theme = it }
        }

        Backup()
        Text(
            "اطلاعاتت فقط روی همین گوشی است و به اینترنت فرستاده نمی‌شود. دارویار فقط یادآوری می‌کند و جای نظر پزشک را نمی‌گیرد.",
            Modifier.padding(bottom = 24.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun Backup() {
    val context = LocalContext.current
    val app = context.app
    var restore by remember { mutableStateOf<Uri?>(null) }
    fun run(done: String, failed: String, work: suspend () -> Unit) {
        app.scope.launch {
            val ok = runCatching { work() }.isSuccess
            withContext(Dispatchers.Main) { Toast.makeText(app, if (ok) done else failed, Toast.LENGTH_LONG).show() }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) run("پشتیبان ذخیره شد", "ذخیرهٔ پشتیبان ناموفق بود") { context.contentResolver.openOutputStream(uri, "wt")!!.use { app.repo.export(it) } }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restore = it }
    Panel {
        Text("پشتیبان‌گیری", style = MaterialTheme.typography.titleMedium)
        Text("داروها، عکس‌ها و سابقه در یک فایل ذخیره می‌شوند تا روی گوشی دیگر هم برگردند.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({
                val j = Jalali.ofEpochDay(app.repo.today())
                save.launch("daroyar-%d-%02d-%02d.zip".format(java.util.Locale.ROOT, j.year, j.month, j.day))
            }) { Text("گرفتن پشتیبان") }
            OutlinedButton({ load.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("بازگرداندن") }
        }
    }
    restore?.let { uri ->
        Confirm("بازگرداندن پشتیبان", "همهٔ داروها و سابقهٔ فعلی با محتوای فایل جایگزین می‌شود.", "جایگزین کن", { restore = null }) {
            run("پشتیبان برگردانده شد", "این فایل پشتیبان درست نیست؛ چیزی عوض نشد") {
                app.reminders.edit { context.contentResolver.openInputStream(uri)!!.use { import(it) } }
            }
        }
    }
}

@Composable
private fun Check(ok: Boolean, label: String, onFix: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Icon(
        if (ok) Icons.Default.Check else Icons.Default.Warning, if (ok) "درست است" else "نیاز به تنظیم",
        tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
    )
    Spacer(Modifier.width(10.dp))
    Text(label, Modifier.weight(1f))
    if (!ok) TextButton(onFix) { Text("درستش کن") }
}
