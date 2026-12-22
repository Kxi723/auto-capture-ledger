package com.itskxi.money.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The app's single on-device database. Bump [version] and add a migration (plus the exported schema
 * in app/schemas) for every schema change; never drop the owner's data.
 */
@Database(
    entities = [AccountEntity::class, CategoryEntity::class, PersonEntity::class, TransactionEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MoneyDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun personDao(): PersonDao
    abstract fun transactionDao(): TransactionDao
    abstract fun backupDao(): BackupDao
    abstract fun importDao(): ImportDao

    companion object {
        const val FILE_NAME = "money.db"
    }
}
