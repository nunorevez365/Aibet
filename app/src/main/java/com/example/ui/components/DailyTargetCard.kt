package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.quant.DailyTargetReport
import com.example.quant.DailyTargetStatus
import com.example.ui.QuantFormatters
import com.example.ui.theme.MonoFontFamily
import com.example.ui.tr

@Composable
fun DailyTargetProgressCard(
    report: DailyTargetReport,
    modifier: Modifier = Modifier
) {
    val accent: Color = when (report.status) {
        DailyTargetStatus.TARGET_REACHED -> MaterialTheme.colorScheme.primary
        DailyTargetStatus.STOP_LOSS_HIT -> MaterialTheme.colorScheme.error
        DailyTargetStatus.IN_PROGRESS_POSITIVE -> MaterialTheme.colorScheme.primary
        DailyTargetStatus.IN_PROGRESS_RECOVERY -> MaterialTheme.colorScheme.tertiary
        DailyTargetStatus.READY -> MaterialTheme.colorScheme.secondary
    }

    val statusIcon = when (report.status) {
        DailyTargetStatus.TARGET_REACHED -> Icons.Filled.CheckCircle
        DailyTargetStatus.STOP_LOSS_HIT -> Icons.Filled.ErrorOutline
        DailyTargetStatus.IN_PROGRESS_RECOVERY -> Icons.Filled.Shield
        else -> Icons.Filled.TrendingUp
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_target_10_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = if (report.status == DailyTargetStatus.TARGET_REACHED || report.status == DailyTargetStatus.STOP_LOSS_HIT) 1.5.dp else 1.dp,
            color = accent.copy(alpha = 0.55f)
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tr("Meta Diária +10% Líquido", "Daily +10% Net Target"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = tr(report.statusBadgePt, report.statusBadgeEn),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DailyTargetMetricPill(
                    label = tr("Líquido Hoje", "Net Today"),
                    value = QuantFormatters.signedEuro(report.todayNetProfitEur),
                    accent = when {
                        report.todayNetProfitEur > 0.0 -> MaterialTheme.colorScheme.primary
                        report.todayNetProfitEur < 0.0 -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f)
                )
                DailyTargetMetricPill(
                    label = tr("Alvo (+10%)", "Target (+10%)"),
                    value = QuantFormatters.signedEuro(report.targetEur),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                DailyTargetMetricPill(
                    label = tr("Stop-Loss", "Stop-Loss"),
                    value = QuantFormatters.signedEuro(report.stopLossEur),
                    accent = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                LinearProgressIndicator(
                    progress = { report.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr(
                            "Ganhos: +${QuantFormatters.euro(report.todayWonProfitEur)} (${report.todayWonCount}) • Perdidos: -${QuantFormatters.euro(report.todayLostAmountEur)} (${report.todayLostCount})",
                            "Won: +${QuantFormatters.euro(report.todayWonProfitEur)} (${report.todayWonCount}) • Lost: -${QuantFormatters.euro(report.todayLostAmountEur)} (${report.todayLostCount})"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (report.todayPendingCount > 0) {
                        Text(
                            text = tr(" • ${report.todayPendingCount} pend.", " • ${report.todayPendingCount} pend."),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accent.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
            ) {
                Text(
                    text = tr(report.actionNotePt, report.actionNoteEn),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun DailyTargetMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
