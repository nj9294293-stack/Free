package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.InstallmentEntity
import com.example.domain.CalendarDateHelper
import com.example.domain.InrFormatter
import com.example.domain.LoanMonthStatus
import com.example.domain.LoanUiItem
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLedgerColors
import java.util.Locale

/**
 * Displays a single loan's current/next due installment amount, due date,
 * Fixed/Custom badge, installment progress bar, exact unpaid remaining balance,
 * and quick Mark Paid / Undo controls. Tapping the card opens the full schedule.
 */
@Composable
fun LoanCard(
    item: LoanUiItem,
    showProfileBadge: Boolean = false,
    onOpenDetails: () -> Unit,
    onMarkInstallmentPaid: (InstallmentEntity) -> Unit,
    onUndoInstallmentPaid: (InstallmentEntity) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val loan = item.entity
    val ledgerColors = LocalLedgerColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val animatedProgress by animateFloatAsState(
        targetValue = item.progressFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "loan_progress_${loan.id}"
    )

    val (badgeBg, badgeFg, badgeText) = when (item.status) {
        LoanMonthStatus.PENDING -> Triple(
            ledgerColors.pendingBadgeBg,
            ledgerColors.pendingBadgeFg,
            stringResource(R.string.status_pending)
        )
        LoanMonthStatus.PAID_THIS_MONTH -> Triple(
            ledgerColors.paidBadgeBg,
            ledgerColors.paidBadgeFg,
            stringResource(R.string.status_paid)
        )
        LoanMonthStatus.COMPLETED -> Triple(
            ledgerColors.completedBadgeBg,
            ledgerColors.completedBadgeFg,
            stringResource(R.string.status_completed)
        )
    }

    val highlight = item.highlightInstallment
    val displayAmount = highlight?.amount ?: loan.emiAmount
    val dueLineText = when {
        highlight != null -> stringResource(
            R.string.card_due_date_format,
            CalendarDateHelper.formatDisplayDate(highlight.dueDate)
        )
        else -> stringResource(
            R.string.due_day_format,
            CalendarDateHelper.formatOrdinalDay(loan.dueDay)
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("loan_card_${loan.id}")
            .clickable(onClick = onOpenDetails),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, ledgerColors.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header: Category Icon + Loan Name + Mode Tag + Status Badge + Overflow Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = resolveLoanIcon(loan.name),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = loan.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(
                                    if (loan.isCustomSchedule) R.string.badge_custom else R.string.badge_fixed
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (highlight != null) {
                                    "#${highlight.installmentNumber} • $dueLineText"
                                } else {
                                    dueLineText
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (showProfileBadge) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.testTag("loan_profile_badge_${loan.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = item.profileName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeBg,
                        modifier = Modifier.testTag("loan_status_badge_${loan.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(badgeFg)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                color = badgeFg
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("loan_menu_${loan.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cd_loan_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.details_title)) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.CalendarToday, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenDetails()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_edit)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Edit, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_delete),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Current / Next Installment Amount & Exact Unpaid Balance Panel
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.card_next_emi_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = InrFormatter.format(displayAmount),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(R.string.remaining_balance_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = InrFormatter.format(item.remainingBalanceEstimate),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (item.isCompleted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = "${stringResource(R.string.paid_total_label)}: ${InrFormatter.format(item.paidAmountEstimate)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Installment Progress Header & Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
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

                val remainingText = when {
                    item.isCompleted -> stringResource(R.string.loan_completed_label)
                    item.remainingInstallments == 1 -> stringResource(R.string.installment_single_left)
                    else -> stringResource(R.string.installments_left_format, item.remainingInstallments)
                }

                Text(
                    text = remainingText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.isCompleted) {
                        ledgerColors.completedBadgeFg
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = if (item.isCompleted) {
                    ledgerColors.completedBadgeFg
                } else {
                    MaterialTheme.colorScheme.primary
                },
                trackColor = ledgerColors.progressTrack,
                strokeCap = StrokeCap.Round
            )

            // Optional Notes row
            if (loan.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notes,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = loan.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Quick Action Footer (Mark Paid / Undo / Completed Stamp)
            val pendingTarget = item.actionablePendingInstallment
            val undoTarget = item.actionableUndoInstallment
            if (pendingTarget != null || undoTarget != null || item.isCompleted) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = ledgerColors.cardBorder.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(12.dp))

                when {
                    pendingTarget != null -> {
                        Button(
                            onClick = { onMarkInstallmentPaid(pendingTarget) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("mark_paid_button_${loan.id}"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${stringResource(R.string.action_mark_paid)}  •  ${InrFormatter.format(pendingTarget.amount)}",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    undoTarget != null -> {
                        OutlinedButton(
                            onClick = { onUndoInstallmentPaid(undoTarget) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("undo_paid_button_${loan.id}"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_undo_paid),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    item.isCompleted -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = ledgerColors.completedBadgeFg,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "All ${item.totalInstallmentsCount} installments paid (${InrFormatter.format(item.totalLoanValue)})",
                                style = MaterialTheme.typography.labelMedium,
                                color = ledgerColors.completedBadgeFg
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun resolveLoanIcon(loanName: String): ImageVector {
    val lower = loanName.lowercase(Locale.ROOT)
    return when {
        lower.contains("home") || lower.contains("house") || lower.contains("flat") || lower.contains("mortgage") ->
            Icons.Rounded.Home
        lower.contains("car") || lower.contains("auto") || lower.contains("suv") ->
            Icons.Rounded.DirectionsCar
        lower.contains("bike") || lower.contains("scooter") || lower.contains("two wheeler") || lower.contains("activa") ->
            Icons.Rounded.TwoWheeler
        lower.contains("edu") || lower.contains("college") || lower.contains("tuition") || lower.contains("student") ->
            Icons.Rounded.School
        lower.contains("phone") || lower.contains("laptop") || lower.contains("tv") ||
            lower.contains("fridge") || lower.contains("ac") || lower.contains("appliance") ||
            lower.contains("gadget") || lower.contains("washer") ->
            Icons.Rounded.Devices
        lower.contains("card") || lower.contains("credit") ->
            Icons.Rounded.CreditCard
        else -> Icons.Rounded.AccountBalance
    }
}
