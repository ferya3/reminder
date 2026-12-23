package ir.daroyar.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import java.time.LocalDate
import java.time.ZoneId

enum class MedForm(val label: String, val unit: String) {
    TABLET("قرص", "عدد"), CAPSULE("کپسول", "عدد"), SYRUP("شربت", "میلی‌لیتر"),
    DROPS("قطره", "قطره"), INJECTION("تزریقی", "واحد"), SPRAY("اسپری", "پاف"),
    OINTMENT("پماد", "بار"), SACHET("ساشه", "بسته"), OTHER("سایر", "عدد"),
}

enum class Food(val label: String) {
    ANY("فرقی ندارد"), BEFORE("قبل از غذا"), WITH("همراه غذا"), AFTER("بعد از غذا"), EMPTY("با معده خالی"),
}

enum class Repeat(val label: String) {
    /** In the medicine list only; the user has not set a reminder for it. */
    NONE("یادآوری ندارد"),
    DAILY("هر روز"), WEEKDAYS("روزهای هفته"), INTERVAL("هر چند روز"), CYCLE("دوره‌ای"), AS_NEEDED("در صورت نیاز"),
}

enum class DoseStatus { PENDING, TAKEN, SKIPPED, MISSED }

data class DoseTime(val minute: Int, val amount: Double)

@Entity(tableName = "medicines")
data class Medicine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val strength: String = "",
    val form: MedForm = MedForm.TABLET,
    val color: Int = 0,
    val photo: String? = null,
    val food: Food = Food.ANY,
    val doctor: String = "",
    val notes: String = "",
    val repeat: Repeat = Repeat.NONE,
    /** Bit 0 is Saturday. */
    val weekdays: Int = 0,
    val intervalDays: Int = 2,
    val cycleOn: Int = 21,
    val cycleOff: Int = 7,
    val times: List<DoseTime> = listOf(DoseTime(8 * 60, 1.0)),
    val asNeededAmount: Double = 1.0,
    val startDay: Long = LocalDate.now().toEpochDay(),
    val endDay: Long? = null,
    val paused: Boolean = false,
    val stock: Double? = null,
    val lowStock: Double = 5.0,
    /** Last day whose doses are already rows in the doses table. */
    val generatedThrough: Long = 0,
) {
    val title get() = listOf(name, strength).filter { it.isNotBlank() }.joinToString(" ")
    val hasReminder get() = repeat != Repeat.NONE
}

/**
 * One planned (or as-needed) dose. Rows are created ahead of time, so later edits of the
 * schedule never rewrite what happened in the past.
 */
@Entity(
    tableName = "doses",
    foreignKeys = [ForeignKey(Medicine::class, ["id"], ["medId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("medId", "day", "minute", "asNeeded", unique = true), Index("day"), Index("status")],
)
data class Dose(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medId: Long,
    val day: Long,
    val minute: Int,
    val amount: Double,
    val status: DoseStatus = DoseStatus.PENDING,
    val actedAt: Long? = null,
    /** When to ring next; null means at the dose's own time (or never again, once reminders ran out). */
    val nextRing: Long? = null,
    /** Rings since the dose time or since the user's last snooze. Above 0 = waiting for an answer. */
    val rings: Int = 0,
    val asNeeded: Boolean = false,
) {
    fun dueMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
}

class Converters {
    @TypeConverter fun timesToText(v: List<DoseTime>): String = v.joinToString(";") { "${it.minute}:${it.amount}" }
    @TypeConverter fun textToTimes(v: String): List<DoseTime> = v.split(';').filter { it.isNotBlank() }.map {
        val (m, a) = it.split(':')
        DoseTime(m.toInt(), a.toDouble())
    }
}
