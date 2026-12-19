package com.example.quant

enum class SportMode(val label: String, val shortLabel: String) {
    FOOTBALL("Futebol", "Futebol"),
    BASKETBALL("Basquetebol", "Basquet"),
    TENNIS("Ténis", "Ténis"),
    HOCKEY("Hóquei NHL", "Hóquei"),
    AMERICAN_FOOTBALL("NFL / NCAA", "NFL"),
    BASEBALL("Basebol MLB", "Basebol"),
    MMA("UFC / MMA", "UFC");

    val isExtraProSport: Boolean
        get() = this == HOCKEY || this == AMERICAN_FOOTBALL || this == BASEBALL || this == MMA
}

enum class BasketballMarketType(val code: String, val displayName: String) {
    OVER_ULTRA_SAFE_SD("Mais Ultra", "Mais Pontos Ultra-Seguro"),
    OVER_SAFE_1SD("Mais Seguro", "Mais Pontos Seguro"),
    ALT_TOTAL_SAFE("Mais Margem", "Mais Pontos Equilibrado"),
    HT_OVER_SAFE_SD("1ªP Segura", "1.ª Parte Mais Seguro"),
    Q1_OVER_SAFE_SD("Q1 Seguro", "1.º Quarto Mais Seguro"),
    TOTAL_OVER("Mais Pts", "Total Jogo — Mais"),
    TOTAL_UNDER("Menos Pts", "Total Jogo — Menos"),
    HOME_ML("ML Casa", "Vencedor Casa (c/ Prol.)"),
    AWAY_ML("ML Fora", "Vencedor Fora (c/ Prol.)"),
    Q1_OVER("Q1 Mais", "1.º Quarto — Mais"),
    Q1_UNDER("Q1 Menos", "1.º Quarto — Menos"),
    HT_OVER("1ªP Mais", "1.ª Parte — Mais"),
    HOME_TEAM_OVER("Casa Pts", "Pontos Casa — Mais"),
    HOME_SPREAD("HC Casa", "Handicap Casa"),
    AWAY_SPREAD("HC Fora", "Handicap Fora")
}

data class RawBasketballMatchData(
    val id: String,
    val dataHoraWet: String,
    val competicao: String,
    val equipaCasa: String,
    val equipaFora: String,
    val expectedPtsHome: Double,
    val expectedPtsAway: Double,
    val paceNotes: String,
    val homeWinRate: Double,
    val awayWinRate: Double,
    val isNbaFormat: Boolean = true,
    // Betclic.pt editable lines & odds
    val totalLine: Double,
    val homeSpreadLine: Double, // Negative if home is favored, e.g. -5.5
    val q1TotalLine: Double,
    val htTotalLine: Double,
    val homeTeamTotalLine: Double,
    val altSafeTotalLine: Double,
    val oddHomeMl: Double,
    val oddAwayMl: Double,
    val oddHomeSpread: Double,
    val oddAwaySpread: Double,
    val oddTotalOver: Double,
    val oddTotalUnder: Double,
    val oddQ1Over: Double,
    val oddQ1Under: Double,
    val oddHtOver: Double,
    val oddHomeTeamOver: Double,
    val oddAltSafeOver: Double,
    val fontesVerificadas: List<String> = emptyList(),
    val kickoffMillis: Long = 0L,
    val isLive: Boolean = false,
    val liveScoreText: String = "",
    val homePeriodScores: List<Int> = emptyList(),
    val awayPeriodScores: List<Int> = emptyList(),
    val regulationPeriods: Int = if (isNbaFormat) 4 else 2,
    val periodMinutes: Int = if (isNbaFormat) 12 else 20,
    val marketSentimentScore: Int = 60,
    val marketSentimentNote: String = ""
)

data class QuarterProjection(
    val quarterLabel: String,
    val homePoints: Double,
    val awayPoints: Double,
    val totalPoints: Double,
    val marginHome: Double
)

data class SafeOverTier(
    val tierLabel: String,      // e.g. "Ultra-Seguro (−1.5σ)"
    val sigmaLabel: String,     // e.g. "−1.5σ"
    val linePoints: Double,     // e.g. 205.5
    val probability: Double,    // e.g. 0.933
    val estimatedOdd: Double    // e.g. 1.13
)

data class BasketballMarketEvaluation(
    val matchId: String,
    val matchLabel: String,
    val competition: String,
    val kickoffWet: String,
    val market: BasketballMarketType,
    val lineLabel: String,
    val numericLine: Double,
    val odd: Double,
    val trueProbability: Double,
    val impliedProbability: Double,
    val edge: Double,
    val evPerEuroReal: Double,
    val evPerEuroFreebet: Double,
    val quarterKellyFraction: Double,
    val sentimentScore: Int = 60,
    val isLive: Boolean = false,
    val liveScoreText: String = ""
) {
    val isPositiveEdge: Boolean get() = edge > 0.0
}

data class BasketballMatchAnalysis(
    val rawMatch: RawBasketballMatchData,
    val projectedHomeTotal: Double,
    val projectedAwayTotal: Double,
    val projectedCombinedTotal: Double,
    val projectedHomeMargin: Double,
    val totalStdDev: Double,
    val safeOverTiers: List<SafeOverTier>,
    val quarters: List<QuarterProjection>,
    val firstHalfHome: Double,
    val firstHalfAway: Double,
    val probHomeWin: Double,
    val probAwayWin: Double,
    val sentiment: MarketSentimentInfo,
    val marginBuckets: List<Pair<String, Float>>,
    val markets: List<BasketballMarketEvaluation>,
    val bestValueMarket: BasketballMarketEvaluation?
)

data class BasketballFetchResult(
    val cycleInfo: TemporalCycleInfo,
    val matches: List<RawBasketballMatchData>,
    val sources: List<GroundingSource>,
    val searchQueries: List<String>,
    val modelSummaryNote: String
)

data class BasketballSlip(
    val type: BetSlipType,
    val title: String,
    val subtitle: String,
    val selections: List<BasketballMarketEvaluation>,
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

data class BasketballAnalysisBundle(
    val cycleInfo: TemporalCycleInfo,
    val stakeMode: StakeMode,
    val totalBudget: Double,
    val matches: List<BasketballMatchAnalysis>,
    val slip1: BasketballSlip,
    val slip2: BasketballSlip,
    val slip3Base: BasketballSlip,
    val slip3Full: BasketballSlip,
    val monteCarloBase: MonteCarloReport,
    val monteCarloFull: MonteCarloReport,
    val groundingSources: List<GroundingSource>,
    val searchQueries: List<String>,
    val modelSummaryNote: String,
    val slips: List<BasketballSlip> = listOf(slip1, slip2, slip3Base),
    val uniqueMatchCount: Int = 0,
    val repeatedMatchCount: Int = 0
)
