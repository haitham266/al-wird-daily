package org.alwird.daily.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity
data class Dhikr(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val goal: Int = 100,
    val color: Int = 0,
    val icon: Int = 0,
    val favorite: Boolean = false,
    val position: Int = 0,
)

@Entity
data class Wird(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val autoAdvance: Boolean = true,
    val position: Int = 0,
)

@Entity
data class WirdItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val wirdId: Long,
    val dhikrId: Long,
    val target: Int,
    val position: Int,
)

/** How often a dhikr was said on a local calendar day. wirdId 0 means a free session. Never deleted by day changes. */
@Entity(primaryKeys = ["day", "wirdId", "dhikrId"])
data class DayCount(val day: String, val wirdId: Long, val dhikrId: Long, val count: Int, val label: String)

@Entity
data class SessionLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: String,
    val dhikrText: String,
    val count: Int,
    val seconds: Int,
    val startedAt: Long,
    val byVoice: Boolean,
)

/** Repetitions done today of an item in the adhkar library. */
@Entity(primaryKeys = ["day", "itemId"])
data class LibraryCount(val day: String, val itemId: String, val count: Int)

@Entity
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val label: String,
    val enabled: Boolean = true,
)

@Entity(primaryKeys = ["surah", "ayah"])
data class Bookmark(val surah: Int, val ayah: Int, val addedAt: Long)

data class DayTotal(val day: String, val total: Int)
data class LabelTotal(val label: String, val total: Int)

@Dao
interface WirdDao {
    @Query("SELECT * FROM Dhikr ORDER BY favorite DESC, position, id") fun dhikrs(): Flow<List<Dhikr>>
    @Query("SELECT * FROM Dhikr ORDER BY position, id") suspend fun dhikrsNow(): List<Dhikr>
    @Query("SELECT * FROM Dhikr WHERE id = :id") suspend fun dhikr(id: Long): Dhikr?
    @Upsert suspend fun save(d: Dhikr): Long
    @Update suspend fun updateAll(d: List<Dhikr>)
    @Delete suspend fun deleteOnly(d: Dhikr)
    @Query("DELETE FROM WirdItem WHERE dhikrId = :id") suspend fun removeFromWirds(id: Long)
    @Transaction suspend fun delete(d: Dhikr) { removeFromWirds(d.id); deleteOnly(d) }

    @Query("SELECT * FROM Wird ORDER BY position, id") fun wirds(): Flow<List<Wird>>
    @Query("SELECT * FROM Wird WHERE id = :id") suspend fun wird(id: Long): Wird?
    @Upsert suspend fun save(w: Wird): Long
    @Delete suspend fun deleteOnly(w: Wird)
    @Query("DELETE FROM WirdItem WHERE wirdId = :id") suspend fun clearItems(id: Long)
    @Transaction suspend fun delete(w: Wird) { clearItems(w.id); deleteOnly(w) }
    @Query("SELECT * FROM WirdItem ORDER BY position, id") fun wirdItems(): Flow<List<WirdItem>>
    @Query("SELECT * FROM WirdItem WHERE wirdId = :id ORDER BY position, id") suspend fun items(id: Long): List<WirdItem>
    @Insert suspend fun insertItems(items: List<WirdItem>)
    @Transaction suspend fun saveWird(w: Wird, items: List<WirdItem>): Long {
        val saved = save(w)
        val id = if (w.id == 0L) saved else w.id
        clearItems(id)
        insertItems(items.mapIndexed { i, it -> it.copy(id = 0, wirdId = id, position = i) })
        return id
    }

    @Query("SELECT * FROM DayCount WHERE day = :day") fun day(day: String): Flow<List<DayCount>>
    @Query("SELECT count FROM DayCount WHERE day = :day AND wirdId = :wird AND dhikrId = :dhikr") suspend fun count(day: String, wird: Long, dhikr: Long): Int?
    @Upsert suspend fun save(c: DayCount)
    @Query("SELECT day, SUM(count) AS total FROM DayCount GROUP BY day ORDER BY day DESC LIMIT 400") fun history(): Flow<List<DayTotal>>
    @Query("SELECT label, SUM(count) AS total FROM DayCount GROUP BY label ORDER BY total DESC LIMIT 8") fun top(): Flow<List<LabelTotal>>
    @Query("SELECT * FROM DayCount WHERE day = :day AND count > 0 ORDER BY count DESC") suspend fun dayDetail(day: String): List<DayCount>

    @Transaction suspend fun add(day: String, wird: Long, dhikr: Long, label: String, delta: Int): Int {
        val next = maxOf(0, (count(day, wird, dhikr) ?: 0) + delta)
        save(DayCount(day, wird, dhikr, next, label))
        return next
    }

    @Insert suspend fun log(s: SessionLog)
    @Query("SELECT * FROM SessionLog ORDER BY startedAt DESC LIMIT 60") fun sessions(): Flow<List<SessionLog>>

    @Query("SELECT * FROM LibraryCount WHERE day = :day") fun library(day: String): Flow<List<LibraryCount>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(c: LibraryCount)

    @Query("SELECT * FROM Reminder ORDER BY hour, minute") fun reminders(): Flow<List<Reminder>>
    @Query("SELECT * FROM Reminder ORDER BY hour, minute") suspend fun remindersNow(): List<Reminder>
    @Upsert suspend fun save(r: Reminder): Long
    @Delete suspend fun delete(r: Reminder)

    @Query("SELECT * FROM Bookmark ORDER BY addedAt DESC") fun bookmarks(): Flow<List<Bookmark>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(b: Bookmark)
    @Delete suspend fun delete(b: Bookmark)
}

@Database(
    entities = [Dhikr::class, Wird::class, WirdItem::class, DayCount::class, SessionLog::class, LibraryCount::class, Reminder::class, Bookmark::class],
    version = 1,
    // Debug and release builds would write the same schema file at the same time.
    exportSchema = false,
)
abstract class WirdDb : RoomDatabase() {
    abstract fun dao(): WirdDao

    companion object {
        /** Starter phrases. The goals are only suggestions the user can change. */
        val starters = listOf(
            "أَسْتَغْفِرُ اللَّهَ", "سُبْحَانَ اللَّهِ", "الْحَمْدُ لِلَّهِ", "اللَّهُ أَكْبَرُ", "لَا إِلَهَ إِلَّا اللَّهُ",
            "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", "سُبْحَانَ اللَّهِ الْعَظِيمِ", "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ",
            "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ", "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ", "حَسْبُنَا اللَّهُ وَنِعْمَ الْوَكِيلُ",
        )

        fun open(context: Context, name: String? = "wird.db"): WirdDb {
            val builder = if (name == null) Room.inMemoryDatabaseBuilder(context, WirdDb::class.java)
            else Room.databaseBuilder(context, WirdDb::class.java, name)
            return builder.addCallback(object : Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    starters.forEachIndexed { i, text ->
                        db.execSQL(
                            "INSERT INTO Dhikr(id, text, goal, color, icon, favorite, position) VALUES(?, ?, 100, ?, ?, 0, ?)",
                            arrayOf<Any>(i + 1, text, i % 6, i % 6, i),
                        )
                    }
                    db.execSQL("INSERT INTO Wird(id, name, autoAdvance, position) VALUES(1, 'وِردي اليومي', 1, 0)")
                    for (i in 0..3) db.execSQL("INSERT INTO WirdItem(wirdId, dhikrId, target, position) VALUES(1, ${i + 1}, 100, $i)")
                }
            }).build()
        }
    }
}
