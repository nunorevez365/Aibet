package com.example.quant

import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * Helper utilities to make every slip leg effortless to locate inside Betclic.pt
 * and gently prioritize major Betclic-featured leagues over obscure competitions.
 */
object BetclicMatchFinderHelper {

    private val FOOTBALL_TIER1_KEYWORDS = listOf(
        "liga portugal", "primeira liga", "liga portugal 2", "taça de portugal", "taca de portugal",
        "taça da liga", "taca da liga", "premier league", "championship", "fa cup", "efl cup",
        "laliga", "la liga", "copa del rey", "serie a", "serie b", "coppa italia",
        "bundesliga", "2. bundesliga", "dfb-pokal", "ligue 1", "ligue 2", "coupe de france",
        "champions league", "europa league", "conference league", "nations league",
        "eredivisie", "pro league", "bélgica", "belgica", "süper lig", "super lig", "turquia",
        "premiership", "escócia", "escocia", "grécia", "grecia", "suíça", "suica",
        "áustria", "austria", "dinamarca", "polónia", "polonia", "ekstraklasa",
        "brasileirão", "brasileirao", "libertadores", "sudamericana", "argentina",
        "arábia saudita", "arabia saudita", "saudi", "mls", "liga mx", "euro", "mundial"
    )

    private val FOOTBALL_TIER2_BOOKIE_KEYWORDS = listOf(
        "league one", "league two", "eerste divisie", "eliteserien", "noruega",
        "allsvenskan", "suécia", "suecia", "chéquia", "chequia", "roménia", "romenia",
        "j1 league", "japão", "k league", "coreia", "a-league", "austrália",
        "copa do brasil", "colômbia", "chile", "uruguai", "equador", "peru",
        "wsl", "liga f", "frauen-bundesliga", "champions f", "amigáveis internacionais"
    )

    private val BASKETBALL_TIER1_KEYWORDS = listOf(
        "nba", "euroleague", "euroliga", "eurocup", "acb", "liga endesa",
        "wnba", "fiba", "bbl", "lnb", "liga betclic", "nbl"
    )

    private val BASKETBALL_TIER2_KEYWORDS = listOf(
        "ncaa div. i", "mens-college-basketball"
    )

    private val TENNIS_MAJOR_KEYWORDS = listOf(
        "atp", "wta", "grand slam", "australian open", "roland garros",
        "wimbledon", "us open", "masters", "davis cup", "united cup", "finals", "challenger"
    )

    private val PRO_MAJOR_KEYWORDS = listOf(
        "nhl", "nfl", "mlb", "ufc"
    )

    private val OBSCURE_NON_BOOKIE_KEYWORDS = listOf(
        "ncaa f.", "ncaa women", "women's college", "womens college", "womens-college",
        "g league", "g-league", "nba-development", "college-hockey", "college-baseball",
        "u19", "u20", "u21", "u23", "sub-19", "sub-20", "sub-21", "sub-23",
        "youth", "reserve", "primavera", "national league", "expansion", "femenil"
    )

    private val TEAM_PREFIX_TOKENS = setOf(
        "fc", "sl", "sc", "cf", "ac", "as", "cd", "ud", "rc", "rcd", "ca", "sd", "fk", "sk",
        "club", "clube", "sport", "sporting", "atletico", "atlético", "real", "inter",
        "deportivo", "olympique", "borussia", "eintracht", "vfl", "vfb", "tsv", "sv", "rb",
        "los", "las", "san", "new", "golden", "oklahoma", "utah", "portland", "indiana",
        "sacramento", "minnesota", "cleveland", "milwaukee", "philadelphia", "brooklyn",
        "washington", "charlotte", "orlando", "detroit", "houston", "memphis", "phoenix",
        "denver", "dallas", "boston", "miami", "chicago", "atlanta", "toronto", "detroit"
    )

    /**
     * Normalizes accents/diacritics so searches like "vitoria", "atletico", "sao paulo"
     * match "Vitória SC", "Atlético Madrid", "São Paulo" immediately.
     */
    fun normalizeSearchText(text: String): String {
        val decomposed = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
            .trim()
    }

    /**
     * Returns true for obscure/college/reserve leagues that are typically NOT listed
     * on Betclic.pt or Betano.pt.
     */
    fun isObscureNonBookieLeague(competition: String): Boolean {
        val norm = competition.lowercase(Locale.ROOT)
        return OBSCURE_NON_BOOKIE_KEYWORDS.any { norm.contains(it) }
    }

    /**
     * Returns true when a competition belongs to the core verified Betclic.pt & Betano.pt
     * Portuguese bookmaker catalog so users can reliably find the match in seconds.
     */
    fun isBetclicBetanoPtVerified(sport: SportMode, competition: String): Boolean {
        val norm = competition.lowercase(Locale.ROOT)
        if (isObscureNonBookieLeague(norm)) return false
        return when (sport) {
            SportMode.FOOTBALL -> FOOTBALL_TIER1_KEYWORDS.any { norm.contains(it) } ||
                FOOTBALL_TIER2_BOOKIE_KEYWORDS.any { norm.contains(it) }
            SportMode.BASKETBALL -> BASKETBALL_TIER1_KEYWORDS.any { norm.contains(it) }
            SportMode.TENNIS -> TENNIS_MAJOR_KEYWORDS.any { norm.contains(it) }
            else -> PRO_MAJOR_KEYWORDS.any { norm.contains(it) }
        }
    }

    /**
     * Priority bonus for verified Betclic.pt & Betano.pt competitions, and penalty for
     * obscure non-bookie leagues so every generated slip is effortless to find and place.
     */
    fun betclicPopularityBonus(sport: SportMode, competition: String): Double {
        val norm = competition.lowercase(Locale.ROOT)
        if (isObscureNonBookieLeague(norm)) return -0.09
        return when (sport) {
            SportMode.FOOTBALL -> when {
                FOOTBALL_TIER1_KEYWORDS.any { norm.contains(it) } -> 0.065
                FOOTBALL_TIER2_BOOKIE_KEYWORDS.any { norm.contains(it) } -> 0.025
                else -> -0.04
            }
            SportMode.BASKETBALL -> when {
                BASKETBALL_TIER1_KEYWORDS.any { norm.contains(it) } -> 0.075
                BASKETBALL_TIER2_KEYWORDS.any { norm.contains(it) } -> 0.01
                else -> -0.06
            }
            SportMode.TENNIS -> if (TENNIS_MAJOR_KEYWORDS.any { norm.contains(it) }) 0.06 else 0.0
            else -> if (PRO_MAJOR_KEYWORDS.any { norm.contains(it) }) 0.065 else -0.05
        }
    }

    /**
     * Extracts the cleanest, highest-recall single keyword to paste straight into
     * Betclic.pt / Betano.pt's search box (e.g., "Los Angeles Lakers vs Denver Nuggets" -> "Lakers",
     * "SL Benfica vs FC Porto" -> "Benfica", "Carlos Alcaraz vs Taylor Fritz" -> "Alcaraz").
     */
    fun extractSearchKeyword(matchLabel: String, sport: SportMode = SportMode.FOOTBALL): String {
        val firstSide = matchLabel
            .split(Regex("\\s+vs\\.?\\s+|\\s+x\\s+|\\s+-\\s+", RegexOption.IGNORE_CASE))
            .firstOrNull()
            ?.trim()
            .orEmpty()
        if (firstSide.isBlank()) return matchLabel.trim()

        val cleaned = firstSide
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("[^\\p{L}\\p{N}\\s'-]"), " ")
            .trim()
        val tokens = cleaned.split(Regex("\\s+")).filter { it.length >= 2 }
        if (tokens.isEmpty()) return firstSide

        return when (sport) {
            SportMode.TENNIS -> {
                val surname = tokens.lastOrNull { it.length >= 3 } ?: tokens.last()
                surname
            }
            SportMode.BASKETBALL, SportMode.HOCKEY, SportMode.AMERICAN_FOOTBALL, SportMode.BASEBALL -> {
                val nickname = tokens.lastOrNull { it.length >= 3 && it.lowercase(Locale.ROOT) !in setOf("fc", "bc", "cb", "club") }
                    ?: tokens.last()
                nickname
            }
            SportMode.MMA -> tokens.lastOrNull { it.length >= 3 } ?: tokens.last()
            SportMode.FOOTBALL -> {
                val distinctive = tokens.firstOrNull { token ->
                    val low = token.lowercase(Locale.ROOT)
                    token.length >= 4 && low !in setOf("club", "clube", "real", "sport", "deportivo", "olympique", "atletico", "atlético", "united", "city", "saint", "santa")
                } ?: tokens.firstOrNull { it.length >= 3 && it.lowercase(Locale.ROOT) !in TEAM_PREFIX_TOKENS }
                    ?: tokens.maxByOrNull { it.length }
                    ?: tokens.first()
                distinctive
            }
        }
    }

    /**
     * Compact Betclic / Betano PT navigation guide showing Sport › Competition › Kickoff/Live › Market Category.
     */
    fun formatBetclicPath(
        sport: SportMode,
        competition: String,
        kickoffWet: String,
        marketLabel: String,
        isEn: Boolean = false
    ): String {
        val sportLabel = when (sport) {
            SportMode.FOOTBALL -> if (isEn) "⚽ Football" else "⚽ Futebol"
            SportMode.BASKETBALL -> if (isEn) "🏀 Basketball" else "🏀 Basquetebol"
            SportMode.TENNIS -> if (isEn) "🎾 Tennis" else "🎾 Ténis"
            SportMode.HOCKEY -> if (isEn) "🏒 Hockey" else "🏒 Hóquei"
            SportMode.AMERICAN_FOOTBALL -> "🏈 NFL"
            SportMode.BASEBALL -> "⚾ MLB"
            SportMode.MMA -> "🥊 UFC/MMA"
        }
        val cleanComp = competition.trim().ifBlank { if (isEn) "Main" else "Principal" }
        val timeShort = extractCompactTime(kickoffWet)
        val marketCat = inferBetclicMarketCategory(sport, marketLabel, isEn)
        return listOf(sportLabel, cleanComp, timeShort, marketCat)
            .filter { it.isNotBlank() }
            .joinToString(" › ")
    }

    private fun extractCompactTime(kickoffWet: String): String {
        val trimmed = kickoffWet.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.contains("LIVE", ignoreCase = true) || trimmed.contains("AO VIVO", ignoreCase = true)) {
            return "🔴 LIVE"
        }
        val hm = Regex("(\\d{2}:\\d{2})").find(trimmed)?.groupValues?.getOrNull(1)
        val dm = Regex("(\\d{2}/\\d{2})").find(trimmed)?.groupValues?.getOrNull(1)
        return when {
            dm != null && hm != null -> "$dm $hm"
            hm != null -> hm
            else -> trimmed.take(14)
        }
    }

    private fun inferBetclicMarketCategory(sport: SportMode, marketLabel: String, isEn: Boolean): String {
        val lower = marketLabel.lowercase(Locale.ROOT)
        return when (sport) {
            SportMode.FOOTBALL -> when {
                lower.contains("dupla") || lower.contains("1x") || lower.contains("x2") || lower.contains("12") ->
                    if (isEn) "Double Chance" else "Dupla Hipótese"
                lower.contains("ambas") || lower.contains("btts") ->
                    if (isEn) "Both Teams Score" else "Ambas Marcam"
                lower.contains("golos") || lower.contains("mais") || lower.contains("menos") || lower.contains("over") || lower.contains("under") ->
                    if (isEn) "Total Goals" else "Total de Golos"
                else -> if (isEn) "Match Result (1X2)" else "Resultado (1X2)"
            }
            SportMode.BASKETBALL -> when {
                lower.contains("q1") || lower.contains("quarto") ->
                    if (isEn) "1st Quarter" else "1.º Quarto"
                lower.contains("1ªp") || lower.contains("1.ª") || lower.contains("half") ->
                    if (isEn) "1st Half" else "1.ª Parte"
                lower.contains("ml") || lower.contains("vencedor") ->
                    if (isEn) "Winner (incl. OT)" else "Vencedor"
                lower.contains("hc") || lower.contains("handicap") ->
                    "Handicap"
                else -> if (isEn) "Total Points" else "Total de Pontos"
            }
            SportMode.TENNIS -> when {
                lower.contains("≥1 set") || lower.contains("1 set") ->
                    if (isEn) "To Win a Set" else "Vence um Set"
                lower.contains("1.º set") || lower.contains("1st set") ->
                    if (isEn) "1st Set Winner" else "Vencedor 1.º Set"
                lower.contains("exatos") || lower.contains("sets") ->
                    if (isEn) "Set Betting" else "Sets"
                lower.contains("jogos") || lower.contains("jg") || lower.contains("games") ->
                    if (isEn) "Total Games" else "Total de Jogos"
                else -> if (isEn) "Match Winner" else "Vencedor"
            }
            else -> if (isEn) "Main Markets" else "Mercados Principais"
        }
    }
}

enum class CrossSportSlipType(val code: String, val badgePt: String, val badgeEn: String) {
    BASKET_SAFE(
        code = "EXTRA_BASKET_SAFE",
        badgePt = "MÚLTIPLA EXTRA 1 • 🏀 BASKET PRECISÃO",
        badgeEn = "EXTRA MULTIPLE 1 • 🏀 PRECISION BASKET"
    ),
    TENNIS_ELITE(
        code = "EXTRA_TENNIS_ELITE",
        badgePt = "MÚLTIPLA EXTRA 2 • 🎾 TÉNIS ELITE",
        badgeEn = "EXTRA MULTIPLE 2 • 🎾 ELITE TENNIS"
    ),
    BASKET_TENNIS_COMBO(
        code = "EXTRA_BASKET_TENNIS_COMBO",
        badgePt = "MÚLTIPLA EXTRA 3 • 🏀+🎾 COMBO PRECISÃO",
        badgeEn = "EXTRA MULTIPLE 3 • 🏀+🎾 PRECISION COMBO"
    )
}

data class CrossSportLeg(
    val sport: SportMode,
    val matchId: String,
    val matchLabel: String,
    val competition: String,
    val kickoffWet: String,
    val marketCode: String,
    val lineLabel: String,
    val numericLine: Double,
    val odd: Double,
    val trueProbability: Double,
    val edge: Double,
    val sentimentScore: Int,
    val isLive: Boolean = false
)

data class CrossSportSlip(
    val type: CrossSportSlipType,
    val title: String,
    val subtitle: String,
    val selections: List<CrossSportLeg>,
    val combinedOdd: Double,
    val combinedTrueProb: Double,
    val stake: Double,
    val stakeMode: StakeMode,
    val potentialGrossReturn: Double,
    val potentialNetProfit: Double,
    val expectedValue: Double,
    val edgePercent: Double
)

/**
 * Generates 3 high-consistency extra multiples focused on Betclic.pt & Betano.pt Basketball & Tennis
 * (2-leg Basket Precision, 2-leg Tennis Elite, 2-3 leg Cross-Sport Precision Combo) designed for
 * high daily win-rate rather than low-probability lotteries.
 */
object CrossSportMultiplesEngine {

    fun buildExtraMultiples(
        basketballMatches: List<BasketballMatchAnalysis>,
        tennisMatches: List<TennisMatchAnalysis>,
        stakeMode: StakeMode,
        totalBudget: Double,
        riskPercentPerBet: Double = QuantEngine.DEFAULT_RISK_PERCENT_PER_BET
    ): List<CrossSportSlip> {
        val stake = QuantEngine.computeSingleBetStake(stakeMode, totalBudget, riskPercentPerBet)
        val slips = mutableListOf<CrossSportSlip>()

        val basketHealthy = filterHealthyBasket(basketballMatches)
        val tennisHealthy = filterHealthyTennis(tennisMatches)

        // EXTRA 1: Basketball Precision Double (2 highest-probability Betclic/Betano PT picks)
        val basketSafeLegs = selectBasketSafeLegs(basketHealthy, maxLegs = 2)
        if (basketSafeLegs.size >= 2) {
            slips.add(
                createCrossSlip(
                    type = CrossSportSlipType.BASKET_SAFE,
                    title = "Múltipla Extra Basket • Dupla de Precisão",
                    subtitle = "2 seleções de Basquetebol de altíssima probabilidade em ligas Betclic/Betano PT",
                    selections = basketSafeLegs,
                    stake = stake,
                    stakeMode = stakeMode
                )
            )
        }

        // EXTRA 2: Tennis Elite Double (2 highest probability ATP/WTA Winner / ≥1 Set legs)
        val tennisEliteLegs = selectTennisEliteLegs(tennisHealthy, maxLegs = 2)
        if (tennisEliteLegs.size >= 2) {
            slips.add(
                createCrossSlip(
                    type = CrossSportSlipType.TENNIS_ELITE,
                    title = "Múltipla Extra Ténis • Dupla Elite ATP/WTA",
                    subtitle = "2 encontros ATP/WTA de maior probabilidade real sem handicaps arriscados",
                    selections = tennisEliteLegs,
                    stake = stake,
                    stakeMode = stakeMode
                )
            )
        }

        // EXTRA 3: Cross-Sport Precision Combo (max 3 high-probability legs across Basket + Tennis)
        val usedBasketIds = basketSafeLegs.map { it.matchId }.toSet()
        val usedTennisIds = tennisEliteLegs.map { it.matchId }.toSet()
        val comboLegs = selectHybridBasketTennisLegs(
            basketPool = basketHealthy,
            tennisPool = tennisHealthy,
            preferUnusedBasketIds = usedBasketIds,
            preferUnusedTennisIds = usedTennisIds
        )
        if (comboLegs.size >= 2) {
            val hasBoth = comboLegs.any { it.sport == SportMode.BASKETBALL } &&
                comboLegs.any { it.sport == SportMode.TENNIS }
            slips.add(
                createCrossSlip(
                    type = CrossSportSlipType.BASKET_TENNIS_COMBO,
                    title = if (hasBoth) {
                        "Múltipla Extra Híbrida • Basket & Ténis (${comboLegs.size} jogos)"
                    } else if (comboLegs.first().sport == SportMode.BASKETBALL) {
                        "Múltipla Extra Basket • Valor & 1.ª Parte"
                    } else {
                        "Múltipla Extra Ténis • 1.º Set & Jogos Seguros"
                    },
                    subtitle = if (hasBoth) {
                        "Combinada de precisão (${comboLegs.size} seleções) Basket + Ténis focada em consistência diária"
                    } else {
                        "Alternativa diversificada de alta taxa de acerto em ligas Betclic/Betano PT"
                    },
                    selections = comboLegs,
                    stake = stake,
                    stakeMode = stakeMode
                )
            )
        }

        return slips
    }

    private fun filterHealthyBasket(matches: List<BasketballMatchAnalysis>): List<BasketballMatchAnalysis> {
        val open = matches.filter { m ->
            if (!m.rawMatch.isLive) return@filter true
            val upper = m.rawMatch.liveScoreText.uppercase(Locale.ROOT)
            !(upper.contains("Q4") || upper.contains("4TH") || upper.contains("OT"))
        }.ifEmpty { matches }
        val bookieVerified = open.filter {
            BetclicMatchFinderHelper.isBetclicBetanoPtVerified(SportMode.BASKETBALL, it.rawMatch.competicao)
        }.let { if (it.size >= 2) it else open.filter { m -> !BetclicMatchFinderHelper.isObscureNonBookieLeague(m.rawMatch.competicao) }.ifEmpty { open } }
        val nonCaution = bookieVerified.filter { it.sentiment.level != SentimentLevel.CAUTION }
        return if (nonCaution.size >= 2) nonCaution else bookieVerified
    }

    private fun filterHealthyTennis(matches: List<TennisMatchAnalysis>): List<TennisMatchAnalysis> {
        val nonCaution = matches.filter { it.sentiment.level != SentimentLevel.CAUTION }
        return if (nonCaution.size >= 2) nonCaution else matches
    }

    private fun selectBasketSafeLegs(
        pool: List<BasketballMatchAnalysis>,
        maxLegs: Int
    ): List<CrossSportLeg> {
        val allowed = setOf(
            BasketballMarketType.OVER_SAFE_1SD,
            BasketballMarketType.ALT_TOTAL_SAFE,
            BasketballMarketType.OVER_ULTRA_SAFE_SD,
            BasketballMarketType.HOME_ML,
            BasketballMarketType.AWAY_ML
        )
        return pool.mapNotNull { m ->
            val best = m.markets
                .filter { it.market in allowed && it.trueProbability >= 0.72 && it.odd >= 1.16 }
                .maxByOrNull { eval ->
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, m.rawMatch.competicao)
                    (eval.trueProbability * 1.45) + (m.sentiment.score / 100.0) * 0.30 + (eval.edge * 0.90) + pop
                }
                ?: m.markets.firstOrNull { it.market == BasketballMarketType.OVER_SAFE_1SD }
                ?: m.markets.firstOrNull { it.market == BasketballMarketType.ALT_TOTAL_SAFE }
            best?.let { eval ->
                CrossSportLeg(
                    sport = SportMode.BASKETBALL,
                    matchId = eval.matchId,
                    matchLabel = eval.matchLabel,
                    competition = eval.competition,
                    kickoffWet = eval.kickoffWet,
                    marketCode = eval.market.name,
                    lineLabel = eval.lineLabel,
                    numericLine = eval.numericLine,
                    odd = eval.odd,
                    trueProbability = eval.trueProbability,
                    edge = eval.edge,
                    sentimentScore = eval.sentimentScore,
                    isLive = m.rawMatch.isLive
                )
            }
        }.sortedByDescending { leg ->
            leg.trueProbability * 1.40 + (leg.sentimentScore / 100.0) * 0.30 + leg.edge * 0.8 +
                BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, leg.competition)
        }.take(min(maxLegs, max(2, pool.size)))
    }

    private fun selectTennisEliteLegs(
        pool: List<TennisMatchAnalysis>,
        maxLegs: Int
    ): List<CrossSportLeg> {
        val allowed = setOf(
            TennisMarketType.P1_ML,
            TennisMarketType.P2_ML,
            TennisMarketType.P1_WIN_A_SET,
            TennisMarketType.P2_WIN_A_SET,
            TennisMarketType.GAMES_SAFE_OVER
        )
        return pool.mapNotNull { m ->
            val best = m.markets
                .filter { it.market in allowed && it.trueProbability >= 0.68 && it.odd >= 1.15 }
                .maxByOrNull { eval ->
                    val mlBonus = if (eval.market == TennisMarketType.P1_ML || eval.market == TennisMarketType.P2_ML) 0.04 else 0.0
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, "${m.rawMatch.circuito} ${m.rawMatch.torneio}")
                    (eval.trueProbability * 1.45) + (m.sentiment.score / 100.0) * 0.32 + (eval.edge * 0.85) + mlBonus + pop
                }
                ?: m.markets.filter { it.market in allowed }.maxByOrNull { it.trueProbability }
            best?.let { eval ->
                CrossSportLeg(
                    sport = SportMode.TENNIS,
                    matchId = eval.matchId,
                    matchLabel = eval.matchLabel,
                    competition = eval.competition,
                    kickoffWet = eval.kickoffWet,
                    marketCode = eval.market.name,
                    lineLabel = eval.lineLabel,
                    numericLine = eval.numericLine,
                    odd = eval.odd,
                    trueProbability = eval.trueProbability,
                    edge = eval.edge,
                    sentimentScore = eval.sentimentScore,
                    isLive = m.rawMatch.isLive
                )
            }
        }.sortedByDescending { leg ->
            leg.trueProbability * 1.45 + (leg.sentimentScore / 100.0) * 0.32 + leg.edge * 0.8 +
                BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, leg.competition)
        }.take(min(maxLegs, max(2, pool.size)))
    }

    private fun selectHybridBasketTennisLegs(
        basketPool: List<BasketballMatchAnalysis>,
        tennisPool: List<TennisMatchAnalysis>,
        preferUnusedBasketIds: Set<String>,
        preferUnusedTennisIds: Set<String>
    ): List<CrossSportLeg> {
        val basketComboAllowed = setOf(
            BasketballMarketType.ALT_TOTAL_SAFE,
            BasketballMarketType.OVER_SAFE_1SD,
            BasketballMarketType.HT_OVER_SAFE_SD,
            BasketballMarketType.Q1_OVER_SAFE_SD,
            BasketballMarketType.HOME_ML,
            BasketballMarketType.AWAY_ML
        )
        val tennisComboAllowed = setOf(
            TennisMarketType.P1_ML,
            TennisMarketType.P2_ML,
            TennisMarketType.P1_WIN_A_SET,
            TennisMarketType.P2_WIN_A_SET,
            TennisMarketType.GAMES_SAFE_OVER,
            TennisMarketType.P1_SET1,
            TennisMarketType.P2_SET1
        )

        val basketPicks = basketPool.mapNotNull { m ->
            val pick = m.markets
                .filter { it.market in basketComboAllowed && it.trueProbability >= 0.68 && it.odd in 1.18..2.15 }
                .maxByOrNull { eval ->
                    val fresh = if (m.rawMatch.id !in preferUnusedBasketIds) 0.08 else 0.0
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, m.rawMatch.competicao)
                    eval.trueProbability * 1.30 + (m.sentiment.score / 100.0) * 0.25 + eval.edge * 1.05 + fresh + pop
                }
                ?: m.markets.firstOrNull { it.market == BasketballMarketType.ALT_TOTAL_SAFE }
            pick?.let { eval ->
                CrossSportLeg(
                    sport = SportMode.BASKETBALL,
                    matchId = eval.matchId,
                    matchLabel = eval.matchLabel,
                    competition = eval.competition,
                    kickoffWet = eval.kickoffWet,
                    marketCode = eval.market.name,
                    lineLabel = eval.lineLabel,
                    numericLine = eval.numericLine,
                    odd = eval.odd,
                    trueProbability = eval.trueProbability,
                    edge = eval.edge,
                    sentimentScore = eval.sentimentScore,
                    isLive = m.rawMatch.isLive
                )
            }
        }.sortedByDescending { leg ->
            val fresh = if (leg.matchId !in preferUnusedBasketIds) 0.10 else 0.0
            leg.trueProbability * 1.25 + leg.edge + fresh +
                BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, leg.competition)
        }

        val tennisPicks = tennisPool.mapNotNull { m ->
            val pick = m.markets
                .filter { it.market in tennisComboAllowed && it.trueProbability >= 0.66 && it.odd in 1.18..2.15 }
                .maxByOrNull { eval ->
                    val fresh = if (m.rawMatch.id !in preferUnusedTennisIds) 0.08 else 0.0
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, "${m.rawMatch.circuito} ${m.rawMatch.torneio}")
                    eval.trueProbability * 1.30 + (m.sentiment.score / 100.0) * 0.25 + eval.edge * 1.05 + fresh + pop
                }
                ?: m.markets.filter { it.market in tennisComboAllowed }.maxByOrNull { it.trueProbability }
            pick?.let { eval ->
                CrossSportLeg(
                    sport = SportMode.TENNIS,
                    matchId = eval.matchId,
                    matchLabel = eval.matchLabel,
                    competition = eval.competition,
                    kickoffWet = eval.kickoffWet,
                    marketCode = eval.market.name,
                    lineLabel = eval.lineLabel,
                    numericLine = eval.numericLine,
                    odd = eval.odd,
                    trueProbability = eval.trueProbability,
                    edge = eval.edge,
                    sentimentScore = eval.sentimentScore,
                    isLive = m.rawMatch.isLive
                )
            }
        }.sortedByDescending { leg ->
            val fresh = if (leg.matchId !in preferUnusedTennisIds) 0.10 else 0.0
            leg.trueProbability * 1.25 + leg.edge + fresh +
                BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, leg.competition)
        }

        // Precision 3-leg cap (e.g., 2 best Basket + 1 best Tennis or 1 Basket + 2 Tennis) for high hit-rate!
        return when {
            basketPicks.isNotEmpty() && tennisPicks.isNotEmpty() -> {
                val topBasket = basketPicks.first()
                val topTennis = tennisPicks.first()
                val thirdCandidates = listOfNotNull(basketPicks.getOrNull(1), tennisPicks.getOrNull(1))
                    .filter { it.trueProbability >= 0.68 }
                    .maxByOrNull { it.trueProbability + it.edge }
                listOfNotNull(topBasket, topTennis, thirdCandidates)
            }
            basketPicks.size >= 2 -> basketPicks.take(2)
            tennisPicks.size >= 2 -> tennisPicks.take(2)
            else -> emptyList()
        }
    }

    private fun createCrossSlip(
        type: CrossSportSlipType,
        title: String,
        subtitle: String,
        selections: List<CrossSportLeg>,
        stake: Double,
        stakeMode: StakeMode
    ): CrossSportSlip {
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

        return CrossSportSlip(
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
            edgePercent = edgePct
        )
    }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
}
