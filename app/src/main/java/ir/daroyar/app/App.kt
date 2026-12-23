package ir.daroyar.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import ir.daroyar.app.alarm.Notifier
import ir.daroyar.app.alarm.Reminders
import ir.daroyar.app.data.Db
import ir.daroyar.app.data.Photos
import ir.daroyar.app.data.Prefs
import ir.daroyar.app.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    /** Outlives screens, so an answer is saved even if the user leaves at once. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val prefs by lazy { Prefs(this) }
    val repo by lazy { Repository(Room.databaseBuilder(this, Db::class.java, "daroyar.db").build(), Photos(this)) }
    val notifier by lazy { Notifier(this) }
    val reminders by lazy { Reminders(this, repo, prefs, notifier) }

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        scope.launch { repo.cleanUpPhotos() }
    }
}

val Context.app get() = applicationContext as App
