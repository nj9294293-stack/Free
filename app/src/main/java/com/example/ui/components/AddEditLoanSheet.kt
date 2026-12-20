package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.InstallmentEntity
import com.example.data.local.LoanEntity
import com.example.data.local.ProfileEntity
import com.example.domain.CalendarDateHelper
import com.example.domain.DraftInstallment
import com.example.domain.InrFormatter
import com.example.domain.LoanCalculator
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.viewmodel.LoanFormInput
import java.util.Locale

private val LOAN_QUICK_PRESETS = listOf(
    "Home Loan",
    "Car Loan",
    "Bike EMI",
    "Appliance EMI",
    "Personal Loan",
    "Education Loan"
)

private const val MAX_CUSTOM_INLINE_ROWS = 120

/**
 * Modal Bottom Sheet for adding or editing a Loan in either:
 * - **Fixed EMI** mode (single EMI amount auto-generated across all months), or
 * - **Custom / Variable EMI** mode (individually editable monthly amounts, due dates, and paid checkboxes).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditLoanSheet(
    existingLoan: LoanEntity?,
    existingInstallments: List<InstallmentEntity> = emptyList(),
    profiles: List<ProfileEntity> = AppDatabase.DEFAULT_PROFILES,
    defaultProfileId: Long = LoanEntity.DEFAULT_PROFILE_1_ID,
    onDismiss: () -> Unit,
    onSave: (LoanFormInput) -> Unit,
    onRequestDelete: ((LoanEntity) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = existingLoan != null
    val todayIso = remember { CalendarDateHelper.todayIso() }
    val availableProfiles = if (profiles.isNotEmpty()) profiles else AppDatabase.DEFAULT_PROFILES

    var selectedProfileId by remember(existingLoan, defaultProfileId) {
        mutableStateOf(
            existingLoan?.profileId?.takeIf { id -> availableProfiles.any { it.id == id } }
                ?: defaultProfileId.takeIf { id -> availableProfiles.any { it.id == id } }
                ?: availableProfiles.first().id
        )
    }

    val initialStartDateIso = remember(existingLoan, existingInstallments) {
        existingInstallments.firstOrNull()?.dueDate
            ?: existingLoan?.let {
                CalendarDateHelper.normalizeOrDefaultStartIso(it.startDate, it.dueDay)
            }
            ?: todayIso
    }

    var isCustomMode by remember(existingLoan) {
        mutableStateOf(existingLoan?.isCustomSchedule ?: false)
    }
    var name by remember(existingLoan) { mutableStateOf(existingLoan?.name.orEmpty()) }
    var emiText by remember(existingLoan) {
        mutableStateOf(
            existingLoan?.emiAmount?.let { formatAmountInput(it) }.orEmpty()
        )
    }
    var startDateIso by remember(existingLoan) { mutableStateOf(initialStartDateIso) }
    var dueDayText by remember(existingLoan) {
        val day = existingLoan?.dueDay ?: CalendarDateHelper.dayOfIsoDate(initialStartDateIso) ?: 5
        mutableStateOf(day.toString())
    }
    var totalInstallmentsText by remember(existingLoan, existingInstallments) {
        val count = existingInstallments.size.takeIf { it > 0 } ?: existingLoan?.totalInstallments
        mutableStateOf(count?.toString().orEmpty())
    }
    var paidInstallmentsText by remember(existingLoan, existingInstallments) {
        val paid = if (existingInstallments.isNotEmpty()) {
            existingInstallments.count { it.isPaid }
        } else {
            existingLoan?.paidInstallments ?: 0
        }
        mutableStateOf(paid.toString())
    }
    var notes by remember(existingLoan) { mutableStateOf(existingLoan?.notes.orEmpty()) }

    // Custom/Variable mode editable rows
    var customRows by remember(existingLoan, existingInstallments) {
        val initial = if (existingInstallments.isNotEmpty()) {
            existingInstallments.mapIndexed { idx, inst ->
                DraftInstallment(
                    installmentNumber = idx + 1,
                    dueDate = inst.dueDate,
                    amountText = formatAmountInput(inst.amount),
                    isPaid = inst.isPaid,
                    paidDate = inst.paidDate
                )
            }
        } else {
            emptyList()
        }
        mutableStateOf(initial)
    }

    // Active DatePicker target: null = closed, -1 = start date, >= 0 = custom row index
    var datePickerTargetIndex by remember { mutableStateOf<Int?>(null) }

    var nameError by remember { mutableStateOf<String?>(null) }
    var emiError by remember { mutableStateOf<String?>(null) }
    var dueDayError by remember { mutableStateOf<String?>(null) }
    var startDateError by remember { mutableStateOf<String?>(null) }
    var totalError by remember { mutableStateOf<String?>(null) }
    var paidError by remember { mutableStateOf<String?>(null) }
    var customRowsError by remember { mutableStateOf<String?>(null) }

    val errNameRequired = stringResource(R.string.error_name_required)
    val errEmiInvalid = stringResource(R.string.error_emi_invalid)
    val errDueDayInvalid = stringResource(R.string.error_due_day_invalid)
    val errDateInvalid = stringResource(R.string.error_date_invalid)
    val errTotalInvalid = stringResource(R.string.error_total_installments_invalid)
    val errPaidInvalid = stringResource(R.string.error_paid_installments_invalid)
    val errCustomInvalid = stringResource(R.string.error_custom_rows_invalid)

    fun syncCustomRowsToCount(
        desiredCount: Int,
        baseStartIso: String = startDateIso,
        fallbackAmountText: String = emiText,
        fallbackPaidCount: Int = paidInstallmentsText.toIntOrNull() ?: 0
    ) {
        val clampedCount = desiredCount.coerceIn(0, MAX_CUSTOM_INLINE_ROWS)
        val preferredDay = CalendarDateHelper.dayOfIsoDate(baseStartIso)
            ?: dueDayText.toIntOrNull()?.coerceIn(1, 31)
            ?: 1
        val safeStart = CalendarDateHelper.normalizeOrDefaultStartIso(baseStartIso, preferredDay)
        val existing = customRows
        customRows = List(clampedCount) { idx ->
            val current = existing.getOrNull(idx)
            if (current != null) {
                current.copy(installmentNumber = idx + 1)
            } else {
                val dueDate = CalendarDateHelper.addMonthsToIsoDate(
                    startIsoDate = safeStart,
                    monthsToAdd = idx,
                    preferredDay = preferredDay
                )
                val defaultPaid = existing.isEmpty() && idx < fallbackPaidCount
                DraftInstallment(
                    installmentNumber = idx + 1,
                    dueDate = dueDate,
                    amountText = fallbackAmountText,
                    isPaid = defaultPaid,
                    paidDate = if (defaultPaid) todayIso else null
                )
            }
        }
    }

    // Live calculation preview for both modes
    val (previewTotalValue, previewRemainingValue) = if (isCustomMode) {
        val total = customRows.sumOf { it.amountText.replace(",", "").toDoubleOrNull() ?: 0.0 }
        val remaining = customRows
            .filter { !it.isPaid }
            .sumOf { it.amountText.replace(",", "").toDoubleOrNull() ?: 0.0 }
        total to remaining
    } else {
        val parsedEmi = emiText.replace(",", "").toDoubleOrNull() ?: 0.0
        val parsedTotal = totalInstallmentsText.toIntOrNull() ?: 0
        val parsedPaid = (paidInstallmentsText.ifBlank { "0" }.toIntOrNull() ?: 0)
            .coerceIn(0, parsedTotal.coerceAtLeast(0))
        (parsedEmi * parsedTotal) to (parsedEmi * (parsedTotal - parsedPaid).coerceAtLeast(0))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            // Sheet Title Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        if (isEditing) R.string.form_title_edit else R.string.form_title_add
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.form_cancel)
                    )
                }
            }

            // Profile Selector Toggle (pre-selected to active profile, editable anytime)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.profile_select_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                availableProfiles.forEachIndexed { idx, profile ->
                    SegmentedButton(
                        selected = selectedProfileId == profile.id,
                        onClick = { selectedProfileId = profile.id },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = availableProfiles.size
                        ),
                        modifier = Modifier.testTag("form_profile_${profile.id}")
                    ) {
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Mode Selector Toggle: Fixed EMI vs Custom / Variable EMI
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.schedule_mode_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !isCustomMode,
                    onClick = {
                        if (isCustomMode) {
                            if (emiText.isBlank()) {
                                emiText = customRows.firstOrNull()?.amountText.orEmpty()
                            }
                            paidInstallmentsText = customRows.count { it.isPaid }.toString()
                            isCustomMode = false
                            customRowsError = null
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("mode_fixed_emi")
                ) {
                    Text(
                        text = stringResource(R.string.schedule_mode_fixed),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                SegmentedButton(
                    selected = isCustomMode,
                    onClick = {
                        if (!isCustomMode) {
                            isCustomMode = true
                            val desired = totalInstallmentsText.toIntOrNull()?.takeIf { it > 0 } ?: 3
                            if (totalInstallmentsText.isBlank()) {
                                totalInstallmentsText = desired.toString()
                            }
                            syncCustomRowsToCount(
                                desiredCount = desired,
                                baseStartIso = startDateIso,
                                fallbackAmountText = emiText,
                                fallbackPaidCount = paidInstallmentsText.toIntOrNull() ?: 0
                            )
                            emiError = null
                            paidError = null
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("mode_custom_emi")
                ) {
                    Text(
                        text = stringResource(R.string.schedule_mode_custom),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Quick category chips when adding a new loan
            if (!isEditing) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LOAN_QUICK_PRESETS.forEach { preset ->
                        AssistChip(
                            onClick = {
                                name = preset
                                nameError = null
                            },
                            label = {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Loan Name
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = null
                },
                label = { Text(stringResource(R.string.form_loan_name_label)) },
                placeholder = { Text(stringResource(R.string.form_loan_name_placeholder)) },
                leadingIcon = {
                    Icon(Icons.Rounded.AccountBalance, contentDescription = null)
                },
                singleLine = true,
                isError = nameError != null,
                supportingText = nameError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_loan_name")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // First Due Date (with DatePicker button)
            OutlinedTextField(
                value = startDateIso,
                onValueChange = { raw ->
                    startDateIso = raw
                    startDateError = null
                    CalendarDateHelper.dayOfIsoDate(raw)?.let { parsedDay ->
                        dueDayText = parsedDay.toString()
                        dueDayError = null
                    }
                },
                label = { Text(stringResource(R.string.form_first_due_date_label)) },
                placeholder = { Text("YYYY-MM-DD") },
                leadingIcon = {
                    Icon(Icons.Outlined.Event, contentDescription = null)
                },
                trailingIcon = {
                    IconButton(
                        onClick = { datePickerTargetIndex = -1 },
                        modifier = Modifier.testTag("pick_start_date_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = stringResource(R.string.cd_pick_date)
                        )
                    }
                },
                singleLine = true,
                isError = startDateError != null,
                supportingText = {
                    val helper = startDateError
                        ?: if (CalendarDateHelper.isValidIsoDate(startDateIso)) {
                            "Starts ${CalendarDateHelper.formatDisplayDate(startDateIso)}"
                        } else {
                            "Format: YYYY-MM-DD"
                        }
                    Text(helper)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_start_date")
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (!isCustomMode) {
                // FIXED EMI MODE FIELDS
                OutlinedTextField(
                    value = emiText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() || it == '.' }
                        if (filtered.count { it == '.' } <= 1) {
                            emiText = filtered
                            emiError = null
                        }
                    },
                    label = { Text(stringResource(R.string.form_emi_amount_label)) },
                    placeholder = { Text("12500") },
                    leadingIcon = {
                        Icon(Icons.Rounded.CurrencyRupee, contentDescription = null)
                    },
                    singleLine = true,
                    isError = emiError != null,
                    supportingText = emiError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_emi_amount")
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = dueDayText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() }.take(2)
                        dueDayText = filtered
                        dueDayError = null
                        val parsedDay = filtered.toIntOrNull()
                        val parts = CalendarDateHelper.parseIsoDateParts(startDateIso)
                        if (parsedDay != null && parsedDay in 1..31 && parts != null) {
                            startDateIso = CalendarDateHelper.buildIsoDate(parts.first, parts.second, parsedDay)
                        }
                    },
                    label = { Text(stringResource(R.string.form_due_day_label)) },
                    placeholder = { Text("5") },
                    leadingIcon = {
                        Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                    },
                    singleLine = true,
                    isError = dueDayError != null,
                    supportingText = dueDayError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_due_day")
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = totalInstallmentsText,
                        onValueChange = { raw ->
                            totalInstallmentsText = raw.filter { it.isDigit() }.take(3)
                            totalError = null
                        },
                        label = { Text(stringResource(R.string.form_total_installments_label)) },
                        placeholder = { Text("24") },
                        singleLine = true,
                        isError = totalError != null,
                        supportingText = totalError?.let { { Text(it) } },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_total_installments")
                    )

                    OutlinedTextField(
                        value = paidInstallmentsText,
                        onValueChange = { raw ->
                            paidInstallmentsText = raw.filter { it.isDigit() }.take(3)
                            paidError = null
                        },
                        label = { Text(stringResource(R.string.form_paid_installments_label)) },
                        placeholder = { Text("0") },
                        singleLine = true,
                        isError = paidError != null,
                        supportingText = paidError?.let { { Text(it) } },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_paid_installments")
                    )
                }
            } else {
                // CUSTOM / VARIABLE EMI MODE FIELDS
                OutlinedTextField(
                    value = totalInstallmentsText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() }.take(3)
                        totalInstallmentsText = cleaned
                        totalError = null
                        customRowsError = null
                        val count = cleaned.toIntOrNull() ?: 0
                        syncCustomRowsToCount(count)
                    },
                    label = { Text(stringResource(R.string.form_total_installments_label)) },
                    placeholder = { Text("3") },
                    singleLine = true,
                    isError = totalError != null,
                    supportingText = totalError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_total_installments")
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Schedule Section Header + Optional "Copy #1 to all" helper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.form_custom_schedule_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (customRows.size > 1 && customRows.first().amountText.isNotBlank()) {
                        TextButton(
                            onClick = {
                                val firstAmt = customRows.first().amountText
                                customRows = customRows.map { it.copy(amountText = firstAmt) }
                                customRowsError = null
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.form_apply_first_to_all),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                if (customRowsError != null) {
                    Text(
                        text = customRowsError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    customRows.forEachIndexed { index, row ->
                        CustomInstallmentEditorRow(
                            index = index,
                            row = row,
                            onAmountChange = { newAmt ->
                                val filtered = newAmt.filter { it.isDigit() || it == '.' }
                                if (filtered.count { it == '.' } <= 1) {
                                    customRows = customRows.toMutableList().also {
                                        it[index] = row.copy(amountText = filtered)
                                    }
                                    customRowsError = null
                                }
                            },
                            onPickDate = { datePickerTargetIndex = index },
                            onPaidToggle = { checked ->
                                customRows = customRows.toMutableList().also {
                                    it[index] = row.copy(
                                        isPaid = checked,
                                        paidDate = if (checked) (row.paidDate ?: todayIso) else null
                                    )
                                }
                            }
                        )
                    }
                }
            }

            // Live Repayment Preview Banner
            if (previewTotalValue > 0.0) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            R.string.form_preview_total_format,
                            InrFormatter.format(previewTotalValue),
                            InrFormatter.format(previewRemainingValue)
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Notes (Optional)
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.form_notes_label)) },
                placeholder = { Text(stringResource(R.string.form_notes_placeholder)) },
                leadingIcon = {
                    Icon(Icons.Outlined.Notes, contentDescription = null)
                },
                minLines = 2,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_notes")
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.form_cancel))
                }

                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        var valid = true

                        if (trimmedName.isEmpty()) {
                            nameError = errNameRequired
                            valid = false
                        }
                        if (!CalendarDateHelper.isValidIsoDate(startDateIso)) {
                            startDateError = errDateInvalid
                            valid = false
                        }

                        if (!isCustomMode) {
                            val parsedEmi = emiText.replace(",", "").toDoubleOrNull()
                            val parsedDueDay = dueDayText.toIntOrNull()
                            val parsedTotal = totalInstallmentsText.toIntOrNull()
                            val parsedPaid = paidInstallmentsText.ifBlank { "0" }.toIntOrNull()

                            if (parsedEmi == null || parsedEmi <= 0.0) {
                                emiError = errEmiInvalid
                                valid = false
                            }
                            if (parsedDueDay == null || parsedDueDay !in 1..31) {
                                dueDayError = errDueDayInvalid
                                valid = false
                            }
                            if (parsedTotal == null || parsedTotal < 1) {
                                totalError = errTotalInvalid
                                valid = false
                            }
                            if (parsedPaid == null || parsedPaid < 0 ||
                                (parsedTotal != null && parsedPaid > parsedTotal)
                            ) {
                                paidError = errPaidInvalid
                                valid = false
                            }

                            if (valid && parsedEmi != null && parsedDueDay != null &&
                                parsedTotal != null && parsedPaid != null
                            ) {
                                val generated = LoanCalculator.generateFixedInstallments(
                                    loanId = existingLoan?.id ?: 0L,
                                    startDateIso = startDateIso,
                                    preferredDay = parsedDueDay,
                                    totalInstallments = parsedTotal,
                                    fixedAmount = parsedEmi,
                                    alreadyPaidCount = parsedPaid,
                                    todayIso = todayIso
                                )
                                onSave(
                                    LoanFormInput(
                                        existingLoan = existingLoan,
                                        profileId = selectedProfileId,
                                        name = trimmedName,
                                        isCustomSchedule = false,
                                        emiAmount = parsedEmi,
                                        dueDay = parsedDueDay,
                                        totalInstallments = parsedTotal,
                                        paidInstallments = parsedPaid,
                                        startDate = startDateIso.trim(),
                                        notes = notes.trim(),
                                        installments = generated
                                    )
                                )
                            }
                        } else {
                            val parsedTotal = totalInstallmentsText.toIntOrNull()
                            if (parsedTotal == null || parsedTotal < 1 || customRows.isEmpty()) {
                                totalError = errTotalInvalid
                                valid = false
                            }

                            val builtInstallments = mutableListOf<InstallmentEntity>()
                            for ((idx, row) in customRows.withIndex()) {
                                val amt = row.amountText.replace(",", "").toDoubleOrNull()
                                val dateOk = CalendarDateHelper.isValidIsoDate(row.dueDate)
                                if (amt == null || amt <= 0.0 || !dateOk) {
                                    customRowsError = errCustomInvalid
                                    valid = false
                                    break
                                }
                                builtInstallments.add(
                                    InstallmentEntity(
                                        id = 0L,
                                        loanId = existingLoan?.id ?: 0L,
                                        installmentNumber = idx + 1,
                                        dueDate = row.dueDate.trim(),
                                        amount = amt,
                                        isPaid = row.isPaid,
                                        paidDate = if (row.isPaid) (row.paidDate ?: todayIso) else null
                                    )
                                )
                            }

                            if (valid && builtInstallments.isNotEmpty()) {
                                val firstRow = builtInstallments.first()
                                onSave(
                                    LoanFormInput(
                                        existingLoan = existingLoan,
                                        profileId = selectedProfileId,
                                        name = trimmedName,
                                        isCustomSchedule = true,
                                        emiAmount = firstRow.amount,
                                        dueDay = CalendarDateHelper.dayOfIsoDate(firstRow.dueDate) ?: 1,
                                        totalInstallments = builtInstallments.size,
                                        paidInstallments = builtInstallments.count { it.isPaid },
                                        startDate = firstRow.dueDate,
                                        notes = notes.trim(),
                                        installments = builtInstallments
                                    )
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("save_loan_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (isEditing) R.string.form_update else R.string.form_save
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (isEditing && existingLoan != null && onRequestDelete != null) {
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    onClick = { onRequestDelete(existingLoan) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_loan_form_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.form_delete_loan),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }

    // Material 3 DatePickerDialog for Start Date or Individual Custom Installment Row
    val targetIdx = datePickerTargetIndex
    if (targetIdx != null) {
        val currentIso = if (targetIdx == -1) {
            startDateIso
        } else {
            customRows.getOrNull(targetIdx)?.dueDate ?: startDateIso
        }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = CalendarDateHelper.isoDateToUtcMillis(currentIso)
        )
        DatePickerDialog(
            onDismissRequest = { datePickerTargetIndex = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = pickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            val newIso = CalendarDateHelper.utcMillisToIsoDate(selectedMillis)
                            if (targetIdx == -1) {
                                startDateIso = newIso
                                startDateError = null
                                CalendarDateHelper.dayOfIsoDate(newIso)?.let { day ->
                                    dueDayText = day.toString()
                                    dueDayError = null
                                }
                                // Reflow custom rows month-by-month from new start date
                                if (isCustomMode && customRows.isNotEmpty()) {
                                    val prefDay = CalendarDateHelper.dayOfIsoDate(newIso) ?: 1
                                    customRows = customRows.mapIndexed { idx, row ->
                                        row.copy(
                                            dueDate = CalendarDateHelper.addMonthsToIsoDate(
                                                startIsoDate = newIso,
                                                monthsToAdd = idx,
                                                preferredDay = prefDay
                                            )
                                        )
                                    }
                                }
                            } else if (targetIdx in customRows.indices) {
                                customRows = customRows.toMutableList().also { list ->
                                    list[targetIdx] = list[targetIdx].copy(dueDate = newIso)
                                }
                                customRowsError = null
                            }
                        }
                        datePickerTargetIndex = null
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { datePickerTargetIndex = null }) {
                    Text(stringResource(R.string.form_cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun CustomInstallmentEditorRow(
    index: Int,
    row: DraftInstallment,
    onAmountChange: (String) -> Unit,
    onPickDate: () -> Unit,
    onPaidToggle: (Boolean) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, ledgerColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.form_custom_installment_header, row.installmentNumber),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onPaidToggle(!row.isPaid) }
                ) {
                    Checkbox(
                        checked = row.isPaid,
                        onCheckedChange = onPaidToggle,
                        modifier = Modifier.testTag("custom_paid_$index")
                    )
                    Text(
                        text = stringResource(R.string.form_custom_paid_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = row.amountText,
                    onValueChange = onAmountChange,
                    label = { Text(stringResource(R.string.form_custom_amount_label)) },
                    placeholder = { Text("5000") },
                    prefix = { Text("₹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_amount_$index")
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clickable(onClick = onPickDate)
                        .testTag("custom_date_$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.form_custom_due_date_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = CalendarDateHelper.formatDisplayDate(row.dueDate),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = stringResource(R.string.cd_pick_date),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatAmountInput(amount: Double): String {
    return if (amount % 1.0 == 0.0) {
        amount.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", amount)
    }
}
