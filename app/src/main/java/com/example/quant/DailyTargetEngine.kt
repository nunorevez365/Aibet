package com.example.quant

import com.example.data.BetSlipEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.round

enum class DailyTargetStatus {
    READY,
    IN_PROGRESS_POSITIVE,
    IN_PROGRESS_RECOVERY,
    TARGET_REACHED,
    STOP_LOSS_HIT
}

/**
 * Real, honest daily net P&L tracker (counting BOTH wins and losses settled today)
 * with disciplined Stop-Win (+10% bankroll) and Stop-Loss (-15% bankroll) governance.
 */
data class DailyTargetReport(
    val todayDateIso: String = "",
    val bankrollEur: Double = QuantEngine.DEFAULT_BANKROLL_EUR,
    val targetPercent: Double = 10.0,
    val stopLossPercent: Double = 15.0,
    val targetEur: Double = 1.00,
    val stopLossEur: Double = -1.50,
    val todayWonCount: Int = 0,
    val todayLostCount: Int = 0,
    val todayPendingCount: Int = 0,
    val todayWonProfitEur: Double = 0.0,
    val todayLostAmountEur: Double = 0.0,
    val todayNetProfitEur: Double = 0.0,
    val todayNetPercent: Double = 0.0,
    val remainingToTargetEur: Double = 1.00,
    val progressFraction: Float = 0f,
    val status: DailyTargetStatus = DailyTargetStatus.READY,
    val statusBadgePt: String = "META +10%",
    val statusBadgeEn: String = "TARGET +10%",
    val actionNotePt: String = "",
    val actionNoteEn: String = ""
) {
    val todaySettledCount: Int get() = todayWonCount + todayLostCount
}

object DailyTargetEngine {

    const val DEFAULT_DAILY_TARGET_PERCENT = 10.0
    const val DEFAULT_DAILY_STOP_LOSS_PERCENT = 15.0

    private val lisbonTz: TimeZone = TimeZone.getTimeZone("Europe/Lisbon")

    fun todayLisbonIso(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = lisbonTz
        return sdf.format(Date(nowMillis))
    }

    fun evaluateToday(
        allSlips: List<BetSlipEntity>,
        bankrollEur: Double,
        targetPercent: Double = DEFAULT_DAILY_TARGET_PERCENT,
        stopLossPercent: Double = DEFAULT_DAILY_STOP_LOSS_PERCENT,
        todayIsoOverride: String? = null
    ): DailyTargetReport {
        val safeBankroll = bankrollEur.coerceAtLeast(1.0)
        val safeTargetPct = targetPercent.coerceIn(2.0, 50.0)
        val safeStopLossPct = stopLossPercent.coerceIn(5.0, 50.0)
        val targetEur = round2(safeBankroll * (safeTargetPct / 100.0))
        val stopLossEur = round2(-(safeBankroll * (safeStopLossPct / 100.0)))
        val todayIso = todayIsoOverride?.takeIf { it.length == 10 } ?: todayLisbonIso()

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = lisbonTz }
        val todaySlips = allSlips.filter { slip ->
            val createdIso = sdf.format(Date(slip.createdAtMillis))
            createdIso == todayIso || slip.cycleLabel.contains(todayIso)
        }

        var wonCount = 0
        var lostCount = 0
        var pendingCount = 0
        var wonProfit = 0.0
        var lostAmount = 0.0
        var netProfit = 0.0

        for (slip in todaySlips) {
            when (BetStatus.fromDb(slip.status)) {
                BetStatus.WON -> {
                    wonCount++
                    val gain = if (slip.netProfit > 0.0) {
                        slip.netProfit
                    } else {
                        slip.stake * (slip.combinedOdd - 1.0).coerceAtLeast(0.0)
                    }
                    wonProfit += gain
                    netProfit += gain
                }
                BetStatus.LOST -> {
                    lostCount++
                    val loss = if (slip.netProfit < 0.0) {
                        abs(slip.netProfit)
                    } else if (slip.isFreebet) {
                        0.0
                    } else {
                        slip.stake
                    }
                    lostAmount += loss
                    netProfit -= loss
                }
                BetStatus.PENDING -> {
                    pendingCount++
                }
            }
        }

        val roundedWon = round2(wonProfit)
        val roundedLost = round2(lostAmount)
        val roundedNet = round2(netProfit)
        val netPct = round2((roundedNet / safeBankroll) * 100.0)
        val remaining = round2((targetEur - roundedNet).coerceAtLeast(0.0))
        val progress = if (targetEur > 0.0) {
            (roundedNet / targetEur).toFloat().coerceIn(0f, 1f)
        } else 0f

        val status = when {
            roundedNet >= targetEur - 1e-6 -> DailyTargetStatus.TARGET_REACHED
            roundedNet <= stopLossEur + 1e-6 -> DailyTargetStatus.STOP_LOSS_HIT
            wonCount == 0 && lostCount == 0 -> DailyTargetStatus.READY
            roundedNet >= 0.0 -> DailyTargetStatus.IN_PROGRESS_POSITIVE
            else -> DailyTargetStatus.IN_PROGRESS_RECOVERY
        }

        val targetStr = formatEur(targetEur)
        val stopStr = formatEur(abs(stopLossEur))
        val netStr = formatSignedEur(roundedNet)
        val remStr = formatEur(remaining)

        val (badgePt, badgeEn, notePt, noteEn) = when (status) {
            DailyTargetStatus.TARGET_REACHED -> Quad(
                "STOP-WIN +${safeTargetPct.toInt()}%",
                "STOP-WIN +${safeTargetPct.toInt()}%",
                "Meta diária atingida ($netStr líquido a contar ganhos e perdidos)! Recomenda-se PARAR HOJE e proteger o lucro real na banca.",
                "Daily target reached ($netStr net counting wins & losses)! Lock in profits and STOP betting for today."
            )
            DailyTargetStatus.STOP_LOSS_HIT -> Quad(
                "STOP-LOSS -${safeStopLossPct.toInt()}%",
                "STOP-LOSS -${safeStopLossPct.toInt()}%",
                "Limite diário de proteção atingido ($netStr). Para hoje para preservar ${(100 - safeStopLossPct).toInt()}% da banca — nunca dupliques stakes; a IA recalibra para amanhã.",
                "Daily protection limit hit ($netStr). Stop for today to protect ${(100 - safeStopLossPct).toInt()}% of bankroll — never chase losses."
            )
            DailyTargetStatus.IN_PROGRESS_POSITIVE -> Quad(
                "EM LUCRO (+${String.format(Locale.US, "%.1f", netPct)}%)",
                "IN PROFIT (+${String.format(Locale.US, "%.1f", netPct)}%)",
                "Lucro líquido real hoje: $netStr (ganhos menos perdidos). Faltam $remStr para fechar a meta de +$targetStr (+${safeTargetPct.toInt()}%) e ativar Stop-Win.",
                "Real net profit today: $netStr (wins minus losses). $remStr left to hit +$targetStr (+${safeTargetPct.toInt()}%) Stop-Win."
            )
            DailyTargetStatus.IN_PROGRESS_RECOVERY -> Quad(
                "DISCIPLINA (${String.format(Locale.US, "%.1f", netPct)}%)",
                "DISCIPLINE (${String.format(Locale.US, "%.1f", netPct)}%)",
                "Saldo líquido hoje: $netStr (a contar perdidos). Mantém 5% por boletim sem dobrar apostas; faltam $remStr para +${safeTargetPct.toInt()}% (Stop-Loss a -$stopStr).",
                "Today's net P&L: $netStr (including losses). Keep 5% flat stakes without chasing; $remStr to +${safeTargetPct.toInt()}% (Stop-Loss at -$stopStr)."
            )
            DailyTargetStatus.READY -> Quad(
                "META +${safeTargetPct.toInt()}%",
                "TARGET +${safeTargetPct.toInt()}%",
                "Alvo real: +$targetStr líquido hoje (ganhos menos perdidos) com Stop-Loss a -$stopStr. Com 6 boletins a ~@2.10, acertar 4/6 atinge a meta — sem garantias absolutas no desporto.",
                "Real target: +$targetStr net today (wins minus losses) with -$stopStr Stop-Loss. With 6 slips at ~@2.10, hitting 4/6 reaches the goal — no sport is 100% guaranteed."
            )
        }

        return DailyTargetReport(
            todayDateIso = todayIso,
            bankrollEur = safeBankroll,
            targetPercent = safeTargetPct,
            stopLossPercent = safeStopLossPct,
            targetEur = targetEur,
            stopLossEur = stopLossEur,
            todayWonCount = wonCount,
            todayLostCount = lostCount,
            todayPendingCount = pendingCount,
            todayWonProfitEur = roundedWon,
            todayLostAmountEur = roundedLost,
            todayNetProfitEur = roundedNet,
            todayNetPercent = netPct,
            remainingToTargetEur = remaining,
            progressFraction = progress,
            status = status,
            statusBadgePt = badgePt,
            statusBadgeEn = badgeEn,
            actionNotePt = notePt,
            actionNoteEn = noteEn
        )
    }

    private data class Quad(val a: String, val b: String, val c: String, val d: String)

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
    private fun formatEur(v: Double): String = String.format(Locale.US, "%.2f€", v).replace('.', ',')
    private fun formatSignedEur(v: Double): String {
        val sign = if (v >= 0.0) "+" else "-"
        return "$sign${formatEur(abs(v))}"
    }
}
