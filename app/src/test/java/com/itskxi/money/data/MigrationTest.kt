package com.itskxi.money.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.capture.CaptureDatabase
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountShape
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Opens databases made exactly as older versions made them, with rows in the tables. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @Test
    fun version1KeepsEveryRow() = keepsEveryRow(1)

    /** The version on the owner's phone before budgets. */
    @Test
    fun version2KeepsEveryRow() = keepsEveryRow(2)

    /** The version on the owner's phone before accounts had a shape. */
    @Test
    fun version3KeepsEveryRow() = keepsEveryRow(3)

    @Test
    fun capturesVersion1KeepsEveryRow() = capturesKeepEveryRow(1)

    /** The version on the owner's phone before entries had evidence. */
    @Test
    fun capturesVersion2KeepsEveryRow() = capturesKeepEveryRow(2)

    /** The version on the owner's phone before the owner could make rules. */
    @Test
    fun capturesVersion3KeepsEveryRow() = capturesKeepEveryRow(3)

    private fun capturesKeepEveryRow(version: Int) = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "captures-migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).also { it.parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            createOld(old, CaptureDatabase::class.java, version)
            old.execSQL("INSERT INTO captures (id,packageName,title,text,postedAt) VALUES ('c','app','Card','RM 1.00','2026-12-01T10:00:00')")
        }
        val db = Room.databaseBuilder(context, CaptureDatabase::class.java, name).allowMainThreadQueries().build()
        try {
            val row = db.captureDao().observeAll().first().single()
            assertEquals("RM 1.00" to null, row.text to row.entryId)
            assertEquals(0, db.evidenceDao().all().size)
            assertEquals(0, db.unreadDao().all().size)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    private fun keepsEveryRow(version: Int) = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).also { it.parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            createOld(old, MoneyDatabase::class.java, version)
            val times = "'2024-05-01T10:00:00','2024-05-01T10:00:00'"
            old.execSQL("INSERT INTO accounts (id,name,type,currency,skinKey,sortOrder,archived,includeInTotal,createdAt,updatedAt) VALUES ('a','Bank','BANK','MYR','bank',0,0,1,$times)")
            old.execSQL("INSERT INTO categories (id,kind,code,name,iconKey,sortOrder,archived,createdAt,updatedAt) VALUES ('expense.food','EXPENSE','expense.food','Food','food',0,0,$times)")
            old.execSQL("INSERT INTO persons (id,name,createdAt,updatedAt) VALUES ('p','Alex',$times)")
            repeat(500) { i ->
                old.execSQL(
                    "INSERT INTO transactions (id,type,status,occurredAt,accountId,categoryId,amountSen,feeSen,note,source,importBatchId,createdAt,updatedAt) " +
                        "VALUES ('t$i','EXPENSE','CONFIRMED','2024-05-01T10:00:00','a','expense.food',${100 + i},0,'Lunch $i','IMPORT','b1',$times)",
                )
            }
            old.execSQL(
                "INSERT INTO transactions (id,type,status,occurredAt,accountId,personId,amountSen,feeSen,source,createdAt,updatedAt) " +
                    "VALUES ('iou','LEND','CONFIRMED','2024-05-02T10:00:00','a','p',900,0,'MANUAL',$times)",
            )
        }

        // Room checks the whole schema when it opens the file, and would throw on any difference.
        val db = Room.databaseBuilder(context, MoneyDatabase::class.java, name).allowMainThreadQueries().build()
        try {
            val rows = db.backupDao().transactions()
            assertEquals(501, rows.size)
            assertEquals((0 until 500).sumOf { 100L + it } + 900, rows.sumOf { it.amountSen })
            assertEquals("Lunch 7", rows.single { it.id == "t7" }.note)
            assertEquals("p", rows.single { it.id == "iou" }.personId)
            assertEquals(listOf("Bank"), db.backupDao().accounts().map { it.name })
            assertEquals(AccountShape.CARD, db.backupDao().accounts().single().shape)
            assertEquals(listOf("Alex"), db.backupDao().persons().map { it.name })
            assertEquals(1, db.backupDao().categories().size)
            assertTrue(db.recurringDao().observeActive().first().isEmpty())
            assertTrue(db.budgetDao().observeActive().first().isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    /** Runs the exported schema of [version]. */
    private fun createOld(db: SQLiteDatabase, type: Class<*>, version: Int) {
        val file = File("schemas/${type.name}/$version.json")
        val schema = JSONObject(file.readText()).getJSONObject("database")
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.version = version
    }
}
