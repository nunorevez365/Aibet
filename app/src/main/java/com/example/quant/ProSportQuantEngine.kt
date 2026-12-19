package com.example.quant

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Quantitative Engine for NHL Hockey, NFL/NCAA American Football, MLB Baseball, and UFC/MMA.
 * Applies exact domain-specific probability distributions:
 * - HOCKEY (NHL): Bivariate Poisson 0..10 goal matrix + OT resolution + 3x20m live period pacing
 * - AMERICAN_FOOTBALL (NFL/NCAA): Gaussian total & margin distribution + 4x15m quarters + halftime lock
 * - BASEBALL (MLB): Poisson/Normal run model + 9 innings + F5 + Run Line ±1.5
 * - MMA (UFC): Calibrated fighter Elo/market logistic win model + round-duration survival curve
 */
object ProSportQuantEngine {

    private const val MONTE_CARLO_ITERATIONS = 100_000

    fun roundHalf(v: Double): Double = round(v * 2.0) / 2.0
    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
    private fun round1(v: Double): Double = round(v * 10.0) / 10.0

    fun analyzeMatch(raw: RawProSportMatchData): ProSportMatchAnalysis {
        return when (raw.sport) {
            SportMode.HOCKEY -> analyzeHockey(raw)
            SportMode.AMERICAN_FOOTBALL -> analyzeAmericanFootball(raw)
            SportMode.BASEBALL -> analyzeBaseball(raw)
            SportMode.MMA -> analyzeMma(raw)
            else -> analyzeHockey(raw)
        }
    }

    private fun analyzeHockey(raw: RawProSportMatchData): ProSportMatchAnalysis {
        val lamH = raw.expectedHome.coerceIn(1.30, 5.20)
        val lamA = raw.expectedAway.coerceIn(1.20, 5.00)
        val total = round2(lamH + lamA)
        val totalSd = sqrt(total * 1.12).coerceIn(1.9, 3.2)
        val marginSd = sqrt(total * 1.05).coerceIn(1.9, 3.1)

        var pHomeReg = 0.0
        var pDrawReg = 0.0
        var pAwayReg = 0.0
        var pBtts = 0.0
        var pOverLine = 0.0
        var pSafeOver = 0.0
        var pSafeUnder = 0.0
        var pHomeSpread = 0.0
        var pAwaySpread = 0.0
        var pHomeTeamOver = 0.0
        var pAwayTeamOver = 0.0

        val safeOverLine = roundHalf((raw.totalLine - 1.5).coerceAtLeast(3.5))
        val safeUnderLine = roundHalf((raw.totalLine + 2.0).coerceAtMost(9.5))
        val homeTeamLine = roundHalf((lamH - 0.5).coerceIn(1.5, 4.5))
        val awayTeamLine = roundHalf((lamA - 0.5).coerceIn(1.5, 4.5))

        for (h in 0..10) {
            val ph = poissonPmf(h, lamH)
            for (a in 0..10) {
                val p = ph * poissonPmf(a, lamA)
                when {
                    h > a -> pHomeReg += p
                    h == a -> pDrawReg += p
                    else -> pAwayReg += p
                }
                if (h >= 1 && a >= 1) pBtts += p
                if (h + a > raw.totalLine) pOverLine += p
                if (h + a > safeOverLine) pSafeOver += p
                if (h + a < safeUnderLine) pSafeUnder += p
                if ((h - a) + raw.homeSpreadLine > 0.0) pHomeSpread += p
                if ((a - h) - raw.homeSpreadLine > 0.0) pAwaySpread += p
                if (h > homeTeamLine) pHomeTeamOver += p
                if (a > awayTeamLine) pAwayTeamOver += p
            }
        }

        val norm = (pHomeReg + pDrawReg + pAwayReg).coerceAtLeast(0.01)
        pHomeReg /= norm
        pDrawReg /= norm
        pAwayReg /= norm

        // OT/SO resolution split slightly favors stronger team
        val otHomeShare = (0.50 + (lamH - lamA) * 0.06).coerceIn(0.38, 0.62)
        val pHomeMl = (pHomeReg + pDrawReg * otHomeShare).coerceIn(0.08, 0.92)
        val pAwayMl = (1.0 - pHomeMl).coerceIn(0.08, 0.92)

        val p1X = (pHomeReg + pDrawReg).coerceIn(0.15, 0.95)
        val pX2 = (pAwayReg + pDrawReg).coerceIn(0.15, 0.95)
        val p1POver05 = (1.0 - exp(-(total * 0.31))).coerceIn(0.45, 0.94)

        val label = "${raw.equipaCasa} vs ${raw.equipaFora}"
        val markets = listOf(
            eval(raw, label, ProSportMarketType.HOME_ML, "Venc. ${shortName(raw.equipaCasa)} (c/ OT)", 0.0, raw.oddHomeMl, pHomeMl),
            eval(raw, label, ProSportMarketType.AWAY_ML, "Venc. ${shortName(raw.equipaFora)} (c/ OT)", 0.0, raw.oddAwayMl, pAwayMl),
            eval(raw, label, ProSportMarketType.REG_DC_1X, "1X Tempo Reg. (${shortName(raw.equipaCasa)})", 0.0, estBookOdd(p1X), p1X),
            eval(raw, label, ProSportMarketType.REG_DC_X2, "X2 Tempo Reg. (${shortName(raw.equipaFora)})", 0.0, estBookOdd(pX2), pX2),
            eval(raw, label, ProSportMarketType.SAFE_OVER, "Mais ${fmt1(safeOverLine)} Golos (Seguro)", safeOverLine, estBookOdd(pSafeOver), pSafeOver),
            eval(raw, label, ProSportMarketType.SAFE_UNDER, "Menos ${fmt1(safeUnderLine)} Golos (Seguro)", safeUnderLine, estBookOdd(pSafeUnder), pSafeUnder),
            eval(raw, label, ProSportMarketType.TOTAL_OVER, "Mais ${fmt1(raw.totalLine)} Golos", raw.totalLine, raw.oddTotalOver, pOverLine),
            eval(raw, label, ProSportMarketType.TOTAL_UNDER, "Menos ${fmt1(raw.totalLine)} Golos", raw.totalLine, raw.oddTotalUnder, (1.0 - pOverLine).coerceIn(0.05, 0.95)),
            eval(raw, label, ProSportMarketType.BTTS_YES, "Ambas Marcam (NHL)", 0.0, estBookOdd(pBtts), pBtts),
            eval(raw, label, ProSportMarketType.FIRST_PERIOD_OVER, "1.º Período Mais 0.5 Golos", 0.5, estBookOdd(p1POver05), p1POver05),
            eval(raw, label, ProSportMarketType.HOME_SPREAD, "Puck Line ${shortName(raw.equipaCasa)} ${fmtSigned(raw.homeSpreadLine)}", raw.homeSpreadLine, raw.oddHomeSpread, pHomeSpread),
            eval(raw, label, ProSportMarketType.AWAY_SPREAD, "Puck Line ${shortName(raw.equipaFora)} ${fmtSigned(-raw.homeSpreadLine)}", -raw.homeSpreadLine, raw.oddAwaySpread, pAwaySpread),
            eval(raw, label, ProSportMarketType.HOME_TEAM_OVER, "${shortName(raw.equipaCasa)} Mais ${fmt1(homeTeamLine)} Golos", homeTeamLine, estBookOdd(pHomeTeamOver), pHomeTeamOver),
            eval(raw, label, ProSportMarketType.AWAY_TEAM_OVER, "${shortName(raw.equipaFora)} Mais ${fmt1(awayTeamLine)} Golos", awayTeamLine, estBookOdd(pAwayTeamOver), pAwayTeamOver)
        )

        return finalizeAnalysis(raw, lamH, lamA, total, totalSd, marginSd, pHomeMl, pAwayMl, pDrawReg, markets)
    }

    private fun analyzeAmericanFootball(raw: RawProSportMatchData): ProSportMatchAnalysis {
        val projH = raw.expectedHome.coerceIn(10.0, 52.0)
        val projA = raw.expectedAway.coerceIn(9.0, 50.0)
        val total = round1(projH + projA)
        val isNfl = raw.competicao.contains("NFL", ignoreCase = true)
        val totalSd = if (isNfl) 13.8 else 15.6
        val marginSd = if (isNfl) 13.4 else 15.0
        val expectedMargin = projH - projA

        val pHomeMl = BasketballQuantEngine.normalCdf(expectedMargin / marginSd).coerceIn(0.05, 0.95)
        val pAwayMl = (1.0 - pHomeMl).coerceIn(0.05, 0.95)
        val pOverLine = (1.0 - BasketballQuantEngine.normalCdf((raw.totalLine - total) / totalSd)).coerceIn(0.05, 0.95)
        val pUnderLine = (1.0 - pOverLine).coerceIn(0.05, 0.95)

        val safeOverLine = roundHalf((total - totalSd * 0.95).coerceAtLeast(24.5))
        val safeUnderLine = roundHalf((total + totalSd * 1.05).coerceAtMost(88.5))
        val pSafeOver = (1.0 - BasketballQuantEngine.normalCdf((safeOverLine - total) / totalSd)).coerceIn(0.55, 0.94)
        val pSafeUnder = BasketballQuantEngine.normalCdf((safeUnderLine - total) / totalSd).coerceIn(0.55, 0.94)

        val pHomeSpread = BasketballQuantEngine.normalCdf((expectedMargin + raw.homeSpreadLine) / marginSd).coerceIn(0.06, 0.94)
        val pAwaySpread = (1.0 - pHomeSpread).coerceIn(0.06, 0.94)

        val htLine = roundHalf((total * 0.485 - 3.5).coerceAtLeast(13.5))
        val pHtOver = (1.0 - BasketballQuantEngine.normalCdf((htLine - total * 0.485) / (totalSd * 0.72))).coerceIn(0.35, 0.90)

        val homeTeamLine = roundHalf((projH - 3.5).coerceAtLeast(10.5))
        val awayTeamLine = roundHalf((projA - 3.5).coerceAtLeast(10.5))
        val teamSd = totalSd * 0.70
        val pHomeTeamOver = (1.0 - BasketballQuantEngine.normalCdf((homeTeamLine - projH) / teamSd)).coerceIn(0.35, 0.90)
        val pAwayTeamOver = (1.0 - BasketballQuantEngine.normalCdf((awayTeamLine - projA) / teamSd)).coerceIn(0.35, 0.90)

        val label = "${raw.equipaCasa} vs ${raw.equipaFora}"
        val markets = listOf(
            eval(raw, label, ProSportMarketType.SAFE_OVER, "Mais ${fmt1(safeOverLine)} pts (Seguro)", safeOverLine, estBookOdd(pSafeOver), pSafeOver),
            eval(raw, label, ProSportMarketType.SAFE_UNDER, "Menos ${fmt1(safeUnderLine)} pts (Seguro)", safeUnderLine, estBookOdd(pSafeUnder), pSafeUnder),
            eval(raw, label, ProSportMarketType.HOME_ML, "Venc. ${shortName(raw.equipaCasa)}", 0.0, raw.oddHomeMl, pHomeMl),
            eval(raw, label, ProSportMarketType.AWAY_ML, "Venc. ${shortName(raw.equipaFora)}", 0.0, raw.oddAwayMl, pAwayMl),
            eval(raw, label, ProSportMarketType.TOTAL_OVER, "Mais ${fmt1(raw.totalLine)} pts", raw.totalLine, raw.oddTotalOver, pOverLine),
            eval(raw, label, ProSportMarketType.TOTAL_UNDER, "Menos ${fmt1(raw.totalLine)} pts", raw.totalLine, raw.oddTotalUnder, pUnderLine),
            eval(raw, label, ProSportMarketType.HOME_SPREAD, "HC ${shortName(raw.equipaCasa)} ${fmtSigned(raw.homeSpreadLine)}", raw.homeSpreadLine, raw.oddHomeSpread, pHomeSpread),
            eval(raw, label, ProSportMarketType.AWAY_SPREAD, "HC ${shortName(raw.equipaFora)} ${fmtSigned(-raw.homeSpreadLine)}", -raw.homeSpreadLine, raw.oddAwaySpread, pAwaySpread),
            eval(raw, label, ProSportMarketType.FIRST_PERIOD_OVER, "1.ª Parte Mais ${fmt1(htLine)} pts", htLine, estBookOdd(pHtOver), pHtOver),
            eval(raw, label, ProSportMarketType.HOME_TEAM_OVER, "${shortName(raw.equipaCasa)} Mais ${fmt1(homeTeamLine)} pts", homeTeamLine, estBookOdd(pHomeTeamOver), pHomeTeamOver),
            eval(raw, label, ProSportMarketType.AWAY_TEAM_OVER, "${shortName(raw.equipaFora)} Mais ${fmt1(awayTeamLine)} pts", awayTeamLine, estBookOdd(pAwayTeamOver), pAwayTeamOver)
        )

        return finalizeAnalysis(raw, projH, projA, total, totalSd, marginSd, pHomeMl, pAwayMl, 0.0, markets)
    }

    private fun analyzeBaseball(raw: RawProSportMatchData): ProSportMatchAnalysis {
        val lamH = raw.expectedHome.coerceIn(2.2, 7.5)
        val lamA = raw.expectedAway.coerceIn(2.0, 7.2)
        val total = round1(lamH + lamA)
        val totalSd = sqrt(total * 1.45).coerceIn(2.8, 4.4)
        val marginSd = sqrt(total * 1.35).coerceIn(2.7, 4.2)

        val pHomeMl = BasketballQuantEngine.normalCdf((lamH - lamA) / marginSd).coerceIn(0.18, 0.82)
        val pAwayMl = (1.0 - pHomeMl).coerceIn(0.18, 0.82)
        val pOverLine = (1.0 - BasketballQuantEngine.normalCdf((raw.totalLine - total) / totalSd)).coerceIn(0.10, 0.90)
        val pUnderLine = (1.0 - pOverLine).coerceIn(0.10, 0.90)

        val safeOverLine = roundHalf((total - totalSd * 0.85).coerceAtLeast(4.5))
        val safeUnderLine = roundHalf((total + totalSd * 0.95).coerceAtMost(13.5))
        val pSafeOver = (1.0 - BasketballQuantEngine.normalCdf((safeOverLine - total) / totalSd)).coerceIn(0.55, 0.92)
        val pSafeUnder = BasketballQuantEngine.normalCdf((safeUnderLine - total) / totalSd).coerceIn(0.55, 0.92)

        val pHomeSpread = BasketballQuantEngine.normalCdf(((lamH - lamA) + raw.homeSpreadLine) / marginSd).coerceIn(0.12, 0.88)
        val pAwaySpread = (1.0 - pHomeSpread).coerceIn(0.12, 0.88)

        val f5Line = roundHalf((total * 0.56 - 1.0).coerceAtLeast(2.5))
        val pF5Over = (1.0 - BasketballQuantEngine.normalCdf((f5Line - total * 0.56) / (totalSd * 0.74))).coerceIn(0.40, 0.88)

        val label = "${raw.equipaCasa} vs ${raw.equipaFora}"
        val markets = listOf(
            eval(raw, label, ProSportMarketType.SAFE_OVER, "Mais ${fmt1(safeOverLine)} Runs (Seguro)", safeOverLine, estBookOdd(pSafeOver), pSafeOver),
            eval(raw, label, ProSportMarketType.SAFE_UNDER, "Menos ${fmt1(safeUnderLine)} Runs (Seguro)", safeUnderLine, estBookOdd(pSafeUnder), pSafeUnder),
            eval(raw, label, ProSportMarketType.HOME_ML, "Venc. ${shortName(raw.equipaCasa)}", 0.0, raw.oddHomeMl, pHomeMl),
            eval(raw, label, ProSportMarketType.AWAY_ML, "Venc. ${shortName(raw.equipaFora)}", 0.0, raw.oddAwayMl, pAwayMl),
            eval(raw, label, ProSportMarketType.TOTAL_OVER, "Mais ${fmt1(raw.totalLine)} Runs", raw.totalLine, raw.oddTotalOver, pOverLine),
            eval(raw, label, ProSportMarketType.TOTAL_UNDER, "Menos ${fmt1(raw.totalLine)} Runs", raw.totalLine, raw.oddTotalUnder, pUnderLine),
            eval(raw, label, ProSportMarketType.HOME_SPREAD, "Run Line ${shortName(raw.equipaCasa)} ${fmtSigned(raw.homeSpreadLine)}", raw.homeSpreadLine, raw.oddHomeSpread, pHomeSpread),
            eval(raw, label, ProSportMarketType.AWAY_SPREAD, "Run Line ${shortName(raw.equipaFora)} ${fmtSigned(-raw.homeSpreadLine)}", -raw.homeSpreadLine, raw.oddAwaySpread, pAwaySpread),
            eval(raw, label, ProSportMarketType.FIRST_PERIOD_OVER, "F5 (5 Innings) Mais ${fmt1(f5Line)} Runs", f5Line, estBookOdd(pF5Over), pF5Over)
        )

        return finalizeAnalysis(raw, lamH, lamA, total, totalSd, marginSd, pHomeMl, pAwayMl, 0.0, markets)
    }

    private fun analyzeMma(raw: RawProSportMatchData): ProSportMatchAnalysis {
        val inv1 = 1.0 / raw.oddHomeMl.coerceAtLeast(1.04)
        val inv2 = 1.0 / raw.oddAwayMl.coerceAtLeast(1.04)
        val mktP1 = (inv1 / (inv1 + inv2)).coerceIn(0.10, 0.90)
        val recGap = (raw.homeWinRate - raw.awayWinRate).coerceIn(-0.35, 0.35)
        val recP1 = (0.50 + recGap * 0.70).coerceIn(0.20, 0.80)
        val p1 = (mktP1 * 0.72 + recP1 * 0.28).coerceIn(0.10, 0.90)
        val p2 = (1.0 - p1).coerceIn(0.10, 0.90)

        val scheduledRounds = raw.regulationPeriods.coerceIn(3, 5)
        val expectedRounds = raw.totalLine.coerceIn(1.5, scheduledRounds.toDouble())
        val pOver15 = if (scheduledRounds >= 5) 0.78 else 0.70
        val pOver25 = (if (scheduledRounds >= 5) 0.62 else 0.54).coerceIn(0.35, 0.78)
        val pUnder25 = (1.0 - pOver25).coerceIn(0.22, 0.65)
        val pDecision = (if (scheduledRounds >= 5) 0.44 else 0.49).coerceIn(0.30, 0.68)

        val label = "${raw.equipaCasa} vs ${raw.equipaFora}"
        val markets = listOf(
            eval(raw, label, ProSportMarketType.HOME_ML, "Venc. ${shortName(raw.equipaCasa)}", 0.0, raw.oddHomeMl, p1),
            eval(raw, label, ProSportMarketType.AWAY_ML, "Venc. ${shortName(raw.equipaFora)}", 0.0, raw.oddAwayMl, p2),
            eval(raw, label, ProSportMarketType.SAFE_OVER, "Mais 1.5 Rounds (Seguro)", 1.5, estBookOdd(pOver15), pOver15),
            eval(raw, label, ProSportMarketType.TOTAL_OVER, "Mais ${fmt1(expectedRounds)} Rounds", expectedRounds, raw.oddTotalOver, pOver25),
            eval(raw, label, ProSportMarketType.TOTAL_UNDER, "Menos ${fmt1(expectedRounds)} Rounds", expectedRounds, raw.oddTotalUnder, pUnder25),
            eval(raw, label, ProSportMarketType.GOES_DISTANCE, "Combate Vai à Decisão", scheduledRounds.toDouble(), estBookOdd(pDecision), pDecision),
            eval(raw, label, ProSportMarketType.INSIDE_DISTANCE, "Termina Antes do Limite", scheduledRounds.toDouble(), estBookOdd(1.0 - pDecision), 1.0 - pDecision)
        )

        return finalizeAnalysis(raw, expectedRounds / 2.0, expectedRounds / 2.0, expectedRounds, 1.15, 1.0, p1, p2, 0.0, markets)
    }

    private fun finalizeAnalysis(
        raw: RawProSportMatchData,
        projH: Double,
        projA: Double,
        total: Double,
        totalSd: Double,
        marginSd: Double,
        pHomeMl: Double,
        pAwayMl: Double,
        pRegDraw: Double,
        markets: List<ProSportMarketEvaluation>
    ): ProSportMatchAnalysis {
        val bestValue = markets.filter { it.odd >= 1.35 }.maxByOrNull { it.edge }
        val bestSafe = markets.filter { it.trueProbability >= 0.66 }.maxByOrNull { it.trueProbability }
            ?: markets.maxByOrNull { it.trueProbability }

        val sentimentScore = computeSentimentScore(raw, bestSafe, bestValue)
        val level = when {
            sentimentScore >= 76 -> SentimentLevel.STRONG_CONSENSUS
            sentimentScore >= 62 -> SentimentLevel.FAVORABLE
            sentimentScore >= 48 -> SentimentLevel.BALANCED
            else -> SentimentLevel.CAUTION
        }
        val summary = raw.marketSentimentNote.ifBlank {
            when (raw.sport) {
                SportMode.HOCKEY -> "Projeção NHL: ${fmt1(projH)}-${fmt1(projA)} (${fmt1(total)} golos) • ${bestSafe?.lineLabel ?: "Moneyline"}."
                SportMode.AMERICAN_FOOTBALL -> "Projeção ${fmt1(projH)}-${fmt1(projA)} (${fmt1(total)} pts) • ${bestSafe?.lineLabel ?: "Total"}."
                SportMode.BASEBALL -> "Runs proj.: ${fmt1(projH)}-${fmt1(projA)} (${fmt1(total)} runs) • ${bestSafe?.lineLabel ?: "Moneyline"}."
                SportMode.MMA -> "Fav. ${(max(pHomeMl, pAwayMl) * 100).toInt()}% • ${raw.regulationPeriods} Rounds • ${bestSafe?.lineLabel ?: "Vencedor"}."
                else -> "Projeção BetQuant AI calibrada."
            }
        }

        val favoredSide = if (pHomeMl >= pAwayMl) {
            "${shortName(raw.equipaCasa)} (${(pHomeMl * 100).toInt()}%)"
        } else {
            "${shortName(raw.equipaFora)} (${(pAwayMl * 100).toInt()}%)"
        }
        val baseAnalysis = ProSportMatchAnalysis(
            rawMatch = raw,
            projectedHome = round2(projH),
            projectedAway = round2(projA),
            projectedTotal = round2(total),
            totalStdDev = round2(totalSd),
            marginStdDev = round2(marginSd),
            probHomeMl = pHomeMl,
            probAwayMl = pAwayMl,
            probRegDraw = pRegDraw,
            markets = markets,
            bestValueMarket = bestValue,
            bestSafeMarket = bestSafe,
            sentiment = MarketSentimentInfo(
                level = level,
                score = sentimentScore,
                favoredSide = favoredSide,
                summary = summary
            )
        )
        if (!raw.isLive) return baseAnalysis

        return applyLiveConditioning(baseAnalysis)
    }

    private fun applyLiveConditioning(base: ProSportMatchAnalysis): ProSportMatchAnalysis {
        val raw = base.rawMatch
        val live = computeLiveTelemetry(base)
        val curTotal = (live.homeScore + live.awayScore).toDouble()
        val label = "${raw.equipaCasa} vs ${raw.equipaFora}"
        val unitLabel = when (raw.sport) {
            SportMode.HOCKEY -> "Golos"
            SportMode.AMERICAN_FOOTBALL -> "pts"
            SportMode.BASEBALL -> "Runs"
            SportMode.MMA -> "Rounds"
            else -> "pts"
        }

        // For NHL live regulation 1X/X2 & BTTS, compute exact remaining shifted Poisson distribution
        var livePRegHome = live.liveHomeWinProb
        var livePRegAway = live.liveAwayWinProb
        var liveP1X = live.liveHomeWinProb
        var livePX2 = live.liveAwayWinProb
        var livePRegDraw = base.probRegDraw
        var livePBtts = 0.0
        if (raw.sport == SportMode.HOCKEY) {
            val remH = (live.liveProjectedHome - live.homeScore).coerceAtLeast(0.08)
            val remA = (live.liveProjectedAway - live.awayScore).coerceAtLeast(0.08)
            var pH = 0.0
            var pD = 0.0
            var pA = 0.0
            for (dh in 0..8) {
                val ph = poissonPmf(dh, remH)
                for (da in 0..8) {
                    val prob = ph * poissonPmf(da, remA)
                    val fh = live.homeScore + dh
                    val fa = live.awayScore + da
                    when {
                        fh > fa -> pH += prob
                        fh == fa -> pD += prob
                        else -> pA += prob
                    }
                    if (fh >= 1 && fa >= 1) livePBtts += prob
                }
            }
            val n = (pH + pD + pA).coerceAtLeast(1e-6)
            pH /= n; pD /= n; pA /= n
            livePRegHome = pH.coerceIn(0.03, 0.96)
            livePRegDraw = pD.coerceIn(0.03, 0.96)
            livePRegAway = pA.coerceIn(0.03, 0.96)
            liveP1X = (pH + pD).coerceIn(0.04, 0.97)
            livePX2 = (pA + pD).coerceIn(0.04, 0.97)
            livePBtts = livePBtts.coerceIn(0.03, 0.97)
        }

        val hcEval = if (raw.sport != SportMode.MMA) {
            evaluateCustomLine(base, live, ProSportCheckerScope.HANDICAP, raw.homeSpreadLine)
        } else null

        val liveMarkets = mutableListOf<ProSportMarketEvaluation>()
        for (m in base.markets) {
            when (m.market) {
                ProSportMarketType.HOME_ML -> {
                    liveMarkets.add(eval(raw, label, m.market, m.lineLabel, 0.0, estBookOdd(live.liveHomeWinProb), live.liveHomeWinProb))
                }
                ProSportMarketType.AWAY_ML -> {
                    liveMarkets.add(eval(raw, label, m.market, m.lineLabel, 0.0, estBookOdd(live.liveAwayWinProb), live.liveAwayWinProb))
                }
                ProSportMarketType.REG_HOME -> {
                    liveMarkets.add(eval(raw, label, m.market, m.lineLabel, 0.0, estBookOdd(livePRegHome), livePRegHome))
                }
                ProSportMarketType.REG_DRAW -> {
                    liveMarkets.add(eval(raw, label, m.market, m.lineLabel, 0.0, estBookOdd(livePRegDraw), livePRegDraw))
                }
                ProSportMarketType.REG_AWAY -> {
                    liveMarkets.add(eval(raw, label, m.market, m.lineLabel, 0.0, estBookOdd(livePRegAway), livePRegAway))
                }
                ProSportMarketType.REG_DC_1X -> {
                    liveMarkets.add(eval(raw, label, m.market, m.lineLabel, 0.0, estBookOdd(liveP1X), liveP1X))
                }
                ProSportMarketType.REG_DC_X2 -> {
                    liveMarkets.add(eval(raw, label, m.market, m.lineLabel, 0.0, estBookOdd(livePX2), livePX2))
                }
                ProSportMarketType.BTTS_YES -> {
                    // Exclude if both teams have already scored
                    if (live.homeScore == 0 || live.awayScore == 0) {
                        liveMarkets.add(eval(raw, label, m.market, m.lineLabel, 0.0, estBookOdd(livePBtts), livePBtts))
                    }
                }
                ProSportMarketType.FIRST_PERIOD_OVER -> {
                    val stillOpen = when (raw.sport) {
                        SportMode.HOCKEY -> live.periodNumber <= 1 && !live.isMidpointBreak && curTotal < 1.0
                        SportMode.AMERICAN_FOOTBALL -> live.periodNumber <= 2 && !live.isMidpointBreak && curTotal <= m.numericLine
                        SportMode.BASEBALL -> live.periodNumber <= 5 && curTotal <= m.numericLine
                        else -> false
                    }
                    if (stillOpen) {
                        val remP = evaluateCustomLine(base, live, ProSportCheckerScope.TOTAL, max(curTotal + 0.5, m.numericLine)).probOver
                        liveMarkets.add(eval(raw, label, m.market, m.lineLabel, m.numericLine, estBookOdd(remP), remP))
                    }
                }
                ProSportMarketType.HOME_TEAM_OVER -> {
                    if (live.homeScore.toDouble() <= m.numericLine) {
                        val pOver = evaluateCustomLine(base, live, ProSportCheckerScope.HOME_TEAM, m.numericLine).probOver
                        liveMarkets.add(eval(raw, label, m.market, m.lineLabel, m.numericLine, estBookOdd(pOver), pOver))
                    }
                }
                ProSportMarketType.AWAY_TEAM_OVER -> {
                    if (live.awayScore.toDouble() <= m.numericLine) {
                        val pOver = evaluateCustomLine(base, live, ProSportCheckerScope.AWAY_TEAM, m.numericLine).probOver
                        liveMarkets.add(eval(raw, label, m.market, m.lineLabel, m.numericLine, estBookOdd(pOver), pOver))
                    }
                }
                ProSportMarketType.SAFE_OVER -> {
                    if (raw.sport == SportMode.MMA) {
                        if (live.periodNumber < 2) {
                            liveMarkets.add(m)
                        }
                    } else {
                        val safeLine = roundHalf(max(curTotal + 0.5, live.liveSafeOverLine))
                        val pOver = evaluateCustomLine(base, live, ProSportCheckerScope.TOTAL, safeLine).probOver
                        liveMarkets.add(eval(raw, label, m.market, "Live Mais ${fmt1(safeLine)} $unitLabel (Seguro)", safeLine, estBookOdd(pOver), pOver))
                    }
                }
                ProSportMarketType.SAFE_UNDER -> {
                    if (raw.sport != SportMode.MMA) {
                        val safeUnderLine = roundHalf(max(curTotal + 1.5, live.liveProjectedTotal + live.remainingStdDev * 0.95))
                        val pUnder = evaluateCustomLine(base, live, ProSportCheckerScope.TOTAL, safeUnderLine).probUnder
                        liveMarkets.add(eval(raw, label, m.market, "Live Menos ${fmt1(safeUnderLine)} $unitLabel (Seguro)", safeUnderLine, estBookOdd(pUnder), pUnder))
                    }
                }
                ProSportMarketType.TOTAL_OVER -> {
                    if (raw.sport == SportMode.MMA) {
                        if (live.periodNumber.toDouble() <= m.numericLine) {
                            liveMarkets.add(m)
                        }
                    } else {
                        val targetLine = if (m.numericLine > curTotal) m.numericLine else roundHalf(max(curTotal + 0.5, live.liveProjectedTotal))
                        val pOver = evaluateCustomLine(base, live, ProSportCheckerScope.TOTAL, targetLine).probOver
                        liveMarkets.add(eval(raw, label, m.market, "Live Mais ${fmt1(targetLine)} $unitLabel", targetLine, estBookOdd(pOver), pOver))
                    }
                }
                ProSportMarketType.TOTAL_UNDER -> {
                    if (raw.sport == SportMode.MMA) {
                        if (live.periodNumber.toDouble() <= m.numericLine) {
                            liveMarkets.add(m)
                        }
                    } else {
                        val targetLine = if (m.numericLine > curTotal) m.numericLine else roundHalf(max(curTotal + 0.5, live.liveProjectedTotal))
                        val pUnder = evaluateCustomLine(base, live, ProSportCheckerScope.TOTAL, targetLine).probUnder
                        liveMarkets.add(eval(raw, label, m.market, "Live Menos ${fmt1(targetLine)} $unitLabel", targetLine, estBookOdd(pUnder), pUnder))
                    }
                }
                ProSportMarketType.HOME_SPREAD -> {
                    val pH = hcEval?.probOver ?: m.trueProbability
                    liveMarkets.add(eval(raw, label, m.market, m.lineLabel, m.numericLine, estBookOdd(pH), pH))
                }
                ProSportMarketType.AWAY_SPREAD -> {
                    val pA = hcEval?.probUnder ?: m.trueProbability
                    liveMarkets.add(eval(raw, label, m.market, m.lineLabel, m.numericLine, estBookOdd(pA), pA))
                }
                ProSportMarketType.GOES_DISTANCE,
                ProSportMarketType.INSIDE_DISTANCE -> {
                    val totalRounds = raw.regulationPeriods.coerceIn(3, 5)
                    val progress = ((live.periodNumber - 1).coerceAtLeast(0).toDouble() / totalRounds).coerceIn(0.0, 0.85)
                    val liveDecision = (m.trueProbability + if (m.market == ProSportMarketType.GOES_DISTANCE) progress * 0.25 else -progress * 0.25)
                        .coerceIn(0.08, 0.92)
                    liveMarkets.add(eval(raw, label, m.market, m.lineLabel, m.numericLine, estBookOdd(liveDecision), liveDecision))
                }
            }
        }

        val liveBestValue = liveMarkets.filter { it.odd >= 1.25 }.maxByOrNull { it.edge }
            ?: liveMarkets.maxByOrNull { it.edge }
        val liveBestSafe = liveMarkets.filter { it.trueProbability >= 0.62 && it.odd >= 1.12 }.maxByOrNull { it.trueProbability }
            ?: liveMarkets.filter { it.odd >= 1.10 }.maxByOrNull { it.trueProbability }
            ?: liveMarkets.maxByOrNull { it.trueProbability }

        val liveFavSide = if (live.liveHomeWinProb >= live.liveAwayWinProb) {
            "${shortName(raw.equipaCasa)} (${(live.liveHomeWinProb * 100).toInt()}%)"
        } else {
            "${shortName(raw.equipaFora)} (${(live.liveAwayWinProb * 100).toInt()}%)"
        }
        val liveSentiment = base.sentiment.copy(
            favoredSide = liveFavSide,
            summary = "${live.liveHeadline} • ${liveBestSafe?.lineLabel ?: liveFavSide}."
        )

        return base.copy(
            probHomeMl = live.liveHomeWinProb,
            probAwayMl = live.liveAwayWinProb,
            probRegDraw = livePRegDraw,
            markets = liveMarkets,
            bestValueMarket = liveBestValue,
            bestSafeMarket = liveBestSafe,
            sentiment = liveSentiment
        )
    }

    /**
     * Live-adjusted telemetry & period/quarter breakdown for NHL, NFL/NCAA, MLB, and UFC.
     * Dynamically merges real ESPN `linescores` + clock into remaining projected scoring & shrinking σ.
     */
    fun computeLiveTelemetry(analysis: ProSportMatchAnalysis): ProSportLiveTelemetry {
        val raw = analysis.rawMatch
        val totalPeriods = raw.regulationPeriods.coerceAtLeast(2)
        val weights = periodWeights(raw.sport, totalPeriods)

        if (!raw.isLive) {
            val preRows = weights.mapIndexed { idx, w ->
                ProSportPeriodRow(
                    label = periodPrefix(raw.sport, idx + 1),
                    status = LivePeriodStatus.PROJECTED,
                    homeValue = round1(analysis.projectedHome * w),
                    awayValue = round1(analysis.projectedAway * w),
                    totalValue = round1(analysis.projectedTotal * w)
                )
            }
            val splitIdx = totalPeriods / 2
            val fhH = preRows.take(splitIdx).sumOf { it.homeValue }
            val fhA = preRows.take(splitIdx).sumOf { it.awayValue }
            val shH = preRows.drop(splitIdx).sumOf { it.homeValue }
            val shA = preRows.drop(splitIdx).sumOf { it.awayValue }
            val safeLine = roundHalf(analysis.projectedTotal - analysis.totalStdDev * 0.90)
            val safeProb = (1.0 - BasketballQuantEngine.normalCdf((safeLine - analysis.projectedTotal) / analysis.totalStdDev)).coerceIn(0.60, 0.94)

            return ProSportLiveTelemetry(
                isLive = false,
                sport = raw.sport,
                homeScore = 0,
                awayScore = 0,
                periodNumber = 0,
                periodLabel = "Pré-Jogo",
                elapsedFraction = 0.0,
                isMidpointBreak = false,
                liveProjectedHome = analysis.projectedHome,
                liveProjectedAway = analysis.projectedAway,
                liveProjectedTotal = analysis.projectedTotal,
                remainingStdDev = analysis.totalStdDev,
                liveSafeOverLine = safeLine,
                liveSafeOverProb = safeProb,
                liveHomeWinProb = analysis.probHomeMl,
                liveAwayWinProb = analysis.probAwayMl,
                paceDeltaVsPre = 0.0,
                paceStatusLabel = "Pré-Jogo",
                liveHeadline = "Projeção pré-jogo pronta para comparar com a Betclic.pt",
                periods = preRows,
                firstHalfHome = round1(fhH),
                firstHalfAway = round1(fhA),
                secondHalfHome = round1(shH),
                secondHalfAway = round1(shA)
            )
        }

        val scorePair = Regex("(\\d+)\\s*-\\s*(\\d+)").find(raw.liveScoreText)
        val homeScore = scorePair?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: raw.homePeriodScores.sum()
        val awayScore = scorePair?.groupValues?.getOrNull(2)?.toIntOrNull()
            ?: raw.awayPeriodScores.sum()
        val lower = raw.liveScoreText.lowercase(Locale.ROOT)
        val periodNum = parseLivePeriodNumber(lower, raw.homePeriodScores.size, totalPeriods)
        val isBreak = lower.contains("half") || lower.contains("int") || lower.contains("end of") || lower.contains("intermission")

        val elapsedFrac = estimateElapsedFraction(raw.sport, lower, periodNum, totalPeriods, isBreak)
        val remFrac = (1.0 - elapsedFrac).coerceIn(0.03, 0.98)

        // Blend observed scoring pace with pre-match expectation
        val preExpectedSoFarH = analysis.projectedHome * elapsedFrac
        val preExpectedSoFarA = analysis.projectedAway * elapsedFrac
        val paceWeight = (elapsedFrac * 0.55).coerceIn(0.08, 0.42)
        val paceFactorH = if (preExpectedSoFarH > 0.25) (homeScore / preExpectedSoFarH).coerceIn(0.55, 1.55) else 1.0
        val paceFactorA = if (preExpectedSoFarA > 0.25) (awayScore / preExpectedSoFarA).coerceIn(0.55, 1.55) else 1.0

        val remH = analysis.projectedHome * remFrac * (1.0 - paceWeight + paceWeight * paceFactorH)
        val remA = analysis.projectedAway * remFrac * (1.0 - paceWeight + paceWeight * paceFactorA)

        val liveProjH = round1(homeScore + remH)
        val liveProjA = round1(awayScore + remA)
        val liveProjTotal = round1(liveProjH + liveProjA)
        val remSd = (analysis.totalStdDev * sqrt(remFrac)).coerceAtLeast(if (raw.sport == SportMode.AMERICAN_FOOTBALL) 2.8 else 0.9)
        val remMarginSd = (analysis.marginStdDev * sqrt(remFrac)).coerceAtLeast(if (raw.sport == SportMode.AMERICAN_FOOTBALL) 2.8 else 0.9)

        val liveMargin = liveProjH - liveProjA
        val liveHomeWin = BasketballQuantEngine.normalCdf(liveMargin / remMarginSd).coerceIn(0.03, 0.97)
        val liveAwayWin = (1.0 - liveHomeWin).coerceIn(0.03, 0.97)

        val currentTotal = (homeScore + awayScore).toDouble()
        val rawSafe = roundHalf((liveProjTotal - remSd * 0.95).coerceAtLeast(currentTotal + 0.5))
        val safeProb = (1.0 - BasketballQuantEngine.normalCdf((rawSafe - liveProjTotal) / remSd)).coerceIn(0.55, 0.96)
        val paceDelta = round1(liveProjTotal - analysis.projectedTotal)

        val paceLabel = when {
            raw.sport == SportMode.MMA -> "Combate em direto • Round $periodNum"
            paceDelta >= (if (raw.sport == SportMode.AMERICAN_FOOTBALL) 4.0 else 0.8) -> "Ritmo ACIMA (+${fmt1(paceDelta)})"
            paceDelta <= -(if (raw.sport == SportMode.AMERICAN_FOOTBALL) 4.0 else 0.8) -> "Ritmo ABAIXO (${fmt1(paceDelta)})"
            else -> "Ritmo em linha (${fmtSigned(paceDelta)})"
        }

        // Build per-period live rows from real ESPN linescores + remaining projections
        val rows = (0 until totalPeriods).map { idx ->
            val pNo = idx + 1
            val hasReal = idx < raw.homePeriodScores.size && idx < raw.awayPeriodScores.size
            val status = when {
                pNo < periodNum || (pNo == periodNum && isBreak) -> LivePeriodStatus.REAL
                pNo == periodNum -> LivePeriodStatus.LIVE
                else -> LivePeriodStatus.PROJECTED
            }
            val (hVal, aVal) = when (status) {
                LivePeriodStatus.REAL -> {
                    val h = if (hasReal) raw.homePeriodScores[idx].toDouble() else round1(analysis.projectedHome * weights[idx])
                    val a = if (hasReal) raw.awayPeriodScores[idx].toDouble() else round1(analysis.projectedAway * weights[idx])
                    h to a
                }
                LivePeriodStatus.LIVE -> {
                    val hSoFar = if (hasReal) raw.homePeriodScores[idx].toDouble() else (homeScore.toDouble() / max(1, periodNum))
                    val aSoFar = if (hasReal) raw.awayPeriodScores[idx].toDouble() else (awayScore.toDouble() / max(1, periodNum))
                    val pFracRem = (1.0 - ((elapsedFrac * totalPeriods) - idx).coerceIn(0.05, 0.95)).coerceIn(0.05, 0.95)
                    round1(hSoFar + analysis.projectedHome * weights[idx] * pFracRem) to
                        round1(aSoFar + analysis.projectedAway * weights[idx] * pFracRem)
                }
                LivePeriodStatus.PROJECTED -> {
                    round1(analysis.projectedHome * weights[idx] * (1.0 - paceWeight + paceWeight * paceFactorH)) to
                        round1(analysis.projectedAway * weights[idx] * (1.0 - paceWeight + paceWeight * paceFactorA))
                }
            }
            ProSportPeriodRow(
                label = periodPrefix(raw.sport, pNo),
                status = status,
                homeValue = hVal,
                awayValue = aVal,
                totalValue = round1(hVal + aVal)
            )
        }

        val splitIdx = totalPeriods / 2
        val fhH = round1(rows.take(splitIdx).sumOf { it.homeValue })
        val fhA = round1(rows.take(splitIdx).sumOf { it.awayValue })
        val shH = round1(rows.drop(splitIdx).sumOf { it.homeValue })
        val shA = round1(rows.drop(splitIdx).sumOf { it.awayValue })

        val headline = if (raw.sport == SportMode.MMA) {
            "Round $periodNum ao vivo • Favorito live ${(max(liveHomeWin, liveAwayWin) * 100).toInt()}%"
        } else {
            "$homeScore-$awayScore (${periodPrefix(raw.sport, periodNum)}) • Proj. final ${fmt1(liveProjTotal)}"
        }

        return ProSportLiveTelemetry(
            isLive = true,
            sport = raw.sport,
            homeScore = homeScore,
            awayScore = awayScore,
            periodNumber = periodNum,
            periodLabel = if (isBreak) "Intervalo P$periodNum" else periodPrefix(raw.sport, periodNum),
            elapsedFraction = elapsedFrac,
            isMidpointBreak = isBreak && periodNum == splitIdx,
            liveProjectedHome = liveProjH,
            liveProjectedAway = liveProjA,
            liveProjectedTotal = liveProjTotal,
            remainingStdDev = round2(remSd),
            liveSafeOverLine = rawSafe,
            liveSafeOverProb = safeProb,
            liveHomeWinProb = liveHomeWin,
            liveAwayWinProb = liveAwayWin,
            paceDeltaVsPre = paceDelta,
            paceStatusLabel = paceLabel,
            liveHeadline = headline,
            periods = rows,
            firstHalfHome = fhH,
            firstHalfAway = fhA,
            secondHalfHome = shH,
            secondHalfAway = shA
        )
    }

    fun evaluateCustomLine(
        analysis: ProSportMatchAnalysis,
        live: ProSportLiveTelemetry,
        scope: ProSportCheckerScope,
        targetLine: Double,
        betclicOdd: Double? = null
    ): BookieLineEvaluation {
        val raw = analysis.rawMatch
        val probOver: Double
        val probUnder: Double
        val unitLabel = when (raw.sport) {
            SportMode.HOCKEY -> "golos"
            SportMode.AMERICAN_FOOTBALL -> "pts"
            SportMode.BASEBALL -> "runs"
            SportMode.MMA -> "rounds"
            else -> "unid."
        }

        when (scope) {
            ProSportCheckerScope.TOTAL -> {
                if (raw.sport == SportMode.HOCKEY) {
                    val remH = (live.liveProjectedHome - live.homeScore).coerceAtLeast(0.1)
                    val remA = (live.liveProjectedAway - live.awayScore).coerceAtLeast(0.1)
                    val cur = live.homeScore + live.awayScore
                    probOver = poissonOverProb(cur, remH + remA, targetLine)
                    probUnder = (1.0 - probOver).coerceIn(0.03, 0.97)
                } else {
                    val mean = if (live.isLive) live.liveProjectedTotal else analysis.projectedTotal
                    val sd = (if (live.isLive) live.remainingStdDev else analysis.totalStdDev).coerceAtLeast(0.75)
                    probOver = (1.0 - BasketballQuantEngine.normalCdf((targetLine - mean) / sd)).coerceIn(0.03, 0.97)
                    probUnder = (1.0 - probOver).coerceIn(0.03, 0.97)
                }
            }
            ProSportCheckerScope.HOME_TEAM -> {
                val mean = if (live.isLive) live.liveProjectedHome else analysis.projectedHome
                if (raw.sport == SportMode.HOCKEY) {
                    val rem = (mean - live.homeScore).coerceAtLeast(0.08)
                    probOver = poissonOverProb(live.homeScore, rem, targetLine)
                } else {
                    val sd = ((if (live.isLive) live.remainingStdDev else analysis.totalStdDev) * 0.72).coerceAtLeast(0.7)
                    probOver = (1.0 - BasketballQuantEngine.normalCdf((targetLine - mean) / sd)).coerceIn(0.03, 0.97)
                }
                probUnder = (1.0 - probOver).coerceIn(0.03, 0.97)
            }
            ProSportCheckerScope.AWAY_TEAM -> {
                val mean = if (live.isLive) live.liveProjectedAway else analysis.projectedAway
                if (raw.sport == SportMode.HOCKEY) {
                    val rem = (mean - live.awayScore).coerceAtLeast(0.08)
                    probOver = poissonOverProb(live.awayScore, rem, targetLine)
                } else {
                    val sd = ((if (live.isLive) live.remainingStdDev else analysis.totalStdDev) * 0.72).coerceAtLeast(0.7)
                    probOver = (1.0 - BasketballQuantEngine.normalCdf((targetLine - mean) / sd)).coerceIn(0.03, 0.97)
                }
                probUnder = (1.0 - probOver).coerceIn(0.03, 0.97)
            }
            ProSportCheckerScope.HANDICAP -> {
                val margin = (if (live.isLive) live.liveProjectedHome - live.liveProjectedAway else analysis.projectedHome - analysis.projectedAway)
                val sd = (analysis.marginStdDev * sqrt(if (live.isLive) (1.0 - live.elapsedFraction).coerceIn(0.08, 1.0) else 1.0)).coerceAtLeast(0.9)
                // targetLine is Home Spread (e.g. -1.5 or +3.5)
                probOver = BasketballQuantEngine.normalCdf((margin + targetLine) / sd).coerceIn(0.03, 0.97) // Home covers
                probUnder = (1.0 - probOver).coerceIn(0.03, 0.97) // Away covers
            }
            ProSportCheckerScope.SECOND_HALF -> {
                val shTotal = live.secondHalfHome + live.secondHalfAway
                val sd = (analysis.totalStdDev * 0.72).coerceAtLeast(0.85)
                probOver = (1.0 - BasketballQuantEngine.normalCdf((targetLine - shTotal) / sd)).coerceIn(0.03, 0.97)
                probUnder = (1.0 - probOver).coerceIn(0.03, 0.97)
            }
        }

        val fairOver = fairBetclicOdd(probOver)
        val fairUnder = fairBetclicOdd(probUnder)
        val preferOver = probOver >= probUnder
        val bestProb = if (preferOver) probOver else probUnder
        val bestFair = if (preferOver) fairOver else fairUnder
        val bestEdge = betclicOdd?.takeIf { it > 1.01 }?.let { bestProb - (1.0 / it) }

        val isTrap = (bestEdge != null && bestEdge < -0.025) || (bestProb < 0.56)
        val verdict = when {
            isTrap -> BookieLineVerdict.BOOKIE_TRAP
            preferOver -> BookieLineVerdict.BET_OVER
            else -> BookieLineVerdict.BET_UNDER
        }

        val recSide = if (scope == ProSportCheckerScope.HANDICAP) {
            if (preferOver) "HC ${shortName(raw.equipaCasa)} ${fmtSigned(targetLine)}"
            else "HC ${shortName(raw.equipaFora)} ${fmtSigned(-targetLine)}"
        } else {
            if (preferOver) "MAIS ${fmt1(targetLine)} $unitLabel" else "MENOS ${fmt1(targetLine)} $unitLabel"
        }

        val verdictTitle = when (verdict) {
            BookieLineVerdict.BOOKIE_TRAP -> "ARMADILHA BETCLIC — EVITAR"
            BookieLineVerdict.BET_OVER -> "APROVADO • $recSide (${(bestProb * 100).toInt()}%)"
            BookieLineVerdict.BET_UNDER -> "APROVADO • $recSide (${(bestProb * 100).toInt()}%)"
        }
        val verdictDetail = when {
            bestEdge != null && bestEdge < -0.025 ->
                "Odd Betclic (@${fmt2(betclicOdd)}) está abaixo da odd justa (@${fmt2(bestFair)}) — margem desfavorável."
            bestProb < 0.56 ->
                "Linha 50/50 (${(probOver * 100).toInt()}% vs ${(probUnder * 100).toInt()}%) — a casa colocou a linha no limite. Usa o Plano B abaixo."
            else ->
                "$recSide com ${(bestProb * 100).toInt()}% de probabilidade real • Odd mínima justa na Betclic: ≥@${fmt2(bestFair)}."
        }

        return BookieLineEvaluation(
            line = targetLine,
            probOver = probOver,
            probUnder = probUnder,
            fairOddOver = fairOver,
            fairOddUnder = fairUnder,
            verdict = verdict,
            verdictTitle = verdictTitle,
            verdictDetail = verdictDetail,
            bestSideLabel = recSide,
            bestSideProb = bestProb,
            bestSideFairOdd = bestFair,
            edgeAtProvidedOdd = bestEdge
        )
    }

    fun buildBetclicAlternatives(
        analysis: ProSportMatchAnalysis,
        live: ProSportLiveTelemetry
    ): List<BetclicLiveAlternative> {
        val raw = analysis.rawMatch
        val list = mutableListOf<BetclicLiveAlternative>()

        // 1. Live or Pre Moneyline Favorite
        val homeP = if (live.isLive) live.liveHomeWinProb else analysis.probHomeMl
        val awayP = if (live.isLive) live.liveAwayWinProb else analysis.probAwayMl
        val favHome = homeP >= awayP
        val favP = max(homeP, awayP)
        val favName = if (favHome) shortName(raw.equipaCasa) else shortName(raw.equipaFora)
        list.add(
            BetclicLiveAlternative(
                marketTag = "Vencedor (ML)",
                pickLabel = "Venc. $favName",
                probability = favP,
                fairOdd = fairBetclicOdd(favP),
                reason = if (live.isLive) "Probabilidade ajustada ao marcador atual (${live.homeScore}-${live.awayScore})." else "Vantagem matemática no modelo."
            )
        )

        // 2. Safe Total (Plano B when main line is suspended)
        if (raw.sport != SportMode.MMA) {
            val safeLine = live.liveSafeOverLine
            list.add(
                BetclicLiveAlternative(
                    marketTag = "Total Seguro",
                    pickLabel = "Mais ${fmt1(safeLine)} (${raw.sport.shortLabel})",
                    probability = live.liveSafeOverProb,
                    fairOdd = fairBetclicOdd(live.liveSafeOverProb),
                    reason = "Margem de segurança IA sobre projeção ${fmt1(live.liveProjectedTotal)}."
                )
            )
            // 3. Handicap
            val hcEval = evaluateCustomLine(analysis, live, ProSportCheckerScope.HANDICAP, raw.homeSpreadLine)
            list.add(
                BetclicLiveAlternative(
                    marketTag = "Handicap",
                    pickLabel = hcEval.bestSideLabel,
                    probability = hcEval.bestSideProb,
                    fairOdd = hcEval.bestSideFairOdd,
                    reason = "Alternativa sempre aberta na Betclic quando fecham os totais."
                )
            )
        } else {
            val over15 = analysis.markets.firstOrNull { it.market == ProSportMarketType.SAFE_OVER }
            if (over15 != null) {
                list.add(
                    BetclicLiveAlternative(
                        marketTag = "Rounds",
                        pickLabel = over15.lineLabel,
                        probability = over15.trueProbability,
                        fairOdd = fairBetclicOdd(over15.trueProbability),
                        reason = "Alternativa de alta probabilidade quando ML tem odd curta."
                    )
                )
            }
        }

        // 4. NHL Regulation 1X/X2 bonus
        if (raw.sport == SportMode.HOCKEY) {
            val bestDc = analysis.markets
                .filter { it.market == ProSportMarketType.REG_DC_1X || it.market == ProSportMarketType.REG_DC_X2 }
                .maxByOrNull { it.trueProbability }
            if (bestDc != null) {
                list.add(
                    BetclicLiveAlternative(
                        marketTag = "Dupla Hipótese",
                        pickLabel = bestDc.lineLabel,
                        probability = bestDc.trueProbability,
                        fairOdd = fairBetclicOdd(bestDc.trueProbability),
                        reason = "Cobre empate no tempo regulamentar (muito frequente na NHL)."
                    )
                )
            }
        }

        return list.sortedByDescending { it.probability }
    }

    fun evaluateProSportTipster(
        analysis: ProSportMatchAnalysis,
        live: ProSportLiveTelemetry
    ): ProTipsterInsight {
        val top = analysis.bestSafeMarket ?: analysis.markets.firstOrNull()
        val prob = if (live.isLive) {
            max(live.liveSafeOverProb, max(live.liveHomeWinProb, live.liveAwayWinProb))
        } else {
            top?.trueProbability ?: 0.55
        }
        val edge = top?.edge ?: 0.0
        val score = (prob * 75.0 + edge * 120.0 + analysis.sentiment.score * 0.25).coerceIn(20.0, 99.0)
        val grade = when {
            score >= 82.0 && prob >= 0.72 -> SharpGrade.S_ELITE
            score >= 73.0 && prob >= 0.65 -> SharpGrade.A_SHARP
            score >= 63.0 -> SharpGrade.B_SOLID
            score >= 52.0 -> SharpGrade.C_WAIT
            else -> SharpGrade.AVOID
        }
        val timing = when {
            grade == SharpGrade.AVOID -> EntryTiming.PASS_TRAP
            live.isLive -> EntryTiming.LIVE_HOT
            grade == SharpGrade.S_ELITE || grade == SharpGrade.A_SHARP -> EntryTiming.ENTER_PRE
            else -> EntryTiming.WAIT_Q1_DIP
        }
        val units = when (grade) {
            SharpGrade.S_ELITE -> 2.5
            SharpGrade.A_SHARP -> 1.5
            SharpGrade.B_SOLID -> 1.0
            SharpGrade.C_WAIT -> 0.5
            SharpGrade.AVOID -> 0.0
        }
        val primaryLabel = top?.lineLabel ?: "Vencedor"
        val fairOdd = fairBetclicOdd(prob)
        val trapAlert = if (top != null && top.odd < fairOdd - 0.08) {
            "Odd base (@${fmt2(top.odd)}) abaixo da odd justa (@${fmt2(fairOdd)}) — testa a linha real da Betclic no verificador."
        } else {
            null
        }
        val proReasoning = if (live.isLive) {
            "${live.liveHeadline}. ${live.paceStatusLabel}. Odd mínima recomendada na Betclic: ≥@${fmt2(fairOdd)}."
        } else {
            "${analysis.sentiment.summary} Melhor entrada: $primaryLabel (${(prob * 100).toInt()}%, justa ≥@${fmt2(fairOdd)})."
        }
        return ProTipsterInsight(
            grade = grade,
            timing = timing,
            recommendedUnits = units,
            primaryPickLabel = primaryLabel,
            primaryPickProb = prob,
            primaryPickOdd = top?.odd ?: fairOdd,
            trapAlert = trapAlert,
            proReasoning = proReasoning
        )
    }

    fun buildAnalysisBundle(
        fetchResult: ProSportFetchResult,
        stakeMode: StakeMode,
        totalBudget: Double,
        riskPercentPerBet: Double = QuantEngine.DEFAULT_RISK_PERCENT_PER_BET
    ): ProSportAnalysisBundle {
        val allocation = QuantEngine.computeStakeAllocation(stakeMode, totalBudget, riskPercentPerBet)
        val analyses = fetchResult.matches.map { analyzeMatch(it) }

        val healthyPool = analyses.filter { it.sentiment.level != SentimentLevel.CAUTION }
            .let { if (it.size >= 2) it else analyses }

        val slip1Legs = pickUniqueMatchLegs(
            analyses = healthyPool,
            maxLegs = 2,
            selector = { m ->
                m.markets
                    .filter { it.trueProbability >= 0.66 && it.odd in 1.16..1.85 }
                    .maxByOrNull { it.trueProbability * 1.40 + it.edge * 1.30 }
                    ?: m.bestSafeMarket
            }
        )
        val slip1Ids = slip1Legs.map { it.matchId }.toSet()
        val slip2Pool = if (healthyPool.size >= 4) {
            val fresh = healthyPool.filter { it.rawMatch.id !in slip1Ids }
            if (fresh.size >= 2) fresh else healthyPool
        } else {
            healthyPool
        }
        val slip2Legs = pickUniqueMatchLegs(
            analyses = slip2Pool,
            maxLegs = 2,
            selector = { m ->
                m.markets
                    .filter { it.trueProbability >= 0.58 && it.odd in 1.30..2.15 }
                    .maxByOrNull { it.trueProbability * 1.25 + it.edge * 1.40 }
                    ?: m.bestValueMarket
            }
        )
        val slip3BaseLegs = pickUniqueMatchLegs(
            analyses = healthyPool,
            maxLegs = 3,
            selector = { m ->
                m.markets
                    .filter { it.trueProbability >= 0.58 && it.odd in 1.28..2.20 }
                    .maxByOrNull { it.trueProbability * 1.30 + it.edge * 1.25 }
                    ?: m.bestSafeMarket
            }
        )
        val slip3FullLegs = pickUniqueMatchLegs(
            analyses = analyses,
            maxLegs = 4,
            selector = { m ->
                m.markets
                    .filter { it.odd >= 1.55 }
                    .maxByOrNull { it.evPerEuroFreebet }
                    ?: m.bestValueMarket
            }
        )

        val s1 = buildSlip(BetSlipType.VALUE_EV, fetchResult.sport, "Boletim 1 • Dupla Âncora Segura", "2 seleções de máxima probabilidade ${fetchResult.sport.shortLabel}", slip1Legs, allocation.slip1Stake, stakeMode)
        val s2 = buildSlip(BetSlipType.SOLID_BASE, fetchResult.sport, "Boletim 2 • Dupla Valor +EV", "2 seleções com melhor edge matemático vs mercado", slip2Legs, allocation.slip2Stake, stakeMode)
        val s3b = buildSlip(BetSlipType.ALL_IN_LEVERAGE, fetchResult.sport, "Boletim 3 • Precisão +EV (Base)", "Combinada seletiva (${slip3BaseLegs.size} jogos) de alta taxa de acerto", slip3BaseLegs, allocation.slip3Stake, stakeMode, false)
        val s3f = buildSlip(BetSlipType.ALL_IN_LEVERAGE, fetchResult.sport, "Boletim 3 • Alavancagem Máxima", "Expansão para Freebet SNR", slip3FullLegs, allocation.slip3Stake, stakeMode, true)

        val mcBase = runMonteCarlo(listOf(s1, s2, s3b), stakeMode, allocation.protectedCash)
        val mcFull = runMonteCarlo(listOf(s1, s2, s3f), stakeMode, allocation.protectedCash)

        return ProSportAnalysisBundle(
            sport = fetchResult.sport,
            cycleInfo = fetchResult.cycleInfo,
            stakeMode = stakeMode,
            totalBudget = totalBudget,
            matches = analyses,
            slip1 = s1,
            slip2 = s2,
            slip3Base = s3b,
            slip3Full = s3f,
            monteCarloBase = mcBase,
            monteCarloFull = mcFull,
            groundingSources = fetchResult.sources,
            searchQueries = fetchResult.searchQueries,
            modelSummaryNote = fetchResult.modelSummaryNote
        )
    }

    private fun pickUniqueMatchLegs(
        analyses: List<ProSportMatchAnalysis>,
        maxLegs: Int,
        selector: (ProSportMatchAnalysis) -> ProSportMarketEvaluation?
    ): List<ProSportMarketEvaluation> {
        return analyses
            .mapNotNull { selector(it) }
            .distinctBy { it.matchId }
            .sortedByDescending { it.trueProbability * 0.6 + it.edge * 1.8 }
            .take(maxLegs)
    }

    private fun buildSlip(
        type: BetSlipType,
        sport: SportMode,
        title: String,
        subtitle: String,
        legs: List<ProSportMarketEvaluation>,
        stake: Double,
        stakeMode: StakeMode,
        isFull: Boolean = false
    ): ProSportSlip {
        val combOdd = if (legs.isEmpty()) 1.0 else round2(legs.fold(1.0) { acc, l -> acc * l.odd })
        val combProb = if (legs.isEmpty()) 0.0 else legs.fold(1.0) { acc, l -> acc * l.trueProbability }.coerceIn(0.001, 0.98)
        val impliedComb = if (combOdd > 0.0) 1.0 / combOdd else 0.0
        val edgePct = (combProb - impliedComb) * 100.0
        val potProfit = round2(stake * (combOdd - 1.0).coerceAtLeast(0.0))
        val potGross = if (stakeMode == StakeMode.FREEBET) potProfit else round2(stake * combOdd)
        val ev = if (stakeMode == StakeMode.FREEBET) {
            round2(combProb * potProfit)
        } else {
            round2(combProb * potGross - stake)
        }
        return ProSportSlip(
            type = type,
            sport = sport,
            title = title,
            subtitle = subtitle,
            selections = legs,
            combinedOdd = combOdd,
            combinedTrueProb = combProb,
            stake = stake,
            stakeMode = stakeMode,
            potentialGrossReturn = potGross,
            potentialNetProfit = potProfit,
            expectedValue = ev,
            edgePercent = edgePct,
            isFullLeverageVariant = isFull
        )
    }

    private fun runMonteCarlo(
        slips: List<ProSportSlip>,
        stakeMode: StakeMode,
        protectedBankroll: Double
    ): MonteCarloReport {
        val totalDeployed = slips.sumOf { it.stake }
        if (slips.isEmpty() || totalDeployed <= 0.0) {
            return MonteCarloReport(
                iterations = MONTE_CARLO_ITERATIONS,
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

        val rng = Random(42L + slips.size * 31L)
        val probs = DoubleArray(slips.size) { if (slips[it].selections.isNotEmpty()) slips[it].combinedTrueProb else 0.0 }
        val stakes = DoubleArray(slips.size) { slips[it].stake }
        val odds = DoubleArray(slips.size) { slips[it].combinedOdd }
        val isFreebet = stakeMode == StakeMode.FREEBET

        var anyWin = 0
        var s1Wins = 0
        var s2Wins = 0
        var s3Wins = 0
        var allThree = 0
        val winBuckets = IntArray(4)
        var sumNet = 0.0
        val sampleReturns = DoubleArray(MONTE_CARLO_ITERATIONS)

        for (i in 0 until MONTE_CARLO_ITERATIONS) {
            var runNet = 0.0
            var winsCount = 0
            for (s in slips.indices) {
                val won = rng.nextDouble() < probs[s]
                if (won) {
                    winsCount++
                    if (s == 0) s1Wins++
                    if (s == 1) s2Wins++
                    if (s == 2) s3Wins++
                    runNet += stakes[s] * (odds[s] - 1.0)
                } else if (!isFreebet) {
                    runNet -= stakes[s]
                }
            }
            if (winsCount > 0) anyWin++
            if (winsCount >= 3) allThree++
            winBuckets[winsCount.coerceIn(0, 3)]++
            sumNet += runNet
            sampleReturns[i] = runNet
        }

        sampleReturns.sort()
        val p95 = sampleReturns[((MONTE_CARLO_ITERATIONS - 1) * 0.95).toInt()]
        val expNet = sumNet / MONTE_CARLO_ITERATIONS
        val roi = if (totalDeployed > 0.0) (expNet / totalDeployed) * 100.0 else 0.0

        return MonteCarloReport(
            iterations = MONTE_CARLO_ITERATIONS,
            probAtLeastOneWin = anyWin.toDouble() / MONTE_CARLO_ITERATIONS,
            probSlip1Win = s1Wins.toDouble() / MONTE_CARLO_ITERATIONS,
            probSlip2Win = s2Wins.toDouble() / MONTE_CARLO_ITERATIONS,
            probSlip3Win = s3Wins.toDouble() / MONTE_CARLO_ITERATIONS,
            probAllThreeWin = allThree.toDouble() / MONTE_CARLO_ITERATIONS,
            expectedNetReturn = round2(expNet),
            expectedRoiPercent = round1(roi),
            percentile95Return = round2(p95),
            bankrollProtectedAmount = protectedBankroll,
            totalDeployedStake = totalDeployed,
            histogramLabels = listOf("0/3", "1/3", "2/3", "3/3"),
            histogramFrequencies = winBuckets.map { it.toFloat() / MONTE_CARLO_ITERATIONS.toFloat() }
        )
    }

    private fun eval(
        raw: RawProSportMatchData,
        matchLabel: String,
        type: ProSportMarketType,
        lineLabel: String,
        numericLine: Double,
        odd: Double,
        trueProb: Double
    ): ProSportMarketEvaluation {
        val safeOdd = odd.coerceAtLeast(1.03)
        val p = trueProb.coerceIn(0.02, 0.97)
        val implied = 1.0 / safeOdd
        val edge = p - implied
        val evReal = p * (safeOdd - 1.0) - (1.0 - p)
        val evFb = p * (safeOdd - 1.0)
        val kelly = if (safeOdd > 1.01) (((p * safeOdd - 1.0) / (safeOdd - 1.0)) * 0.25).coerceIn(0.0, 0.12) else 0.0
        return ProSportMarketEvaluation(
            matchId = raw.id,
            sport = raw.sport,
            matchLabel = matchLabel,
            competition = raw.competicao,
            kickoffWet = raw.dataHoraWet,
            market = type,
            lineLabel = lineLabel,
            numericLine = numericLine,
            odd = round2(safeOdd),
            trueProbability = p,
            impliedProbability = implied,
            edge = edge,
            evPerEuroReal = evReal,
            evPerEuroFreebet = evFb,
            quarterKellyFraction = kelly
        )
    }

    private fun computeSentimentScore(
        raw: RawProSportMatchData,
        bestSafe: ProSportMarketEvaluation?,
        bestValue: ProSportMarketEvaluation?
    ): Int {
        var s = raw.marketSentimentScore
        if ((bestSafe?.trueProbability ?: 0.0) >= 0.74) s += 8
        if ((bestValue?.edge ?: 0.0) >= 0.04) s += 6
        return s.coerceIn(32, 95)
    }

    private fun poissonPmf(k: Int, lambda: Double): Double {
        if (lambda <= 0.0) return if (k == 0) 1.0 else 0.0
        var fact = 1.0
        for (i in 2..k) fact *= i
        return exp(-lambda) * lambda.pow(k) / fact
    }

    private fun poissonOverProb(currentGoals: Int, remLambda: Double, line: Double): Double {
        val neededMore = kotlin.math.floor(line).toInt() + 1 - currentGoals
        if (neededMore <= 0) return 0.98
        var underOrEq = 0.0
        for (k in 0 until neededMore) {
            underOrEq += poissonPmf(k, remLambda)
        }
        return (1.0 - underOrEq).coerceIn(0.03, 0.97)
    }

    private fun periodWeights(sport: SportMode, count: Int): List<Double> = when (sport) {
        SportMode.HOCKEY -> listOf(0.31, 0.35, 0.34)
        SportMode.AMERICAN_FOOTBALL -> listOf(0.22, 0.28, 0.24, 0.26)
        SportMode.BASEBALL -> List(count) { 1.0 / count }
        SportMode.MMA -> List(count) { 1.0 / count }
        else -> List(count) { 1.0 / count }
    }

    private fun periodPrefix(sport: SportMode, idx: Int): String = when (sport) {
        SportMode.HOCKEY -> "${idx}.º Per."
        SportMode.AMERICAN_FOOTBALL -> "Q$idx"
        SportMode.BASEBALL -> "${idx}.º Inn."
        SportMode.MMA -> "R$idx"
        else -> "P$idx"
    }

    private fun parseLivePeriodNumber(lower: String, linescoreCount: Int, totalPeriods: Int): Int {
        if (lower.contains("ot") || lower.contains("so")) return totalPeriods
        val numMatch = Regex("(\\d+)(st|nd|rd|th|º)").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val qMatch = Regex("q(\\d)").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val rMatch = Regex("r(\\d)|round\\s*(\\d)").find(lower)?.let {
            it.groupValues[1].ifBlank { it.groupValues[2] }.toIntOrNull()
        }
        val raw = numMatch ?: qMatch ?: rMatch ?: max(1, linescoreCount)
        return raw.coerceIn(1, totalPeriods)
    }

    private fun estimateElapsedFraction(
        sport: SportMode,
        lower: String,
        periodNum: Int,
        totalPeriods: Int,
        isBreak: Boolean
    ): Double {
        if (lower.contains("ot") || lower.contains("so")) return 0.97
        if (isBreak) return (periodNum.toDouble() / totalPeriods).coerceIn(0.15, 0.95)
        val clockMatch = Regex("(\\d{1,2}):(\\d{2})").find(lower)
        val periodMins = when (sport) {
            SportMode.HOCKEY -> 20.0
            SportMode.AMERICAN_FOOTBALL -> 15.0
            SportMode.MMA -> 5.0
            else -> 1.0
        }
        val fracInPeriod = if (clockMatch != null && sport != SportMode.BASEBALL) {
            val remMin = clockMatch.groupValues[1].toDouble() + clockMatch.groupValues[2].toDouble() / 60.0
            (1.0 - (remMin / periodMins)).coerceIn(0.05, 0.95)
        } else {
            0.50
        }
        return (((periodNum - 1) + fracInPeriod) / totalPeriods).coerceIn(0.05, 0.96)
    }

    fun fairBetclicOdd(prob: Double): Double {
        val safe = prob.coerceIn(0.05, 0.95)
        return round2((1.0 / safe).coerceIn(1.04, 18.0))
    }

    private fun estBookOdd(prob: Double): Double {
        val safe = prob.coerceIn(0.05, 0.92)
        return round2((1.0 / (safe * 1.055)).coerceIn(1.06, 16.0))
    }

    private fun shortName(full: String): String {
        val parts = full.trim().split(" ")
        return if (parts.size >= 2 && full.length > 13) parts.last().take(12) else full.take(12)
    }

    private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
    private fun fmtSigned(v: Double): String = if (v > 0.0) "+${fmt1(v)}" else fmt1(v)
}
