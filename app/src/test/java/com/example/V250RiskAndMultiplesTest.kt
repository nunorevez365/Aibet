package com.example

import com.example.quant.BasketballQuantEngine
import com.example.quant.BetclicMatchFinderHelper
import com.example.quant.CrossSportMultiplesEngine
import com.example.quant.CrossSportSlipType
import com.example.quant.QuantEngine
import com.example.quant.RawBasketballMatchData
import com.example.quant.RawTennisMatchData
import com.example.quant.SportMode
import com.example.quant.StakeMode
import com.example.quant.TennisQuantEngine
import com.example.quant.TennisSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V250RiskAndMultiplesTest {

    @Test
    fun realBankrollDefault3PercentRisk_andCustomPresets_computeExactStakes() {
        val defaultAlloc = QuantEngine.computeStakeAllocation(StakeMode.REAL_BANKROLL, 100.0)
        assertEquals(3.0, defaultAlloc.slip1Stake, 1e-6)
        assertEquals(3.0, defaultAlloc.slip2Stake, 1e-6)
        assertEquals(3.0, defaultAlloc.slip3Stake, 1e-6)
        assertEquals(91.0, defaultAlloc.protectedCash, 1e-6)

        val risk5 = QuantEngine.computeStakeAllocation(StakeMode.REAL_BANKROLL, 100.0, 5.0)
        assertEquals(5.0, risk5.slip1Stake, 1e-6)
        assertEquals(85.0, risk5.protectedCash, 1e-6)

        val risk10 = QuantEngine.computeStakeAllocation(StakeMode.REAL_BANKROLL, 100.0, 10.0)
        assertEquals(10.0, risk10.slip1Stake, 1e-6)
        assertEquals(70.0, risk10.protectedCash, 1e-6)

        assertEquals(1.5, QuantEngine.computeSingleBetStake(StakeMode.REAL_BANKROLL, 50.0, 3.0), 1e-6)

        val freebet = QuantEngine.computeStakeAllocation(StakeMode.FREEBET, 5.0)
        assertEquals(2.0, freebet.slip1Stake, 1e-6)
        assertEquals(2.0, freebet.slip2Stake, 1e-6)
        assertEquals(1.0, freebet.slip3Stake, 1e-6)
        assertEquals(0.0, freebet.protectedCash, 1e-6)
    }

    @Test
    fun betclicMatchFinder_extractsCleanKeywordsAndMajorLeagueBonuses() {
        assertEquals(
            "Benfica",
            BetclicMatchFinderHelper.extractSearchKeyword("SL Benfica vs FC Porto", SportMode.FOOTBALL)
        )
        assertEquals(
            "Lakers",
            BetclicMatchFinderHelper.extractSearchKeyword("Los Angeles Lakers vs Denver Nuggets", SportMode.BASKETBALL)
        )
        assertEquals(
            "Alcaraz",
            BetclicMatchFinderHelper.extractSearchKeyword("Carlos Alcaraz vs Taylor Fritz", SportMode.TENNIS)
        )
        assertTrue(BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.FOOTBALL, "Liga Portugal") > 0.0)
        assertTrue(BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, "NBA") > 0.0)
        assertTrue(BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, "ATP Masters 1000") > 0.0)

        val path = BetclicMatchFinderHelper.formatBetclicPath(
            sport = SportMode.BASKETBALL,
            competition = "NBA",
            kickoffWet = "2026-12-02 23:30 WET",
            marketLabel = "Mais de 218.5 Pontos",
            isEn = false
        )
        assertTrue(path.contains("Basquetebol") && path.contains("NBA") && path.contains("23:30"))
    }

    @Test
    fun crossSportEngine_buildsAllThreeBasketAndTennisExtraMultiplesWithRiskStake() {
        val bkMatches = listOf(
            RawBasketballMatchData(
                id = "bk1", dataHoraWet = "2026-12-02 23:00 WET", competicao = "NBA",
                equipaCasa = "Boston Celtics", equipaFora = "Miami Heat",
                expectedPtsHome = 119.5, expectedPtsAway = 109.5, paceNotes = "Ritmo forte",
                homeWinRate = 0.74, awayWinRate = 0.54, isNbaFormat = true,
                totalLine = 224.5, homeSpreadLine = -6.5, q1TotalLine = 56.5, htTotalLine = 113.5,
                homeTeamTotalLine = 116.5, altSafeTotalLine = 218.5,
                oddHomeMl = 1.42, oddAwayMl = 2.85, oddHomeSpread = 1.90, oddAwaySpread = 1.88,
                oddTotalOver = 1.90, oddTotalUnder = 1.88, oddQ1Over = 1.88, oddQ1Under = 1.88,
                oddHtOver = 1.87, oddHomeTeamOver = 1.88, oddAltSafeOver = 1.42
            ),
            RawBasketballMatchData(
                id = "bk2", dataHoraWet = "2026-12-02 23:30 WET", competicao = "NBA",
                equipaCasa = "Los Angeles Lakers", equipaFora = "Denver Nuggets",
                expectedPtsHome = 116.0, expectedPtsAway = 117.5, paceNotes = "Ritmo alto",
                homeWinRate = 0.58, awayWinRate = 0.64, isNbaFormat = true,
                totalLine = 228.5, homeSpreadLine = 1.5, q1TotalLine = 57.5, htTotalLine = 115.5,
                homeTeamTotalLine = 113.5, altSafeTotalLine = 222.5,
                oddHomeMl = 2.02, oddAwayMl = 1.82, oddHomeSpread = 1.88, oddAwaySpread = 1.90,
                oddTotalOver = 1.88, oddTotalUnder = 1.88, oddQ1Over = 1.87, oddQ1Under = 1.87,
                oddHtOver = 1.87, oddHomeTeamOver = 1.86, oddAltSafeOver = 1.40
            ),
            RawBasketballMatchData(
                id = "bk3", dataHoraWet = "2026-12-02 20:00 WET", competicao = "EuroLeague",
                equipaCasa = "Real Madrid", equipaFora = "Olympiacos",
                expectedPtsHome = 87.5, expectedPtsAway = 80.5, paceNotes = "Sólido",
                homeWinRate = 0.72, awayWinRate = 0.62, isNbaFormat = false,
                totalLine = 164.5, homeSpreadLine = -4.5, q1TotalLine = 41.5, htTotalLine = 82.5,
                homeTeamTotalLine = 84.5, altSafeTotalLine = 158.5,
                oddHomeMl = 1.55, oddAwayMl = 2.45, oddHomeSpread = 1.90, oddAwaySpread = 1.88,
                oddTotalOver = 1.88, oddTotalUnder = 1.88, oddQ1Over = 1.87, oddQ1Under = 1.87,
                oddHtOver = 1.87, oddHomeTeamOver = 1.86, oddAltSafeOver = 1.40
            )
        ).map { BasketballQuantEngine.analyzeMatch(it) }

        val tnMatches = listOf(
            RawTennisMatchData(
                id = "tn1", dataHoraWet = "2026-12-02 15:00 WET", torneio = "ATP Masters 1000",
                ronda = "Quartos de Final", circuito = "ATP", superficie = TennisSurface.HARD,
                bestOfSets = 3, jogador1 = "Carlos Alcaraz", jogador2 = "Taylor Fritz",
                ranking1 = 2, ranking2 = 10, serveHoldProb1 = 0.85, serveHoldProb2 = 0.80,
                surfaceNotes = "Hard rápido", totalGamesLine = 22.5, p1GameHandicapLine = -2.5,
                oddP1Ml = 1.38, oddP2Ml = 3.05, oddP1Set1 = 1.46, oddP2Set1 = 2.75,
                oddGamesOver = 1.88, oddGamesUnder = 1.88, oddP1GameHc = 1.88, oddP2GameHc = 1.88,
                oddP1StraightSets = 1.95, oddOverSets = 2.35, oddTiebreakYes = 1.95
            ),
            RawTennisMatchData(
                id = "tn2", dataHoraWet = "2026-12-02 16:30 WET", torneio = "ATP Masters 1000",
                ronda = "Quartos de Final", circuito = "ATP", superficie = TennisSurface.INDOOR,
                bestOfSets = 3, jogador1 = "Jannik Sinner", jogador2 = "Andrey Rublev",
                ranking1 = 1, ranking2 = 8, serveHoldProb1 = 0.88, serveHoldProb2 = 0.78,
                surfaceNotes = "Indoor dominante", totalGamesLine = 21.5, p1GameHandicapLine = -3.5,
                oddP1Ml = 1.28, oddP2Ml = 3.65, oddP1Set1 = 1.35, oddP2Set1 = 3.15,
                oddGamesOver = 1.90, oddGamesUnder = 1.88, oddP1GameHc = 1.88, oddP2GameHc = 1.88,
                oddP1StraightSets = 1.72, oddOverSets = 2.55, oddTiebreakYes = 2.20
            ),
            RawTennisMatchData(
                id = "tn3", dataHoraWet = "2026-12-02 18:00 WET", torneio = "WTA 1000",
                ronda = "Meia-Final", circuito = "WTA", superficie = TennisSurface.HARD,
                bestOfSets = 3, jogador1 = "Iga Swiatek", jogador2 = "Jessica Pegula",
                ranking1 = 1, ranking2 = 6, serveHoldProb1 = 0.76, serveHoldProb2 = 0.69,
                surfaceNotes = "Consistência", totalGamesLine = 21.5, p1GameHandicapLine = -3.5,
                oddP1Ml = 1.40, oddP2Ml = 2.95, oddP1Set1 = 1.48, oddP2Set1 = 2.65,
                oddGamesOver = 1.86, oddGamesUnder = 1.92, oddP1GameHc = 1.88, oddP2GameHc = 1.88,
                oddP1StraightSets = 2.00, oddOverSets = 2.35, oddTiebreakYes = 2.55
            )
        ).map { TennisQuantEngine.analyzeMatch(it) }

        val extras = CrossSportMultiplesEngine.buildExtraMultiples(
            basketballMatches = bkMatches,
            tennisMatches = tnMatches,
            stakeMode = StakeMode.REAL_BANKROLL,
            totalBudget = 100.0,
            riskPercentPerBet = 3.0
        )

        assertEquals(3, extras.size)
        assertEquals(CrossSportSlipType.BASKET_SAFE, extras[0].type)
        assertEquals(CrossSportSlipType.TENNIS_ELITE, extras[1].type)
        assertEquals(CrossSportSlipType.BASKET_TENNIS_COMBO, extras[2].type)
        extras.forEach { slip ->
            assertEquals(3.0, slip.stake, 1e-6)
            assertTrue(slip.selections.size >= 2)
            assertTrue(slip.combinedOdd > 1.20)
            assertTrue(slip.combinedTrueProb in 0.05..0.99)
        }
        assertTrue(
            extras[2].selections.any { it.sport == SportMode.BASKETBALL } &&
                extras[2].selections.any { it.sport == SportMode.TENNIS }
        )
    }
}
