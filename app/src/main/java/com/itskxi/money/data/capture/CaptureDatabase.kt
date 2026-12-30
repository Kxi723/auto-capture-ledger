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

/**
 * What an entry read by the AI was made from, until the owner confirms the entry. Added in version 3.
 *
 * @property fileName photo or recording in the folder of [EvidenceStore]; several entries can share one.
 * @property heard what was said, word for word.
 * @property why the AI's reason for the category.
 * @property dateMissing the date could not be read, so the entry has a stand-in until the owner sets it.
 */
@Entity(tableName = "evidence")
data class EvidenceEntity(
    @PrimaryKey val entryId: String,
    val fileName: String?,
    val heard: String?,
    val why: String?,
    val dateMissing: Boolean,
    val timeMissing: Boolean,
)

/** A notification of an app the owner chose that fits no rule. Kept a week, to make a rule from. Added in version 4. */
@Entity(tableName = "unread", indices = [Index("postedAt")])
data class UnreadEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postedAt: LocalDateTime,
)

@Dao
interface UnreadDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(unread: UnreadEntity)

    @Query("SELECT * FROM unread ORDER BY postedAt DESC, id")
    fun observeAll(): Flow<List<UnreadEntity>>

    @Query("SELECT * FROM unread ORDER BY postedAt, id")
    suspend fun all(): List<UnreadEntity>

    @Query("DELETE FROM unread WHERE packageName = :packageName AND title = :title AND text = :text AND postedAt >= :since")
    suspend fun deleteSame(packageName: String, title: String, text: String, since: LocalDateTime)

    @Query("DELETE FROM unread WHERE packageName = :packageName")
    suspend fun deleteOf(packageName: String)

    /** Keeps the newest [count]. */
    @Query("DELETE FROM unread WHERE id NOT IN (SELECT id FROM unread ORDER BY postedAt DESC LIMIT :count)")
    suspend fun keepNewest(count: Int)

    @Query("DELETE FROM unread")
    suspend fun clear()

    @Query("DELETE FROM unread WHERE postedAt < :before")
    suspend fun deleteBefore(before: LocalDateTime)

    @Query("DELETE FROM unread WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface EvidenceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(evidence: EvidenceEntity)

    @Query("SELECT * FROM evidence")
    fun observeAll(): Flow<List<EvidenceEntity>>

    @Query("SELECT * FROM evidence")
    suspend fun all(): List<EvidenceEntity>

    @Query("SELECT * FROM evidence WHERE entryId = :entryId")
    suspend fun byEntry(entryId: String): EvidenceEntity?

    @Query("UPDATE evidence SET dateMissing = 0, timeMissing = 0 WHERE entryId = :entryId")
    suspend fun timeIsSet(entryId: String)

    @Query("DELETE FROM evidence WHERE entryId = :entryId")
    suspend fun delete(entryId: String)
}

@Dao
interface CaptureDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(capture: CaptureEntity): Long

    @Query("SELECT * FROM captures ORDER BY postedAt DESC, id")
    fun observeAll(): Flow<List<CaptureEntity>>

    /** Those that an entry stands for, oldest first. */
    @Query("SELECT * FROM captures WHERE entryId IS NOT NULL ORDER BY postedAt, id")
    suspend fun recorded(): List<CaptureEntity>

    @Query("SELECT EXISTS (SELECT 1 FROM captures WHERE postedAt < :before)")
    suspend fun hasBefore(before: LocalDateTime): Boolean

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
    suspend fun setEntry(id: String, entryId: String?)

    /** When this app last told of a payment. */
    @Query("SELECT MAX(postedAt) FROM captures WHERE packageName = :packageName")
    suspend fun lastOf(packageName: String): LocalDateTime?

    @Query("SELECT * FROM captures WHERE id = :id")
    suspend fun byId(id: String): CaptureEntity?

    /** Every notification that tells of this entry, oldest first; two apps can tell of one payment. */
    @Query("SELECT * FROM captures WHERE entryId = :entryId ORDER BY postedAt, id")
    suspend fun ofEntry(entryId: String): List<CaptureEntity>

    /** Entries that stand for a notification of this app. */
    @Query("SELECT entryId FROM captures WHERE entryId IS NOT NULL AND packageName = :packageName")
    suspend fun entryIdsOf(packageName: String): List<String>

    /** Entries that stand for a notification of another app. */
    @Query("SELECT entryId FROM captures WHERE entryId IS NOT NULL AND packageName != :packageName")
    suspend fun entryIdsOfOthers(packageName: String): List<String>

    @Query("DELETE FROM captures WHERE postedAt < :before")
    suspend fun deleteBefore(before: LocalDateTime): Int

    @Query("DELETE FROM captures WHERE id = :id")
    suspend fun delete(id: String)
}

/**
 * Captured notifications and what AI entries were made from, in a file of their own: they are kept for a while only,
 * never go into a backup, and nothing that happens here can touch the ledger.
 */
@Database(
    entities = [CaptureEntity::class, EvidenceEntity::class, UnreadEntity::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
@TypeConverters(Converters::class)
abstract class CaptureDatabase : RoomDatabase() {
    abstract fun captureDao(): CaptureDao
    abstract fun evidenceDao(): EvidenceDao
    abstract fun unreadDao(): UnreadDao

    companion object {
        /** Also named in res/xml/backup_rules.xml and data_extraction_rules.xml, which leave it out. */
        const val FILE_NAME = "captures.db"

        fun create(context: Context): CaptureDatabase =
            Room.databaseBuilder(context.applicationContext, CaptureDatabase::class.java, FILE_NAME).build()
    }
}
