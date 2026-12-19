package com.example.quant

enum class TemporalCycle(
    val code: String,
    val title: String,
    val daySpanLabel: String,
    val targetCompetitions: String
) {
    CYCLE_A_MIDWEEK(
        code = "CICLO A",
        title = "Ciclo A • Meio da Semana",
        daySpanLabel = "Segunda a Quinta",
        targetCompetitions = "UEFA Champions League, Europa League, Conference League, Taças Nacionais e jornadas intercalares oficiais"
    ),
    CYCLE_B_WEEKEND(
        code = "CICLO B",
        title = "Ciclo B • Fim de Semana",
        daySpanLabel = "Sexta a Domingo",
        targetCompetitions = "Liga Portugal Betclic, Premier League, LaLiga, Bundesliga, Serie A e Ligue 1"
    )
}

data class TemporalCycleInfo(
    val cycle: TemporalCycle,
    val currentTimeWet: String,
    val timezoneLabel: String,
    val startDateIso: String,
    val endDateIso: String,
    val exactDatesIso: List<String>
)

enum class CyclePreset(val label: String) {
    WEEKEND_FRI_SUN("Sex–Dom"),
    MIDWEEK_MON_THU("Seg–Qui"),
    TODAY("Hoje"),
    CUSTOM("Personalizado")
}

data class SelectableDay(
    val isoDate: String,
    val shortWeekday: String,
    val dayMonth: String,
    val isWeekend: Boolean
)

enum class StakeMode(val label: String) {
    FREEBET("Modo Freebet"),
    REAL_BANKROLL("Banca Real")
}

enum class SentimentLevel(val label: String, val badgeText: String) {
    STRONG_CONSENSUS("Forte Consenso", "Consenso Forte"),
    FAVORABLE("Tendência Favorável", "Tendência Favorável"),
    BALANCED("Mercado Equilibrado", "Equilibrado"),
    CAUTION("Divergência / Cautela", "Cautela")
}

data class MarketSentimentInfo(
    val level: SentimentLevel,
    val score: Int, // 0..100
    val favoredSide: String,
    val summary: String
)

enum class MarketType(val code: String, val displayName: String) {
    HOME_WIN("1", "Vitória Casa (1)"),
    DRAW("X", "Empate (X)"),
    AWAY_WIN("2", "Vitória Fora (2)"),
    DOUBLE_CHANCE_1X("1X", "Dupla Hipótese 1X"),
    DOUBLE_CHANCE_X2("X2", "Dupla Hipótese X2"),
    DOUBLE_CHANCE_12("12", "Dupla Hipótese 12"),
    OVER_15("Mais 1.5", "Mais de 1.5 Golos"),
    OVER_25("Mais 2.5", "Mais de 2.5 Golos"),
    UNDER_25("Menos 2.5", "Menos de 2.5 Golos"),
    UNDER_35("Menos 3.5", "Menos de 3.5 Golos"),
    BTTS("BTTS Sim", "Ambas Marcam (Sim)"),
    BTTS_NO("BTTS Não", "Ambas Marcam (Não)")
}

data class RawMatchData(
    val id: String,
    val dataHoraWet: String,
    val competicao: String,
    val equipaCasa: String,
    val equipaFora: String,
    val xgCasaEstimado: Double,
    val xgForaEstimado: Double,
    val lesoesChave: String,
    val eloCasaEstimado: Double = 1650.0,
    val eloForaEstimado: Double = 1620.0,
    val odd1: Double,
    val oddX: Double,
    val odd2: Double,
    val oddOver25: Double,
    val oddUnder35: Double,
    val oddBtts: Double,
    val fontesVerificadas: List<String> = emptyList(),
    val kickoffMillis: Long = 0L,
    val isLive: Boolean = false,
    val liveScoreText: String = "",
    val isKickoffElapsedNoFeed: Boolean = false,
    val marketSentimentScore: Int = 60,
    val marketSentimentNote: String = ""
)

data class MarketEvaluation(
    val matchId: String,
    val matchLabel: String,
    val competition: String,
    val kickoffWet: String,
    val market: MarketType,
    val odd: Double,
    val trueProbability: Double,
    val impliedProbability: Double,
    val edge: Double,
    val evPerEuroReal: Double,
    val evPerEuroFreebet: Double,
    val quarterKellyFraction: Double,
    val sentimentScore: Int = 60,
    val customCode: String? = null,
    val customDisplayName: String? = null,
    val isLive: Boolean = false,
    val liveScoreText: String = "",
    val liveWorthinessNote: String = ""
) {
    val isPositiveEdge: Boolean get() = edge > 0.0
    val isValueOdd: Boolean get() = edge >= 0.025 && trueProbability >= 0.40 && odd >= 1.25
    val valueOddBadge: String?
        get() = when {
            edge >= 0.04 && odd >= 1.25 -> "VALOR +${String.format(java.util.Locale.US, "%.1f", edge * 100.0)}%"
            edge >= 0.02 && odd >= 1.25 -> "+EV ${String.format(java.util.Locale.US, "%.1f", edge * 100.0)}%"
            else -> null
        }
    val effectiveCode: String get() = customCode ?: market.code
    val effectiveDisplayName: String get() = customDisplayName ?: market.displayName
}

data class ScorelineProb(
    val homeGoals: Int,
    val awayGoals: Int,
    val probability: Double
) {
    val fairBetclicOdd: Double
        get() = (1.0 / (probability.coerceIn(0.01, 0.50) * 1.06)).coerceIn(2.20, 80.0)
}

data class MatchQuantAnalysis(
    val rawMatch: RawMatchData,
    val adjustedLambdaHome: Double,
    val adjustedLambdaAway: Double,
    val eloDiffWithHomeAdvantage: Double,
    val eloExpectedHomeScore: Double,
    val scoreMatrix12x12: List<List<Double>>,
    val prob1: Double,
    val probX: Double,
    val prob2: Double,
    val probOver15: Double,
    val probOver25: Double,
    val probUnder25: Double,
    val probUnder35: Double,
    val probBtts: Double,
    val sentiment: MarketSentimentInfo,
    val markets: List<MarketEvaluation>,
    val bestValueMarket: MarketEvaluation?,
    val safestMarkets: List<MarketEvaluation>,
    val topScorelines: List<ScorelineProb>,
    val valueOddsMarkets: List<MarketEvaluation> = emptyList(),
    val exactScoreTop3CoverageProb: Double = 0.0
)

enum class BetSlipType(val code: String, val badge: String) {
    VALUE_EV("VALUE_EV", "BOLETIM 1 • ÂNCORA"),
    SOLID_BASE("SOLID_BASE", "BOLETIM 2 • PROTEÇÃO"),
    ALL_IN_LEVERAGE("ALL_IN_LEVERAGE", "BOLETIM 3 • GOLOS"),
    PRECISION_4("PRECISION_4", "BOLETIM 4 • CONSENSO"),
    VALUE_5("VALUE_5", "BOLETIM 5 • VALOR +EV"),
    OPPORTUNITY_6("OPPORTUNITY_6", "BOLETIM 6 • TENDÊNCIA")
}

data class GeneratedSlip(
    val type: BetSlipType,
    val title: String,
    val subtitle: String,
    val selections: List<MarketEvaluation>,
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

data class MonteCarloReport(
    val iterations: Int,
    val probAtLeastOneWin: Double,
    val probSlip1Win: Double,
    val probSlip2Win: Double,
    val probSlip3Win: Double,
    val probAllThreeWin: Double,
    val expectedNetReturn: Double,
    val expectedRoiPercent: Double,
    val percentile95Return: Double,
    val bankrollProtectedAmount: Double,
    val totalDeployedStake: Double,
    val histogramLabels: List<String>,
    val histogramFrequencies: List<Float>,
    val slipCount: Int = 3,
    val probMajorityWin: Double = probAllThreeWin,
    val probPositiveDay: Double = 0.0,
    val probDailyTarget10: Double = 0.0,
    val winsNeededForTarget10: Int = 4
)

data class GroundingSource(
    val title: String,
    val uri: String
)

data class GroundedFetchResult(
    val cycleInfo: TemporalCycleInfo,
    val matches: List<RawMatchData>,
    val sources: List<GroundingSource>,
    val searchQueries: List<String>,
    val modelSummaryNote: String
)

data class AnalysisBundle(
    val cycleInfo: TemporalCycleInfo,
    val stakeMode: StakeMode,
    val totalBudget: Double,
    val matches: List<MatchQuantAnalysis>,
    val slip1: GeneratedSlip,
    val slip2: GeneratedSlip,
    val slip3Base: GeneratedSlip,
    val slip3Full: GeneratedSlip,
    val monteCarloBase: MonteCarloReport,
    val monteCarloFull: MonteCarloReport,
    val groundingSources: List<GroundingSource>,
    val searchQueries: List<String>,
    val modelSummaryNote: String,
    val adaptiveProfile: AdaptiveLearningProfile = AdaptiveLearningProfile.DEFAULT,
    val slips: List<GeneratedSlip> = listOf(slip1, slip2, slip3Base),
    val uniqueMatchCount: Int = 0,
    val repeatedMatchCount: Int = 0
)

enum class BetStatus(val dbValue: String, val label: String) {
    PENDING("PENDING", "Pendente"),
    WON("WON", "Ganho"),
    LOST("LOST", "Perdido");

    companion object {
        fun fromDb(value: String): BetStatus = entries.firstOrNull { it.dbValue == value } ?: PENDING
    }
}

data class RoiSummary(
    val totalSlips: Int,
    val settledCount: Int,
    val wonCount: Int,
    val lostCount: Int,
    val pendingCount: Int,
    val winRatePercent: Double,
    val totalStakedReal: Double,
    val totalNetProfit: Double,
    val roiPercent: Double,
    val freebetNetProfit: Double,
    val equityCurvePoints: List<Double>
)
