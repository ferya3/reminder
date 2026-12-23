package ir.daroyar.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** User settings, observable from Compose. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** true: rings like an alarm clock; false: ordinary notification. */
    var alarmStyle by bool("alarmStyle", true)
    var snoozeMinutes by int("snoozeMinutes", 10)
    var repeatMinutes by int("repeatMinutes", 5)
    var repeatCount by int("repeatCount", 3)
    /** 0 system, 1 light, 2 dark. */
    var theme by int("theme", 0)

    private fun int(key: String, default: Int) = object : ReadWriteProperty<Any?, Int> {
        var state by mutableStateOf(sp.getInt(key, default))
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) { state = value; sp.edit { putInt(key, value) } }
    }

    private fun bool(key: String, default: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        var state by mutableStateOf(sp.getBoolean(key, default))
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) { state = value; sp.edit { putBoolean(key, value) } }
    }
}
