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

    private val FOOTBALL_MAJOR_KEYWORDS = listOf(
        "liga portugal", "primeira liga", "premier league", "laliga", "la liga",
        "serie a", "bundesliga", "ligue 1", "champions league", "europa league",
        "conference league", "taça de portugal", "taca de portugal", "fa cup",
        "copa del rey", "eredivisie", "brasileirão", "brasileirao", "championship"
    )

    private val BASKETBALL_MAJOR_KEYWORDS = listOf(
        "nba", "euroleague", "euroliga", "eurocup", "acb", "liga endesa",
        "wnba", "ncaa", "fiba", "bbl", "lnb", "liga betclic"
    )

    private val TENNIS_MAJOR_KEYWORDS = listOf(
        "atp", "wta", "grand slam", "australian open", "roland garros",
        "wimbledon", "us open", "masters", "davis cup", "united cup", "finals"
    )

    private val PRO_MAJOR_KEYWORDS = listOf(
        "nhl", "nfl", "mlb", "ufc"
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
     * Gentle tie-breaker bonus (+0.045) for major leagues always featured on Betclic.pt
     * so popular, easy-to-find matches win ties against minor leagues with similar probability.
     */
    fun betclicPopularityBonus(sport: SportMode, competition: String): Double {
        val norm = competition.lowercase(Locale.ROOT)
        val hits = when (sport) {
            SportMode.FOOTBALL -> FOOTBALL_MAJOR_KEYWORDS.any { norm.contains(it) }
            SportMode.BASKETBALL -> BASKETBALL_MAJOR_KEYWORDS.any { norm.contains(it) }
            SportMode.TENNIS -> TENNIS_MAJOR_KEYWORDS.any { norm.contains(it) }
            else -> PRO_MAJOR_KEYWORDS.any { norm.contains(it) }
        }
        return if (hits) 0.045 else 0.0
    }

    /**
     * Extracts the cleanest, highest-recall single keyword to paste straight into
     * Betclic.pt's search box (e.g., "Los Angeles Lakers vs Denver Nuggets" -> "Lakers",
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
            // In Tennis, player surname is uniquely searchable on Betclic (e.g., "Alcaraz", "Sinner")
            SportMode.TENNIS -> {
                val surname = tokens.lastOrNull { it.length >= 3 } ?: tokens.last()
                surname
            }
            // In Basketball / US Pro Sports, team nickname (last word like "Lakers", "Celtics", "Bruins") is cleanest
            SportMode.BASKETBALL, SportMode.HOCKEY, SportMode.AMERICAN_FOOTBALL, SportMode.BASEBALL -> {
                val nickname = tokens.lastOrNull { it.length >= 3 && it.lowercase(Locale.ROOT) !in setOf("fc", "bc", "cb", "club") }
                    ?: tokens.last()
                nickname
            }
            SportMode.MMA -> tokens.lastOrNull { it.length >= 3 } ?: tokens.last()
            // In Football, skip generic prefixes like "SL", "FC", "SC" and pick the distinctive club name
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
     * Compact Betclic navigation guide showing Sport › Competition › Kickoff/Live › Market Category.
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
        badgePt = "MÚLTIPLA EXTRA 1 • 🏀 BASKET SEGURO",
        badgeEn = "EXTRA MULTIPLE 1 • 🏀 SAFE BASKETBALL"
    ),
    TENNIS_ELITE(
        code = "EXTRA_TENNIS_ELITE",
        badgePt = "MÚLTIPLA EXTRA 2 • 🎾 TÉNIS ELITE",
        badgeEn = "EXTRA MULTIPLE 2 • 🎾 ELITE TENNIS"
    ),
    BASKET_TENNIS_COMBO(
        code = "EXTRA_BASKET_TENNIS_COMBO",
        badgePt = "MÚLTIPLA EXTRA 3 • 🏀+🎾 COMBO HÍBRIDA",
        badgeEn = "EXTRA MULTIPLE 3 • 🏀+🎾 HYBRID COMBO"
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
 * Generates 3 dedicated extra multiples focused on Basketball & Tennis games
 * (1 Basket Safe, 1 Tennis Elite, 1 Cross-Sport Basket + Tennis Hybrid) so users
 * always have high-probability Basket & Tennis tickets ready alongside Football.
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

        // EXTRA 1: Basketball Safe Multiple (2-3 safest NBA/EuroLeague/NCAA picks)
        val basketSafeLegs = selectBasketSafeLegs(basketHealthy, maxLegs = 3)
        if (basketSafeLegs.size >= 2) {
            slips.add(
                createCrossSlip(
                    type = CrossSportSlipType.BASKET_SAFE,
                    title = "Múltipla Extra Basket • Pontos Seguros & Favoritos",
                    subtitle = "Seleções de Basquetebol de alta probabilidade priorizando ligas Betclic (NBA/Euroliga/NCAA)",
                    selections = basketSafeLegs,
                    stake = stake,
                    stakeMode = stakeMode
                )
            )
        }

        // EXTRA 2: Tennis Elite Multiple (2-3 highest probability ATP/WTA Winner / ≥1 Set legs)
        val tennisEliteLegs = selectTennisEliteLegs(tennisHealthy, maxLegs = 3)
        if (tennisEliteLegs.size >= 2) {
            slips.add(
                createCrossSlip(
                    type = CrossSportSlipType.TENNIS_ELITE,
                    title = "Múltipla Extra Ténis • Vencedores & ≥1 Set",
                    subtitle = "Encontros ATP/WTA de maior probabilidade real sem handicaps arriscados",
                    selections = tennisEliteLegs,
                    stake = stake,
                    stakeMode = stakeMode
                )
            )
        }

        // EXTRA 3: Cross-Sport Hybrid Combo (2 Basket + 2 Tennis, or 3+ legs if one sport is thin)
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
                        "Múltipla Extra Híbrida • Basket & Ténis"
                    } else if (comboLegs.first().sport == SportMode.BASKETBALL) {
                        "Múltipla Extra Basket • Valor & 1.ª Parte"
                    } else {
                        "Múltipla Extra Ténis • 1.º Set & Jogos Seguros"
                    },
                    subtitle = if (hasBoth) {
                        "Combinada cruzada de Basquetebol + Ténis com gestão automática de risco"
                    } else {
                        "Alternativa diversificada com mercados de valor e fácil localização na Betclic"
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
        val nonCaution = open.filter { it.sentiment.level != SentimentLevel.CAUTION }
        return if (nonCaution.size >= 2) nonCaution else open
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
                .filter { it.market in allowed && it.trueProbability >= 0.66 && it.odd >= 1.16 }
                .maxByOrNull { eval ->
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, m.rawMatch.competicao)
                    (eval.trueProbability * 1.25) + (m.sentiment.score / 100.0) * 0.30 + (eval.edge * 0.90) + pop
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
            leg.trueProbability * 1.25 + (leg.sentimentScore / 100.0) * 0.30 + leg.edge * 0.8 +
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
                .filter { it.market in allowed && it.trueProbability >= 0.64 && it.odd >= 1.15 }
                .maxByOrNull { eval ->
                    val mlBonus = if (eval.market == TennisMarketType.P1_ML || eval.market == TennisMarketType.P2_ML) 0.04 else 0.0
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, "${m.rawMatch.circuito} ${m.rawMatch.torneio}")
                    (eval.trueProbability * 1.30) + (m.sentiment.score / 100.0) * 0.32 + (eval.edge * 0.85) + mlBonus + pop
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
            leg.trueProbability * 1.30 + (leg.sentimentScore / 100.0) * 0.32 + leg.edge * 0.8 +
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
            BasketballMarketType.HT_OVER_SAFE_SD,
            BasketballMarketType.Q1_OVER_SAFE_SD,
            BasketballMarketType.HOME_ML,
            BasketballMarketType.AWAY_ML,
            BasketballMarketType.OVER_SAFE_1SD
        )
        val tennisComboAllowed = setOf(
            TennisMarketType.P1_ML,
            TennisMarketType.P2_ML,
            TennisMarketType.P1_SET1,
            TennisMarketType.P2_SET1,
            TennisMarketType.GAMES_SAFE_OVER,
            TennisMarketType.P1_WIN_A_SET,
            TennisMarketType.P2_WIN_A_SET
        )

        val basketPicks = basketPool.mapNotNull { m ->
            val pick = m.markets
                .filter { it.market in basketComboAllowed && it.trueProbability >= 0.62 && it.odd in 1.18..2.35 }
                .maxByOrNull { eval ->
                    val fresh = if (m.rawMatch.id !in preferUnusedBasketIds) 0.08 else 0.0
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, m.rawMatch.competicao)
                    eval.trueProbability * 1.15 + (m.sentiment.score / 100.0) * 0.25 + eval.edge * 1.10 + fresh + pop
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
            leg.trueProbability + leg.edge + fresh +
                BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.BASKETBALL, leg.competition)
        }

        val tennisPicks = tennisPool.mapNotNull { m ->
            val pick = m.markets
                .filter { it.market in tennisComboAllowed && it.trueProbability >= 0.60 && it.odd in 1.18..2.35 }
                .maxByOrNull { eval ->
                    val fresh = if (m.rawMatch.id !in preferUnusedTennisIds) 0.08 else 0.0
                    val pop = BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, "${m.rawMatch.circuito} ${m.rawMatch.torneio}")
                    eval.trueProbability * 1.15 + (m.sentiment.score / 100.0) * 0.25 + eval.edge * 1.10 + fresh + pop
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
            leg.trueProbability + leg.edge + fresh +
                BetclicMatchFinderHelper.betclicPopularityBonus(SportMode.TENNIS, leg.competition)
        }

        return when {
            basketPicks.isNotEmpty() && tennisPicks.isNotEmpty() -> {
                val bTake = basketPicks.take(2)
                val tTake = tennisPicks.take(2)
                (bTake + tTake).take(4)
            }
            basketPicks.size >= 2 -> basketPicks.take(3)
            tennisPicks.size >= 2 -> tennisPicks.take(3)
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
