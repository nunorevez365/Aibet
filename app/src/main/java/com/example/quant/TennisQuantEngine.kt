package com.example.quant

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure local quantitative Tennis engine focused on Most Probable Outcomes (Winner ML,
 * Win at least 1 Set, Exact Set Scores 2-0 / 2-1, Set 1 Winner, Safe Over Games) fused with
 * Bookmaker Market Consensus & Market Sentiment — ZERO handicap spam in slips!
 */
object TennisQuantEngine {

    const val MONTE_CARLO_ITERATIONS = 100_000
    private const val QUARTER_KELLY_MULTIPLIER = 0.25
    private const val MAX_KELLY_CAP = 0.10
    private const val BETCLIC_MARGIN = 1.055

    data class SetOutcome(
        val games1: Int,
        val games2: Int,
        val probability: Double
    ) {
        val totalGames: Int get() = games1 + games2
        val diffP1: Int get() = games1 - games2
        val p1Won: Boolean get() = games1 > games2
        val isTiebreak: Boolean get() = (games1 == 7 && games2 == 6) || (games1 == 6 && games2 == 7)
    }

    data class ExactSetSummary(
        val outcomes: List<SetOutcome>,
        val probP1WinsSet: Double,
        val probTiebreak: Double,
        val expectedGames: Double,
        val expectedDiffP1: Double
    )

    fun computeExactSetDistribution(hold1Raw: Double, hold2Raw: Double): ExactSetSummary {
        val h1 = hold1Raw.coerceIn(0.42, 0.94)
        val h2 = hold2Raw.coerceIn(0.42, 0.94)
        val p1WinWhenServing = h1
        val p1WinWhenReturning = 1.0 - h2

        val tbEdge = (h1 - h2) * 1.45
        val p1WinTiebreak = (0.50 + tbEdge).coerceIn(0.15, 0.85)

        val totals = HashMap<Pair<Int, Int>, Double>()

        fun runFromStarter(p1ServesFirst: Boolean, weight: Double) {
            val dp = Array(8) { DoubleArray(8) }
            dp[0][0] = weight

            for (totalG in 0..12) {
                for (g1 in 0..7) {
                    val g2 = totalG - g1
                    if (g2 !in 0..7) continue
                    val prob = dp[g1][g2]
                    if (prob <= 1e-12) continue

                    val isTerminal = when {
                        g1 == 6 && g2 <= 4 -> true
                        g2 == 6 && g1 <= 4 -> true
                        g1 == 7 && (g2 == 5 || g2 == 6) -> true
                        g2 == 7 && (g1 == 5 || g1 == 6) -> true
                        else -> false
                    }
                    if (isTerminal) {
                        val key = g1 to g2
                        totals[key] = (totals[key] ?: 0.0) + prob
                        continue
                    }

                    if (g1 == 6 && g2 == 6) {
                        totals[7 to 6] = (totals[7 to 6] ?: 0.0) + prob * p1WinTiebreak
                        totals[6 to 7] = (totals[6 to 7] ?: 0.0) + prob * (1.0 - p1WinTiebreak)
                        continue
                    }

                    val p1ServingNow = if (totalG % 2 == 0) p1ServesFirst else !p1ServesFirst
                    val pGame1 = if (p1ServingNow) p1WinWhenServing else p1WinWhenReturning
                    if (g1 + 1 <= 7) dp[g1 + 1][g2] += prob * pGame1
                    if (g2 + 1 <= 7) dp[g1][g2 + 1] += prob * (1.0 - pGame1)
                }
            }
        }

        runFromStarter(p1ServesFirst = true, weight = 0.5)
        runFromStarter(p1ServesFirst = false, weight = 0.5)

        val outcomes = totals.entries
            .map { (score, p) -> SetOutcome(score.first, score.second, p) }
            .sortedByDescending { it.probability }

        val sumP = outcomes.sumOf { it.probability }.coerceAtLeast(1e-9)
        val normalized = outcomes.map { it.copy(probability = it.probability / sumP) }

        val p1Set = normalized.filter { it.p1Won }.sumOf { it.probability }
        val pTb = normalized.filter { it.isTiebreak }.sumOf { it.probability }
        val expGames = normalized.sumOf { it.totalGames * it.probability }
        val expDiff = normalized.sumOf { it.diffP1 * it.probability }

        return ExactSetSummary(
            outcomes = normalized,
            probP1WinsSet = p1Set.coerceIn(0.04, 0.96),
            probTiebreak = pTb.coerceIn(0.02, 0.65),
            expectedGames = expGames,
            expectedDiffP1 = expDiff
        )
    }

    fun analyzeMatch(raw: RawTennisMatchData): TennisMatchAnalysis {
        // Vig-removed bookmaker ML consensus
        val inv1 = 1.0 / max(1.02, raw.oddP1Ml)
        val inv2 = 1.0 / max(1.02, raw.oddP2Ml)
        val mktP1Win = (inv1 / (inv1 + inv2)).coerceIn(0.05, 0.95)

        val setSummary = computeExactSetDistribution(raw.serveHoldProb1, raw.serveHoldProb2)
        val rawSetP = setSummary.probP1WinsSet
        val bestOf = if (raw.bestOfSets == 5) 5 else 3

        // Invert market match prob to implied single-set prob & blend 62% Markov / 38% Market Consensus
        val mktSetP = invertMatchProbToSetProb(mktP1Win, bestOf)
        val p = (rawSetP * 0.62 + mktSetP * 0.38).coerceIn(0.05, 0.95)
        val q = 1.0 - p

        val matchLabel = "${raw.jogador1} vs ${raw.jogador2}"
        val p1Short = shortSurname(raw.jogador1)
        val p2Short = shortSurname(raw.jogador2)
        val hc1Sign = if (raw.p1GameHandicapLine >= 0) "+${formatHalf(raw.p1GameHandicapLine)}" else formatHalf(raw.p1GameHandicapLine)
        val hc2Line = -raw.p1GameHandicapLine
        val hc2Sign = if (hc2Line >= 0) "+${formatHalf(hc2Line)}" else formatHalf(hc2Line)
        val straightLabel1 = if (bestOf == 5) "$p1Short 3-0" else "$p1Short 2-0"
        val straightLabel2 = if (bestOf == 5) "$p2Short 0-3" else "$p2Short 0-2"
        val overSetsLabel = if (bestOf == 5) "Mais 3.5 Sets" else "Mais 2.5 Sets"
        val overSetsNum = if (bestOf == 5) 3.5 else 2.5

        if (!raw.isLive) {
            val setScores: List<SetScoreProbability> = if (bestOf == 3) {
                listOf(
                    SetScoreProbability("2-0", p * p, isPlayer1Win = true),
                    SetScoreProbability("2-1", 2.0 * p * p * q, isPlayer1Win = true),
                    SetScoreProbability("1-2", 2.0 * q * q * p, isPlayer1Win = false),
                    SetScoreProbability("0-2", q * q, isPlayer1Win = false)
                )
            } else {
                listOf(
                    SetScoreProbability("3-0", p.pow(3), isPlayer1Win = true),
                    SetScoreProbability("3-1", 3.0 * p.pow(3) * q, isPlayer1Win = true),
                    SetScoreProbability("3-2", 6.0 * p.pow(3) * q * q, isPlayer1Win = true),
                    SetScoreProbability("2-3", 6.0 * q.pow(3) * p * p, isPlayer1Win = false),
                    SetScoreProbability("1-3", 3.0 * q.pow(3) * p, isPlayer1Win = false),
                    SetScoreProbability("0-3", q.pow(3), isPlayer1Win = false)
                )
            }

            val probP1Win = setScores.filter { it.isPlayer1Win }.sumOf { it.probability }.coerceIn(0.03, 0.97)
            val probP2Win = (1.0 - probP1Win).coerceIn(0.03, 0.97)
            val probP1Straight = setScores.first().probability.coerceIn(0.02, 0.94)
            val probP2Straight = setScores.last().probability.coerceIn(0.02, 0.94)
            val probP1WinASet = (1.0 - probP2Straight).coerceIn(0.08, 0.98)
            val probP2WinASet = (1.0 - probP1Straight).coerceIn(0.08, 0.98)

            val probOverSets = if (bestOf == 3) {
                (setScores[1].probability + setScores[2].probability).coerceIn(0.05, 0.85)
            } else {
                (1.0 - setScores.first().probability - setScores.last().probability).coerceIn(0.10, 0.92)
            }

            val noTbSingle = (1.0 - setSummary.probTiebreak).coerceIn(0.05, 0.99)
            val probTiebreakMatch = if (bestOf == 3) {
                val p2Sets = setScores[0].probability + setScores[3].probability
                val p3Sets = setScores[1].probability + setScores[2].probability
                (1.0 - (p2Sets * noTbSingle.pow(2) + p3Sets * noTbSingle.pow(3))).coerceIn(0.04, 0.88)
            } else {
                val p3 = setScores[0].probability + setScores[5].probability
                val p4 = setScores[1].probability + setScores[4].probability
                val p5 = setScores[2].probability + setScores[3].probability
                (1.0 - (p3 * noTbSingle.pow(3) + p4 * noTbSingle.pow(4) + p5 * noTbSingle.pow(5))).coerceIn(0.08, 0.94)
            }

            val p1WinSetDist = normalizeConditional(setSummary.outcomes.filter { it.p1Won })
            val p2WinSetDist = normalizeConditional(setSummary.outcomes.filter { !it.p1Won })
            val matchGameDist = computeExactMatchGameDistribution(bestOf, setScores, p1WinSetDist, p2WinSetDist)

            var expectedTotalGames = 0.0
            var expectedSqGames = 0.0
            var expectedP1Margin = 0.0
            var probGamesOver = 0.0
            var probP1GameHc = 0.0

            for ((key, prob) in matchGameDist) {
                val totalG = key.first.toDouble()
                val diffP1 = key.second.toDouble()
                expectedTotalGames += totalG * prob
                expectedSqGames += totalG * totalG * prob
                expectedP1Margin += diffP1 * prob
                if (totalG > raw.totalGamesLine) probGamesOver += prob
                if (diffP1 + raw.p1GameHandicapLine > 0.0) probP1GameHc += prob
            }

            val gamesSd = sqrt(max(4.0, expectedSqGames - expectedTotalGames * expectedTotalGames))
            val safeOverGamesLine = roundHalf((expectedTotalGames - 0.85 * gamesSd).coerceAtLeast(if (bestOf == 5) 26.5 else 15.5))
            var probSafeOverGames = 0.0
            for ((key, prob) in matchGameDist) {
                if (key.first.toDouble() > safeOverGamesLine) probSafeOverGames += prob
            }
            val safeProbGamesOver = probGamesOver.coerceIn(0.03, 0.97)
            val safeProbGamesUnder = (1.0 - safeProbGamesOver).coerceIn(0.03, 0.97)
            val safeProbP1Hc = probP1GameHc.coerceIn(0.03, 0.97)
            val safeProbP2Hc = (1.0 - safeProbP1Hc).coerceIn(0.03, 0.97)
            val clampedSafeOverGames = probSafeOverGames.coerceIn(0.65, 0.95)

            val sentiment = computeTennisSentiment(
                raw = raw,
                markovP1Set = rawSetP,
                mktP1Win = mktP1Win,
                blendedP1Win = probP1Win
            )

            val markets = listOf(
                evaluateMarket(raw, matchLabel, TennisMarketType.P1_ML, "Vencedor $p1Short", 0.0, raw.oddP1Ml, probP1Win, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.P2_ML, "Vencedor $p2Short", 0.0, raw.oddP2Ml, probP2Win, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.P1_WIN_A_SET, "$p1Short vence ≥1 Set", 0.5, fairBetclicOdd(probP1WinASet), probP1WinASet, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.P2_WIN_A_SET, "$p2Short vence ≥1 Set", 0.5, fairBetclicOdd(probP2WinASet), probP2WinASet, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.P1_SET1, "1.º Set • $p1Short", 0.0, raw.oddP1Set1, p, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.P2_SET1, "1.º Set • $p2Short", 0.0, raw.oddP2Set1, q, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.P1_STRAIGHT_SETS, "Sets Exatos $straightLabel1", 0.0, raw.oddP1StraightSets, probP1Straight, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.P2_STRAIGHT_SETS, "Sets Exatos $straightLabel2", 0.0, fairBetclicOdd(probP2Straight), probP2Straight, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.GAMES_SAFE_OVER, "Mais ${formatHalf(safeOverGamesLine)} jg (Seguro)", safeOverGamesLine, fairBetclicOdd(clampedSafeOverGames), clampedSafeOverGames, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.GAMES_OVER, "Mais ${formatHalf(raw.totalGamesLine)} jogos", raw.totalGamesLine, raw.oddGamesOver, safeProbGamesOver, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.GAMES_UNDER, "Menos ${formatHalf(raw.totalGamesLine)} jogos", raw.totalGamesLine, raw.oddGamesUnder, safeProbGamesUnder, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.OVER_SETS, overSetsLabel, overSetsNum, raw.oddOverSets, probOverSets, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.TIEBREAK_YES, "Tie-Break: Sim", 0.5, raw.oddTiebreakYes, probTiebreakMatch, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.P1_GAME_HANDICAP, "HC $p1Short $hc1Sign", raw.p1GameHandicapLine, raw.oddP1GameHc, safeProbP1Hc, sentiment.score),
                evaluateMarket(raw, matchLabel, TennisMarketType.P2_GAME_HANDICAP, "HC $p2Short $hc2Sign", hc2Line, raw.oddP2GameHc, safeProbP2Hc, sentiment.score)
            )

            val bestMostProbable = markets
                .filter {
                    it.market != TennisMarketType.P1_GAME_HANDICAP &&
                        it.market != TennisMarketType.P2_GAME_HANDICAP &&
                        it.odd >= 1.14
                }
                .maxByOrNull { it.trueProbability * 0.85 + (it.sentimentScore / 100.0) * 0.25 }

            return TennisMatchAnalysis(
                rawMatch = raw,
                probP1Win = probP1Win,
                probP2Win = probP2Win,
                probP1Set = p,
                probP2Set = q,
                expectedTotalGames = round1(expectedTotalGames),
                expectedP1GameMargin = round1(expectedP1Margin),
                expectedGamesPerSet = round1(setSummary.expectedGames),
                probTiebreakInMatch = probTiebreakMatch,
                probOverSets = probOverSets,
                sentiment = sentiment,
                setScoreDistribution = setScores,
                markets = markets,
                bestValueMarket = bestMostProbable
            )
        }

        // LIVE CONDITIONING: compute exact conditional Markov set-score distribution from current sets & games
        val liveState = parseLiveTennisState(raw.liveScoreText)
        val setsToWin = (bestOf / 2) + 1
        val curSetP1 = (p + (liveState.curSetG1 - liveState.curSetG2) * 0.08).coerceIn(0.06, 0.94)
        val liveSetScores = computeConditionalSetScores(
            sets1 = liveState.sets1,
            sets2 = liveState.sets2,
            setsToWin = setsToWin,
            pCurrentSet = curSetP1,
            pFutureSet = p
        )

        val probP1Win = liveSetScores.filter { it.isPlayer1Win }.sumOf { it.probability }.coerceIn(0.02, 0.98)
        val probP2Win = (1.0 - probP1Win).coerceIn(0.02, 0.98)
        val probP1Straight = liveSetScores.firstOrNull { it.scoreLabel == "$setsToWin-0" }?.probability?.coerceIn(0.02, 0.96) ?: 0.0
        val probP2Straight = liveSetScores.firstOrNull { it.scoreLabel == "0-$setsToWin" }?.probability?.coerceIn(0.02, 0.96) ?: 0.0
        val probP1WinASet = if (liveState.sets1 >= 1) 1.0 else (1.0 - probP2Straight).coerceIn(0.05, 0.97)
        val probP2WinASet = if (liveState.sets2 >= 1) 1.0 else (1.0 - probP1Straight).coerceIn(0.05, 0.97)

        val minSetsForOver = if (bestOf == 5) 4 else 3
        val overSetsAlreadySettled = (liveState.sets1 >= 1 && liveState.sets2 >= 1) || (liveState.sets1 + liveState.sets2 >= minSetsForOver)
        val probOverSets = if (overSetsAlreadySettled) {
            1.0
        } else {
            liveSetScores
                .filter { sc ->
                    val parts = sc.scoreLabel.split("-")
                    ((parts.getOrNull(0)?.toIntOrNull() ?: 0) + (parts.getOrNull(1)?.toIntOrNull() ?: 0)) >= minSetsForOver
                }
                .sumOf { it.probability }
                .coerceIn(0.03, 0.95)
        }

        // Remaining expected total games conditioned on games already played
        val expectedFinalSets = liveSetScores.sumOf { sc ->
            val parts = sc.scoreLabel.split("-")
            val totS = (parts.getOrNull(0)?.toIntOrNull() ?: 0) + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
            totS * sc.probability
        }.coerceAtLeast((liveState.sets1 + liveState.sets2 + 1).toDouble())
        val completedSets = liveState.sets1 + liveState.sets2
        val remFullSetsAfterCurrent = (expectedFinalSets - completedSets - 1.0).coerceAtLeast(0.0)
        val remGamesInCurrentSet = max(2.0, setSummary.expectedGames - (liveState.curSetG1 + liveState.curSetG2))
        val remExpectedGames = remGamesInCurrentSet + remFullSetsAfterCurrent * setSummary.expectedGames
        val liveExpectedTotalGames = round1(liveState.totalGamesPlayed + remExpectedGames)
        val liveGamesSd = sqrt(max(3.5, remExpectedGames * 1.15))

        val liveSafeOverGamesLine = roundHalf(max(liveState.totalGamesPlayed + 2.5, liveExpectedTotalGames - 0.80 * liveGamesSd))
        val probSafeOverGames = (1.0 - BasketballQuantEngine.normalCdf((liveSafeOverGamesLine - liveExpectedTotalGames) / liveGamesSd)).coerceIn(0.55, 0.95)

        val liveMainGamesLine = if (raw.totalGamesLine > liveState.totalGamesPlayed + 0.5) {
            raw.totalGamesLine
        } else {
            roundHalf(max(liveState.totalGamesPlayed + 3.5, liveExpectedTotalGames))
        }
        val probLiveGamesOver = (1.0 - BasketballQuantEngine.normalCdf((liveMainGamesLine - liveExpectedTotalGames) / liveGamesSd)).coerceIn(0.04, 0.96)
        val probLiveGamesUnder = (1.0 - probLiveGamesOver).coerceIn(0.04, 0.96)

        val noTbSingle = (1.0 - setSummary.probTiebreak).coerceIn(0.05, 0.99)
        val remSetsForTb = (expectedFinalSets - completedSets).coerceAtLeast(0.5)
        val probTiebreakMatch = if (liveState.hadTiebreak) 1.0 else (1.0 - noTbSingle.pow(remSetsForTb)).coerceIn(0.04, 0.90)

        val liveExpMargin = round1(liveState.gamesDiffP1 + (probP1Win - 0.5) * 4.5)
        val probLiveP1Hc = BasketballQuantEngine.normalCdf((liveExpMargin + raw.p1GameHandicapLine) / max(2.8, liveGamesSd * 0.85)).coerceIn(0.04, 0.96)
        val probLiveP2Hc = (1.0 - probLiveP1Hc).coerceIn(0.04, 0.96)

        val baseSentiment = computeTennisSentiment(
            raw = raw,
            markovP1Set = curSetP1,
            mktP1Win = probP1Win,
            blendedP1Win = probP1Win
        )
        val favLiveName = if (probP1Win >= probP2Win) p1Short else p2Short
        val liveSentiment = baseSentiment.copy(
            favoredSide = favLiveName,
            summary = "Live Sets ${liveState.sets1}-${liveState.sets2} (${liveState.totalGamesPlayed} jogos) • BetQuant AI aponta $favLiveName (${(max(probP1Win, probP2Win) * 100).toInt()}%)."
        )

        val liveMarkets = mutableListOf(
            evaluateMarket(raw, matchLabel, TennisMarketType.P1_ML, "Vencedor $p1Short", 0.0, fairBetclicOdd(probP1Win), probP1Win, liveSentiment.score),
            evaluateMarket(raw, matchLabel, TennisMarketType.P2_ML, "Vencedor $p2Short", 0.0, fairBetclicOdd(probP2Win), probP2Win, liveSentiment.score),
            evaluateMarket(raw, matchLabel, TennisMarketType.GAMES_SAFE_OVER, "Live Mais ${formatHalf(liveSafeOverGamesLine)} jg (Seguro)", liveSafeOverGamesLine, fairBetclicOdd(probSafeOverGames), probSafeOverGames, liveSentiment.score),
            evaluateMarket(raw, matchLabel, TennisMarketType.GAMES_OVER, "Live Mais ${formatHalf(liveMainGamesLine)} jogos", liveMainGamesLine, fairBetclicOdd(probLiveGamesOver), probLiveGamesOver, liveSentiment.score),
            evaluateMarket(raw, matchLabel, TennisMarketType.GAMES_UNDER, "Live Menos ${formatHalf(liveMainGamesLine)} jogos", liveMainGamesLine, fairBetclicOdd(probLiveGamesUnder), probLiveGamesUnder, liveSentiment.score),
            evaluateMarket(raw, matchLabel, TennisMarketType.P1_GAME_HANDICAP, "HC $p1Short $hc1Sign", raw.p1GameHandicapLine, fairBetclicOdd(probLiveP1Hc), probLiveP1Hc, liveSentiment.score),
            evaluateMarket(raw, matchLabel, TennisMarketType.P2_GAME_HANDICAP, "HC $p2Short $hc2Sign", hc2Line, fairBetclicOdd(probLiveP2Hc), probLiveP2Hc, liveSentiment.score)
        )

        if (liveState.sets1 == 0) {
            liveMarkets.add(evaluateMarket(raw, matchLabel, TennisMarketType.P1_WIN_A_SET, "$p1Short vence ≥1 Set", 0.5, fairBetclicOdd(probP1WinASet), probP1WinASet, liveSentiment.score))
            if (probP2Straight > 0.02) {
                liveMarkets.add(evaluateMarket(raw, matchLabel, TennisMarketType.P2_STRAIGHT_SETS, "Sets Exatos $straightLabel2", 0.0, fairBetclicOdd(probP2Straight), probP2Straight, liveSentiment.score))
            }
        }
        if (liveState.sets2 == 0) {
            liveMarkets.add(evaluateMarket(raw, matchLabel, TennisMarketType.P2_WIN_A_SET, "$p2Short vence ≥1 Set", 0.5, fairBetclicOdd(probP2WinASet), probP2WinASet, liveSentiment.score))
            if (probP1Straight > 0.02) {
                liveMarkets.add(evaluateMarket(raw, matchLabel, TennisMarketType.P1_STRAIGHT_SETS, "Sets Exatos $straightLabel1", 0.0, fairBetclicOdd(probP1Straight), probP1Straight, liveSentiment.score))
            }
        }
        if (completedSets == 0) {
            liveMarkets.add(evaluateMarket(raw, matchLabel, TennisMarketType.P1_SET1, "1.º Set • $p1Short", 0.0, fairBetclicOdd(curSetP1), curSetP1, liveSentiment.score))
            liveMarkets.add(evaluateMarket(raw, matchLabel, TennisMarketType.P2_SET1, "1.º Set • $p2Short", 0.0, fairBetclicOdd(1.0 - curSetP1), 1.0 - curSetP1, liveSentiment.score))
        }
        if (!overSetsAlreadySettled) {
            liveMarkets.add(evaluateMarket(raw, matchLabel, TennisMarketType.OVER_SETS, overSetsLabel, overSetsNum, fairBetclicOdd(probOverSets), probOverSets, liveSentiment.score))
        }
        if (!liveState.hadTiebreak) {
            liveMarkets.add(evaluateMarket(raw, matchLabel, TennisMarketType.TIEBREAK_YES, "Tie-Break: Sim", 0.5, fairBetclicOdd(probTiebreakMatch), probTiebreakMatch, liveSentiment.score))
        }

        val bestMostProbable = liveMarkets
            .filter {
                it.market != TennisMarketType.P1_GAME_HANDICAP &&
                    it.market != TennisMarketType.P2_GAME_HANDICAP &&
                    it.odd >= 1.12
            }
            .maxByOrNull { it.trueProbability * 0.85 + (it.sentimentScore / 100.0) * 0.25 }
            ?: liveMarkets.maxByOrNull { it.trueProbability }

        return TennisMatchAnalysis(
            rawMatch = raw,
            probP1Win = probP1Win,
            probP2Win = probP2Win,
            probP1Set = p,
            probP2Set = q,
            expectedTotalGames = liveExpectedTotalGames,
            expectedP1GameMargin = liveExpMargin,
            expectedGamesPerSet = round1(setSummary.expectedGames),
            probTiebreakInMatch = probTiebreakMatch,
            probOverSets = probOverSets,
            sentiment = liveSentiment,
            setScoreDistribution = liveSetScores,
            markets = liveMarkets,
            bestValueMarket = bestMostProbable
        )
    }

    private data class LiveTennisState(
        val sets1: Int,
        val sets2: Int,
        val curSetG1: Int,
        val curSetG2: Int,
        val totalGamesPlayed: Int,
        val gamesDiffP1: Int,
        val hadTiebreak: Boolean
    )

    private fun parseLiveTennisState(scoreText: String): LiveTennisState {
        val matches = Regex("(\\d+)\\s*-\\s*(\\d+)").findAll(scoreText).toList()
        if (matches.isEmpty()) return LiveTennisState(0, 0, 0, 0, 0, 0, false)
        var sets1 = 0
        var sets2 = 0
        var totalGames = 0
        var diffP1 = 0
        var curG1 = 0
        var curG2 = 0
        var hadTb = false
        val lastIdx = matches.lastIndex
        matches.forEachIndexed { idx, m ->
            val g1 = m.groupValues[1].toIntOrNull() ?: 0
            val g2 = m.groupValues[2].toIntOrNull() ?: 0
            totalGames += g1 + g2
            diffP1 += g1 - g2
            if ((g1 == 7 && g2 == 6) || (g1 == 6 && g2 == 7)) hadTb = true
            val isCompletedSet = idx < lastIdx || ((g1 >= 6 || g2 >= 6) && abs(g1 - g2) >= 2) || g1 == 7 || g2 == 7
            if (isCompletedSet) {
                if (g1 > g2) sets1++ else if (g2 > g1) sets2++
            } else {
                curG1 = g1
                curG2 = g2
            }
        }
        return LiveTennisState(sets1, sets2, curG1, curG2, totalGames, diffP1, hadTb)
    }

    private fun computeConditionalSetScores(
        sets1: Int,
        sets2: Int,
        setsToWin: Int,
        pCurrentSet: Double,
        pFutureSet: Double
    ): List<SetScoreProbability> {
        val start1 = sets1.coerceIn(0, setsToWin)
        val start2 = sets2.coerceIn(0, setsToWin)
        if (start1 >= setsToWin || start2 >= setsToWin) {
            return listOf(SetScoreProbability("$start1-$start2", 1.0, isPlayer1Win = start1 > start2))
        }
        val totals = LinkedHashMap<Pair<Int, Int>, Double>()
        fun dfs(s1: Int, s2: Int, prob: Double, isFirstStep: Boolean) {
            if (s1 == setsToWin || s2 == setsToWin) {
                val key = s1 to s2
                totals[key] = (totals[key] ?: 0.0) + prob
                return
            }
            val pStep = if (isFirstStep) pCurrentSet else pFutureSet
            dfs(s1 + 1, s2, prob * pStep, false)
            dfs(s1, s2 + 1, prob * (1.0 - pStep), false)
        }
        dfs(start1, start2, 1.0, true)
        val sum = totals.values.sum().coerceAtLeast(1e-9)
        return totals.entries
            .map { (k, v) -> SetScoreProbability("${k.first}-${k.second}", v / sum, isPlayer1Win = k.first > k.second) }
            .sortedByDescending { it.probability }
    }

    private fun invertMatchProbToSetProb(targetMatchP: Double, bestOf: Int): Double {
        var lo = 0.04
        var hi = 0.96
        repeat(24) {
            val mid = (lo + hi) * 0.5
            val q = 1.0 - mid
            val m = if (bestOf == 5) {
                mid * mid * mid * (1.0 + 3.0 * q + 6.0 * q * q)
            } else {
                mid * mid * (1.0 + 2.0 * q)
            }
            if (m < targetMatchP) lo = mid else hi = mid
        }
        return (lo + hi) * 0.5
    }

    private fun computeTennisSentiment(
        raw: RawTennisMatchData,
        markovP1Set: Double,
        mktP1Win: Double,
        blendedP1Win: Double
    ): MarketSentimentInfo {
        val modelFavP1 = markovP1Set >= 0.50
        val mktFavP1 = mktP1Win >= 0.50
        val agree = modelFavP1 == mktFavP1
        val favProb = max(blendedP1Win, 1.0 - blendedP1Win)
        val favName = if (blendedP1Win >= 0.50) shortSurname(raw.jogador1) else shortSurname(raw.jogador2)

        val baseScore = when {
            agree && favProb >= 0.72 -> 86
            agree && favProb >= 0.62 -> 76
            agree -> 66
            else -> 48
        }
        val blendedScore = if (raw.marketSentimentNote.isNotBlank()) {
            ((baseScore * 0.55) + (raw.marketSentimentScore.coerceIn(25, 96) * 0.45)).toInt().coerceIn(28, 96)
        } else {
            baseScore
        }

        val level = when {
            blendedScore >= 78 -> SentimentLevel.STRONG_CONSENSUS
            blendedScore >= 65 -> SentimentLevel.FAVORABLE
            blendedScore >= 52 -> SentimentLevel.BALANCED
            else -> SentimentLevel.CAUTION
        }

        val defaultSummary = when (level) {
            SentimentLevel.STRONG_CONSENSUS ->
                "Forte consenso de mercado e serviço em ${raw.superficie.label} para $favName."
            SentimentLevel.FAVORABLE ->
                "Favoritismo consistente para $favName em ${raw.superficie.label} (bom para Vencedor ou ≥1 Set)."
            SentimentLevel.BALANCED ->
                "Encontro equilibrado — optar por Vence ≥1 Set ou Total de Jogos Seguro."
            SentimentLevel.CAUTION ->
                "Divergência entre ranking/serviço e odds de mercado — preferir mercados de proteção."
        }

        return MarketSentimentInfo(
            level = level,
            score = blendedScore,
            favoredSide = favName,
            summary = raw.marketSentimentNote.ifBlank { defaultSummary }
        )
    }

    private fun fairBetclicOdd(prob: Double): Double {
        val safe = prob.coerceIn(0.05, 0.94)
        return round2((1.0 / (safe * BETCLIC_MARGIN)).coerceIn(1.06, 16.0))
    }

    private fun normalizeConditional(list: List<SetOutcome>): List<SetOutcome> {
        val total = list.sumOf { it.probability }.coerceAtLeast(1e-9)
        return list.map { it.copy(probability = it.probability / total) }
    }

    private fun computeExactMatchGameDistribution(
        bestOf: Int,
        setScores: List<SetScoreProbability>,
        p1WinSetDist: List<SetOutcome>,
        p2WinSetDist: List<SetOutcome>
    ): Map<Pair<Int, Int>, Double> {
        fun convolve(
            base: Map<Pair<Int, Int>, Double>,
            step: List<SetOutcome>
        ): Map<Pair<Int, Int>, Double> {
            val next = HashMap<Pair<Int, Int>, Double>()
            for ((k, pBase) in base) {
                if (pBase <= 1e-10) continue
                for (o in step) {
                    val nk = (k.first + o.totalGames) to (k.second + o.diffP1)
                    next[nk] = (next[nk] ?: 0.0) + pBase * o.probability
                }
            }
            return next
        }

        fun distForCounts(w1: Int, w2: Int): Map<Pair<Int, Int>, Double> {
            var cur: Map<Pair<Int, Int>, Double> = mapOf((0 to 0) to 1.0)
            repeat(w1) { cur = convolve(cur, p1WinSetDist) }
            repeat(w2) { cur = convolve(cur, p2WinSetDist) }
            return cur
        }

        val combined = HashMap<Pair<Int, Int>, Double>()
        val setPairs = if (bestOf == 3) {
            listOf(2 to 0, 2 to 1, 1 to 2, 0 to 2)
        } else {
            listOf(3 to 0, 3 to 1, 3 to 2, 2 to 3, 1 to 3, 0 to 3)
        }

        setScores.forEachIndexed { idx, scoreProb ->
            val (w1, w2) = setPairs[idx]
            val condDist = distForCounts(w1, w2)
            for ((k, pCond) in condDist) {
                combined[k] = (combined[k] ?: 0.0) + scoreProb.probability * pCond
            }
        }
        return combined
    }

    private fun evaluateMarket(
        raw: RawTennisMatchData,
        matchLabel: String,
        market: TennisMarketType,
        lineLabel: String,
        numericLine: Double,
        odd: Double,
        trueProb: Double,
        sentimentScore: Int
    ): TennisMarketEvaluation {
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

        return TennisMarketEvaluation(
            matchId = raw.id,
            matchLabel = matchLabel,
            competition = "${raw.circuito} • ${raw.torneio}",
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
        fetchResult: TennisFetchResult,
        stakeMode: StakeMode,
        totalBudget: Double,
        riskPercentPerBet: Double = QuantEngine.DEFAULT_RISK_PERCENT_PER_BET,
        adaptiveProfile: AdaptiveLearningProfile = AdaptiveLearningProfile.DEFAULT,
        nowMillis: Long = System.currentTimeMillis()
    ): TennisAnalysisBundle {
        val analyses = fetchResult.matches.map { analyzeMatch(it) }
        val openPool = analyses.filter { m ->
            val raw = m.rawMatch
            if (!raw.isLive) {
                return@filter raw.kickoffMillis == 0L || nowMillis < raw.kickoffMillis - 3L * 60_000L
            }
            val upper = raw.liveScoreText.uppercase(Locale.ROOT)
            val isLateSets = upper.contains("SET 2") || upper.contains("SET 3") ||
                upper.contains("2.º SET") || upper.contains("3.º SET") ||
                upper.contains("FINAL") || upper.contains("FT")
            !isLateSets
        }.ifEmpty { analyses }
        val pool = openPool.filter { it.sentiment.level != SentimentLevel.CAUTION }
            .let { if (it.size >= 4) it else openPool }
        val isDefensive = adaptiveProfile.modeBadge == "AUTO-DEFESA"
        val probBoost = if (isDefensive) 0.03 else 0.0
        val maxOdd = if (isDefensive) 1.72 else 2.02

        val usedMatchIds = LinkedHashSet<String>()
        val usedMatchMarketKeys = LinkedHashSet<String>()
        val matchUsageCount = LinkedHashMap<String, Int>()

        fun pickDistinctTennisLegs(
            preferredMarkets: Set<TennisMarketType>,
            minProb: Double,
            allowSecondaryMarketOnQuietDay: Boolean
        ): List<TennisMarketEvaluation> {
            val chosen = mutableListOf<TennisMarketEvaluation>()
            val slipIds = LinkedHashSet<String>()

            fun bestMarketFor(m: TennisMatchAnalysis): TennisMarketEvaluation? {
                val eligible = m.markets.filter {
                    it.market != TennisMarketType.P1_GAME_HANDICAP &&
                        it.market != TennisMarketType.P2_GAME_HANDICAP &&
                        "${m.rawMatch.id}:${it.market.name}" !in usedMatchMarketKeys
                }
                if (eligible.isEmpty()) return null
                val tier1 = eligible.filter { it.market in preferredMarkets && it.trueProbability >= minProb && it.odd in 1.28..maxOdd }
                val tier2 = tier1.ifEmpty { eligible.filter { it.market in preferredMarkets && it.odd in 1.16..maxOdd } }
                val tier3 = tier2.ifEmpty { eligible.filter { it.trueProbability >= 0.62 && it.odd in 1.14..maxOdd } }
                return tier3.ifEmpty { eligible }.maxByOrNull { eval ->
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, "${m.rawMatch.circuito} ${m.rawMatch.torneio}")
                    val lRel = adaptiveProfile.leagueReliabilityFor(m.rawMatch.torneio)
                    val sweetBonus = if (eval.odd in 1.35..1.68) 0.09 else if (eval.odd in 1.28..1.35) 0.04 else 0.0
                    (eval.trueProbability * 1.48 + (m.sentiment.score / 100.0) * 0.32 + eval.edge * 0.95 + pop + sweetBonus) * lRel
                }
            }

            // PASS 1: Strictly fresh matches — PRE-MATCH first, early Set 1 LIVE only as fallback
            val preMatchFresh = pool
                .filter { !it.rawMatch.isLive && it.rawMatch.id !in usedMatchIds }
                .mapNotNull { m -> bestMarketFor(m)?.let { m to it } }
                .sortedByDescending { (m, e) ->
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, "${m.rawMatch.circuito} ${m.rawMatch.torneio}")
                    (e.trueProbability * 1.45 + (m.sentiment.score / 100.0) * 0.32 + e.edge * 0.90 + pop) *
                        adaptiveProfile.leagueReliabilityFor(m.rawMatch.torneio)
                }
            val liveFresh = pool
                .filter { it.rawMatch.isLive && it.rawMatch.id !in usedMatchIds }
                .mapNotNull { m -> bestMarketFor(m)?.let { m to it } }
                .sortedByDescending { (m, e) ->
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, "${m.rawMatch.circuito} ${m.rawMatch.torneio}")
                    (e.trueProbability * 1.45 + (m.sentiment.score / 100.0) * 0.32 + e.edge * 0.90 + pop) *
                        adaptiveProfile.leagueReliabilityFor(m.rawMatch.torneio)
                }
            for ((m, e) in (preMatchFresh + liveFresh)) {
                if (chosen.size >= 2) break
                if (m.rawMatch.id in slipIds) continue
                chosen.add(e)
                slipIds.add(m.rawMatch.id)
            }

            // PASS 2: Quiet-day fallback (different market only, max 2 uses/match)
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

        val anchorTennis = setOf(TennisMarketType.P1_ML, TennisMarketType.P2_ML, TennisMarketType.P1_WIN_A_SET, TennisMarketType.P2_WIN_A_SET)
        val setAndGames = setOf(TennisMarketType.P1_SET1, TennisMarketType.P2_SET1, TennisMarketType.GAMES_SAFE_OVER, TennisMarketType.P1_WIN_A_SET, TennisMarketType.P2_WIN_A_SET)
        val allSafeTennis = anchorTennis + setAndGames

        data class TnBlueprint(val type: BetSlipType, val title: String, val subtitle: String, val legs: List<TennisMarketEvaluation>)
        val specs = listOf(
            Triple(BetSlipType.VALUE_EV, "Boletim 1 • Dupla Favoritos ATP/WTA" to "2 encontros exclusivos de máxima probabilidade (sem handicaps)", anchorTennis to (0.72 + probBoost)),
            Triple(BetSlipType.SOLID_BASE, "Boletim 2 • Dupla Ganha ≥1 Set & Jogos" to "2 novos encontros em mercados seguros sem repetição", setAndGames to (0.69 + probBoost)),
            Triple(BetSlipType.ALL_IN_LEVERAGE, "Boletim 3 • Dupla Consenso Serviço" to "2 novos encontros alinhados com serviço e superfície", allSafeTennis to (0.67 + probBoost)),
            Triple(BetSlipType.PRECISION_4, "Boletim 4 • Dupla 1.º Set & Vencedores" to "2 novos encontros com forte vantagem estatística", allSafeTennis to (0.66 + probBoost)),
            Triple(BetSlipType.VALUE_5, "Boletim 5 • Dupla Valor +EV Ténis" to "2 novos encontros com edge positivo e risco controlado", allSafeTennis to (0.64 + probBoost)),
            Triple(BetSlipType.OPPORTUNITY_6, "Boletim 6 • Dupla Oportunidade Ténis" to "2 encontros independentes para diversificar os Greens", allSafeTennis to (0.62 + probBoost))
        )

        val blueprints = mutableListOf<TnBlueprint>()
        specs.forEachIndexed { idx, (type, texts, cfg) ->
            val legs = pickDistinctTennisLegs(
                preferredMarkets = cfg.first,
                minProb = cfg.second.coerceIn(0.60, 0.78),
                allowSecondaryMarketOnQuietDay = idx > 0
            )
            if (legs.size >= 2 || (idx == 0 && legs.isNotEmpty())) {
                blueprints.add(TnBlueprint(type, texts.first, texts.second, legs))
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
            title = "Boletim 1 • Favoritos ATP/WTA",
            subtitle = "Sem encontros elegíveis neste ciclo",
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

        val mcPortfolio = runSetBySetMonteCarlo(
            matches = analyses,
            slips = portfolioSlips,
            stakeMode = stakeMode,
            protectedBankroll = alloc.protectedCash
        )

        return TennisAnalysisBundle(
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

    private fun createSlip(
        type: BetSlipType,
        title: String,
        subtitle: String,
        selections: List<TennisMarketEvaluation>,
        stake: Double,
        stakeMode: StakeMode,
        isFullLeverageVariant: Boolean = false
    ): TennisSlip {
        val combinedOdd = selections.fold(1.0) { acc, leg -> acc * leg.odd }
        val combinedProb = selections.fold(1.0) { acc, leg -> acc * leg.trueProbability }
        val grossReturn = if (stakeMode == StakeMode.FREEBET) {
            stake * max(0.0, combinedOdd - 1.0)
        } else {
            stake * combinedOdd
        }
        val netProfitIfWin = stake * max(0.0, combinedOdd - 1.0)
        val ev = if (stakeMode == StakeMode.FREEBET) {
            combinedProb * netProfitIfWin
        } else {
            (combinedProb * netProfitIfWin) - ((1.0 - combinedProb) * stake)
        }
        val impliedProb = if (combinedOdd > 0.0) 1.0 / combinedOdd else 0.0
        val edgePct = (combinedProb - impliedProb) * 100.0

        return TennisSlip(
            type = type,
            title = title,
            subtitle = subtitle,
            selections = selections,
            combinedOdd = round2(combinedOdd),
            combinedTrueProb = combinedProb,
            stake = round2(stake),
            stakeMode = stakeMode,
            potentialGrossReturn = round2(grossReturn),
            potentialNetProfit = round2(netProfitIfWin),
            expectedValue = round2(ev),
            edgePercent = edgePct,
            isFullLeverageVariant = isFullLeverageVariant
        )
    }

    fun runSetBySetMonteCarlo(
        matches: List<TennisMatchAnalysis>,
        slips: List<TennisSlip>,
        stakeMode: StakeMode,
        protectedBankroll: Double,
        iterations: Int = MONTE_CARLO_ITERATIONS,
        seed: Long = 20261119L
    ): MonteCarloReport {
        val rng = Random(seed)
        val totalRisked = slips.sumOf { it.stake }
        val matchIndexById = matches.withIndex().associate { it.value.rawMatch.id to it.index }

        val setCdfs = Array(matches.size) { idx ->
            val raw = matches[idx].rawMatch
            val summary = computeExactSetDistribution(raw.serveHoldProb1, raw.serveHoldProb2)
            val outs = summary.outcomes
            val cdf = DoubleArray(outs.size)
            var acc = 0.0
            for (i in outs.indices) {
                acc += outs[i].probability
                cdf[i] = acc
            }
            if (cdf.isNotEmpty()) cdf[cdf.lastIndex] = 1.0
            outs to cdf
        }
        val bestOfArr = IntArray(matches.size) { if (matches[it].rawMatch.bestOfSets == 5) 5 else 3 }

        val slipLegs = slips.map { slip ->
            slip.selections.mapNotNull { leg ->
                val mIdx = matchIndexById[leg.matchId] ?: return@mapNotNull null
                Triple(mIdx, leg.market, leg.numericLine)
            }
        }

        val p1SetsArr = IntArray(matches.size)
        val p2SetsArr = IntArray(matches.size)
        val p1Set1WonArr = BooleanArray(matches.size)
        val totalGamesArr = IntArray(matches.size)
        val diffP1Arr = IntArray(matches.size)
        val hasTbArr = BooleanArray(matches.size)

        var atLeastOneWins = 0
        var majorityWins = 0
        var slip1Wins = 0
        var slip2Wins = 0
        var slip3Wins = 0
        var allThreeWins = 0
        var sumNetReturn = 0.0
        val slipCount = slips.size.coerceAtLeast(1)
        val majorityThreshold = ((slipCount + 1) / 2).coerceAtLeast(1)
        val winBuckets = IntArray(slipCount + 1)
        val sampleReturns = DoubleArray(iterations)

        for (iter in 0 until iterations) {
            for (m in matches.indices) {
                val (outs, cdf) = setCdfs[m]
                val needed = (bestOfArr[m] / 2) + 1
                var s1 = 0
                var s2 = 0
                var totG = 0
                var diffG = 0
                var tb = false
                var setNum = 0

                while (s1 < needed && s2 < needed) {
                    val u = rng.nextDouble()
                    var picked = outs.last()
                    for (k in cdf.indices) {
                        if (u <= cdf[k]) {
                            picked = outs[k]
                            break
                        }
                    }
                    if (setNum == 0) {
                        p1Set1WonArr[m] = picked.p1Won
                    }
                    if (picked.p1Won) s1++ else s2++
                    totG += picked.totalGames
                    diffG += picked.diffP1
                    if (picked.isTiebreak) tb = true
                    setNum++
                }

                p1SetsArr[m] = s1
                p2SetsArr[m] = s2
                totalGamesArr[m] = totG
                diffP1Arr[m] = diffG
                hasTbArr[m] = tb
            }

            var wonCount = 0
            var netIter = if (stakeMode == StakeMode.FREEBET) 0.0 else -totalRisked
            for (s in slips.indices) {
                val legs = slipLegs[s]
                if (legs.isEmpty()) continue
                var allWon = true
                for ((mIdx, market, line) in legs) {
                    val won = evaluateSimulatedLeg(
                        market = market,
                        line = line,
                        s1 = p1SetsArr[mIdx],
                        s2 = p2SetsArr[mIdx],
                        p1Set1Won = p1Set1WonArr[mIdx],
                        totG = totalGamesArr[mIdx],
                        diffP1 = diffP1Arr[mIdx],
                        hasTb = hasTbArr[mIdx],
                        bestOf = bestOfArr[mIdx]
                    )
                    if (!won) {
                        allWon = false
                        break
                    }
                }
                if (allWon) {
                    wonCount++
                    if (s == 0) slip1Wins++
                    if (s == 1) slip2Wins++
                    if (s == 2) slip3Wins++
                    netIter += slips[s].potentialGrossReturn
                }
            }

            if (wonCount >= 1) atLeastOneWins++
            if (wonCount >= majorityThreshold) majorityWins++
            if (wonCount == slips.size) allThreeWins++
            winBuckets[min(wonCount, slipCount)]++
            sumNetReturn += netIter
            sampleReturns[iter] = netIter
        }

        val totalBankroll = (totalRisked + protectedBankroll).coerceAtLeast(totalRisked.coerceAtLeast(1.0))
        val dailyTarget10Eur = totalBankroll * 0.10
        val avgWinPayout = slips.map { it.potentialGrossReturn }.average().coerceAtLeast(0.01)
        val winsNeededForTarget10 = if (stakeMode == StakeMode.FREEBET) {
            kotlin.math.ceil(dailyTarget10Eur / avgWinPayout).toInt().coerceIn(1, slipCount)
        } else {
            kotlin.math.ceil((totalRisked + dailyTarget10Eur) / avgWinPayout).toInt().coerceIn(1, slipCount)
        }
        val positiveDays = sampleReturns.count { it > 0.005 }
        val target10Days = sampleReturns.count { it >= dailyTarget10Eur - 1e-6 }

        sampleReturns.sort()
        val p95Index = ((iterations - 1) * 0.95).toInt().coerceIn(0, iterations - 1)
        val expectedNet = sumNetReturn / iterations.toDouble()
        val roiPct = if (totalRisked > 0.0) (expectedNet / totalRisked) * 100.0 else 0.0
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
            bankrollProtectedAmount = round2(protectedBankroll),
            totalDeployedStake = round2(totalRisked),
            histogramLabels = labels,
            histogramFrequencies = winBuckets.map { it.toFloat() / iterations.toFloat() },
            slipCount = slipCount,
            probMajorityWin = majorityWins.toDouble() / iterations,
            probPositiveDay = positiveDays.toDouble() / iterations,
            probDailyTarget10 = target10Days.toDouble() / iterations,
            winsNeededForTarget10 = winsNeededForTarget10
        )
    }

    private fun evaluateSimulatedLeg(
        market: TennisMarketType,
        line: Double,
        s1: Int,
        s2: Int,
        p1Set1Won: Boolean,
        totG: Int,
        diffP1: Int,
        hasTb: Boolean,
        bestOf: Int
    ): Boolean {
        return when (market) {
            TennisMarketType.P1_ML -> s1 > s2
            TennisMarketType.P2_ML -> s2 > s1
            TennisMarketType.P1_WIN_A_SET -> s1 >= 1
            TennisMarketType.P2_WIN_A_SET -> s2 >= 1
            TennisMarketType.P1_SET1 -> p1Set1Won
            TennisMarketType.P2_SET1 -> !p1Set1Won
            TennisMarketType.P1_STRAIGHT_SETS -> s1 > s2 && s2 == 0
            TennisMarketType.P2_STRAIGHT_SETS -> s2 > s1 && s1 == 0
            TennisMarketType.GAMES_SAFE_OVER,
            TennisMarketType.GAMES_OVER -> totG.toDouble() > line
            TennisMarketType.GAMES_UNDER -> totG.toDouble() < line
            TennisMarketType.P1_GAME_HANDICAP -> diffP1.toDouble() + line > 0.0
            TennisMarketType.P2_GAME_HANDICAP -> (-diffP1).toDouble() + line > 0.0
            TennisMarketType.OVER_SETS -> if (bestOf == 5) (s1 + s2) >= 4 else (s1 + s2) >= 3
            TennisMarketType.TIEBREAK_YES -> hasTb
        }
    }

    internal fun shortSurname(fullName: String): String {
        val parts = fullName.trim().split(" ").filter { it.isNotBlank() }
        val last = parts.lastOrNull() ?: fullName.trim()
        return if (last.length > 11) last.take(10) + "…" else last
    }

    fun roundHalf(value: Double): Double = round(value - 0.5) + 0.5

    private fun formatHalf(v: Double): String = String.format(Locale.US, "%.1f", v)
    private fun round1(v: Double): Double = round(v * 10.0) / 10.0
    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
}
