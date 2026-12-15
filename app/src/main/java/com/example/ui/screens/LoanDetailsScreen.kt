package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.InstallmentEntity
import com.example.domain.CalendarDateHelper
import com.example.domain.InrFormatter
import com.example.domain.LoanUiItem
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLedgerColors
import java.util.Locale

/**
 * Loan Details & Month-by-Month Installment Schedule Screen.
 * Shows every installment (#1, #2, #3...) with its individual due date, exact INR amount,
 * Paid/Pending toggle, and an inline editor dialog to customize any single installment.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailsScreen(
    item: LoanUiItem,
    currentYearMonth: String,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onEditLoan: () -> Unit,
    onDeleteLoan: () -> Unit,
    onToggleInstallmentPaid: (InstallmentEntity) -> Unit,
    onSaveEditedInstallment: (InstallmentEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val loan = item.entity
    val ledgerColors = LocalLedgerColors.current
    var editingInstallment by remember { mutableStateOf<InstallmentEntity?>(null) }

    val animatedProgress by animateFloatAsState(
        targetValue = item.progressFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "details_progress"
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("details_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = loan.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                if (loan.isCustomSchedule) R.string.schedule_mode_custom
                                else R.string.schedule_mode_fixed
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onEditLoan,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("details_edit_loan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.action_edit)
                        )
                    }
                    IconButton(
                        onClick = onDeleteLoan,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("details_delete_loan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 780.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Loan Balance Overview Card
                item(key = "details_overview") {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        border = BorderStroke(1.dp, ledgerColors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.remaining_balance_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = InrFormatter.format(item.remainingBalanceEstimate),
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("details_remaining_balance")
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = stringResource(R.string.paid_total_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = InrFormatter.format(item.paidAmountEstimate),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${stringResource(R.string.total_payable_label)}: ${InrFormatter.format(item.totalLoanValue)}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.installment_progress_format,
                                        item.paidInstallmentsCount,
                                        item.totalInstallmentsCount
                                    ),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val remText = when {
                                    item.isCompleted -> stringResource(R.string.loan_completed_label)
                                    item.remainingInstallments == 1 -> stringResource(R.string.installment_single_left)
                                    else -> stringResource(R.string.installments_left_format, item.remainingInstallments)
                                }
                                Text(
                                    text = remText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = ledgerColors.progressTrack,
                                strokeCap = StrokeCap.Round
                            )

                            if (loan.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = loan.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Section Heading
                item(key = "schedule_header") {
                    Text(
                        text = stringResource(
                            R.string.details_schedule_heading,
                            item.installments.size
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }

                // Month-by-Month Installments List
                items(
                    items = item.installments,
                    key = { it.id }
                ) { installment ->
                    val isCurrentMonth =
                        CalendarDateHelper.yearMonthOf(installment.dueDate) == currentYearMonth
                    InstallmentScheduleRow(
                        installment = installment,
                        isCurrentMonth = isCurrentMonth,
                        onTogglePaid = { onToggleInstallmentPaid(installment) },
                        onEdit = { editingInstallment = installment }
                    )
                }
            }
        }
    }

    val targetEdit = editingInstallment
    if (targetEdit != null) {
        EditInstallmentDialog(
            installment = targetEdit,
            onDismiss = { editingInstallment = null },
            onSave = { updated ->
                onSaveEditedInstallment(updated)
                editingInstallment = null
            }
        )
    }
}

@Composable
private fun InstallmentScheduleRow(
    installment: InstallmentEntity,
    isCurrentMonth: Boolean,
    onTogglePaid: () -> Unit,
    onEdit: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val badgeBg = if (installment.isPaid) ledgerColors.paidBadgeBg else ledgerColors.pendingBadgeBg
    val badgeFg = if (installment.isPaid) ledgerColors.paidBadgeFg else ledgerColors.pendingBadgeFg

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (isCurrentMonth && !installment.isPaid) 1.5.dp else 1.dp,
            color = if (isCurrentMonth && !installment.isPaid) {
                MaterialTheme.colorScheme.primary
            } else {
                ledgerColors.cardBorder
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("installment_row_${installment.installmentNumber}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Paid / Pending Quick Toggle Icon
            IconButton(
                onClick = onTogglePaid,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("installment_toggle_${installment.installmentNumber}")
            ) {
                Icon(
                    imageVector = if (installment.isPaid) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.RadioButtonUnchecked
                    },
                    contentDescription = stringResource(
                        if (installment.isPaid) R.string.status_paid else R.string.status_pending
                    ),
                    tint = if (installment.isPaid) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Number, Due Date, Paid Date, and "This Month" badge
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "#${installment.installmentNumber}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = CalendarDateHelper.formatDisplayDate(installment.dueDate),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isCurrentMonth) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.details_this_month_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeBg
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(badgeFg)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(
                                    if (installment.isPaid) R.string.status_paid else R.string.status_pending
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg
                            )
                        }
                    }

                    val paidDate = installment.paidDate
                    if (installment.isPaid && !paidDate.isNullOrBlank()) {
                        Text(
                            text = stringResource(
                                R.string.card_paid_on_format,
                                CalendarDateHelper.formatDisplayDate(paidDate)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Exact Installment Amount + Edit button
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = InrFormatter.format(installment.amount),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("installment_edit_${installment.installmentNumber}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.cd_edit_installment),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditInstallmentDialog(
    installment: InstallmentEntity,
    onDismiss: () -> Unit,
    onSave: (InstallmentEntity) -> Unit
) {
    var amountText by remember(installment) {
        mutableStateOf(
            if (installment.amount % 1.0 == 0.0) installment.amount.toLong().toString()
            else String.format(Locale.US, "%.2f", installment.amount)
        )
    }
    var dueDateIso by remember(installment) { mutableStateOf(installment.dueDate) }
    var isPaid by remember(installment) { mutableStateOf(installment.isPaid) }
    var showDatePicker by remember { mutableStateOf(false) }

    var amountError by remember { mutableStateOf<String?>(null) }
    var dateError by remember { mutableStateOf<String?>(null) }

    val errAmountInvalid = stringResource(R.string.error_emi_invalid)
    val errDateInvalid = stringResource(R.string.error_date_invalid)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    R.string.details_edit_installment_title,
                    installment.installmentNumber
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() || it == '.' }
                        if (filtered.count { it == '.' } <= 1) {
                            amountText = filtered
                            amountError = null
                        }
                    },
                    label = { Text(stringResource(R.string.form_custom_amount_label)) },
                    leadingIcon = { Icon(Icons.Rounded.CurrencyRupee, contentDescription = null) },
                    singleLine = true,
                    isError = amountError != null,
                    supportingText = amountError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_installment_amount")
                )

                OutlinedTextField(
                    value = dueDateIso,
                    onValueChange = {
                        dueDateIso = it
                        dateError = null
                    },
                    label = { Text(stringResource(R.string.form_custom_due_date_label)) },
                    placeholder = { Text("YYYY-MM-DD") },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = stringResource(R.string.cd_pick_date)
                            )
                        }
                    },
                    singleLine = true,
                    isError = dateError != null,
                    supportingText = {
                        Text(
                            dateError ?: if (CalendarDateHelper.isValidIsoDate(dueDateIso)) {
                                CalendarDateHelper.formatDisplayDate(dueDateIso)
                            } else {
                                "Format: YYYY-MM-DD"
                            }
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_installment_date")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isPaid = !isPaid }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.details_mark_as_paid_switch),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Switch(
                        checked = isPaid,
                        onCheckedChange = { isPaid = it },
                        modifier = Modifier.testTag("edit_installment_paid_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedAmt = amountText.replace(",", "").toDoubleOrNull()
                    val dateOk = CalendarDateHelper.isValidIsoDate(dueDateIso)
                    if (parsedAmt == null || parsedAmt <= 0.0) {
                        amountError = errAmountInvalid
                    }
                    if (!dateOk) {
                        dateError = errDateInvalid
                    }
                    if (parsedAmt != null && parsedAmt > 0.0 && dateOk) {
                        onSave(
                            installment.copy(
                                amount = parsedAmt,
                                dueDate = dueDateIso.trim(),
                                isPaid = isPaid,
                                paidDate = if (isPaid) {
                                    installment.paidDate ?: CalendarDateHelper.todayIso()
                                } else {
                                    null
                                }
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_installment_button")
            ) {
                Text(stringResource(R.string.details_save_installment))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.form_cancel))
            }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = CalendarDateHelper.isoDateToUtcMillis(dueDateIso)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            dueDateIso = CalendarDateHelper.utcMillisToIsoDate(millis)
                            dateError = null
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.form_cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
