package ir.daroyar.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class LastUse(val medId: Long, val at: Long)

@Dao
interface Store {
    @Query("SELECT * FROM medicines ORDER BY paused, name") fun medicinesFlow(): Flow<List<Medicine>>
    @Query("SELECT * FROM medicines") suspend fun medicines(): List<Medicine>
    @Query("SELECT * FROM medicines WHERE id = :id") suspend fun medicine(id: Long): Medicine?
    @Insert suspend fun insert(m: Medicine): Long
    @Update suspend fun update(m: Medicine)
    @Query("DELETE FROM medicines WHERE id = :id") suspend fun deleteMedicine(id: Long)
    @Query("DELETE FROM medicines") suspend fun deleteAllMedicines()

    @Query("SELECT * FROM doses WHERE day BETWEEN :from AND :to ORDER BY day, minute, id") fun dosesFlow(from: Long, to: Long): Flow<List<Dose>>
    @Query("SELECT * FROM doses ORDER BY day, minute, id") suspend fun allDoses(): List<Dose>
    @Query("SELECT * FROM doses WHERE status = 'PENDING' ORDER BY day, minute, id") suspend fun pending(): List<Dose>
    @Query("SELECT * FROM doses WHERE status = 'PENDING' AND rings > 0 ORDER BY day, minute, id") fun waitingFlow(): Flow<List<Dose>>
    @Query("SELECT * FROM doses WHERE id = :id") suspend fun dose(id: Long): Dose?
    @Query("SELECT COUNT(*) FROM doses WHERE medId = :medId AND day = :day AND asNeeded = 0") suspend fun countOn(medId: Long, day: Long): Int
    @Query("SELECT medId, MAX(actedAt) AS at FROM doses WHERE status = 'TAKEN' AND actedAt IS NOT NULL GROUP BY medId") fun lastUseFlow(): Flow<List<LastUse>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertDoses(d: List<Dose>): List<Long>
    @Update suspend fun update(d: Dose)
    @Query("DELETE FROM doses WHERE medId = :medId AND status = 'PENDING' AND (day > :day OR (day = :day AND minute > :minute))")
    suspend fun deletePendingAfter(medId: Long, day: Long, minute: Int)
}

@Database(entities = [Medicine::class, Dose::class], version = 1)
@TypeConverters(Converters::class)
abstract class Db : RoomDatabase() {
    abstract fun store(): Store
}
