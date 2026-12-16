package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProductEntity::class,
        DebtEntity::class,
        DebtPaymentEntity::class,
        SaleEntity::class,
        InvoiceEntity::class,
        InvoiceItemEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class StoreDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun debtDao(): DebtDao
    abstract fun debtPaymentDao(): DebtPaymentDao
    abstract fun saleDao(): SaleDao
    abstract fun invoiceDao(): InvoiceDao

    companion object {
        @Volatile
        private var INSTANCE: StoreDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `invoices` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `subtotal` REAL NOT NULL,
                        `discount` REAL NOT NULL,
                        `totalAmount` REAL NOT NULL,
                        `totalProfit` REAL NOT NULL,
                        `itemCount` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `invoice_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `invoiceId` INTEGER NOT NULL,
                        `productId` INTEGER NOT NULL,
                        `productName` TEXT NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `unitWholesalePrice` REAL NOT NULL,
                        `unitRetailPrice` REAL NOT NULL,
                        `lineTotal` REAL NOT NULL,
                        `lineProfit` REAL NOT NULL,
                        FOREIGN KEY(`invoiceId`) REFERENCES `invoices`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_invoice_items_invoiceId` ON `invoice_items` (`invoiceId`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `paidAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `lastPaymentMethod` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `lastPaidAt` INTEGER")
                db.execSQL("UPDATE `debts` SET `paidAmount` = `amount` WHERE `isPaid` = 1")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `debt_payments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `debtId` INTEGER NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `amountPaid` REAL NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `referenceNumber` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `paidAt` INTEGER NOT NULL,
                        FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_debt_payments_debtId` ON `debt_payments` (`debtId`)"
                )
            }
        }

        fun getInstance(context: Context): StoreDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StoreDatabase::class.java,
                    "almasnaa_store.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
