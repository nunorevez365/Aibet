package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BetSlipEntity
import com.example.quant.AdaptiveLearningProfile
import com.example.quant.BetStatus
import com.example.quant.RoiSummary
import com.example.ui.AppLanguage
import com.example.ui.HistoryFilter
import com.example.ui.LocalAppStrings
import com.example.ui.QuantFormatters
import com.example.ui.loc
import com.example.ui.theme.MonoFontFamily
import com.example.ui.tr
import kotlinx.coroutines.delay

@Composable
fun HistoryRoiTab(
    slips: List<BetSlipEntity>,
    roiSummary: RoiSummary,
    adaptiveProfile: AdaptiveLearningProfile = AdaptiveLearningProfile.DEFAULT,
    isAutoSettling: Boolean = false,
    lastAutoSettleMessage: String? = null,
    activeFilter: HistoryFilter,
    onAutoSettleNow: () -> Unit = {},
    onFilterChange: (HistoryFilter) -> Unit,
    onMarkOutcome: (BetSlipEntity, BetStatus) -> Unit,
    onDeleteSlip: (Long) -> Unit
) {
    val filteredSlips = slips.filter { slip ->
        val status = BetStatus.fromDb(slip.status)
        when (activeFilter) {
            HistoryFilter.ALL -> true
            HistoryFilter.PENDING -> status == BetStatus.PENDING
            HistoryFilter.WON -> status == BetStatus.WON
            HistoryFilter.LOST -> status == BetStatus.LOST
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "roi_dashboard") {
            RoiPerformanceCard(roiSummary = roiSummary, slips = slips)
        }

        item(key = "adaptive_auto_settle_card") {
            AutoSettleAndAdaptiveAiCard(
                pendingCount = roiSummary.pendingCount,
                adaptiveProfile = adaptiveProfile,
                isAutoSettling = isAutoSettling,
                lastAutoSettleMessage = lastAutoSettleMessage,
                onAutoSettleNow = onAutoSettleNow
            )
        }

        item(key = "filter_chips") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HistoryFilter.entries.forEach { filter ->
                    val filterLabel = when (filter) {
                        HistoryFilter.ALL -> tr("Todos", "All")
                        HistoryFilter.PENDING -> tr("Pendentes", "Pending")
                        HistoryFilter.WON -> tr("Ganhos", "Won")
                        HistoryFilter.LOST -> tr("Perdidos", "Lost")
                    }
                    val isSelected = activeFilter == filter
                    Surface(
                        onClick = { onFilterChange(filter) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("history_filter_${filter.name.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = filterLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (filteredSlips.isEmpty()) {
            item(key = "empty_history") {
                EmptyHistoryCard(isFiltered = slips.isNotEmpty())
            }
        } else {
            items(filteredSlips, key = { it.id }) { slip ->
                SavedSlipHistoryCard(
                    slip = slip,
                    onMarkOutcome = { status -> onMarkOutcome(slip, status) },
                    onDelete = { onDeleteSlip(slip.id) }
                )
            }
        }
    }
}

@Composable
private fun RoiPerformanceCard(
    roiSummary: RoiSummary,
    slips: List<BetSlipEntity>
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val language = LocalAppStrings.current.language
    var copiedBalance by remember { mutableStateOf(false) }

    LaunchedEffect(copiedBalance) {
        if (copiedBalance) {
            delay(2_200L)
            copiedBalance = false
        }
    }
    val profitColor = if (roiSummary.totalNetProfit >= 0.0) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }
    val zeroLineColor = MaterialTheme.colorScheme.outline

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Lucro Líquido Acumulado", "Cumulative Net Profit"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = QuantFormatters.signedEuro(roiSummary.totalNetProfit),
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = profitColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (roiSummary.roiPercent >= 0.0) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = tr("ROI Real", "Real ROI"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = QuantFormatters.signedPercentDirect(roiSummary.roiPercent),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = profitColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Custom Canvas Equity Curve
            if (roiSummary.equityCurvePoints.size >= 2) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                ) {
                    val pts = roiSummary.equityCurvePoints
                    val minVal = (pts.minOrNull() ?: 0.0).coerceAtMost(0.0)
                    val maxVal = (pts.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                    val range = (maxVal - minVal).coerceAtLeast(1.0)

                    val zeroY = (size.height - ((0.0 - minVal) / range) * size.height).toFloat()
                    drawLine(
                        color = zeroLineColor,
                        start = Offset(0f, zeroY),
                        end = Offset(size.width, zeroY),
                        strokeWidth = 1.dp.toPx()
                    )

                    val stepX = size.width / (pts.size - 1).coerceAtLeast(1)
                    val linePath = Path()
                    val fillPath = Path()

                    pts.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val y = (size.height - ((v - minVal) / range) * (size.height - 12.dp.toPx()) - 6.dp.toPx()).toFloat()
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, zeroY)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                        if (idx == pts.lastIndex) {
                            fillPath.lineTo(x, zeroY)
                            fillPath.close()
                        }
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(profitColor.copy(alpha = 0.28f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = profitColor,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoiStatChip(
                    label = "Win Rate",
                    value = QuantFormatters.percentDirect(roiSummary.winRatePercent),
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                RoiStatChip(
                    label = tr("G / P / Pend", "W / L / Pend"),
                    value = "${roiSummary.wonCount}/${roiSummary.lostCount}/${roiSummary.pendingCount}",
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                RoiStatChip(
                    label = "Freebet → Real",
                    value = QuantFormatters.signedEuro(roiSummary.freebetNetProfit),
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }

            if (roiSummary.totalSlips > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val summaryText = WhatsAppShareHelper.formatRoiSummaryMessage(
                                roiSummary = roiSummary,
                                slips = slips,
                                language = language
                            )
                            clipboard.setText(AnnotatedString(summaryText))
                            copiedBalance = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("roi_copy_balance_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (copiedBalance) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Icon(
                            imageVector = if (copiedBalance) Icons.Filled.Check else Icons.Filled.ContentCopy,
                            contentDescription = null,
                            tint = if (copiedBalance) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (copiedBalance) tr("Copiado!", "Copied!") else tr("Copiar Balanço", "Copy Report"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (copiedBalance) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            val summaryText = WhatsAppShareHelper.formatRoiSummaryMessage(
                                roiSummary = roiSummary,
                                slips = slips,
                                language = language
                            )
                            WhatsAppShareHelper.shareToWhatsApp(
                                context = context,
                                text = summaryText,
                                chooserTitle = if (language == AppLanguage.EN) "Share ROI Report on WhatsApp" else "Partilhar Balanço no WhatsApp"
                            )
                        },
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 48.dp)
                            .testTag("roi_share_whatsapp_balance_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = tr("WhatsApp Balanço", "WhatsApp Report"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoiStatChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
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
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SavedSlipHistoryCard(
    slip: BetSlipEntity,
    onMarkOutcome: (BetStatus) -> Unit,
    onDelete: () -> Unit
) {
    val status = BetStatus.fromDb(slip.status)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val language = LocalAppStrings.current.language
    var copiedResult by remember(slip.id, slip.status) { mutableStateOf(false) }

    LaunchedEffect(copiedResult) {
        if (copiedResult) {
            delay(2_200L)
            copiedResult = false
        }
    }

    val statusColor = when (status) {
        BetStatus.WON -> MaterialTheme.colorScheme.primary
        BetStatus.LOST -> MaterialTheme.colorScheme.error
        BetStatus.PENDING -> MaterialTheme.colorScheme.tertiary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_slip_card_${slip.id}"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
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
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.16f)
                        ) {
                            val statusText = when (status) {
                                BetStatus.WON -> tr("GANHO", "WON")
                                BetStatus.LOST -> tr("PERDIDO", "LOST")
                                BetStatus.PENDING -> tr("PENDENTE", "PENDING")
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (slip.autoSettled) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "AUTO CHECK",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${loc(slip.cycleLabel)} • ${QuantFormatters.timestampWet(slip.createdAtMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = loc(slip.title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_slip_${slip.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = tr("Remover boletim", "Delete slip"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
            ) {
                Text(
                    text = loc(slip.selectionsSummary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                )
            }

            if (slip.settlementReport.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = statusColor.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = tr("Verificação Automática:", "Automatic Verification:"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                        Text(
                            text = loc(slip.settlementReport),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Odd @ ${QuantFormatters.odd(slip.combinedOdd)} • Stake ${QuantFormatters.euro(slip.stake)} (${if (slip.isFreebet) "Freebet" else "Real"})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = QuantFormatters.signedEuro(slip.netProfit),
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                    maxLines = 1,
                    softWrap = false
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Tactile 48dp Outcome Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutcomeActionPill(
                    label = tr("Ganho", "Won"),
                    selected = status == BetStatus.WON,
                    accent = MaterialTheme.colorScheme.primary,
                    icon = Icons.Filled.CheckCircle,
                    onClick = { onMarkOutcome(BetStatus.WON) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mark_won_${slip.id}")
                )
                OutcomeActionPill(
                    label = tr("Perdido", "Lost"),
                    selected = status == BetStatus.LOST,
                    accent = MaterialTheme.colorScheme.error,
                    icon = Icons.Filled.Cancel,
                    onClick = { onMarkOutcome(BetStatus.LOST) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mark_lost_${slip.id}")
                )
                OutcomeActionPill(
                    label = tr("Pendente", "Pending"),
                    selected = status == BetStatus.PENDING,
                    accent = MaterialTheme.colorScheme.tertiary,
                    icon = Icons.Filled.HourglassEmpty,
                    onClick = { onMarkOutcome(BetStatus.PENDING) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mark_pending_${slip.id}")
                )
            }

            // 1-Tap Copy & WhatsApp Result (GREEN ✅ / RED ❌ / Pending ⏳)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val copyLabel = when {
                    copiedResult -> tr("Resultado Copiado!", "Result Copied!")
                    status == BetStatus.WON -> tr("Copiar GREEN", "Copy GREEN")
                    status == BetStatus.LOST -> tr("Copiar RED", "Copy RED")
                    else -> tr("Copiar Tip", "Copy Tip")
                }
                val waLabel = when (status) {
                    BetStatus.WON -> tr("WhatsApp GREEN", "WhatsApp GREEN")
                    BetStatus.LOST -> tr("WhatsApp RED", "WhatsApp RED")
                    BetStatus.PENDING -> tr("WhatsApp Tip", "WhatsApp Tip")
                }

                OutlinedButton(
                    onClick = {
                        val msg = WhatsAppShareHelper.formatResultMessage(slip, language)
                        clipboard.setText(AnnotatedString(msg))
                        copiedResult = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("copy_result_slip_${slip.id}"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (copiedResult) MaterialTheme.colorScheme.primary else statusColor.copy(alpha = 0.65f)
                    )
                ) {
                    Icon(
                        imageVector = if (copiedResult) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = null,
                        tint = if (copiedResult) MaterialTheme.colorScheme.primary else statusColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = copyLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (copiedResult) MaterialTheme.colorScheme.primary else statusColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = {
                        val msg = WhatsAppShareHelper.formatResultMessage(slip, language)
                        WhatsAppShareHelper.shareToWhatsApp(
                            context = context,
                            text = msg,
                            chooserTitle = if (language == AppLanguage.EN) "Share Result on WhatsApp" else "Partilhar Resultado no WhatsApp"
                        )
                    },
                    modifier = Modifier
                        .weight(1.05f)
                        .heightIn(min = 48.dp)
                        .testTag("whatsapp_result_slip_${slip.id}"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = statusColor,
                        contentColor = if (status == BetStatus.LOST) {
                            MaterialTheme.colorScheme.onError
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = waLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun OutcomeActionPill(
    label: String,
    selected: Boolean,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        color = if (selected) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyHistoryCard(isFiltered: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Analytics,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = if (isFiltered) {
                    tr("Sem boletins neste filtro", "No slips in this filter")
                } else {
                    tr("Sem boletins registados", "No saved slips yet")
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (isFiltered) {
                    tr(
                        "Altera o filtro acima para visualizar outros estados registados.",
                        "Change the filter above to view other recorded statuses."
                    )
                } else {
                    tr(
                        "Guarda qualquer boletim gerado para acompanhar o teu ROI real, taxa de acerto e evolução da banca.",
                        "Save any generated slip to track your real ROI, win rate, and bankroll curve."
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AutoSettleAndAdaptiveAiCard(
    pendingCount: Int,
    adaptiveProfile: AdaptiveLearningProfile,
    isAutoSettling: Boolean,
    lastAutoSettleMessage: String?,
    onAutoSettleNow: () -> Unit
) {
    val isDefensive = adaptiveProfile.modeBadge == "AUTO-DEFESA"
    val isValueHunter = adaptiveProfile.modeBadge == "VALOR +EV"
    val accent = when {
        isDefensive -> MaterialTheme.colorScheme.tertiary
        isValueHunter -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_adaptive_ai_card"),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = tr("IA Auto-Adaptativa & Verificação", "Self-Adaptive AI & Verification"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = loc(adaptiveProfile.modeLabel),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = loc(adaptiveProfile.modeBadge),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = loc(adaptiveProfile.autoAdaptationSummary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoiStatChip(
                    label = tr("Faixa Odd IA", "AI Odd Range"),
                    value = "@${QuantFormatters.odd(adaptiveProfile.minOddMargin)}–${QuantFormatters.odd(adaptiveProfile.maxSelectionOdd)}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                RoiStatChip(
                    label = tr("Edge +EV Mín.", "Min. +EV Edge"),
                    value = "+${String.format(java.util.Locale.US, "%.1f%%", adaptiveProfile.minEdgeThreshold * 100.0)}",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                RoiStatChip(
                    label = tr("Pausa Merc.", "Cooldowns"),
                    value = "${adaptiveProfile.blockedMarketFamilies.size}",
                    accent = if (adaptiveProfile.blockedMarketFamilies.isNotEmpty()) MaterialTheme.colorScheme.error else accent,
                    modifier = Modifier.weight(1f)
                )
            }

            if (adaptiveProfile.marketStats.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(adaptiveProfile.marketStats) { stat ->
                        val isBlocked = adaptiveProfile.blockedMarketFamilies.contains(stat.familyCode)
                        val chipColor = when {
                            isBlocked -> MaterialTheme.colorScheme.error
                            stat.winRate >= 0.62 -> MaterialTheme.colorScheme.primary
                            stat.winRate < 0.45 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.tertiary
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = chipColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, chipColor.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = (if (isBlocked) "⏸ " else "") + "${loc(stat.displayLabel)}: ${stat.won}/${stat.total} (${(stat.winRate * 100).toInt()}%)",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = chipColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onAutoSettleNow,
                enabled = !isAutoSettling,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("history_auto_settle_espn_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (isAutoSettling) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tr("A verificar resultados oficiais…", "Checking official results…"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (pendingCount > 0) {
                            tr("Verificar $pendingCount Boletim(ns) Agora", "Check $pendingCount Slip(s) Now")
                        } else {
                            tr("Verificar Resultados Agora", "Check Results Now")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!lastAutoSettleMessage.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = loc(lastAutoSettleMessage),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
