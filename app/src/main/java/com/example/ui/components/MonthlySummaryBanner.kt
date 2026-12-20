package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.InrFormatter
import com.example.domain.MonthlySummary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLedgerColors

/**
 * Top hero banner featuring an interactive `< | Month Year | >` switcher
 * (plus a quick `"Today"` jump-back button when browsing another month),
 * exact Total Pending EMI, Total Paid EMI, progress bar, and loan counts.
 */
@Composable
fun MonthlySummaryBanner(
    summary: MonthlySummary,
    isViewingCurrentMonth: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = summary.monthlyCompletionFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "monthly_progress"
    )

    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            ledgerColors.heroGradientStart,
            ledgerColors.heroGradientMid,
            ledgerColors.heroGradientEnd
        )
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("monthly_summary_banner")
            .clip(RoundedCornerShape(24.dp))
            .background(gradientBrush)
            .drawBehind {
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = size.maxDimension * 0.45f,
                    center = Offset(size.width * 0.92f, size.height * 0.12f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.05f),
                    radius = size.maxDimension * 0.34f,
                    center = Offset(size.width * 0.92f, size.height * 0.12f),
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = ledgerColors.heroGoldAccent.copy(alpha = 0.08f),
                    radius = size.maxDimension * 0.28f,
                    center = Offset(size.width * 0.08f, size.height * 1.05f)
                )
            }
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Interactive Month Switcher Bar: <  |  Month Year  |  >
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ledgerColors.heroChipBackground,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onPreviousMonth,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("month_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.cd_previous_month),
                            tint = ledgerColors.heroOnSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = ledgerColors.heroGoldAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = summary.monthLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = ledgerColors.heroOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("selected_month_label")
                        )
                    }

                    IconButton(
                        onClick = onNextMonth,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("month_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.cd_next_month),
                            tint = ledgerColors.heroOnSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Label Row + optional "Today" jump-back pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.summary_remaining_this_month),
                    style = MaterialTheme.typography.labelLarge,
                    color = ledgerColors.heroOnSurfaceMuted
                )

                AnimatedVisibility(visible = !isViewingCurrentMonth) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ledgerColors.heroGoldAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onJumpToToday)
                            .testTag("month_jump_today_button")
                    ) {
                        Text(
                            text = stringResource(R.string.month_jump_today),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color(0xFF1A1A1A),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Hero Remaining Pending EMI Amount for selected month
            Text(
                text = if (summary.totalMonthlyObligation == 0.0) {
                    stringResource(R.string.summary_no_emi_due)
                } else {
                    InrFormatter.format(summary.pendingEmiTotal)
                },
                style = if (summary.totalMonthlyObligation == 0.0) {
                    MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    MaterialTheme.typography.displaySmall
                },
                color = ledgerColors.heroOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .testTag("summary_pending_total")
            )

            // Paid vs Total monthly breakdown + progress indicator
            Spacer(modifier = Modifier.height(6.dp))
            if (summary.totalMonthlyObligation > 0.0) {
                Text(
                    text = stringResource(
                        R.string.summary_paid_this_month_format,
                        InrFormatter.format(summary.paidThisMonthEmiTotal),
                        InrFormatter.format(summary.totalMonthlyObligation)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ledgerColors.heroOnSurfaceMuted,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = ledgerColors.heroGoldAccent,
                    trackColor = Color.White.copy(alpha = 0.18f),
                    strokeCap = StrokeCap.Round
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.summary_paid_pending_line,
                        InrFormatter.format(0.0),
                        InrFormatter.format(0.0)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ledgerColors.heroOnSurfaceMuted,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Bottom 3-column metrics strip: Pending / Paid / Active
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.18f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SummaryMetricTile(
                        icon = Icons.Rounded.Schedule,
                        iconTint = ledgerColors.heroGoldAccent,
                        label = stringResource(R.string.summary_pending_label),
                        count = summary.pendingCount,
                        textColor = ledgerColors.heroOnSurface,
                        mutedColor = ledgerColors.heroOnSurfaceMuted,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("summary_pending_count")
                    )

                    VerticalMetricDivider()

                    SummaryMetricTile(
                        icon = Icons.Rounded.CheckCircle,
                        iconTint = ledgerColors.heroPaidAccent,
                        label = stringResource(R.string.summary_paid_label),
                        count = summary.paidThisMonthCount,
                        textColor = ledgerColors.heroOnSurface,
                        mutedColor = ledgerColors.heroOnSurfaceMuted,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("summary_paid_count")
                    )

                    VerticalMetricDivider()

                    SummaryMetricTile(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        iconTint = ledgerColors.heroActiveAccent,
                        label = stringResource(R.string.summary_active_label),
                        count = summary.activeLoanCount,
                        textColor = ledgerColors.heroOnSurface,
                        mutedColor = ledgerColors.heroOnSurfaceMuted,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("summary_active_count")
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricTile(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    count: Int,
    textColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = textColor
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = mutedColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VerticalMetricDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(28.dp)
            .background(Color.White.copy(alpha = 0.16f))
    )
}
