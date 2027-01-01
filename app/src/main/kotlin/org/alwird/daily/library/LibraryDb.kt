package org.alwird.daily.library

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
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Where the reader stands in a book. It outlives the book's file, so deleting a download loses nothing. */
@Entity(tableName = "book")
data class BookState(
    @PrimaryKey val id: String, val title: String, val author: String, val section: String,
    val para: Int = 0, val percent: Float = 0f, val readAt: Long = 0,
    val heard: Int = 0, val heardPercent: Float = 0f, val heardAt: Long = 0, val favorite: Boolean = false,
)

object MarkKind { const val BOOKMARK = 0; const val HIGHLIGHT = 1; const val NOTE = 2 }

@Entity(tableName = "mark")
data class Mark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val book: String, val para: Int, val kind: Int,
    val start: Int = 0, val end: Int = 0, val quote: String = "", val note: String = "", val color: Int = 0, val at: Long = System.currentTimeMillis(),
)

@Entity(tableName = "reading", primaryKeys = ["day", "book"])
data class Reading(val day: String, val book: String, val seconds: Int, val heard: Int)

@Entity(tableName = "own")
data class OwnBook(@PrimaryKey val id: String, val title: String, val kind: String, val addedAt: Long = System.currentTimeMillis())

@Entity(tableName = "tafsir_favorite", primaryKeys = ["slug", "surah", "ayah"])
data class TafsirFavorite(val slug: String, val surah: Int, val ayah: Int, val at: Long = System.currentTimeMillis())

data class DayReading(val day: String, val seconds: Int, val heard: Int, val books: Int)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM book WHERE readAt > 0 ORDER BY readAt DESC LIMIT 60") fun recent(): Flow<List<BookState>>
    @Query("SELECT * FROM book WHERE heardAt > 0 ORDER BY heardAt DESC LIMIT 20") fun heard(): Flow<List<BookState>>
    @Query("SELECT * FROM book WHERE favorite ORDER BY title") fun favorites(): Flow<List<BookState>>
    @Query("SELECT * FROM book WHERE id = :id") fun watch(id: String): Flow<BookState?>
    @Query("SELECT * FROM book WHERE id = :id") suspend fun book(id: String): BookState?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun add(b: BookState)
    @Query("UPDATE book SET para = :para, percent = :percent, readAt = :at WHERE id = :id") suspend fun read(id: String, para: Int, percent: Float, at: Long)
    @Query("UPDATE book SET heard = :para, heardPercent = :percent, heardAt = :at WHERE id = :id") suspend fun heard(id: String, para: Int, percent: Float, at: Long)
    @Query("UPDATE book SET favorite = :on WHERE id = :id") suspend fun favorite(id: String, on: Boolean)
    @Query("DELETE FROM book WHERE id = :id") suspend fun forget(id: String)

    @Query("SELECT * FROM mark WHERE book = :book ORDER BY para, start") fun marks(book: String): Flow<List<Mark>>
    @Upsert suspend fun save(m: Mark)
    @Delete suspend fun delete(m: Mark)
    @Query("DELETE FROM mark WHERE book = :book") suspend fun clearMarks(book: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun add(r: Reading)
    @Query("UPDATE reading SET seconds = seconds + :seconds, heard = heard + :heard WHERE day = :day AND book = :book") suspend fun spend(day: String, book: String, seconds: Int, heard: Int)
    @Query("SELECT day, SUM(seconds) AS seconds, SUM(heard) AS heard, COUNT(*) AS books FROM reading GROUP BY day ORDER BY day DESC LIMIT 400") fun days(): Flow<List<DayReading>>

    @Query("SELECT * FROM own ORDER BY addedAt DESC") fun own(): Flow<List<OwnBook>>
    @Query("SELECT * FROM own WHERE id = :id") suspend fun own(id: String): OwnBook?
    @Upsert suspend fun save(b: OwnBook)
    @Query("DELETE FROM own WHERE id = :id") suspend fun removeOwn(id: String)

    @Query("SELECT * FROM tafsir_favorite ORDER BY at DESC") fun tafsirFavorites(): Flow<List<TafsirFavorite>>
    @Upsert suspend fun save(f: TafsirFavorite)
    @Delete suspend fun delete(f: TafsirFavorite)
}

/** Kept apart from the database of the wird, so that the library can never disturb the user's counts. */
@Database(entities = [BookState::class, Mark::class, Reading::class, OwnBook::class, TafsirFavorite::class], version = 1, exportSchema = false)
abstract class LibraryDb : RoomDatabase() {
    abstract fun dao(): LibraryDao
    companion object { fun open(context: Context) = Room.databaseBuilder(context, LibraryDb::class.java, "library.db").build() }
}
