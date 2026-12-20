package com.example.data.local

import android.content.ContentValues
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.CalendarDateHelper
import java.util.Calendar

/**
 * Local offline Room database storing Profiles, Loans, and Installments on the device.
 *
 * - Version 2: Adds `installments` table linked to `loans`.
 * - Version 3: Adds `profiles` table pre-seeded with "Profile 1" and "Profile 2",
 *   and links every loan via `profileId` (assigning pre-existing loans to Profile 1).
 */
@Database(
    entities = [ProfileEntity::class, LoanEntity::class, InstallmentEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun loanDao(): LoanDao

    companion object {
        private const val DATABASE_NAME = "emi_ledger.db"

        val DEFAULT_PROFILES = listOf(
            ProfileEntity(id = LoanEntity.DEFAULT_PROFILE_1_ID, name = "Profile 1"),
            ProfileEntity(id = LoanEntity.DEFAULT_PROFILE_2_ID, name = "Profile 2")
        )

        @Volatile
        private var INSTANCE: AppDatabase? = null

        private fun seedDefaultProfiles(db: SupportSQLiteDatabase) {
            db.execSQL(
                "INSERT OR IGNORE INTO `profiles` (`id`, `name`) VALUES (1, 'Profile 1')"
            )
            db.execSQL(
                "INSERT OR IGNORE INTO `profiles` (`id`, `name`) VALUES (2, 'Profile 2')"
            )
        }

        /**
         * Safely migrates version 1 databases to version 2.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE loans ADD COLUMN isCustomSchedule INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `installments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `loanId` INTEGER NOT NULL,
                        `installmentNumber` INTEGER NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `isPaid` INTEGER NOT NULL,
                        `paidDate` TEXT,
                        FOREIGN KEY(`loanId`) REFERENCES `loans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_installments_loanId` ON `installments` (`loanId`)"
                )

                val todayIso = CalendarDateHelper.todayIso()
                val currentYearMonth = CalendarDateHelper.currentYearMonth()
                val currentParts = currentYearMonth.split("-")
                val currentYear = currentParts.getOrNull(0)?.toIntOrNull()
                    ?: Calendar.getInstance().get(Calendar.YEAR)
                val currentMonth = currentParts.getOrNull(1)?.toIntOrNull()
                    ?: (Calendar.getInstance().get(Calendar.MONTH) + 1)

                db.query(
                    "SELECT id, emiAmount, dueDay, totalInstallments, paidInstallments, lastPaidYearMonth FROM loans"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val loanId = cursor.getLong(0)
                        val emiAmount = cursor.getDouble(1)
                        val dueDay = cursor.getInt(2).coerceIn(1, 31)
                        val total = cursor.getInt(3).coerceAtLeast(1)
                        val paid = cursor.getInt(4).coerceIn(0, total)
                        val lastPaidYm = if (cursor.isNull(5)) null else cursor.getString(5)

                        val currentMonthIndex = when {
                            paid >= total -> total - 1
                            lastPaidYm == currentYearMonth && paid > 0 -> paid - 1
                            else -> paid
                        }

                        val anchorIso = CalendarDateHelper.buildIsoDate(currentYear, currentMonth, dueDay)
                        val firstDueIso = CalendarDateHelper.addMonthsToIsoDate(
                            startIsoDate = anchorIso,
                            monthsToAdd = -currentMonthIndex,
                            preferredDay = dueDay
                        )

                        for (index in 0 until total) {
                            val dueDate = CalendarDateHelper.addMonthsToIsoDate(
                                startIsoDate = firstDueIso,
                                monthsToAdd = index,
                                preferredDay = dueDay
                            )
                            val isPaidRow = index < paid
                            val values = ContentValues().apply {
                                put("loanId", loanId)
                                put("installmentNumber", index + 1)
                                put("dueDate", dueDate)
                                put("amount", emiAmount)
                                put("isPaid", if (isPaidRow) 1 else 0)
                                if (isPaidRow) {
                                    put("paidDate", todayIso)
                                } else {
                                    putNull("paidDate")
                                }
                            }
                            db.insert("installments", 0, values)
                        }
                    }
                }
            }
        }

        /**
         * Safely migrates version 2 databases to version 3:
         * 1. Creates `profiles` table and seeds "Profile 1" (id=1) and "Profile 2" (id=2).
         * 2. Preserves all `installments` inside a temporary table so dropping `loans`
         *    cannot cascade-delete any installment rows inside Room's transaction.
         * 3. Rebuilds `loans` with `profileId` foreign key referencing `profiles(id)`,
         *    assigning every existing loan to Profile 1 (`id = 1`).
         * 4. Recreates `installments` and restores all rows intact.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `profiles` (
                        `id` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                seedDefaultProfiles(db)

                // Back up installments before rebuilding parent loans table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `installments_backup` (
                        `id` INTEGER NOT NULL,
                        `loanId` INTEGER NOT NULL,
                        `installmentNumber` INTEGER NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `isPaid` INTEGER NOT NULL,
                        `paidDate` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `installments_backup` (`id`, `loanId`, `installmentNumber`, `dueDate`, `amount`, `isPaid`, `paidDate`)
                    SELECT `id`, `loanId`, `installmentNumber`, `dueDate`, `amount`, `isPaid`, `paidDate` FROM `installments`
                    """.trimIndent()
                )

                // Rebuild loans table with profileId foreign key
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `loans_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `emiAmount` REAL NOT NULL,
                        `dueDay` INTEGER NOT NULL,
                        `totalInstallments` INTEGER NOT NULL,
                        `paidInstallments` INTEGER NOT NULL,
                        `startDate` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `lastPaidYearMonth` TEXT,
                        `previousPaidYearMonth` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isCustomSchedule` INTEGER NOT NULL,
                        `profileId` INTEGER NOT NULL,
                        FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `loans_new` (
                        `id`, `name`, `emiAmount`, `dueDay`, `totalInstallments`, `paidInstallments`,
                        `startDate`, `notes`, `lastPaidYearMonth`, `previousPaidYearMonth`,
                        `createdAt`, `updatedAt`, `isCustomSchedule`, `profileId`
                    )
                    SELECT
                        `id`, `name`, `emiAmount`, `dueDay`, `totalInstallments`, `paidInstallments`,
                        `startDate`, `notes`, `lastPaidYearMonth`, `previousPaidYearMonth`,
                        `createdAt`, `updatedAt`, `isCustomSchedule`, 1
                    FROM `loans`
                    """.trimIndent()
                )

                db.execSQL("DROP TABLE `installments`")
                db.execSQL("DROP TABLE `loans`")
                db.execSQL("ALTER TABLE `loans_new` RENAME TO `loans`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_loans_profileId` ON `loans` (`profileId`)")

                // Recreate installments table and restore every row
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `installments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `loanId` INTEGER NOT NULL,
                        `installmentNumber` INTEGER NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `isPaid` INTEGER NOT NULL,
                        `paidDate` TEXT,
                        FOREIGN KEY(`loanId`) REFERENCES `loans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `installments` (`id`, `loanId`, `installmentNumber`, `dueDate`, `amount`, `isPaid`, `paidDate`)
                    SELECT `id`, `loanId`, `installmentNumber`, `dueDate`, `amount`, `isPaid`, `paidDate` FROM `installments_backup`
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_installments_loanId` ON `installments` (`loanId`)")
                db.execSQL("DROP TABLE `installments_backup`")
            }
        }

        private val defaultProfilesCallback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                seedDefaultProfiles(db)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                seedDefaultProfiles(db)
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .addCallback(defaultProfilesCallback)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
