package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Database(
    entities = [
        ProductEntity::class,
        DebtEntity::class,
        DebtPaymentEntity::class,
        SaleEntity::class,
        InvoiceEntity::class,
        InvoiceItemEntity::class,
        SupplierEntity::class,
        SupplierDebtEntity::class,
        SupplierPaymentEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class StoreDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun debtDao(): DebtDao
    abstract fun debtPaymentDao(): DebtPaymentDao
    abstract fun saleDao(): SaleDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun supplierDao(): SupplierDao
    abstract fun supplierDebtDao(): SupplierDebtDao
    abstract fun supplierPaymentDao(): SupplierPaymentDao

    suspend fun clearAllData() {
        withContext(Dispatchers.IO) {
            clearAllTables()
        }
    }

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

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sales` ADD COLUMN `cashierName` TEXT NOT NULL DEFAULT 'كاشير 1'")
                db.execSQL("ALTER TABLE `invoices` ADD COLUMN `cashierName` TEXT NOT NULL DEFAULT 'كاشير 1'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `suppliers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `supplier_debts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `supplierId` INTEGER NOT NULL,
                        `supplierName` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `totalAmount` REAL NOT NULL,
                        `paidAmount` REAL NOT NULL,
                        `dueDateMillis` INTEGER NOT NULL,
                        `isSettled` INTEGER NOT NULL,
                        `lastPaymentMethod` TEXT NOT NULL,
                        `lastPaidAt` INTEGER,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`supplierId`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_supplier_debts_supplierId` ON `supplier_debts` (`supplierId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `supplier_payments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `supplierId` INTEGER NOT NULL,
                        `supplierDebtId` INTEGER NOT NULL,
                        `supplierName` TEXT NOT NULL,
                        `amountPaid` REAL NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `referenceNumber` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `paidAt` INTEGER NOT NULL,
                        FOREIGN KEY(`supplierDebtId`) REFERENCES `supplier_debts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_supplier_payments_supplierDebtId` ON `supplier_payments` (`supplierDebtId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_supplier_payments_supplierId` ON `supplier_payments` (`supplierId`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `products` ADD COLUMN `addedBy` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `addedByName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `invoices` ADD COLUMN `cashierUid` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `products` ADD COLUMN `unit` TEXT NOT NULL DEFAULT 'حبة'")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `description` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `isAvailableForSale` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `createdAt` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `products` ADD COLUMN `imageUrl` TEXT")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `products` ADD COLUMN `wholesaleSalePrice` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `sales` ADD COLUMN `priceType` TEXT NOT NULL DEFAULT 'retail'")
                db.execSQL("ALTER TABLE `invoice_items` ADD COLUMN `priceType` TEXT NOT NULL DEFAULT 'retail'")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `products` ADD COLUMN `imageBase64` TEXT")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `customerPhone` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `soldByCashierUid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `soldByCashierName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `itemsSummary` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `initialCashPaid` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `originalTotal` REAL NOT NULL DEFAULT 0.0")

                db.execSQL("ALTER TABLE `debt_payments` ADD COLUMN `receivedByUid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `debt_payments` ADD COLUMN `receivedByName` TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE `sales` ADD COLUMN `cashierUid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `sales` ADD COLUMN `paymentMethod` TEXT NOT NULL DEFAULT 'CASH'")
                db.execSQL("ALTER TABLE `sales` ADD COLUMN `cashAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `sales` ADD COLUMN `debtAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `sales` ADD COLUMN `customerName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `sales` ADD COLUMN `customerPhone` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `sales` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'completed'")

                db.execSQL("ALTER TABLE `invoices` ADD COLUMN `customerPhone` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `invoices` ADD COLUMN `cashPaidAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `invoices` ADD COLUMN `debtAmount` REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `products` ADD COLUMN `purchasePackSize` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `purchasePackPrice` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `purchaseUnitLabel` TEXT NOT NULL DEFAULT 'حبة'")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `products` ADD COLUMN `categoryId` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): StoreDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StoreDatabase::class.java,
                    "almasnaa_store.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
