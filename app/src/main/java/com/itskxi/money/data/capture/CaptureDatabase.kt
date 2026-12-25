package com.itskxi.money.data.capture

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.itskxi.money.data.db.Converters
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

/** The words of one notification about a payment, exactly as the app posted them. */
@Entity(tableName = "captures", indices = [Index("postedAt")])
data class CaptureEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val title: String,
    /** The longest version of the message the notification carried. */
    val text: String,
    val postedAt: LocalDateTime,
    /** Ledger entry that stands for this payment; null when there is none. Added in version 2. */
    val entryId: String? = null,
)

@Dao
interface CaptureDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(capture: CaptureEntity): Long

    @Query("SELECT * FROM captures ORDER BY postedAt DESC, id")
    fun observeAll(): Flow<List<CaptureEntity>>

    /** An equal message since [since]: apps post the same notification again when they update it. */
    @Query(
        "SELECT EXISTS (SELECT 1 FROM captures WHERE packageName = :packageName AND title = :title " +
            "AND text = :text AND postedAt >= :since)",
    )
    suspend fun existsSince(packageName: String, title: String, text: String, since: LocalDateTime): Boolean

    /** Those without a ledger entry, oldest first. */
    @Query("SELECT * FROM captures WHERE entryId IS NULL ORDER BY postedAt, id")
    suspend fun waiting(): List<CaptureEntity>

    @Query("UPDATE captures SET entryId = :entryId WHERE id = :id")
    suspend fun setEntry(id: String, entryId: String)

    @Query("SELECT entryId FROM captures WHERE entryId IS NOT NULL")
    suspend fun entryIds(): List<String>

    @Query("DELETE FROM captures WHERE postedAt < :before")
    suspend fun deleteBefore(before: LocalDateTime): Int

    @Query("DELETE FROM captures WHERE id = :id")
    suspend fun delete(id: String)
}

/**
 * Captured notifications, in a file of their own: they are kept for 30 days only, never go into a
 * backup, and nothing that happens here can touch the ledger.
 */
@Database(entities = [CaptureEntity::class], version = 2, exportSchema = true, autoMigrations = [AutoMigration(from = 1, to = 2)])
@TypeConverters(Converters::class)
abstract class CaptureDatabase : RoomDatabase() {
    abstract fun captureDao(): CaptureDao

    companion object {
        /** Also named in res/xml/backup_rules.xml and data_extraction_rules.xml, which leave it out. */
        const val FILE_NAME = "captures.db"

        fun create(context: Context): CaptureDatabase =
            Room.databaseBuilder(context.applicationContext, CaptureDatabase::class.java, FILE_NAME).build()
    }
}
