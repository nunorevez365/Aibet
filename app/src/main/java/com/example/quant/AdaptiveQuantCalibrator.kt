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
    val probabilityShrinkage: Double = 0.06, // pulls extreme probabilities toward consensus (Brier calibration)
    val sentimentWeight: Double = 1.05,      // strength of Market Sentiment feedback on lambdas/probs
    val cautionPenaltyMultiplier: Double = 1.15,
    val minEdgeThreshold: Double = 0.005,
    val minOddMargin: Double = 1.18,         // keeps Betclic/Betano odds realistic without forcing risky picks
    val maxSelectionOdd: Double = 1.95,      // caps risky longshots automatically when defending win rate
    val minSelectionProbFloor: Double = 0.68,
    val marketReliability: Map<String, Double> = emptyMap(),
    val blockedMarketFamilies: Set<String> = emptySet(),
    val boostedMarketFamilies: Set<String> = emptySet(),
    val leagueReliability: Map<String, Double> = emptyMap(),
    val marketStats: List<MarketPerformanceStat> = emptyList(),
    val autoAdaptationSummary: String = "A calibrar com base nos jogos reais e sentimento de mercado. Guarda boletins para ativar auto-aprendizagem contínua.",
    val lastUpdatedLabel: String = ""
) {
    fun reliabilityFor(familyCode: String): Double {
        return marketReliability[familyCode] ?: 1.0
    }

    fun isMarketBlocked(familyCode: String): Boolean {
        return familyCode in blockedMarketFamilies
    }

    fun leagueReliabilityFor(competition: String): Double {
        val key = competition.lowercase(Locale.ROOT).trim()
        if (key.isEmpty()) return 1.0
        return leagueReliability[key] ?: 1.0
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
     * automatically adapts algorithm parameters, blocks repeatedly losing market families,
     * penalizes cold leagues, and shifts toward higher-probability lines whenever ROI drops.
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

        // Per-market-family and per-league telemetry (recency-weighted so recent losses adapt immediately!)
        data class MutableFam(
            var won: Int = 0,
            var lost: Int = 0,
            var weightedWon: Double = 0.0,
            var weightedTotal: Double = 0.0,
            var oddSum: Double = 0.0,
            var staked: Double = 0.0,
            var profit: Double = 0.0
        )
        data class MutableLeague(var won: Int = 0, var lost: Int = 0)

        val famBuckets = LinkedHashMap<String, MutableFam>()
        val leagueBuckets = LinkedHashMap<String, MutableLeague>()

        orderedNewestFirst.forEachIndexed { recencyIdx, slip ->
            val recencyWeight = when {
                recencyIdx < 6 -> 1.50
                recencyIdx < 15 -> 1.15
                else -> 0.80
            }
            val legs = decodeLegsJson(slip.legsJson)
            val families = if (legs.isNotEmpty()) {
                legs.map { it.marketFamily }.distinct()
            } else {
                listOf(inferFamilyFromLegacySlip(slip))
            }
            val perLegOdd = if (legs.isNotEmpty()) legs.map { it.odd }.average() else slip.combinedOdd
            val shareStake = (slip.stake.coerceAtLeast(0.50)) / families.size.coerceAtLeast(1)
            val shareProfit = when (slip.status) {
                "WON" -> shareStake * (slip.combinedOdd - 1.0)
                "LOST" -> -shareStake
                else -> 0.0
            }
            for (fam in families) {
                val b = famBuckets.getOrPut(fam) { MutableFam() }
                if (slip.status == "WON") {
                    b.won++
                    b.weightedWon += recencyWeight
                } else {
                    b.lost++
                }
                b.weightedTotal += recencyWeight
                b.oddSum += perLegOdd
                b.staked += shareStake
                b.profit += shareProfit
            }
            for (comp in legs.map { it.competition.lowercase(Locale.ROOT).trim() }.filter { it.isNotBlank() }.distinct()) {
                val lb = leagueBuckets.getOrPut(comp) { MutableLeague() }
                if (slip.status == "WON") lb.won++ else lb.lost++
            }
        }

        val reliabilityMap = LinkedHashMap<String, Double>()
        val blockedFamilies = LinkedHashSet<String>()
        val boostedFamilies = LinkedHashSet<String>()
        val statsList = mutableListOf<MarketPerformanceStat>()

        for ((fam, b) in famBuckets) {
            val n = b.won + b.lost
            if (n == 0) continue
            val famWr = b.won.toDouble() / n
            val weightedWr = if (b.weightedTotal > 0.0) b.weightedWon / b.weightedTotal else famWr
            val famAvgOdd = b.oddSum / n
            val famRoi = if (b.staked > 0.0) (b.profit / b.staked) * 100.0 else 0.0
            val expectedWr = (1.0 / famAvgOdd.coerceAtLeast(1.15)).coerceIn(0.30, 0.85)

            // Real self-correction: aggressively penalize underperforming families & cool them down
            val sampleConfidence = (n.coerceAtMost(6) / 6.0).coerceAtLeast(0.45)
            val rawDelta = (weightedWr - expectedWr) * sampleConfidence
            var mult = (1.0 + rawDelta * 1.15).coerceIn(0.48, 1.25)

            val shouldBlock = (b.lost >= 2 && famWr < 0.40) || (b.lost >= 3 && famWr < 0.50 && famRoi < -15.0)
            if (shouldBlock) {
                blockedFamilies.add(fam)
                mult = mult.coerceAtMost(0.50)
            } else if (b.won >= 2 && famWr >= 0.65 && famRoi >= 0.0) {
                boostedFamilies.add(fam)
                mult = mult.coerceAtLeast(1.10)
            }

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

        val leagueReliabilityMap = LinkedHashMap<String, Double>()
        for ((comp, lb) in leagueBuckets) {
            val n = lb.won + lb.lost
            if (n < 2) continue
            val wr = lb.won.toDouble() / n
            val mult = when {
                lb.lost >= 3 && wr < 0.35 -> 0.62
                lb.lost >= 2 && wr < 0.45 -> 0.78
                lb.won >= 2 && wr >= 0.70 -> 1.12
                else -> 1.0
            }
            if (mult != 1.0) leagueReliabilityMap[comp] = mult
        }

        // Fast-reacting adaptive regime selection
        val defensiveTrigger = (recentStreak <= -2) ||
            (totalSettled >= 3 && recentWinRate10 < 0.50) ||
            (totalSettled >= 3 && roiPercent < -10.0)
        val hotValueTrigger = !defensiveTrigger && totalSettled >= 3 && recentWinRate10 >= 0.62 && roiPercent >= 5.0

        val modeLabel: String
        val modeBadge: String
        val shrinkage: Double
        val sentimentWeight: Double
        val cautionPenalty: Double
        val minEdge: Double
        val minOddMargin: Double
        val maxSelectionOdd: Double
        val minProbFloor: Double
        val summary: String

        val blockedLabels = blockedFamilies.map { familyDisplayName(it) }
        val strongestFam = statsList.filter { it.total >= 2 }.maxByOrNull { it.reliabilityMultiplier }

        when {
            defensiveTrigger -> {
                modeLabel = "Modo Auto-Defesa (Recalibrado)"
                modeBadge = "AUTO-DEFESA"
                // Stronger shrinkage + LOWER odd band + HIGHER probability floor -> stops bleeding immediately!
                shrinkage = (0.16 + (abs(recentStreak).coerceAtMost(5) * 0.03)).coerceIn(0.16, 0.32)
                sentimentWeight = 1.30
                cautionPenalty = 1.50
                minEdge = 0.010
                minOddMargin = 1.16
                maxSelectionOdd = 1.72
                minProbFloor = 0.73
                val blockHint = if (blockedLabels.isNotEmpty()) {
                    " Bloqueou temporariamente: ${blockedLabels.joinToString(", ")}."
                } else {
                    ""
                }
                summary = String.format(
                    Locale.US,
                    "Auto-ajuste ativo (%dV/%dD, ROI %+.1f%%): IA baixou teto de odd para ≤@%.2f, subiu piso de acerto para ≥%.0f%% e travou mercados perdedores.%s",
                    wonCount, lostCount, roiPercent, maxSelectionOdd, minProbFloor * 100.0, blockHint
                )
            }
            hotValueTrigger -> {
                modeLabel = "Modo Precisão +EV (Em Alta)"
                modeBadge = "VALOR +EV"
                shrinkage = 0.06
                sentimentWeight = 1.15
                cautionPenalty = 1.10
                minEdge = 0.015
                minOddMargin = 1.22
                maxSelectionOdd = 2.05
                minProbFloor = 0.66
                val strongHint = strongestFam?.takeIf { it.reliabilityMultiplier > 1.05 }
                    ?.let { " Prioridade em ${it.displayLabel} (${String.format(Locale.US, "%.0f%%", it.winRate * 100)})." }
                    .orEmpty()
                summary = String.format(
                    Locale.US,
                    "Performance forte (%dV/%dD, ROI %+.1f%%): IA mantém alta consistência com valor real (+EV) em 6 boletins independentes.%s",
                    wonCount, lostCount, roiPercent, strongHint
                )
            }
            else -> {
                modeLabel = "Modo Quant Equilibrado"
                modeBadge = "IA ATIVA"
                shrinkage = 0.09
                sentimentWeight = 1.10
                cautionPenalty = 1.20
                minEdge = 0.008
                minOddMargin = 1.18
                maxSelectionOdd = 1.92
                minProbFloor = 0.68
                val blockHint = if (blockedLabels.isNotEmpty()) {
                    " Evitou: ${blockedLabels.joinToString(", ")}."
                } else {
                    ""
                }
                summary = String.format(
                    Locale.US,
                    "Histórico monitorizado (%dV/%dD, acerto %.0f%%, ROI %+.1f%%): calibração contínua em 6 boletins distintos sem jogos repetidos.%s",
                    wonCount, lostCount, winRate * 100.0, roiPercent, blockHint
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
            maxSelectionOdd = maxSelectionOdd,
            minSelectionProbFloor = minProbFloor,
            marketReliability = reliabilityMap,
            blockedMarketFamilies = blockedFamilies,
            boostedMarketFamilies = boostedFamilies,
            leagueReliability = leagueReliabilityMap,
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
