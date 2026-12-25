package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [TransactionEntity::class, CategoryEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao

    companion object {
        const val DATABASE_NAME = "my_money.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Migrates legacy My Money v1 schema (amount in rupees REAL, title, category, note, timestamp, type)
         * to v2 schema preserving every row without inventing missing transaction IDs, RRNs, or UPI IDs.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `categories` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `iconKey` TEXT NOT NULL,
                        `colorHex` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                seedCategories(db)

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `recipientName` TEXT NOT NULL,
                        `recipientUpiId` TEXT,
                        `recipientPhone` TEXT,
                        `merchantName` TEXT,
                        `transactionId` TEXT NOT NULL,
                        `upiReferenceNumber` TEXT,
                        `paymentMethod` TEXT NOT NULL,
                        `categoryId` TEXT NOT NULL,
                        `note` TEXT,
                        `transactionDateTime` INTEGER NOT NULL,
                        `transactionType` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO `transactions_new` (
                        `id`, `amountPaise`, `recipientName`, `recipientUpiId`, `recipientPhone`,
                        `merchantName`, `transactionId`, `upiReferenceNumber`, `paymentMethod`,
                        `categoryId`, `note`, `transactionDateTime`, `transactionType`, `status`,
                        `source`, `fingerprint`, `createdAt`, `updatedAt`
                    )
                    SELECT
                        `id`,
                        CAST(ROUND(`amount` * 100.0) AS INTEGER),
                        CASE WHEN `title` IS NULL OR TRIM(`title`) = '' THEN '${TransactionDefaults.UNKNOWN_RECIPIENT}' ELSE TRIM(`title`) END,
                        NULL,
                        NULL,
                        NULL,
                        '${TransactionDefaults.NOT_AVAILABLE}',
                        NULL,
                        '${TransactionDefaults.DEFAULT_PAYMENT_METHOD}',
                        CASE WHEN `category` IS NULL OR TRIM(`category`) = '' THEN '${TransactionDefaults.DEFAULT_CATEGORY_ID}' ELSE LOWER(TRIM(`category`)) END,
                        NULLIF(TRIM(`note`), ''),
                        `timestamp`,
                        CASE
                            WHEN UPPER(TRIM(`type`)) IN ('DEBIT', 'EXPENSE', 'SENT', 'PAID') THEN 'DEBIT'
                            WHEN UPPER(TRIM(`type`)) IN ('CREDIT', 'INCOME', 'RECEIVED') THEN 'CREDIT'
                            ELSE 'UNKNOWN'
                        END,
                        CASE
                            WHEN UPPER(TRIM(`type`)) IN ('DEBIT', 'EXPENSE', 'SENT', 'PAID', 'CREDIT', 'INCOME', 'RECEIVED') THEN 'COMPLETED'
                            ELSE 'NEEDS_REVIEW'
                        END,
                        'IMPORTED',
                        'legacy_' || `id` || '_' || `timestamp` || '_' || CAST(ROUND(`amount` * 100.0) AS INTEGER),
                        `timestamp`,
                        `timestamp`
                    FROM `transactions`
                    """.trimIndent()
                )

                db.execSQL("DROP TABLE `transactions`")
                db.execSQL("ALTER TABLE `transactions_new` RENAME TO `transactions`")

                createTransactionIndices(db)
            }
        }

        private fun createTransactionIndices(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_transactionDateTime` ON `transactions` (`transactionDateTime`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_fingerprint` ON `transactions` (`fingerprint`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_status` ON `transactions` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_transactionId` ON `transactions` (`transactionId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_upiReferenceNumber` ON `transactions` (`upiReferenceNumber`)")
        }

        fun seedCategories(db: SupportSQLiteDatabase) {
            DefaultCategories.list.forEach { cat ->
                db.execSQL(
                    "INSERT OR IGNORE INTO `categories` (`id`, `name`, `iconKey`, `colorHex`) VALUES (?, ?, ?, ?)",
                    arrayOf<Any>(cat.id, cat.name, cat.iconKey, cat.colorHex)
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            seedCategories(db)
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
