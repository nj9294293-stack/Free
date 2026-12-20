package com.example.data.backup

import com.example.data.local.InstallmentEntity
import com.example.data.local.LoanEntity
import com.example.data.local.LoanWithInstallments
import com.example.data.local.ProfileEntity
import com.example.domain.CalendarDateHelper
import com.example.domain.LoanCalculator
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Parsed backup payload supporting optional profile names and full installment schedules.
 */
data class ParsedBackupData(
    val profiles: List<ProfileEntity>,
    val loans: List<Pair<LoanEntity, List<InstallmentEntity>>>
)

/**
 * Serializes and deserializes profiles, loan records, and their installment schedules
 * to/from JSON (schema v3, backwards-compatible with v1 & v2) and CSV formats.
 */
object LoanBackupManager {

    private const val BACKUP_SCHEMA_VERSION = 3

    private val CSV_HEADERS = listOf(
        "name",
        "scheduleType",
        "emiAmount",
        "dueDay",
        "totalInstallments",
        "paidInstallments",
        "startDate",
        "notes",
        "lastPaidYearMonth",
        "profileId"
    )

    fun exportToJson(
        records: List<LoanWithInstallments>,
        profiles: List<ProfileEntity> = emptyList()
    ): String {
        val root = JSONObject()
        root.put("app", "EMI Ledger")
        root.put("version", BACKUP_SCHEMA_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val profilesArray = JSONArray()
        for (profile in profiles) {
            profilesArray.put(
                JSONObject().apply {
                    put("id", profile.id)
                    put("name", profile.name)
                }
            )
        }
        root.put("profiles", profilesArray)

        val array = JSONArray()
        for (record in records) {
            val loan = record.loan
            val installmentsArray = JSONArray()
            for (inst in record.sortedInstallments) {
                installmentsArray.put(
                    JSONObject().apply {
                        put("installmentNumber", inst.installmentNumber)
                        put("dueDate", inst.dueDate)
                        put("amount", inst.amount)
                        put("isPaid", inst.isPaid)
                        put("paidDate", inst.paidDate ?: JSONObject.NULL)
                    }
                )
            }

            val item = JSONObject().apply {
                put("name", loan.name)
                put("emiAmount", loan.emiAmount)
                put("dueDay", loan.dueDay)
                put("totalInstallments", loan.totalInstallments)
                put("paidInstallments", loan.paidInstallments)
                put("startDate", loan.startDate)
                put("notes", loan.notes)
                put("lastPaidYearMonth", loan.lastPaidYearMonth ?: JSONObject.NULL)
                put("isCustomSchedule", loan.isCustomSchedule)
                put("profileId", loan.profileId)
                put("installments", installmentsArray)
            }
            array.put(item)
        }
        root.put("loans", array)
        return root.toString(2)
    }

    fun exportToCsv(records: List<LoanWithInstallments>): String {
        val sb = StringBuilder()
        sb.appendLine(CSV_HEADERS.joinToString(","))
        for (record in records) {
            val loan = record.loan
            val row = listOf(
                escapeCsv(loan.name),
                if (loan.isCustomSchedule) "Custom" else "Fixed",
                String.format(Locale.US, "%.2f", loan.emiAmount),
                loan.dueDay.toString(),
                loan.totalInstallments.toString(),
                loan.paidInstallments.toString(),
                escapeCsv(loan.startDate),
                escapeCsv(loan.notes),
                escapeCsv(loan.lastPaidYearMonth.orEmpty()),
                loan.profileId.toString()
            )
            sb.appendLine(row.joinToString(","))
        }
        return sb.toString()
    }

    /**
     * Automatically detects JSON (v1, v2, or v3) or CSV backup content and returns
     * parsed profiles and `(LoanEntity, List<InstallmentEntity>)` pairs.
     */
    fun parseBackupWithProfiles(rawContent: String): Result<ParsedBackupData> {
        val trimmed = rawContent.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected file is empty."))
        }

        return runCatching {
            val parsed = if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                parseJson(trimmed)
            } else {
                ParsedBackupData(emptyList(), parseCsv(trimmed))
            }

            if (parsed.loans.isEmpty()) {
                throw IllegalArgumentException("No valid loan records found in the file.")
            }
            parsed
        }
    }

    /**
     * Convenience wrapper returning only the parsed loans list.
     */
    fun parseBackup(rawContent: String): Result<List<Pair<LoanEntity, List<InstallmentEntity>>>> =
        parseBackupWithProfiles(rawContent).map { it.loans }

    private fun parseJson(jsonText: String): ParsedBackupData {
        val parsedProfiles = mutableListOf<ProfileEntity>()
        val jsonArray = if (jsonText.startsWith("[")) {
            JSONArray(jsonText)
        } else {
            val root = JSONObject(jsonText)
            val profilesJson = root.optJSONArray("profiles")
            if (profilesJson != null) {
                for (i in 0 until profilesJson.length()) {
                    val pObj = profilesJson.optJSONObject(i) ?: continue
                    val pId = pObj.optLong("id", -1L)
                    val pName = pObj.optString("name", "").trim()
                    if (pId in listOf(LoanEntity.DEFAULT_PROFILE_1_ID, LoanEntity.DEFAULT_PROFILE_2_ID) && pName.isNotEmpty()) {
                        parsedProfiles.add(ProfileEntity(id = pId, name = pName))
                    }
                }
            }
            root.optJSONArray("loans")
                ?: throw IllegalArgumentException("Missing 'loans' array in JSON backup.")
        }

        val result = mutableListOf<Pair<LoanEntity, List<InstallmentEntity>>>()
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            val emiAmount = obj.optDouble("emiAmount", -1.0)
            val dueDay = obj.optInt("dueDay", 1).coerceIn(1, 31)
            val totalInstallments = obj.optInt("totalInstallments", -1)
            val paidInstallments = obj.optInt("paidInstallments", 0)
            val startDate = obj.optString("startDate", "").trim()
            val notes = obj.optString("notes", "").trim()
            val isCustom = obj.optBoolean("isCustomSchedule", false)
            val profileId = obj.optLong("profileId", LoanEntity.DEFAULT_PROFILE_1_ID)
                .takeIf { it == LoanEntity.DEFAULT_PROFILE_1_ID || it == LoanEntity.DEFAULT_PROFILE_2_ID }
                ?: LoanEntity.DEFAULT_PROFILE_1_ID
            val lastPaidRaw = if (obj.isNull("lastPaidYearMonth")) {
                null
            } else {
                obj.optString("lastPaidYearMonth", "").trim().ifEmpty { null }
            }

            val parsedInstallments = mutableListOf<InstallmentEntity>()
            val instArray = obj.optJSONArray("installments")
            if (instArray != null) {
                for (j in 0 until instArray.length()) {
                    val instObj = instArray.optJSONObject(j) ?: continue
                    val amount = instObj.optDouble("amount", -1.0)
                    val dueDate = instObj.optString("dueDate", "").trim()
                    val isPaid = instObj.optBoolean("isPaid", false)
                    val paidDate = if (instObj.isNull("paidDate")) {
                        null
                    } else {
                        instObj.optString("paidDate", "").trim().ifEmpty { null }
                    }
                    if (amount > 0.0 && CalendarDateHelper.isValidIsoDate(dueDate)) {
                        parsedInstallments.add(
                            InstallmentEntity(
                                loanId = 0L,
                                installmentNumber = instObj.optInt("installmentNumber", j + 1),
                                dueDate = dueDate,
                                amount = amount,
                                isPaid = isPaid,
                                paidDate = if (isPaid) paidDate else null
                            )
                        )
                    }
                }
            }

            if (name.isEmpty()) continue

            if (parsedInstallments.isNotEmpty()) {
                val loan = LoanEntity(
                    name = name,
                    emiAmount = parsedInstallments.first().amount,
                    dueDay = CalendarDateHelper.dayOfIsoDate(parsedInstallments.first().dueDate) ?: dueDay,
                    totalInstallments = parsedInstallments.size,
                    paidInstallments = parsedInstallments.count { it.isPaid },
                    startDate = startDate.ifBlank { parsedInstallments.first().dueDate },
                    notes = notes,
                    lastPaidYearMonth = lastPaidRaw,
                    isCustomSchedule = isCustom || parsedInstallments.map { it.amount }.distinct().size > 1,
                    profileId = profileId
                )
                result.add(loan to parsedInstallments)
            } else if (emiAmount > 0.0 && totalInstallments >= 1) {
                val safePaid = paidInstallments.coerceIn(0, totalInstallments)
                val normalizedStart = CalendarDateHelper.normalizeOrDefaultStartIso(startDate, dueDay)
                val generated = LoanCalculator.generateFixedInstallments(
                    startDateIso = normalizedStart,
                    preferredDay = dueDay,
                    totalInstallments = totalInstallments,
                    fixedAmount = emiAmount,
                    alreadyPaidCount = safePaid
                )
                val loan = LoanEntity(
                    name = name,
                    emiAmount = emiAmount,
                    dueDay = dueDay,
                    totalInstallments = totalInstallments,
                    paidInstallments = safePaid,
                    startDate = normalizedStart,
                    notes = notes,
                    lastPaidYearMonth = lastPaidRaw,
                    isCustomSchedule = isCustom,
                    profileId = profileId
                )
                result.add(loan to generated)
            }
        }
        return ParsedBackupData(parsedProfiles, result)
    }

    private fun parseCsv(csvText: String): List<Pair<LoanEntity, List<InstallmentEntity>>> {
        val rows = parseCsvRows(csvText)
        if (rows.isEmpty()) return emptyList()

        val firstRowLower = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val hasHeader = firstRowLower.isNotEmpty() &&
            (firstRowLower[0].contains("name") || firstRowLower[0].contains("loan"))
        val hasScheduleTypeCol = hasHeader && firstRowLower.getOrNull(1)?.contains("schedule") == true
        val startIndex = if (hasHeader) 1 else 0

        val result = mutableListOf<Pair<LoanEntity, List<InstallmentEntity>>>()
        for (i in startIndex until rows.size) {
            val cols = rows[i]
            val offset = if (hasScheduleTypeCol) 1 else 0
            if (cols.size < 4 + offset) continue

            val name = cols.getOrNull(0)?.trim().orEmpty()
            val isCustom = if (hasScheduleTypeCol) {
                cols.getOrNull(1)?.trim().equals("custom", ignoreCase = true)
            } else {
                false
            }
            val emiAmount = cols.getOrNull(1 + offset)?.trim()
                ?.replace("₹", "")
                ?.replace(",", "")
                ?.toDoubleOrNull() ?: -1.0
            val dueDay = cols.getOrNull(2 + offset)?.trim()?.toIntOrNull() ?: -1
            val totalInstallments = cols.getOrNull(3 + offset)?.trim()?.toIntOrNull() ?: -1
            val paidInstallments = cols.getOrNull(4 + offset)?.trim()?.toIntOrNull() ?: 0
            val startDate = cols.getOrNull(5 + offset)?.trim().orEmpty()
            val notes = cols.getOrNull(6 + offset)?.trim().orEmpty()
            val lastPaid = cols.getOrNull(7 + offset)?.trim()?.takeIf { isValidYearMonth(it) }
            val profileId = cols.getOrNull(8 + offset)?.trim()?.toLongOrNull()
                ?.takeIf { it == LoanEntity.DEFAULT_PROFILE_1_ID || it == LoanEntity.DEFAULT_PROFILE_2_ID }
                ?: LoanEntity.DEFAULT_PROFILE_1_ID

            if (name.isNotEmpty() && emiAmount > 0.0 && dueDay in 1..31 && totalInstallments >= 1) {
                val safePaid = paidInstallments.coerceIn(0, totalInstallments)
                val normalizedStart = CalendarDateHelper.normalizeOrDefaultStartIso(startDate, dueDay)
                val generated = LoanCalculator.generateFixedInstallments(
                    startDateIso = normalizedStart,
                    preferredDay = dueDay,
                    totalInstallments = totalInstallments,
                    fixedAmount = emiAmount,
                    alreadyPaidCount = safePaid
                )
                val loan = LoanEntity(
                    name = name,
                    emiAmount = emiAmount,
                    dueDay = dueDay,
                    totalInstallments = totalInstallments,
                    paidInstallments = safePaid,
                    startDate = normalizedStart,
                    notes = notes,
                    lastPaidYearMonth = lastPaid,
                    isCustomSchedule = isCustom,
                    profileId = profileId
                )
                result.add(loan to generated)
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
