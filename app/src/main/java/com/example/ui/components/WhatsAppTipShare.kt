package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BetSlipEntity
import com.example.quant.BetStatus
import com.example.quant.RoiSummary
import com.example.quant.SportMode
import com.example.quant.TrackedLegRecord
import com.example.ui.AppLanguage
import com.example.ui.LocalAppStrings
import com.example.ui.QuantFormatters
import com.example.ui.localizeBetText
import com.example.ui.theme.MonoFontFamily
import com.example.ui.tr
import java.util.Locale

data class WhatsAppTipDraft(
    val sport: SportMode,
    val matchId: String = "",
    val competition: String = "",
    val matchTitle: String,
    val selectionLabel: String,
    val odd: Double,
    val fairMinOdd: Double? = null,
    val probability: Double = 0.0,
    val isLive: Boolean = false,
    val liveScoreOrTime: String = "",
    val stake: Double = 0.0,
    val recommendedUnits: Double = 0.0,
    val gradeLabel: String = "",
    val note: String = "",
    val alreadySavedToHistory: Boolean = false,
    val trackedLegs: List<TrackedLegRecord> = emptyList()
)

/**
 * CompositionLocal provided by MainScreen so any Live/Pre-Live match card, Radar signal,
 * Matrix Pro Tipster card, or generated Slip can launch the WhatsApp Tip Publisher in 1 tap.
 */
val LocalWhatsAppTipPublisher = compositionLocalOf<((WhatsAppTipDraft) -> Unit)?> { null }

object WhatsAppShareHelper {

    fun sportEmoji(sport: SportMode): String = when (sport) {
        SportMode.FOOTBALL -> "⚽"
        SportMode.BASKETBALL -> "🏀"
        SportMode.TENNIS -> "🎾"
        SportMode.HOCKEY -> "🏒"
        SportMode.AMERICAN_FOOTBALL -> "🏈"
        SportMode.BASEBALL -> "⚾"
        SportMode.MMA -> "🥊"
    }

    fun formatTipMessage(
        draft: WhatsAppTipDraft,
        selectionText: String,
        odd: Double,
        stake: Double,
        noteText: String,
        language: AppLanguage
    ): String {
        val isEn = language == AppLanguage.EN
        val emoji = sportEmoji(draft.sport)
        val liveBadge = if (draft.isLive) {
            if (isEn) "🔴 *LIVE TIP*" else "🔴 *TIP AO VIVO (LIVE)*"
        } else {
            if (isEn) "🟢 *PRE-LIVE TIP*" else "🟢 *TIP PRÉ-LIVE*"
        }
        val localizedSelection = if (isEn) localizeBetText(selectionText, language) else selectionText
        val localizedTime = if (isEn) localizeBetText(draft.liveScoreOrTime, language) else draft.liveScoreOrTime
        val localizedComp = if (isEn) localizeBetText(draft.competition, language) else draft.competition
        val safeOdd = odd.coerceAtLeast(1.01)
        val fairOdd = draft.fairMinOdd ?: if (draft.probability > 0.05) {
            (1.0 / draft.probability.coerceIn(0.05, 0.99)).coerceIn(1.02, 50.0)
        } else null

        return buildString {
            appendLine("$liveBadge  $emoji")
            if (localizedComp.isNotBlank()) {
                val timePart = if (localizedTime.isNotBlank()) " • $localizedTime" else ""
                appendLine("🏟️ $localizedComp$timePart")
            } else if (localizedTime.isNotBlank()) {
                appendLine("⏱️ $localizedTime")
            }
            appendLine("⚔️ *${draft.matchTitle}*")
            appendLine()
            val pickHeader = if (isEn) "🎯 *Pick:*" else "🎯 *Entrada:*"
            if (localizedSelection.contains("\n")) {
                appendLine(pickHeader)
                appendLine(localizedSelection.trim())
            } else {
                appendLine("$pickHeader $localizedSelection")
            }
            val oddLine = buildString {
                append(if (isEn) "💰 *Odd:* @" else "💰 *Odd:* @")
                append(QuantFormatters.odd(safeOdd))
                if (draft.probability > 0.0) {
                    append("  |  ")
                    append(if (isEn) "*Prob:* " else "*Prob:* ")
                    append(QuantFormatters.percent(draft.probability))
                }
            }
            appendLine(oddLine)
            if (fairOdd != null) {
                appendLine(
                    if (isEn) "🛡️ *Min. Fair Odd:* ≥@${QuantFormatters.odd(fairOdd)}"
                    else "🛡️ *Odd Justa Mín:* ≥@${QuantFormatters.odd(fairOdd)}"
                )
            }
            val stakePart = if (stake > 0.0) QuantFormatters.euro(stake) else null
            val unitsPart = if (draft.recommendedUnits > 0.0) {
                String.format(Locale.US, "%.1fu", draft.recommendedUnits)
            } else null
            if (stakePart != null || unitsPart != null) {
                val combined = listOfNotNull(unitsPart, stakePart).joinToString(" • ")
                appendLine(if (isEn) "📊 *Stake:* $combined" else "📊 *Stake:* $combined")
            }
            if (draft.gradeLabel.isNotBlank()) {
                appendLine(
                    if (isEn) "⭐ *Grade:* ${localizeBetText(draft.gradeLabel, language)}"
                    else "⭐ *Grau:* ${draft.gradeLabel}"
                )
            }
            if (noteText.isNotBlank()) {
                appendLine()
                appendLine(if (isEn) "📝 *Note:* ${noteText.trim()}" else "📝 *Nota:* ${noteText.trim()}")
            }
            appendLine()
            append(if (isEn) "⚡ _Sent via BetQuant AI_" else "⚡ _Enviado via BetQuant AI_")
        }
    }

    fun formatResultMessage(
        slip: BetSlipEntity,
        language: AppLanguage
    ): String {
        val isEn = language == AppLanguage.EN
        val status = BetStatus.fromDb(slip.status)
        val titleLoc = if (isEn) localizeBetText(slip.title, language) else slip.title
        val selLoc = if (isEn) localizeBetText(slip.selectionsSummary, language) else slip.selectionsSummary
        val reportLoc = if (isEn) localizeBetText(slip.settlementReport, language) else slip.settlementReport

        val header = when (status) {
            BetStatus.WON -> if (isEn) "✅ *GREEN! • TIP WON*" else "✅ *GREEN! • TIP GANHA*"
            BetStatus.LOST -> if (isEn) "❌ *RED • TIP LOST*" else "❌ *RED • TIP PERDIDA*"
            BetStatus.PENDING -> if (isEn) "⏳ *TIP IN PLAY / PENDING*" else "⏳ *TIP EM CURSO / PENDENTE*"
        }

        return buildString {
            appendLine(header)
            appendLine("📌 *$titleLoc*")
            if (selLoc.isNotBlank()) {
                appendLine(selLoc.trim())
            }
            appendLine()
            appendLine(
                "💰 *Odd:* @${QuantFormatters.odd(slip.combinedOdd)}  |  *Stake:* ${QuantFormatters.euro(slip.stake)}"
            )
            when (status) {
                BetStatus.WON -> {
                    val returnTotal = if (slip.isFreebet) slip.netProfit else slip.stake + slip.netProfit
                    appendLine(
                        if (isEn) "📈 *Net Profit:* ${QuantFormatters.signedEuro(slip.netProfit)} (Return ${QuantFormatters.euro(returnTotal)})"
                        else "📈 *Lucro Líquido:* ${QuantFormatters.signedEuro(slip.netProfit)} (Retorno ${QuantFormatters.euro(returnTotal)})"
                    )
                }
                BetStatus.LOST -> {
                    appendLine(
                        if (isEn) "📉 *Result:* ${QuantFormatters.signedEuro(slip.netProfit)}"
                        else "📉 *Resultado:* ${QuantFormatters.signedEuro(slip.netProfit)}"
                    )
                }
                BetStatus.PENDING -> {
                    val estProfit = slip.stake * (slip.combinedOdd - 1.0)
                    appendLine(
                        if (isEn) "🎯 *Potential Profit:* +${QuantFormatters.euro(estProfit)}"
                        else "🎯 *Lucro Potencial:* +${QuantFormatters.euro(estProfit)}"
                    )
                }
            }
            if (reportLoc.isNotBlank()) {
                appendLine(
                    if (isEn) "📊 *Score Check:* $reportLoc"
                    else "📊 *Verificação:* $reportLoc"
                )
            }
            appendLine()
            append(
                when (status) {
                    BetStatus.WON -> if (isEn) "🔥 _Full transparency • BetQuant AI_" else "🔥 _Transparência total • BetQuant AI_"
                    BetStatus.LOST -> if (isEn) "🛡️ _Full transparency • Bankroll discipline always!_" else "🛡️ _Transparência total • Gestão de banca sempre!_"
                    BetStatus.PENDING -> if (isEn) "⚡ _Tracked live via BetQuant AI_" else "⚡ _Acompanhado via BetQuant AI_"
                }
            )
        }
    }

    fun formatRoiSummaryMessage(
        roiSummary: RoiSummary,
        slips: List<BetSlipEntity>,
        language: AppLanguage
    ): String {
        val isEn = language == AppLanguage.EN
        val recentSettled = slips
            .filter { BetStatus.fromDb(it.status) != BetStatus.PENDING }
            .take(6)

        return buildString {
            appendLine(
                if (isEn) "📊 *TRANSPARENT RESULTS REPORT • BetQuant AI*"
                else "📊 *BALANÇO TRANSPARENTE DE TIPS • BetQuant AI*"
            )
            appendLine()
            appendLine(
                if (isEn) "✅ *Greens:* ${roiSummary.wonCount}   |   ❌ *Reds:* ${roiSummary.lostCount}   |   ⏳ *Pending:* ${roiSummary.pendingCount}"
                else "✅ *Greens:* ${roiSummary.wonCount}   |   ❌ *Reds:* ${roiSummary.lostCount}   |   ⏳ *Pendentes:* ${roiSummary.pendingCount}"
            )
            appendLine(
                "🎯 *Win Rate:* ${QuantFormatters.percentDirect(roiSummary.winRatePercent)}   |   *ROI:* ${QuantFormatters.signedPercentDirect(roiSummary.roiPercent)}"
            )
            appendLine(
                if (isEn) "💰 *Net Profit:* ${QuantFormatters.signedEuro(roiSummary.totalNetProfit)}"
                else "💰 *Lucro Líquido:* ${QuantFormatters.signedEuro(roiSummary.totalNetProfit)}"
            )
            if (recentSettled.isNotEmpty()) {
                appendLine()
                appendLine(if (isEn) "*Latest Settled Tips:*" else "*Últimas Tips Fechadas:*")
                recentSettled.forEach { slip ->
                    val st = BetStatus.fromDb(slip.status)
                    val icon = if (st == BetStatus.WON) "✅" else "❌"
                    val title = if (isEn) localizeBetText(slip.title, language) else slip.title
                    appendLine("$icon $title (@${QuantFormatters.odd(slip.combinedOdd)}) → ${QuantFormatters.signedEuro(slip.netProfit)}")
                }
            }
            appendLine()
            append(
                if (isEn) "🛡️ _All Greens & Reds tracked transparently via BetQuant AI_"
                else "🛡️ _Todos os Greens e Reds registados com transparência no BetQuant AI_"
            )
        }
    }

    fun shareToWhatsApp(context: Context, text: String, chooserTitle: String) {
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val packagesToTry = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in packagesToTry) {
            try {
                val waIntent = Intent(baseIntent).apply { setPackage(pkg) }
                context.startActivity(waIntent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try next package or fallback chooser
            } catch (_: Throwable) {
                // Fallback to system share sheet
            }
        }
        try {
            val chooser = Intent.createChooser(baseIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Throwable) {
            // No share target available on device
        }
    }
}

@Composable
fun WhatsAppTipPublishDialog(
    draft: WhatsAppTipDraft,
    defaultRiskStake: Double = 3.0,
    riskHintLabel: String = "",
    onDismiss: () -> Unit,
    onSaveTipToHistory: (
        draft: WhatsAppTipDraft,
        selectionText: String,
        odd: Double,
        stake: Double,
        noteText: String
    ) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val language = LocalAppStrings.current.language

    val resolvedInitialStake = remember(draft, defaultRiskStake) {
        if (draft.stake > 0.0) draft.stake else defaultRiskStake.coerceAtLeast(0.5)
    }

    var selectionInput by remember(draft) { mutableStateOf(draft.selectionLabel) }
    var oddInput by remember(draft) {
        mutableStateOf(String.format(Locale.US, "%.2f", draft.odd.coerceAtLeast(1.01)))
    }
    var stakeInput by remember(draft, resolvedInitialStake) {
        mutableStateOf(String.format(Locale.US, "%.2f", resolvedInitialStake))
    }
    var noteInput by remember(draft) { mutableStateOf(draft.note) }
    var saveToRoi by remember(draft) { mutableStateOf(!draft.alreadySavedToHistory) }
    var copiedFeedback by remember(draft) { mutableStateOf(false) }

    val parsedOdd = oddInput.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(1.01) ?: draft.odd.coerceAtLeast(1.01)
    val parsedStake = stakeInput.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.5) ?: resolvedInitialStake

    val previewMessage = remember(draft, selectionInput, parsedOdd, parsedStake, noteInput, language) {
        WhatsAppShareHelper.formatTipMessage(
            draft = draft,
            selectionText = selectionInput.ifBlank { draft.selectionLabel },
            odd = parsedOdd,
            stake = parsedStake,
            noteText = noteInput,
            language = language
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Share,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tr("Publicar Tip no WhatsApp", "Publish Tip to WhatsApp"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (draft.isLive) {
                        tr("🔴 Em Direto (Live) • Pronto para o teu grupo", "🔴 Live Match • Ready for your group")
                    } else {
                        tr("🟢 Pré-Live • Pronto para o teu grupo", "🟢 Pre-Live • Ready for your group")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (draft.isLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = selectionInput,
                    onValueChange = { selectionInput = it },
                    label = { Text(tr("Entrada / Mercado", "Pick / Market")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_tip_selection_input"),
                    maxLines = 4
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = oddInput,
                        onValueChange = { if (it.length <= 7) oddInput = it },
                        label = { Text(tr("Odd", "Odd")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("whatsapp_tip_odd_input")
                    )
                    OutlinedTextField(
                        value = stakeInput,
                        onValueChange = { if (it.length <= 8) stakeInput = it },
                        label = { Text(tr("Stake (€)", "Stake (€)")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("whatsapp_tip_stake_input")
                    )
                }

                if (riskHintLabel.isNotBlank()) {
                    Text(
                        text = riskHintLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text(tr("Comentário para o grupo (opcional)", "Group note (optional)")) },
                    placeholder = { Text(tr("Ex: Gestão 1u, entrar agora na Betclic", "E.g. 1u stake, enter live now")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_tip_note_input")
                )

                // Checkbox: save into ROI History so user can copy GREEN / RED later!
                Surface(
                    onClick = { saveToRoi = !saveToRoi },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_tip_save_roi_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = saveToRoi,
                            onCheckedChange = { saveToRoi = it },
                            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = tr(
                                "Guardar no ROI para copiar o resultado (GREEN/RED) depois",
                                "Save to ROI to copy the GREEN/RED result afterwards"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Formatted WhatsApp Message Preview
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = tr("Pré-visualização WhatsApp:", "WhatsApp Preview:"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = previewMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(previewMessage))
                            if (saveToRoi) {
                                onSaveTipToHistory(
                                    draft,
                                    selectionInput.ifBlank { draft.selectionLabel },
                                    parsedOdd,
                                    parsedStake,
                                    noteInput
                                )
                            }
                            copiedFeedback = true
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("whatsapp_tip_copy_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (copiedFeedback) Icons.Filled.Check else Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = tr("Copiar", "Copy"),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            if (saveToRoi) {
                                onSaveTipToHistory(
                                    draft,
                                    selectionInput.ifBlank { draft.selectionLabel },
                                    parsedOdd,
                                    parsedStake,
                                    noteInput
                                )
                            }
                            WhatsAppShareHelper.shareToWhatsApp(
                                context = context,
                                text = previewMessage,
                                chooserTitle = if (language == AppLanguage.EN) "Share Tip on WhatsApp" else "Partilhar Tip no WhatsApp"
                            )
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1.35f)
                            .heightIn(min = 48.dp)
                            .testTag("whatsapp_tip_send_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "WhatsApp",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("whatsapp_tip_cancel_button")
                ) {
                    Text(text = tr("Fechar", "Close"))
                }
            }
        }
    )
}
