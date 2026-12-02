package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.QuantFormatters
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.runtime.compositionLocalOf
import com.example.ui.LocalAppStrings
import com.example.ui.tr

/**
 * Optional callback provided only when the current user is logged in as ADMIN.
 * Publishes any generated slip directly to VIP apps + Telegram Channel in 1 tap.
 */
val LocalAdminSlipPublisher = compositionLocalOf<((title: String, selections: String, combinedOdd: Double, confidence: String) -> Unit)?> { null }

/**
 * Anti-Juice Ticket Quality Strip + 1-Tap Copy for Betclic.pt + Save Slip + Admin VIP/Telegram actions.
 * Reusable across Football, Basketball, Tennis, and Pro Sports (NHL/NFL/MLB/UFC) slips.
 */
@Composable
fun BetclicTicketFooterActions(
    title: String,
    combinedOdd: Double,
    combinedTrueProb: Double,
    edgePercent: Double,
    stake: Double,
    legSummaries: List<String>,
    accentColor: Color,
    isSaved: Boolean,
    saveEnabled: Boolean,
    saveTestTag: String,
    copyTestTag: String,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val appStrings = LocalAppStrings.current
    val adminPublisher = LocalAdminSlipPublisher.current
    val whatsAppPublisher = LocalWhatsAppTipPublisher.current
    var justCopied by remember(title, combinedOdd) { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(2_200L)
            justCopied = false
        }
    }

    val safeProb = combinedTrueProb.coerceIn(0.01, 0.99)
    val fairMinOdd = (1.0 / safeProb).coerceIn(1.02, 99.0)
    val qualityLabel = when {
        edgePercent >= 2.0 -> tr("VALOR +EV", "+EV VALUE")
        combinedTrueProb >= 0.48 && edgePercent >= -2.5 -> tr("BASE FORTE", "STRONG BASE")
        edgePercent >= -5.0 -> tr("EQUILIBRADO", "BALANCED")
        else -> tr("MARGEM ALTA", "HIGH MARGIN")
    }
    val qualityColor = when {
        edgePercent >= 2.0 -> MaterialTheme.colorScheme.primary
        combinedTrueProb >= 0.48 && edgePercent >= -2.5 -> MaterialTheme.colorScheme.secondary
        edgePercent >= -5.0 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Anti-Juice Quality Bar: compares Fair Min Odd vs Betclic Combined Odd
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, qualityColor.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = qualityColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Prob: ${QuantFormatters.percent(combinedTrueProb)} • Edge ${QuantFormatters.signedPercentDirect(edgePercent)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = qualityColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = qualityLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = qualityColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = tr(
                        "Odd Justa Mín: @${QuantFormatters.odd(fairMinOdd)} vs Ticket @${QuantFormatters.odd(combinedOdd)} (só apostar na Betclic ≥ @${QuantFormatters.odd(fairMinOdd)})",
                        "Min. Fair Odd: @${QuantFormatters.odd(fairMinOdd)} vs Ticket @${QuantFormatters.odd(combinedOdd)} (only bet at ≥ @${QuantFormatters.odd(fairMinOdd)})"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Action Row: Copy Betclic Ticket + Save Slip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val text = buildString {
                        appendLine("BetQuant AI • $title")
                        appendLine("Stake: ${QuantFormatters.euro(stake)} | Odd @${QuantFormatters.odd(combinedOdd)} | Prob: ${QuantFormatters.percent(combinedTrueProb)}")
                        legSummaries.forEachIndexed { idx, leg ->
                            appendLine("${idx + 1}. $leg")
                        }
                        append("Odd justa mínima Betclic: ≥@${QuantFormatters.odd(fairMinOdd)}")
                    }
                    clipboard.setText(AnnotatedString(text))
                    justCopied = true
                },
                enabled = legSummaries.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag(copyTestTag),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                border = BorderStroke(
                    1.dp,
                    if (justCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Icon(
                    imageVector = if (justCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                    contentDescription = null,
                    tint = if (justCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (justCopied) appStrings.copied else appStrings.copyCode,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (justCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Button(
                onClick = onSave,
                enabled = !isSaved && saveEnabled,
                modifier = Modifier
                    .weight(1.35f)
                    .heightIn(min = 48.dp)
                    .testTag(saveTestTag),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSaved) MaterialTheme.colorScheme.surfaceContainerHighest else accentColor,
                    contentColor = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    disabledContentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    imageVector = if (isSaved) Icons.Filled.CheckCircle else Icons.Filled.BookmarkBorder,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isSaved) tr("Guardado", "Saved") else tr("Guardar Boletim", "Save Slip"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (whatsAppPublisher != null && legSummaries.isNotEmpty()) {
            OutlinedButton(
                onClick = {
                    val selectionsText = legSummaries.mapIndexed { idx, leg -> "${idx + 1}. $leg" }.joinToString("\n")
                    val inferredSport = when {
                        title.contains("Basquet", ignoreCase = true) || title.contains("NBA", ignoreCase = true) -> com.example.quant.SportMode.BASKETBALL
                        title.contains("Ténis", ignoreCase = true) || title.contains("Tennis", ignoreCase = true) -> com.example.quant.SportMode.TENNIS
                        title.contains("NHL", ignoreCase = true) || title.contains("Hóquei", ignoreCase = true) -> com.example.quant.SportMode.HOCKEY
                        title.contains("NFL", ignoreCase = true) -> com.example.quant.SportMode.AMERICAN_FOOTBALL
                        title.contains("MLB", ignoreCase = true) -> com.example.quant.SportMode.BASEBALL
                        title.contains("UFC", ignoreCase = true) || title.contains("MMA", ignoreCase = true) -> com.example.quant.SportMode.MMA
                        else -> com.example.quant.SportMode.FOOTBALL
                    }
                    whatsAppPublisher(
                        WhatsAppTipDraft(
                            sport = inferredSport,
                            matchTitle = title,
                            selectionLabel = selectionsText,
                            odd = combinedOdd,
                            fairMinOdd = fairMinOdd,
                            probability = combinedTrueProb,
                            isLive = false,
                            stake = stake,
                            gradeLabel = qualityLabel,
                            alreadySavedToHistory = isSaved
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("${copyTestTag}_whatsapp"),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tr("Publicar Tip no WhatsApp", "Publish Tip to WhatsApp"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (adminPublisher != null && legSummaries.isNotEmpty()) {
            OutlinedButton(
                onClick = {
                    val selectionsText = legSummaries.mapIndexed { idx, leg -> "${idx + 1}. $leg" }.joinToString("\n")
                    adminPublisher(title, selectionsText, combinedOdd, "$qualityLabel (${QuantFormatters.percent(combinedTrueProb)})")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f),
                    contentColor = MaterialTheme.colorScheme.secondary
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = appStrings.publishSlipToVipTelegram,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}
