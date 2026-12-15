package com.example.ui.components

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
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.local.LoanEntity
import com.example.domain.CalendarDateHelper
import com.example.domain.InrFormatter
import com.example.ui.theme.JetBrainsMonoFontFamily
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

/**
 * Modal Bottom Sheet for adding a new loan or editing an existing loan,
 * with live validation and total repayment preview.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditLoanSheet(
    existingLoan: LoanEntity?,
    onDismiss: () -> Unit,
    onSave: (LoanFormInput) -> Unit,
    onRequestDelete: ((LoanEntity) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = existingLoan != null

    var name by remember(existingLoan) { mutableStateOf(existingLoan?.name.orEmpty()) }
    var emiText by remember(existingLoan) {
        mutableStateOf(
            existingLoan?.emiAmount?.let { amount ->
                if (amount % 1.0 == 0.0) amount.toLong().toString()
                else String.format(Locale.US, "%.2f", amount)
            }.orEmpty()
        )
    }
    var dueDayText by remember(existingLoan) {
        mutableStateOf(existingLoan?.dueDay?.toString().orEmpty())
    }
    var totalInstallmentsText by remember(existingLoan) {
        mutableStateOf(existingLoan?.totalInstallments?.toString().orEmpty())
    }
    var paidInstallmentsText by remember(existingLoan) {
        mutableStateOf(existingLoan?.paidInstallments?.toString() ?: "0")
    }
    var startDate by remember(existingLoan) {
        mutableStateOf(existingLoan?.startDate.orEmpty())
    }
    var notes by remember(existingLoan) {
        mutableStateOf(existingLoan?.notes.orEmpty())
    }

    var nameError by remember { mutableStateOf<String?>(null) }
    var emiError by remember { mutableStateOf<String?>(null) }
    var dueDayError by remember { mutableStateOf<String?>(null) }
    var totalError by remember { mutableStateOf<String?>(null) }
    var paidError by remember { mutableStateOf<String?>(null) }

    val errNameRequired = stringResource(R.string.error_name_required)
    val errEmiInvalid = stringResource(R.string.error_emi_invalid)
    val errDueDayInvalid = stringResource(R.string.error_due_day_invalid)
    val errTotalInvalid = stringResource(R.string.error_total_installments_invalid)
    val errPaidInvalid = stringResource(R.string.error_paid_installments_invalid)

    val previewEmi = emiText.replace(",", "").toDoubleOrNull()
    val previewTotal = totalInstallmentsText.toIntOrNull()
    val previewPaid = paidInstallmentsText.ifBlank { "0" }.toIntOrNull() ?: 0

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

            // Quick category chips when adding a new loan
            if (!isEditing) {
                Spacer(modifier = Modifier.height(6.dp))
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

            // Monthly EMI Amount (INR)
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

            // Due Day of Month (1–31)
            OutlinedTextField(
                value = dueDayText,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(2)
                    dueDayText = filtered
                    dueDayError = null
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

            // Total Installments & Already Paid side-by-side
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = totalInstallmentsText,
                    onValueChange = { raw ->
                        totalInstallmentsText = raw.filter { it.isDigit() }.take(4)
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
                        paidInstallmentsText = raw.filter { it.isDigit() }.take(4)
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

            // Live Repayment Preview Banner
            if (previewEmi != null && previewEmi > 0.0 && previewTotal != null && previewTotal >= 1) {
                val safePaid = previewPaid.coerceIn(0, previewTotal)
                val totalVal = previewEmi * previewTotal
                val remVal = previewEmi * (previewTotal - safePaid)
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            R.string.form_preview_total_format,
                            InrFormatter.format(totalVal),
                            InrFormatter.format(remVal)
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Start Date (Optional)
            OutlinedTextField(
                value = startDate,
                onValueChange = { startDate = it },
                label = { Text(stringResource(R.string.form_start_date_label)) },
                placeholder = { Text(stringResource(R.string.form_start_date_placeholder)) },
                leadingIcon = {
                    Icon(Icons.Outlined.Event, contentDescription = null)
                },
                trailingIcon = {
                    TextButton(
                        onClick = { startDate = CalendarDateHelper.currentShortMonthYear() }
                    ) {
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_start_date")
            )

            Spacer(modifier = Modifier.height(10.dp))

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
                        val parsedEmi = emiText.replace(",", "").toDoubleOrNull()
                        val parsedDueDay = dueDayText.toIntOrNull()
                        val parsedTotal = totalInstallmentsText.toIntOrNull()
                        val parsedPaid = paidInstallmentsText.ifBlank { "0" }.toIntOrNull()

                        var valid = true
                        if (trimmedName.isEmpty()) {
                            nameError = errNameRequired
                            valid = false
                        }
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
                            onSave(
                                LoanFormInput(
                                    existingLoan = existingLoan,
                                    name = trimmedName,
                                    emiAmount = parsedEmi,
                                    dueDay = parsedDueDay,
                                    totalInstallments = parsedTotal,
                                    paidInstallments = parsedPaid,
                                    startDate = startDate.trim(),
                                    notes = notes.trim()
                                )
                            )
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
}
