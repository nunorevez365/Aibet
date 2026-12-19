package com.example

import com.example.data.BetSlipEntity
import com.example.data.EspnLiveDataSource
import com.example.quant.AdaptiveQuantCalibrator
import com.example.quant.BasketballFetchResult
import com.example.quant.BasketballQuantEngine
import com.example.quant.BetStatus
import com.example.quant.BetclicMatchFinderHelper
import com.example.quant.CrossSportMultiplesEngine
import com.example.quant.CrossSportSlipType
import com.example.quant.DailyTargetEngine
import com.example.quant.DailyTargetStatus
import com.example.quant.GroundedFetchResult
import com.example.quant.MarketType
import com.example.quant.QuantEngine
import com.example.quant.RawBasketballMatchData
import com.example.quant.RawMatchData
import com.example.quant.RawTennisMatchData
import com.example.quant.SportMode
import com.example.quant.StakeMode
import com.example.quant.TemporalCycle
import com.example.quant.TemporalCycleInfo
import com.example.quant.TennisFetchResult
import com.example.quant.TennisQuantEngine
import com.example.quant.TennisSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V250RiskAndMultiplesTest {

    private fun testCycle() = TemporalCycleInfo(
        cycle = TemporalCycle.CYCLE_B_WEEKEND,
        currentTimeWet = "2026-12-19 10:00 WET",
        timezoneLabel = "Europe/Lisbon",
        startDateIso = "2026-12-19",
        endDateIso = "2026-12-19",
        exactDatesIso = listOf("2026-12-19")
    )

    private fun buildFootballPool(count: Int): List<RawMatchData> {
        val leagues = listOf("Liga Portugal", "Premier League", "Bundesliga", "LaLiga", "Serie A", "Ligue 1")
        return (1..count).map { i ->
            RawMatchData(
                id = "fb_$i",
                dataHoraWet = "2026-12-19 ${14 + (i % 8)}:00 WET",
                competicao = leagues[(i - 1) % leagues.size],
                equipaCasa = "Home Club $i",
                equipaFora = "Away Club $i",
                xgCasaEstimado = 2.15 + (i % 4) * 0.14,
                xgForaEstimado = 0.65 + (i % 3) * 0.08,
                lesoesChave = "Sem baixas",
                eloCasaEstimado = 1860.0 + (i % 5) * 18.0,
                eloForaEstimado = 1540.0 + (i % 4) * 15.0,
                odd1 = 1.28 + (i % 4) * 0.05,
                oddX = 5.10,
                odd2 = 8.90,
                oddOver25 = 1.62 + (i % 3) * 0.05,
                oddUnder35 = 1.46 + (i % 3) * 0.04,
                oddBtts = 2.10,
                marketSentimentScore = 78 + (i % 7)
            )
        }
    }

    @Test
    fun realBankrollDefault10EurAnd5PercentRisk_and6SlipPortfolioAllocation_computeExactStakes() {
        assertEquals(10.0, QuantEngine.DEFAULT_BANKROLL_EUR, 1e-6)
        assertEquals(5.0, QuantEngine.DEFAULT_RISK_PERCENT_PER_BET, 1e-6)

        val portfolio6 = QuantEngine.computePortfolioStakeAllocation(
            stakeMode = StakeMode.REAL_BANKROLL,
            totalBudget = QuantEngine.DEFAULT_BANKROLL_EUR,
            riskPercentPerBet = QuantEngine.DEFAULT_RISK_PERCENT_PER_BET,
            slipCount = 6
        )
        assertEquals(6, portfolio6.perSlipStakes.size)
        assertEquals(0.50, portfolio6.perSlipStake, 1e-6)
        assertEquals(3.00, portfolio6.totalDeployed, 1e-6)
        assertEquals(7.00, portfolio6.protectedCash, 1e-6)
        portfolio6.perSlipStakes.forEach { assertEquals(0.50, it, 1e-6) }

        val risk3Portfolio = QuantEngine.computePortfolioStakeAllocation(
            stakeMode = StakeMode.REAL_BANKROLL,
            totalBudget = 100.0,
            riskPercentPerBet = 3.0,
            slipCount = 6
        )
        assertEquals(3.0, risk3Portfolio.perSlipStake, 1e-6)
        assertEquals(18.0, risk3Portfolio.totalDeployed, 1e-6)
        assertEquals(82.0, risk3Portfolio.protectedCash, 1e-6)

        val freebetPortfolio = QuantEngine.computePortfolioStakeAllocation(
            stakeMode = StakeMode.FREEBET,
            totalBudget = 6.0,
            riskPercentPerBet = 5.0,
            slipCount = 6
        )
        assertEquals(6.0, freebetPortfolio.totalDeployed, 1e-6)
        assertEquals(0.0, freebetPortfolio.protectedCash, 1e-6)

        assertEquals(0.50, QuantEngine.computeSingleBetStake(StakeMode.REAL_BANKROLL, 10.0, 5.0), 1e-6)
        assertEquals(1.50, QuantEngine.computeSingleBetStake(StakeMode.REAL_BANKROLL, 50.0, 3.0), 1e-6)
    }

    @Test
    fun footballPortfolio_generates6CompletelyDistinctZeroRepeatSlipsWithHighHitRate() {
        val sampleMatches = buildFootballPool(14) + RawMatchData(
            id = "fb_obscure",
            dataHoraWet = "2026-12-19 18:00 WET",
            competicao = "NCAA Women's Soccer",
            equipaCasa = "College A",
            equipaFora = "College B",
            xgCasaEstimado = 2.95,
            xgForaEstimado = 0.35,
            lesoesChave = "Sem baixas",
            eloCasaEstimado = 1850.0,
            eloForaEstimado = 1350.0,
            odd1 = 1.24,
            oddX = 5.80,
            odd2 = 11.0,
            oddOver25 = 1.50,
            oddUnder35 = 1.60,
            oddBtts = 2.35,
            marketSentimentScore = 90
        )

        val bundle = QuantEngine.buildAnalysisBundle(
            fetchResult = GroundedFetchResult(
                cycleInfo = testCycle(),
                matches = sampleMatches,
                sources = emptyList(),
                searchQueries = emptyList(),
                modelSummaryNote = "Unit test 6-slip portfolio"
            ),
            stakeMode = StakeMode.REAL_BANKROLL,
            totalBudget = QuantEngine.DEFAULT_BANKROLL_EUR,
            riskPercentPerBet = QuantEngine.DEFAULT_RISK_PERCENT_PER_BET
        )

        assertEquals("Must generate 6 independent slips", 6, bundle.slips.size)
        assertEquals("Zero matches should repeat when 14 verified matches exist", 0, bundle.repeatedMatchCount)
        assertEquals("12 unique matches across 6 doubles", 12, bundle.uniqueMatchCount)

        val allLegMatchIds = bundle.slips.flatMap { slip -> slip.selections.map { it.matchId } }
        assertEquals("Every single leg across all 6 slips must come from a distinct match", allLegMatchIds.size, allLegMatchIds.toSet().size)
        assertFalse("Obscure non-bookie league must not enter verified slips", "fb_obscure" in allLegMatchIds)

        // Verify a single match upset can fail AT MOST 1 slip out of 6
        allLegMatchIds.toSet().forEach { upsetMatchId ->
            val affectedSlips = bundle.slips.count { slip -> slip.selections.any { it.matchId == upsetMatchId } }
            assertEquals("One upset must affect at most 1 slip", 1, affectedSlips)
        }

        // Verify exact 10 EUR / 5% risk allocation across all 6 slips (0.50 * 6 = 3.00 deployed, 7.00 reserve)
        bundle.slips.forEach { slip ->
            assertEquals(2, slip.selections.size)
            assertEquals(0.50, slip.stake, 1e-6)
            assertTrue("Each slip must have strong combined probability (> 0.35)", slip.combinedTrueProb > 0.35)
        }
        val totalDeployed = bundle.slips.sumOf { it.stake }
        assertEquals(3.00, totalDeployed, 1e-6)
        assertEquals(7.00, bundle.totalBudget - totalDeployed, 1e-6)
        assertEquals(6, bundle.monteCarloBase.slipCount)
        assertTrue(bundle.monteCarloBase.probAtLeastOneWin > 0.85)
        assertTrue("Simulated P(Positive Day) must be valid", bundle.monteCarloBase.probPositiveDay in 0.0..1.0)
        assertTrue("Simulated P(>=+10% Target) must be valid", bundle.monteCarloBase.probDailyTarget10 in 0.0..1.0)
        assertTrue("Sweet-spot calibration must allow hitting +10% net with <= 4/6 wins", bundle.monteCarloBase.winsNeededForTarget10 in 3..4)
    }

    @Test
    fun dailyTargetEngine_tracksRealNetWinsMinusLossesAndEnforcesStopWinAndStopLoss() {
        val todayIso = "2026-12-19"
        val now = System.currentTimeMillis()
        fun slip(id: Long, status: BetStatus, odd: Double, stake: Double, netProfit: Double) = BetSlipEntity(
            id = id,
            createdAtMillis = now,
            cycleLabel = "CICLO A • $todayIso",
            slipCategory = "VALUE_EV",
            title = "Boletim $id",
            selectionsSummary = "A vs B",
            combinedOdd = odd,
            stake = stake,
            isFreebet = false,
            expectedValue = 0.05,
            trueProbability = 0.55,
            status = status.dbValue,
            netProfit = netProfit
        )

        // 4 wins @2.10 (+0.55€ each = +2.20€) and 2 losses (-0.50€ each = -1.00€) => +1.20€ net (+12% on 10€) => STOP-WIN!
        val winningDay = listOf(
            slip(1, BetStatus.WON, 2.10, 0.50, 0.55),
            slip(2, BetStatus.WON, 2.10, 0.50, 0.55),
            slip(3, BetStatus.WON, 2.10, 0.50, 0.55),
            slip(4, BetStatus.WON, 2.10, 0.50, 0.55),
            slip(5, BetStatus.LOST, 2.10, 0.50, -0.50),
            slip(6, BetStatus.LOST, 2.10, 0.50, -0.50)
        )
        val winReport = DailyTargetEngine.evaluateToday(winningDay, bankrollEur = 10.0, todayIsoOverride = todayIso)
        assertEquals(2.20, winReport.todayWonProfitEur, 1e-6)
        assertEquals(1.00, winReport.todayLostAmountEur, 1e-6)
        assertEquals(1.20, winReport.todayNetProfitEur, 1e-6)
        assertEquals(12.0, winReport.todayNetPercent, 1e-6)
        assertEquals(0.0, winReport.remainingToTargetEur, 1e-6)
        assertEquals(DailyTargetStatus.TARGET_REACHED, winReport.status)

        // 3 losses (-1.50€ = -15% on 10€) => STOP-LOSS!
        val stopLossDay = listOf(
            slip(10, BetStatus.LOST, 2.10, 0.50, -0.50),
            slip(11, BetStatus.LOST, 2.10, 0.50, -0.50),
            slip(12, BetStatus.LOST, 2.10, 0.50, -0.50)
        )
        val stopReport = DailyTargetEngine.evaluateToday(stopLossDay, bankrollEur = 10.0, todayIsoOverride = todayIso)
        assertEquals(-1.50, stopReport.todayNetProfitEur, 1e-6)
        assertEquals(DailyTargetStatus.STOP_LOSS_HIT, stopReport.status)

        // 1 win (+0.55€) and 2 losses (-1.00€) => -0.45€ net => IN_PROGRESS_RECOVERY
        val recoveryDay = listOf(
            slip(20, BetStatus.WON, 2.10, 0.50, 0.55),
            slip(21, BetStatus.LOST, 2.10, 0.50, -0.50),
            slip(22, BetStatus.LOST, 2.10, 0.50, -0.50)
        )
        val recReport = DailyTargetEngine.evaluateToday(recoveryDay, bankrollEur = 10.0, todayIsoOverride = todayIso)
        assertEquals(-0.45, recReport.todayNetProfitEur, 1e-6)
        assertEquals(1.45, recReport.remainingToTargetEur, 1e-6)
        assertEquals(DailyTargetStatus.IN_PROGRESS_RECOVERY, recReport.status)
    }

    @Test
    fun adaptiveCalibrator_blocksColdMarketFamilyAndLowersRiskOddsInAutoDefense() {
        val now = System.currentTimeMillis()
        val coldHistory = listOf(
            BetSlipEntity(
                id = 1,
                createdAtMillis = now - 5_000L,
                cycleLabel = "CICLO A",
                slipCategory = "VALUE_EV",
                title = "Boletim 1",
                selectionsSummary = "Home Club 1 vs Away Club 1: Vitória Casa (1) @1.55 | Home Club 2 vs Away Club 2: Vitória Casa (1) @1.55",
                combinedOdd = 2.40,
                stake = 0.50,
                isFreebet = false,
                expectedValue = 0.15,
                trueProbability = 0.48,
                status = BetStatus.LOST.dbValue,
                netProfit = -0.50
            ),
            BetSlipEntity(
                id = 2,
                createdAtMillis = now - 4_000L,
                cycleLabel = "CICLO A",
                slipCategory = "SOLID_BASE",
                title = "Boletim 2",
                selectionsSummary = "Home Club 3 vs Away Club 3: Vitória Casa (1) @1.52 | Home Club 4 vs Away Club 4: Vitória Casa (1) @1.55",
                combinedOdd = 2.35,
                stake = 0.50,
                isFreebet = false,
                expectedValue = 0.12,
                trueProbability = 0.50,
                status = BetStatus.LOST.dbValue,
                netProfit = -0.50
            ),
            BetSlipEntity(
                id = 3,
                createdAtMillis = now - 3_000L,
                cycleLabel = "CICLO A",
                slipCategory = "ALL_IN_LEVERAGE",
                title = "Boletim 3",
                selectionsSummary = "Home Club 5 vs Away Club 5: Vitória Casa (1) @1.60 | Home Club 6 vs Away Club 6: Vitória Casa (1) @1.56",
                combinedOdd = 2.50,
                stake = 0.50,
                isFreebet = false,
                expectedValue = 0.18,
                trueProbability = 0.45,
                status = BetStatus.LOST.dbValue,
                netProfit = -0.50
            )
        )

        val profile = AdaptiveQuantCalibrator.buildProfile(coldHistory, "10:00 WET")
        assertTrue("Cold streak must trigger AUTO-DEFESA", profile.modeBadge.contains("DEFESA"))
        assertTrue(
            "1X2 family must enter cooldown after 3 straight losses",
            profile.blockedMarketFamilies.contains(AdaptiveQuantCalibrator.FAMILY_FOOTBALL_1X2)
        )
        assertTrue(
            "AUTO-DEFESA must lower maxSelectionOdd to safer favorites (<= 1.75)",
            profile.maxSelectionOdd <= 1.75
        )
        assertTrue(
            "AUTO-DEFESA must allow safer low-odd anchors (<= 1.20)",
            profile.minOddMargin <= 1.20
        )

        val defensiveBundle = QuantEngine.buildAnalysisBundle(
            fetchResult = GroundedFetchResult(
                cycleInfo = testCycle(),
                matches = buildFootballPool(12),
                sources = emptyList(),
                searchQueries = emptyList(),
                modelSummaryNote = "Defensive recalibration test"
            ),
            stakeMode = StakeMode.REAL_BANKROLL,
            totalBudget = 10.0,
            adaptiveProfile = profile,
            riskPercentPerBet = 5.0
        )

        val allSelections = defensiveBundle.slips.flatMap { it.selections }
        assertTrue("Defensive portfolio must still build valid slips", defensiveBundle.slips.size == 6)
        assertFalse(
            "Blocked 1X2 market family must be actively avoided in favor of safer Double Chance / Goals markets",
            allSelections.any { it.market == MarketType.HOME_WIN || it.market == MarketType.AWAY_WIN }
        )
    }

    @Test
    fun basketballAndTennisEngines_generate6DiversifiedZeroRepeatSlips() {
        val bkMatches = (1..12).map { i ->
            RawBasketballMatchData(
                id = "bk_$i",
                dataHoraWet = "2026-12-19 23:00 WET",
                competicao = if (i <= 8) "NBA" else "EuroLeague",
                equipaCasa = "Basket Home $i",
                equipaFora = "Basket Away $i",
                expectedPtsHome = 117.5 + (i % 4),
                expectedPtsAway = 108.0 + (i % 3),
                paceNotes = "Ritmo forte",
                homeWinRate = 0.72,
                awayWinRate = 0.48,
                isNbaFormat = i <= 8,
                totalLine = 221.5,
                homeSpreadLine = -5.5,
                q1TotalLine = 55.5,
                htTotalLine = 111.5,
                homeTeamTotalLine = 114.5,
                altSafeTotalLine = 215.5,
                oddHomeMl = 1.40 + (i % 3) * 0.04,
                oddAwayMl = 2.90,
                oddHomeSpread = 1.90,
                oddAwaySpread = 1.88,
                oddTotalOver = 1.88,
                oddTotalUnder = 1.88,
                oddQ1Over = 1.87,
                oddQ1Under = 1.87,
                oddHtOver = 1.87,
                oddHomeTeamOver = 1.88,
                oddAltSafeOver = 1.38
            )
        }
        val bkBundle = BasketballQuantEngine.buildAnalysisBundle(
            fetchResult = BasketballFetchResult(
                cycleInfo = testCycle(),
                matches = bkMatches,
                sources = emptyList(),
                searchQueries = emptyList(),
                modelSummaryNote = "Basket 6-slip test"
            ),
            stakeMode = StakeMode.REAL_BANKROLL,
            totalBudget = 10.0,
            riskPercentPerBet = 5.0
        )
        assertEquals(6, bkBundle.slips.size)
        assertEquals(0, bkBundle.repeatedMatchCount)
        assertEquals(12, bkBundle.uniqueMatchCount)
        bkBundle.slips.forEach { assertEquals(0.50, it.stake, 1e-6) }

        val tnMatches = (1..12).map { i ->
            RawTennisMatchData(
                id = "tn_$i",
                dataHoraWet = "2026-12-19 15:00 WET",
                torneio = if (i <= 8) "ATP Masters 1000" else "WTA 1000",
                ronda = "Quartos de Final",
                circuito = if (i <= 8) "ATP" else "WTA",
                superficie = TennisSurface.HARD,
                bestOfSets = 3,
                jogador1 = "Player A$i",
                jogador2 = "Player B$i",
                ranking1 = i,
                ranking2 = 25 + i,
                serveHoldProb1 = 0.85,
                serveHoldProb2 = 0.76,
                surfaceNotes = "Hard rápido",
                totalGamesLine = 21.5,
                p1GameHandicapLine = -3.5,
                oddP1Ml = 1.34 + (i % 3) * 0.04,
                oddP2Ml = 3.20,
                oddP1Set1 = 1.44,
                oddP2Set1 = 2.75,
                oddGamesOver = 1.88,
                oddGamesUnder = 1.88,
                oddP1GameHc = 1.88,
                oddP2GameHc = 1.88,
                oddP1StraightSets = 1.92,
                oddOverSets = 2.40,
                oddTiebreakYes = 2.15
            )
        }
        val tnBundle = TennisQuantEngine.buildAnalysisBundle(
            fetchResult = TennisFetchResult(
                cycleInfo = testCycle(),
                matches = tnMatches,
                sources = emptyList(),
                searchQueries = emptyList(),
                modelSummaryNote = "Tennis 6-slip test"
            ),
            stakeMode = StakeMode.REAL_BANKROLL,
            totalBudget = 10.0,
            riskPercentPerBet = 5.0
        )
        assertEquals(6, tnBundle.slips.size)
        assertEquals(0, tnBundle.repeatedMatchCount)
        assertEquals(12, tnBundle.uniqueMatchCount)
        tnBundle.slips.forEach { assertEquals(0.50, it.stake, 1e-6) }
    }

    @Test
    fun betclicMatchFinder_extractsCleanKeywordsNormalizesAccentsAndVerifiesBookieLeagues() {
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

        assertEquals("sao paulo", BetclicMatchFinderHelper.normalizeSearchText("São Paulo"))
        assertEquals("atletico", BetclicMatchFinderHelper.normalizeSearchText("Atlético"))
        assertEquals("vitoria guimaraes", BetclicMatchFinderHelper.normalizeSearchText("Vitória Guimarães"))

        assertTrue(BetclicMatchFinderHelper.isBetclicBetanoPtVerified(SportMode.FOOTBALL, "Liga Portugal"))
        assertTrue(BetclicMatchFinderHelper.isBetclicBetanoPtVerified(SportMode.FOOTBALL, "UEFA Europa League"))
        assertTrue(BetclicMatchFinderHelper.isBetclicBetanoPtVerified(SportMode.BASKETBALL, "NBA"))
        assertTrue(BetclicMatchFinderHelper.isBetclicBetanoPtVerified(SportMode.TENNIS, "ATP Masters 1000"))

        assertTrue(BetclicMatchFinderHelper.isObscureNonBookieLeague("NCAA Women's Basketball"))
        assertTrue(BetclicMatchFinderHelper.isObscureNonBookieLeague("NBA G League"))
        assertTrue(BetclicMatchFinderHelper.isObscureNonBookieLeague("Premier League 2 U21 Reserves"))
        assertFalse(BetclicMatchFinderHelper.isBetclicBetanoPtVerified(SportMode.BASKETBALL, "NCAA Women's Basketball"))

        assertTrue(BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.FOOTBALL, "Liga Portugal") > 0.0)
        assertTrue(BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, "NBA") > 0.0)
        assertTrue(BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, "ATP Masters 1000") > 0.0)
        assertTrue(BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, "NCAA Women's Basketball") < 0.0)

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
    fun espnDateExpansion_includesPrevCurrentAndNextCompactDatesForTimezoneAlignment() {
        val expanded = EspnLiveDataSource().expandCompactDaysAround(listOf("2026-12-11"))
        assertEquals(listOf("20261210", "20261211", "20261212"), expanded)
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
            totalBudget = 10.0,
            riskPercentPerBet = 5.0
        )

        assertEquals(3, extras.size)
        assertEquals(CrossSportSlipType.BASKET_SAFE, extras[0].type)
        assertEquals(CrossSportSlipType.TENNIS_ELITE, extras[1].type)
        assertEquals(CrossSportSlipType.BASKET_TENNIS_COMBO, extras[2].type)
        extras.forEach { slip ->
            assertEquals(0.50, slip.stake, 1e-6)
            assertTrue(slip.selections.size in 2..3)
            assertTrue(slip.combinedOdd > 1.20)
            assertTrue(slip.combinedTrueProb in 0.15..0.99)
        }
        assertTrue(
            extras[2].selections.any { it.sport == SportMode.BASKETBALL } &&
                extras[2].selections.any { it.sport == SportMode.TENNIS }
        )
    }

    @Test
    fun v272_liveScoreEligibility_excludesStartedLateOrMultiGoalGamesAndPrioritizes100PercentPreMatch() {
        val now = 1_800_000_000_000L
        fun match(
            id: String,
            kickoffOffsetMin: Long,
            isLive: Boolean = false,
            liveScoreText: String = "",
            isKickoffElapsedNoFeed: Boolean = false
        ) = RawMatchData(
            id = id,
            dataHoraWet = "2026-12-19 18:00 WET",
            competicao = "Premier League",
            equipaCasa = "Club H $id",
            equipaFora = "Club A $id",
            xgCasaEstimado = 2.25,
            xgForaEstimado = 0.70,
            lesoesChave = "Sem baixas",
            eloCasaEstimado = 1880.0,
            eloForaEstimado = 1540.0,
            odd1 = 1.38,
            oddX = 4.90,
            odd2 = 8.40,
            oddOver25 = 1.66,
            oddUnder35 = 1.48,
            oddBtts = 2.05,
            marketSentimentScore = 82,
            isLive = isLive,
            liveScoreText = liveScoreText,
            kickoffMillis = now + kickoffOffsetMin * 60_000L,
            isKickoffElapsedNoFeed = isKickoffElapsedNoFeed
        )

        // Direct eligibility classification checks
        assertEquals(
            QuantEngine.MatchSlipEligibility.PRE_MATCH_CLEAN,
            QuantEngine.evaluateMatchSlipEligibility(match("pre_ok", kickoffOffsetMin = 45), now)
        )
        assertEquals(
            QuantEngine.MatchSlipEligibility.EXCLUDED_STARTED_OR_UNWORTHY,
            QuantEngine.evaluateMatchSlipEligibility(match("elapsed_no_feed", kickoffOffsetMin = -15, isKickoffElapsedNoFeed = true), now)
        )
        assertEquals(
            QuantEngine.MatchSlipEligibility.EXCLUDED_STARTED_OR_UNWORTHY,
            QuantEngine.evaluateMatchSlipEligibility(match("starting_now", kickoffOffsetMin = 1), now)
        )
        assertEquals(
            QuantEngine.MatchSlipEligibility.LIVE_WORTHY,
            QuantEngine.evaluateMatchSlipEligibility(match("live_0_0", kickoffOffsetMin = -20, isLive = true, liveScoreText = "0-0 (20')"), now)
        )
        assertEquals(
            QuantEngine.MatchSlipEligibility.LIVE_WORTHY,
            QuantEngine.evaluateMatchSlipEligibility(match("live_1_0", kickoffOffsetMin = -32, isLive = true, liveScoreText = "1-0 (32')"), now)
        )
        assertEquals(
            QuantEngine.MatchSlipEligibility.EXCLUDED_STARTED_OR_UNWORTHY,
            QuantEngine.evaluateMatchSlipEligibility(match("live_late", kickoffOffsetMin = -68, isLive = true, liveScoreText = "1-0 (64')"), now)
        )
        assertEquals(
            QuantEngine.MatchSlipEligibility.EXCLUDED_STARTED_OR_UNWORTHY,
            QuantEngine.evaluateMatchSlipEligibility(match("live_two_goal_lead", kickoffOffsetMin = -30, isLive = true, liveScoreText = "2-0 (30')"), now)
        )
        assertEquals(
            QuantEngine.MatchSlipEligibility.EXCLUDED_STARTED_OR_UNWORTHY,
            QuantEngine.evaluateMatchSlipEligibility(match("live_three_goals", kickoffOffsetMin = -42, isLive = true, liveScoreText = "2-1 (42')"), now)
        )

        // Scenario A: 12 clean pre-match games + 4 live games (including worthy & already-scored) -> 100% PRE-MATCH slips!
        val mixedPool = (1..12).map { i -> match("pre_$i", kickoffOffsetMin = 60L + i * 15L) } + listOf(
            match("live_early_ok", kickoffOffsetMin = -15, isLive = true, liveScoreText = "0-0 (15')"),
            match("live_scored_2_0", kickoffOffsetMin = -35, isLive = true, liveScoreText = "2-0 (35')"),
            match("live_scored_2_1", kickoffOffsetMin = -50, isLive = true, liveScoreText = "2-1 (50')"),
            match("already_started_no_feed", kickoffOffsetMin = -25, isKickoffElapsedNoFeed = true)
        )
        val preMatchBundle = QuantEngine.buildAnalysisBundle(
            fetchResult = GroundedFetchResult(
                cycleInfo = testCycle(),
                matches = mixedPool,
                sources = emptyList(),
                searchQueries = emptyList(),
                modelSummaryNote = "v2.7.2 pre-match priority test"
            ),
            stakeMode = StakeMode.REAL_BANKROLL,
            totalBudget = 10.0,
            riskPercentPerBet = 5.0,
            nowMillis = now
        )
        val preMatchLegs = preMatchBundle.slips.flatMap { it.selections }
        assertEquals(6, preMatchBundle.slips.size)
        assertTrue("When >=12 pre-match fixtures exist, ALL slip legs must be 100% pre-match", preMatchLegs.all { !it.isLive })
        assertFalse(preMatchLegs.any { it.matchId.startsWith("live_") || it.matchId == "already_started_no_feed" })

        // Scenario B: Quiet day with only 2 pre-match + 4 early close live-worthy + 3 scored/late unworthy live games
        val quietDayPool = listOf(
            match("q_pre_1", kickoffOffsetMin = 90),
            match("q_pre_2", kickoffOffsetMin = 120),
            match("q_live_ok_1", kickoffOffsetMin = -18, isLive = true, liveScoreText = "0-0 (18')"),
            match("q_live_ok_2", kickoffOffsetMin = -28, isLive = true, liveScoreText = "1-0 (28')"),
            match("q_live_ok_3", kickoffOffsetMin = -35, isLive = true, liveScoreText = "1-1 (35')"),
            match("q_live_ok_4", kickoffOffsetMin = -22, isLive = true, liveScoreText = "0-1 (22')"),
            match("q_live_bad_3_0", kickoffOffsetMin = -40, isLive = true, liveScoreText = "3-0 (40')"),
            match("q_live_bad_late", kickoffOffsetMin = -72, isLive = true, liveScoreText = "1-1 (70')"),
            match("q_elapsed_bad", kickoffOffsetMin = -10, isKickoffElapsedNoFeed = true)
        )
        val quietBundle = QuantEngine.buildAnalysisBundle(
            fetchResult = GroundedFetchResult(
                cycleInfo = testCycle(),
                matches = quietDayPool,
                sources = emptyList(),
                searchQueries = emptyList(),
                modelSummaryNote = "v2.7.2 live-worthy fallback test"
            ),
            stakeMode = StakeMode.REAL_BANKROLL,
            totalBudget = 10.0,
            riskPercentPerBet = 5.0,
            nowMillis = now
        )
        val quietLegs = quietBundle.slips.flatMap { it.selections }
        assertTrue("Quiet day slips must still generate picks", quietLegs.isNotEmpty())
        assertFalse("Must NEVER include 3-0 live game", quietLegs.any { it.matchId == "q_live_bad_3_0" })
        assertFalse("Must NEVER include 70' late live game", quietLegs.any { it.matchId == "q_live_bad_late" })
        assertFalse("Must NEVER include elapsed no-feed game", quietLegs.any { it.matchId == "q_elapsed_bad" })
        assertTrue("Slip 1 must prioritize the 2 pre-match games first", quietBundle.slips.first().selections.all { !it.isLive })
        assertTrue(
            "Live fallback legs must carry isLive=true and non-blank liveScoreText",
            quietLegs.filter { it.matchId.startsWith("q_live_ok_") }.all { it.isLive && it.liveScoreText.isNotBlank() }
        )
    }
}
