package ir.daroyar.app.data

import androidx.room.withTransaction
import ir.daroyar.app.logic.Schedule
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class Repository(val db: Db, val photos: Photos, private val clock: () -> Clock = { Clock.systemDefaultZone() }) {
    val store = db.store()

    fun nowMillis(): Long = clock().millis()
    private fun now(): LocalDateTime = LocalDateTime.now(clock())

    suspend fun save(m: Medicine): Long = db.withTransaction {
        val id = if (m.id == 0L) store.insert(m) else { store.update(m); m.id }
        replan(m.copy(id = id))
        id
    }

    /** Applies [change] to the current row, so a form left open cannot undo newer data such as the stock. */
    suspend fun edit(id: Long, change: (Medicine) -> Medicine) = db.withTransaction {
        store.medicine(id)?.let { save(change(it)) }
    }

    suspend fun setPaused(id: Long, paused: Boolean) = db.withTransaction {
        if (paused) closeOverdue(id)
        edit(id) { it.copy(paused = paused) }
    }

    /** Stops reminding but keeps the medicine and its history. */
    suspend fun removeReminder(id: Long) = db.withTransaction {
        closeOverdue(id)
        edit(id) { it.copy(repeat = Repeat.NONE, paused = false) }
    }

    private suspend fun closeOverdue(id: Long) = store.pending().filter { it.medId == id && it.dueMillis() <= nowMillis() }
        .forEach { store.update(it.copy(status = DoseStatus.MISSED, nextRing = null)) }

    suspend fun delete(id: Long) = store.deleteMedicine(id)

    /** Throws away the not-yet-due plan and builds it again from now on. History stays as it is. */
    private suspend fun replan(m: Medicine) {
        val now = now()
        val today = now.toLocalDate().toEpochDay()
        val minute = now.hour * 60 + now.minute
        store.deletePendingAfter(m.id, today, minute)
        store.insertDoses(Schedule.planRestOfToday(m, today, minute, store.countOn(m.id, today)))
        store.update(m.copy(generatedThrough = today))
        extendPlan()
    }

    /** Creates the coming days' doses, including days that passed while the phone was off. */
    private suspend fun extendPlan() {
        val today = now().toLocalDate().toEpochDay()
        val through = today + DAYS_AHEAD
        store.medicines().filter { !it.paused && it.generatedThrough < through }.forEach { m ->
            val from = maxOf(m.generatedThrough + 1, m.startDay, today - 60)
            for (day in from..through) store.insertDoses(Schedule.planDay(m, day))
            store.update(m.copy(generatedThrough = through))
        }
    }

    /** Brings the dose table up to date and returns every dose that is still open. */
    suspend fun sync(): List<Dose> = db.withTransaction {
        extendPlan()
        Schedule.expired(store.pending(), nowMillis()).forEach {
            store.update(it.copy(status = DoseStatus.MISSED, nextRing = null))
        }
        store.pending()
    }

    /** Records an answer and keeps the stock in step. Returns the medicine if it just ran low. */
    suspend fun setStatus(doseId: Long, status: DoseStatus, onlyIfPending: Boolean = false): Medicine? = db.withTransaction {
        val d = store.dose(doseId) ?: return@withTransaction null
        if (d.status == status || (onlyIfPending && d.status != DoseStatus.PENDING)) return@withTransaction null
        val now = nowMillis()
        // Undoing an overdue dose must not ring in the user's hand; ask again a little later.
        val ring = if (status == DoseStatus.PENDING && d.dueMillis() <= now) now + UNDO_DELAY else null
        store.update(d.copy(status = status, nextRing = ring, rings = 0, actedAt = if (status == DoseStatus.PENDING) null else now))
        when {
            status == DoseStatus.TAKEN -> useStock(d.medId, d.amount)
            d.status == DoseStatus.TAKEN -> { useStock(d.medId, -d.amount); null }
            else -> null
        }
    }

    suspend fun logAsNeeded(m: Medicine): Medicine? = db.withTransaction {
        val now = now()
        val row = Dose(
            medId = m.id, day = now.toLocalDate().toEpochDay(), minute = now.hour * 60 + now.minute,
            amount = m.asNeededAmount, status = DoseStatus.TAKEN, actedAt = nowMillis(), asNeeded = true,
        )
        // A second tap in the same minute is ignored by the unique index.
        if (store.insertDoses(listOf(row)).single() == -1L) null else useStock(m.id, row.amount)
    }

    private suspend fun useStock(medId: Long, amount: Double): Medicine? {
        val m = store.medicine(medId) ?: return null
        val old = m.stock ?: return null
        val new = m.copy(stock = (old - amount).coerceAtLeast(0.0))
        store.update(new)
        return new.takeIf { amount > 0 && new.stock!! <= m.lowStock && (old > m.lowStock || new.stock == 0.0) }
    }

    suspend fun addStock(id: Long, amount: Double) = db.withTransaction {
        store.medicine(id)?.let { store.update(it.copy(stock = (it.stock ?: 0.0) + amount)) }
    }

    suspend fun snooze(ids: Collection<Long>, minutes: Int) = db.withTransaction {
        val at = nowMillis() + minutes * 60_000L
        ids.mapNotNull { store.dose(it) }.filter { it.status == DoseStatus.PENDING }
            .forEach { store.update(it.copy(nextRing = at, rings = 0)) }
    }

    /** Marks the doses as rung now and plans the follow-up ring. */
    suspend fun markRung(doses: List<Dose>, repeatMinutes: Int, repeatCount: Int) = db.withTransaction {
        val now = nowMillis()
        doses.forEach {
            val rings = it.rings + 1
            store.update(it.copy(rings = rings, nextRing = if (rings <= repeatCount) now + repeatMinutes * 60_000L else null))
        }
    }

    // ---- backup ----

    suspend fun export(out: OutputStream) {
        val (meds, doses) = db.withTransaction { store.medicines() to store.allDoses() }
        val json = JSONObject().put("version", 1)
            .put("medicines", JSONArray(meds.map { it.toJson() }))
            .put("doses", JSONArray(doses.map { it.toJson() }))
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("data.json"))
            zip.write(json.toString().toByteArray())
            zip.closeEntry()
            meds.mapNotNull { it.photo }.distinct().map { photos.file(it) }.filter { it.exists() }.forEach { f ->
                zip.putNextEntry(ZipEntry("photos/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Replaces everything with the backup. The file is read completely before any data is touched. */
    suspend fun import(input: InputStream) {
        var data: JSONObject? = null
        ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.forEach { e ->
                val name = File(e.name).name
                if (e.name == "data.json") data = JSONObject(zip.readBytes().decodeToString())
                else if (e.name.startsWith("photos/") && name.endsWith(".jpg")) photos.file(name).outputStream().use { zip.copyTo(it) }
            }
        }
        val json = requireNotNull(data) { "data.json missing" }
        require(json.getInt("version") == 1)
        val meds = json.getJSONArray("medicines").let { a -> List(a.length()) { medicineFromJson(a.getJSONObject(it)) } }
        val doses = json.getJSONArray("doses").let { a -> List(a.length()) { doseFromJson(a.getJSONObject(it)) } }
        db.withTransaction {
            store.deleteAllMedicines()
            meds.forEach { store.insert(it) }
            store.insertDoses(doses)
            // Plan from now on: the days between backup and restore are unknown, not missed.
            meds.forEach { replan(it) }
        }
    }

    suspend fun cleanUpPhotos() = photos.cleanUp(store.medicines().mapNotNull { it.photo }.toSet())

    fun today(): Long = LocalDate.now(clock()).toEpochDay()

    private companion object {
        const val DAYS_AHEAD = 2L
        const val UNDO_DELAY = 10 * 60_000L
    }
}
