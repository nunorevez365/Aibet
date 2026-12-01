package com.example.quant

import com.example.data.BetSlipEntity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

/**
 * Structured, machine-verifiable record of a single bet leg saved inside [BetSlipEntity.legsJson].
 * Allows [com.example.data.SlipAutoSettler] to check official ESPN final scores automatically
 * across all sports and feed real win/loss telemetry back into [AdaptiveQuantCalibrator].
 */
data class TrackedLegRecord(
    val sport: String,
    val matchId: String,
    val competition: String,
    val homeTeam: String,
    val awayTeam: String,
    val marketCode: String,
    val marketLabel: String,
    val numericLine: Double = Double.NaN,
    val odd: Double,
    val predictedProb: Double,
    val kickoffIsoDate: String,
    val marketFamily: String
)

data class MarketPerformanceStat(
    val familyCode: String,
    val displayLabel: String,
    val won: Int,
    val lost: Int,
    val avgOdd: Double,
    val roiPercent: Double,
    val reliabilityMultiplier: Double
) {
    val total: Int get() = won + lost
    val winRate: Double get() = if (total > 0) won.toDouble() / total else 0.0
}

/**
 * Immutable snapshot produced by the Self-Learning Adaptive Quant Engine.
 * Consumed by [QuantEngine], [ProTipsterEngine], [BasketballQuantEngine], [TennisQuantEngine],
 * and [ProSportQuantEngine] to self-correct probabilities, sentiment weight, market penalties,
 * and minimum Betclic odds margin whenever historical slips miss or excel.
 */
data class AdaptiveLearningProfile(
    val settledCount: Int = 0,
    val wonCount: Int = 0,
    val lostCount: Int = 0,
    val winRate: Double = 0.0,
    val roiPercent: Double = 0.0,
    val recentStreak: Int = 0, // positive = consecutive wins, negative = consecutive losses
    val recentWinRate10: Double = 0.0,
    val modeLabel: String = "Modo Quant Calibrado",
    val modeBadge: String = "IA ATIVA",
    val probabilityShrinkage: Double = 0.04, // pulls extreme probabilities toward consensus (Brier calibration)
    val sentimentWeight: Double = 1.0,       // strength of Market Sentiment feedback on lambdas/probs
    val cautionPenaltyMultiplier: Double = 1.0,
    val minEdgeThreshold: Double = 0.005,
    val minOddMargin: Double = 1.32,         // keeps Betclic odds margin worthwhile
    val minSelectionProbFloor: Double = 0.50,
    val marketReliability: Map<String, Double> = emptyMap(),
    val marketStats: List<MarketPerformanceStat> = emptyList(),
    val autoAdaptationSummary: String = "A calibrar com base nos jogos reais e sentimento de mercado. Guarda boletins para ativar auto-aprendizagem contínua.",
    val lastUpdatedLabel: String = ""
) {
    fun reliabilityFor(familyCode: String): Double {
        return marketReliability[familyCode] ?: 1.0
    }

    /**
     * Applies Brier-style shrinkage toward market implied probability so the AI never stays
     * overconfident after a losing run, while still preserving genuine +EV value edges.
     */
    fun calibrateProbability(rawModelProb: Double, marketImpliedProb: Double): Double {
        val clampedModel = rawModelProb.coerceIn(0.03, 0.96)
        val clampedMarket = marketImpliedProb.coerceIn(0.03, 0.96)
        val shrink = probabilityShrinkage.coerceIn(0.0, 0.35)
        return (clampedModel * (1.0 - shrink) + clampedMarket * shrink).coerceIn(0.03, 0.96)
    }

    companion object {
        val DEFAULT = AdaptiveLearningProfile()
    }
}

object AdaptiveQuantCalibrator {

    const val FAMILY_FOOTBALL_1X2 = "FOOTBALL_1X2"
    const val FAMILY_FOOTBALL_DC = "FOOTBALL_DC"
    const val FAMILY_FOOTBALL_GOALS = "FOOTBALL_GOALS"
    const val FAMILY_FOOTBALL_BTTS = "FOOTBALL_BTTS"
    const val FAMILY_FOOTBALL_HALFTIME = "FOOTBALL_HALFTIME"
    const val FAMILY_FOOTBALL_EXACT = "FOOTBALL_EXACT"
    const val FAMILY_BASKETBALL = "BASKETBALL"
    const val FAMILY_TENNIS = "TENNIS"
    const val FAMILY_PRO_SPORTS = "PRO_SPORTS"

    fun classifyFootballMarketFamily(marketCode: String): String {
        val up = marketCode.uppercase(Locale.ROOT)
        return when {
            up.startsWith("EXACT") || up.contains("CORRETO") -> FAMILY_FOOTBALL_EXACT
            up.startsWith("1P_") || up.startsWith("2P_") || up.contains("HT") || up.contains("PARTE") -> FAMILY_FOOTBALL_HALFTIME
            up.contains("BTTS") || up.contains("AMBAS") -> FAMILY_FOOTBALL_BTTS
            up.contains("OVER") || up.contains("UNDER") || up.contains("O15") || up.contains("O25") ||
                up.contains("O35") || up.contains("U25") || up.contains("U35") || up.contains("GOLO") -> FAMILY_FOOTBALL_GOALS
            up == "DC_1X" || up == "DC_X2" || up == "DC_12" || up == "1X" || up == "X2" || up == "12" ||
                up.contains("DUPLA") -> FAMILY_FOOTBALL_DC
            else -> FAMILY_FOOTBALL_1X2
        }
    }

    fun familyDisplayName(familyCode: String): String = when (familyCode) {
        FAMILY_FOOTBALL_1X2 -> "Futebol 1X2"
        FAMILY_FOOTBALL_DC -> "Dupla Hipótese"
        FAMILY_FOOTBALL_GOALS -> "Golos Over/Under"
        FAMILY_FOOTBALL_BTTS -> "Ambas Marcam"
        FAMILY_FOOTBALL_HALFTIME -> "1.ª / 2.ª Parte"
        FAMILY_FOOTBALL_EXACT -> "Resultado Certo"
        FAMILY_BASKETBALL -> "Basquetebol"
        FAMILY_TENNIS -> "Ténis"
        FAMILY_PRO_SPORTS -> "Hóquei / NFL / MLB / UFC"
        else -> familyCode
    }

    /**
     * Analyses all settled slips (chronologically newest-first as returned by Room) and
     * automatically adapts algorithm parameters if hit rate or ROI degrades.
     */
    fun buildProfile(
        slips: List<BetSlipEntity>,
        nowLabel: String = ""
    ): AdaptiveLearningProfile {
        val settled = slips.filter { it.status == "WON" || it.status == "LOST" }
        if (settled.isEmpty()) {
            return AdaptiveLearningProfile.DEFAULT.copy(lastUpdatedLabel = nowLabel)
        }

        val wonCount = settled.count { it.status == "WON" }
        val lostCount = settled.count { it.status == "LOST" }
        val totalSettled = settled.size
        val winRate = wonCount.toDouble() / totalSettled

        var totalStaked = 0.0
        var totalNetProfit = 0.0
        for (s in settled) {
            val isFreebet = s.isFreebet
            val risk = if (isFreebet) 0.0 else s.stake
            totalStaked += if (s.stake > 0.0) s.stake else 1.0
            totalNetProfit += when (s.status) {
                "WON" -> s.stake * (s.combinedOdd - 1.0)
                "LOST" -> -risk
                else -> 0.0
            }
        }
        val roiPercent = if (totalStaked > 0.0) (totalNetProfit / totalStaked) * 100.0 else 0.0

        // Recent streak (slips are ordered createdAtMillis DESC)
        val orderedNewestFirst = settled.sortedByDescending { it.createdAtMillis }
        val firstStatus = orderedNewestFirst.first().status
        var streakMag = 0
        for (s in orderedNewestFirst) {
            if (s.status == firstStatus) streakMag++ else break
        }
        val recentStreak = if (firstStatus == "WON") streakMag else -streakMag
        val last10 = orderedNewestFirst.take(10)
        val recentWinRate10 = last10.count { it.status == "WON" }.toDouble() / last10.size.coerceAtLeast(1)

        // Per-market-family telemetry (uses structured legsJson when present, or infers from summary)
        data class MutableFam(var won: Int = 0, var lost: Int = 0, var oddSum: Double = 0.0, var staked: Double = 0.0, var profit: Double = 0.0)
        val famBuckets = LinkedHashMap<String, MutableFam>()

        for (slip in orderedNewestFirst) {
            val legs = decodeLegsJson(slip.legsJson)
            val families = if (legs.isNotEmpty()) {
                legs.map { it.marketFamily }.distinct()
            } else {
                listOf(inferFamilyFromLegacySlip(slip))
            }
            val perLegOdd = if (legs.isNotEmpty()) legs.map { it.odd }.average() else slip.combinedOdd
            val shareStake = (slip.stake.coerceAtLeast(1.0)) / families.size.coerceAtLeast(1)
            val shareProfit = when (slip.status) {
                "WON" -> shareStake * (slip.combinedOdd - 1.0)
                "LOST" -> -shareStake
                else -> 0.0
            }
            for (fam in families) {
                val b = famBuckets.getOrPut(fam) { MutableFam() }
                if (slip.status == "WON") b.won++ else b.lost++
                b.oddSum += perLegOdd
                b.staked += shareStake
                b.profit += shareProfit
            }
        }

        val reliabilityMap = LinkedHashMap<String, Double>()
        val statsList = mutableListOf<MarketPerformanceStat>()
        for ((fam, b) in famBuckets) {
            val n = b.won + b.lost
            if (n == 0) continue
            val famWr = b.won.toDouble() / n
            val famAvgOdd = b.oddSum / n
            val famRoi = if (b.staked > 0.0) (b.profit / b.staked) * 100.0 else 0.0
            // Expected break-even hit rate for average odd
            val expectedWr = (1.0 / famAvgOdd.coerceAtLeast(1.15)).coerceIn(0.20, 0.85)
            // Bayesian smoothed performance multiplier: penalizes markets consistently underperforming
            val rawDelta = (famWr - expectedWr) * (n.coerceAtMost(8) / 8.0)
            val mult = (1.0 + rawDelta * 0.55).coerceIn(0.76, 1.18)
            reliabilityMap[fam] = mult
            statsList.add(
                MarketPerformanceStat(
                    familyCode = fam,
                    displayLabel = familyDisplayName(fam),
                    won = b.won,
                    lost = b.lost,
                    avgOdd = famAvgOdd,
                    roiPercent = famRoi,
                    reliabilityMultiplier = mult
                )
            )
        }
        statsList.sortByDescending { it.total }

        // Adaptive regime selection
        val defensiveTrigger = (recentStreak <= -2) || (totalSettled >= 3 && recentWinRate10 < 0.45) || (totalSettled >= 4 && roiPercent < -15.0)
        val hotValueTrigger = !defensiveTrigger && totalSettled >= 3 && recentWinRate10 >= 0.60 && roiPercent >= 5.0

        val modeLabel: String
        val modeBadge: String
        val shrinkage: Double
        val sentimentWeight: Double
        val cautionPenalty: Double
        val minEdge: Double
        val minOddMargin: Double
        val minProbFloor: Double
        val summary: String

        val weakestFam = statsList.filter { it.total >= 2 }.minByOrNull { it.reliabilityMultiplier }
        val strongestFam = statsList.filter { it.total >= 2 }.maxByOrNull { it.reliabilityMultiplier }

        when {
            defensiveTrigger -> {
                modeLabel = "Modo Precisão Defensiva (Auto-Ajustado)"
                modeBadge = "AUTO-DEFESA"
                // Stronger shrinkage when losing streak deepens -> eliminates overconfident picks
                shrinkage = (0.14 + (abs(recentStreak).coerceAtMost(4) * 0.03)).coerceIn(0.14, 0.28)
                sentimentWeight = 1.25
                cautionPenalty = 1.40
                minEdge = 0.015
                // Still preserves useful Betclic odd margin (>= 1.38) while raising hit probability floor!
                minOddMargin = 1.38
                minProbFloor = 0.56
                val weakHint = weakestFam?.takeIf { it.reliabilityMultiplier < 0.95 }
                    ?.let { " Penalizou ${it.displayLabel} (${String.format(Locale.US, "%.0f%%", it.winRate * 100)})." }
                    .orEmpty()
                summary = String.format(
                    Locale.US,
                    "Auto-recalibração ativa (%dV/%dD, ROI %+.1f%%): algoritmo endureceu filtros de acerto (+%.0f%% consenso de mercado, maior peso do Sentimento e odd mínima @%.2f).%s",
                    wonCount, lostCount, roiPercent, shrinkage * 100.0, minOddMargin, weakHint
                )
            }
            hotValueTrigger -> {
                modeLabel = "Modo Caça-Valor +EV (Alta Precisão)"
                modeBadge = "VALOR +EV"
                shrinkage = 0.05
                sentimentWeight = 1.15
                cautionPenalty = 1.05
                minEdge = 0.02
                minOddMargin = 1.45
                minProbFloor = 0.52
                val strongHint = strongestFam?.takeIf { it.reliabilityMultiplier > 1.02 }
                    ?.let { " Foco reforçado em ${it.displayLabel} (${String.format(Locale.US, "%.0f%%", it.winRate * 100)})." }
                    .orEmpty()
                summary = String.format(
                    Locale.US,
                    "Performance forte (%dV/%dD, ROI %+.1f%%): IA prioriza odds de valor (+EV ≥ +2%%) com margem mínima @%.2f.%s",
                    wonCount, lostCount, roiPercent, minOddMargin, strongHint
                )
            }
            else -> {
                modeLabel = "Modo Quant Equilibrado"
                modeBadge = "IA ATIVA"
                shrinkage = 0.08
                sentimentWeight = 1.05
                cautionPenalty = 1.15
                minEdge = 0.01
                minOddMargin = 1.35
                minProbFloor = 0.52
                summary = String.format(
                    Locale.US,
                    "Histórico monitorizado (%dV/%dD, acerto %.0f%%, ROI %+.1f%%): equilíbrio automático entre taxa de acerto, sentimento de mercado e margem de odd ≥ @%.2f.",
                    wonCount, lostCount, winRate * 100.0, roiPercent, minOddMargin
                )
            }
        }

        return AdaptiveLearningProfile(
            settledCount = totalSettled,
            wonCount = wonCount,
            lostCount = lostCount,
            winRate = winRate,
            roiPercent = roiPercent,
            recentStreak = recentStreak,
            recentWinRate10 = recentWinRate10,
            modeLabel = modeLabel,
            modeBadge = modeBadge,
            probabilityShrinkage = shrinkage,
            sentimentWeight = sentimentWeight,
            cautionPenaltyMultiplier = cautionPenalty,
            minEdgeThreshold = minEdge,
            minOddMargin = minOddMargin,
            minSelectionProbFloor = minProbFloor,
            marketReliability = reliabilityMap,
            marketStats = statsList,
            autoAdaptationSummary = summary,
            lastUpdatedLabel = nowLabel
        )
    }

    private fun inferFamilyFromLegacySlip(slip: BetSlipEntity): String {
        val text = "${slip.title} ${slip.selectionsSummary}".uppercase(Locale.ROOT)
        return when {
            text.contains("BASQUET") || text.contains("NBA") || text.contains("NCAA") -> FAMILY_BASKETBALL
            text.contains("TÉNIS") || text.contains("TENIS") || text.contains("ATP") || text.contains("WTA") -> FAMILY_TENNIS
            text.contains("HÓQUEI") || text.contains("NHL") || text.contains("NFL") || text.contains("MLB") || text.contains("UFC") -> FAMILY_PRO_SPORTS
            text.contains("1.ª PARTE") || text.contains("2.ª PARTE") || text.contains("1P ") || text.contains("2P ") -> FAMILY_FOOTBALL_HALFTIME
            text.contains("EXATO") || text.contains("CERTO") -> FAMILY_FOOTBALL_EXACT
            text.contains("AMBAS MARCAM") || text.contains("BTTS") -> FAMILY_FOOTBALL_BTTS
            text.contains("MAIS DE") || text.contains("MENOS DE") || text.contains("GOLOS") -> FAMILY_FOOTBALL_GOALS
            text.contains("DUPLA") || text.contains("1X") || text.contains("X2") || text.contains("12") -> FAMILY_FOOTBALL_DC
            else -> FAMILY_FOOTBALL_1X2
        }
    }

    fun encodeLegsJson(legs: List<TrackedLegRecord>): String {
        if (legs.isEmpty()) return ""
        val arr = JSONArray()
        for (leg in legs) {
            arr.put(
                JSONObject().apply {
                    put("sport", leg.sport)
                    put("matchId", leg.matchId)
                    put("competition", leg.competition)
                    put("homeTeam", leg.homeTeam)
                    put("awayTeam", leg.awayTeam)
                    put("marketCode", leg.marketCode)
                    put("marketLabel", leg.marketLabel)
                    if (!leg.numericLine.isNaN()) put("numericLine", leg.numericLine)
                    put("odd", leg.odd)
                    put("predictedProb", leg.predictedProb)
                    put("kickoffIsoDate", leg.kickoffIsoDate)
                    put("marketFamily", leg.marketFamily)
                }
            )
        }
        return arr.toString()
    }

    fun decodeLegsJson(json: String): List<TrackedLegRecord> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            val list = ArrayList<TrackedLegRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    TrackedLegRecord(
                        sport = o.optString("sport", SportMode.FOOTBALL.name),
                        matchId = o.optString("matchId", ""),
                        competition = o.optString("competition", ""),
                        homeTeam = o.optString("homeTeam", ""),
                        awayTeam = o.optString("awayTeam", ""),
                        marketCode = o.optString("marketCode", ""),
                        marketLabel = o.optString("marketLabel", ""),
                        numericLine = o.optDouble("numericLine", Double.NaN),
                        odd = o.optDouble("odd", 1.50),
                        predictedProb = o.optDouble("predictedProb", 0.55),
                        kickoffIsoDate = o.optString("kickoffIsoDate", ""),
                        marketFamily = o.optString("marketFamily", FAMILY_FOOTBALL_1X2)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }
}
