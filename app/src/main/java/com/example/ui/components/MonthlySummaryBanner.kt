package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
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
 * Top hero banner displaying the remaining EMI payable for the current calendar month,
 * along with pending, paid, and active loan counts and monthly settlement progress.
 */
@Composable
fun MonthlySummaryBanner(
    summary: MonthlySummary,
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
                // Subtle architectural arcs for atmospheric fintech depth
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
            .padding(20.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top label & active month pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.summary_remaining_this_month),
                    style = MaterialTheme.typography.labelLarge,
                    color = ledgerColors.heroOnSurfaceMuted
                )

                Surface(
                    shape = RoundedCornerShape(50),
                    color = ledgerColors.heroChipBackground
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = ledgerColors.heroGoldAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = summary.monthLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = ledgerColors.heroOnSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Hero Remaining Payable INR Amount
            Text(
                text = InrFormatter.format(summary.pendingEmiTotal),
                style = MaterialTheme.typography.displaySmall,
                color = ledgerColors.heroOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("summary_pending_total")
            )

            // Settled subtitle or monthly obligation progress
            Spacer(modifier = Modifier.height(6.dp))
            if (summary.totalMonthlyObligation > 0.0) {
                Text(
                    text = stringResource(
                        R.string.summary_paid_this_month_format,
                        InrFormatter.format(summary.paidThisMonthEmiTotal),
                        InrFormatter.format(summary.totalMonthlyObligation)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ledgerColors.heroOnSurfaceMuted
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = ledgerColors.heroGoldAccent,
                    trackColor = Color.White.copy(alpha = 0.18f),
                    strokeCap = StrokeCap.Round
                )
            } else if (summary.totalLoanCount > 0 && summary.pendingCount == 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = ledgerColors.heroGoldAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.summary_all_settled, summary.monthLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = ledgerColors.heroOnSurfaceMuted
                    )
                }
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
