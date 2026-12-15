package com.example.data.backup

import com.example.data.local.LoanEntity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Serializes and deserializes loan records to/from JSON and CSV formats
 * for offline backup and restore using Android's Storage Access Framework (SAF).
 */
object LoanBackupManager {

    private const val BACKUP_SCHEMA_VERSION = 1

    private val CSV_HEADERS = listOf(
        "name",
        "emiAmount",
        "dueDay",
        "totalInstallments",
        "paidInstallments",
        "startDate",
        "notes",
        "lastPaidYearMonth"
    )

    fun exportToJson(loans: List<LoanEntity>): String {
        val root = JSONObject()
        root.put("app", "EMI Ledger")
        root.put("version", BACKUP_SCHEMA_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val array = JSONArray()
        for (loan in loans) {
            val item = JSONObject().apply {
                put("name", loan.name)
                put("emiAmount", loan.emiAmount)
                put("dueDay", loan.dueDay)
                put("totalInstallments", loan.totalInstallments)
                put("paidInstallments", loan.paidInstallments)
                put("startDate", loan.startDate)
                put("notes", loan.notes)
                put("lastPaidYearMonth", loan.lastPaidYearMonth ?: JSONObject.NULL)
            }
            array.put(item)
        }
        root.put("loans", array)
        return root.toString(2)
    }

    fun exportToCsv(loans: List<LoanEntity>): String {
        val sb = StringBuilder()
        sb.appendLine(CSV_HEADERS.joinToString(","))
        for (loan in loans) {
            val row = listOf(
                escapeCsv(loan.name),
                String.format(Locale.US, "%.2f", loan.emiAmount),
                loan.dueDay.toString(),
                loan.totalInstallments.toString(),
                loan.paidInstallments.toString(),
                escapeCsv(loan.startDate),
                escapeCsv(loan.notes),
                escapeCsv(loan.lastPaidYearMonth.orEmpty())
            )
            sb.appendLine(row.joinToString(","))
        }
        return sb.toString()
    }

    /**
     * Automatically detects JSON or CSV backup content and parses valid [LoanEntity] items.
     */
    fun parseBackup(rawContent: String): Result<List<LoanEntity>> {
        val trimmed = rawContent.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected file is empty."))
        }

        return runCatching {
            val parsed = if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                parseJson(trimmed)
            } else {
                parseCsv(trimmed)
            }

            if (parsed.isEmpty()) {
                throw IllegalArgumentException("No valid loan records found in the file.")
            }
            parsed
        }
    }

    private fun parseJson(jsonText: String): List<LoanEntity> {
        val jsonArray = if (jsonText.startsWith("[")) {
            JSONArray(jsonText)
        } else {
            val root = JSONObject(jsonText)
            root.optJSONArray("loans")
                ?: throw IllegalArgumentException("Missing 'loans' array in JSON backup.")
        }

        val result = mutableListOf<LoanEntity>()
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            val emiAmount = obj.optDouble("emiAmount", -1.0)
            val dueDay = obj.optInt("dueDay", -1)
            val totalInstallments = obj.optInt("totalInstallments", -1)
            val paidInstallments = obj.optInt("paidInstallments", 0)
            val startDate = obj.optString("startDate", "").trim()
            val notes = obj.optString("notes", "").trim()
            val lastPaidRaw = if (obj.isNull("lastPaidYearMonth")) {
                null
            } else {
                obj.optString("lastPaidYearMonth", "").trim().ifEmpty { null }
            }

            if (name.isNotEmpty() && emiAmount > 0.0 && dueDay in 1..31 && totalInstallments >= 1) {
                result.add(
                    LoanEntity(
                        name = name,
                        emiAmount = emiAmount,
                        dueDay = dueDay,
                        totalInstallments = totalInstallments,
                        paidInstallments = paidInstallments.coerceIn(0, totalInstallments),
                        startDate = startDate,
                        notes = notes,
                        lastPaidYearMonth = lastPaidRaw?.takeIf { isValidYearMonth(it) }
                    )
                )
            }
        }
        return result
    }

    private fun parseCsv(csvText: String): List<LoanEntity> {
        val rows = parseCsvRows(csvText)
        if (rows.isEmpty()) return emptyList()

        // Detect whether first row is header
        val firstRowLower = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val startIndex = if (firstRowLower.isNotEmpty() &&
            (firstRowLower[0].contains("name") || firstRowLower[0].contains("loan"))
        ) {
            1
        } else {
            0
        }

        val result = mutableListOf<LoanEntity>()
        for (i in startIndex until rows.size) {
            val cols = rows[i]
            if (cols.size < 4) continue

            val name = cols.getOrNull(0)?.trim().orEmpty()
            val emiAmount = cols.getOrNull(1)?.trim()
                ?.replace("₹", "")
                ?.replace(",", "")
                ?.toDoubleOrNull() ?: -1.0
            val dueDay = cols.getOrNull(2)?.trim()?.toIntOrNull() ?: -1
            val totalInstallments = cols.getOrNull(3)?.trim()?.toIntOrNull() ?: -1
            val paidInstallments = cols.getOrNull(4)?.trim()?.toIntOrNull() ?: 0
            val startDate = cols.getOrNull(5)?.trim().orEmpty()
            val notes = cols.getOrNull(6)?.trim().orEmpty()
            val lastPaid = cols.getOrNull(7)?.trim()?.takeIf { isValidYearMonth(it) }

            if (name.isNotEmpty() && emiAmount > 0.0 && dueDay in 1..31 && totalInstallments >= 1) {
                result.add(
                    LoanEntity(
                        name = name,
                        emiAmount = emiAmount,
                        dueDay = dueDay,
                        totalInstallments = totalInstallments,
                        paidInstallments = paidInstallments.coerceIn(0, totalInstallments),
                        startDate = startDate,
                        notes = notes,
                        lastPaidYearMonth = lastPaid
                    )
                )
            }
        }
        return result
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') ||
            value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < input.length) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.clear()
                    }
                    '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') {
                            i++
                        }
                        currentRow.add(field.toString())
                        field.clear()
                        if (currentRow.any { it.isNotBlank() }) {
                            rows.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.clear()
                        if (currentRow.any { it.isNotBlank() }) {
                            rows.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) {
                rows.add(currentRow.toList())
            }
        }
        return rows
    }

    private fun isValidYearMonth(value: String): Boolean {
        val parts = value.split("-")
        if (parts.size != 2) return false
        val year = parts[0].toIntOrNull() ?: return false
        val month = parts[1].toIntOrNull() ?: return false
        return year in 2000..2100 && month in 1..12
    }
}
