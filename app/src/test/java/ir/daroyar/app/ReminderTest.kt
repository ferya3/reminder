package ir.daroyar.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.daroyar.app.alarm.Notifier
import ir.daroyar.app.alarm.Reminders
import ir.daroyar.app.data.Db
import ir.daroyar.app.data.DoseStatus
import ir.daroyar.app.data.DoseTime
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.data.Photos
import ir.daroyar.app.data.Prefs
import ir.daroyar.app.data.Repeat
import ir.daroyar.app.data.Repository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class ReminderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val zone = ZoneId.systemDefault()
    private val day = LocalDate.of(2027, 1, 10)
    private var now = day.atTime(7, 0)
    private lateinit var db: Db
    private lateinit var repo: Repository
    private lateinit var reminders: Reminders
    private val nm = context.getSystemService(NotificationManager::class.java)

    @Before fun setUp() {
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        db = Room.inMemoryDatabaseBuilder(context, Db::class.java).build()
        repo = Repository(db, Photos(context)) { Clock.fixed(now.atZone(zone).toInstant(), zone) }
        reminders = Reminders(context, repo, Prefs(context), Notifier(context))
    }

    @After fun tearDown() = db.close()

    private fun med(vararg minutes: Int) =
        Medicine(name = "متفورمین", repeat = Repeat.DAILY, startDay = day.toEpochDay(), times = minutes.map { DoseTime(it, 1.0) })
    private suspend fun add(m: Medicine): Long { var id = 0L; reminders.edit { id = save(m) }; return id }
    private suspend fun at(t: LocalDateTime) { now = t; reminders.refresh() }
    private suspend fun statuses(d: LocalDate = day) = repo.store.allDoses().filter { it.day == d.toEpochDay() }.map { it.status }
    private fun shown(): Notification? = nm.activeNotifications.firstOrNull { it.id == Notifier.DOSES_ID }?.notification
    private fun nextAlarmClock(): LocalDateTime? = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .firstOrNull { it.alarmClockInfo != null }?.let { LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(it.triggerAtMs), zone) }

    @Test fun `rings on time, repeats, then goes quiet`() = runBlocking {
        add(med(480, 1200))
        assertNull(shown())
        assertEquals(day.atTime(8, 0), nextAlarmClock())

        at(day.atTime(8, 0))
        assertEquals(Notifier.ALARM, shown()!!.channelId)
        assertNotNull(shown()!!.fullScreenIntent)
        assertTrue(shown()!!.flags and Notification.FLAG_INSISTENT != 0)
        assertEquals(day.atTime(8, 5), nextAlarmClock())

        at(day.atTime(8, 1))
        assertEquals(Notifier.QUIET, shown()!!.channelId)

        for (m in listOf(5, 10, 15)) { at(day.atTime(8, m)); assertEquals(Notifier.ALARM, shown()!!.channelId) }
        at(day.atTime(8, 20))
        assertEquals(Notifier.QUIET, shown()!!.channelId)
        assertEquals(day.atTime(20, 0), nextAlarmClock())

        at(day.atTime(20, 0))
        assertEquals(listOf(DoseStatus.MISSED, DoseStatus.PENDING), statuses())
    }

    @Test fun `taking twice counts once and undo restores the stock`() = runBlocking {
        val id = add(med(480).copy(stock = 10.0))
        at(day.atTime(8, 0))
        val dose = repo.store.pending().first().id
        reminders.answer(listOf(dose), DoseStatus.TAKEN, onlyIfPending = true)
        reminders.answer(listOf(dose), DoseStatus.TAKEN, onlyIfPending = true)
        assertEquals(9.0, repo.store.medicine(id)!!.stock!!, 0.0)
        assertNull(shown())
        assertEquals(day.plusDays(1).atTime(8, 0), nextAlarmClock())
        reminders.answer(listOf(dose), DoseStatus.PENDING)
        assertEquals(10.0, repo.store.medicine(id)!!.stock!!, 0.0)
        assertNull("undo must not ring at once", shown())
    }

    @Test fun `snooze silences and rings again`() = runBlocking {
        add(med(480))
        at(day.atTime(8, 0))
        reminders.snooze(listOf(repo.store.pending().first().id))
        assertNull(shown())
        assertEquals(day.atTime(8, 10), nextAlarmClock())
        at(day.atTime(8, 10))
        assertEquals(Notifier.ALARM, shown()!!.channelId)
    }

    @Test fun `phone off for days`() = runBlocking {
        add(med(480))
        at(day.plusDays(6).atTime(9, 0))
        for (i in 0L..5L) assertEquals(listOf(DoseStatus.MISSED), statuses(day.plusDays(i)))
        assertEquals("today's late dose still rings", Notifier.ALARM, shown()!!.channelId)
    }

    @Test fun `rare schedules keep being planned by the daily upkeep`() = runBlocking {
        add(med(480).copy(repeat = Repeat.INTERVAL, intervalDays = 30))
        at(day.atTime(8, 0))
        reminders.answer(repo.store.pending().map { it.id }, DoseStatus.TAKEN)
        for (i in 1L..29L) at(day.plusDays(i).atTime(0, 5))
        assertEquals(day.plusDays(30).atTime(8, 0), nextAlarmClock())
    }

    @Test fun `editing keeps history and never doubles today's dose`() = runBlocking {
        val id = add(med(480))
        at(day.atTime(8, 0))
        reminders.answer(repo.store.pending().take(1).map { it.id }, DoseStatus.TAKEN)
        now = day.atTime(8, 30)
        val m = repo.store.medicine(id)!!
        reminders.edit { save(m.copy(times = listOf(DoseTime(540, 2.0)))) }
        assertEquals(listOf(DoseStatus.TAKEN), statuses())
        assertEquals(day.plusDays(1).atTime(9, 0), nextAlarmClock())
    }

    @Test fun `pausing stops everything and resuming does not invent missed doses`() = runBlocking {
        val id = add(med(480))
        at(day.atTime(8, 0))
        reminders.edit { setPaused(id, true) }
        assertNull(shown())
        assertNull(nextAlarmClock())
        at(day.plusDays(5).atTime(12, 0))
        reminders.edit { setPaused(id, false) }
        assertEquals(1, repo.store.allDoses().count { it.status == DoseStatus.MISSED })
        assertEquals(day.plusDays(6).atTime(8, 0), nextAlarmClock())
    }

    @Test fun `reminder is added to a listed medicine and removed again`() = runBlocking {
        val id = add(Medicine(name = "سفالکسین", startDay = day.toEpochDay(), stock = 9.0))
        assertNull(nextAlarmClock())
        reminders.edit { edit(id) { it.copy(repeat = Repeat.DAILY, times = listOf(DoseTime(480, 1.0))) } }
        assertEquals(day.atTime(8, 0), nextAlarmClock())
        at(day.atTime(8, 0))
        reminders.edit { removeReminder(id) }
        assertNull(shown())
        assertNull(nextAlarmClock())
        assertEquals("medicine and history stay", listOf(DoseStatus.MISSED), statuses())
        assertEquals(9.0, repo.store.medicine(id)!!.stock!!, 0.0)
    }

    @Test fun `low stock is announced once`() = runBlocking {
        add(med(480, 600, 720).copy(stock = 6.0, lowStock = 5.0))
        fun alerts() = nm.activeNotifications.count { it.id >= Notifier.STOCK_ID_BASE }
        at(day.atTime(8, 0))
        reminders.answer(listOf(repo.store.pending().first().id), DoseStatus.TAKEN)
        assertEquals(1, alerts())
        nm.cancelAll()
        reminders.answer(listOf(repo.store.pending().first().id), DoseStatus.TAKEN)
        assertEquals(0, alerts())
    }

    @Test fun `backup round trip with photo, broken file changes nothing`() = runBlocking {
        val source = File(context.cacheDir, "pill.png")
        source.outputStream().use { Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val photo = repo.photos.import(Uri.fromFile(source))!!
        val id = add(med(480).copy(photo = photo, stock = 4.0, endDay = day.toEpochDay() + 9))
        at(day.atTime(8, 0))
        reminders.answer(repo.store.pending().take(1).map { it.id }, DoseStatus.TAKEN)
        val before = repo.store.medicine(id)
        val file = ByteArrayOutputStream().also { repo.export(it) }.toByteArray()

        assertTrue(runCatching { repo.import(ByteArrayInputStream("nonsense".toByteArray())) }.isFailure)
        assertEquals(before, repo.store.medicine(id))

        repo.photos.file(photo).delete()
        reminders.edit { delete(id) }
        assertTrue(repo.store.allDoses().isEmpty())
        reminders.edit { import(ByteArrayInputStream(file)) }
        assertEquals(before, repo.store.medicine(id))
        assertEquals(DoseStatus.TAKEN, statuses().single())
        assertTrue(repo.photos.file(photo).length() > 0)
    }
}
