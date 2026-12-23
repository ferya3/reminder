package ir.daroyar.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import ir.daroyar.app.alarm.AlarmScreen
import ir.daroyar.app.data.Dose
import ir.daroyar.app.data.DoseStatus
import ir.daroyar.app.data.DoseTime
import ir.daroyar.app.data.Food
import ir.daroyar.app.data.MedForm
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.data.Repeat
import ir.daroyar.app.ui.DaroyarTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drives the real screens; `gradlew recordRoborazziDebug` also saves pictures of them. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class ScreenTest {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<App>()
    private val today = app.repo.today()

    private fun pillPhoto(): String {
        val name = "sample.jpg"
        val b = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(120, 150, 170))
        c.drawCircle(300f, 300f, 190f, Paint().apply { color = Color.WHITE })
        c.drawRect(130f, 292f, 470f, 308f, Paint().apply { color = Color.LTGRAY })
        app.repo.photos.file(name).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return name
    }

    private fun seed() = runBlocking {
        val s = app.repo.store
        val a = s.insert(Medicine(name = "متفورمین", strength = "۵۰۰ میلی‌گرم", photo = pillPhoto(), repeat = Repeat.DAILY, food = Food.AFTER, times = listOf(DoseTime(1, 1.0), DoseTime(1439, 1.0)), stock = 24.0, startDay = today - 40, generatedThrough = today))
        val b = s.insert(Medicine(name = "آموکسی‌سیلین", form = MedForm.CAPSULE, color = 3, repeat = Repeat.DAILY, times = listOf(DoseTime(1, 1.0)), stock = 3.0, startDay = today - 5, endDay = today + 2, generatedThrough = today, notes = "با یک لیوان آب"))
        s.insert(Medicine(name = "استامینوفن", color = 1, repeat = Repeat.AS_NEEDED))
        s.insert(Medicine(name = "ویتامین D3", form = MedForm.DROPS, color = 4))
        s.insertDoses((0L..25L).flatMap { i ->
            listOf(
                Dose(medId = a, day = today - i, minute = 1, amount = 1.0, status = if (i % 9 == 4L) DoseStatus.MISSED else DoseStatus.TAKEN, actedAt = System.currentTimeMillis() - i * 86_400_000),
                Dose(medId = a, day = today - i, minute = 1439, amount = 1.0, status = if (i == 0L) DoseStatus.PENDING else if (i % 6 == 4L) DoseStatus.MISSED else DoseStatus.TAKEN),
            )
        } + Dose(medId = b, day = today, minute = 1, amount = 1.0, status = DoseStatus.PENDING))
    }

    @Before fun clear() = runBlocking { app.repo.store.deleteAllMedicines() }

    private fun shot(name: String) {
        // Photos load on a background thread; give them a moment.
        Thread.sleep(400); rule.waitForIdle()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/shots/$name.png")
    }

    private fun show(tab: Int, theme: Int = 1) {
        rule.setContent { DaroyarTheme(theme) { MainScreen(tab) } }
        rule.waitUntil(5000) { rule.onAllNodes(hasText("امروز")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun today() { seed(); show(0); rule.waitUntil(5000) { rule.onAllNodes(hasText("آموکسی‌سیلین")).fetchSemanticsNodes().isNotEmpty() }; shot("today") }
    @Test fun todayDark() { seed(); show(0, 2); rule.waitUntil(5000) { rule.onAllNodes(hasText("آموکسی‌سیلین")).fetchSemanticsNodes().isNotEmpty() }; shot("today-dark") }
    @Test fun todayEmpty() { show(0); shot("today-empty") }
    @Test fun medicines() { seed(); show(1); rule.waitUntil(5000) { rule.onAllNodes(hasText("آموکسی‌سیلین")).fetchSemanticsNodes().isNotEmpty() }; shot("medicines") }
    @Test fun report() { seed(); show(3); rule.waitUntil(5000) { rule.onAllNodes(hasText("هر دارو در ۳۰ روز اخیر")).fetchSemanticsNodes().isNotEmpty() }; shot("report") }
    @Test fun reminders() { seed(); show(2); rule.waitUntil(5000) { rule.onAllNodes(hasText("آموکسی‌سیلین")).fetchSemanticsNodes().isNotEmpty() }; shot("reminders") }
    @Test fun settings() { show(4); shot("settings") }

    @Test fun alarm() {
        val m = Medicine(id = 1, name = "متفورمین", strength = "۵۰۰ میلی‌گرم", photo = pillPhoto(), food = Food.AFTER, notes = "با یک لیوان آب")
        val d = Dose(id = 1, medId = 1, day = today, minute = 480, amount = 1.0, rings = 1)
        rule.setContent { DaroyarTheme(1) { AlarmScreen(listOf(m to d), d.dueMillis(), 10, { _, _ -> }, {}) } }
        shot("alarm")
    }

    @Test fun alarmSeveral() {
        val m = Medicine(id = 1, name = "متفورمین", photo = pillPhoto(), food = Food.AFTER)
        val n = Medicine(id = 2, name = "ویتامین D3", form = MedForm.DROPS, color = 3)
        val d = Dose(id = 1, medId = 1, day = today, minute = 480, amount = 1.0, rings = 1)
        rule.setContent { DaroyarTheme(2) { Surface { AlarmScreen(listOf(m to d, n to d.copy(id = 2, amount = 5.0)), d.dueMillis(), 10, { _, _ -> }, {}) } } }
        shot("alarm-several")
    }

    private fun waitFor(text: String) = rule.waitUntil(5000) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `add all medicines first, then pick one and write its instructions`() {
        show(0)
        waitFor("افزودن دارو")
        rule.onNodeWithText("افزودن دارو").performClick()
        rule.onNodeWithText("ذخیره").performClick()
        rule.onNodeWithText("نام دارو را بنویس").assertExists()
        rule.onNodeWithText("نام دارو").performTextInput("سفالکسین")
        shot("form-medicine")
        rule.onNodeWithText("ذخیره و افزودن داروی بعدی").performClick()
        rule.onNodeWithText("سفالکسین").assertDoesNotExist()
        rule.onNodeWithText("نام دارو").performTextInput("متفورمین")
        rule.onNodeWithText("ذخیره").performClick()
        waitFor("متفورمین"); waitFor("سفالکسین")

        rule.onNodeWithText("یادآوری").performClick()
        waitFor("۲ دارو هنوز یادآوری ندارد؛ برای انتخاب بزن.")
        rule.onNodeWithContentDescription("یادآوری جدید").performClick()
        waitFor("سفالکسین")
        shot("pick")
        rule.onNodeWithText("سفالکسین").performClick()
        waitFor("دستور مصرف")
        rule.onNodeWithText("مثلاً «با یک لیوان آب»").performTextInput("بعد از صبحانه با آب زیاد")
        shot("form-reminder")
        rule.onNodeWithText("هر ۸ ساعت").performScrollTo().performClick()
        rule.onNodeWithText("۸:۰۰").performScrollTo().performClick()
        rule.onNodeWithText("انصراف").performClick()
        rule.onNodeWithText("شروع").performScrollTo()
        rule.onAllNodesWithText(ir.daroyar.app.logic.faDate(today, true)).onFirst().performClick()
        rule.onNodeWithText("انتخاب").performClick()
        rule.onNodeWithText("ذخیرهٔ یادآوری").performClick()
        waitFor("بعد از صبحانه با آب زیاد")

        val meds = runBlocking { app.repo.store.medicines() }.associateBy { it.name }
        assertEquals(2, meds.size)
        assertEquals(listOf(0, 480, 960), meds["سفالکسین"]!!.times.map { it.minute })
        assertEquals(Repeat.DAILY, meds["سفالکسین"]!!.repeat)
        assertEquals(Repeat.NONE, meds["متفورمین"]!!.repeat)
    }
}
