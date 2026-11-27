package com.example.quant

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sqrt

enum class SharpGrade(val badge: String, val label: String) {
    S_ELITE("S", "Elite • Confiança Máxima"),
    A_SHARP("A+", "Sharp • Muito Forte"),
    B_SOLID("A", "Sólida • Boa Prob."),
    C_WAIT("B", "Cautela / Aguardar"),
    AVOID("EVITAR", "Armadilha / Risco")
}

enum class EntryTiming(val badge: String) {
    LIVE_HOT("LIVE QUENTE"),
    ENTER_PRE("ENTRAR PRÉ"),
    WAIT_LIVE_15("ESPERAR 15'"),
    WAIT_Q1_DIP("QUEBRA LIVE"),
    PASS_TRAP("EVITAR")
}

enum class BookieLineVerdict(val label: String) {
    BET_OVER("APOSTAR MAIS"),
    BET_UNDER("APOSTAR MENOS"),
    BOOKIE_TRAP("ARMADILHA 50/50 — EVITAR")
}

enum class FootballLineScope(val label: String) {
    FULL_MATCH("Jogo Todo"),
    FIRST_HALF("1.ª Parte"),
    SECOND_HALF("2.ª Parte")
}

data class BookieLineEvaluation(
    val line: Double,
    val probOver: Double,
    val probUnder: Double,
    val fairOddOver: Double,
    val fairOddUnder: Double,
    val verdict: BookieLineVerdict,
    val verdictTitle: String,
    val verdictDetail: String,
    val bestSideLabel: String,
    val bestSideProb: Double,
    val bestSideFairOdd: Double,
    val edgeAtProvidedOdd: Double?
)

enum class RadarSignalType(val badge: String) {
    LIVE_GOAL_WINDOW("LIVE QUENTE"),
    LIVE_PACE_WINDOW("RITMO LIVE"),
    LIVE_TENNIS_EDGE("MARKOV LIVE"),
    PRE_LIVE_ELITE("PRÉ-LIVE TOP"),
    PRE_STARTING_SOON("ARRANCA JÁ")
}

data class RadarSignal(
    val alertKey: String,
    val watchKey: String,
    val sport: SportMode,
    val matchId: String,
    val matchTitle: String,
    val competition: String,
    val isLive: Boolean,
    val isWatched: Boolean,
    val signalType: RadarSignalType,
    val grade: SharpGrade,
    val betclicActionLabel: String,
    val probability: Double,
    val fairOdd: Double,
    val urgencyScore: Double,
    val liveScoreOrTime: String,
    val summary: String
)

data class HalfTimeProfile(
    val lambda1HHome: Double,
    val lambda1HAway: Double,
    val lambda2HHome: Double,
    val lambda2HAway: Double,
    val firstHalfShare: Double,
    // 1st Half (1P) Betclic markets
    val prob1HOver05: Double,
    val fairOdd1HOver05: Double,
    val prob1HOver15: Double,
    val fairOdd1HOver15: Double,
    val prob1HBtts: Double,
    val fairOdd1HBtts: Double,
    val prob1HHome: Double,
    val prob1HDraw: Double,
    val prob1HAway: Double,
    val prob1HHomeScores: Double,
    val prob1HAwayScores: Double,
    // 2nd Half (2P) Betclic markets
    val prob2HOver05: Double,
    val fairOdd2HOver05: Double,
    val prob2HOver15: Double,
    val fairOdd2HOver15: Double,
    val prob2HBtts: Double,
    val fairOdd2HBtts: Double,
    val prob2HHome: Double,
    val prob2HDraw: Double,
    val prob2HAway: Double,
    // Half comparison ("Parte com Mais Golos")
    val probMoreGoals1H: Double,
    val probEqualGoalsHalves: Double,
    val probMoreGoals2H: Double,
    val tacticalHalfLabel: String,
    val topHtFtCombos: List<Pair<String, Double>>
)

data class LiveFootballTelemetry(
    val isLive: Boolean,
    val homeGoals: Int,
    val awayGoals: Int,
    val minute: Int,
    val periodLabel: String,
    val isFirstHalf: Boolean,
    val isHalfTime: Boolean,
    val probAnotherGoal1H: Double?,
    val probAnotherGoal2H: Double,
    val probAnotherGoalMatch: Double,
    val liveProb1: Double,
    val liveProbX: Double,
    val liveProb2: Double,
    val liveProb1X: Double,
    val liveProbX2: Double,
    val liveHeadline: String
)

data class LiveBasketballTelemetry(
    val isLive: Boolean,
    val homePts: Int,
    val awayPts: Int,
    val quarterLabel: String,
    val elapsedMinutes: Double,
    val totalGameMinutes: Double,
    val liveProjectedTotal: Double,
    val liveRemainingStdDev: Double,
    val liveSafeOver1SdLine: Double,
    val liveSafeOver15SdLine: Double,
    val paceDeltaVsPre: Double,
    val paceStatusLabel: String
)

data class LiveTennisTelemetry(
    val isLive: Boolean,
    val setsP1: Int,
    val setsP2: Int,
    val currentSetLabel: String,
    val liveProbP1Win: Double,
    val liveProbP2Win: Double,
    val liveHeadline: String
)

data class ProTipsterInsight(
    val grade: SharpGrade,
    val timing: EntryTiming,
    val recommendedUnits: Double, // 0.0 .. 3.0u (1u = 2% bankroll standard pro management)
    val primaryPickLabel: String,
    val primaryPickProb: Double,
    val primaryPickOdd: Double,
    val trapAlert: String?,
    val proReasoning: String
)

/**
 * World-class Sharp Tipster & Real-Time Live Telemetry Engine:
 * 1. Exact Football 1st-Half (1P) vs 2nd-Half (2P) bivariate Poisson split + HT/FT convolution.
 * 2. Live Remaining-Time Poisson for Football ("Vão marcar ainda nesta 1.ª parte?" & Live 1X2).
 * 3. Live Pace + Shrinking-Sigma (σ * sqrt(t_rem)) projection for Basketball.
 * 4. Live Set-Adjusted Markov win probability for Tennis.
 * 5. Pro Tipster Sharp Grading (S/A+/A/B/EVITAR), Timing Signal (Pré vs Live 15'-20'),
 *    Fractional Unit Sizing (0.5u–3.0u), and Trap/No-Bet Detection.
 */
object ProTipsterEngine {

    private const val BETCLIC_MARGIN = 1.055
    private const val HALF_MATRIX_MAX = 6

    fun computeFootballHalfTimeProfile(analysis: MatchQuantAnalysis): HalfTimeProfile {
        val totalHome = analysis.adjustedLambdaHome.coerceIn(0.20, 4.50)
        val totalAway = analysis.adjustedLambdaAway.coerceIn(0.20, 4.50)
        val totalXg = totalHome + totalAway

        // Empirical football split: ~43.5% of goals occur in 1H and ~56.5% in 2H.
        // Dominant favorites press early (higher 1H share ~46%); tight matches open up in 2H (~41% 1H).
        val dominance = abs(analysis.prob1 - analysis.prob2)
        val base1HShare = (0.425 + dominance * 0.055 + (totalXg - 2.55) * 0.015).coerceIn(0.39, 0.48)
        val home1HShare = if (analysis.prob1 >= analysis.prob2) {
            (base1HShare + 0.015).coerceIn(0.40, 0.50)
        } else {
            (base1HShare - 0.010).coerceIn(0.38, 0.48)
        }
        val away1HShare = if (analysis.prob2 > analysis.prob1) {
            (base1HShare + 0.012).coerceIn(0.40, 0.50)
        } else {
            (base1HShare - 0.012).coerceIn(0.38, 0.48)
        }

        val l1H = (totalHome * home1HShare).coerceIn(0.08, 2.30)
        val l1A = (totalAway * away1HShare).coerceIn(0.08, 2.20)
        val l2H = (totalHome - l1H).coerceIn(0.10, 2.50)
        val l2A = (totalAway - l1A).coerceIn(0.10, 2.40)

        val p1HHome = poissonVec(l1H, HALF_MATRIX_MAX)
        val p1HAway = poissonVec(l1A, HALF_MATRIX_MAX)
        val p2HHome = poissonVec(l2H, HALF_MATRIX_MAX)
        val p2HAway = poissonVec(l2A, HALF_MATRIX_MAX)

        var p1O05 = 0.0
        var p1O15 = 0.0
        var p1Btts = 0.0
        var p1Home = 0.0
        var p1Draw = 0.0
        var p1Away = 0.0
        var p1HomeScores = 0.0
        var p1AwayScores = 0.0
        val p1TotalDist = DoubleArray(HALF_MATRIX_MAX * 2 + 1)

        for (h in 0..HALF_MATRIX_MAX) {
            for (a in 0..HALF_MATRIX_MAX) {
                val p = p1HHome[h] * p1HAway[a]
                val tot = h + a
                p1TotalDist[tot] += p
                if (tot >= 1) p1O05 += p
                if (tot >= 2) p1O15 += p
                if (h >= 1 && a >= 1) p1Btts += p
                if (h >= 1) p1HomeScores += p
                if (a >= 1) p1AwayScores += p
                when {
                    h > a -> p1Home += p
                    h == a -> p1Draw += p
                    else -> p1Away += p
                }
            }
        }

        var p2O05 = 0.0
        var p2O15 = 0.0
        var p2Btts = 0.0
        var p2Home = 0.0
        var p2Draw = 0.0
        var p2Away = 0.0
        val p2TotalDist = DoubleArray(HALF_MATRIX_MAX * 2 + 1)

        for (h in 0..HALF_MATRIX_MAX) {
            for (a in 0..HALF_MATRIX_MAX) {
                val p = p2HHome[h] * p2HAway[a]
                val tot = h + a
                p2TotalDist[tot] += p
                if (tot >= 1) p2O05 += p
                if (tot >= 2) p2O15 += p
                if (h >= 1 && a >= 1) p2Btts += p
                when {
                    h > a -> p2Home += p
                    h == a -> p2Draw += p
                    else -> p2Away += p
                }
            }
        }

        var probMore1H = 0.0
        var probEqual = 0.0
        var probMore2H = 0.0
        for (g1 in p1TotalDist.indices) {
            for (g2 in p2TotalDist.indices) {
                val p = p1TotalDist[g1] * p2TotalDist[g2]
                when {
                    g1 > g2 -> probMore1H += p
                    g1 == g2 -> probEqual += p
                    else -> probMore2H += p
                }
            }
        }

        // Exact HT/FT (Intervalo / Final) convolution from 1H & 2H score distributions
        val htFt = HashMap<String, Double>()
        for (h1 in 0..4) {
            for (a1 in 0..4) {
                val p1 = p1HHome[h1] * p1HAway[a1]
                if (p1 < 1e-5) continue
                val htCode = when {
                    h1 > a1 -> "1"
                    h1 == a1 -> "X"
                    else -> "2"
                }
                for (h2 in 0..4) {
                    for (a2 in 0..4) {
                        val p2 = p2HHome[h2] * p2HAway[a2]
                        if (p2 < 1e-5) continue
                        val fh = h1 + h2
                        val fa = a1 + a2
                        val ftCode = when {
                            fh > fa -> "1"
                            fh == fa -> "X"
                            else -> "2"
                        }
                        val key = "$htCode/$ftCode"
                        htFt[key] = (htFt[key] ?: 0.0) + (p1 * p2)
                    }
                }
            }
        }
        val topHtFt = htFt.entries
            .sortedByDescending { it.value }
            .take(3)
            .map { it.key to it.value }

        val tacticalLabel = when {
            p1O05 >= 0.74 && base1HShare >= 0.45 -> "Arranque Forte (1.ª Parte Quente)"
            probMore2H >= 0.47 && p2O05 >= 0.78 -> "Explosão na 2.ª Parte"
            p1O05 < 0.62 -> "1.ª Parte Fechada • Golos após Intervalo"
            else -> "Ritmo Equilibrado nas 2 Partes"
        }

        return HalfTimeProfile(
            lambda1HHome = round2(l1H),
            lambda1HAway = round2(l1A),
            lambda2HHome = round2(l2H),
            lambda2HAway = round2(l2A),
            firstHalfShare = base1HShare,
            prob1HOver05 = p1O05.coerceIn(0.05, 0.96),
            fairOdd1HOver05 = fairBetclicOdd(p1O05),
            prob1HOver15 = p1O15.coerceIn(0.03, 0.90),
            fairOdd1HOver15 = fairBetclicOdd(p1O15),
            prob1HBtts = p1Btts.coerceIn(0.02, 0.85),
            fairOdd1HBtts = fairBetclicOdd(p1Btts),
            prob1HHome = p1Home.coerceIn(0.03, 0.90),
            prob1HDraw = p1Draw.coerceIn(0.08, 0.70),
            prob1HAway = p1Away.coerceIn(0.03, 0.90),
            prob1HHomeScores = p1HomeScores.coerceIn(0.05, 0.92),
            prob1HAwayScores = p1AwayScores.coerceIn(0.05, 0.92),
            prob2HOver05 = p2O05.coerceIn(0.05, 0.97),
            fairOdd2HOver05 = fairBetclicOdd(p2O05),
            prob2HOver15 = p2O15.coerceIn(0.03, 0.92),
            fairOdd2HOver15 = fairBetclicOdd(p2O15),
            prob2HBtts = p2Btts.coerceIn(0.02, 0.88),
            fairOdd2HBtts = fairBetclicOdd(p2Btts),
            prob2HHome = p2Home.coerceIn(0.03, 0.90),
            prob2HDraw = p2Draw.coerceIn(0.08, 0.68),
            prob2HAway = p2Away.coerceIn(0.03, 0.90),
            probMoreGoals1H = probMore1H.coerceIn(0.05, 0.80),
            probEqualGoalsHalves = probEqual.coerceIn(0.05, 0.65),
            probMoreGoals2H = probMore2H.coerceIn(0.08, 0.85),
            tacticalHalfLabel = tacticalLabel,
            topHtFtCombos = topHtFt
        )
    }

    fun computeLiveFootballTelemetry(
        analysis: MatchQuantAnalysis,
        halfProfile: HalfTimeProfile
    ): LiveFootballTelemetry {
        val raw = analysis.rawMatch
        if (!raw.isLive) {
            return LiveFootballTelemetry(
                isLive = false,
                homeGoals = 0,
                awayGoals = 0,
                minute = 0,
                periodLabel = "Pré-Jogo",
                isFirstHalf = false,
                isHalfTime = false,
                probAnotherGoal1H = halfProfile.prob1HOver05,
                probAnotherGoal2H = halfProfile.prob2HOver05,
                probAnotherGoalMatch = 1.0 - exp(-(analysis.adjustedLambdaHome + analysis.adjustedLambdaAway)),
                liveProb1 = analysis.prob1,
                liveProbX = analysis.probX,
                liveProb2 = analysis.prob2,
                liveProb1X = (analysis.prob1 + analysis.probX).coerceIn(0.05, 0.98),
                liveProbX2 = (analysis.probX + analysis.prob2).coerceIn(0.05, 0.98),
                liveHeadline = "Pré-Jogo • 1.ª Parte Mais 0.5: ${pct(halfProfile.prob1HOver05)} • 2.ª Parte Mais 0.5: ${pct(halfProfile.prob2HOver05)}"
            )
        }

        val (hNow, aNow) = parseTwoIntScore(raw.liveScoreText)
        val parsedClock = parseFootballLiveClock(raw.liveScoreText)
        val minute = parsedClock.first
        val isHt = parsedClock.second
        val is1H = !isHt && minute < 45

        val periodLabel = when {
            isHt -> "Intervalo (HT)"
            is1H -> "1.ª Parte (${minute}')"
            else -> "2.ª Parte (${minute}')"
        }

        // Remaining time fractions in 1H and 2H (includes slight late-game open-play boost)
        val rem1HFrac = if (is1H) ((46 - minute).coerceIn(1, 45) / 45.0) else 0.0
        val rem2HFrac = when {
            is1H || isHt -> 1.0
            else -> ((93 - minute).coerceIn(1, 48) / 48.0)
        }

        // Game-state tempo adjustment: if trailing by 1 goal, attacking urgency increases remaining tempo slightly
        val scoreDiff = abs(hNow - aNow)
        val urgencyFactor = when {
            scoreDiff == 1 && minute >= 55 -> 1.12
            scoreDiff == 0 && minute >= 65 -> 1.06
            scoreDiff >= 3 && minute >= 70 -> 0.85
            else -> 1.0
        }

        val rem1HHome = halfProfile.lambda1HHome * rem1HFrac * urgencyFactor
        val rem1HAway = halfProfile.lambda1HAway * rem1HFrac * urgencyFactor
        val rem2HHome = halfProfile.lambda2HHome * rem2HFrac * urgencyFactor
        val rem2HAway = halfProfile.lambda2HAway * rem2HFrac * urgencyFactor

        val remTotalHome = rem1HHome + rem2HHome
        val remTotalAway = rem1HAway + rem2HAway

        val probNextGoal1H = if (is1H) (1.0 - exp(-(rem1HHome + rem1HAway))).coerceIn(0.03, 0.95) else null
        val probNextGoal2H = (1.0 - exp(-(rem2HHome + rem2HAway))).coerceIn(0.04, 0.97)
        val probNextGoalMatch = (1.0 - exp(-(remTotalHome + remTotalAway))).coerceIn(0.05, 0.98)

        // Exact Live 1X2 distribution starting from actual live score (hNow, aNow)
        val remVecH = poissonVec(remTotalHome, HALF_MATRIX_MAX)
        val remVecA = poissonVec(remTotalAway, HALF_MATRIX_MAX)
        var lp1 = 0.0
        var lpX = 0.0
        var lp2 = 0.0
        for (dh in 0..HALF_MATRIX_MAX) {
            for (da in 0..HALF_MATRIX_MAX) {
                val p = remVecH[dh] * remVecA[da]
                val fh = hNow + dh
                val fa = aNow + da
                when {
                    fh > fa -> lp1 += p
                    fh == fa -> lpX += p
                    else -> lp2 += p
                }
            }
        }
        val norm = (lp1 + lpX + lp2).coerceAtLeast(1e-9)
        val f1 = (lp1 / norm).coerceIn(0.01, 0.98)
        val fX = (lpX / norm).coerceIn(0.01, 0.95)
        val f2 = (lp2 / norm).coerceIn(0.01, 0.98)

        val headline = when {
            is1H && probNextGoal1H != null ->
                "LIVE $hNow-$aNow ($minute') • +1 Golo ainda na 1.ª Parte: ${pct(probNextGoal1H)} • Na 2.ª Parte: ${pct(probNextGoal2H)}"
            isHt ->
                "INTERVALO $hNow-$aNow • Prob. de +1 Golo na 2.ª Parte: ${pct(probNextGoal2H)}"
            else ->
                "LIVE $hNow-$aNow ($minute') • +1 Golo até ao fim: ${pct(probNextGoalMatch)} • 1X: ${pct(f1 + fX)} / X2: ${pct(fX + f2)}"
        }

        return LiveFootballTelemetry(
            isLive = true,
            homeGoals = hNow,
            awayGoals = aNow,
            minute = minute,
            periodLabel = periodLabel,
            isFirstHalf = is1H,
            isHalfTime = isHt,
            probAnotherGoal1H = probNextGoal1H,
            probAnotherGoal2H = probNextGoal2H,
            probAnotherGoalMatch = probNextGoalMatch,
            liveProb1 = f1,
            liveProbX = fX,
            liveProb2 = f2,
            liveProb1X = (f1 + fX).coerceIn(0.02, 0.99),
            liveProbX2 = (fX + f2).coerceIn(0.02, 0.99),
            liveHeadline = headline
        )
    }

    fun evaluateFootballTipster(
        analysis: MatchQuantAnalysis,
        halfProfile: HalfTimeProfile,
        live: LiveFootballTelemetry
    ): ProTipsterInsight {
        val raw = analysis.rawMatch
        val safest = analysis.markets
            .filter { it.market != MarketType.DRAW }
            .maxByOrNull { it.trueProbability * 0.85 + (it.sentimentScore / 100.0) * 0.15 + it.edge * 0.45 }
            ?: analysis.markets.first()

        // If LIVE, check if a live 1H/2H goal or live double-chance is even stronger
        val primaryLabel: String
        val primaryProb: Double
        val primaryOdd: Double
        if (live.isLive) {
            val bestLiveDc = if (live.liveProb1X >= live.liveProbX2) {
                Triple("Live 1X (${raw.equipaCasa.take(12)})", live.liveProb1X, fairBetclicOdd(live.liveProb1X))
            } else {
                Triple("Live X2 (${raw.equipaFora.take(12)})", live.liveProbX2, fairBetclicOdd(live.liveProbX2))
            }
            if (live.isFirstHalf && (live.probAnotherGoal1H ?: 0.0) >= 0.62) {
                primaryLabel = "Live +1 Golo na 1.ª Parte"
                primaryProb = live.probAnotherGoal1H!!
                primaryOdd = fairBetclicOdd(primaryProb)
            } else if (live.isHalfTime && live.probAnotherGoal2H >= 0.76) {
                primaryLabel = "Live +1 Golo na 2.ª Parte"
                primaryProb = live.probAnotherGoal2H
                primaryOdd = fairBetclicOdd(primaryProb)
            } else {
                primaryLabel = bestLiveDc.first
                primaryProb = bestLiveDc.second
                primaryOdd = bestLiveDc.third
            }
        } else {
            primaryLabel = safest.market.displayName
            primaryProb = safest.trueProbability
            primaryOdd = safest.odd
        }

        // Pro Tipster Trap Detection
        val isDrawZone = abs(analysis.prob1 - analysis.prob2) < 0.08 && analysis.probX >= 0.29
        val isDivergent = analysis.sentiment.level == SentimentLevel.CAUTION
        val isLowJuicePre = !live.isLive && primaryOdd < 1.18 && primaryProb < 0.86

        val trapAlert = when {
            isDivergent ->
                "Alerta Armadilha: Divergência forte entre modelo estatístico e dinheiro do mercado — reduzir stake ou aguardar leitura em direto."
            isDrawZone && !live.isLive ->
                "Zona de Empate: Equipas muito equilibradas (X=${pct(analysis.probX)}). Evitar 1X2 seco; preferir Golos 1P/2P ou Dupla Hipótese."
            live.isLive && live.minute >= 75 && abs(live.homeGoals - live.awayGoals) >= 2 ->
                "Jogo Resolvido em Direto: Ritmo tende a baixar nos minutos finais — evitar entradas de Mais Golos."
            else -> null
        }

        // Sharp Grade
        val scoreComposite = primaryProb * 70.0 + (analysis.sentiment.score * 0.30) + (safest.edge.coerceIn(-0.08, 0.12) * 80.0)
        val grade = when {
            trapAlert != null && isDivergent -> SharpGrade.AVOID
            scoreComposite >= 82.0 && primaryProb >= 0.78 && analysis.sentiment.score >= 70 -> SharpGrade.S_ELITE
            scoreComposite >= 74.0 && primaryProb >= 0.72 -> SharpGrade.A_SHARP
            scoreComposite >= 65.0 && primaryProb >= 0.64 -> SharpGrade.B_SOLID
            scoreComposite >= 56.0 -> SharpGrade.C_WAIT
            else -> SharpGrade.AVOID
        }

        // Pro Timing Signal (Pré vs Esperar Live 15'-20' vs Live Quente)
        val timing = when {
            grade == SharpGrade.AVOID -> EntryTiming.PASS_TRAP
            live.isLive && primaryProb >= 0.66 -> EntryTiming.LIVE_HOT
            isLowJuicePre || (!live.isLive && halfProfile.prob1HOver05 in 0.64..0.73 && primaryOdd < 1.32) ->
                EntryTiming.WAIT_LIVE_15
            else -> EntryTiming.ENTER_PRE
        }

        // Fractional Unit Sizing (0.0u .. 3.0u)
        val units = when (grade) {
            SharpGrade.S_ELITE -> 2.5
            SharpGrade.A_SHARP -> 2.0
            SharpGrade.B_SOLID -> 1.5
            SharpGrade.C_WAIT -> 0.5
            SharpGrade.AVOID -> 0.0
        }

        val reasoning = when (timing) {
            EntryTiming.LIVE_HOT ->
                "${live.liveHeadline}. Probabilidade em tempo real elevada para $primaryLabel (${pct(primaryProb)})."
            EntryTiming.WAIT_LIVE_15 ->
                "Skill Tipster: Odd pré curta (@${fmt2(primaryOdd)}). Esperar 15–20 min em direto (0-0) para apanhar valorização em $primaryLabel ou 1P Mais 0.5 (${pct(halfProfile.prob1HOver05)})."
            EntryTiming.PASS_TRAP ->
                "Disciplina de Banca: Sem vantagem clara ou divergência de mercado. Os melhores tipsters protegem a banca passando este jogo."
            else ->
                "${halfProfile.tacticalHalfLabel}. 1P +0.5: ${pct(halfProfile.prob1HOver05)} | 2P +0.5: ${pct(halfProfile.prob2HOver05)}. Melhor entrada: $primaryLabel (${pct(primaryProb)})."
        }

        return ProTipsterInsight(
            grade = grade,
            timing = timing,
            recommendedUnits = units,
            primaryPickLabel = primaryLabel,
            primaryPickProb = primaryProb,
            primaryPickOdd = primaryOdd,
            trapAlert = trapAlert,
            proReasoning = reasoning
        )
    }

    fun computeLiveBasketballTelemetry(analysis: BasketballMatchAnalysis): LiveBasketballTelemetry {
        val raw = analysis.rawMatch
        val totalGameMins = if (raw.isNbaFormat) 48.0 else 40.0
        if (!raw.isLive) {
            val safe1 = analysis.markets.firstOrNull { it.market == BasketballMarketType.OVER_SAFE_1SD }
            val safe15 = analysis.markets.firstOrNull { it.market == BasketballMarketType.OVER_ULTRA_SAFE_SD }
            return LiveBasketballTelemetry(
                isLive = false,
                homePts = 0,
                awayPts = 0,
                quarterLabel = "Pré-Jogo",
                elapsedMinutes = 0.0,
                totalGameMinutes = totalGameMins,
                liveProjectedTotal = analysis.projectedCombinedTotal,
                liveRemainingStdDev = analysis.totalStdDev,
                liveSafeOver1SdLine = safe1?.numericLine ?: BasketballQuantEngine.roundHalf(analysis.projectedCombinedTotal - analysis.totalStdDev),
                liveSafeOver15SdLine = safe15?.numericLine ?: BasketballQuantEngine.roundHalf(analysis.projectedCombinedTotal - 1.5 * analysis.totalStdDev),
                paceDeltaVsPre = 0.0,
                paceStatusLabel = "Pré-Jogo • Projeção ${fmt1(analysis.projectedCombinedTotal)} pts (σ=${fmt1(analysis.totalStdDev)})"
            )
        }

        val (hPts, aPts) = parseTwoIntScore(raw.liveScoreText)
        val currentTotal = (hPts + aPts).toDouble()
        val (elapsed, qLabel) = parseBasketballClock(raw.liveScoreText, raw.isNbaFormat)
        val safeElapsed = elapsed.coerceIn(1.0, totalGameMins - 0.5)
        val remaining = (totalGameMins - safeElapsed).coerceAtLeast(0.5)
        val remFrac = (remaining / totalGameMins).coerceIn(0.02, 0.98)

        val prePpm = analysis.projectedCombinedTotal / totalGameMins
        val livePpm = currentTotal / safeElapsed
        // Blend live observed pace (weight rises smoothly as more minutes are played) with pre-game expectation
        val liveWeight = (safeElapsed / totalGameMins).coerceIn(0.20, 0.68)
        val blendedRemPpm = livePpm * liveWeight + prePpm * (1.0 - liveWeight)
        val liveProjTotal = round1(currentTotal + remaining * blendedRemPpm)

        // Shrinking live variance: remaining standard deviation scales by sqrt(remainingFraction)
        val remSigma = round1((analysis.totalStdDev * sqrt(remFrac)).coerceAtLeast(3.2))
        val liveSafe1Sd = BasketballQuantEngine.roundHalf(max(currentTotal + 1.5, liveProjTotal - remSigma))
        val liveSafe15Sd = BasketballQuantEngine.roundHalf(max(currentTotal + 0.5, liveProjTotal - 1.45 * remSigma))

        val expectedSoFar = prePpm * safeElapsed
        val paceDelta = round1(currentTotal - expectedSoFar)
        val blowoutGap = abs(hPts - aPts)

        val paceStatus = when {
            blowoutGap >= 22 && safeElapsed >= totalGameMins * 0.65 ->
                "Alerta Blowout (+$blowoutGap pts): Suplentes podem abrandar ritmo no final"
            paceDelta >= 5.5 ->
                "Ritmo Acelerado (+${fmt1(paceDelta)} pts acima do esperado) • Over muito forte"
            paceDelta <= -5.5 ->
                "Ritmo Lento (${fmt1(paceDelta)} pts) • Janela Live para linha Mais Pontos mais baixa"
            else ->
                "Ritmo em linha com projeção • σ restante reduzido para ${fmt1(remSigma)} pts"
        }

        return LiveBasketballTelemetry(
            isLive = true,
            homePts = hPts,
            awayPts = aPts,
            quarterLabel = qLabel,
            elapsedMinutes = safeElapsed,
            totalGameMinutes = totalGameMins,
            liveProjectedTotal = liveProjTotal,
            liveRemainingStdDev = remSigma,
            liveSafeOver1SdLine = liveSafe1Sd,
            liveSafeOver15SdLine = liveSafe15Sd,
            paceDeltaVsPre = paceDelta,
            paceStatusLabel = paceStatus
        )
    }

    fun evaluateBasketballTipster(
        analysis: BasketballMatchAnalysis,
        live: LiveBasketballTelemetry
    ): ProTipsterInsight {
        val safe1 = analysis.markets.firstOrNull { it.market == BasketballMarketType.OVER_SAFE_1SD }
        val ultra = analysis.markets.firstOrNull { it.market == BasketballMarketType.OVER_ULTRA_SAFE_SD }
        val primaryMkt = safe1 ?: ultra ?: analysis.markets.first()

        val label = if (live.isLive) {
            "Live Mais ${fmt1(live.liveSafeOver1SdLine)} pts (−1σ Live)"
        } else {
            "Mais ${fmt1(primaryMkt.numericLine)} pts (−1.0σ)"
        }
        val prob = primaryMkt.trueProbability
        val odd = primaryMkt.odd

        val blowoutRisk = live.isLive && abs(live.homePts - live.awayPts) >= 22 && live.elapsedMinutes >= live.totalGameMinutes * 0.65
        val trapAlert = when {
            blowoutRisk ->
                "Armadilha Blowout: Diferença >22 pts pode tirar titulares de campo no 4.º período e travar pontos."
            analysis.sentiment.level == SentimentLevel.CAUTION ->
                "Cautela de Ritmo: Projeção abaixo da linha da casa — usar apenas linha Ultra-Seguro (−1.5σ) ou esperar quebra no 1.º Quarto."
            else -> null
        }

        val grade = when {
            blowoutRisk -> SharpGrade.C_WAIT
            prob >= 0.82 && analysis.sentiment.score >= 70 -> SharpGrade.S_ELITE
            prob >= 0.78 -> SharpGrade.A_SHARP
            prob >= 0.70 -> SharpGrade.B_SOLID
            else -> SharpGrade.C_WAIT
        }

        val timing = when {
            live.isLive && live.paceDeltaVsPre <= -5.0 && !blowoutRisk -> EntryTiming.LIVE_HOT
            live.isLive && !blowoutRisk -> EntryTiming.LIVE_HOT
            !live.isLive && analysis.sentiment.score < 62 -> EntryTiming.WAIT_Q1_DIP
            else -> EntryTiming.ENTER_PRE
        }

        val units = when (grade) {
            SharpGrade.S_ELITE -> 2.5
            SharpGrade.A_SHARP -> 2.0
            SharpGrade.B_SOLID -> 1.5
            SharpGrade.C_WAIT -> 0.5
            SharpGrade.AVOID -> 0.0
        }

        val reasoning = if (live.isLive) {
            "${live.paceStatusLabel}. Projeção live ajustada: ${fmt1(live.liveProjectedTotal)} pts (linha segura −1σ em ${fmt1(live.liveSafeOver1SdLine)})."
        } else {
            "Linha ${fmt1(primaryMkt.numericLine)} fica 1 desvio padrão (${fmt1(analysis.totalStdDev)} pts) abaixo da projeção (${fmt1(analysis.projectedCombinedTotal)}). Skill Tipster: em jogos com Q1 lento, apanhar linha ainda 4–6 pts mais baixa em direto."
        }

        return ProTipsterInsight(
            grade = grade,
            timing = timing,
            recommendedUnits = units,
            primaryPickLabel = label,
            primaryPickProb = prob,
            primaryPickOdd = odd,
            trapAlert = trapAlert,
            proReasoning = reasoning
        )
    }

    fun computeLiveTennisTelemetry(analysis: TennisMatchAnalysis): LiveTennisTelemetry {
        val raw = analysis.rawMatch
        if (!raw.isLive) {
            return LiveTennisTelemetry(
                isLive = false,
                setsP1 = 0,
                setsP2 = 0,
                currentSetLabel = "Pré-Jogo",
                liveProbP1Win = analysis.probP1Win,
                liveProbP2Win = analysis.probP2Win,
                liveHeadline = "Pré-Jogo • ${TennisQuantEngine.shortSurname(raw.jogador1)} ${pct(analysis.probP1Win)} vs ${TennisQuantEngine.shortSurname(raw.jogador2)} ${pct(analysis.probP2Win)}"
            )
        }

        val (setsP1, setsP2, curSetStr) = parseLiveTennisSets(raw.liveScoreText)
        val setsToWin = (raw.bestOfSets / 2) + 1
        val need1 = (setsToWin - setsP1).coerceAtLeast(0)
        val need2 = (setsToWin - setsP2).coerceAtLeast(0)

        // Exact Markov remaining sets probability
        val pSet = analysis.probP1Set.coerceIn(0.08, 0.92)
        val liveP1 = remainingSetsWinProb(need1, need2, pSet).coerceIn(0.02, 0.98)
        val liveP2 = 1.0 - liveP1

        val favName = if (liveP1 >= liveP2) TennisQuantEngine.shortSurname(raw.jogador1) else TennisQuantEngine.shortSurname(raw.jogador2)
        val favProb = max(liveP1, liveP2)
        val headline = "LIVE Sets $setsP1-$setsP2 ($curSetStr) • $favName com ${pct(favProb)} para fechar o encontro"

        return LiveTennisTelemetry(
            isLive = true,
            setsP1 = setsP1,
            setsP2 = setsP2,
            currentSetLabel = curSetStr,
            liveProbP1Win = liveP1,
            liveProbP2Win = liveP2,
            liveHeadline = headline
        )
    }

    fun evaluateTennisTipster(
        analysis: TennisMatchAnalysis,
        live: LiveTennisTelemetry
    ): ProTipsterInsight {
        val raw = analysis.rawMatch
        val mlMkt = if (live.liveProbP1Win >= live.liveProbP2Win) {
            analysis.markets.firstOrNull { it.market == TennisMarketType.P1_ML }
        } else {
            analysis.markets.firstOrNull { it.market == TennisMarketType.P2_ML }
        }
        val winSetMkt = if (analysis.probP1Win >= 0.5) {
            analysis.markets.firstOrNull { it.market == TennisMarketType.P1_WIN_A_SET }
        } else {
            analysis.markets.firstOrNull { it.market == TennisMarketType.P2_WIN_A_SET }
        }

        val liveFavProb = max(live.liveProbP1Win, live.liveProbP2Win)
        val label: String
        val prob: Double
        val odd: Double
        if (live.isLive) {
            val favShort = if (live.liveProbP1Win >= live.liveProbP2Win) {
                TennisQuantEngine.shortSurname(raw.jogador1)
            } else {
                TennisQuantEngine.shortSurname(raw.jogador2)
            }
            label = "Live Vencedor: $favShort"
            prob = liveFavProb
            odd = fairBetclicOdd(liveFavProb)
        } else if (mlMkt != null && mlMkt.trueProbability >= 0.68) {
            label = mlMkt.lineLabel
            prob = mlMkt.trueProbability
            odd = mlMkt.odd
        } else if (winSetMkt != null) {
            label = winSetMkt.lineLabel
            prob = winSetMkt.trueProbability
            odd = winSetMkt.odd
        } else {
            label = mlMkt?.lineLabel ?: "Vencedor"
            prob = mlMkt?.trueProbability ?: 0.55
            odd = mlMkt?.odd ?: 1.80
        }

        val isCoinFlip = abs(analysis.probP1Win - analysis.probP2Win) < 0.12 && !live.isLive
        val trapAlert = when {
            analysis.sentiment.level == SentimentLevel.CAUTION ->
                "Divergência Ranking vs Mercado: Possível lesão ou má adaptação ao piso — observar primeiros 2 jogos de serviço em direto."
            isCoinFlip ->
                "Encontro 50/50: Evitar vencedor seco pré-jogo; esperar break em direto ou usar Ganha ≥1 Set."
            else -> null
        }

        val grade = when {
            analysis.sentiment.level == SentimentLevel.CAUTION -> SharpGrade.C_WAIT
            prob >= 0.78 && analysis.sentiment.score >= 70 -> SharpGrade.S_ELITE
            prob >= 0.72 -> SharpGrade.A_SHARP
            prob >= 0.64 -> SharpGrade.B_SOLID
            else -> SharpGrade.C_WAIT
        }

        val timing = when {
            live.isLive && prob >= 0.70 -> EntryTiming.LIVE_HOT
            isCoinFlip -> EntryTiming.WAIT_Q1_DIP
            else -> EntryTiming.ENTER_PRE
        }

        val units = when (grade) {
            SharpGrade.S_ELITE -> 2.5
            SharpGrade.A_SHARP -> 2.0
            SharpGrade.B_SOLID -> 1.5
            SharpGrade.C_WAIT -> 0.5
            SharpGrade.AVOID -> 0.0
        }

        val reasoning = if (live.isLive) {
            "${live.liveHeadline}. Modelo Markov ajustado ao resultado atual em piso ${raw.superficie.label}."
        } else {
            "Vantagem de serviço em ${raw.superficie.label} (${(raw.serveHoldProb1 * 100).toInt()}% vs ${(raw.serveHoldProb2 * 100).toInt()}%). Skill Tipster: confirmar que o favorito segura os 2 primeiros jogos de serviço em direto."
        }

        return ProTipsterInsight(
            grade = grade,
            timing = timing,
            recommendedUnits = units,
            primaryPickLabel = label,
            primaryPickProb = prob,
            primaryPickOdd = odd,
            trapAlert = trapAlert,
            proReasoning = reasoning
        )
    }

    /**
     * Computes exact Euro stake from Pro Tipster unit sizing (1u = 2% of bankroll in Real mode,
     * or proportional unit slice of Freebet).
     */
    fun computeStakeForUnits(units: Double, bankroll: Double, stakeMode: StakeMode): Double {
        if (units <= 0.0) return 0.0
        val unitSize = if (stakeMode == StakeMode.FREEBET) {
            (bankroll * 0.20).coerceAtLeast(0.50)
        } else {
            (bankroll * 0.02).coerceAtLeast(0.50)
        }
        return round2((unitSize * units).coerceAtMost(bankroll * 0.25))
    }

    /**
     * Evaluates ANY real-world Basketball Total Points line currently offered by Betclic
     * (both Over AND Under) using live pace + shrinking σ when live, or pre-game μ & σ.
     * Exposes 50/50 bookmaker trap lines and highlights when UNDER is the real edge.
     */
    fun evaluateBasketballCustomLine(
        analysis: BasketballMatchAnalysis,
        live: LiveBasketballTelemetry,
        targetLine: Double,
        betclicOddOver: Double? = null,
        betclicOddUnder: Double? = null
    ): BookieLineEvaluation {
        val currentPts = if (live.isLive) (live.homePts + live.awayPts).toDouble() else 0.0
        val mean = if (live.isLive) live.liveProjectedTotal else analysis.projectedCombinedTotal
        val sigma = (if (live.isLive) live.liveRemainingStdDev else analysis.totalStdDev).coerceAtLeast(3.0)

        val probOver = when {
            live.isLive && currentPts > targetLine -> 0.99
            else -> (1.0 - normalCdf((targetLine - mean) / sigma)).coerceIn(0.02, 0.98)
        }
        val probUnder = (1.0 - probOver).coerceIn(0.02, 0.98)
        return buildBookieVerdict(
            line = targetLine,
            unitSuffix = "pts",
            probOver = probOver,
            probUnder = probUnder,
            betclicOddOver = betclicOddOver,
            betclicOddUnder = betclicOddUnder,
            contextHint = if (live.isLive) {
                "Projeção Live ${fmt1(mean)} pts (σ restante ${fmt1(sigma)})"
            } else {
                "Projeção Pré ${fmt1(mean)} pts (σ=${fmt1(sigma)})"
            }
        )
    }

    /**
     * Realistic Betclic ladder around the current live/pre projected total (-6 to +6 pts in 2-pt steps)
     * so the user immediately sees which actually-available Betclic Over OR Under line has high probability.
     */
    fun buildBasketballBookieLadder(
        analysis: BasketballMatchAnalysis,
        live: LiveBasketballTelemetry
    ): List<BookieLineEvaluation> {
        val center = BasketballQuantEngine.roundHalf(
            if (live.isLive) live.liveProjectedTotal else analysis.projectedCombinedTotal
        )
        val offsets = listOf(-6.0, -4.0, -2.0, 0.0, 2.0, 4.0, 6.0)
        return offsets
            .map { BasketballQuantEngine.roundHalf((center + it).coerceAtLeast(10.5)) }
            .distinct()
            .map { line -> evaluateBasketballCustomLine(analysis, live, line) }
    }

    /**
     * Evaluates ANY real-world Football Goals line currently open on Betclic
     * (Full Match, 1st Half, or 2nd Half), accounting for live score and remaining time.
     */
    fun evaluateFootballGoalLine(
        analysis: MatchQuantAnalysis,
        halfProfile: HalfTimeProfile,
        live: LiveFootballTelemetry,
        targetLine: Double,
        scope: FootballLineScope,
        betclicOddOver: Double? = null,
        betclicOddUnder: Double? = null
    ): BookieLineEvaluation {
        val currentGoalsForScope: Int
        val remainingLambda: Double

        if (!live.isLive) {
            currentGoalsForScope = 0
            remainingLambda = when (scope) {
                FootballLineScope.FULL_MATCH -> analysis.adjustedLambdaHome + analysis.adjustedLambdaAway
                FootballLineScope.FIRST_HALF -> halfProfile.lambda1HHome + halfProfile.lambda1HAway
                FootballLineScope.SECOND_HALF -> halfProfile.lambda2HHome + halfProfile.lambda2HAway
            }
        } else {
            val totalNow = live.homeGoals + live.awayGoals
            val rem1HFrac = if (live.isFirstHalf) ((46 - live.minute).coerceIn(1, 45) / 45.0) else 0.0
            val rem2HFrac = when {
                live.isFirstHalf || live.isHalfTime -> 1.0
                else -> ((93 - live.minute).coerceIn(1, 48) / 48.0)
            }
            val l1 = halfProfile.lambda1HHome + halfProfile.lambda1HAway
            val l2 = halfProfile.lambda2HHome + halfProfile.lambda2HAway

            when (scope) {
                FootballLineScope.FULL_MATCH -> {
                    currentGoalsForScope = totalNow
                    remainingLambda = l1 * rem1HFrac + l2 * rem2HFrac
                }
                FootballLineScope.FIRST_HALF -> {
                    currentGoalsForScope = if (live.isFirstHalf || live.isHalfTime) totalNow else totalNow
                    remainingLambda = l1 * rem1HFrac
                }
                FootballLineScope.SECOND_HALF -> {
                    currentGoalsForScope = if (live.isFirstHalf || live.isHalfTime) 0 else 0
                    remainingLambda = l2 * rem2HFrac
                }
            }
        }

        val goalsNeededForOver = kotlin.math.floor(targetLine).toInt() + 1 - currentGoalsForScope
        val probOver = when {
            goalsNeededForOver <= 0 -> 0.99
            remainingLambda <= 0.01 -> 0.02
            else -> {
                val vec = poissonVec(remainingLambda, 10)
                var p = 0.0
                for (k in goalsNeededForOver..10) p += vec[k]
                p.coerceIn(0.02, 0.98)
            }
        }
        val probUnder = (1.0 - probOver).coerceIn(0.02, 0.98)
        val scopeLabel = if (live.isLive) "${scope.label} (${live.periodLabel})" else scope.label
        return buildBookieVerdict(
            line = targetLine,
            unitSuffix = "golos",
            probOver = probOver,
            probUnder = probUnder,
            betclicOddOver = betclicOddOver,
            betclicOddUnder = betclicOddUnder,
            contextHint = "$scopeLabel • xG restante: ${fmt2(remainingLambda)}"
        )
    }

    /**
     * Evaluates ANY real-world Tennis Total Games line currently offered by Betclic.
     */
    fun evaluateTennisGamesLine(
        analysis: TennisMatchAnalysis,
        targetGamesLine: Double,
        betclicOddOver: Double? = null,
        betclicOddUnder: Double? = null
    ): BookieLineEvaluation {
        val mean = analysis.expectedTotalGames
        val sigma = if (analysis.rawMatch.bestOfSets >= 5) 5.8 else 3.9
        val probOver = (1.0 - normalCdf((targetGamesLine - mean) / sigma)).coerceIn(0.02, 0.98)
        val probUnder = (1.0 - probOver).coerceIn(0.02, 0.98)
        return buildBookieVerdict(
            line = targetGamesLine,
            unitSuffix = "jogos",
            probOver = probOver,
            probUnder = probUnder,
            betclicOddOver = betclicOddOver,
            betclicOddUnder = betclicOddUnder,
            contextHint = "Total esperado: ${fmt1(mean)} jogos (${analysis.rawMatch.superficie.label})"
        )
    }

    private fun buildBookieVerdict(
        line: Double,
        unitSuffix: String,
        probOver: Double,
        probUnder: Double,
        betclicOddOver: Double?,
        betclicOddUnder: Double?,
        contextHint: String
    ): BookieLineEvaluation {
        val fairOver = fairBetclicOdd(probOver)
        val fairUnder = fairBetclicOdd(probUnder)
        val isOverBetter = probOver >= probUnder
        val bestProb = if (isOverBetter) probOver else probUnder
        val bestFairOdd = if (isOverBetter) fairOver else fairUnder
        val bestLabel = if (isOverBetter) "Mais ${fmt1(line)} $unitSuffix" else "Menos ${fmt1(line)} $unitSuffix"

        val providedOdd = if (isOverBetter) betclicOddOver else betclicOddUnder
        val edgeAtOdd = if (providedOdd != null && providedOdd > 1.01) {
            (bestProb - (1.0 / providedOdd))
        } else {
            null
        }

        // Anti-Trap Rule:
        // If bookie placed the line right in the 43%-57% coin-flip zone without clear positive edge, flag as TRAP!
        val isCoinFlipTrap = bestProb < 0.59 && (edgeAtOdd == null || edgeAtOdd < 0.035)
        val isBadOddTrap = edgeAtOdd != null && edgeAtOdd < -0.05 && bestProb < 0.72

        val verdict = when {
            isCoinFlipTrap || isBadOddTrap -> BookieLineVerdict.BOOKIE_TRAP
            isOverBetter -> BookieLineVerdict.BET_OVER
            else -> BookieLineVerdict.BET_UNDER
        }

        val verdictTitle = when (verdict) {
            BookieLineVerdict.BOOKIE_TRAP ->
                if (isBadOddTrap) "ARMADILHA DE ODD — CASA COMEU O VALOR" else "ARMADILHA 50/50 DA CASA — NÃO APOSTAR"
            BookieLineVerdict.BET_OVER -> "ENTRADA VÁLIDA: MAIS ${fmt1(line)} (${pct(probOver)})"
            BookieLineVerdict.BET_UNDER -> "ENTRADA VÁLIDA: MENOS ${fmt1(line)} (${pct(probUnder)})"
        }

        val verdictDetail = when (verdict) {
            BookieLineVerdict.BOOKIE_TRAP ->
                "$contextHint. A Betclic centrou esta linha na moeda ao ar (${pct(probOver)} vs ${pct(probUnder)}). Passa ou espera 2–3 min em direto para a linha mexer."
            BookieLineVerdict.BET_OVER ->
                "$contextHint. Mais ${fmt1(line)} tem ${pct(probOver)} de probabilidade real (aceitar odd Betclic ≥ @${fmt2(fairOver)})."
            BookieLineVerdict.BET_UNDER ->
                "$contextHint. Dica Pro: quando a casa bloqueia linhas baixas de Mais, o MENOS ${fmt1(line)} dá-te ${pct(probUnder)} (aceitar odd ≥ @${fmt2(fairUnder)})."
        }

        return BookieLineEvaluation(
            line = line,
            probOver = probOver,
            probUnder = probUnder,
            fairOddOver = fairOver,
            fairOddUnder = fairUnder,
            verdict = verdict,
            verdictTitle = verdictTitle,
            verdictDetail = verdictDetail,
            bestSideLabel = bestLabel,
            bestSideProb = bestProb,
            bestSideFairOdd = bestFairOdd,
            edgeAtProvidedOdd = edgeAtOdd
        )
    }

    private fun normalCdf(z: Double): Double {
        val sign = if (z < 0.0) -1.0 else 1.0
        val x = abs(z) / sqrt(2.0)
        val t = 1.0 / (1.0 + 0.3275911 * x)
        val erf = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-x * x)
        return 0.5 * (1.0 + sign * erf)
    }

    fun watchKey(sport: SportMode, matchId: String): String = "${sport.name}:$matchId"

    /**
     * Multi-Sport Live & Pre-Live Radar Scanner (Football + Basketball + Tennis).
     * Evaluates EVERY match in real time and surfaces actionable Betclic opportunities:
     * - LIVE Football: 1st-half next goal window (12'-38'), HT/2nd-half goal window, live high-prob 1X/X2.
     * - LIVE Basketball: Slow-pace Under/Over window, fast-pace Over surge, shrinking-σ live edges.
     * - LIVE Tennis: Set-adjusted Markov closure (≥74%) or favorite 1st-set dip comeback window.
     * - PRE-LIVE (All 3 Sports): S / A+ high-conviction pre-match entries + "Arranca Já" (<25 min) for watched matches.
     */
    fun scanAllRadarSignals(
        footballMatches: List<MatchQuantAnalysis>,
        basketballMatches: List<BasketballMatchAnalysis>,
        tennisMatches: List<TennisMatchAnalysis>,
        watchedKeys: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<RadarSignal> {
        val signals = mutableListOf<RadarSignal>()

        // 1. FOOTBALL RADAR (LIVE & PRE-LIVE)
        for (m in footballMatches) {
            val raw = m.rawMatch
            val wKey = watchKey(SportMode.FOOTBALL, raw.id)
            val isWatched = wKey in watchedKeys
            val half = computeFootballHalfTimeProfile(m)
            val live = computeLiveFootballTelemetry(m, half)
            val insight = evaluateFootballTipster(m, half, live)
            val title = "${raw.equipaCasa} vs ${raw.equipaFora}"

            if (live.isLive) {
                val totalGoals = live.homeGoals + live.awayGoals
                val p1H = live.probAnotherGoal1H ?: 0.0
                when {
                    live.isFirstHalf && p1H >= 0.56 -> {
                        val line = totalGoals + 0.5
                        signals.add(
                            RadarSignal(
                                alertKey = "fb_1h_${raw.id}_${totalGoals}",
                                watchKey = wKey,
                                sport = SportMode.FOOTBALL,
                                matchId = raw.id,
                                matchTitle = title,
                                competition = raw.competicao,
                                isLive = true,
                                isWatched = isWatched,
                                signalType = RadarSignalType.LIVE_GOAL_WINDOW,
                                grade = insight.grade,
                                betclicActionLabel = "1.ª Parte Mais ${fmt1(line)} Golos",
                                probability = p1H,
                                fairOdd = fairBetclicOdd(p1H),
                                urgencyScore = (if (isWatched) 120.0 else 85.0) + p1H * 30.0,
                                liveScoreOrTime = "${live.homeGoals}-${live.awayGoals} (${live.minute}')",
                                summary = "Janela quente na 1.ª parte: ${pct(p1H)} de sair +1 golo antes do intervalo."
                            )
                        )
                    }
                    (live.isHalfTime || (!live.isFirstHalf && live.minute <= 76)) && live.probAnotherGoal2H >= 0.68 -> {
                        val line = totalGoals + 0.5
                        signals.add(
                            RadarSignal(
                                alertKey = "fb_2h_${raw.id}_${totalGoals}",
                                watchKey = wKey,
                                sport = SportMode.FOOTBALL,
                                matchId = raw.id,
                                matchTitle = title,
                                competition = raw.competicao,
                                isLive = true,
                                isWatched = isWatched,
                                signalType = RadarSignalType.LIVE_GOAL_WINDOW,
                                grade = insight.grade,
                                betclicActionLabel = "Mais ${fmt1(line)} Golos (Jogo / 2P)",
                                probability = live.probAnotherGoal2H,
                                fairOdd = fairBetclicOdd(live.probAnotherGoal2H),
                                urgencyScore = (if (isWatched) 118.0 else 82.0) + live.probAnotherGoal2H * 28.0,
                                liveScoreOrTime = "${live.homeGoals}-${live.awayGoals} (${live.periodLabel})",
                                summary = "2.ª parte aberta: ${pct(live.probAnotherGoal2H)} para sair mais golo."
                            )
                        )
                    }
                    max(live.liveProb1X, live.liveProbX2) >= 0.78 -> {
                        val is1X = live.liveProb1X >= live.liveProbX2
                        val p = max(live.liveProb1X, live.liveProbX2)
                        val side = if (is1X) "Live 1X (${raw.equipaCasa.take(12)})" else "Live X2 (${raw.equipaFora.take(12)})"
                        signals.add(
                            RadarSignal(
                                alertKey = "fb_dc_${raw.id}_${live.homeGoals}_${live.awayGoals}",
                                watchKey = wKey,
                                sport = SportMode.FOOTBALL,
                                matchId = raw.id,
                                matchTitle = title,
                                competition = raw.competicao,
                                isLive = true,
                                isWatched = isWatched,
                                signalType = RadarSignalType.LIVE_GOAL_WINDOW,
                                grade = insight.grade,
                                betclicActionLabel = side,
                                probability = p,
                                fairOdd = fairBetclicOdd(p),
                                urgencyScore = (if (isWatched) 112.0 else 76.0) + p * 22.0,
                                liveScoreOrTime = "${live.homeGoals}-${live.awayGoals} (${live.periodLabel})",
                                summary = "Dupla hipótese segura em direto ajustada ao marcador atual."
                            )
                        )
                    }
                    isWatched -> {
                        signals.add(
                            RadarSignal(
                                alertKey = "fb_watch_live_${raw.id}_${live.homeGoals}_${live.awayGoals}",
                                watchKey = wKey,
                                sport = SportMode.FOOTBALL,
                                matchId = raw.id,
                                matchTitle = title,
                                competition = raw.competicao,
                                isLive = true,
                                isWatched = true,
                                signalType = RadarSignalType.LIVE_GOAL_WINDOW,
                                grade = insight.grade,
                                betclicActionLabel = insight.primaryPickLabel,
                                probability = insight.primaryPickProb,
                                fairOdd = insight.primaryPickOdd,
                                urgencyScore = 108.0 + insight.primaryPickProb * 15.0,
                                liveScoreOrTime = "${live.homeGoals}-${live.awayGoals} (${live.periodLabel})",
                                summary = live.liveHeadline
                            )
                        )
                    }
                }
            } else {
                val minsToKickoff = if (raw.kickoffMillis > 0L) (raw.kickoffMillis - nowMillis) / 60_000L else Long.MAX_VALUE
                val startingSoon = minsToKickoff in 1L..25L
                val isElitePre = (insight.grade == SharpGrade.S_ELITE || insight.grade == SharpGrade.A_SHARP) &&
                    insight.primaryPickProb >= 0.72
                if (isElitePre || (isWatched && startingSoon) || (isWatched && insight.grade != SharpGrade.AVOID)) {
                    val bestPreAction = if (half.prob1HOver05 >= 0.76 && insight.primaryPickProb < 0.76) {
                        "1.ª Parte Mais 0.5 Golos"
                    } else {
                        insight.primaryPickLabel
                    }
                    val bestPreProb = if (half.prob1HOver05 >= 0.76 && insight.primaryPickProb < 0.76) {
                        half.prob1HOver05
                    } else {
                        insight.primaryPickProb
                    }
                    signals.add(
                        RadarSignal(
                            alertKey = if (startingSoon) "fb_soon_${raw.id}" else "fb_pre_${raw.id}",
                            watchKey = wKey,
                            sport = SportMode.FOOTBALL,
                            matchId = raw.id,
                            matchTitle = title,
                            competition = raw.competicao,
                            isLive = false,
                            isWatched = isWatched,
                            signalType = if (startingSoon) RadarSignalType.PRE_STARTING_SOON else RadarSignalType.PRE_LIVE_ELITE,
                            grade = insight.grade,
                            betclicActionLabel = bestPreAction,
                            probability = bestPreProb,
                            fairOdd = fairBetclicOdd(bestPreProb),
                            urgencyScore = (if (isWatched && startingSoon) 115.0 else if (isWatched) 95.0 else 65.0) + bestPreProb * 25.0,
                            liveScoreOrTime = if (startingSoon) "Começa em ${minsToKickoff}m" else raw.dataHoraWet,
                            summary = "${half.tacticalHalfLabel} • 1P +0.5: ${pct(half.prob1HOver05)} | 2P +0.5: ${pct(half.prob2HOver05)}."
                        )
                    )
                }
            }
        }

        // 2. BASKETBALL RADAR (LIVE & PRE-LIVE)
        for (m in basketballMatches) {
            val raw = m.rawMatch
            val wKey = watchKey(SportMode.BASKETBALL, raw.id)
            val isWatched = wKey in watchedKeys
            val live = computeLiveBasketballTelemetry(m)
            val insight = evaluateBasketballTipster(m, live)
            val title = "${raw.equipaCasa} vs ${raw.equipaFora}"

            if (live.isLive) {
                val slowWindow = live.paceDeltaVsPre <= -4.5
                val fastWindow = live.paceDeltaVsPre >= 4.5
                val blowout = abs(live.homePts - live.awayPts) >= 22 && live.elapsedMinutes >= live.totalGameMinutes * 0.65
                if (!blowout && (slowWindow || fastWindow || isWatched)) {
                    val actionableLine = if (slowWindow) {
                        // In a slow game where Betclic keeps lines higher, highlight realistic playable UNDER (+4 pts above live proj)
                        val underLine = BasketballQuantEngine.roundHalf(live.liveProjectedTotal + 4.0)
                        val evalU = evaluateBasketballCustomLine(m, live, underLine)
                        Triple("Menos ${fmt1(underLine)} pts (ou Mais ${fmt1(live.liveSafeOver1SdLine)})", evalU.probUnder, evalU.fairOddUnder)
                    } else {
                        val overLine = BasketballQuantEngine.roundHalf(live.liveProjectedTotal - 4.0)
                        val evalO = evaluateBasketballCustomLine(m, live, overLine)
                        Triple("Mais ${fmt1(overLine)} pts (Ritmo Live)", evalO.probOver, evalO.fairOddOver)
                    }
                    signals.add(
                        RadarSignal(
                            alertKey = "bk_live_${raw.id}_${live.quarterLabel}_${if (slowWindow) "slow" else "fast"}",
                            watchKey = wKey,
                            sport = SportMode.BASKETBALL,
                            matchId = raw.id,
                            matchTitle = title,
                            competition = raw.competicao,
                            isLive = true,
                            isWatched = isWatched,
                            signalType = RadarSignalType.LIVE_PACE_WINDOW,
                            grade = insight.grade,
                            betclicActionLabel = actionableLine.first,
                            probability = actionableLine.second,
                            fairOdd = actionableLine.third,
                            urgencyScore = (if (isWatched) 122.0 else 86.0) + abs(live.paceDeltaVsPre) * 1.6,
                            liveScoreOrTime = "${live.homePts}-${live.awayPts} (${live.quarterLabel})",
                            summary = "${live.paceStatusLabel}. Proj. Live: ${fmt1(live.liveProjectedTotal)} pts."
                        )
                    )
                }
            } else {
                val minsToKickoff = if (raw.kickoffMillis > 0L) (raw.kickoffMillis - nowMillis) / 60_000L else Long.MAX_VALUE
                val startingSoon = minsToKickoff in 1L..25L
                val isElitePre = (insight.grade == SharpGrade.S_ELITE || insight.grade == SharpGrade.A_SHARP)
                if (isElitePre || isWatched) {
                    val playableLine = BasketballQuantEngine.roundHalf(m.projectedCombinedTotal - 4.5)
                    val evalPre = evaluateBasketballCustomLine(m, live, playableLine)
                    signals.add(
                        RadarSignal(
                            alertKey = if (startingSoon) "bk_soon_${raw.id}" else "bk_pre_${raw.id}",
                            watchKey = wKey,
                            sport = SportMode.BASKETBALL,
                            matchId = raw.id,
                            matchTitle = title,
                            competition = raw.competicao,
                            isLive = false,
                            isWatched = isWatched,
                            signalType = if (startingSoon) RadarSignalType.PRE_STARTING_SOON else RadarSignalType.PRE_LIVE_ELITE,
                            grade = insight.grade,
                            betclicActionLabel = "Mais ${fmt1(playableLine)} pts (Proj. ${fmt1(m.projectedCombinedTotal)})",
                            probability = evalPre.probOver,
                            fairOdd = evalPre.fairOddOver,
                            urgencyScore = (if (isWatched && startingSoon) 114.0 else if (isWatched) 94.0 else 64.0) + evalPre.probOver * 22.0,
                            liveScoreOrTime = if (startingSoon) "Começa em ${minsToKickoff}m" else raw.dataHoraWet,
                            summary = "Linha realista Betclic (-4.5 pts abaixo da projeção) • σ=${fmt1(m.totalStdDev)}."
                        )
                    )
                }
            }
        }

        // 3. TENNIS RADAR (LIVE & PRE-LIVE)
        for (m in tennisMatches) {
            val raw = m.rawMatch
            val wKey = watchKey(SportMode.TENNIS, raw.id)
            val isWatched = wKey in watchedKeys
            val live = computeLiveTennisTelemetry(m)
            val insight = evaluateTennisTipster(m, live)
            val p1Short = TennisQuantEngine.shortSurname(raw.jogador1)
            val p2Short = TennisQuantEngine.shortSurname(raw.jogador2)
            val title = "$p1Short vs $p2Short"

            if (live.isLive) {
                val preFavIsP1 = m.probP1Win >= 0.55
                val preFavIsP2 = m.probP2Win >= 0.55
                val favDownSet = (preFavIsP1 && live.setsP2 > live.setsP1) || (preFavIsP2 && live.setsP1 > live.setsP2)
                val liveFavProb = max(live.liveProbP1Win, live.liveProbP2Win)
                val liveFavName = if (live.liveProbP1Win >= live.liveProbP2Win) p1Short else p2Short

                if (favDownSet || liveFavProb >= 0.72 || isWatched) {
                    val action = if (favDownSet) {
                        val favName = if (preFavIsP1) p1Short else p2Short
                        "Janela Live: $favName (a recuperar set)"
                    } else {
                        "Live Vencedor: $liveFavName"
                    }
                    val probToShow = if (favDownSet) {
                        if (preFavIsP1) live.liveProbP1Win else live.liveProbP2Win
                    } else {
                        liveFavProb
                    }
                    signals.add(
                        RadarSignal(
                            alertKey = "tn_live_${raw.id}_${live.setsP1}_${live.setsP2}",
                            watchKey = wKey,
                            sport = SportMode.TENNIS,
                            matchId = raw.id,
                            matchTitle = title,
                            competition = "${raw.circuito} • ${raw.torneio}",
                            isLive = true,
                            isWatched = isWatched,
                            signalType = RadarSignalType.LIVE_TENNIS_EDGE,
                            grade = insight.grade,
                            betclicActionLabel = action,
                            probability = probToShow,
                            fairOdd = fairBetclicOdd(probToShow),
                            urgencyScore = (if (isWatched) 121.0 else 84.0) + (if (favDownSet) 18.0 else probToShow * 22.0),
                            liveScoreOrTime = "Sets ${live.setsP1}-${live.setsP2} (${live.currentSetLabel})",
                            summary = if (favDownSet) {
                                "Favorito pré-jogo perdeu o set — confirmar serviço para odd valorizada na Betclic!"
                            } else {
                                live.liveHeadline
                            }
                        )
                    )
                }
            } else {
                val minsToKickoff = if (raw.kickoffMillis > 0L) (raw.kickoffMillis - nowMillis) / 60_000L else Long.MAX_VALUE
                val startingSoon = minsToKickoff in 1L..25L
                val isElitePre = (insight.grade == SharpGrade.S_ELITE || insight.grade == SharpGrade.A_SHARP)
                if (isElitePre || isWatched) {
                    signals.add(
                        RadarSignal(
                            alertKey = if (startingSoon) "tn_soon_${raw.id}" else "tn_pre_${raw.id}",
                            watchKey = wKey,
                            sport = SportMode.TENNIS,
                            matchId = raw.id,
                            matchTitle = title,
                            competition = "${raw.circuito} • ${raw.torneio}",
                            isLive = false,
                            isWatched = isWatched,
                            signalType = if (startingSoon) RadarSignalType.PRE_STARTING_SOON else RadarSignalType.PRE_LIVE_ELITE,
                            grade = insight.grade,
                            betclicActionLabel = insight.primaryPickLabel,
                            probability = insight.primaryPickProb,
                            fairOdd = insight.primaryPickOdd,
                            urgencyScore = (if (isWatched && startingSoon) 114.0 else if (isWatched) 93.0 else 63.0) + insight.primaryPickProb * 24.0,
                            liveScoreOrTime = if (startingSoon) "Começa em ${minsToKickoff}m" else raw.dataHoraWet,
                            summary = "Hold ${(raw.serveHoldProb1 * 100).toInt()}% vs ${(raw.serveHoldProb2 * 100).toInt()}% em ${raw.superficie.label}."
                        )
                    )
                }
            }
        }

        return signals.sortedWith(
            compareByDescending<RadarSignal> { it.isWatched && it.isLive }
                .thenByDescending { it.isLive }
                .thenByDescending { it.urgencyScore }
        )
    }

    private fun remainingSetsWinProb(need1: Int, need2: Int, pSet: Double): Double {
        if (need1 <= 0) return 1.0
        if (need2 <= 0) return 0.0
        return pSet * remainingSetsWinProb(need1 - 1, need2, pSet) +
            (1.0 - pSet) * remainingSetsWinProb(need1, need2 - 1, pSet)
    }

    private fun parseTwoIntScore(scoreText: String): Pair<Int, Int> {
        val m = Regex("(\\d+)\\s*-\\s*(\\d+)").find(scoreText)
        val h = m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val a = m?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
        return h to a
    }

    private fun parseFootballLiveClock(scoreText: String): Pair<Int, Boolean> {
        val upper = scoreText.uppercase(Locale.ROOT)
        if (upper.contains("HT") || upper.contains("HALFTIME") || upper.contains("INT")) {
            return 45 to true
        }
        val minMatch = Regex("(\\d{1,3})\\s*['+]").find(scoreText)
        val min = minMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 95) ?: 35
        return min to false
    }

    private fun parseBasketballClock(scoreText: String, isNba: Boolean): Pair<Double, String> {
        val upper = scoreText.uppercase(Locale.ROOT)
        val qLen = if (isNba) 12.0 else 20.0
        if (upper.contains("HT") || upper.contains("HALF")) {
            return (if (isNba) 24.0 else 20.0) to "Intervalo (HT)"
        }
        if (upper.contains("OT")) {
            return (if (isNba) 48.0 else 40.0) to "Prolongamento (OT)"
        }
        val clockMatch = Regex("(\\d{1,2}):(\\d{2})").find(scoreText)
        val remInPeriod = if (clockMatch != null) {
            val m = clockMatch.groupValues[1].toDoubleOrNull() ?: 6.0
            val s = clockMatch.groupValues[2].toDoubleOrNull() ?: 0.0
            (m + s / 60.0).coerceIn(0.0, qLen)
        } else {
            qLen * 0.5
        }

        val periodNum = when {
            upper.contains("4TH") || upper.contains("Q4") -> 4
            upper.contains("3RD") || upper.contains("Q3") -> 3
            upper.contains("2ND") || upper.contains("Q2") || upper.contains("2ND HALF") -> 2
            upper.contains("1ST") || upper.contains("Q1") || upper.contains("1ST HALF") -> 1
            else -> if (isNba) 2 else 1
        }
        val elapsed = ((periodNum - 1) * qLen + (qLen - remInPeriod)).coerceAtLeast(1.0)
        val label = if (isNba) "Q$periodNum" else "${periodNum}.ª Parte"
        return elapsed to label
    }

    private fun parseLiveTennisSets(scoreText: String): Triple<Int, Int, String> {
        val matches = Regex("(\\d+)\\s*-\\s*(\\d+)").findAll(scoreText).toList()
        if (matches.isEmpty()) return Triple(0, 0, "Set 1")
        var sets1 = 0
        var sets2 = 0
        val lastIdx = matches.lastIndex
        matches.forEachIndexed { idx, m ->
            val g1 = m.groupValues[1].toIntOrNull() ?: 0
            val g2 = m.groupValues[2].toIntOrNull() ?: 0
            val isCompletedSet = idx < lastIdx || ((g1 >= 6 || g2 >= 6) && abs(g1 - g2) >= 2) || g1 == 7 || g2 == 7
            if (isCompletedSet) {
                if (g1 > g2) sets1++ else if (g2 > g1) sets2++
            }
        }
        val cur = matches.last().value
        return Triple(sets1, sets2, "Set ${sets1 + sets2 + 1}: $cur")
    }

    private fun poissonVec(lambda: Double, maxK: Int): DoubleArray {
        val safe = lambda.coerceIn(0.02, 6.0)
        val out = DoubleArray(maxK + 1)
        var p = exp(-safe)
        out[0] = p
        var sum = p
        for (k in 1..maxK) {
            p = p * safe / k
            out[k] = p
            sum += p
        }
        if (sum > 0.0) {
            for (k in 0..maxK) out[k] /= sum
        }
        return out
    }

    private fun fairBetclicOdd(prob: Double): Double {
        val safe = prob.coerceIn(0.04, 0.94)
        return round2((1.0 / (safe * BETCLIC_MARGIN)).coerceIn(1.06, 22.0))
    }

    private fun pct(p: Double): String = String.format(Locale.US, "%.0f%%", (p * 100.0).coerceIn(1.0, 99.0))
    private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
    private fun round1(v: Double): Double = round(v * 10.0) / 10.0
    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
}
