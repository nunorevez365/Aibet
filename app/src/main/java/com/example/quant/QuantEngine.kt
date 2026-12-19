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
    const val DEFAULT_BANKROLL_EUR = 10.0
    const val DEFAULT_FREEBET_EUR = 5.0
    const val DEFAULT_RISK_PERCENT_PER_BET = 5.0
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

        val liveNote = if (raw.isLive && !raw.isKickoffElapsedNoFeed && raw.liveScoreText.isNotBlank()) {
            "Ao Vivo ${raw.liveScoreText} • Valor Live Verificado"
        } else {
            ""
        }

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
            customDisplayName = customDisplayName,
            isLive = raw.isLive && !raw.isKickoffElapsedNoFeed,
            liveScoreText = if (raw.isLive && !raw.isKickoffElapsedNoFeed) raw.liveScoreText else "",
            liveWorthinessNote = liveNote
        )
    }

    enum class MatchSlipEligibility {
        PRE_MATCH_CLEAN,
        LIVE_WORTHY,
        EXCLUDED_STARTED_OR_UNWORTHY
    }

    /**
     * Real-time kickoff & live-score worthiness check executed at the exact moment slips are generated:
     * - EXCLUDED: already started with no score feed, kickoff < 3 min away or already elapsed,
     *   OR live match past 58', OR already >= 3 total goals, OR already >= 2-goal margin (odds dead/volatile).
     * - LIVE_WORTHY: confirmed live score with minute < 58', totalGoals <= 2, goalDiff <= 1 (e.g. 0-0, 1-0, 0-1, 1-1).
     * - PRE_MATCH_CLEAN: upcoming fixture with kickoff safely in the future (preferred 100% first for slips).
     */
    fun evaluateMatchSlipEligibility(
        raw: RawMatchData,
        nowMillis: Long = System.currentTimeMillis()
    ): MatchSlipEligibility {
        if (raw.isKickoffElapsedNoFeed) return MatchSlipEligibility.EXCLUDED_STARTED_OR_UNWORTHY
        if (!raw.isLive) {
            if (raw.kickoffMillis > 0L && nowMillis >= raw.kickoffMillis - 3L * 60_000L) {
                return MatchSlipEligibility.EXCLUDED_STARTED_OR_UNWORTHY
            }
            return MatchSlipEligibility.PRE_MATCH_CLEAN
        }
        val (hNow, aNow) = parseLiveScore(raw.liveScoreText)
        val (minute, isHt) = parseLiveClock(raw.liveScoreText)
        val totalGoals = hNow + aNow
        val goalDiff = abs(hNow - aNow)
        val effectiveMin = if (isHt) 45 else minute
        if (effectiveMin >= 58 || totalGoals >= 3 || goalDiff >= 2) {
            return MatchSlipEligibility.EXCLUDED_STARTED_OR_UNWORTHY
        }
        return MatchSlipEligibility.LIVE_WORTHY
    }

    /**
     * Probability-First + Market-Sentiment + Self-Learning Adaptive 6-Slip Zero-Repeat Portfolio Builder (v2.7.0).
     * Eliminates correlated multi-slip blowups by reserving unique matches per slip (0 repeated matches whenever
     * >= 12 matches are available, and never repeating the same match+market family even on quiet days).
     * Automatically blocks repeatedly losing market families, penalizes cold leagues, and tightens odd caps
     * whenever [adaptiveProfile] detects negative ROI or a losing streak.
     */
    fun buildAnalysisBundle(
        fetchResult: GroundedFetchResult,
        stakeMode: StakeMode,
        totalBudget: Double,
        adaptiveProfile: AdaptiveLearningProfile = AdaptiveLearningProfile.DEFAULT,
        riskPercentPerBet: Double = DEFAULT_RISK_PERCENT_PER_BET,
        nowMillis: Long = System.currentTimeMillis()
    ): AnalysisBundle {
        val safeBudget = totalBudget.coerceAtLeast(1.0)
        val analyzedMatches = fetchResult.matches.map { analyzeMatch(it, adaptiveProfile) }

        val anchorMarkets = setOf(
            MarketType.DOUBLE_CHANCE_1X,
            MarketType.DOUBLE_CHANCE_X2,
            MarketType.OVER_15,
            MarketType.UNDER_35,
            MarketType.HOME_WIN,
            MarketType.AWAY_WIN,
            MarketType.DOUBLE_CHANCE_12
        )
        val protectionMarkets = setOf(
            MarketType.DOUBLE_CHANCE_1X,
            MarketType.DOUBLE_CHANCE_X2,
            MarketType.HOME_WIN,
            MarketType.AWAY_WIN,
            MarketType.DOUBLE_CHANCE_12,
            MarketType.UNDER_35
        )
        val safeGoalsMarkets = setOf(
            MarketType.OVER_15,
            MarketType.UNDER_35,
            MarketType.UNDER_25,
            MarketType.OVER_25
        )
        val allNonDrawMarkets = setOf(
            MarketType.DOUBLE_CHANCE_1X,
            MarketType.DOUBLE_CHANCE_X2,
            MarketType.DOUBLE_CHANCE_12,
            MarketType.OVER_15,
            MarketType.UNDER_35,
            MarketType.HOME_WIN,
            MarketType.AWAY_WIN,
            MarketType.UNDER_25,
            MarketType.OVER_25,
            MarketType.BTTS,
            MarketType.BTTS_NO
        )

        fun famOf(eval: MarketEvaluation): String =
            AdaptiveQuantCalibrator.classifyFootballMarketFamily(eval.market.name)

        fun famReliability(eval: MarketEvaluation): Double =
            adaptiveProfile.reliabilityFor(famOf(eval))

        fun isBlocked(eval: MarketEvaluation): Boolean =
            adaptiveProfile.isMarketBlocked(famOf(eval))

        fun leagueRel(competition: String): Double =
            adaptiveProfile.leagueReliabilityFor(competition)

        // Real-Time Kickoff & Live-Score Worthiness Partitioning (v2.7.2):
        // 1) Strictly exclude elapsed-no-feed, <3 min to kickoff, late live (>=58'), >=3 goals, or >=2 goal margin.
        // 2) Prioritize 100% PRE-MATCH fixtures first; only tap LIVE_WORTHY fixtures when pre-match games run out.
        val eligibilityById = analyzedMatches.associate {
            it.rawMatch.id to evaluateMatchSlipEligibility(it.rawMatch, nowMillis)
        }
        val preMatchCleanAll = analyzedMatches.filter {
            eligibilityById[it.rawMatch.id] == MatchSlipEligibility.PRE_MATCH_CLEAN
        }
        val liveWorthyAll = analyzedMatches.filter {
            eligibilityById[it.rawMatch.id] == MatchSlipEligibility.LIVE_WORTHY
        }
        val playablePool = (preMatchCleanAll + liveWorthyAll)
            .ifEmpty { analyzedMatches.filter { !it.rawMatch.isKickoffElapsedNoFeed } }
            .ifEmpty { analyzedMatches }

        val bookieVerifiedPool = playablePool.filter {
            BetclicMatchFinderHelper.isBetclicBetanoPtVerified(SportMode.FOOTBALL, it.rawMatch.competicao)
        }.let { if (it.size >= 4) it else playablePool }
        val nonCautionPool = bookieVerifiedPool.filter { it.sentiment.level != SentimentLevel.CAUTION }
            .let { if (it.size >= 4) it else bookieVerifiedPool }
        // Dedicated Pre-Match-First subpools so live games NEVER jump ahead of clean upcoming games!
        val preMatchPrimaryPool = nonCautionPool.filter {
            eligibilityById[it.rawMatch.id] == MatchSlipEligibility.PRE_MATCH_CLEAN
        }
        val preMatchVerifiedPool = bookieVerifiedPool.filter {
            eligibilityById[it.rawMatch.id] == MatchSlipEligibility.PRE_MATCH_CLEAN
        }
        val liveWorthyFallbackPool = nonCautionPool.filter {
            eligibilityById[it.rawMatch.id] == MatchSlipEligibility.LIVE_WORTHY
        }

        val isDefensive = adaptiveProfile.modeBadge == "AUTO-DEFESA"
        val adaptiveMaxOdd = adaptiveProfile.maxSelectionOdd.coerceIn(1.65, 2.15)
        val adaptiveMinOdd = adaptiveProfile.minOddMargin.coerceIn(1.14, 1.32)
        val probBoost = if (isDefensive) 0.03 else 0.0

        // Strict Zero-Repeat Reservation Trackers across all 6 slips
        val usedMatchIds = LinkedHashSet<String>()
        val usedMatchFamilyKeys = LinkedHashSet<String>()
        val usedMatchMarketKeys = LinkedHashSet<String>()
        val matchUsageCount = LinkedHashMap<String, Int>()

        fun scoreEval(
            m: MatchQuantAnalysis,
            eval: MarketEvaluation,
            probWeight: Double,
            edgeWeight: Double,
            sentimentBoost: Double,
            preferValueBonus: Boolean
        ): Double {
            val fam = famOf(eval)
            val rel = adaptiveProfile.reliabilityFor(fam)
            val lRel = leagueRel(m.rawMatch.competicao)
            val blockedPenalty = if (adaptiveProfile.isMarketBlocked(fam)) 0.45 else 1.0
            val boostedBonus = if (fam in adaptiveProfile.boostedMarketFamilies) 0.05 else 0.0
            val antiJuice = if (eval.edge >= 0.0) eval.edge * edgeWeight else eval.edge * (edgeWeight * 1.25)
            val valBonus = if (preferValueBonus && eval.isValueOdd) 0.08 else 0.0
            val popBonus = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.FOOTBALL, m.rawMatch.competicao)
            val sweetSpotBonus = when {
                eval.odd in 1.42..1.68 -> 0.16
                eval.odd in 1.35..1.42 -> 0.08
                eval.odd in 1.68..1.85 -> 0.07
                else -> 0.0
            }
            val rawScore = (eval.trueProbability * probWeight) +
                (m.sentiment.score / 100.0) * sentimentBoost * adaptiveProfile.sentimentWeight +
                antiJuice + valBonus + boostedBonus + popBonus + sweetSpotBonus
            return rawScore * rel * lRel * blockedPenalty
        }

        fun pickBestMarketForMatch(
            m: MatchQuantAnalysis,
            preferredMarkets: Set<MarketType>,
            probFloor: Double,
            minOdd: Double,
            maxOdd: Double,
            probWeight: Double,
            edgeWeight: Double,
            sentimentBoost: Double,
            preferValueBonus: Boolean,
            requireUnusedFamily: Boolean
        ): MarketEvaluation? {
            fun eligible(eval: MarketEvaluation): Boolean {
                if (eval.market == MarketType.DRAW) return false
                val mkKey = "${m.rawMatch.id}:${eval.market.name}"
                if (mkKey in usedMatchMarketKeys) return false
                if (requireUnusedFamily) {
                    val famKey = "${m.rawMatch.id}:${famOf(eval)}"
                    if (famKey in usedMatchFamilyKeys) return false
                }
                return true
            }

            val eligibleAll = m.markets.filter(::eligible)
            if (eligibleAll.isEmpty()) return null

            // Prefer non-blocked markets first so adaptive cooldown genuinely shifts away from losing markets!
            val nonBlocked = eligibleAll.filter { !isBlocked(it) }.ifEmpty { eligibleAll }

            val tier1 = nonBlocked.filter {
                it.market in preferredMarkets &&
                    it.trueProbability >= probFloor &&
                    it.odd in minOdd..maxOdd
            }
            val tier2 = tier1.ifEmpty {
                nonBlocked.filter {
                    it.market in anchorMarkets &&
                        it.trueProbability >= (probFloor - 0.06).coerceAtLeast(0.60) &&
                        it.odd in 1.14..maxOdd
                }
            }
            val tier3 = tier2.ifEmpty {
                nonBlocked.filter {
                    it.trueProbability >= 0.58 && it.odd in 1.12..(maxOdd + 0.15)
                }
            }
            val finalPool = tier3.ifEmpty {
                nonBlocked.filter { it.odd >= 1.12 }.ifEmpty { nonBlocked }
            }

            return finalPool.maxByOrNull {
                scoreEval(m, it, probWeight, edgeWeight, sentimentBoost, preferValueBonus)
            }
        }

        fun selectDistinctLegsForSlip(
            targetLegs: Int,
            preferredMarkets: Set<MarketType>,
            probFloor: Double,
            minOdd: Double,
            maxOdd: Double,
            probWeight: Double,
            edgeWeight: Double,
            sentimentBoost: Double,
            preferValueBonus: Boolean,
            allowSecondaryMarketReuseOnQuietDay: Boolean
        ): List<MarketEvaluation> {
            val chosen = mutableListOf<MarketEvaluation>()
            val chosenMatchIdsThisSlip = LinkedHashSet<String>()

            // Helper that picks the best candidate from a prioritized sequence of pools:
            // 1) Pre-Match Non-Caution -> 2) Pre-Match Verified -> 3) Live-Worthy Fallback (early close live only!)
            fun pickNextLeg(
                sourcePools: List<List<MatchQuantAnalysis>>,
                curProbFloor: Double,
                curMinOdd: Double,
                curMaxOdd: Double,
                leg1OddForComplement: Double?,
                allowReuseUpToTwo: Boolean
            ): Pair<MatchQuantAnalysis, MarketEvaluation>? {
                for (pool in sourcePools) {
                    val candidates = pool
                        .filter { m ->
                            m.rawMatch.id !in chosenMatchIdsThisSlip &&
                                if (allowReuseUpToTwo) {
                                    (matchUsageCount[m.rawMatch.id] ?: 0) < 2
                                } else {
                                    m.rawMatch.id !in usedMatchIds
                                }
                        }
                        .mapNotNull { m ->
                            val effectiveMinOdd = if (m.rawMatch.isLive) max(curMinOdd, 1.32) else curMinOdd
                            val effectiveProbFloor = if (m.rawMatch.isLive) max(curProbFloor, 0.62) else curProbFloor
                            pickBestMarketForMatch(
                                m = m,
                                preferredMarkets = preferredMarkets,
                                probFloor = effectiveProbFloor,
                                minOdd = effectiveMinOdd,
                                maxOdd = curMaxOdd,
                                probWeight = probWeight,
                                edgeWeight = edgeWeight,
                                sentimentBoost = sentimentBoost,
                                preferValueBonus = preferValueBonus,
                                requireUnusedFamily = allowReuseUpToTwo
                            )?.let { m to it }
                        }
                        .sortedByDescending { (m, eval) ->
                            val targetBonus = if (leg1OddForComplement != null) {
                                val comb = leg1OddForComplement * eval.odd
                                if (comb in 2.02..2.55) 0.16 else 0.0
                            } else 0.0
                            scoreEval(m, eval, probWeight, edgeWeight, sentimentBoost, preferValueBonus) + targetBonus
                        }
                    if (candidates.isNotEmpty()) return candidates.first()
                }
                return null
            }

            val prioritizedFreshPools = listOf(preMatchPrimaryPool, preMatchVerifiedPool, liveWorthyFallbackPool)

            // PASS 1A: Pick Leg 1 (strictly PRE-MATCH first, live-worthy only if pre-match exhausted!)
            pickNextLeg(
                sourcePools = prioritizedFreshPools,
                curProbFloor = probFloor,
                curMinOdd = minOdd,
                curMaxOdd = maxOdd,
                leg1OddForComplement = null,
                allowReuseUpToTwo = false
            )?.let { (m1, eval1) ->
                chosen.add(eval1)
                chosenMatchIdsThisSlip.add(m1.rawMatch.id)
            }

            // PASS 1B: Pick Leg 2 with complementary odd (~@2.02-@2.50 combined, strictly PRE-MATCH first!)
            while (chosen.size < targetLegs) {
                val leg1Odd = chosen.firstOrNull()?.odd ?: 1.42
                val idealLeg2MinOdd = (2.04 / leg1Odd.coerceAtLeast(1.15)).coerceIn(minOdd, maxOdd)
                val next = pickNextLeg(
                    sourcePools = prioritizedFreshPools,
                    curProbFloor = (probFloor - 0.05).coerceAtLeast(0.56),
                    curMinOdd = idealLeg2MinOdd,
                    curMaxOdd = maxOdd,
                    leg1OddForComplement = leg1Odd,
                    allowReuseUpToTwo = false
                ) ?: break
                chosen.add(next.second)
                chosenMatchIdsThisSlip.add(next.first.rawMatch.id)
            }

            // PASS 3 (Quiet-day fallback only): NEVER repeat same market/family; max 2 uses per match (pre-match first!)
            if (chosen.size < targetLegs && allowSecondaryMarketReuseOnQuietDay) {
                while (chosen.size < targetLegs) {
                    val leg1Odd = chosen.firstOrNull()?.odd ?: 1.42
                    val next = pickNextLeg(
                        sourcePools = prioritizedFreshPools,
                        curProbFloor = (probFloor - 0.04).coerceAtLeast(0.58),
                        curMinOdd = minOdd,
                        curMaxOdd = maxOdd,
                        leg1OddForComplement = leg1Odd,
                        allowReuseUpToTwo = true
                    ) ?: break
                    chosen.add(next.second)
                    chosenMatchIdsThisSlip.add(next.first.rawMatch.id)
                }
            }

            // Reserve chosen matches & market families globally
            for (leg in chosen) {
                usedMatchIds.add(leg.matchId)
                usedMatchFamilyKeys.add("${leg.matchId}:${famOf(leg)}")
                usedMatchMarketKeys.add("${leg.matchId}:${leg.market.name}")
                matchUsageCount[leg.matchId] = (matchUsageCount[leg.matchId] ?: 0) + 1
            }
            return chosen
        }

        val adaptiveTag = if (adaptiveProfile.settledCount >= 2) " • ${adaptiveProfile.modeBadge}" else ""
        val goalsBlocked = adaptiveProfile.isMarketBlocked(AdaptiveQuantCalibrator.FAMILY_FOOTBALL_GOALS)

        data class SlipBlueprint(
            val type: BetSlipType,
            val title: String,
            val subtitle: String,
            val legs: List<MarketEvaluation>
        )

        val blueprints = mutableListOf<SlipBlueprint>()

        // BOLETIM 1: Dupla Âncora Máxima (2 jogos exclusivos de alta probabilidade com odd rentável)
        val legs1 = selectDistinctLegsForSlip(
            targetLegs = 2,
            preferredMarkets = anchorMarkets,
            probFloor = (0.71 + probBoost).coerceIn(0.69, 0.78),
            minOdd = 1.28,
            maxOdd = min(1.70, adaptiveMaxOdd),
            probWeight = 1.62,
            edgeWeight = 1.05,
            sentimentBoost = 0.36,
            preferValueBonus = false,
            allowSecondaryMarketReuseOnQuietDay = false
        )
        if (legs1.isNotEmpty()) {
            blueprints.add(
                SlipBlueprint(
                    type = BetSlipType.VALUE_EV,
                    title = "Boletim 1 • Dupla Âncora Máxima$adaptiveTag",
                    subtitle = "2 jogos exclusivos de máxima probabilidade Betclic/Betano PT • alvo odd ~@2.00+",
                    legs = legs1
                )
            )
        }

        // BOLETIM 2: Dupla Proteção & Favoritos (2 jogos 100% diferentes do Boletim 1)
        val legs2 = selectDistinctLegsForSlip(
            targetLegs = 2,
            preferredMarkets = protectionMarkets,
            probFloor = (0.69 + probBoost).coerceIn(0.67, 0.76),
            minOdd = max(1.30, adaptiveMinOdd),
            maxOdd = min(1.78, adaptiveMaxOdd),
            probWeight = 1.50,
            edgeWeight = 1.15,
            sentimentBoost = 0.34,
            preferValueBonus = false,
            allowSecondaryMarketReuseOnQuietDay = true
        )
        if (legs2.size >= 2 || (legs2.isNotEmpty() && analyzedMatches.size < 4)) {
            blueprints.add(
                SlipBlueprint(
                    type = BetSlipType.SOLID_BASE,
                    title = "Boletim 2 • Dupla Proteção & Favoritos",
                    subtitle = "2 jogos distintos com dupla hipótese e favoritos sólidos sem repetição",
                    legs = legs2
                )
            )
        }

        // BOLETIM 3: Dupla Golos Seguros (O1.5 / U3.5 — ou Âncora se Golos estiver em cooldown IA)
        val legs3 = selectDistinctLegsForSlip(
            targetLegs = 2,
            preferredMarkets = if (goalsBlocked) protectionMarkets else safeGoalsMarkets,
            probFloor = (0.67 + probBoost).coerceIn(0.65, 0.74),
            minOdd = max(1.30, adaptiveMinOdd),
            maxOdd = min(1.82, adaptiveMaxOdd),
            probWeight = 1.46,
            edgeWeight = 1.15,
            sentimentBoost = 0.32,
            preferValueBonus = false,
            allowSecondaryMarketReuseOnQuietDay = true
        )
        if (legs3.size >= 2 || (legs3.isNotEmpty() && blueprints.size < 3)) {
            blueprints.add(
                SlipBlueprint(
                    type = BetSlipType.ALL_IN_LEVERAGE,
                    title = if (goalsBlocked) "Boletim 3 • Dupla Proteção (Auto-IA)" else "Boletim 3 • Dupla Golos Seguros",
                    subtitle = if (goalsBlocked) {
                        "IA evitou Golos por cooldown e selecionou 2 mercados seguros distintos"
                    } else {
                        "2 jogos exclusivos em Mais 1.5 / Menos 3.5 Golos de alta consistência"
                    },
                    legs = legs3
                )
            )
        }

        // BOLETIM 4: Dupla Consenso de Mercado (2 jogos novos alinhados com o sentimento)
        val legs4 = selectDistinctLegsForSlip(
            targetLegs = 2,
            preferredMarkets = anchorMarkets,
            probFloor = (0.66 + probBoost).coerceIn(0.64, 0.73),
            minOdd = max(1.32, adaptiveMinOdd),
            maxOdd = min(1.88, adaptiveMaxOdd),
            probWeight = 1.40,
            edgeWeight = 1.20,
            sentimentBoost = 0.42,
            preferValueBonus = false,
            allowSecondaryMarketReuseOnQuietDay = true
        )
        if (legs4.size >= 2) {
            blueprints.add(
                SlipBlueprint(
                    type = BetSlipType.PRECISION_4,
                    title = "Boletim 4 • Dupla Consenso de Mercado",
                    subtitle = "2 novos jogos com forte consenso de mercado e retorno equilibrado",
                    legs = legs4
                )
            )
        }

        // BOLETIM 5: Dupla Valor +EV (2 jogos novos com edge matemático positivo)
        val legs5 = selectDistinctLegsForSlip(
            targetLegs = 2,
            preferredMarkets = allNonDrawMarkets,
            probFloor = (0.64 + probBoost).coerceIn(0.62, 0.72),
            minOdd = max(1.34, adaptiveMinOdd),
            maxOdd = adaptiveMaxOdd,
            probWeight = 1.32,
            edgeWeight = 1.50,
            sentimentBoost = 0.32,
            preferValueBonus = true,
            allowSecondaryMarketReuseOnQuietDay = true
        )
        if (legs5.size >= 2) {
            blueprints.add(
                SlipBlueprint(
                    type = BetSlipType.VALUE_5,
                    title = "Boletim 5 • Dupla Valor +EV",
                    subtitle = "2 novos jogos com vantagem matemática real (+EV) e risco controlado",
                    legs = legs5
                )
            )
        }

        // BOLETIM 6: Dupla Oportunidade & Tendência (2 jogos novos para completar a carteira independente)
        val legs6 = selectDistinctLegsForSlip(
            targetLegs = 2,
            preferredMarkets = allNonDrawMarkets,
            probFloor = (0.62 + probBoost).coerceIn(0.60, 0.70),
            minOdd = max(1.34, adaptiveMinOdd),
            maxOdd = adaptiveMaxOdd,
            probWeight = 1.35,
            edgeWeight = 1.28,
            sentimentBoost = 0.34,
            preferValueBonus = true,
            allowSecondaryMarketReuseOnQuietDay = true
        )
        if (legs6.size >= 2) {
            blueprints.add(
                SlipBlueprint(
                    type = BetSlipType.OPPORTUNITY_6,
                    title = "Boletim 6 • Dupla Oportunidade Segura",
                    subtitle = "2 jogos independentes calibrados para meta diária +10% líquido",
                    legs = legs6
                )
            )
        }

        val slipCount = blueprints.size.coerceAtLeast(1)
        val portfolioAlloc = computePortfolioStakeAllocation(
            stakeMode = stakeMode,
            totalBudget = safeBudget,
            riskPercentPerBet = riskPercentPerBet,
            slipCount = slipCount
        )

        val portfolioSlips = blueprints.mapIndexed { idx, bp ->
            buildSlip(
                type = bp.type,
                title = bp.title,
                subtitle = bp.subtitle,
                selections = bp.legs,
                stake = portfolioAlloc.perSlipStakes.getOrElse(idx) { portfolioAlloc.perSlipStake },
                stakeMode = stakeMode,
                isFullLeverageVariant = false
            )
        }

        val emptyFallbackSlip = buildSlip(
            type = BetSlipType.VALUE_EV,
            title = "Boletim 1 • Sem Jogos Elegíveis",
            subtitle = "Aguarda atualização de jogos disponíveis",
            selections = emptyList(),
            stake = portfolioAlloc.perSlipStake,
            stakeMode = stakeMode,
            isFullLeverageVariant = false
        )

        val slip1 = portfolioSlips.getOrElse(0) { emptyFallbackSlip }
        val slip2 = portfolioSlips.getOrElse(1) { slip1 }
        val slip3Base = portfolioSlips.getOrElse(2) { slip2 }
        val slip3Full = portfolioSlips.lastOrNull() ?: slip3Base

        val allLegMatchIds = portfolioSlips.flatMap { it.selections }.map { it.matchId }
        val uniqueMatches = allLegMatchIds.toSet().size
        val repeatedMatches = (allLegMatchIds.size - uniqueMatches).coerceAtLeast(0)

        val mcPortfolio = runCorrelatedPortfolioMonteCarlo(
            matches = analyzedMatches,
            slips = portfolioSlips,
            stakeMode = stakeMode,
            protectedCash = portfolioAlloc.protectedCash,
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
            monteCarloBase = mcPortfolio,
            monteCarloFull = mcPortfolio,
            groundingSources = fetchResult.sources,
            searchQueries = fetchResult.searchQueries,
            modelSummaryNote = fetchResult.modelSummaryNote,
            adaptiveProfile = adaptiveProfile,
            slips = portfolioSlips,
            uniqueMatchCount = uniqueMatches,
            repeatedMatchCount = repeatedMatches
        )
    }

    /**
     * Computes the automatic risk-managed stake for a single bet / multiple.
     * In REAL_BANKROLL mode, stakes [riskPercentPerBet]% of bankroll (default 5%, e.g. €0.50 on €10).
     * In FREEBET mode, returns the proportional freebet allocation.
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

    data class PortfolioStakeAllocation(
        val perSlipStakes: List<Double>,
        val perSlipStake: Double,
        val totalDeployed: Double,
        val protectedCash: Double
    )

    /**
     * Disciplined N-slip bankroll allocation (default 6 independent slips):
     * - REAL_BANKROLL: stakes [riskPercentPerBet]% per slip (e.g. 5% of €10 = €0.50 × 6 = €3.00 deployed,
     *   keeping €7.00 = 70% strictly protected in reserve!). Automatically scales down if total exposure
     *   would exceed available bankroll.
     * - FREEBET: splits freebet evenly across all [slipCount] slips without exceeding total freebet.
     */
    fun computePortfolioStakeAllocation(
        stakeMode: StakeMode,
        totalBudget: Double,
        riskPercentPerBet: Double = DEFAULT_RISK_PERCENT_PER_BET,
        slipCount: Int = 6
    ): PortfolioStakeAllocation {
        val safe = totalBudget.coerceAtLeast(1.0)
        val n = slipCount.coerceIn(1, 12)
        return when (stakeMode) {
            StakeMode.FREEBET -> {
                val base = roundCents((safe / n.toDouble()).coerceAtLeast(0.10))
                val stakes = MutableList(n) { base }
                val remainder = roundCents(safe - base * n)
                if (stakes.isNotEmpty() && remainder != 0.0) {
                    stakes[0] = roundCents((stakes[0] + remainder).coerceAtLeast(0.10))
                }
                val deployed = roundCents(stakes.sum())
                PortfolioStakeAllocation(
                    perSlipStakes = stakes,
                    perSlipStake = base,
                    totalDeployed = deployed,
                    protectedCash = 0.0
                )
            }
            StakeMode.REAL_BANKROLL -> {
                val desiredPerSlip = computeSingleBetStake(stakeMode, safe, riskPercentPerBet)
                val perSlip = if (desiredPerSlip * n <= safe + 1e-6) {
                    desiredPerSlip
                } else {
                    roundCents((safe / n.toDouble()).coerceAtLeast(0.10))
                }
                val stakes = List(n) { perSlip }
                val deployed = roundCents(stakes.sum().coerceAtMost(safe))
                val protectedCash = roundCents((safe - deployed).coerceAtLeast(0.0))
                PortfolioStakeAllocation(
                    perSlipStakes = stakes,
                    perSlipStake = perSlip,
                    totalDeployed = deployed,
                    protectedCash = protectedCash
                )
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
    ): MonteCarloReport = runCorrelatedPortfolioMonteCarlo(
        matches = matches,
        slips = listOf(slip1, slip2, slip3),
        stakeMode = stakeMode,
        protectedCash = protectedCash,
        iterations = iterations,
        seed = seed
    )

    fun runCorrelatedPortfolioMonteCarlo(
        matches: List<MatchQuantAnalysis>,
        slips: List<GeneratedSlip>,
        stakeMode: StakeMode,
        protectedCash: Double,
        iterations: Int = MONTE_CARLO_ITERATIONS,
        seed: Long = 20261119L
    ): MonteCarloReport {
        val activeSlips = slips.filter { it.selections.isNotEmpty() }
        val slipCount = activeSlips.size
        val deployedStake = activeSlips.sumOf { it.stake }
        if (matches.isEmpty() || slipCount == 0 || iterations <= 0) {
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
                histogramLabels = listOf("0", "1"),
                histogramFrequencies = listOf(1f, 0f),
                slipCount = slipCount.coerceAtLeast(1),
                probMajorityWin = 0.0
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

        val compiledMatchIndices = Array(slipCount) { sIdx ->
            val sel = activeSlips[sIdx].selections
            IntArray(sel.size) { i -> matchIndexMap[sel[i].matchId] ?: -1 }
        }
        val compiledMarkets = Array(slipCount) { sIdx ->
            val sel = activeSlips[sIdx].selections
            Array(sel.size) { i -> sel[i].market }
        }
        val winReturns = DoubleArray(slipCount) { activeSlips[it].potentialGrossReturn }

        val sampledHome = IntArray(matches.size)
        val sampledAway = IntArray(matches.size)
        val netReturns = DoubleArray(iterations)
        val costBasis = if (stakeMode == StakeMode.FREEBET) 0.0 else deployedStake
        val totalBankroll = (deployedStake + protectedCash).coerceAtLeast(deployedStake.coerceAtLeast(1.0))
        val dailyTarget10Eur = totalBankroll * 0.10
        val avgWinPayout = activeSlips.map { it.potentialGrossReturn }.average().coerceAtLeast(0.01)
        val winsNeededForTarget10 = if (stakeMode == StakeMode.FREEBET) {
            kotlin.math.ceil(dailyTarget10Eur / avgWinPayout).toInt().coerceIn(1, slipCount)
        } else {
            kotlin.math.ceil((costBasis + dailyTarget10Eur) / avgWinPayout).toInt().coerceIn(1, slipCount)
        }

        var atLeastOneWins = 0
        var majorityWins = 0
        var allWin = 0
        var positiveDays = 0
        var target10Days = 0
        val majorityThreshold = ((slipCount + 1) / 2).coerceAtLeast(1)
        val perSlipWins = IntArray(slipCount)
        var sumNetReturn = 0.0
        val hitCounts = IntArray(slipCount + 1)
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

            var winsThisIter = 0
            var grossPayout = 0.0
            for (s in 0 until slipCount) {
                if (evaluateCompiledSlip(compiledMatchIndices[s], compiledMarkets[s], sampledHome, sampledAway)) {
                    perSlipWins[s]++
                    winsThisIter++
                    grossPayout += winReturns[s]
                }
            }

            if (winsThisIter >= 1) atLeastOneWins++
            if (winsThisIter >= majorityThreshold) majorityWins++
            if (winsThisIter == slipCount) allWin++
            hitCounts[winsThisIter]++

            val net = grossPayout - costBasis
            if (net > 0.005) positiveDays++
            if (net >= dailyTarget10Eur - 1e-6) target10Days++
            netReturns[iter] = net
            sumNetReturn += net
        }

        netReturns.sort()
        val p95Index = ((iterations * 0.95).toInt()).coerceIn(0, iterations - 1)
        val expectedNet = sumNetReturn / iterations.toDouble()
        val expectedRoi = if (deployedStake > 0.0) (expectedNet / deployedStake) * 100.0 else 0.0

        val labels = if (slipCount <= 3) {
            (0..slipCount).map { if (it == 1) "1 Boletim" else "$it Boletins" }
        } else {
            (0..slipCount).map { "$it" }
        }

        return MonteCarloReport(
            iterations = iterations,
            probAtLeastOneWin = atLeastOneWins.toDouble() / iterations,
            probSlip1Win = perSlipWins.getOrElse(0) { 0 }.toDouble() / iterations,
            probSlip2Win = perSlipWins.getOrElse(1) { 0 }.toDouble() / iterations,
            probSlip3Win = perSlipWins.getOrElse(2) { 0 }.toDouble() / iterations,
            probAllThreeWin = allWin.toDouble() / iterations,
            expectedNetReturn = expectedNet,
            expectedRoiPercent = expectedRoi,
            percentile95Return = netReturns[p95Index],
            bankrollProtectedAmount = protectedCash,
            totalDeployedStake = deployedStake,
            histogramLabels = labels,
            histogramFrequencies = hitCounts.map { it.toFloat() / iterations.toFloat() },
            slipCount = slipCount,
            probMajorityWin = majorityWins.toDouble() / iterations,
            probPositiveDay = positiveDays.toDouble() / iterations,
            probDailyTarget10 = target10Days.toDouble() / iterations,
            winsNeededForTarget10 = winsNeededForTarget10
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
