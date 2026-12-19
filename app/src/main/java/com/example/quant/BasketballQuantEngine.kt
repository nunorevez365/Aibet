package com.example.quant

import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure local quantitative basketball engine focused on Safe Over Points with Standard Deviation
 * cushions (−1.5σ, −1.0σ, −0.65σ) + Quarter projections (Q1–Q4) + Market Sentiment fusion.
 */
object BasketballQuantEngine {

    const val MONTE_CARLO_ITERATIONS = 100_000
    private const val QUARTER_KELLY_MULTIPLIER = 0.25
    private const val MAX_KELLY_CAP = 0.10
    private const val BETCLIC_MARGIN = 1.05

    private val QUARTER_WEIGHTS = doubleArrayOf(0.254, 0.253, 0.248, 0.245)

    fun analyzeMatch(raw: RawBasketballMatchData): BasketballMatchAnalysis {
        // Blend empirical PPG projection with bookmaker O/U & Spread market consensus (60/40)
        val rawProjHome = raw.expectedPtsHome.coerceIn(52.0, 145.0)
        val rawProjAway = raw.expectedPtsAway.coerceIn(52.0, 145.0)
        val rawTotal = rawProjHome + rawProjAway
        val blendedTotal = if (raw.totalLine in 110.0..280.0) {
            round1(rawTotal * 0.58 + raw.totalLine * 0.42)
        } else {
            round1(rawTotal)
        }
        val rawMargin = rawProjHome - rawProjAway
        val mktMargin = -raw.homeSpreadLine
        val blendedMargin = round1(rawMargin * 0.58 + mktMargin * 0.42)
        val projHome = round1(((blendedTotal + blendedMargin) / 2.0).coerceIn(52.0, 145.0))
        val projAway = round1(((blendedTotal - blendedMargin) / 2.0).coerceIn(52.0, 145.0))
        val projTotal = round1(projHome + projAway)
        val projMargin = round1(projHome - projAway)

        // Empirically calibrated standard deviations (NBA 48-min vs 40-min leagues)
        val sigmaMargin = if (raw.isNbaFormat) 12.2 else 10.8
        val sigmaTotal = if (raw.isNbaFormat) 15.8 else 13.2
        val sigmaQ1 = if (raw.isNbaFormat) 8.4 else 7.2
        val sigmaHt = if (raw.isNbaFormat) 11.8 else 10.0
        val sigmaTeam = if (raw.isNbaFormat) 10.2 else 8.8

        val quarterLabels = listOf("Q1", "Q2", "Q3", "Q4")
        val quarters = quarterLabels.mapIndexed { idx, label ->
            val w = QUARTER_WEIGHTS[idx]
            val qH = round1(projHome * w)
            val qA = round1(projAway * w)
            QuarterProjection(
                quarterLabel = label,
                homePoints = qH,
                awayPoints = qA,
                totalPoints = round1(qH + qA),
                marginHome = round1(qH - qA)
            )
        }
        val firstHalfHome = round1(quarters[0].homePoints + quarters[1].homePoints)
        val firstHalfAway = round1(quarters[0].awayPoints + quarters[1].awayPoints)
        val projHtTotal = firstHalfHome + firstHalfAway
        val projQ1Total = quarters[0].totalPoints

        val matchLabel = "${raw.equipaCasa} vs ${raw.equipaFora}"
        val spreadSignHome = if (raw.homeSpreadLine >= 0) "+${formatHalf(raw.homeSpreadLine)}" else formatHalf(raw.homeSpreadLine)
        val awayLine = -raw.homeSpreadLine
        val spreadSignAway = if (awayLine >= 0) "+${formatHalf(awayLine)}" else formatHalf(awayLine)

        if (!raw.isLive) {
            // Pre-match Standard-Deviation Safe Over Points Cushion Lines (μ - k·σ)
            val ultraSafeLine = roundHalf(projTotal - 1.50 * sigmaTotal) // ~93% hit rate
            val safe1SdLine = roundHalf(projTotal - 1.00 * sigmaTotal)   // ~84% hit rate
            val safe065SdLine = roundHalf(projTotal - 0.65 * sigmaTotal) // ~74% hit rate
            val safeHtLine = roundHalf(projHtTotal - 1.00 * sigmaHt)     // ~84% hit rate
            val safeQ1Line = roundHalf(projQ1Total - 0.85 * sigmaQ1)     // ~80% hit rate

            val probUltraSafeOver = (1.0 - normalCdf((ultraSafeLine - projTotal) / sigmaTotal)).coerceIn(0.80, 0.96)
            val probSafe1SdOver = (1.0 - normalCdf((safe1SdLine - projTotal) / sigmaTotal)).coerceIn(0.72, 0.92)
            val probSafe065Over = (1.0 - normalCdf((safe065SdLine - projTotal) / sigmaTotal)).coerceIn(0.62, 0.86)
            val probSafeHtOver = (1.0 - normalCdf((safeHtLine - projHtTotal) / sigmaHt)).coerceIn(0.70, 0.91)
            val probSafeQ1Over = (1.0 - normalCdf((safeQ1Line - projQ1Total) / sigmaQ1)).coerceIn(0.68, 0.89)

            val oddUltraSafe = fairBetclicOdd(probUltraSafeOver)
            val oddSafe1Sd = fairBetclicOdd(probSafe1SdOver)
            val oddSafe065 = if (raw.oddAltSafeOver in 1.15..1.65) raw.oddAltSafeOver else fairBetclicOdd(probSafe065Over)
            val oddSafeHt = fairBetclicOdd(probSafeHtOver)
            val oddSafeQ1 = fairBetclicOdd(probSafeQ1Over)

            val safeOverTiers = listOf(
                SafeOverTier("Ultra-Seguro", "Máx. Seg.", ultraSafeLine, probUltraSafeOver, oddUltraSafe),
                SafeOverTier("Seguro", "Seguro", safe1SdLine, probSafe1SdOver, oddSafe1Sd),
                SafeOverTier("Equilibrado", "Equilib.", safe065SdLine, probSafe065Over, oddSafe065)
            )

            // Core ML / Spread / Main Total probabilities
            val probHomeWin = normalCdf(projMargin / sigmaMargin).coerceIn(0.04, 0.96)
            val probAwayWin = (1.0 - probHomeWin).coerceIn(0.04, 0.96)
            val probHomeSpread = normalCdf((projMargin + raw.homeSpreadLine) / sigmaMargin).coerceIn(0.04, 0.96)
            val probAwaySpread = (1.0 - probHomeSpread).coerceIn(0.04, 0.96)
            val probTotalOver = (1.0 - normalCdf((raw.totalLine - projTotal) / sigmaTotal)).coerceIn(0.04, 0.96)
            val probTotalUnder = (1.0 - probTotalOver).coerceIn(0.04, 0.96)
            val probQ1Over = (1.0 - normalCdf((raw.q1TotalLine - projQ1Total) / sigmaQ1)).coerceIn(0.04, 0.96)
            val probQ1Under = (1.0 - probQ1Over).coerceIn(0.04, 0.96)
            val probHtOver = (1.0 - normalCdf((raw.htTotalLine - projHtTotal) / sigmaHt)).coerceIn(0.04, 0.96)
            val probHomeTeamOver = (1.0 - normalCdf((raw.homeTeamTotalLine - projHome) / sigmaTeam)).coerceIn(0.04, 0.96)

            val sentiment = computeBasketballSentiment(
                raw = raw,
                projTotal = projTotal,
                rawTotal = rawTotal,
                probHomeWin = probHomeWin
            )

            val pHomeBig = (1.0 - normalCdf((9.5 - projMargin) / sigmaMargin)).toFloat().coerceIn(0f, 1f)
            val pHomeClose = (normalCdf((9.5 - projMargin) / sigmaMargin) - normalCdf((0.0 - projMargin) / sigmaMargin)).toFloat().coerceIn(0f, 1f)
            val pAwayClose = (normalCdf((0.0 - projMargin) / sigmaMargin) - normalCdf((-9.5 - projMargin) / sigmaMargin)).toFloat().coerceIn(0f, 1f)
            val pAwayBig = normalCdf((-9.5 - projMargin) / sigmaMargin).toFloat().coerceIn(0f, 1f)
            val marginBuckets = listOf(
                "Casa +10" to pHomeBig,
                "Casa 1-9" to pHomeClose,
                "Fora 1-9" to pAwayClose,
                "Fora +10" to pAwayBig
            )

            val markets = listOf(
                evaluateMarket(raw, matchLabel, BasketballMarketType.OVER_ULTRA_SAFE_SD, "Mais ${formatHalf(ultraSafeLine)} pts (Ultra-Seguro)", ultraSafeLine, oddUltraSafe, probUltraSafeOver, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.OVER_SAFE_1SD, "Mais ${formatHalf(safe1SdLine)} pts (Seguro)", safe1SdLine, oddSafe1Sd, probSafe1SdOver, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.ALT_TOTAL_SAFE, "Mais ${formatHalf(safe065SdLine)} pts (Equilibrado)", safe065SdLine, oddSafe065, probSafe065Over, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.HT_OVER_SAFE_SD, "1ªP Mais ${formatHalf(safeHtLine)} (Seguro)", safeHtLine, oddSafeHt, probSafeHtOver, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.Q1_OVER_SAFE_SD, "Q1 Mais ${formatHalf(safeQ1Line)} (Seguro)", safeQ1Line, oddSafeQ1, probSafeQ1Over, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.TOTAL_OVER, "Mais ${formatHalf(raw.totalLine)} pts", raw.totalLine, raw.oddTotalOver, probTotalOver, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.TOTAL_UNDER, "Menos ${formatHalf(raw.totalLine)} pts", raw.totalLine, raw.oddTotalUnder, probTotalUnder, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.HOME_ML, "ML Casa (${raw.equipaCasa.take(10)})", 0.0, raw.oddHomeMl, probHomeWin, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.AWAY_ML, "ML Fora (${raw.equipaFora.take(10)})", 0.0, raw.oddAwayMl, probAwayWin, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.Q1_OVER, "Q1 Mais ${formatHalf(raw.q1TotalLine)}", raw.q1TotalLine, raw.oddQ1Over, probQ1Over, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.Q1_UNDER, "Q1 Menos ${formatHalf(raw.q1TotalLine)}", raw.q1TotalLine, raw.oddQ1Under, probQ1Under, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.HT_OVER, "1ªP Mais ${formatHalf(raw.htTotalLine)}", raw.htTotalLine, raw.oddHtOver, probHtOver, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.HOME_TEAM_OVER, "Casa Mais ${formatHalf(raw.homeTeamTotalLine)} pts", raw.homeTeamTotalLine, raw.oddHomeTeamOver, probHomeTeamOver, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.HOME_SPREAD, "HC Casa $spreadSignHome", raw.homeSpreadLine, raw.oddHomeSpread, probHomeSpread, sentiment.score),
                evaluateMarket(raw, matchLabel, BasketballMarketType.AWAY_SPREAD, "HC Fora $spreadSignAway", awayLine, raw.oddAwaySpread, probAwaySpread, sentiment.score)
            )

            val bestSafe = markets.firstOrNull { it.market == BasketballMarketType.OVER_SAFE_1SD }
                ?: markets.maxByOrNull { it.trueProbability }

            return BasketballMatchAnalysis(
                rawMatch = raw,
                projectedHomeTotal = projHome,
                projectedAwayTotal = projAway,
                projectedCombinedTotal = projTotal,
                projectedHomeMargin = projMargin,
                totalStdDev = sigmaTotal,
                safeOverTiers = safeOverTiers,
                quarters = quarters,
                firstHalfHome = firstHalfHome,
                firstHalfAway = firstHalfAway,
                probHomeWin = probHomeWin,
                probAwayWin = probAwayWin,
                sentiment = sentiment,
                marginBuckets = marginBuckets,
                markets = markets,
                bestValueMarket = bestSafe
            )
        }

        // LIVE CONDITIONING: shift all totals strictly above the live score and drop settled periods (Q1/1ªP)
        val liveState = parseLiveBasketballState(raw.liveScoreText, raw.regulationPeriods, raw.periodMinutes)
        val currentTotal = (liveState.homePts + liveState.awayPts).toDouble()
        val totalGameMins = (raw.regulationPeriods * raw.periodMinutes).toDouble().coerceAtLeast(40.0)
        val safeElapsed = liveState.elapsedMinutes.coerceIn(1.0, totalGameMins - 0.5)
        val remaining = (totalGameMins - safeElapsed).coerceAtLeast(0.5)
        val remFrac = (remaining / totalGameMins).coerceIn(0.02, 0.98)

        val prePpm = projTotal / totalGameMins
        val livePpm = currentTotal / safeElapsed
        val liveWeight = (safeElapsed / totalGameMins).coerceIn(0.20, 0.68)
        val blendedRemPpm = livePpm * liveWeight + prePpm * (1.0 - liveWeight)
        val liveProjTotal = round1(currentTotal + remaining * blendedRemPpm)
        val remExpected = (liveProjTotal - currentTotal).coerceAtLeast(1.0)
        val homeShare = (projHome / projTotal.coerceAtLeast(1.0)).coerceIn(0.30, 0.70)
        val liveProjHome = round1(liveState.homePts + remExpected * homeShare)
        val liveProjAway = round1(liveState.awayPts + remExpected * (1.0 - homeShare))
        val liveProjMargin = round1(liveProjHome - liveProjAway)

        val remSigmaTotal = (sigmaTotal * sqrt(remFrac)).coerceAtLeast(3.2)
        val remSigmaMargin = (sigmaMargin * sqrt(remFrac)).coerceAtLeast(3.0)
        val remSigmaTeam = (sigmaTeam * sqrt(remFrac)).coerceAtLeast(2.4)

        val liveUltraLine = roundHalf(max(currentTotal + 1.5, liveProjTotal - 1.45 * remSigmaTotal))
        val liveSafe1SdLine = roundHalf(max(liveUltraLine + 1.0, max(currentTotal + 2.5, liveProjTotal - 1.00 * remSigmaTotal)))
        val liveSafe065Line = roundHalf(max(liveSafe1SdLine + 1.0, max(currentTotal + 3.5, liveProjTotal - 0.65 * remSigmaTotal)))

        val probLiveUltra = (1.0 - normalCdf((liveUltraLine - liveProjTotal) / remSigmaTotal)).coerceIn(0.58, 0.96)
        val probLiveSafe1 = (1.0 - normalCdf((liveSafe1SdLine - liveProjTotal) / remSigmaTotal)).coerceIn(0.52, 0.93)
        val probLiveSafe065 = (1.0 - normalCdf((liveSafe065Line - liveProjTotal) / remSigmaTotal)).coerceIn(0.45, 0.88)

        val oddLiveUltra = fairBetclicOdd(probLiveUltra)
        val oddLiveSafe1 = fairBetclicOdd(probLiveSafe1)
        val oddLiveSafe065 = fairBetclicOdd(probLiveSafe065)

        val safeOverTiers = listOf(
            SafeOverTier("Ultra-Seguro Live", "Máx. Seg.", liveUltraLine, probLiveUltra, oddLiveUltra),
            SafeOverTier("Seguro Live", "Seguro", liveSafe1SdLine, probLiveSafe1, oddLiveSafe1),
            SafeOverTier("Equilibrado Live", "Equilib.", liveSafe065Line, probLiveSafe065, oddLiveSafe065)
        )

        val probHomeWin = normalCdf(liveProjMargin / remSigmaMargin).coerceIn(0.03, 0.97)
        val probAwayWin = (1.0 - probHomeWin).coerceIn(0.03, 0.97)
        val probHomeSpread = normalCdf((liveProjMargin + raw.homeSpreadLine) / remSigmaMargin).coerceIn(0.03, 0.97)
        val probAwaySpread = (1.0 - probHomeSpread).coerceIn(0.03, 0.97)

        val liveMainTotalLine = if (raw.totalLine > currentTotal + 1.0) {
            raw.totalLine
        } else {
            roundHalf(max(currentTotal + 4.5, liveProjTotal))
        }
        val probTotalOver = (1.0 - normalCdf((liveMainTotalLine - liveProjTotal) / remSigmaTotal)).coerceIn(0.04, 0.96)
        val probTotalUnder = (1.0 - probTotalOver).coerceIn(0.04, 0.96)

        val baseSentiment = computeBasketballSentiment(
            raw = raw,
            projTotal = liveProjTotal,
            rawTotal = liveProjTotal,
            probHomeWin = probHomeWin
        )
        val liveSentiment = baseSentiment.copy(
            summary = "Live ${liveState.homePts}-${liveState.awayPts} (${liveState.periodLabel}) • Proj. final ${formatHalf(liveProjTotal)} pts • Seguro Live Mais ${formatHalf(liveSafe1SdLine)} pts."
        )

        val pHomeBig = (1.0 - normalCdf((9.5 - liveProjMargin) / remSigmaMargin)).toFloat().coerceIn(0f, 1f)
        val pHomeClose = (normalCdf((9.5 - liveProjMargin) / remSigmaMargin) - normalCdf((0.0 - liveProjMargin) / remSigmaMargin)).toFloat().coerceIn(0f, 1f)
        val pAwayClose = (normalCdf((0.0 - liveProjMargin) / remSigmaMargin) - normalCdf((-9.5 - liveProjMargin) / remSigmaMargin)).toFloat().coerceIn(0f, 1f)
        val pAwayBig = normalCdf((-9.5 - liveProjMargin) / remSigmaMargin).toFloat().coerceIn(0f, 1f)
        val marginBuckets = listOf(
            "Casa +10" to pHomeBig,
            "Casa 1-9" to pHomeClose,
            "Fora 1-9" to pAwayClose,
            "Fora +10" to pAwayBig
        )

        val liveMarkets = mutableListOf(
            evaluateMarket(raw, matchLabel, BasketballMarketType.OVER_ULTRA_SAFE_SD, "Live Mais ${formatHalf(liveUltraLine)} pts (Ultra-Seguro)", liveUltraLine, oddLiveUltra, probLiveUltra, liveSentiment.score),
            evaluateMarket(raw, matchLabel, BasketballMarketType.OVER_SAFE_1SD, "Live Mais ${formatHalf(liveSafe1SdLine)} pts (Seguro)", liveSafe1SdLine, oddLiveSafe1, probLiveSafe1, liveSentiment.score),
            evaluateMarket(raw, matchLabel, BasketballMarketType.ALT_TOTAL_SAFE, "Live Mais ${formatHalf(liveSafe065Line)} pts (Equilibrado)", liveSafe065Line, oddLiveSafe065, probLiveSafe065, liveSentiment.score),
            evaluateMarket(raw, matchLabel, BasketballMarketType.TOTAL_OVER, "Live Mais ${formatHalf(liveMainTotalLine)} pts", liveMainTotalLine, fairBetclicOdd(probTotalOver), probTotalOver, liveSentiment.score),
            evaluateMarket(raw, matchLabel, BasketballMarketType.TOTAL_UNDER, "Live Menos ${formatHalf(liveMainTotalLine)} pts", liveMainTotalLine, fairBetclicOdd(probTotalUnder), probTotalUnder, liveSentiment.score),
            evaluateMarket(raw, matchLabel, BasketballMarketType.HOME_ML, "ML Casa (${raw.equipaCasa.take(10)})", 0.0, fairBetclicOdd(probHomeWin), probHomeWin, liveSentiment.score),
            evaluateMarket(raw, matchLabel, BasketballMarketType.AWAY_ML, "ML Fora (${raw.equipaFora.take(10)})", 0.0, fairBetclicOdd(probAwayWin), probAwayWin, liveSentiment.score),
            evaluateMarket(raw, matchLabel, BasketballMarketType.HOME_SPREAD, "HC Casa $spreadSignHome", raw.homeSpreadLine, fairBetclicOdd(probHomeSpread), probHomeSpread, liveSentiment.score),
            evaluateMarket(raw, matchLabel, BasketballMarketType.AWAY_SPREAD, "HC Fora $spreadSignAway", awayLine, fairBetclicOdd(probAwaySpread), probAwaySpread, liveSentiment.score)
        )

        // Include Q1 / 1st-Half markets ONLY if that period is still open and line > current points
        val q1Open = raw.regulationPeriods == 4 && !liveState.isHalftime && !liveState.isOvertime && liveState.periodNum == 1
        if (q1Open) {
            val q1Len = raw.periodMinutes.toDouble().coerceIn(8.0, 12.0)
            val q1RemFrac = ((q1Len - safeElapsed) / q1Len).coerceIn(0.05, 0.95)
            val q1LiveProj = round1(currentTotal + projQ1Total * q1RemFrac)
            val q1RemSigma = (sigmaQ1 * sqrt(q1RemFrac)).coerceAtLeast(2.2)
            val q1SafeLine = roundHalf(max(currentTotal + 1.5, q1LiveProj - 0.85 * q1RemSigma))
            val pQ1Safe = (1.0 - normalCdf((q1SafeLine - q1LiveProj) / q1RemSigma)).coerceIn(0.52, 0.92)
            liveMarkets.add(
                evaluateMarket(raw, matchLabel, BasketballMarketType.Q1_OVER_SAFE_SD, "Q1 Mais ${formatHalf(q1SafeLine)} Live", q1SafeLine, fairBetclicOdd(pQ1Safe), pQ1Safe, liveSentiment.score)
            )
            if (raw.q1TotalLine > currentTotal + 0.5) {
                val pQ1O = (1.0 - normalCdf((raw.q1TotalLine - q1LiveProj) / q1RemSigma)).coerceIn(0.05, 0.95)
                liveMarkets.add(evaluateMarket(raw, matchLabel, BasketballMarketType.Q1_OVER, "Q1 Mais ${formatHalf(raw.q1TotalLine)}", raw.q1TotalLine, fairBetclicOdd(pQ1O), pQ1O, liveSentiment.score))
                liveMarkets.add(evaluateMarket(raw, matchLabel, BasketballMarketType.Q1_UNDER, "Q1 Menos ${formatHalf(raw.q1TotalLine)}", raw.q1TotalLine, fairBetclicOdd(1.0 - pQ1O), 1.0 - pQ1O, liveSentiment.score))
            }
        }

        val htOpen = !liveState.isHalftime && !liveState.isOvertime && (
            (raw.regulationPeriods == 4 && liveState.periodNum <= 2) ||
                (raw.regulationPeriods == 2 && liveState.periodNum == 1)
            )
        if (htOpen) {
            val halfMins = totalGameMins * 0.5
            val htRemFrac = ((halfMins - safeElapsed) / halfMins).coerceIn(0.05, 0.95)
            val htLiveProj = round1(currentTotal + projHtTotal * htRemFrac)
            val htRemSigma = (sigmaHt * sqrt(htRemFrac)).coerceAtLeast(2.6)
            val htSafeLine = roundHalf(max(currentTotal + 1.5, htLiveProj - 1.00 * htRemSigma))
            val pHtSafe = (1.0 - normalCdf((htSafeLine - htLiveProj) / htRemSigma)).coerceIn(0.52, 0.92)
            liveMarkets.add(
                evaluateMarket(raw, matchLabel, BasketballMarketType.HT_OVER_SAFE_SD, "1ªP Mais ${formatHalf(htSafeLine)} Live", htSafeLine, fairBetclicOdd(pHtSafe), pHtSafe, liveSentiment.score)
            )
            if (raw.htTotalLine > currentTotal + 0.5) {
                val pHtO = (1.0 - normalCdf((raw.htTotalLine - htLiveProj) / htRemSigma)).coerceIn(0.05, 0.95)
                liveMarkets.add(evaluateMarket(raw, matchLabel, BasketballMarketType.HT_OVER, "1ªP Mais ${formatHalf(raw.htTotalLine)}", raw.htTotalLine, fairBetclicOdd(pHtO), pHtO, liveSentiment.score))
            }
        }

        if (raw.homeTeamTotalLine > liveState.homePts + 1.0) {
            val pHomeTeam = (1.0 - normalCdf((raw.homeTeamTotalLine - liveProjHome) / remSigmaTeam)).coerceIn(0.05, 0.95)
            liveMarkets.add(
                evaluateMarket(raw, matchLabel, BasketballMarketType.HOME_TEAM_OVER, "Casa Mais ${formatHalf(raw.homeTeamTotalLine)} pts", raw.homeTeamTotalLine, fairBetclicOdd(pHomeTeam), pHomeTeam, liveSentiment.score)
            )
        }

        val bestSafe = liveMarkets.firstOrNull { it.market == BasketballMarketType.OVER_SAFE_1SD }
            ?: liveMarkets.maxByOrNull { it.trueProbability }

        // Keep projectedHomeTotal/AwayTotal/CombinedTotal & totalStdDev as pre-match priors
        // so ProTipsterEngine.computeLiveBasketballTelemetry does not double-decay remaining pace.
        return BasketballMatchAnalysis(
            rawMatch = raw,
            projectedHomeTotal = projHome,
            projectedAwayTotal = projAway,
            projectedCombinedTotal = projTotal,
            projectedHomeMargin = projMargin,
            totalStdDev = sigmaTotal,
            safeOverTiers = safeOverTiers,
            quarters = quarters,
            firstHalfHome = firstHalfHome,
            firstHalfAway = firstHalfAway,
            probHomeWin = probHomeWin,
            probAwayWin = probAwayWin,
            sentiment = liveSentiment,
            marginBuckets = marginBuckets,
            markets = liveMarkets,
            bestValueMarket = bestSafe
        )
    }

    private data class LiveBasketballState(
        val homePts: Int,
        val awayPts: Int,
        val elapsedMinutes: Double,
        val periodNum: Int,
        val periodLabel: String,
        val isHalftime: Boolean,
        val isOvertime: Boolean
    )

    private fun parseLiveBasketballState(
        scoreText: String,
        regulationPeriods: Int,
        periodMinutes: Int
    ): LiveBasketballState {
        val scoreMatch = Regex("(\\d+)\\s*-\\s*(\\d+)").find(scoreText)
        val hPts = scoreMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val aPts = scoreMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
        val upper = scoreText.uppercase(Locale.ROOT)
        val hasFourQuarters = regulationPeriods == 4
        val qLen = periodMinutes.toDouble().coerceIn(8.0, 20.0)
        val totalMins = qLen * regulationPeriods
        if (upper.contains("HT") || upper.contains("HALF") || upper.contains("INT")) {
            return LiveBasketballState(
                homePts = hPts,
                awayPts = aPts,
                elapsedMinutes = totalMins * 0.5,
                periodNum = if (hasFourQuarters) 2 else 1,
                periodLabel = "Intervalo (HT)",
                isHalftime = true,
                isOvertime = false
            )
        }
        if (upper.contains("OT")) {
            return LiveBasketballState(
                homePts = hPts,
                awayPts = aPts,
                elapsedMinutes = totalMins - 0.5,
                periodNum = regulationPeriods,
                periodLabel = "OT",
                isHalftime = false,
                isOvertime = true
            )
        }
        val clockMatch = Regex("(\\d{1,2}):(\\d{2})").find(scoreText)
        val remInPeriod = if (clockMatch != null) {
            val m = clockMatch.groupValues[1].toDoubleOrNull() ?: (qLen * 0.5)
            val s = clockMatch.groupValues[2].toDoubleOrNull() ?: 0.0
            (m + s / 60.0).coerceIn(0.0, qLen)
        } else {
            qLen * 0.5
        }
        val periodNum = when {
            upper.contains("4TH") || upper.contains("Q4") || upper.contains("P4") -> 4
            upper.contains("3RD") || upper.contains("Q3") || upper.contains("P3") -> 3
            upper.contains("2ND") || upper.contains("Q2") || upper.contains("P2") -> 2
            upper.contains("1ST") || upper.contains("Q1") || upper.contains("P1") -> 1
            else -> if (hasFourQuarters) 2 else 1
        }.coerceIn(1, regulationPeriods)
        val elapsed = ((periodNum - 1) * qLen + (qLen - remInPeriod)).coerceAtLeast(1.0)
        val label = if (hasFourQuarters) "Q$periodNum" else "${periodNum}ªP"
        return LiveBasketballState(
            homePts = hPts,
            awayPts = aPts,
            elapsedMinutes = elapsed,
            periodNum = periodNum,
            periodLabel = label,
            isHalftime = false,
            isOvertime = false
        )
    }

    private fun computeBasketballSentiment(
        raw: RawBasketballMatchData,
        projTotal: Double,
        rawTotal: Double,
        probHomeWin: Double
    ): MarketSentimentInfo {
        val paceEdge = rawTotal - raw.totalLine
        val highScoringLeague = if (raw.isNbaFormat) projTotal >= 224.0 else projTotal >= 146.0
        val baseScore = when {
            paceEdge >= 2.5 && highScoringLeague -> 86
            paceEdge >= 0.0 && highScoringLeague -> 78
            paceEdge >= -2.5 -> 70
            else -> 58
        }
        val blendedScore = if (raw.marketSentimentNote.isNotBlank()) {
            ((baseScore * 0.55) + (raw.marketSentimentScore.coerceIn(25, 96) * 0.45)).toInt().coerceIn(30, 96)
        } else {
            baseScore
        }
        val level = when {
            blendedScore >= 78 -> SentimentLevel.STRONG_CONSENSUS
            blendedScore >= 65 -> SentimentLevel.FAVORABLE
            blendedScore >= 52 -> SentimentLevel.BALANCED
            else -> SentimentLevel.CAUTION
        }
        val favSide = if (highScoringLeague || paceEdge >= 0.0) {
            "Mais Pontos (Ritmo Alto)"
        } else if (probHomeWin >= 0.62) {
            "Casa (${raw.equipaCasa.take(12)})"
        } else if (probHomeWin <= 0.38) {
            "Fora (${raw.equipaFora.take(12)})"
        } else {
            "Mais Pontos Seguro"
        }

        val defaultNote = if (paceEdge >= 0.0) {
            "Ritmo ofensivo acima da linha de mercado (${formatHalf(raw.totalLine)} pts) — favorável para Mais Pontos Seguro."
        } else {
            "Linha de mercado equilibrada (${formatHalf(raw.totalLine)} pts) — preferência por linhas de alta segurança."
        }

        return MarketSentimentInfo(
            level = level,
            score = blendedScore,
            favoredSide = favSide,
            summary = raw.marketSentimentNote.ifBlank { defaultNote }
        )
    }

    private fun fairBetclicOdd(trueProb: Double): Double {
        val safe = trueProb.coerceIn(0.06, 0.94)
        return round2((1.0 / (safe * BETCLIC_MARGIN)).coerceIn(1.06, 12.0))
    }

    private fun evaluateMarket(
        raw: RawBasketballMatchData,
        matchLabel: String,
        market: BasketballMarketType,
        lineLabel: String,
        numericLine: Double,
        odd: Double,
        trueProb: Double,
        sentimentScore: Int
    ): BasketballMarketEvaluation {
        val safeOdd = odd.coerceAtLeast(1.02)
        val safeProb = trueProb.coerceIn(0.01, 0.99)
        val impliedProb = 1.0 / safeOdd
        val edge = safeProb - impliedProb
        val evReal = (safeProb * safeOdd) - 1.0
        val evFreebet = safeProb * (safeOdd - 1.0)
        val fullKelly = if (safeOdd > 1.01) {
            ((safeProb * safeOdd) - 1.0) / (safeOdd - 1.0)
        } else {
            0.0
        }
        val quarterKelly = max(0.0, fullKelly) * QUARTER_KELLY_MULTIPLIER

        return BasketballMarketEvaluation(
            matchId = raw.id,
            matchLabel = matchLabel,
            competition = raw.competicao,
            kickoffWet = raw.dataHoraWet,
            market = market,
            lineLabel = lineLabel,
            numericLine = numericLine,
            odd = safeOdd,
            trueProbability = safeProb,
            impliedProbability = impliedProb,
            edge = edge,
            evPerEuroReal = evReal,
            evPerEuroFreebet = evFreebet,
            quarterKellyFraction = min(quarterKelly, MAX_KELLY_CAP),
            sentimentScore = sentimentScore,
            isLive = raw.isLive,
            liveScoreText = if (raw.isLive) raw.liveScoreText else ""
        )
    }

    fun buildAnalysisBundle(
        fetchResult: BasketballFetchResult,
        stakeMode: StakeMode,
        totalBudget: Double,
        riskPercentPerBet: Double = QuantEngine.DEFAULT_RISK_PERCENT_PER_BET,
        adaptiveProfile: AdaptiveLearningProfile = AdaptiveLearningProfile.DEFAULT,
        nowMillis: Long = System.currentTimeMillis()
    ): BasketballAnalysisBundle {
        val analyses = fetchResult.matches.map { analyzeMatch(it) }
        val pool = healthyBasketPool(analyses, nowMillis)
        val isDefensive = adaptiveProfile.modeBadge == "AUTO-DEFESA"
        val probBoost = if (isDefensive) 0.03 else 0.0
        val maxOdd = if (isDefensive) 1.72 else 1.98

        val usedMatchIds = LinkedHashSet<String>()
        val usedMatchMarketKeys = LinkedHashSet<String>()
        val matchUsageCount = LinkedHashMap<String, Int>()

        fun pickDistinctBasketballLegs(
            preferredMarkets: Set<BasketballMarketType>,
            minProb: Double,
            allowSecondaryMarketOnQuietDay: Boolean
        ): List<BasketballMarketEvaluation> {
            val chosen = mutableListOf<BasketballMarketEvaluation>()
            val slipIds = LinkedHashSet<String>()

            fun bestMarketFor(m: BasketballMatchAnalysis): BasketballMarketEvaluation? {
                val eligible = m.markets.filter { "${m.rawMatch.id}:${it.market.name}" !in usedMatchMarketKeys }
                if (eligible.isEmpty()) return null
                val tier1 = eligible.filter { it.market in preferredMarkets && it.trueProbability >= minProb && it.odd in 1.28..maxOdd }
                val tier2 = tier1.ifEmpty { eligible.filter { it.market in preferredMarkets && it.odd in 1.16..maxOdd } }
                val tier3 = tier2.ifEmpty { eligible.filter { it.trueProbability >= 0.64 && it.odd in 1.12..maxOdd } }
                return tier3.ifEmpty { eligible }.maxByOrNull { eval ->
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, m.rawMatch.competicao)
                    val lRel = adaptiveProfile.leagueReliabilityFor(m.rawMatch.competicao)
                    val sweetBonus = if (eval.odd in 1.35..1.68) 0.09 else if (eval.odd in 1.28..1.35) 0.04 else 0.0
                    (eval.trueProbability * 1.45 + (m.sentiment.score / 100.0) * 0.30 + eval.edge * 0.95 + pop + sweetBonus) * lRel
                }
            }

            // PASS 1: Strictly fresh matches — PRE-MATCH first, early close LIVE only as fallback
            val preMatchFresh = pool
                .filter { !it.rawMatch.isLive && it.rawMatch.id !in usedMatchIds }
                .mapNotNull { m -> bestMarketFor(m)?.let { m to it } }
                .sortedByDescending { (m, e) ->
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, m.rawMatch.competicao)
                    (e.trueProbability * 1.45 + (m.sentiment.score / 100.0) * 0.30 + e.edge * 0.90 + pop) *
                        adaptiveProfile.leagueReliabilityFor(m.rawMatch.competicao)
                }
            val liveFresh = pool
                .filter { it.rawMatch.isLive && it.rawMatch.id !in usedMatchIds }
                .mapNotNull { m -> bestMarketFor(m)?.let { m to it } }
                .sortedByDescending { (m, e) ->
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, m.rawMatch.competicao)
                    (e.trueProbability * 1.45 + (m.sentiment.score / 100.0) * 0.30 + e.edge * 0.90 + pop) *
                        adaptiveProfile.leagueReliabilityFor(m.rawMatch.competicao)
                }
            for ((m, e) in (preMatchFresh + liveFresh)) {
                if (chosen.size >= 2) break
                if (m.rawMatch.id in slipIds) continue
                chosen.add(e)
                slipIds.add(m.rawMatch.id)
            }

            // PASS 2: Quiet-day secondary market (never repeats same match+market, max 2 uses/match)
            if (chosen.size < 2 && allowSecondaryMarketOnQuietDay) {
                val reuse = pool
                    .filter { it.rawMatch.id !in slipIds && (matchUsageCount[it.rawMatch.id] ?: 0) < 2 }
                    .mapNotNull { m -> bestMarketFor(m)?.let { m to it } }
                    .sortedByDescending { (_, e) -> e.trueProbability * 1.35 + e.edge * 0.85 }
                for ((m, e) in reuse) {
                    if (chosen.size >= 2) break
                    chosen.add(e)
                    slipIds.add(m.rawMatch.id)
                }
            }

            for (leg in chosen) {
                usedMatchIds.add(leg.matchId)
                usedMatchMarketKeys.add("${leg.matchId}:${leg.market.name}")
                matchUsageCount[leg.matchId] = (matchUsageCount[leg.matchId] ?: 0) + 1
            }
            return chosen
        }

        val safeTotals = setOf(BasketballMarketType.OVER_SAFE_1SD, BasketballMarketType.OVER_ULTRA_SAFE_SD, BasketballMarketType.ALT_TOTAL_SAFE)
        val periodSafe = setOf(BasketballMarketType.HT_OVER_SAFE_SD, BasketballMarketType.Q1_OVER_SAFE_SD, BasketballMarketType.ALT_TOTAL_SAFE)
        val favAndTotals = setOf(BasketballMarketType.HOME_ML, BasketballMarketType.AWAY_ML, BasketballMarketType.OVER_SAFE_1SD, BasketballMarketType.ALT_TOTAL_SAFE)
        val teamAndTotals = setOf(BasketballMarketType.HOME_TEAM_OVER, BasketballMarketType.OVER_SAFE_1SD, BasketballMarketType.HT_OVER_SAFE_SD, BasketballMarketType.HOME_ML, BasketballMarketType.AWAY_ML)

        data class BkBlueprint(val type: BetSlipType, val title: String, val subtitle: String, val legs: List<BasketballMarketEvaluation>)
        val specs = listOf(
            Triple(BetSlipType.VALUE_EV, "Boletim 1 • Dupla Mais Pontos Seguro" to "2 jogos exclusivos com linhas seguras de pontos (alta consistência)", safeTotals to (0.74 + probBoost)),
            Triple(BetSlipType.SOLID_BASE, "Boletim 2 • Dupla 1.ª Parte & Q1" to "2 novos jogos em 1.ª Parte / 1.º Quarto sem repetição", periodSafe to (0.71 + probBoost)),
            Triple(BetSlipType.ALL_IN_LEVERAGE, "Boletim 3 • Dupla Favoritos & Pontos" to "2 novos jogos combinando vencedores sólidos e totais seguros", favAndTotals to (0.69 + probBoost)),
            Triple(BetSlipType.PRECISION_4, "Boletim 4 • Dupla Consenso Basket" to "2 novos jogos alinhados com ritmo ofensivo e sentimento de mercado", safeTotals + favAndTotals to (0.68 + probBoost)),
            Triple(BetSlipType.VALUE_5, "Boletim 5 • Dupla Pontos Equipa +EV" to "2 novos jogos com vantagem estatística e risco controlado", teamAndTotals to (0.66 + probBoost)),
            Triple(BetSlipType.OPPORTUNITY_6, "Boletim 6 • Dupla Oportunidade Basket" to "2 jogos independentes para diversificar os Greens do dia", safeTotals + periodSafe + favAndTotals to (0.64 + probBoost))
        )

        val blueprints = mutableListOf<BkBlueprint>()
        specs.forEachIndexed { idx, (type, texts, cfg) ->
            val legs = pickDistinctBasketballLegs(
                preferredMarkets = cfg.first,
                minProb = cfg.second.coerceIn(0.62, 0.80),
                allowSecondaryMarketOnQuietDay = idx > 0
            )
            if (legs.size >= 2 || (idx == 0 && legs.isNotEmpty())) {
                blueprints.add(BkBlueprint(type, texts.first, texts.second, legs))
            }
        }

        val alloc = QuantEngine.computePortfolioStakeAllocation(
            stakeMode = stakeMode,
            totalBudget = totalBudget,
            riskPercentPerBet = riskPercentPerBet,
            slipCount = blueprints.size.coerceAtLeast(1)
        )

        val portfolioSlips = blueprints.mapIndexed { idx, bp ->
            createSlip(
                type = bp.type,
                title = bp.title,
                subtitle = bp.subtitle,
                selections = bp.legs,
                stake = alloc.perSlipStakes.getOrElse(idx) { alloc.perSlipStake },
                stakeMode = stakeMode
            )
        }

        val fallbackSlip = createSlip(
            type = BetSlipType.VALUE_EV,
            title = "Boletim 1 • Mais Pontos Seguro",
            subtitle = "Sem jogos elegíveis neste ciclo",
            selections = emptyList(),
            stake = alloc.perSlipStake,
            stakeMode = stakeMode
        )

        val slip1 = portfolioSlips.getOrElse(0) { fallbackSlip }
        val slip2 = portfolioSlips.getOrElse(1) { slip1 }
        val slip3Base = portfolioSlips.getOrElse(2) { slip2 }
        val slip3Full = portfolioSlips.lastOrNull() ?: slip3Base

        val allLegIds = portfolioSlips.flatMap { it.selections }.map { it.matchId }
        val uniqueMatches = allLegIds.toSet().size
        val repeatedMatches = (allLegIds.size - uniqueMatches).coerceAtLeast(0)

        val mcPortfolio = runCorrelatedMonteCarlo(
            matches = analyses,
            slips = portfolioSlips,
            stakeMode = stakeMode,
            protectedBankroll = alloc.protectedCash
        )

        return BasketballAnalysisBundle(
            cycleInfo = fetchResult.cycleInfo,
            stakeMode = stakeMode,
            totalBudget = totalBudget,
            matches = analyses,
            slip1 = slip1,
            slip2 = slip2,
            slip3Base = slip3Base,
            slip3Full = slip3Full,
            monteCarloBase = mcPortfolio,
            monteCarloFull = mcPortfolio,
            groundingSources = fetchResult.sources,
            searchQueries = fetchResult.searchQueries,
            modelSummaryNote = fetchResult.modelSummaryNote,
            slips = portfolioSlips,
            uniqueMatchCount = uniqueMatches,
            repeatedMatchCount = repeatedMatches
        )
    }

    private fun healthyBasketPool(
        analyses: List<BasketballMatchAnalysis>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<BasketballMatchAnalysis> {
        val openPool = analyses.filter { m ->
            val raw = m.rawMatch
            if (!raw.isLive) {
                // Exclude stale pre-match games whose kickoff already passed (< 3 min away)
                return@filter raw.kickoffMillis == 0L || nowMillis < raw.kickoffMillis - 3L * 60_000L
            }
            val upper = raw.liveScoreText.uppercase(Locale.ROOT)
            val isSecondHalfOrLate = upper.contains("Q3") || upper.contains("3RD") ||
                upper.contains("Q4") || upper.contains("4TH") ||
                upper.contains("2ND HALF") || upper.contains("OT") || upper.contains("FINAL")
            val scoreMatch = Regex("(\\d+)\\s*-\\s*(\\d+)").find(raw.liveScoreText)
            val h = scoreMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val a = scoreMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
            val isBlowout = abs(h - a) >= 16
            !isSecondHalfOrLate && !isBlowout
        }.ifEmpty { analyses }
        val bookiePool = openPool.filter {
            BetclicMatchFinderHelper.isBetclicBetanoPtVerified(SportMode.BASKETBALL, it.rawMatch.competicao)
        }.let { if (it.size >= 2) it else openPool }
        val nonCaution = bookiePool.filter { it.sentiment.level != SentimentLevel.CAUTION }
        return if (nonCaution.size >= 2) nonCaution else bookiePool
    }

    private fun createSlip(
        type: BetSlipType,
        title: String,
        subtitle: String,
        selections: List<BasketballMarketEvaluation>,
        stake: Double,
        stakeMode: StakeMode,
        isFullLeverageVariant: Boolean = false
    ): BasketballSlip {
        val combinedOdd = selections.fold(1.0) { acc, leg -> acc * leg.odd }
        val combinedTrueProb = selections.fold(1.0) { acc, leg -> acc * leg.trueProbability }
        val impliedCombinedProb = if (combinedOdd > 0.0) 1.0 / combinedOdd else 0.0
        val edgePct = (combinedTrueProb - impliedCombinedProb) * 100.0

        val grossReturn: Double
        val netProfitIfWin: Double
        val expectedVal: Double

        if (stakeMode == StakeMode.FREEBET) {
            netProfitIfWin = stake * max(0.0, combinedOdd - 1.0)
            grossReturn = netProfitIfWin
            expectedVal = combinedTrueProb * netProfitIfWin
        } else {
            grossReturn = stake * combinedOdd
            netProfitIfWin = stake * (combinedOdd - 1.0)
            expectedVal = (combinedTrueProb * grossReturn) - stake
        }

        return BasketballSlip(
            type = type,
            title = title,
            subtitle = subtitle,
            selections = selections,
            combinedOdd = round2(combinedOdd),
            combinedTrueProb = combinedTrueProb,
            stake = round2(stake),
            stakeMode = stakeMode,
            potentialGrossReturn = round2(grossReturn),
            potentialNetProfit = round2(netProfitIfWin),
            expectedValue = round2(expectedVal),
            edgePercent = edgePct,
            isFullLeverageVariant = isFullLeverageVariant
        )
    }

    fun runCorrelatedMonteCarlo(
        matches: List<BasketballMatchAnalysis>,
        slips: List<BasketballSlip>,
        stakeMode: StakeMode,
        protectedBankroll: Double,
        iterations: Int = MONTE_CARLO_ITERATIONS,
        seed: Long = 20261119L
    ): MonteCarloReport {
        val totalDeployed = slips.sumOf { it.stake }
        if (matches.isEmpty() || slips.isEmpty() || totalDeployed <= 0.0) {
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
                bankrollProtectedAmount = protectedBankroll,
                totalDeployedStake = totalDeployed,
                histogramLabels = listOf("0/3", "1/3", "2/3", "3/3"),
                histogramFrequencies = listOf(1f, 0f, 0f, 0f)
            )
        }

        val rng = Random(seed)
        val matchIndexById = matches.mapIndexed { idx, m -> m.rawMatch.id to idx }.toMap()
        val matchCount = matches.size

        val qHomeMeans = Array(matchCount) { mIdx ->
            DoubleArray(4) { q -> matches[mIdx].projectedHomeTotal * QUARTER_WEIGHTS[q] }
        }
        val qAwayMeans = Array(matchCount) { mIdx ->
            DoubleArray(4) { q -> matches[mIdx].projectedAwayTotal * QUARTER_WEIGHTS[q] }
        }
        val qPaceSd = DoubleArray(matchCount) { mIdx ->
            if (matches[mIdx].rawMatch.isNbaFormat) 2.2 else 1.8
        }
        val qTeamSd = DoubleArray(matchCount) { mIdx ->
            if (matches[mIdx].rawMatch.isNbaFormat) 4.1 else 3.5
        }

        data class IndexedLeg(val matchIdx: Int, val market: BasketballMarketType, val line: Double)
        val indexedSlips = slips.map { slip ->
            slip.selections.mapNotNull { leg ->
                val idx = matchIndexById[leg.matchId] ?: return@mapNotNull null
                IndexedLeg(idx, leg.market, leg.numericLine)
            }
        }

        val simQ1Total = DoubleArray(matchCount)
        val simHtTotal = DoubleArray(matchCount)
        val simHomeFinal = DoubleArray(matchCount)
        val simAwayFinal = DoubleArray(matchCount)

        var atLeastOneWins = 0
        var majorityWins = 0
        var slip1Wins = 0
        var slip2Wins = 0
        var slip3Wins = 0
        var allThreeWins = 0
        val slipCount = slips.size.coerceAtLeast(1)
        val majorityThreshold = ((slipCount + 1) / 2).coerceAtLeast(1)
        val winBuckets = IntArray(slipCount + 1)
        var sumNetReturn = 0.0
        val sampleReturns = DoubleArray(iterations)

        for (iter in 0 until iterations) {
            for (m in 0 until matchCount) {
                var hSum = 0.0
                var aSum = 0.0
                var q1Sum = 0.0
                var htSum = 0.0
                val pSd = qPaceSd[m]
                val tSd = qTeamSd[m]

                for (q in 0 until 4) {
                    val paceShock = nextGaussian(rng) * pSd
                    val hQ = max(8.0, qHomeMeans[m][q] + paceShock + nextGaussian(rng) * tSd)
                    val aQ = max(8.0, qAwayMeans[m][q] + paceShock + nextGaussian(rng) * tSd)
                    hSum += hQ
                    aSum += aQ
                    if (q == 0) q1Sum = hQ + aQ
                    if (q == 1) htSum = hSum + aSum
                }

                if (abs(hSum - aSum) < 0.55) {
                    val otBase = if (matches[m].rawMatch.isNbaFormat) 10.5 else 8.5
                    val otH = max(2.0, otBase + nextGaussian(rng) * 3.2)
                    val otA = max(2.0, otBase + nextGaussian(rng) * 3.2)
                    hSum += otH
                    aSum += otA
                    if (abs(hSum - aSum) < 0.01) {
                        if (rng.nextBoolean()) hSum += 1.0 else aSum += 1.0
                    }
                }

                simQ1Total[m] = q1Sum
                simHtTotal[m] = htSum
                simHomeFinal[m] = hSum
                simAwayFinal[m] = aSum
            }

            var wonCount = 0
            var netIter = if (stakeMode == StakeMode.REAL_BANKROLL) -totalDeployed else 0.0

            for (sIdx in slips.indices) {
                val legs = indexedSlips[sIdx]
                if (legs.isEmpty()) continue
                var allHit = true
                for (leg in legs) {
                    val m = leg.matchIdx
                    val h = simHomeFinal[m]
                    val a = simAwayFinal[m]
                    val total = h + a
                    val margin = h - a
                    val hit = when (leg.market) {
                        BasketballMarketType.OVER_ULTRA_SAFE_SD,
                        BasketballMarketType.OVER_SAFE_1SD,
                        BasketballMarketType.ALT_TOTAL_SAFE,
                        BasketballMarketType.TOTAL_OVER -> total > leg.line
                        BasketballMarketType.TOTAL_UNDER -> total < leg.line
                        BasketballMarketType.HT_OVER_SAFE_SD,
                        BasketballMarketType.HT_OVER -> simHtTotal[m] > leg.line
                        BasketballMarketType.Q1_OVER_SAFE_SD,
                        BasketballMarketType.Q1_OVER -> simQ1Total[m] > leg.line
                        BasketballMarketType.Q1_UNDER -> simQ1Total[m] < leg.line
                        BasketballMarketType.HOME_ML -> h > a
                        BasketballMarketType.AWAY_ML -> a > h
                        BasketballMarketType.HOME_SPREAD -> (margin + leg.line) > 0.0
                        BasketballMarketType.AWAY_SPREAD -> (-margin + leg.line) > 0.0
                        BasketballMarketType.HOME_TEAM_OVER -> h > leg.line
                    }
                    if (!hit) {
                        allHit = false
                        break
                    }
                }

                if (allHit) {
                    wonCount++
                    if (sIdx == 0) slip1Wins++
                    if (sIdx == 1) slip2Wins++
                    if (sIdx == 2) slip3Wins++
                    netIter += slips[sIdx].potentialGrossReturn
                }
            }

            if (wonCount >= 1) atLeastOneWins++
            if (wonCount >= majorityThreshold) majorityWins++
            if (wonCount == slips.size) allThreeWins++
            winBuckets[min(wonCount, slipCount)]++
            sumNetReturn += netIter
            sampleReturns[iter] = netIter
        }

        val totalBankroll = (totalDeployed + protectedBankroll).coerceAtLeast(totalDeployed.coerceAtLeast(1.0))
        val dailyTarget10Eur = totalBankroll * 0.10
        val avgWinPayout = slips.map { it.potentialGrossReturn }.average().coerceAtLeast(0.01)
        val winsNeededForTarget10 = if (stakeMode == StakeMode.FREEBET) {
            kotlin.math.ceil(dailyTarget10Eur / avgWinPayout).toInt().coerceIn(1, slipCount)
        } else {
            kotlin.math.ceil((totalDeployed + dailyTarget10Eur) / avgWinPayout).toInt().coerceIn(1, slipCount)
        }
        val positiveDays = sampleReturns.count { it > 0.005 }
        val target10Days = sampleReturns.count { it >= dailyTarget10Eur - 1e-6 }

        sampleReturns.sort()
        val p95Index = ((iterations - 1) * 0.95).toInt().coerceIn(0, iterations - 1)
        val expectedNet = sumNetReturn / iterations
        val roiPct = if (totalDeployed > 0.0) (expectedNet / totalDeployed) * 100.0 else 0.0
        val labels = if (slipCount <= 3) (0..slipCount).map { "$it/$slipCount" } else (0..slipCount).map { "$it" }

        return MonteCarloReport(
            iterations = iterations,
            probAtLeastOneWin = atLeastOneWins.toDouble() / iterations,
            probSlip1Win = slip1Wins.toDouble() / iterations,
            probSlip2Win = slip2Wins.toDouble() / iterations,
            probSlip3Win = slip3Wins.toDouble() / iterations,
            probAllThreeWin = allThreeWins.toDouble() / iterations,
            expectedNetReturn = round2(expectedNet),
            expectedRoiPercent = roiPct,
            percentile95Return = round2(sampleReturns[p95Index]),
            bankrollProtectedAmount = protectedBankroll,
            totalDeployedStake = totalDeployed,
            histogramLabels = labels,
            histogramFrequencies = winBuckets.map { it.toFloat() / iterations.toFloat() },
            slipCount = slipCount,
            probMajorityWin = majorityWins.toDouble() / iterations,
            probPositiveDay = positiveDays.toDouble() / iterations,
            probDailyTarget10 = target10Days.toDouble() / iterations,
            winsNeededForTarget10 = winsNeededForTarget10
        )
    }

    internal fun normalCdf(z: Double): Double {
        val x = z / sqrt(2.0)
        val sign = if (x < 0) -1.0 else 1.0
        val ax = abs(x)
        val t = 1.0 / (1.0 + 0.3275911 * ax)
        val y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-ax * ax)
        return 0.5 * (1.0 + sign * y)
    }

    private fun nextGaussian(rng: Random): Double {
        val u1 = rng.nextDouble().coerceIn(1e-12, 1.0 - 1e-12)
        val u2 = rng.nextDouble()
        return sqrt(-2.0 * ln(u1)) * cos(2.0 * Math.PI * u2)
    }

    fun roundHalf(value: Double): Double = round(value - 0.5) + 0.5

    fun formatHalf(value: Double): String = String.format(Locale.US, "%.1f", value)

    private fun round1(value: Double): Double = round(value * 10.0) / 10.0
    private fun round2(value: Double): Double = round(value * 100.0) / 100.0
}
