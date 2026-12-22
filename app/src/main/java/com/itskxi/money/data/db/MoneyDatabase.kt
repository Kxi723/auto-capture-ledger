package com.itskxi.money.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The app's single on-device database. Bump [version] and add a migration (plus the exported schema
 * in app/schemas) for every schema change; never drop the owner's data.
 */
@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        PersonEntity::class,
        TransactionEntity::class,
        RecurringRuleEntity::class,
    ],
    version = MoneyDatabase.VERSION,
    exportSchema = true,
    // 2 only adds the recurring_rules table; nothing existing is touched (see MigrationTest).
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class MoneyDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun personDao(): PersonDao
    abstract fun transactionDao(): TransactionDao
    abstract fun backupDao(): BackupDao
    abstract fun importDao(): ImportDao
    abstract fun recurringDao(): RecurringDao

    companion object {
        const val VERSION = 2
        const val FILE_NAME = "money.db"
    }
}
