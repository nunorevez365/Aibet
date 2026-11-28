package com.example.quant

/**
 * Unified high-precision quantitative models for additional Betclic.pt sports available
 * in ESPN's official public live API:
 * - NHL Ice Hockey (Poisson 0..10 Goal Matrix + 3x20m Periods + Regulation 1X2 + Puck Line)
 * - NFL & NCAA American Football (Gaussian Total/Margin + 4x15m Quarters + Halftime Lock + Spread)
 * - MLB Baseball (Poisson/Normal Runs + 9 Innings + F5 + Run Line)
 * - UFC / MMA (Logistic Elo/Record Win Model + Rounds Over/Under + Fight Goes Distance)
 */
enum class ProSportMarketType(val code: String, val displayName: String) {
    HOME_ML("Venc. Casa", "Vencedor Casa / Lutador 1"),
    AWAY_ML("Venc. Fora", "Vencedor Fora / Lutador 2"),
    REG_HOME("1 (Reg.)", "Casa (Tempo Reg.)"),
    REG_DRAW("X (Reg.)", "Empate (Tempo Reg.)"),
    REG_AWAY("2 (Reg.)", "Fora (Tempo Reg.)"),
    REG_DC_1X("1X Reg.", "Dupla Hipótese 1X (Reg.)"),
    REG_DC_X2("X2 Reg.", "Dupla Hipótese X2 (Reg.)"),
    TOTAL_OVER("Mais Linha", "Total — Mais"),
    TOTAL_UNDER("Menos Linha", "Total — Menos"),
    SAFE_OVER("Mais Seguro", "Mais Seguro (−σ)"),
    SAFE_UNDER("Menos Seguro", "Menos Seguro (+σ)"),
    HOME_SPREAD("HC Casa", "Handicap Casa"),
    AWAY_SPREAD("HC Fora", "Handicap Fora"),
    BTTS_YES("Ambas Marcam", "Ambas Equipas Marcam"),
    HOME_TEAM_OVER("Casa Mais", "Total Equipa Casa — Mais"),
    AWAY_TEAM_OVER("Fora Mais", "Total Equipa Fora — Mais"),
    FIRST_PERIOD_OVER("1.º Per. Mais", "1.º Período / 1.ª Parte — Mais"),
    GOES_DISTANCE("Decisão", "Combate Vai à Decisão"),
    INSIDE_DISTANCE("Antes Limite", "Termina Antes do Limite")
}

data class RawProSportMatchData(
    val id: String,
    val sport: SportMode,
    val dataHoraWet: String,
    val competicao: String,
    val equipaCasa: String,
    val equipaFora: String,
    val expectedHome: Double,
    val expectedAway: Double,
    val homeWinRate: Double,
    val awayWinRate: Double,
    val notes: String,
    val totalLine: Double,
    val homeSpreadLine: Double, // Negative = Home favored
    val oddHomeMl: Double,
    val oddAwayMl: Double,
    val oddHomeSpread: Double,
    val oddAwaySpread: Double,
    val oddTotalOver: Double,
    val oddTotalUnder: Double,
    val fontesVerificadas: List<String> = emptyList(),
    val kickoffMillis: Long = 0L,
    val isLive: Boolean = false,
    val liveScoreText: String = "",
    val homePeriodScores: List<Int> = emptyList(),
    val awayPeriodScores: List<Int> = emptyList(),
    val regulationPeriods: Int = 3,
    val periodMinutes: Int = 20,
    val marketSentimentScore: Int = 60,
    val marketSentimentNote: String = ""
)

data class ProSportPeriodRow(
    val label: String,
    val status: LivePeriodStatus,
    val homeValue: Double,
    val awayValue: Double,
    val totalValue: Double
)

data class ProSportLiveTelemetry(
    val isLive: Boolean,
    val sport: SportMode,
    val homeScore: Int,
    val awayScore: Int,
    val periodNumber: Int,
    val periodLabel: String,
    val elapsedFraction: Double,
    val isMidpointBreak: Boolean,
    val liveProjectedHome: Double,
    val liveProjectedAway: Double,
    val liveProjectedTotal: Double,
    val remainingStdDev: Double,
    val liveSafeOverLine: Double,
    val liveSafeOverProb: Double,
    val liveHomeWinProb: Double,
    val liveAwayWinProb: Double,
    val paceDeltaVsPre: Double,
    val paceStatusLabel: String,
    val liveHeadline: String,
    val periods: List<ProSportPeriodRow>,
    val firstHalfHome: Double,
    val firstHalfAway: Double,
    val secondHalfHome: Double,
    val secondHalfAway: Double
)

data class ProSportMarketEvaluation(
    val matchId: String,
    val sport: SportMode,
    val matchLabel: String,
    val competition: String,
    val kickoffWet: String,
    val market: ProSportMarketType,
    val lineLabel: String,
    val numericLine: Double,
    val odd: Double,
    val trueProbability: Double,
    val impliedProbability: Double,
    val edge: Double,
    val evPerEuroReal: Double,
    val evPerEuroFreebet: Double,
    val quarterKellyFraction: Double
)

data class ProSportMatchAnalysis(
    val rawMatch: RawProSportMatchData,
    val projectedHome: Double,
    val projectedAway: Double,
    val projectedTotal: Double,
    val totalStdDev: Double,
    val marginStdDev: Double,
    val probHomeMl: Double,
    val probAwayMl: Double,
    val probRegDraw: Double,
    val markets: List<ProSportMarketEvaluation>,
    val bestValueMarket: ProSportMarketEvaluation?,
    val bestSafeMarket: ProSportMarketEvaluation?,
    val sentiment: MarketSentimentInfo
)

data class ProSportSlip(
    val type: BetSlipType,
    val sport: SportMode,
    val title: String,
    val subtitle: String,
    val selections: List<ProSportMarketEvaluation>,
    val combinedOdd: Double,
    val combinedTrueProb: Double,
    val stake: Double,
    val stakeMode: StakeMode,
    val potentialGrossReturn: Double,
    val potentialNetProfit: Double,
    val expectedValue: Double,
    val edgePercent: Double,
    val isFullLeverageVariant: Boolean = false
)

data class ProSportFetchResult(
    val sport: SportMode,
    val cycleInfo: TemporalCycleInfo,
    val matches: List<RawProSportMatchData>,
    val sources: List<GroundingSource>,
    val searchQueries: List<String>,
    val modelSummaryNote: String
)

data class ProSportAnalysisBundle(
    val sport: SportMode,
    val cycleInfo: TemporalCycleInfo,
    val stakeMode: StakeMode,
    val totalBudget: Double,
    val matches: List<ProSportMatchAnalysis>,
    val slip1: ProSportSlip,
    val slip2: ProSportSlip,
    val slip3Base: ProSportSlip,
    val slip3Full: ProSportSlip,
    val monteCarloBase: MonteCarloReport,
    val monteCarloFull: MonteCarloReport,
    val groundingSources: List<GroundingSource>,
    val searchQueries: List<String>,
    val modelSummaryNote: String
)

enum class ProSportCheckerScope(val label: String) {
    TOTAL("Total"),
    HANDICAP("Handicap"),
    HOME_TEAM("Casa"),
    AWAY_TEAM("Fora"),
    SECOND_HALF("2.ª Parte / Resto")
}
