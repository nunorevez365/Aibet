package com.example.quant

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.random.Random

/**
 * Pure local quantitative sports-betting engine for Betclic.pt Football:
 * 1. Portugal Continental (WET/WEST) Temporal Cycle detection & exact day selector
 * 2. Dynamic Elo Rating adjustment + Bookmaker Market Consensus fusion (60% Stats / 40% Market)
 * 3. Bivariate Poisson 12x12 Matrix with Dixon-Coles low-score correction (rho = -0.13)
 * 4. 12 Betclic.pt markets including high-probability Double Chance (1X/X2/12), Over 1.5,
 *    Under 3.5, Under 2.5, BTTS Sim/Não, 1X2, and Top-5 Exact Scorelines with fair odds
 * 5. Market Sentiment scoring & Probability-First 3-Slip Builder (NEVER generates 3-draw slips)
 * 6. Correlated 100,000-iteration Monte Carlo simulation sampling joint match scorelines
 */
object QuantEngine {

    const val MATRIX_SIZE = 12
    const val DIXON_COLES_RHO = -0.13
    const val ELO_HOME_ADVANTAGE = 65.0
    const val MONTE_CARLO_ITERATIONS = 100_000
    const val DEFAULT_BANKROLL_EUR = 100.0
    const val DEFAULT_FREEBET_EUR = 5.0
    const val DEFAULT_RISK_PERCENT_PER_BET = 3.0
    val RISK_PERCENT_PRESETS = listOf(2.0, 3.0, 5.0, 10.0)
    private const val QUARTER_KELLY_MULTIPLIER = 0.25
    private const val MAX_KELLY_CAP = 0.10
    private const val BETCLIC_MARGIN = 1.055

    private val logFactorials: DoubleArray = DoubleArray(MATRIX_SIZE).also { arr ->
        var acc = 0.0
        arr[0] = 0.0
        for (k in 1 until MATRIX_SIZE) {
            acc += ln(k.toDouble())
            arr[k] = acc
        }
    }

    fun detectCurrentPortugalCycle(nowMillis: Long = System.currentTimeMillis()): TemporalCycleInfo {
        val lisbonTz = TimeZone.getTimeZone("Europe/Lisbon")
        val cal = Calendar.getInstance(lisbonTz).apply { timeInMillis = nowMillis }

        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val isWeekendCycle = dayOfWeek == Calendar.FRIDAY ||
            dayOfWeek == Calendar.SATURDAY ||
            dayOfWeek == Calendar.SUNDAY

        val cycle = if (isWeekendCycle) {
            TemporalCycle.CYCLE_B_WEEKEND
        } else {
            TemporalCycle.CYCLE_A_MIDWEEK
        }

        val daysUntilCycleEnd = when (dayOfWeek) {
            Calendar.MONDAY -> 3
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 1
            Calendar.THURSDAY -> 0
            Calendar.FRIDAY -> 2
            Calendar.SATURDAY -> 1
            else -> 0
        }

        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = lisbonTz }
        val timeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "PT")).apply {
            timeZone = lisbonTz
        }
        val tzLabel = if (lisbonTz.inDaylightTime(cal.time)) "WEST (UTC+1)" else "WET (UTC+0)"

        val exactDates = mutableListOf<String>()
        val cursor = (cal.clone() as Calendar)
        for (offset in 0..daysUntilCycleEnd) {
            if (offset > 0) cursor.add(Calendar.DAY_OF_MONTH, 1)
            exactDates.add(isoFmt.format(cursor.time))
        }

        return TemporalCycleInfo(
            cycle = cycle,
            currentTimeWet = timeFmt.format(cal.time),
            timezoneLabel = tzLabel,
            startDateIso = exactDates.first(),
            endDateIso = exactDates.last(),
            exactDatesIso = exactDates
        )
    }

    fun buildSelectableDays(
        nowMillis: Long = System.currentTimeMillis(),
        dayCount: Int = 8
    ): List<SelectableDay> {
        val lisbonTz = TimeZone.getTimeZone("Europe/Lisbon")
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = lisbonTz }
        val dmFmt = SimpleDateFormat("dd/MM", Locale("pt", "PT")).apply { timeZone = lisbonTz }

        val cursor = Calendar.getInstance(lisbonTz).apply { timeInMillis = nowMillis }
        val list = mutableListOf<SelectableDay>()
        for (i in 0 until dayCount) {
            if (i > 0) cursor.add(Calendar.DAY_OF_MONTH, 1)
            val dow = cursor.get(Calendar.DAY_OF_WEEK)
            val weekday = when (dow) {
                Calendar.MONDAY -> "Seg"
                Calendar.TUESDAY -> "Ter"
                Calendar.WEDNESDAY -> "Qua"
                Calendar.THURSDAY -> "Qui"
                Calendar.FRIDAY -> "Sex"
                Calendar.SATURDAY -> "Sáb"
                else -> "Dom"
            }
            val isWeekend = dow == Calendar.FRIDAY || dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
            list.add(
                SelectableDay(
                    isoDate = isoFmt.format(cursor.time),
                    shortWeekday = weekday,
                    dayMonth = dmFmt.format(cursor.time),
                    isWeekend = isWeekend
                )
            )
        }
        return list
    }

    fun getDatesForPreset(
        preset: CyclePreset,
        nowMillis: Long = System.currentTimeMillis()
    ): List<String> {
        val days = buildSelectableDays(nowMillis, dayCount = 10)
        return when (preset) {
            CyclePreset.TODAY -> listOf(days.first().isoDate)
            CyclePreset.WEEKEND_FRI_SUN -> {
                val firstWeekendIdx = days.indexOfFirst { it.isWeekend }.coerceAtLeast(0)
                val block = mutableListOf<String>()
                var idx = firstWeekendIdx
                while (idx < days.size && days[idx].isWeekend) {
                    block.add(days[idx].isoDate)
                    idx++
                }
                block.ifEmpty { listOf(days.first().isoDate) }
            }
            CyclePreset.MIDWEEK_MON_THU -> {
                val firstDay = days.first()
                val startSearchIdx = if (!firstDay.isWeekend && firstDay.shortWeekday != "Qui") {
                    0
                } else {
                    days.indexOfFirst { it.shortWeekday == "Seg" }.takeIf { it >= 0 } ?: 0
                }
                val block = mutableListOf<String>()
                var idx = startSearchIdx
                while (idx < days.size && !days[idx].isWeekend) {
                    block.add(days[idx].isoDate)
                    idx++
                }
                block.ifEmpty { listOf(days.first().isoDate) }
            }
            CyclePreset.CUSTOM -> listOf(days.first().isoDate)
        }
    }

    fun buildCycleInfoForDates(
        selectedDatesIso: Collection<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): TemporalCycleInfo {
        val sorted = selectedDatesIso.distinct().sorted()
        if (sorted.isEmpty()) return detectCurrentPortugalCycle(nowMillis)

        val lisbonTz = TimeZone.getTimeZone("Europe/Lisbon")
        val calNow = Calendar.getInstance(lisbonTz).apply { timeInMillis = nowMillis }
        val timeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "PT")).apply {
            timeZone = lisbonTz
        }
        val tzLabel = if (lisbonTz.inDaylightTime(calNow.time)) "WEST (UTC+1)" else "WET (UTC+0)"

        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = lisbonTz }
        var weekendCount = 0
        var midweekCount = 0
        for (iso in sorted) {
            val parsed = runCatching { isoFmt.parse(iso) }.getOrNull() ?: continue
            val c = Calendar.getInstance(lisbonTz).apply { time = parsed }
            val dow = c.get(Calendar.DAY_OF_WEEK)
            if (dow == Calendar.FRIDAY || dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) {
                weekendCount++
            } else {
                midweekCount++
            }
        }

        val cycle = if (weekendCount >= midweekCount) {
            TemporalCycle.CYCLE_B_WEEKEND
        } else {
            TemporalCycle.CYCLE_A_MIDWEEK
        }

        return TemporalCycleInfo(
            cycle = cycle,
            currentTimeWet = timeFmt.format(calNow.time),
            timezoneLabel = tzLabel,
            startDateIso = sorted.first(),
            endDateIso = sorted.last(),
            exactDatesIso = sorted
        )
    }

    /**
     * Full match evaluation blending Elo + Dixon-Coles 12x12 with vig-removed Market Consensus,
     * active Market Sentiment feedback, and Self-Learning Adaptive calibration.
     */
    fun analyzeMatch(
        raw: RawMatchData,
        adaptiveProfile: AdaptiveLearningProfile = AdaptiveLearningProfile.DEFAULT
    ): MatchQuantAnalysis {
        // 1. Dynamic Elo Differential with Home Advantage
        val eloDiff = (raw.eloCasaEstimado + ELO_HOME_ADVANTAGE) - raw.eloForaEstimado
        val eloExpectedHome = 1.0 / (1.0 + 10.0.pow(-eloDiff / 400.0))

        // 2. Vig-removed Bookmaker Market Consensus from 1X2 odds
        val inv1 = 1.0 / max(1.02, raw.odd1)
        val invX = 1.0 / max(1.02, raw.oddX)
        val inv2 = 1.0 / max(1.02, raw.odd2)
        val overround = (inv1 + invX + inv2).coerceAtLeast(1.0)
        val mktP1 = inv1 / overround
        val mktPX = invX / overround
        val mktP2 = inv2 / overround
        val mktHomeStrength = mktP1 + 0.5 * mktPX

        // 3. Fuse Elo + Market direction + ACTIVE Market Sentiment feedback into Poisson xG lambdas!
        //    - Combines numeric marketSentimentScore with textual cues from marketSentimentNote & lesoesChave
        //    - High sentiment (>= 72) reinforces the market-backed direction gently
        //    - Low/Caution sentiment (<= 48) dampens directional bias & compresses total xG to guard against upsets
        val noteLower = "${raw.marketSentimentNote} ${raw.lesoesChave}".lowercase(Locale.ROOT)
        var textSentimentDelta = 0
        if (noteLower.contains("cautela") || noteLower.contains("armadilha") || noteLower.contains("trap") ||
            noteLower.contains("rotação") || noteLower.contains("rotacao") || noteLower.contains("desfalque") ||
            noteLower.contains("várias lesões") || noteLower.contains("varias lesoes") || noteLower.contains("risco elevado")
        ) {
            textSentimentDelta -= 16
        }
        if (noteLower.contains("consenso forte") || noteLower.contains("favorável") || noteLower.contains("favoravel") ||
            noteLower.contains("momento ofensivo") || noteLower.contains("alta confiança") || noteLower.contains("alta confianca") ||
            noteLower.contains("pressão forte") || noteLower.contains("sharp")
        ) {
            textSentimentDelta += 14
        }
        val effectiveSentimentScore = (raw.marketSentimentScore + textSentimentDelta).coerceIn(20, 96)
        val sentimentNorm = ((effectiveSentimentScore - 58.0) / 40.0) *
            adaptiveProfile.sentimentWeight.coerceIn(0.6, 1.5)
        val favoredDir = when {
            mktP1 >= mktP2 + 0.08 -> 1.0
            mktP2 >= mktP1 + 0.08 -> -1.0
            else -> 0.0
        }
        val sentimentDirShift = (favoredDir * sentimentNorm * 0.055).coerceIn(-0.08, 0.08)
        val cautionDamp = if (effectiveSentimentScore <= 48) {
            (1.0 - (48 - effectiveSentimentScore) * 0.004 * adaptiveProfile.cautionPenaltyMultiplier).coerceIn(0.88, 1.0)
        } else {
            1.0
        }

        val eloShift = (eloExpectedHome - 0.50) * 0.18
        val mktShift = (mktHomeStrength - 0.50) * 0.18
        val combinedShift = (eloShift + mktShift + sentimentDirShift).coerceIn(-0.30, 0.30)
        val lambdaHome = (raw.xgCasaEstimado.coerceIn(0.25, 4.20) * (1.0 + combinedShift) * cautionDamp).coerceIn(0.22, 4.50)
        val lambdaAway = (raw.xgForaEstimado.coerceIn(0.25, 4.20) * (1.0 - combinedShift) * cautionDamp).coerceIn(0.22, 4.50)

        // Dynamic Dixon-Coles rho tuned to match tempo for sharper Exact Scorelines (Resultados Certos)
        val totalExpectedXg = lambdaHome + lambdaAway
        val dynamicRho = when {
            totalExpectedXg <= 2.15 -> -0.155 // low-scoring / tight matches -> boosts 0-0, 1-0, 1-1 realism
            totalExpectedXg >= 3.15 -> -0.095 // open high-scoring matches -> sharpens 2-1, 3-1, 2-2
            else -> DIXON_COLES_RHO
        }

        // 4. Build normalized 12x12 Poisson + Dixon-Coles Matrix (Pre-Match OR Confirmed Live-Conditioned!)
        // When kickoff elapsed but ESPN lacks a live score ticker (isKickoffElapsedNoFeed), never assume 0-0!
        val hasConfirmedLiveScore = raw.isLive && !raw.isKickoffElapsedNoFeed
        val liveScore = if (hasConfirmedLiveScore) parseLiveScore(raw.liveScoreText) else null
        val hNow = liveScore?.first ?: 0
        val aNow = liveScore?.second ?: 0
        val currentTotal = hNow + aNow
        val liveClock = if (hasConfirmedLiveScore) parseLiveClock(raw.liveScoreText) else null

        val matrix: Array<DoubleArray> = if (hasConfirmedLiveScore) {
            val minute = liveClock?.first ?: 35
            val isHt = liveClock?.second ?: false
            val remFrac = if (isHt) 0.54 else ((93 - minute).coerceIn(2, 92) / 92.0)
            val scoreDiff = abs(hNow - aNow)
            val urgency = when {
                scoreDiff == 1 && minute >= 55 -> 1.12
                scoreDiff == 0 && minute >= 65 -> 1.06
                scoreDiff >= 3 && minute >= 70 -> 0.85
                else -> 1.0
            }
            val remLambdaH = (lambdaHome * remFrac * urgency).coerceIn(0.04, 4.50)
            val remLambdaA = (lambdaAway * remFrac * urgency).coerceIn(0.04, 4.50)
            buildLiveShiftedMatrix(hNow, aNow, remLambdaH, remLambdaA)
        } else {
            buildDixonColesMatrix(lambdaHome, lambdaAway, dynamicRho)
        }

        var rawP1 = 0.0
        var rawPX = 0.0
        var rawP2 = 0.0
        var probOver15 = 0.0
        var probOver25 = 0.0
        var probUnder25 = 0.0
        var probUnder35 = 0.0
        var probBtts = 0.0

        // Dynamic live total lines strictly above currentTotal so settled lines are never shown
        val liveOver1Threshold = max(2, currentTotal + 1) // >=2 pre-match (Over 1.5), >=4 at 1-2 (Over 3.5)
        val liveOver2Threshold = max(3, currentTotal + 2) // >=3 pre-match (Over 2.5), >=5 at 1-2 (Over 4.5)
        val liveUnderTightMax = max(2, currentTotal + 1)  // <=2 pre-match (Under 2.5), <=4 at 1-2 (Under 4.5)
        val liveUnderSafeMax = max(3, currentTotal + 2)   // <=3 pre-match (Under 3.5), <=5 at 1-2 (Under 5.5)

        var probLiveOver1 = 0.0
        var probLiveOver2 = 0.0
        var probLiveUnderTight = 0.0
        var probLiveUnderSafe = 0.0
        val allScorelines = ArrayList<ScorelineProb>(MATRIX_SIZE * MATRIX_SIZE)

        for (h in 0 until MATRIX_SIZE) {
            for (a in 0 until MATRIX_SIZE) {
                val p = matrix[h][a]
                if (!hasConfirmedLiveScore || (h >= hNow && a >= aNow && p > 1e-9)) {
                    allScorelines.add(ScorelineProb(h, a, p))
                }
                when {
                    h > a -> rawP1 += p
                    h == a -> rawPX += p
                    else -> rawP2 += p
                }
                val tot = h + a
                if (tot >= 2) probOver15 += p
                if (tot >= 3) probOver25 += p
                if (tot <= 2) probUnder25 += p
                if (tot <= 3) probUnder35 += p
                if (h >= 1 && a >= 1) probBtts += p
                if (tot >= liveOver1Threshold) probLiveOver1 += p
                if (tot >= liveOver2Threshold) probLiveOver2 += p
                if (tot <= liveUnderTightMax) probLiveUnderTight += p
                if (tot <= liveUnderSafeMax) probLiveUnderSafe += p
            }
        }

        // For live matches use pure live-conditioned shifted matrix (pre-match bookie odds are stale!);
        // for pre-match blend Statistical Matrix + Bookmaker Consensus + Self-Learning Brier Shrinkage!
        val prob1: Double
        val probX: Double
        val prob2: Double
        if (hasConfirmedLiveScore) {
            val sumLive = (rawP1 + rawPX + rawP2).coerceAtLeast(1e-9)
            prob1 = (rawP1 / sumLive).coerceIn(0.01, 0.98)
            probX = (rawPX / sumLive).coerceIn(0.01, 0.95)
            prob2 = (rawP2 / sumLive).coerceIn(0.01, 0.98)
        } else {
            val baseModelWeight = (0.60 - adaptiveProfile.probabilityShrinkage * 0.55).coerceIn(0.42, 0.62)
            val mktWeight = 1.0 - baseModelWeight
            val p1Raw = baseModelWeight * rawP1 + mktWeight * mktP1
            val pXRaw = baseModelWeight * rawPX + mktWeight * mktPX
            val p2Raw = baseModelWeight * rawP2 + mktWeight * mktP2
            val blendedSum = (p1Raw + pXRaw + p2Raw).coerceAtLeast(1e-9)
            prob1 = (p1Raw / blendedSum).coerceIn(0.03, 0.94)
            probX = (pXRaw / blendedSum).coerceIn(0.05, 0.44)
            prob2 = (p2Raw / blendedSum).coerceIn(0.03, 0.94)
        }

        val prob1X = (prob1 + probX).coerceIn(0.04, 0.98)
        val probX2 = (probX + prob2).coerceIn(0.04, 0.98)
        val prob12 = (prob1 + prob2).coerceIn(0.20, 0.98)
        val probBttsNo = (1.0 - probBtts).coerceIn(0.03, 0.97)

        // 5. Compute Market Sentiment (model vs bookmaker agreement + external/Gemini sentiment)
        val sentiment = computeFootballSentiment(
            raw = raw,
            modelP1 = rawP1,
            modelP2 = rawP2,
            mktP1 = if (hasConfirmedLiveScore) prob1 else mktP1,
            mktP2 = if (hasConfirmedLiveScore) prob2 else mktP2,
            probOver15 = if (hasConfirmedLiveScore) probLiveOver1 else probOver15,
            liveOverLabel = if (hasConfirmedLiveScore && currentTotal >= 2) {
                "Mais ${formatHalfLine(liveOver1Threshold - 0.5)} Live"
            } else null
        )

        val matchLabel = "${raw.equipaCasa} vs ${raw.equipaFora}"
        val markets: List<MarketEvaluation> = if (hasConfirmedLiveScore) {
            val liveMarkets = mutableListOf<MarketEvaluation>()

            // Double Chance & 1X2 with live-conditioned fair odds (only actionable unsettled outcomes)
            if (prob1X in 0.06..0.95) {
                liveMarkets.add(evaluateMarket(raw, matchLabel, MarketType.DOUBLE_CHANCE_1X, deriveLiveBetclicOdd(prob1X), prob1X, sentiment.score))
            }
            if (probX2 in 0.06..0.95) {
                liveMarkets.add(evaluateMarket(raw, matchLabel, MarketType.DOUBLE_CHANCE_X2, deriveLiveBetclicOdd(probX2), probX2, sentiment.score))
            }
            if (prob12 in 0.15..0.95) {
                liveMarkets.add(evaluateMarket(raw, matchLabel, MarketType.DOUBLE_CHANCE_12, deriveLiveBetclicOdd(prob12), prob12, sentiment.score))
            }

            // Live Next-Goal Over (strictly above currentTotal — NEVER suggests already-scored lines!)
            val over1Line = liveOver1Threshold - 0.5
            val over1Code = "Mais ${formatHalfLine(over1Line)}"
            val over1Name = "Mais de ${formatHalfLine(over1Line)} Golos"
            if (probLiveOver1 in 0.08..0.95) {
                liveMarkets.add(
                    evaluateMarket(
                        raw, matchLabel, MarketType.OVER_15,
                        deriveLiveBetclicOdd(probLiveOver1), probLiveOver1, sentiment.score,
                        customCode = over1Code, customDisplayName = over1Name
                    )
                )
            }

            val over2Line = liveOver2Threshold - 0.5
            if (probLiveOver2 in 0.06..0.93) {
                liveMarkets.add(
                    evaluateMarket(
                        raw, matchLabel, MarketType.OVER_25,
                        deriveLiveBetclicOdd(probLiveOver2), probLiveOver2, sentiment.score,
                        customCode = "Mais ${formatHalfLine(over2Line)}",
                        customDisplayName = "Mais de ${formatHalfLine(over2Line)} Golos"
                    )
                )
            }

            // Live Safe Under (strictly above currentTotal — NEVER shows dead Under lines!)
            val underSafeLine = liveUnderSafeMax + 0.5
            if (probLiveUnderSafe in 0.10..0.95) {
                liveMarkets.add(
                    evaluateMarket(
                        raw, matchLabel, MarketType.UNDER_35,
                        deriveLiveBetclicOdd(probLiveUnderSafe), probLiveUnderSafe, sentiment.score,
                        customCode = "Menos ${formatHalfLine(underSafeLine)}",
                        customDisplayName = "Menos de ${formatHalfLine(underSafeLine)} Golos"
                    )
                )
            }

            val underTightLine = liveUnderTightMax + 0.5
            if (probLiveUnderTight in 0.08..0.94) {
                liveMarkets.add(
                    evaluateMarket(
                        raw, matchLabel, MarketType.UNDER_25,
                        deriveLiveBetclicOdd(probLiveUnderTight), probLiveUnderTight, sentiment.score,
                        customCode = "Menos ${formatHalfLine(underTightLine)}",
                        customDisplayName = "Menos de ${formatHalfLine(underTightLine)} Golos"
                    )
                )
            }

            if (prob1 in 0.04..0.95) {
                liveMarkets.add(evaluateMarket(raw, matchLabel, MarketType.HOME_WIN, deriveLiveBetclicOdd(prob1), prob1, sentiment.score))
            }
            if (prob2 in 0.04..0.95) {
                liveMarkets.add(evaluateMarket(raw, matchLabel, MarketType.AWAY_WIN, deriveLiveBetclicOdd(prob2), prob2, sentiment.score))
            }
            if (probX in 0.04..0.92) {
                liveMarkets.add(evaluateMarket(raw, matchLabel, MarketType.DRAW, deriveLiveBetclicOdd(probX), probX, sentiment.score))
            }

            // Only show BTTS / BTTS No if NOT already settled (at least one team still has 0 goals)
            if (hNow == 0 || aNow == 0) {
                if (probBtts in 0.06..0.94) {
                    liveMarkets.add(evaluateMarket(raw, matchLabel, MarketType.BTTS, deriveLiveBetclicOdd(probBtts), probBtts, sentiment.score))
                }
                if (probBttsNo in 0.06..0.94) {
                    liveMarkets.add(evaluateMarket(raw, matchLabel, MarketType.BTTS_NO, deriveLiveBetclicOdd(probBttsNo), probBttsNo, sentiment.score))
                }
            }

            liveMarkets.ifEmpty {
                listOf(
                    evaluateMarket(raw, matchLabel, MarketType.HOME_WIN, deriveLiveBetclicOdd(prob1), prob1, sentiment.score),
                    evaluateMarket(raw, matchLabel, MarketType.AWAY_WIN, deriveLiveBetclicOdd(prob2), prob2, sentiment.score)
                )
            }
        } else {
            // Pre-match: derive realistic Betclic.pt odds for Double Chance, Over 1.5, Under 2.5, BTTS No
            val odd1X = deriveBetclicOdd(mktP1 + mktPX, prob1X)
            val oddX2 = deriveBetclicOdd(mktPX + mktP2, probX2)
            val odd12 = deriveBetclicOdd(mktP1 + mktP2, prob12)
            val oddOver15 = deriveBetclicOdd(probOver15, probOver15)
            val oddUnder25 = deriveOppositeOdd(raw.oddOver25, probUnder25)
            val oddBttsNo = deriveOppositeOdd(raw.oddBtts, probBttsNo)

            listOf(
                evaluateMarket(raw, matchLabel, MarketType.DOUBLE_CHANCE_1X, odd1X, prob1X, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.DOUBLE_CHANCE_X2, oddX2, probX2, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.OVER_15, oddOver15, probOver15, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.UNDER_35, raw.oddUnder35, probUnder35, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.HOME_WIN, raw.odd1, prob1, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.AWAY_WIN, raw.odd2, prob2, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.DOUBLE_CHANCE_12, odd12, prob12, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.OVER_25, raw.oddOver25, probOver25, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.UNDER_25, oddUnder25, probUnder25, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.BTTS, raw.oddBtts, probBtts, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.BTTS_NO, oddBttsNo, probBttsNo, sentiment.score),
                evaluateMarket(raw, matchLabel, MarketType.DRAW, raw.oddX, probX, sentiment.score)
            )
        }

        val bestValue = markets
            .filter { it.market != MarketType.DRAW && it.trueProbability >= 0.45 && it.odd >= 1.12 }
            .maxByOrNull { eval ->
                val famRel = adaptiveProfile.reliabilityFor(AdaptiveQuantCalibrator.classifyFootballMarketFamily(eval.market.name))
                (eval.trueProbability * 0.62 + eval.edge * 1.65 + (sentiment.score / 100.0) * 0.12) * famRel
            }
            ?: markets.maxByOrNull { it.trueProbability }

        val safestMarkets = markets
            .filter { it.market != MarketType.DRAW && it.odd >= 1.10 }
            .sortedByDescending { eval ->
                val famRel = adaptiveProfile.reliabilityFor(AdaptiveQuantCalibrator.classifyFootballMarketFamily(eval.market.name))
                (eval.trueProbability * 0.78 + (eval.sentimentScore / 100.0) * 0.16 + eval.edge * 0.60) * famRel
            }
            .take(3)

        val valueOddsMarkets = markets
            .filter { eval ->
                eval.odd >= 1.25 &&
                    eval.edge >= adaptiveProfile.minEdgeThreshold &&
                    (eval.trueProbability >= 0.40 || (eval.market == MarketType.DRAW && eval.trueProbability >= 0.30 && eval.edge >= 0.03))
            }
            .sortedByDescending { it.edge * 1.8 + it.trueProbability * 0.35 }
            .take(3)

        val topScores = allScorelines.sortedByDescending { it.probability }.take(6)
        val top3Coverage = topScores.take(3).sumOf { it.probability }.coerceIn(0.0, 0.99)

        return MatchQuantAnalysis(
            rawMatch = raw,
            adjustedLambdaHome = lambdaHome,
            adjustedLambdaAway = lambdaAway,
            eloDiffWithHomeAdvantage = eloDiff,
            eloExpectedHomeScore = eloExpectedHome,
            scoreMatrix12x12 = matrix.map { it.toList() },
            prob1 = prob1,
            probX = probX,
            prob2 = prob2,
            probOver15 = if (raw.isLive) probLiveOver1 else probOver15,
            probOver25 = if (raw.isLive) probLiveOver2 else probOver25,
            probUnder25 = if (raw.isLive) probLiveUnderTight else probUnder25,
            probUnder35 = if (raw.isLive) probLiveUnderSafe else probUnder35,
            probBtts = probBtts,
            sentiment = sentiment,
            markets = markets,
            bestValueMarket = bestValue,
            safestMarkets = safestMarkets,
            topScorelines = topScores,
            valueOddsMarkets = valueOddsMarkets,
            exactScoreTop3CoverageProb = top3Coverage
        )
    }

    private fun buildLiveShiftedMatrix(
        hNow: Int,
        aNow: Int,
        remLambdaHome: Double,
        remLambdaAway: Double
    ): Array<DoubleArray> {
        val remMatrix = buildDixonColesMatrix(remLambdaHome, remLambdaAway, DIXON_COLES_RHO)
        val shifted = Array(MATRIX_SIZE) { DoubleArray(MATRIX_SIZE) }
        var total = 0.0
        for (dh in 0 until MATRIX_SIZE) {
            for (da in 0 until MATRIX_SIZE) {
                val fh = (hNow + dh).coerceAtMost(MATRIX_SIZE - 1)
                val fa = (aNow + da).coerceAtMost(MATRIX_SIZE - 1)
                val p = remMatrix[dh][da]
                shifted[fh][fa] += p
                total += p
            }
        }
        if (total > 0.0) {
            for (h in 0 until MATRIX_SIZE) {
                for (a in 0 until MATRIX_SIZE) {
                    shifted[h][a] /= total
                }
            }
        }
        return shifted
    }

    private fun parseLiveScore(scoreText: String): Pair<Int, Int> {
        val m = Regex("(\\d+)\\s*-\\s*(\\d+)").find(scoreText)
        val h = m?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, MATRIX_SIZE - 1) ?: 0
        val a = m?.groupValues?.getOrNull(2)?.toIntOrNull()?.coerceIn(0, MATRIX_SIZE - 1) ?: 0
        return h to a
    }

    private fun parseLiveClock(scoreText: String): Pair<Int, Boolean> {
        val upper = scoreText.uppercase(Locale.ROOT)
        if (upper.contains("HT") || upper.contains("HALFTIME") || upper.contains("INT")) {
            return 45 to true
        }
        val minMatch = Regex("(\\d{1,3})\\s*['+]").find(scoreText)
        val min = minMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 95) ?: 35
        return min to false
    }

    private fun deriveLiveBetclicOdd(prob: Double): Double {
        val p = prob.coerceIn(0.04, 0.94)
        return roundCents((1.0 / (p * BETCLIC_MARGIN)).coerceIn(1.06, 20.0))
    }

    private fun formatHalfLine(line: Double): String = String.format(Locale.US, "%.1f", line)

    private fun computeFootballSentiment(
        raw: RawMatchData,
        modelP1: Double,
        modelP2: Double,
        mktP1: Double,
        mktP2: Double,
        probOver15: Double,
        liveOverLabel: String? = null
    ): MarketSentimentInfo {
        val modelFavHome = modelP1 >= modelP2
        val mktFavHome = mktP1 >= mktP2
        val agreement = modelFavHome == mktFavHome
        val favStrength = max(mktP1, mktP2)
        val divergence = abs(modelP1 - mktP1) + abs(modelP2 - mktP2)

        val baseFromOdds = when {
            agreement && favStrength >= 0.58 && divergence < 0.16 -> 84
            agreement && favStrength >= 0.48 && divergence < 0.22 -> 74
            agreement && probOver15 >= 0.74 -> 70
            agreement -> 64
            else -> 46
        }
        val blendedScore = if (raw.marketSentimentNote.isNotBlank()) {
            ((baseFromOdds * 0.55) + (raw.marketSentimentScore.coerceIn(20, 96) * 0.45)).toInt().coerceIn(25, 96)
        } else {
            baseFromOdds.coerceIn(25, 96)
        }

        val level = when {
            blendedScore >= 78 -> SentimentLevel.STRONG_CONSENSUS
            blendedScore >= 64 -> SentimentLevel.FAVORABLE
            blendedScore >= 50 -> SentimentLevel.BALANCED
            else -> SentimentLevel.CAUTION
        }

        val favoredSide = when {
            mktP1 >= 0.52 -> "Casa (${raw.equipaCasa.take(14)})"
            mktP2 >= 0.52 -> "Fora (${raw.equipaFora.take(14)})"
            probOver15 >= 0.70 -> "Golos (${liveOverLabel ?: "Mais 1.5"})"
            else -> "Jogo Equilibrado"
        }

        val autoSummary = when (level) {
            SentimentLevel.STRONG_CONSENSUS ->
                "Forte consenso entre estatística e mercado a favor de $favoredSide."
            SentimentLevel.FAVORABLE ->
                "Tendência favorável e alinhada com o momento atual em $favoredSide."
            SentimentLevel.BALANCED ->
                "Jogo dividido — preferir Dupla Hipótese (1X/X2) ou linhas de golos ativas."
            SentimentLevel.CAUTION ->
                "Divergência entre estatística e odds do mercado — cautela recomendada."
        }

        val resolvedSummary = when {
            raw.isKickoffElapsedNoFeed ->
                "Jogo já em curso sem marcador automático — abre na Matriz para sincronizar o resultado atual."
            raw.isLive -> autoSummary
            else -> raw.marketSentimentNote.ifBlank { autoSummary }
        }

        return MarketSentimentInfo(
            level = level,
            score = blendedScore,
            favoredSide = favoredSide,
            summary = resolvedSummary
        )
    }

    private fun deriveBetclicOdd(marketProb: Double, fallbackProb: Double): Double {
        val p = (marketProb * 0.70 + fallbackProb * 0.30).coerceIn(0.06, 0.92)
        return roundCents((1.0 / (p * BETCLIC_MARGIN)).coerceIn(1.06, 15.0))
    }

    private fun deriveOppositeOdd(knownOdd: Double, oppositeTrueProb: Double): Double {
        val safeKnown = max(1.05, knownOdd)
        val impliedKnown = 1.0 / safeKnown
        val impliedOpp = (BETCLIC_MARGIN - impliedKnown).coerceIn(0.08, 0.90)
        val blended = (impliedOpp * 0.65 + oppositeTrueProb * 0.35).coerceIn(0.08, 0.90)
        return roundCents((1.0 / (blended * 1.03)).coerceIn(1.08, 12.0))
    }

    fun buildDixonColesMatrix(
        lambdaHome: Double,
        lambdaAway: Double,
        rho: Double = DIXON_COLES_RHO
    ): Array<DoubleArray> {
        val homePmfs = DoubleArray(MATRIX_SIZE) { k -> poissonPmf(k, lambdaHome) }
        val awayPmfs = DoubleArray(MATRIX_SIZE) { k -> poissonPmf(k, lambdaAway) }

        val matrix = Array(MATRIX_SIZE) { DoubleArray(MATRIX_SIZE) }
        var sum = 0.0

        for (h in 0 until MATRIX_SIZE) {
            for (a in 0 until MATRIX_SIZE) {
                val tau = dixonColesTau(h, a, lambdaHome, lambdaAway, rho)
                val p = max(0.0, homePmfs[h] * awayPmfs[a] * tau)
                matrix[h][a] = p
                sum += p
            }
        }

        if (sum > 0.0) {
            for (h in 0 until MATRIX_SIZE) {
                for (a in 0 until MATRIX_SIZE) {
                    matrix[h][a] /= sum
                }
            }
        }
        return matrix
    }

    private fun poissonPmf(k: Int, lambda: Double): Double {
        if (lambda <= 0.0) return if (k == 0) 1.0 else 0.0
        return exp(k * ln(lambda) - lambda - logFactorials[k])
    }

    private fun dixonColesTau(
        homeGoals: Int,
        awayGoals: Int,
        lambda: Double,
        mu: Double,
        rho: Double
    ): Double {
        val rawTau = when {
            homeGoals == 0 && awayGoals == 0 -> 1.0 - (lambda * mu * rho)
            homeGoals == 0 && awayGoals == 1 -> 1.0 + (lambda * rho)
            homeGoals == 1 && awayGoals == 0 -> 1.0 + (mu * rho)
            homeGoals == 1 && awayGoals == 1 -> 1.0 - rho
            else -> 1.0
        }
        return max(0.01, rawTau)
    }

    private fun evaluateMarket(
        raw: RawMatchData,
        matchLabel: String,
        market: MarketType,
        odd: Double,
        trueProb: Double,
        sentimentScore: Int,
        customCode: String? = null,
        customDisplayName: String? = null
    ): MarketEvaluation {
        val safeOdd = max(1.01, odd)
        val impliedProb = 1.0 / safeOdd
        val edge = trueProb - impliedProb
        val evReal = (trueProb * (safeOdd - 1.0)) - (1.0 - trueProb)
        val evFreebet = trueProb * (safeOdd - 1.0)

        val b = safeOdd - 1.0
        val q = 1.0 - trueProb
        val fullKelly = if (b > 0.0) ((b * trueProb) - q) / b else 0.0
        val quarterKelly = max(0.0, fullKelly * QUARTER_KELLY_MULTIPLIER).coerceAtMost(MAX_KELLY_CAP)

        return MarketEvaluation(
            matchId = raw.id,
            matchLabel = matchLabel,
            competition = raw.competicao,
            kickoffWet = raw.dataHoraWet,
            market = market,
            odd = safeOdd,
            trueProbability = trueProb,
            impliedProbability = impliedProb,
            edge = edge,
            evPerEuroReal = evReal,
            evPerEuroFreebet = evFreebet,
            quarterKellyFraction = quarterKelly,
            sentimentScore = sentimentScore,
            customCode = customCode,
            customDisplayName = customDisplayName
        )
    }

    /**
     * Probability-First + Market-Sentiment + Self-Learning Adaptive 3-Slip Portfolio Builder.
     * Automatically adapts leg selection, market-family weights, and minimum Betclic odds margin
     * from [adaptiveProfile] whenever historical settled slips miss or excel.
     */
    fun buildAnalysisBundle(
        fetchResult: GroundedFetchResult,
        stakeMode: StakeMode,
        totalBudget: Double,
        adaptiveProfile: AdaptiveLearningProfile = AdaptiveLearningProfile.DEFAULT,
        riskPercentPerBet: Double = DEFAULT_RISK_PERCENT_PER_BET
    ): AnalysisBundle {
        val safeBudget = totalBudget.coerceAtLeast(1.0)
        val analyzedMatches = fetchResult.matches.map { analyzeMatch(it, adaptiveProfile) }
        val (stake1, stake2, stake3, protectedCash) = computeStakeAllocation(stakeMode, safeBudget, riskPercentPerBet)

        val highProbMarkets = setOf(
            MarketType.DOUBLE_CHANCE_1X,
            MarketType.DOUBLE_CHANCE_X2,
            MarketType.OVER_15,
            MarketType.UNDER_35,
            MarketType.HOME_WIN,
            MarketType.AWAY_WIN,
            MarketType.DOUBLE_CHANCE_12
        )

        fun famReliability(eval: MarketEvaluation): Double {
            val fam = AdaptiveQuantCalibrator.classifyFootballMarketFamily(eval.market.name)
            return adaptiveProfile.reliabilityFor(fam)
        }

        // Anti-Trap & Live-Playability Pool: exclude late live matches (>=78') and CAUTION traps
        fun isLateLockedLive(m: MatchQuantAnalysis): Boolean {
            if (m.rawMatch.isKickoffElapsedNoFeed) return true
            if (!m.rawMatch.isLive) return false
            val minMatch = Regex("(\\d{1,3})\\s*['+]").find(m.rawMatch.liveScoreText)
            val minute = minMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 35
            return minute >= 78
        }
        val playablePool = analyzedMatches.filter { !isLateLockedLive(it) }
            .ifEmpty { analyzedMatches }
        val nonCautionPool = playablePool.filter { it.sentiment.level != SentimentLevel.CAUTION }
            .let { if (it.size >= 2) it else playablePool }

        // Adaptive hit-probability floor & odd margin floors
        val slip1ProbFloor = (0.68 + (adaptiveProfile.minSelectionProbFloor - 0.50).coerceAtLeast(0.0) * 0.50).coerceIn(0.66, 0.74)
        val slip2OddMin = adaptiveProfile.minOddMargin.coerceIn(1.30, 1.50)
        val slip2ProbFloor = adaptiveProfile.minSelectionProbFloor.coerceIn(0.52, 0.62)

        // BOLETIM 1: Alta Probabilidade & Consenso (2-3 jogos, ZERO Empates X)
        val slip1Candidates = nonCautionPool.mapNotNull { m ->
            val pool = m.markets.filter {
                it.market in highProbMarkets &&
                    it.trueProbability >= slip1ProbFloor &&
                    it.odd >= 1.18
            }.ifEmpty {
                m.markets.filter { it.market != MarketType.DRAW && it.trueProbability >= 0.64 && it.odd >= 1.16 }
            }.ifEmpty {
                m.markets.filter { it.market != MarketType.DRAW && it.odd >= 1.12 }
            }
            pool.maxByOrNull { eval ->
                val antiJuiceBonus = if (eval.edge >= 0.0) eval.edge * 1.25 else eval.edge * 1.65
                val betclicPop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.FOOTBALL, m.rawMatch.competicao)
                ((eval.trueProbability * 1.38) + (m.sentiment.score / 100.0) * 0.38 * adaptiveProfile.sentimentWeight + antiJuiceBonus + betclicPop) * famReliability(eval)
            }
        }.sortedByDescending {
            val betclicPop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.FOOTBALL, it.competition)
            (it.trueProbability * 1.32 + (it.sentimentScore / 100.0) * 0.36 + (it.edge * 0.95) + betclicPop) * famReliability(it)
        }
        val slip1Legs = slip1Candidates.take(min(3, max(2, slip1Candidates.size)))
        val slip1MatchIds = slip1Legs.map { it.matchId }.toSet()

        // BOLETIM 2: Valor +EV & Margem de Odd Betclic (garante margem de odd >= slip2OddMin)
        val slip2BasePool = if (nonCautionPool.size >= 5) {
            val fresh = nonCautionPool.filter { it.rawMatch.id !in slip1MatchIds }
            if (fresh.size >= 3) fresh else nonCautionPool
        } else {
            nonCautionPool
        }
        val slip2Candidates = slip2BasePool.mapNotNull { m ->
            val pool = m.markets.filter {
                it.market != MarketType.DRAW &&
                    it.trueProbability >= slip2ProbFloor &&
                    it.odd in slip2OddMin..2.40
            }.ifEmpty {
                m.markets.filter { it.market != MarketType.DRAW && it.trueProbability >= 0.48 && it.odd >= 1.28 }
            }.ifEmpty {
                m.markets.filter { it.market != MarketType.DRAW }
            }
            pool.maxByOrNull { eval ->
                val directFavBonus = if (eval.market == MarketType.HOME_WIN || eval.market == MarketType.AWAY_WIN) 0.05 else 0.0
                val freshMatchBonus = if (m.rawMatch.id !in slip1MatchIds) 0.06 else 0.0
                val valueBonus = if (eval.isValueOdd) 0.09 else 0.0
                val betclicPop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.FOOTBALL, m.rawMatch.competicao)
                ((eval.trueProbability * 1.05) + (m.sentiment.score / 100.0) * 0.32 * adaptiveProfile.sentimentWeight + (eval.edge * 1.55) + directFavBonus + freshMatchBonus + valueBonus + betclicPop) * famReliability(eval)
            }
        }.sortedByDescending {
            val betclicPop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.FOOTBALL, it.competition)
            (it.trueProbability * 1.02 + (it.sentimentScore / 100.0) * 0.30 + it.edge * 1.45 + betclicPop) * famReliability(it)
        }
        val slip2Legs = slip2Candidates.take(min(3, max(2, slip2Candidates.size)))

        // BOLETIM 3: Múltipla Otimizada (Base 4 jogos / Completa) — Prioriza +EV com margem de odd rentável
        val slip3Candidates = analyzedMatches.mapNotNull { m ->
            val pool = m.markets.filter {
                it.market != MarketType.DRAW &&
                    it.trueProbability >= 0.48 &&
                    it.odd in slip2OddMin..2.75
            }.ifEmpty {
                m.markets.filter { it.market != MarketType.DRAW && it.odd >= 1.25 }
            }
            pool.maxByOrNull { eval ->
                val valueBonus = if (eval.isValueOdd) 0.08 else 0.0
                ((eval.trueProbability * 0.88) + (m.sentiment.score / 100.0) * 0.28 + (eval.edge * 1.50) + valueBonus) * famReliability(eval)
            } ?: m.markets.firstOrNull { it.market != MarketType.DRAW }
        }.sortedByDescending {
            (it.trueProbability + (it.sentimentScore / 100.0) * 0.26 + it.edge * 1.30) * famReliability(it)
        }

        val slip3BaseLegs = slip3Candidates.take(min(4, max(3, slip3Candidates.size)))
        val slip3FullLegs = slip3Candidates

        val adaptiveTag = if (adaptiveProfile.settledCount >= 2) " • ${adaptiveProfile.modeBadge}" else ""

        val slip1 = buildSlip(
            type = BetSlipType.VALUE_EV,
            title = "Boletim 1 • Âncora Anti-Margem$adaptiveTag",
            subtitle = "Seleções ≥${(slip1ProbFloor * 100).toInt()}% calibradas por Sentimento & histórico real • sem armadilhas",
            selections = slip1Legs,
            stake = stake1,
            stakeMode = stakeMode,
            isFullLeverageVariant = false
        )

        val slip2 = buildSlip(
            type = BetSlipType.SOLID_BASE,
            title = "Boletim 2 • Valor +EV & Margem Betclic",
            subtitle = "Odds ≥ @${String.format(Locale.US, "%.2f", slip2OddMin)} com edge positivo real e jogos diversificados",
            selections = slip2Legs,
            stake = stake2,
            stakeMode = stakeMode,
            isFullLeverageVariant = false
        )

        val slip3Base = buildSlip(
            type = BetSlipType.ALL_IN_LEVERAGE,
            title = "Boletim 3 • Múltipla Valor (Base)",
            subtitle = "Acumulada realista de ${slip3BaseLegs.size} jogos otimizada para Edge +EV & Sentimento",
            selections = slip3BaseLegs,
            stake = stake3,
            stakeMode = stakeMode,
            isFullLeverageVariant = false
        )

        val slip3Full = buildSlip(
            type = BetSlipType.ALL_IN_LEVERAGE,
            title = "Boletim 3 • Múltipla Completa",
            subtitle = "Acumulada alargada com os ${slip3FullLegs.size} jogos filtrados por probabilidade, valor e sentimento",
            selections = slip3FullLegs,
            stake = stake3,
            stakeMode = stakeMode,
            isFullLeverageVariant = true
        )

        val mcBase = runCorrelatedMonteCarlo(
            matches = analyzedMatches,
            slip1 = slip1,
            slip2 = slip2,
            slip3 = slip3Base,
            stakeMode = stakeMode,
            protectedCash = protectedCash,
            iterations = MONTE_CARLO_ITERATIONS
        )

        val mcFull = runCorrelatedMonteCarlo(
            matches = analyzedMatches,
            slip1 = slip1,
            slip2 = slip2,
            slip3 = slip3Full,
            stakeMode = stakeMode,
            protectedCash = protectedCash,
            iterations = MONTE_CARLO_ITERATIONS
        )

        return AnalysisBundle(
            cycleInfo = fetchResult.cycleInfo,
            stakeMode = stakeMode,
            totalBudget = safeBudget,
            matches = analyzedMatches,
            slip1 = slip1,
            slip2 = slip2,
            slip3Base = slip3Base,
            slip3Full = slip3Full,
            monteCarloBase = mcBase,
            monteCarloFull = mcFull,
            groundingSources = fetchResult.sources,
            searchQueries = fetchResult.searchQueries,
            modelSummaryNote = fetchResult.modelSummaryNote,
            adaptiveProfile = adaptiveProfile
        )
    }

    /**
     * Computes the automatic risk-managed stake for a single bet / multiple.
     * In REAL_BANKROLL mode, stakes [riskPercentPerBet]% of bankroll (default 3%, professional conservative risk).
     * In FREEBET mode, returns the full freebet or slip allocation.
     */
    fun computeSingleBetStake(
        stakeMode: StakeMode,
        totalBudget: Double,
        riskPercentPerBet: Double = DEFAULT_RISK_PERCENT_PER_BET
    ): Double {
        val safe = totalBudget.coerceAtLeast(1.0)
        return when (stakeMode) {
            StakeMode.FREEBET -> roundCents((safe * 0.40).coerceIn(0.50, safe))
            StakeMode.REAL_BANKROLL -> {
                val clampedRisk = riskPercentPerBet.coerceIn(0.5, 25.0)
                roundCents((safe * (clampedRisk / 100.0)).coerceIn(0.50, safe))
            }
        }
    }

    fun computeStakeAllocation(
        stakeMode: StakeMode,
        totalBudget: Double,
        riskPercentPerBet: Double = DEFAULT_RISK_PERCENT_PER_BET
    ): StakeAllocation {
        val safe = totalBudget.coerceAtLeast(1.0)
        return when (stakeMode) {
            StakeMode.FREEBET -> {
                val b1 = roundCents(safe * 0.40)
                val b2 = roundCents(safe * 0.40)
                val b3 = roundCents(safe - b1 - b2)
                StakeAllocation(b1, b2, b3, protectedCash = 0.0)
            }
            StakeMode.REAL_BANKROLL -> {
                val perSlip = computeSingleBetStake(stakeMode, safe, riskPercentPerBet)
                if (perSlip * 3.0 <= safe + 1e-6) {
                    val protectedCash = roundCents((safe - perSlip * 3.0).coerceAtLeast(0.0))
                    StakeAllocation(perSlip, perSlip, perSlip, protectedCash = protectedCash)
                } else {
                    val b1 = roundCents(safe / 3.0)
                    val b2 = roundCents(safe / 3.0)
                    val b3 = roundCents((safe - b1 - b2).coerceAtLeast(0.0))
                    StakeAllocation(b1, b2, b3, protectedCash = 0.0)
                }
            }
        }
    }

    data class StakeAllocation(
        val slip1Stake: Double,
        val slip2Stake: Double,
        val slip3Stake: Double,
        val protectedCash: Double
    )

    private fun buildSlip(
        type: BetSlipType,
        title: String,
        subtitle: String,
        selections: List<MarketEvaluation>,
        stake: Double,
        stakeMode: StakeMode,
        isFullLeverageVariant: Boolean
    ): GeneratedSlip {
        val combinedOdd = selections.fold(1.0) { acc, item -> acc * item.odd }
        val combinedTrueProb = selections.fold(1.0) { acc, item -> acc * item.trueProbability }
        val impliedCombinedProb = if (combinedOdd > 0.0) 1.0 / combinedOdd else 0.0
        val edgePercent = (combinedTrueProb - impliedCombinedProb) * 100.0

        val potentialGrossReturn = when (stakeMode) {
            StakeMode.FREEBET -> stake * (combinedOdd - 1.0)
            StakeMode.REAL_BANKROLL -> stake * combinedOdd
        }
        val potentialNetProfit = stake * (combinedOdd - 1.0)

        val expectedValue = when (stakeMode) {
            StakeMode.FREEBET -> combinedTrueProb * (combinedOdd - 1.0) * stake
            StakeMode.REAL_BANKROLL -> (combinedTrueProb * (combinedOdd - 1.0) * stake) - ((1.0 - combinedTrueProb) * stake)
        }

        return GeneratedSlip(
            type = type,
            title = title,
            subtitle = subtitle,
            selections = selections,
            combinedOdd = roundCents(combinedOdd),
            combinedTrueProb = combinedTrueProb,
            stake = stake,
            stakeMode = stakeMode,
            potentialGrossReturn = roundCents(max(0.0, potentialGrossReturn)),
            potentialNetProfit = roundCents(max(0.0, potentialNetProfit)),
            expectedValue = roundCents(expectedValue),
            edgePercent = edgePercent,
            isFullLeverageVariant = isFullLeverageVariant
        )
    }

    fun runCorrelatedMonteCarlo(
        matches: List<MatchQuantAnalysis>,
        slip1: GeneratedSlip,
        slip2: GeneratedSlip,
        slip3: GeneratedSlip,
        stakeMode: StakeMode,
        protectedCash: Double,
        iterations: Int = MONTE_CARLO_ITERATIONS,
        seed: Long = 20261119L
    ): MonteCarloReport {
        val deployedStake = slip1.stake + slip2.stake + slip3.stake
        if (matches.isEmpty() || iterations <= 0) {
            return MonteCarloReport(
                iterations = iterations,
                probAtLeastOneWin = 0.0,
                probSlip1Win = 0.0,
                probSlip2Win = 0.0,
                probSlip3Win = 0.0,
                probAllThreeWin = 0.0,
                expectedNetReturn = 0.0,
                expectedRoiPercent = 0.0,
                percentile95Return = 0.0,
                bankrollProtectedAmount = protectedCash,
                totalDeployedStake = deployedStake,
                histogramLabels = listOf("0", "1", "2", "3"),
                histogramFrequencies = listOf(1f, 0f, 0f, 0f)
            )
        }

        val matchIndexMap = HashMap<String, Int>(matches.size)
        val matchCdfs = Array(matches.size) { idx ->
            matchIndexMap[matches[idx].rawMatch.id] = idx
            val flatCdf = DoubleArray(MATRIX_SIZE * MATRIX_SIZE)
            var running = 0.0
            var pos = 0
            for (h in 0 until MATRIX_SIZE) {
                val row = matches[idx].scoreMatrix12x12[h]
                for (a in 0 until MATRIX_SIZE) {
                    running += row[a]
                    flatCdf[pos++] = running
                }
            }
            if (flatCdf.isNotEmpty()) flatCdf[flatCdf.lastIndex] = 1.0
            flatCdf
        }

        fun compileLegs(slip: GeneratedSlip): Pair<IntArray, Array<MarketType>> {
            val mIndices = IntArray(slip.selections.size)
            val mMarkets = Array(slip.selections.size) { MarketType.HOME_WIN }
            slip.selections.forEachIndexed { i, leg ->
                mIndices[i] = matchIndexMap[leg.matchId] ?: -1
                mMarkets[i] = leg.market
            }
            return mIndices to mMarkets
        }

        val (s1MatchIdx, s1Markets) = compileLegs(slip1)
        val (s2MatchIdx, s2Markets) = compileLegs(slip2)
        val (s3MatchIdx, s3Markets) = compileLegs(slip3)

        val sampledHome = IntArray(matches.size)
        val sampledAway = IntArray(matches.size)
        val netReturns = DoubleArray(iterations)

        val winReturn1 = slip1.potentialGrossReturn
        val winReturn2 = slip2.potentialGrossReturn
        val winReturn3 = slip3.potentialGrossReturn
        val costBasis = if (stakeMode == StakeMode.FREEBET) 0.0 else deployedStake

        var atLeastOneWins = 0
        var s1Wins = 0
        var s2Wins = 0
        var s3Wins = 0
        var allThreeWins = 0
        var sumNetReturn = 0.0
        val hitCounts = IntArray(4)
        val rng = Random(seed)

        for (iter in 0 until iterations) {
            for (m in 0 until matches.size) {
                val u = rng.nextDouble()
                val cdf = matchCdfs[m]
                var lo = 0
                var hi = cdf.size - 1
                while (lo < hi) {
                    val mid = (lo + hi) ushr 1
                    if (cdf[mid] < u) lo = mid + 1 else hi = mid
                }
                sampledHome[m] = lo / MATRIX_SIZE
                sampledAway[m] = lo % MATRIX_SIZE
            }

            val w1 = evaluateCompiledSlip(s1MatchIdx, s1Markets, sampledHome, sampledAway)
            val w2 = evaluateCompiledSlip(s2MatchIdx, s2Markets, sampledHome, sampledAway)
            val w3 = evaluateCompiledSlip(s3MatchIdx, s3Markets, sampledHome, sampledAway)

            var winsThisIter = 0
            var grossPayout = 0.0
            if (w1) {
                s1Wins++
                winsThisIter++
                grossPayout += winReturn1
            }
            if (w2) {
                s2Wins++
                winsThisIter++
                grossPayout += winReturn2
            }
            if (w3) {
                s3Wins++
                winsThisIter++
                grossPayout += winReturn3
            }

            if (winsThisIter >= 1) atLeastOneWins++
            if (winsThisIter == 3) allThreeWins++
            hitCounts[winsThisIter]++

            val net = grossPayout - costBasis
            netReturns[iter] = net
            sumNetReturn += net
        }

        netReturns.sort()
        val p95Index = ((iterations * 0.95).toInt()).coerceIn(0, iterations - 1)
        val expectedNet = sumNetReturn / iterations.toDouble()
        val expectedRoi = if (deployedStake > 0.0) (expectedNet / deployedStake) * 100.0 else 0.0

        return MonteCarloReport(
            iterations = iterations,
            probAtLeastOneWin = atLeastOneWins.toDouble() / iterations,
            probSlip1Win = s1Wins.toDouble() / iterations,
            probSlip2Win = s2Wins.toDouble() / iterations,
            probSlip3Win = s3Wins.toDouble() / iterations,
            probAllThreeWin = allThreeWins.toDouble() / iterations,
            expectedNetReturn = expectedNet,
            expectedRoiPercent = expectedRoi,
            percentile95Return = netReturns[p95Index],
            bankrollProtectedAmount = protectedCash,
            totalDeployedStake = deployedStake,
            histogramLabels = listOf("0 Boletins", "1 Boletim", "2 Boletins", "3 Boletins"),
            histogramFrequencies = hitCounts.map { it.toFloat() / iterations.toFloat() }
        )
    }

    private fun evaluateCompiledSlip(
        matchIndices: IntArray,
        markets: Array<MarketType>,
        sampledHome: IntArray,
        sampledAway: IntArray
    ): Boolean {
        if (matchIndices.isEmpty()) return false
        for (i in matchIndices.indices) {
            val idx = matchIndices[i]
            if (idx < 0) return false
            val h = sampledHome[idx]
            val a = sampledAway[idx]
            val tot = h + a
            val hit = when (markets[i]) {
                MarketType.HOME_WIN -> h > a
                MarketType.DRAW -> h == a
                MarketType.AWAY_WIN -> h < a
                MarketType.DOUBLE_CHANCE_1X -> h >= a
                MarketType.DOUBLE_CHANCE_X2 -> a >= h
                MarketType.DOUBLE_CHANCE_12 -> h != a
                MarketType.OVER_15 -> tot >= 2
                MarketType.OVER_25 -> tot >= 3
                MarketType.UNDER_25 -> tot <= 2
                MarketType.UNDER_35 -> tot <= 3
                MarketType.BTTS -> h >= 1 && a >= 1
                MarketType.BTTS_NO -> h == 0 || a == 0
            }
            if (!hit) return false
        }
        return true
    }

    private fun roundCents(value: Double): Double = round(value * 100.0) / 100.0
}
