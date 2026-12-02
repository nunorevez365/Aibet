package com.example

import com.example.quant.GroundedFetchResult
import com.example.quant.QuantEngine
import com.example.quant.RawMatchData
import com.example.quant.StakeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuantEngineTest {

    @Test
    fun dixonColesMatrix12x12_normalizesToOneAndValidProbabilities() {
        val matrix = QuantEngine.buildDixonColesMatrix(1.85, 1.15, QuantEngine.DIXON_COLES_RHO)
        assertEquals(12, matrix.size)
        assertEquals(12, matrix[0].size)

        var total = 0.0
        for (h in 0 until 12) {
            for (a in 0 until 12) {
                assertTrue(matrix[h][a] >= 0.0)
                total += matrix[h][a]
            }
        }
        assertEquals(1.0, total, 1e-9)
    }

    @Test
    fun stakeAllocation_matchesExactFreebetAndRealBankrollRules() {
        val freebet = QuantEngine.computeStakeAllocation(StakeMode.FREEBET, 5.0)
        assertEquals(2.0, freebet.slip1Stake, 1e-6)
        assertEquals(2.0, freebet.slip2Stake, 1e-6)
        assertEquals(1.0, freebet.slip3Stake, 1e-6)
        assertEquals(0.0, freebet.protectedCash, 1e-6)

        // Default 3% risk per bet on 100€ Real Bankroll -> 3€ x 3 slips, 91€ protected reserve
        val realDefault = QuantEngine.computeStakeAllocation(StakeMode.REAL_BANKROLL, 100.0)
        assertEquals(3.0, realDefault.slip1Stake, 1e-6)
        assertEquals(3.0, realDefault.slip2Stake, 1e-6)
        assertEquals(3.0, realDefault.slip3Stake, 1e-6)
        assertEquals(91.0, realDefault.protectedCash, 1e-6)

        // Custom 5% risk per bet on 100€ Real Bankroll -> 5€ x 3 slips, 85€ protected reserve
        val real5Pct = QuantEngine.computeStakeAllocation(StakeMode.REAL_BANKROLL, 100.0, 5.0)
        assertEquals(5.0, real5Pct.slip1Stake, 1e-6)
        assertEquals(5.0, real5Pct.slip2Stake, 1e-6)
        assertEquals(5.0, real5Pct.slip3Stake, 1e-6)
        assertEquals(85.0, real5Pct.protectedCash, 1e-6)
    }

    @Test
    fun fullAnalysisBundle_computes100kCorrelatedMonteCarloAndThreeSlips() {
        val sampleMatches = listOf(
            RawMatchData("m1", "2026-11-19 20:00 WET", "UEFA Champions League", "Sporting CP", "Club Brugge", 2.15, 0.90, "Sem baixas", 1780.0, 1650.0, 1.62, 4.10, 5.20, 1.75, 1.42, 1.78),
            RawMatchData("m2", "2026-11-19 20:00 WET", "UEFA Champions League", "SL Benfica", "AS Monaco", 1.95, 1.05, "Sem baixas", 1790.0, 1690.0, 1.78, 3.80, 4.40, 1.70, 1.48, 1.68),
            RawMatchData("m3", "2026-11-19 17:45 WET", "UEFA Europa League", "FC Porto", "Lazio", 1.70, 1.15, "Sem baixas", 1750.0, 1730.0, 2.15, 3.40, 3.30, 1.88, 1.32, 1.74),
            RawMatchData("m4", "2026-11-19 20:00 WET", "UEFA Conference League", "Vitória SC", "Fiorentina", 1.40, 1.45, "Sem baixas", 1620.0, 1710.0, 3.10, 3.30, 2.30, 1.92, 1.30, 1.75)
        )
        val fetch = GroundedFetchResult(
            cycleInfo = QuantEngine.detectCurrentPortugalCycle(),
            matches = sampleMatches,
            sources = emptyList(),
            searchQueries = emptyList(),
            modelSummaryNote = "Teste unitário"
        )

        val bundle = QuantEngine.buildAnalysisBundle(fetch, StakeMode.FREEBET, 5.0)
        assertEquals(4, bundle.matches.size)
        assertEquals(12, bundle.matches[0].markets.size)
        assertTrue(bundle.matches[0].topScorelines.all { it.fairBetclicOdd >= 1.5 })
        assertTrue(bundle.matches[0].sentiment.score in 15..98)
        assertTrue(bundle.slip1.selections.size in 2..3)
        assertTrue(bundle.slip2.selections.size in 3..4)
        assertEquals(4, bundle.slip3Full.selections.size)
        // Strictly verify NO Draw markets are included in any Football slip
        val allFootballLegs = bundle.slip1.selections + bundle.slip2.selections +
            bundle.slip3Base.selections + bundle.slip3Full.selections
        assertTrue(allFootballLegs.none { it.market == com.example.quant.MarketType.DRAW })
        assertTrue(bundle.slip1.selections.all { it.trueProbability >= 0.65 })
        assertEquals(100_000, bundle.monteCarloBase.iterations)
        assertTrue(bundle.monteCarloBase.probAtLeastOneWin in 0.0..1.0)
        assertTrue(bundle.monteCarloBase.expectedNetReturn > 0.0)
    }

    @Test
    fun geminiParser_handlesFencedJsonAndPortugueseCommaDecimals() {
        val repo = com.example.data.GeminiRepository()
        val fencedSample = """
            Aqui estão os jogos encontrados:
            ```json
            {
              "resumo_ciclo": "Jogos confirmados na Liga Portugal e UEFA",
              "jogos": [
                {
                  "data_hora_wet": "2026-11-19 20:00 WET",
                  "competicao": "Liga Portugal",
                  "equipa_casa": "Sporting CP",
                  "equipa_fora": "SC Braga",
                  "xg_casa_estimado": "2,05",
                  "xg_fora_estimado": "0,95",
                  "lesoes_chave": "Sem baixas",
                  "odd_1": "1,58",
                  "odd_x": "4,10",
                  "odd_2": "5,40",
                  "odd_over25": "1,72",
                  "odd_under35": "1,44",
                  "odd_btts": "1,75"
                },
                {
                  "data_hora_wet": "2026-11-19 20:45 WET",
                  "competicao": "Liga Portugal",
                  "equipa_casa": "SL Benfica",
                  "equipa_fora": "FC Porto",
                  "xg_casa_estimado": 1.75,
                  "xg_fora_estimado": 1.25,
                  "lesoes_chave": "Sem baixas",
                  "odd_1": 2.05,
                  "odd_x": 3.45,
                  "odd_2": 3.60,
                  "odd_over25": 1.85,
                  "odd_under35": 1.35,
                  "odd_btts": 1.70
                }
              ]
            }
            ```
        """.trimIndent()

        val result = repo.parseGroundedJson(
            rawText = fencedSample,
            cycleInfo = QuantEngine.detectCurrentPortugalCycle(),
            sources = emptyList(),
            searchQueries = emptyList()
        )
        assertEquals(2, result.matches.size)
        assertEquals(2.05, result.matches[0].xgCasaEstimado, 1e-6)
        assertEquals(1.58, result.matches[0].odd1, 1e-6)
    }

    @Test
    fun espnDataSource_convertsAmericanOddsToEuropeanDecimalAccurately() {
        val espn = com.example.data.EspnLiveDataSource()
        assertEquals(1.67, espn.americanToDecimal(-150.0), 0.01)
        assertEquals(4.00, espn.americanToDecimal(300.0), 0.01)
        assertEquals(2.00, espn.americanToDecimal(100.0), 0.01)
    }

    @Test
    fun cycleDayPresets_returnCorrectFriSunAndMonThuDatesAndStrictCycleInfo() {
        val lisbonTz = java.util.TimeZone.getTimeZone("Europe/Lisbon")
        val thuCal = java.util.Calendar.getInstance(lisbonTz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 19, 11, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val thuMillis = thuCal.timeInMillis

        val selectable = QuantEngine.buildSelectableDays(nowMillis = thuMillis, dayCount = 10)
        assertEquals(10, selectable.size)
        assertEquals("2026-11-19", selectable.first().isoDate)
        assertEquals("Qui", selectable.first().shortWeekday)

        val weekendDates = QuantEngine.getDatesForPreset(com.example.quant.CyclePreset.WEEKEND_FRI_SUN, thuMillis)
        assertEquals(listOf("2026-11-20", "2026-11-21", "2026-11-22"), weekendDates)

        val midweekDates = QuantEngine.getDatesForPreset(com.example.quant.CyclePreset.MIDWEEK_MON_THU, thuMillis)
        assertEquals(listOf("2026-11-23", "2026-11-24", "2026-11-25", "2026-11-26"), midweekDates)

        val todayDates = QuantEngine.getDatesForPreset(com.example.quant.CyclePreset.TODAY, thuMillis)
        assertEquals(listOf("2026-11-19"), todayDates)

        val weekendCycle = QuantEngine.buildCycleInfoForDates(weekendDates, thuMillis)
        assertEquals(com.example.quant.TemporalCycle.CYCLE_B_WEEKEND, weekendCycle.cycle)
        assertEquals("2026-11-20", weekendCycle.startDateIso)
        assertEquals("2026-11-22", weekendCycle.endDateIso)
        assertEquals(weekendDates, weekendCycle.exactDatesIso)
    }

    @Test
    fun espnDateParsing_and_cacheStoreRoundTrip_workReliably() {
        val espn = com.example.data.EspnLiveDataSource()
        assertEquals("20261120", espn.isoToCompactDate("2026-11-20"))
        assertTrue(espn.parseUtcDate("2026-11-24T20:00Z") != null)
        assertTrue(espn.parseUtcDate("2026-11-21T15:00:00Z") != null)
        assertTrue(espn.parseUtcDate("2026-11-21T15:00:00.000Z") != null)

        val cycle = QuantEngine.buildCycleInfoForDates(listOf("2026-11-20", "2026-11-21", "2026-11-22"))
        val original = GroundedFetchResult(
            cycleInfo = cycle,
            matches = listOf(
                RawMatchData("m1", "21/11 18:00 WET", "Liga Portugal Betclic", "Sporting CP", "SC Braga", 2.05, 0.95, "Forma forte", 1780.0, 1660.0, 1.55, 4.20, 5.50, 1.72, 1.44, 1.75),
                RawMatchData("m2", "22/11 20:30 WET", "Liga Portugal Betclic", "SL Benfica", "FC Porto", 1.70, 1.20, "Clássico", 1790.0, 1760.0, 2.05, 3.40, 3.60, 1.85, 1.35, 1.72)
            ),
            sources = listOf(com.example.quant.GroundingSource("ESPN • Liga Portugal", "https://www.espn.com/soccer/scoreboard/_/league/por.1")),
            searchQueries = listOf("ESPN Live Scoreboard API"),
            modelSummaryNote = "Teste cache local"
        )
        val json = com.example.data.AnalysisCacheStore.serializeFetchResult(original)
        val restored = com.example.data.AnalysisCacheStore.deserializeFetchResult(json)
        assertTrue(restored != null)
        assertEquals(2, restored!!.matches.size)
        assertEquals("Sporting CP", restored.matches[0].equipaCasa)
        assertEquals(1.55, restored.matches[0].odd1, 1e-6)
        assertEquals(listOf("2026-11-20", "2026-11-21", "2026-11-22"), restored.cycleInfo.exactDatesIso)
    }

    @Test
    fun basketballQuantEngine_quartersMonteCarloAndCache_workAccurately() {
        val sampleBasket = listOf(
            com.example.quant.RawBasketballMatchData(
                id = "nba1", dataHoraWet = "21/11 00:30 WET", competicao = "NBA",
                equipaCasa = "Boston Celtics", equipaFora = "New York Knicks",
                expectedPtsHome = 118.4, expectedPtsAway = 110.6, paceNotes = "Ritmo alto",
                homeWinRate = 0.72, awayWinRate = 0.58, isNbaFormat = true,
                totalLine = 224.5, homeSpreadLine = -5.5, q1TotalLine = 56.5, htTotalLine = 113.5,
                homeTeamTotalLine = 115.5, altSafeTotalLine = 218.5,
                oddHomeMl = 1.48, oddAwayMl = 2.75, oddHomeSpread = 1.90, oddAwaySpread = 1.88,
                oddTotalOver = 1.90, oddTotalUnder = 1.88, oddQ1Over = 1.88, oddQ1Under = 1.88,
                oddHtOver = 1.87, oddHomeTeamOver = 1.88, oddAltSafeOver = 1.42
            ),
            com.example.quant.RawBasketballMatchData(
                id = "nba2", dataHoraWet = "21/11 03:00 WET", competicao = "NBA",
                equipaCasa = "Los Angeles Lakers", equipaFora = "Denver Nuggets",
                expectedPtsHome = 114.2, expectedPtsAway = 115.8, paceNotes = "Equilibrado",
                homeWinRate = 0.56, awayWinRate = 0.61, isNbaFormat = true,
                totalLine = 228.5, homeSpreadLine = 1.5, q1TotalLine = 57.5, htTotalLine = 115.5,
                homeTeamTotalLine = 113.5, altSafeTotalLine = 222.5,
                oddHomeMl = 2.05, oddAwayMl = 1.80, oddHomeSpread = 1.88, oddAwaySpread = 1.90,
                oddTotalOver = 1.88, oddTotalUnder = 1.88, oddQ1Over = 1.87, oddQ1Under = 1.87,
                oddHtOver = 1.87, oddHomeTeamOver = 1.86, oddAltSafeOver = 1.40
            ),
            com.example.quant.RawBasketballMatchData(
                id = "nba3", dataHoraWet = "21/11 01:00 WET", competicao = "NBA",
                equipaCasa = "Oklahoma City Thunder", equipaFora = "Golden State Warriors",
                expectedPtsHome = 120.5, expectedPtsAway = 112.0, paceNotes = "Ataque rápido",
                homeWinRate = 0.78, awayWinRate = 0.55, isNbaFormat = true,
                totalLine = 229.5, homeSpreadLine = -6.5, q1TotalLine = 57.5, htTotalLine = 115.5,
                homeTeamTotalLine = 118.5, altSafeTotalLine = 223.5,
                oddHomeMl = 1.40, oddAwayMl = 3.05, oddHomeSpread = 1.90, oddAwaySpread = 1.88,
                oddTotalOver = 1.88, oddTotalUnder = 1.88, oddQ1Over = 1.87, oddQ1Under = 1.87,
                oddHtOver = 1.87, oddHomeTeamOver = 1.86, oddAltSafeOver = 1.40
            )
        )

        val cycle = QuantEngine.buildCycleInfoForDates(listOf("2026-11-21"))
        val fetch = com.example.quant.BasketballFetchResult(
            cycleInfo = cycle,
            matches = sampleBasket,
            sources = emptyList(),
            searchQueries = listOf("ESPN Live Basketball API"),
            modelSummaryNote = "Teste Basquetebol"
        )

        val bundle = com.example.quant.BasketballQuantEngine.buildAnalysisBundle(fetch, StakeMode.FREEBET, 5.0)
        assertEquals(3, bundle.matches.size)
        assertEquals(4, bundle.matches[0].quarters.size)
        assertEquals(15, bundle.matches[0].markets.size)
        assertEquals(3, bundle.matches[0].safeOverTiers.size)
        assertTrue(bundle.matches[0].totalStdDev >= 13.0)
        assertTrue(bundle.matches[0].safeOverTiers[0].linePoints < bundle.matches[0].safeOverTiers[1].linePoints)
        assertTrue(bundle.matches[0].safeOverTiers[1].linePoints < bundle.matches[0].projectedCombinedTotal)
        assertTrue(bundle.matches[0].probHomeWin > 0.65)
        assertTrue(
            bundle.slip1.selections.all {
                it.market == com.example.quant.BasketballMarketType.OVER_SAFE_1SD ||
                    it.market == com.example.quant.BasketballMarketType.OVER_ULTRA_SAFE_SD
            }
        )
        assertEquals(100_000, bundle.monteCarloBase.iterations)
        assertTrue(bundle.monteCarloBase.probAtLeastOneWin in 0.05..1.0)
        assertTrue(bundle.monteCarloBase.expectedNetReturn > 0.0)

        // Verify ESPN US timezone day expansion, spread sign alignment, & Basketball JSON cache round-trip
        val espnBk = com.example.data.EspnBasketballDataSource()
        val expanded = espnBk.expandCompactDaysForUsTimezone(listOf("2026-11-21"))
        assertEquals(listOf("20261120", "20261121"), expanded)

        val mockOddsAwayFav = org.json.JSONObject(
            """{"spread": -6.5, "details": "DEN -6.5", "homeTeamOdds": {"favorite": false}, "awayTeamOdds": {"favorite": true}}"""
        )
        val resolvedSpread = espnBk.resolveHomeSpreadLine(
            firstOdds = mockOddsAwayFav,
            homeTeamOdds = mockOddsAwayFav.optJSONObject("homeTeamOdds"),
            awayTeamOdds = mockOddsAwayFav.optJSONObject("awayTeamOdds"),
            homeAbbr = "WAS",
            awayAbbr = "DEN",
            realHomeMl = 3.10,
            realAwayMl = 1.38,
            projHome = 108.0,
            projAway = 116.0
        )
        assertEquals(6.5, resolvedSpread, 1e-6)

        val json = com.example.data.AnalysisCacheStore.serializeBasketballFetchResult(fetch)
        val restored = com.example.data.AnalysisCacheStore.deserializeBasketballFetchResult(json)
        assertTrue(restored != null)
        assertEquals(3, restored!!.matches.size)
        assertEquals("Boston Celtics", restored.matches[0].equipaCasa)
        assertEquals(56.5, restored.matches[0].q1TotalLine, 1e-6)
    }

    @Test
    fun tennisQuantEngine_markovSetsMonteCarloAndCache_workAccurately() {
        val setDist = com.example.quant.TennisQuantEngine.computeExactSetDistribution(0.84, 0.76)
        assertEquals(1.0, setDist.outcomes.sumOf { it.probability }, 1e-6)
        assertTrue(setDist.probP1WinsSet > 0.60)
        assertTrue(setDist.expectedGames in 8.5..11.0)

        val sampleTennis = listOf(
            com.example.quant.RawTennisMatchData(
                id = "atp1", dataHoraWet = "21/11 14:00 WET", torneio = "Davis Cup Finals",
                ronda = "Quartos de Final", circuito = "ATP", superficie = com.example.quant.TennisSurface.INDOOR,
                bestOfSets = 3, jogador1 = "Jannik Sinner", jogador2 = "Alex de Minaur",
                ranking1 = 1, ranking2 = 9, serveHoldProb1 = 0.87, serveHoldProb2 = 0.77,
                surfaceNotes = "Indoor rápido", totalGamesLine = 21.5, p1GameHandicapLine = -3.5,
                oddP1Ml = 1.24, oddP2Ml = 4.20, oddP1Set1 = 1.32, oddP2Set1 = 3.35,
                oddGamesOver = 1.88, oddGamesUnder = 1.88, oddP1GameHc = 1.88, oddP2GameHc = 1.88,
                oddP1StraightSets = 1.65, oddOverSets = 2.60, oddTiebreakYes = 2.25
            ),
            com.example.quant.RawTennisMatchData(
                id = "atp2", dataHoraWet = "21/11 16:30 WET", torneio = "Davis Cup Finals",
                ronda = "Quartos de Final", circuito = "ATP", superficie = com.example.quant.TennisSurface.INDOOR,
                bestOfSets = 3, jogador1 = "Carlos Alcaraz", jogador2 = "Taylor Fritz",
                ranking1 = 2, ranking2 = 5, serveHoldProb1 = 0.84, serveHoldProb2 = 0.83,
                surfaceNotes = "Serviço equilibrado", totalGamesLine = 23.5, p1GameHandicapLine = -1.5,
                oddP1Ml = 1.68, oddP2Ml = 2.20, oddP1Set1 = 1.72, oddP2Set1 = 2.12,
                oddGamesOver = 1.87, oddGamesUnder = 1.87, oddP1GameHc = 1.88, oddP2GameHc = 1.88,
                oddP1StraightSets = 2.55, oddOverSets = 2.15, oddTiebreakYes = 1.78
            ),
            com.example.quant.RawTennisMatchData(
                id = "wta1", dataHoraWet = "21/11 18:00 WET", torneio = "WTA Finals",
                ronda = "Meia-Final", circuito = "WTA", superficie = com.example.quant.TennisSurface.HARD,
                bestOfSets = 3, jogador1 = "Aryna Sabalenka", jogador2 = "Coco Gauff",
                ranking1 = 1, ranking2 = 3, serveHoldProb1 = 0.74, serveHoldProb2 = 0.69,
                surfaceNotes = "Piso rápido", totalGamesLine = 22.5, p1GameHandicapLine = -2.5,
                oddP1Ml = 1.58, oddP2Ml = 2.40, oddP1Set1 = 1.64, oddP2Set1 = 2.25,
                oddGamesOver = 1.88, oddGamesUnder = 1.88, oddP1GameHc = 1.88, oddP2GameHc = 1.88,
                oddP1StraightSets = 2.35, oddOverSets = 2.20, oddTiebreakYes = 2.45
            )
        )

        val cycle = QuantEngine.buildCycleInfoForDates(listOf("2026-11-21"))
        val fetch = com.example.quant.TennisFetchResult(
            cycleInfo = cycle,
            matches = sampleTennis,
            sources = emptyList(),
            searchQueries = listOf("ESPN ATP/WTA Scoreboard"),
            modelSummaryNote = "Teste Ténis"
        )

        val bundle = com.example.quant.TennisQuantEngine.buildAnalysisBundle(fetch, StakeMode.FREEBET, 5.0)
        assertEquals(3, bundle.matches.size)
        assertEquals(15, bundle.matches[0].markets.size)
        assertEquals(4, bundle.matches[0].setScoreDistribution.size)
        assertEquals(1.0, bundle.matches[0].setScoreDistribution.sumOf { it.probability }, 1e-6)
        assertTrue(bundle.matches[0].probP1Win > 0.72)
        // Verify ZERO game handicaps in any Tennis slip
        val allTennisLegs = bundle.slip1.selections + bundle.slip2.selections +
            bundle.slip3Base.selections + bundle.slip3Full.selections
        assertTrue(
            allTennisLegs.none {
                it.market == com.example.quant.TennisMarketType.P1_GAME_HANDICAP ||
                    it.market == com.example.quant.TennisMarketType.P2_GAME_HANDICAP
            }
        )
        assertEquals(100_000, bundle.monteCarloBase.iterations)
        assertTrue(bundle.monteCarloBase.probAtLeastOneWin in 0.05..1.0)
        assertTrue(bundle.monteCarloBase.expectedNetReturn > 0.0)

        // Verify ESPN nested groupings JSON parser strictly aligns order & homeAway odds
        val espnTn = com.example.data.EspnTennisDataSource()
        val sampleJson = """
            {
              "events": [{
                "name": "Roland Garros",
                "groupings": [{
                  "grouping": { "slug": "mens-singles" },
                  "competitions": [{
                    "id": "9001",
                    "date": "2026-11-21T14:00Z",
                    "status": { "type": { "state": "pre" } },
                    "round": { "displayName": "Quarterfinals" },
                    "competitors": [
                      { "order": 2, "homeAway": "home", "athlete": { "displayName": "Alexander Zverev" }, "curatedRank": { "current": 3 } },
                      { "order": 1, "homeAway": "away", "athlete": { "displayName": "Carlos Alcaraz" }, "curatedRank": { "current": 2 } }
                    ],
                    "odds": [{
                      "homeTeamOdds": { "decimal": 2.45 },
                      "awayTeamOdds": { "decimal": 1.55 }
                    }]
                  }]
                }]
              }]
            }
        """.trimIndent()
        val parsed = espnTn.parseScoreboardJson(sampleJson, "atp", "ATP", emptyMap(), setOf("2026-11-21"))
        assertEquals(1, parsed.size)
        assertEquals(com.example.quant.TennisSurface.CLAY, parsed[0].superficie)
        assertEquals(5, parsed[0].bestOfSets)
        assertEquals("Carlos Alcaraz", parsed[0].jogador1)
        assertEquals("Alexander Zverev", parsed[0].jogador2)
        assertEquals(1.55, parsed[0].oddP1Ml, 1e-6)
        assertEquals(2.45, parsed[0].oddP2Ml, 1e-6)

        val json = com.example.data.AnalysisCacheStore.serializeTennisFetchResult(fetch)
        val restored = com.example.data.AnalysisCacheStore.deserializeTennisFetchResult(json)
        assertTrue(restored != null)
        assertEquals(3, restored!!.matches.size)
        assertEquals("Jannik Sinner", restored.matches[0].jogador1)
        assertEquals(com.example.quant.TennisSurface.INDOOR, restored.matches[0].superficie)
    }

    @Test
    fun liveConditioning_excludesSettledMarketsAndImpossibleScoresAcrossAllSports() {
        // 1. Live Football at 1-2 (39'): exact bug from screenshot (Central Coast Mariners vs Auckland FC)
        val liveFootball = RawMatchData(
            id = "aus_live_1",
            dataHoraWet = "LIVE 1-2 (39')",
            competicao = "Austrália • A-League",
            equipaCasa = "Central Coast Mariners FC",
            equipaFora = "Auckland FC",
            xgCasaEstimado = 1.45,
            xgForaEstimado = 1.55,
            lesoesChave = "Ao vivo",
            eloCasaEstimado = 1540.0,
            eloForaEstimado = 1610.0,
            odd1 = 2.95,
            oddX = 3.30,
            odd2 = 2.25,
            oddOver25 = 1.72,
            oddUnder35 = 1.42,
            oddBtts = 1.65,
            isLive = true,
            liveScoreText = "1-2 (39')"
        )
        val fbAnalysis = QuantEngine.analyzeMatch(liveFootball)
        assertTrue(
            "Live 1-2 must never contain 1.5 or 2.5 goal lines",
            fbAnalysis.markets.none { it.effectiveDisplayName.contains("1.5") || it.effectiveDisplayName.contains("2.5") }
        )
        assertTrue(
            "Live 1-2 must exclude already-settled BTTS markets",
            fbAnalysis.markets.none {
                it.market == com.example.quant.MarketType.BTTS || it.market == com.example.quant.MarketType.BTTS_NO
            }
        )
        assertTrue(
            "Live 1-2 must offer dynamic Mais de 3.5 Golos",
            fbAnalysis.markets.any { it.effectiveDisplayName.contains("3.5") }
        )
        assertTrue(
            "Every live exact scoreline must be reachable (>= 1-2)",
            fbAnalysis.topScorelines.isNotEmpty() && fbAnalysis.topScorelines.all { it.homeGoals >= 1 && it.awayGoals >= 2 }
        )
        assertTrue(
            "Live sentiment must not recommend settled Mais 1.5",
            !fbAnalysis.sentiment.summary.contains("Mais 1.5")
        )

        // 2. Live Basketball at 68-62 Q3 (130 pts scored)
        val liveBasket = com.example.quant.RawBasketballMatchData(
            id = "nba_live_1",
            dataHoraWet = "LIVE 68-62 Q3",
            competicao = "NBA",
            equipaCasa = "Boston Celtics",
            equipaFora = "Miami Heat",
            expectedPtsHome = 114.0,
            expectedPtsAway = 108.0,
            paceNotes = "Ao vivo",
            homeWinRate = 0.70,
            awayWinRate = 0.55,
            isNbaFormat = true,
            totalLine = 220.5,
            homeSpreadLine = -5.5,
            q1TotalLine = 55.5,
            htTotalLine = 110.5,
            homeTeamTotalLine = 112.5,
            altSafeTotalLine = 212.5,
            oddHomeMl = 1.45,
            oddAwayMl = 2.80,
            oddHomeSpread = 1.90,
            oddAwaySpread = 1.90,
            oddTotalOver = 1.90,
            oddTotalUnder = 1.90,
            oddQ1Over = 1.88,
            oddQ1Under = 1.88,
            oddHtOver = 1.88,
            oddHomeTeamOver = 1.88,
            oddAltSafeOver = 1.40,
            isLive = true,
            liveScoreText = "68-62 (6:00 - 3rd)"
        )
        val bkAnalysis = com.example.quant.BasketballQuantEngine.analyzeMatch(liveBasket)
        assertTrue(
            "Q3 live basketball must exclude settled Q1 and HT markets",
            bkAnalysis.markets.none {
                it.market == com.example.quant.BasketballMarketType.Q1_OVER ||
                    it.market == com.example.quant.BasketballMarketType.Q1_UNDER ||
                    it.market == com.example.quant.BasketballMarketType.Q1_OVER_SAFE_SD ||
                    it.market == com.example.quant.BasketballMarketType.HT_OVER ||
                    it.market == com.example.quant.BasketballMarketType.HT_OVER_SAFE_SD
            }
        )
        assertTrue(
            "All live safe over tiers must be strictly above 130 pts",
            bkAnalysis.safeOverTiers.all { it.linePoints > 130.0 }
        )

        // 3. Live Tennis at 6-4 3-2 (P1 won Set 1, 15 games played)
        val liveTennis = com.example.quant.RawTennisMatchData(
            id = "atp_live_1",
            dataHoraWet = "LIVE 6-4 3-2",
            torneio = "ATP Masters",
            ronda = "Quartos",
            circuito = "ATP",
            superficie = com.example.quant.TennisSurface.HARD,
            bestOfSets = 3,
            jogador1 = "Carlos Alcaraz",
            jogador2 = "Taylor Fritz",
            ranking1 = 2,
            ranking2 = 5,
            serveHoldProb1 = 0.85,
            serveHoldProb2 = 0.82,
            surfaceNotes = "Ao vivo",
            totalGamesLine = 14.5,
            p1GameHandicapLine = -2.5,
            oddP1Ml = 1.55,
            oddP2Ml = 2.45,
            oddP1Set1 = 1.62,
            oddP2Set1 = 2.25,
            oddGamesOver = 1.88,
            oddGamesUnder = 1.88,
            oddP1GameHc = 1.88,
            oddP2GameHc = 1.88,
            oddP1StraightSets = 2.30,
            oddOverSets = 2.25,
            oddTiebreakYes = 1.90,
            isLive = true,
            liveScoreText = "6-4 3-2"
        )
        val tnAnalysis = com.example.quant.TennisQuantEngine.analyzeMatch(liveTennis)
        assertTrue(
            "Live Tennis after Set 1 must exclude Set 1, P1 win a set, and P2 straight sets",
            tnAnalysis.markets.none {
                it.market == com.example.quant.TennisMarketType.P1_SET1 ||
                    it.market == com.example.quant.TennisMarketType.P2_SET1 ||
                    it.market == com.example.quant.TennisMarketType.P1_WIN_A_SET ||
                    it.market == com.example.quant.TennisMarketType.P2_STRAIGHT_SETS
            }
        )
        assertTrue(
            "Live Tennis after P1 wins Set 1 must exclude impossible 0-2 set score",
            tnAnalysis.setScoreDistribution.none { it.scoreLabel == "0-2" }
        )
        val tnSafeOver = tnAnalysis.markets.first { it.market == com.example.quant.TennisMarketType.GAMES_SAFE_OVER }
        assertTrue("Live safe over games line must exceed 15 played games", tnSafeOver.numericLine > 15.0)

        // 4. Live NHL at 3-2 in 2nd Period (5 goals, both scored)
        val liveNhl = com.example.quant.RawProSportMatchData(
            id = "nhl_live_1",
            sport = com.example.quant.SportMode.HOCKEY,
            dataHoraWet = "LIVE 3-2 2nd",
            competicao = "NHL",
            equipaCasa = "Toronto Maple Leafs",
            equipaFora = "Boston Bruins",
            expectedHome = 3.2,
            expectedAway = 2.9,
            notes = "Ao vivo",
            homeWinRate = 0.60,
            awayWinRate = 0.56,
            totalLine = 5.5,
            homeSpreadLine = -1.5,
            oddHomeMl = 1.82,
            oddAwayMl = 2.02,
            oddHomeSpread = 2.45,
            oddAwaySpread = 1.58,
            oddTotalOver = 1.85,
            oddTotalUnder = 1.95,
            isLive = true,
            liveScoreText = "3-2 (10:00 - 2nd)",
            regulationPeriods = 3,
            periodMinutes = 20
        )
        val nhlAnalysis = com.example.quant.ProSportQuantEngine.analyzeMatch(liveNhl)
        assertTrue(
            "Live NHL 3-2 in 2nd period must exclude BTTS and 1st-period markets",
            nhlAnalysis.markets.none {
                it.market == com.example.quant.ProSportMarketType.BTTS_YES ||
                    it.market == com.example.quant.ProSportMarketType.FIRST_PERIOD_OVER
            }
        )
        val nhlSafeOver = nhlAnalysis.markets.first { it.market == com.example.quant.ProSportMarketType.SAFE_OVER }
        assertTrue("Live NHL safe over line must be strictly above 5 goals", nhlSafeOver.numericLine > 5.0)
    }

    @Test
    fun v210_betclicHandicapsTeamTotalsAndAntiTrapFormalization_workAccurately() {
        // 1. Football Handicap (Pre-match & Live 2-0 lead) + Plano B alternatives
        val fbPre = RawMatchData(
            id = "fb_hc_1", dataHoraWet = "2026-11-28 20:00 WET", competicao = "Liga Portugal Betclic",
            equipaCasa = "Sporting CP", equipaFora = "Estoril Praia",
            xgCasaEstimado = 2.35, xgForaEstimado = 0.75, lesoesChave = "Sem baixas",
            eloCasaEstimado = 1810.0, eloForaEstimado = 1540.0,
            odd1 = 1.35, oddX = 4.90, odd2 = 8.20, oddOver25 = 1.62, oddUnder35 = 1.50, oddBtts = 1.95
        )
        val fbPreAnalysis = QuantEngine.analyzeMatch(fbPre)
        val fbPreHalf = com.example.quant.ProTipsterEngine.computeFootballHalfTimeProfile(fbPreAnalysis)
        val fbPreLive = com.example.quant.ProTipsterEngine.computeLiveFootballTelemetry(fbPreAnalysis, fbPreHalf)
        val preHc = com.example.quant.ProTipsterEngine.evaluateFootballHandicap(
            analysis = fbPreAnalysis,
            halfProfile = fbPreHalf,
            live = fbPreLive,
            homeHandicapLine = -0.5,
            betclicOddHome = 1.40,
            betclicOddAway = 3.10
        )
        assertEquals(1.0, preHc.probSideA + preHc.probSideB, 0.02)
        assertTrue("Strong favorite must have >65% on -0.5 HC", preHc.probSideA > 0.65)
        val fbAlts = com.example.quant.ProTipsterEngine.buildBetclicFootballAlternatives(fbPreAnalysis, fbPreHalf, fbPreLive)
        assertTrue("Plano B Football must provide at least 3 alternatives", fbAlts.size >= 3)

        val fbLive20 = fbPre.copy(id = "fb_hc_live", isLive = true, liveScoreText = "2-0 (62')")
        val fbLiveAnalysis = QuantEngine.analyzeMatch(fbLive20)
        val fbLiveHalf = com.example.quant.ProTipsterEngine.computeFootballHalfTimeProfile(fbLiveAnalysis)
        val fbLiveTel = com.example.quant.ProTipsterEngine.computeLiveFootballTelemetry(fbLiveAnalysis, fbLiveHalf)
        val liveHc = com.example.quant.ProTipsterEngine.evaluateFootballHandicap(
            analysis = fbLiveAnalysis,
            halfProfile = fbLiveHalf,
            live = fbLiveTel,
            homeHandicapLine = -0.5
        )
        assertTrue("2-0 live lead at 62' must strongly favor Home -0.5 (>88%)", liveHc.probSideA > 0.88)

        // 2. Basketball Team Total (Casa & Fora) with live floor
        val bkLive = com.example.quant.RawBasketballMatchData(
            id = "bk_tt_1", dataHoraWet = "LIVE 64-52 Q3", competicao = "NBA",
            equipaCasa = "Boston Celtics", equipaFora = "Miami Heat",
            expectedPtsHome = 116.0, expectedPtsAway = 104.0, paceNotes = "Ao vivo",
            homeWinRate = 0.72, awayWinRate = 0.52, isNbaFormat = true,
            totalLine = 220.5, homeSpreadLine = -6.5, q1TotalLine = 55.5, htTotalLine = 110.5,
            homeTeamTotalLine = 114.5, altSafeTotalLine = 212.5,
            oddHomeMl = 1.42, oddAwayMl = 2.90, oddHomeSpread = 1.90, oddAwaySpread = 1.90,
            oddTotalOver = 1.90, oddTotalUnder = 1.90, oddQ1Over = 1.88, oddQ1Under = 1.88,
            oddHtOver = 1.88, oddHomeTeamOver = 1.88, oddAltSafeOver = 1.40,
            isLive = true, liveScoreText = "64-52 (6:00 - 3rd)"
        )
        val bkAnalysis = com.example.quant.BasketballQuantEngine.analyzeMatch(bkLive)
        val bkTel = com.example.quant.ProTipsterEngine.computeLiveBasketballTelemetry(bkAnalysis)
        val bkBreak = com.example.quant.ProTipsterEngine.computeLiveBasketballPeriodBreakdown(bkAnalysis, bkTel)
        val settledTeamEval = com.example.quant.ProTipsterEngine.evaluateBasketballTeamTotal(
            analysis = bkAnalysis, live = bkTel, breakdown = bkBreak, isHomeTeam = true, targetLine = 60.5
        )
        assertEquals(0.99, settledTeamEval.probOver, 1e-6)
        val liveTeamEval = com.example.quant.ProTipsterEngine.evaluateBasketballTeamTotal(
            analysis = bkAnalysis, live = bkTel, breakdown = bkBreak, isHomeTeam = true, targetLine = 114.5
        )
        assertEquals(1.0, liveTeamEval.probOver + liveTeamEval.probUnder, 0.02)

        // 3. Tennis Game & Set Handicaps + Live Played Games Floor + Plano B
        val tnLive = com.example.quant.RawTennisMatchData(
            id = "tn_hc_1", dataHoraWet = "LIVE 6-4 3-2", torneio = "ATP Masters",
            ronda = "Quartos", circuito = "ATP", superficie = com.example.quant.TennisSurface.HARD,
            bestOfSets = 3, jogador1 = "Jannik Sinner", jogador2 = "Taylor Fritz",
            ranking1 = 1, ranking2 = 5, serveHoldProb1 = 0.87, serveHoldProb2 = 0.80,
            surfaceNotes = "Ao vivo", totalGamesLine = 22.5, p1GameHandicapLine = -3.5,
            oddP1Ml = 1.32, oddP2Ml = 3.40, oddP1Set1 = 1.42, oddP2Set1 = 2.85,
            oddGamesOver = 1.88, oddGamesUnder = 1.88, oddP1GameHc = 1.88, oddP2GameHc = 1.88,
            oddP1StraightSets = 1.80, oddOverSets = 2.40, oddTiebreakYes = 2.00,
            isLive = true, liveScoreText = "6-4 3-2"
        )
        val tnAnalysis = com.example.quant.TennisQuantEngine.analyzeMatch(tnLive)
        val tnTel = com.example.quant.ProTipsterEngine.computeLiveTennisTelemetry(tnAnalysis)
        assertEquals(15, com.example.quant.ProTipsterEngine.livePlayedTennisGames(tnLive.liveScoreText))
        val tnGamesSettled = com.example.quant.ProTipsterEngine.evaluateTennisGamesLine(tnAnalysis, 14.5, live = tnTel)
        assertEquals(0.99, tnGamesSettled.probOver, 1e-6)
        val tnSetHc = com.example.quant.ProTipsterEngine.evaluateTennisHandicap(
            analysis = tnAnalysis, live = tnTel, isSetHandicap = true, p1HandicapLine = -1.5
        )
        assertEquals(1.0, tnSetHc.probSideA + tnSetHc.probSideB, 0.02)
        val tnGameHc = com.example.quant.ProTipsterEngine.evaluateTennisHandicap(
            analysis = tnAnalysis, live = tnTel, isSetHandicap = false, p1HandicapLine = -2.5
        )
        assertTrue("Stronger server ahead 6-4 3-2 should favor P1 -2.5 games", tnGameHc.probSideA > 0.55)
        val tnAlts = com.example.quant.ProTipsterEngine.buildBetclicTennisAlternatives(tnAnalysis, tnTel)
        assertTrue("Plano B Tennis must return at least 3 alternatives", tnAlts.size >= 3)

        // 4. Anti-trap ticket formalization: late live 84' match must be excluded from Boletim 1 when healthy matches exist
        val lateLiveTrap = RawMatchData(
            id = "late_trap", dataHoraWet = "LIVE 2-0 (84')", competicao = "Liga Teste",
            equipaCasa = "Equipa A", equipaFora = "Equipa B",
            xgCasaEstimado = 2.1, xgForaEstimado = 0.9, lesoesChave = "Ao vivo",
            eloCasaEstimado = 1750.0, eloForaEstimado = 1580.0,
            odd1 = 1.45, oddX = 4.20, odd2 = 6.50, oddOver25 = 1.72, oddUnder35 = 1.42, oddBtts = 1.85,
            isLive = true, liveScoreText = "2-0 (84')"
        )
        val healthySlate = listOf(
            lateLiveTrap,
            RawMatchData("h1", "2026-11-28 18:00 WET", "Liga Portugal", "Sporting CP", "Casa Pia", 2.25, 0.70, "Sem baixas", 1800.0, 1520.0, 1.38, 4.60, 7.80, 1.68, 1.46, 1.95),
            RawMatchData("h2", "2026-11-28 20:00 WET", "Liga Portugal", "SL Benfica", "Rio Ave", 2.10, 0.85, "Sem baixas", 1790.0, 1550.0, 1.44, 4.40, 7.00, 1.70, 1.45, 1.90),
            RawMatchData("h3", "2026-11-28 20:30 WET", "Liga Portugal", "FC Porto", "Farense", 2.15, 0.80, "Sem baixas", 1785.0, 1510.0, 1.40, 4.50, 7.40, 1.66, 1.48, 1.92),
            RawMatchData("h4", "2026-11-28 17:00 WET", "Premier League", "Arsenal", "Brentford", 2.05, 0.90, "Sem baixas", 1840.0, 1640.0, 1.48, 4.30, 6.40, 1.72, 1.44, 1.82)
        )
        val antiTrapBundle = QuantEngine.buildAnalysisBundle(
            fetchResult = GroundedFetchResult(
                cycleInfo = QuantEngine.detectCurrentPortugalCycle(),
                matches = healthySlate,
                sources = emptyList(),
                searchQueries = emptyList(),
                modelSummaryNote = "Teste anti-armadilha"
            ),
            stakeMode = StakeMode.FREEBET,
            totalBudget = 10.0
        )
        assertTrue(
            "Late live 84' match must be excluded from Boletim 1 when healthy matches exist",
            antiTrapBundle.slip1.selections.none { it.matchId == "late_trap" }
        )
    }

    @Test
    fun v211_espnLivePriorityMergeClockFallbackAndLeaguePrettifier_workAccurately() {
        val espn = com.example.data.EspnLiveDataSource()

        // 1. Live-state priority: "in" event must ALWAYS replace stale "pre" event for same match ID
        val stalePreEvent = org.json.JSONObject(
            """{
                "id": "777001",
                "date": "2026-12-01T07:00Z",
                "competitions": [{
                    "date": "2026-12-01T07:00Z",
                    "status": { "clock": 0.0, "type": { "state": "pre", "name": "STATUS_SCHEDULED", "shortDetail": "07:00" } },
                    "competitors": [
                        { "homeAway": "home", "score": "0", "team": { "id": "1", "displayName": "Thailand" } },
                        { "homeAway": "away", "score": "0", "team": { "id": "2", "displayName": "Malawi" } }
                    ]
                }]
            }"""
        )
        val freshLiveEvent = org.json.JSONObject(
            """{
                "id": "777001",
                "date": "2026-12-01T07:00Z",
                "competitions": [{
                    "date": "2026-12-01T07:00Z",
                    "status": { "clock": 2640.0, "displayClock": "44'", "type": { "state": "in", "name": "STATUS_FIRST_HALF", "shortDetail": "44'" } },
                    "competitors": [
                        { "homeAway": "home", "score": "1", "team": { "id": "1", "displayName": "Thailand" } },
                        { "homeAway": "away", "score": "0", "team": { "id": "2", "displayName": "Malawi" } }
                    ]
                }]
            }"""
        )
        assertTrue("Fresh live event must override stale pre event", espn.shouldReplaceEvent(stalePreEvent, freshLiveEvent))
        assertTrue("Stale pre event must never downgrade live event", !espn.shouldReplaceEvent(freshLiveEvent, stalePreEvent))

        // 2. Clock-aware elapsed kickoff fallback (exact screenshot case: 07:00 kickoff at 07:44 with no ESPN feed)
        val kickoffMs = espn.parseUtcDate("2026-12-01T07:00Z")!!.time
        val at44MinLater = kickoffMs + 44L * 60_000L
        val at140MinLater = kickoffMs + 140L * 60_000L
        val bodySinglePre = """{"events": [${stalePreEvent}]}"""

        val parsedAt44 = espn.parseScoreboardJsonForTest(
            body = bodySinglePre,
            slug = "2026-womens-international-friendly",
            displayName = "2026-WOMENS-INTERNATIONAL-FRIENDLY",
            allowedDatesWet = setOf("2026-12-01"),
            includesToday = true,
            nowMillis = at44MinLater
        )
        assertEquals(1, parsedAt44.size)
        assertTrue("Match 44 min past kickoff must be flagged as live", parsedAt44[0].isLive)
        assertTrue("Match without ESPN ticker must set isKickoffElapsedNoFeed", parsedAt44[0].isKickoffElapsedNoFeed)
        assertTrue("Live text must show estimated ~44' minute", parsedAt44[0].liveScoreText.contains("~44'"))
        assertEquals("Amigáveis Internacionais F.", parsedAt44[0].competicao)

        // 3. Match >125 min past kickoff still stuck in "pre" must be dropped as zombie finished match
        val parsedAt140 = espn.parseScoreboardJsonForTest(
            body = bodySinglePre,
            slug = "2026-womens-international-friendly",
            displayName = "2026-WOMENS-INTERNATIONAL-FRIENDLY",
            allowedDatesWet = setOf("2026-12-01"),
            includesToday = true,
            nowMillis = at140MinLater
        )
        assertEquals(0, parsedAt140.size)

        // 4. QuantEngine never pretends 0-0 when isKickoffElapsedNoFeed == true, and warns user
        val noFeedAnalysis = QuantEngine.analyzeMatch(parsedAt44[0])
        assertTrue(
            "No-feed live match must warn user to sync Betclic score",
            noFeedAnalysis.sentiment.summary.contains("Betclic")
        )
    }

    @Test
    fun v220_adaptiveAiCalibrator_slipAutoSettler_activeSentiment_exactScores_andHalfTimeWinDraw() {
        // 1. AdaptiveQuantCalibrator: Losing history triggers Defensive auto-adaptation & protects min odd margin
        val lostLegsJson = com.example.quant.AdaptiveQuantCalibrator.encodeLegsJson(
            listOf(
                com.example.quant.TrackedLegRecord(
                    sport = "FOOTBALL",
                    matchId = "espn_por.1_9001",
                    competition = "Liga Portugal",
                    homeTeam = "Benfica",
                    awayTeam = "Porto",
                    marketCode = "OVER_25",
                    marketLabel = "Mais de 2.5 Golos",
                    numericLine = 2.5,
                    odd = 1.85,
                    predictedProb = 0.62,
                    kickoffIsoDate = "2026-12-01",
                    marketFamily = com.example.quant.AdaptiveQuantCalibrator.FAMILY_FOOTBALL_GOALS
                )
            )
        )
        val wonLegsJson = com.example.quant.AdaptiveQuantCalibrator.encodeLegsJson(
            listOf(
                com.example.quant.TrackedLegRecord(
                    sport = "FOOTBALL",
                    matchId = "espn_eng.1_9002",
                    competition = "Premier League",
                    homeTeam = "Arsenal",
                    awayTeam = "Chelsea",
                    marketCode = "DC_1X",
                    marketLabel = "Dupla Hipótese 1X",
                    numericLine = Double.NaN,
                    odd = 1.32,
                    predictedProb = 0.78,
                    kickoffIsoDate = "2026-12-01",
                    marketFamily = com.example.quant.AdaptiveQuantCalibrator.FAMILY_FOOTBALL_DC
                )
            )
        )
        val losingSlips = listOf(
            com.example.data.BetSlipEntity(
                id = 1, createdAtMillis = 1000L, cycleLabel = "CICLO", slipCategory = "S1",
                title = "Boletim 1", selectionsSummary = "Benfica vs Porto • Mais de 2.5 Golos @ 1.85",
                combinedOdd = 1.85, stake = 5.0, isFreebet = true, expectedValue = 1.2,
                trueProbability = 0.62, status = "LOST", netProfit = 0.0, legsJson = lostLegsJson
            ),
            com.example.data.BetSlipEntity(
                id = 2, createdAtMillis = 2000L, cycleLabel = "CICLO", slipCategory = "S2",
                title = "Boletim 2", selectionsSummary = "Benfica vs Porto • Mais de 2.5 Golos @ 1.85",
                combinedOdd = 1.85, stake = 5.0, isFreebet = true, expectedValue = 1.2,
                trueProbability = 0.62, status = "LOST", netProfit = 0.0, legsJson = lostLegsJson
            ),
            com.example.data.BetSlipEntity(
                id = 3, createdAtMillis = 3000L, cycleLabel = "CICLO", slipCategory = "S3",
                title = "Boletim 3", selectionsSummary = "Benfica vs Porto • Mais de 2.5 Golos @ 1.85",
                combinedOdd = 1.85, stake = 5.0, isFreebet = true, expectedValue = 1.2,
                trueProbability = 0.62, status = "LOST", netProfit = 0.0, legsJson = lostLegsJson
            ),
            com.example.data.BetSlipEntity(
                id = 4, createdAtMillis = 4000L, cycleLabel = "CICLO", slipCategory = "S1",
                title = "Boletim 1", selectionsSummary = "Arsenal vs Chelsea • Dupla Hipótese 1X @ 1.32",
                combinedOdd = 1.32, stake = 5.0, isFreebet = true, expectedValue = 0.9,
                trueProbability = 0.78, status = "WON", netProfit = 1.60, legsJson = wonLegsJson
            )
        )
        val defensiveProfile = com.example.quant.AdaptiveQuantCalibrator.buildProfile(losingSlips, "12:00")
        assertEquals("AUTO-DEFESA", defensiveProfile.modeBadge)
        assertTrue("Defensive mode must increase shrinkage to curb overconfidence", defensiveProfile.probabilityShrinkage >= 0.08)
        assertTrue("Defensive mode must preserve odd margin >= 1.30", defensiveProfile.minOddMargin >= 1.30)
        assertTrue(
            "Double chance reliability must exceed penalized Over/Under reliability",
            defensiveProfile.reliabilityFor(com.example.quant.AdaptiveQuantCalibrator.FAMILY_FOOTBALL_DC) >
                defensiveProfile.reliabilityFor(com.example.quant.AdaptiveQuantCalibrator.FAMILY_FOOTBALL_GOALS)
        )

        // 2. SlipAutoSettler deterministic grading (Football 1X2, 1X, Over 2.5, BTTS, 1P Win, 2P Draw, Exact Score)
        val settler = com.example.data.SlipAutoSettler()
        val finishedFb = com.example.data.FinishedEventScore(
            eventId = "9001",
            sport = com.example.quant.SportMode.FOOTBALL,
            homeTeam = "SL Benfica",
            awayTeam = "FC Porto",
            homeScore = 2,
            awayScore = 1,
            homeHalfScore = 1,
            awayHalfScore = 0,
            homePeriodScores = listOf(1, 1),
            awayPeriodScores = listOf(0, 1),
            statusDetail = "FT"
        )
        assertEquals(
            com.example.data.LegOutcome.WON,
            settler.gradeLeg(
                com.example.quant.TrackedLegRecord("FOOTBALL", "espn_por.1_9001", "Liga Portugal", "Benfica", "Porto", "HOME_WIN", "Vitória Casa (1)", Double.NaN, 1.95, 0.56, "2026-12-01", "FOOTBALL_1X2"),
                finishedFb
            )
        )
        assertEquals(
            com.example.data.LegOutcome.WON,
            settler.gradeLeg(
                com.example.quant.TrackedLegRecord("FOOTBALL", "espn_por.1_9001", "Liga Portugal", "Benfica", "Porto", "EXACT", "Resultado Certo 2-1", Double.NaN, 8.50, 0.13, "2026-12-01", "FOOTBALL_EXACT"),
                finishedFb
            )
        )
        assertEquals(
            com.example.data.LegOutcome.WON,
            settler.gradeLeg(
                com.example.quant.TrackedLegRecord("FOOTBALL", "espn_por.1_9001", "Liga Portugal", "Benfica", "Porto", "1P_1", "1.ª Parte Casa (1P 1)", Double.NaN, 2.30, 0.45, "2026-12-01", "FOOTBALL_HALFTIME"),
                finishedFb
            )
        )
        assertEquals(
            com.example.data.LegOutcome.WON,
            settler.gradeLeg(
                com.example.quant.TrackedLegRecord("FOOTBALL", "espn_por.1_9001", "Liga Portugal", "Benfica", "Porto", "2P_X", "2.ª Parte Empate (2P X)", Double.NaN, 2.60, 0.40, "2026-12-01", "FOOTBALL_HALFTIME"),
                finishedFb
            )
        )
        assertEquals(
            com.example.data.LegOutcome.LOST,
            settler.gradeLeg(
                com.example.quant.TrackedLegRecord("FOOTBALL", "espn_por.1_9001", "Liga Portugal", "Benfica", "Porto", "UNDER_25", "Menos de 2.5 Golos", 2.5, 1.80, 0.55, "2026-12-01", "FOOTBALL_GOALS"),
                finishedFb
            )
        )
        val legacyEntity = com.example.data.BetSlipEntity(
            id = 99, createdAtMillis = 5000L, cycleLabel = "CICLO", slipCategory = "S1",
            title = "Boletim Legado",
            selectionsSummary = "Benfica vs Porto • Mais de 2.5 Golos @ 1.85\nArsenal vs Chelsea → Dupla Hipótese 1X @ 1.32",
            combinedOdd = 2.44, stake = 5.0, isFreebet = true, expectedValue = 1.5, trueProbability = 0.50
        )
        val parsedLegacy = settler.parseLegacySummaryToLegs(legacyEntity)
        assertEquals(2, parsedLegacy.size)
        assertEquals("Benfica", parsedLegacy[0].homeTeam)
        assertEquals("Porto", parsedLegacy[0].awayTeam)

        // 3. Active Market Sentiment + Value Odds (+EV) + Top-6 Exact Scorelines + 1P/2P Win/Draw
        val valueMatch = RawMatchData(
            id = "val_1", dataHoraWet = "2026-12-01 20:00 WET", competicao = "Liga Portugal",
            equipaCasa = "Sporting CP", equipaFora = "Estoril",
            xgCasaEstimado = 2.35, xgForaEstimado = 0.75, lesoesChave = "Sem baixas relevantes",
            eloCasaEstimado = 1830.0, eloForaEstimado = 1520.0,
            odd1 = 1.68, oddX = 4.20, odd2 = 6.20, oddOver25 = 1.92, oddUnder35 = 1.55, oddBtts = 2.05,
            marketSentimentNote = "Consenso forte a favor do Sporting CP com momento ofensivo alto."
        )
        val cautionMatch = valueMatch.copy(
            id = "val_2",
            marketSentimentNote = "Cautela: armadilha de mercado com várias lesões e rotação no onze."
        )
        val valAnalysis = QuantEngine.analyzeMatch(valueMatch)
        val cautAnalysis = QuantEngine.analyzeMatch(cautionMatch)
        assertEquals("Top exact scorelines must include Top 6", 6, valAnalysis.topScorelines.size)
        assertTrue("Top-3 exact score coverage must be positive", valAnalysis.exactScoreTop3CoverageProb in 0.15..0.65)
        assertTrue("Value odds scanner must flag mispriced +EV markets", valAnalysis.valueOddsMarkets.isNotEmpty())
        assertTrue(
            "Active sentiment must adjust Home λ higher on strong consensus than on caution trap",
            valAnalysis.adjustedLambdaHome > cautAnalysis.adjustedLambdaHome
        )

        val halfProfile = com.example.quant.ProTipsterEngine.computeFootballHalfTimeProfile(valAnalysis)
        val sum1H = halfProfile.prob1HHome + halfProfile.prob1HDraw + halfProfile.prob1HAway
        val sum2H = halfProfile.prob2HHome + halfProfile.prob2HDraw + halfProfile.prob2HAway
        assertEquals("1P 1X2 probabilities must sum to 1.0", 1.0, sum1H, 0.02)
        assertEquals("2P 1X2 probabilities must sum to 1.0", 1.0, sum2H, 0.02)
        assertTrue("1P best pick recommendation must be populated", halfProfile.best1HResultLabel.isNotBlank())
        assertTrue("2P best pick recommendation must be populated", halfProfile.best2HResultLabel.isNotBlank())
        assertTrue("1P 1X probability must equal 1+X", halfProfile.prob1H1X >= halfProfile.prob1HHome)
        assertEquals("Top HT/FT combos must return Top 4", 4, halfProfile.topHtFtCombos.size)

        // 4. Tennis & ProSports D-1/D/D+1 date expansion & live-priority merge
        val tennisDs = com.example.data.EspnTennisDataSource()
        val expandedTennisDays = tennisDs.expandCompactDaysAround(listOf("2026-12-01"))
        assertTrue("Tennis date expansion must include D-1, D, and D+1", expandedTennisDays.size >= 3)

        val proDs = com.example.data.EspnProSportsDataSource()
        val expandedUsDays = proDs.expandCompactDaysForUsTimezone(listOf("2026-12-01"))
        assertTrue("US ProSports date expansion must include D-1, D, and D+1", expandedUsDays.size >= 3)
        val preNhl = org.json.JSONObject("""{"id":"nhl1","competitions":[{"status":{"type":{"state":"pre"}}}]}""")
        val liveNhl = org.json.JSONObject("""{"id":"nhl1","competitions":[{"status":{"type":{"state":"in"}}}]}""")
        assertTrue("Live NHL event must override pre NHL event", proDs.shouldReplaceEvent(preNhl, liveNhl))
        assertTrue("Pre NHL event must never override live NHL event", !proDs.shouldReplaceEvent(liveNhl, preNhl))
    }

    @Test
    fun v250_riskManagement_betclicMatchFinder_and_extraBasketTennisMultiples() {
        // 1. Automatic single-bet risk sizing across presets (2%, 3%, 5%, 10%)
        assertEquals(3.0, QuantEngine.computeSingleBetStake(StakeMode.REAL_BANKROLL, 100.0, 3.0), 1e-6)
        assertEquals(2.0, QuantEngine.computeSingleBetStake(StakeMode.REAL_BANKROLL, 100.0, 2.0), 1e-6)
        assertEquals(5.0, QuantEngine.computeSingleBetStake(StakeMode.REAL_BANKROLL, 100.0, 5.0), 1e-6)
        assertEquals(10.0, QuantEngine.computeSingleBetStake(StakeMode.REAL_BANKROLL, 100.0, 10.0), 1e-6)
        assertEquals(1.5, QuantEngine.computeSingleBetStake(StakeMode.REAL_BANKROLL, 50.0, 3.0), 1e-6)

        // 2. Betclic.pt Match Finder keyword extraction & league popularity boost
        assertEquals(
            "Benfica",
            com.example.quant.BetclicMatchFinderHelper.extractSearchKeyword("SL Benfica vs FC Porto", com.example.quant.SportMode.FOOTBALL)
        )
        assertEquals(
            "Lakers",
            com.example.quant.BetclicMatchFinderHelper.extractSearchKeyword("Los Angeles Lakers vs Denver Nuggets", com.example.quant.SportMode.BASKETBALL)
        )
        assertEquals(
            "Alcaraz",
            com.example.quant.BetclicMatchFinderHelper.extractSearchKeyword("Carlos Alcaraz vs Taylor Fritz", com.example.quant.SportMode.TENNIS)
        )
        assertTrue(
            "Major Betclic leagues must receive positive popularity tie-breaker",
            com.example.quant.BetclicMatchFinderHelper.betclicPopularityBonus(com.example.quant.SportMode.FOOTBALL, "UEFA Champions League") > 0.0
        )
        assertTrue(
            "NBA must receive positive popularity tie-breaker",
            com.example.quant.BetclicMatchFinderHelper.betclicPopularityBonus(com.example.quant.SportMode.BASKETBALL, "NBA") > 0.0
        )
        assertTrue(
            "ATP Tour must receive positive popularity tie-breaker",
            com.example.quant.BetclicMatchFinderHelper.betclicPopularityBonus(com.example.quant.SportMode.TENNIS, "ATP Masters 1000") > 0.0
        )
        val path = com.example.quant.BetclicMatchFinderHelper.formatBetclicPath(
            sport = com.example.quant.SportMode.BASKETBALL,
            competition = "NBA",
            kickoffWet = "2026-12-02 23:30 WET",
            marketLabel = "Mais de 218.5 Pontos",
            isEn = false
        )
        assertTrue("Betclic path must include sport, competition and kickoff", path.contains("Basquetebol") && path.contains("NBA") && path.contains("23:30"))

        // 3. 3 Extra Multiples for Basketball & Tennis with automatic 3% stake
        val bkMatches = listOf(
            com.example.quant.RawBasketballMatchData(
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
            com.example.quant.RawBasketballMatchData(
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
            com.example.quant.RawBasketballMatchData(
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
        ).map { com.example.quant.BasketballQuantEngine.analyzeMatch(it) }

        val tnMatches = listOf(
            com.example.quant.RawTennisMatchData(
                id = "tn1", dataHoraWet = "2026-12-02 15:00 WET", torneio = "ATP Masters 1000",
                ronda = "Quartos de Final", circuito = "ATP", superficie = com.example.quant.TennisSurface.HARD,
                bestOfSets = 3, jogador1 = "Carlos Alcaraz", jogador2 = "Taylor Fritz",
                ranking1 = 2, ranking2 = 10, serveHoldProb1 = 0.85, serveHoldProb2 = 0.80,
                surfaceNotes = "Hard rápido", totalGamesLine = 22.5, p1GameHandicapLine = -2.5,
                oddP1Ml = 1.38, oddP2Ml = 3.05, oddP1Set1 = 1.46, oddP2Set1 = 2.75,
                oddGamesOver = 1.88, oddGamesUnder = 1.88, oddP1GameHc = 1.88, oddP2GameHc = 1.88,
                oddP1StraightSets = 1.95, oddOverSets = 2.35, oddTiebreakYes = 1.95
            ),
            com.example.quant.RawTennisMatchData(
                id = "tn2", dataHoraWet = "2026-12-02 16:30 WET", torneio = "ATP Masters 1000",
                ronda = "Quartos de Final", circuito = "ATP", superficie = com.example.quant.TennisSurface.INDOOR,
                bestOfSets = 3, jogador1 = "Jannik Sinner", jogador2 = "Andrey Rublev",
                ranking1 = 1, ranking2 = 8, serveHoldProb1 = 0.88, serveHoldProb2 = 0.78,
                surfaceNotes = "Indoor dominante", totalGamesLine = 21.5, p1GameHandicapLine = -3.5,
                oddP1Ml = 1.28, oddP2Ml = 3.65, oddP1Set1 = 1.35, oddP2Set1 = 3.15,
                oddGamesOver = 1.90, oddGamesUnder = 1.88, oddP1GameHc = 1.88, oddP2GameHc = 1.88,
                oddP1StraightSets = 1.72, oddOverSets = 2.55, oddTiebreakYes = 2.20
            ),
            com.example.quant.RawTennisMatchData(
                id = "tn3", dataHoraWet = "2026-12-02 18:00 WET", torneio = "WTA 1000",
                ronda = "Meia-Final", circuito = "WTA", superficie = com.example.quant.TennisSurface.HARD,
                bestOfSets = 3, jogador1 = "Iga Swiatek", jogador2 = "Jessica Pegula",
                ranking1 = 1, ranking2 = 6, serveHoldProb1 = 0.76, serveHoldProb2 = 0.69,
                surfaceNotes = "Consistência", totalGamesLine = 21.5, p1GameHandicapLine = -3.5,
                oddP1Ml = 1.40, oddP2Ml = 2.95, oddP1Set1 = 1.48, oddP2Set1 = 2.65,
                oddGamesOver = 1.86, oddGamesUnder = 1.92, oddP1GameHc = 1.88, oddP2GameHc = 1.88,
                oddP1StraightSets = 2.00, oddOverSets = 2.35, oddTiebreakYes = 2.55
            )
        ).map { com.example.quant.TennisQuantEngine.analyzeMatch(it) }

        val extras = com.example.quant.CrossSportMultiplesEngine.buildExtraMultiples(
            basketballMatches = bkMatches,
            tennisMatches = tnMatches,
            stakeMode = StakeMode.REAL_BANKROLL,
            totalBudget = 100.0,
            riskPercentPerBet = 3.0
        )
        assertEquals("Must build all 3 extra multiples (Basket, Tennis, Hybrid)", 3, extras.size)
        assertEquals(com.example.quant.CrossSportSlipType.BASKET_SAFE, extras[0].type)
        assertEquals(com.example.quant.CrossSportSlipType.TENNIS_ELITE, extras[1].type)
        assertEquals(com.example.quant.CrossSportSlipType.BASKET_TENNIS_COMBO, extras[2].type)
        extras.forEach { slip ->
            assertEquals("Each extra multiple must use 3% risk stake (3.00€)", 3.0, slip.stake, 1e-6)
            assertTrue("Each extra multiple must have >= 2 legs", slip.selections.size >= 2)
            assertTrue("Combined odd must be > 1.20", slip.combinedOdd > 1.20)
            assertTrue("Combined prob must be in (0, 1)", slip.combinedTrueProb in 0.05..0.99)
        }
        assertTrue(
            "Hybrid combo must mix Basketball and Tennis legs",
            extras[2].selections.any { it.sport == com.example.quant.SportMode.BASKETBALL } &&
                extras[2].selections.any { it.sport == com.example.quant.SportMode.TENNIS }
        )
    }
}
