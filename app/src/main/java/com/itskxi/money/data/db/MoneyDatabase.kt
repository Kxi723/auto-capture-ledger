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
        BudgetEntity::class,
    ],
    version = MoneyDatabase.VERSION,
    exportSchema = true,
    // 2 only adds the recurring_rules table and 3 the budgets table; nothing existing is touched (see MigrationTest).
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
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
    abstract fun budgetDao(): BudgetDao

    companion object {
        const val VERSION = 3
        const val FILE_NAME = "money.db"
    }
}
