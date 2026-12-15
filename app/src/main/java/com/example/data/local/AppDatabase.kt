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
 * Local offline Room database storing all Loan & Installment records on the user's device.
 *
 * Version 2 adds the `installments` table linked to `loans` and migrates any existing
 * version 1 loans by automatically generating their monthly installment rows.
 */
@Database(
    entities = [LoanEntity::class, InstallmentEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun loanDao(): LoanDao

    companion object {
        private const val DATABASE_NAME = "emi_ledger.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Safely migrates version 1 databases to version 2:
         * 1. Adds `isCustomSchedule` column to `loans`.
         * 2. Creates the `installments` table with cascading foreign key.
         * 3. Auto-generates monthly installment rows for every pre-existing loan
         *    so existing users keep all data and monthly status seamlessly.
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

                        // Align the generated schedule so the current calendar month matches
                        // the existing loan's Paid/Pending status accurately.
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
