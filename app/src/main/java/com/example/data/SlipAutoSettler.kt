package com.example.data

import android.util.Log
import com.example.quant.AdaptiveQuantCalibrator
import com.example.quant.SportMode
import com.example.quant.TrackedLegRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

private const val TAG = "SlipAutoSettler"

enum class LegOutcome { WON, LOST, PENDING }

data class FinishedEventScore(
    val eventId: String,
    val sport: SportMode,
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: Int,
    val awayScore: Int,
    val homeHalfScore: Int? = null,
    val awayHalfScore: Int? = null,
    val homePeriodScores: List<Int> = emptyList(),
    val awayPeriodScores: List<Int> = emptyList(),
    val winnerHome: Boolean? = null,
    val statusDetail: String = "FT"
) {
    val totalScore: Int get() = homeScore + awayScore
    val secondHalfHome: Int? get() = homeHalfScore?.let { (homeScore - it).coerceAtLeast(0) }
    val secondHalfAway: Int? get() = awayHalfScore?.let { (awayScore - it).coerceAtLeast(0) }
}

data class SlipSettlementSummary(
    val checkedSlips: Int,
    val settledWon: Int,
    val settledLost: Int,
    val stillPending: Int,
    val message: String
)

/**
 * Automatically verifies PENDING slips saved in Room against official ESPN finished ("post")
 * scoreboards across Football, Basketball, Tennis, Hockey, NFL, Baseball, and MMA.
 * Grades every leg deterministically and settles WON/LOST so [AdaptiveQuantCalibrator] can
 * self-adapt the prediction algorithm automatically.
 */
class SlipAutoSettler {

    suspend fun settlePendingSlips(
        pendingSlips: List<BetSlipEntity>,
        onSlipSettled: suspend (id: Long, status: String, report: String, autoSettled: Boolean) -> Unit
    ): SlipSettlementSummary = withContext(Dispatchers.IO) {
        if (pendingSlips.isEmpty()) {
            return@withContext SlipSettlementSummary(
                checkedSlips = 0,
                settledWon = 0,
                settledLost = 0,
                stillPending = 0,
                message = "Sem boletins pendentes para verificar."
            )
        }

        // Collect all sports & compact dates needed across pending slips
        val parsedBySlipId = LinkedHashMap<Long, List<TrackedLegRecord>>()
        val neededSports = LinkedHashSet<SportMode>()
        val neededCompactDates = LinkedHashSet<String>()

        val todayIso = todayPortugalIso()
        val yesterdayIso = shiftIsoDate(todayIso, -1)

        for (slip in pendingSlips) {
            val legs = AdaptiveQuantCalibrator.decodeLegsJson(slip.legsJson).ifEmpty {
                parseLegacySummaryToLegs(slip)
            }
            parsedBySlipId[slip.id] = legs
            for (leg in legs) {
                val sport = runCatching { SportMode.valueOf(leg.sport) }.getOrDefault(SportMode.FOOTBALL)
                neededSports.add(sport)
                val baseDate = leg.kickoffIsoDate.takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
                    ?: slipDateFromCreated(slip.createdAtMillis)
                addDateWindowCompact(baseDate, neededCompactDates)
            }
            // Always also include yesterday & today to cover recently completed fixtures
            addDateWindowCompact(yesterdayIso, neededCompactDates)
            addDateWindowCompact(todayIso, neededCompactDates)
        }

        // Cap date queries so verification completes in ~3–5 seconds
        val cappedDates = neededCompactDates.toList().sortedDescending().take(6)
        val finishedBySport = fetchFinishedResultsForSports(neededSports, cappedDates)

        var wonTotal = 0
        var lostTotal = 0
        var stillPending = 0

        for (slip in pendingSlips) {
            val legs = parsedBySlipId[slip.id].orEmpty()
            if (legs.isEmpty()) {
                stillPending++
                continue
            }

            val legResults = mutableListOf<Pair<LegOutcome, String>>()
            for (leg in legs) {
                val sport = runCatching { SportMode.valueOf(leg.sport) }.getOrDefault(SportMode.FOOTBALL)
                val pool = finishedBySport[sport].orEmpty()
                val matched = findFinishedMatch(leg, pool)
                if (matched == null) {
                    legResults.add(LegOutcome.PENDING to "⏳ ${leg.homeTeam} vs ${leg.awayTeam} (a aguardar resultado final)")
                } else {
                    val outcome = gradeLeg(leg, matched)
                    val scoreTag = formatScoreTag(matched)
                    val icon = when (outcome) {
                        LegOutcome.WON -> "✅"
                        LegOutcome.LOST -> "❌"
                        LegOutcome.PENDING -> "⏳"
                    }
                    legResults.add(outcome to "$icon ${matched.homeTeam} $scoreTag ${matched.awayTeam} • ${leg.marketLabel}")
                }
            }

            val hasLoss = legResults.any { it.first == LegOutcome.LOST }
            val allWon = legResults.isNotEmpty() && legResults.all { it.first == LegOutcome.WON }
            val reportText = legResults.joinToString("\n") { it.second }

            when {
                hasLoss -> {
                    lostTotal++
                    onSlipSettled(slip.id, "LOST", reportText, true)
                }
                allWon -> {
                    wonTotal++
                    onSlipSettled(slip.id, "WON", reportText, true)
                }
                else -> {
                    stillPending++
                    val doneCount = legResults.count { it.first != LegOutcome.PENDING }
                    if (doneCount > 0 && reportText != slip.settlementReport) {
                        onSlipSettled(slip.id, "PENDING", reportText, false)
                    }
                }
            }
        }

        val summaryMsg = when {
            wonTotal + lostTotal > 0 ->
                "Verificação automática concluída: $wonTotal ganho(s), $lostTotal perdido(s), $stillPending pendente(s). Motor IA atualizado!"
            else ->
                "Verificação automática concluída: $stillPending boletim(ns) ainda a decorrer ou por iniciar."
        }

        SlipSettlementSummary(
            checkedSlips = pendingSlips.size,
            settledWon = wonTotal,
            settledLost = lostTotal,
            stillPending = stillPending,
            message = summaryMsg
        )
    }

    private suspend fun fetchFinishedResultsForSports(
        sports: Set<SportMode>,
        compactDates: List<String>
    ): Map<SportMode, List<FinishedEventScore>> {
        val resultMap = LinkedHashMap<SportMode, MutableList<FinishedEventScore>>()
        val semaphore = Semaphore(10)

        withTimeoutOrNull(9_500L) {
            coroutineScope {
                val jobs = mutableListOf<kotlinx.coroutines.Deferred<Pair<SportMode, List<FinishedEventScore>>>>()
                for (sport in sports) {
                    val endpoints = endpointsForSport(sport)
                    for (ep in endpoints) {
                        for (day in compactDates) {
                            jobs.add(
                                async {
                                    val url = "https://site.api.espn.com/apis/site/v2/sports/$ep/scoreboard?dates=$day&limit=350"
                                    val body = semaphore.withPermit { httpGet(url) }
                                    sport to if (body != null) parseFinishedEvents(sport, body) else emptyList()
                                }
                            )
                        }
                        // Also default scoreboard to capture recently completed tournament/UFC cards
                        jobs.add(
                            async {
                                val url = "https://site.api.espn.com/apis/site/v2/sports/$ep/scoreboard?limit=200"
                                val body = semaphore.withPermit { httpGet(url) }
                                sport to if (body != null) parseFinishedEvents(sport, body) else emptyList()
                            }
                        )
                    }
                }
                for ((sport, events) in jobs.awaitAll()) {
                    if (events.isNotEmpty()) {
                        resultMap.getOrPut(sport) { mutableListOf() }.addAll(events)
                    }
                }
            }
        }

        return resultMap.mapValues { (_, list) ->
            list.distinctBy { "${it.eventId}_${normalizeTeam(it.homeTeam)}_${normalizeTeam(it.awayTeam)}" }
        }
    }

    private fun endpointsForSport(sport: SportMode): List<String> = when (sport) {
        SportMode.FOOTBALL -> listOf("soccer/all")
        SportMode.BASKETBALL -> listOf("basketball/nba", "basketball/mens-college-basketball", "basketball/wnba", "basketball/nbl")
        SportMode.TENNIS -> listOf("tennis/atp", "tennis/wta")
        SportMode.HOCKEY -> listOf("hockey/nhl", "hockey/mens-college-hockey")
        SportMode.AMERICAN_FOOTBALL -> listOf("football/nfl", "football/college-football")
        SportMode.BASEBALL -> listOf("baseball/mlb")
        SportMode.MMA -> listOf("mma/ufc")
    }

    internal fun parseFinishedEvents(sport: SportMode, jsonBody: String): List<FinishedEventScore> {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return emptyList()
        val events = root.optJSONArray("events") ?: return emptyList()
        val out = mutableListOf<FinishedEventScore>()

        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            if (sport == SportMode.TENNIS) {
                parseFinishedTennisEvent(ev, out)
                continue
            }
            val comps = ev.optJSONArray("competitions") ?: continue
            for (c in 0 until comps.length()) {
                val comp = comps.optJSONObject(c) ?: continue
                val statusType = comp.optJSONObject("status")?.optJSONObject("type")
                    ?: ev.optJSONObject("status")?.optJSONObject("type")
                val state = statusType?.optString("state", "").orEmpty().lowercase(Locale.ROOT)
                val completed = statusType?.optBoolean("completed", false) == true
                if (state != "post" && !completed) continue

                val competitors = comp.optJSONArray("competitors") ?: continue
                if (competitors.length() < 2) continue

                var homeObj: JSONObject? = null
                var awayObj: JSONObject? = null
                for (k in 0 until competitors.length()) {
                    val item = competitors.optJSONObject(k) ?: continue
                    when (item.optString("homeAway", "").lowercase(Locale.ROOT)) {
                        "home" -> homeObj = item
                        "away" -> awayObj = item
                    }
                }
                if (homeObj == null || awayObj == null) {
                    homeObj = competitors.optJSONObject(0)
                    awayObj = competitors.optJSONObject(1)
                }
                if (homeObj == null || awayObj == null) continue

                val homeName = extractCompetitorName(homeObj)
                val awayName = extractCompetitorName(awayObj)
                if (homeName.isBlank() || awayName.isBlank()) continue

                val homeScore = homeObj.optString("score", "").trim().toIntOrNull()
                    ?: if (homeObj.optBoolean("winner", false)) 1 else 0
                val awayScore = awayObj.optString("score", "").trim().toIntOrNull()
                    ?: if (awayObj.optBoolean("winner", false)) 1 else 0
                val homePeriods = parsePeriodScores(homeObj.optJSONArray("linescores"))
                val awayPeriods = parsePeriodScores(awayObj.optJSONArray("linescores"))

                val homeHalf = when {
                    sport == SportMode.FOOTBALL && homePeriods.isNotEmpty() -> homePeriods[0]
                    sport == SportMode.BASKETBALL && homePeriods.size >= 2 -> homePeriods[0] + homePeriods[1]
                    else -> null
                }
                val awayHalf = when {
                    sport == SportMode.FOOTBALL && awayPeriods.isNotEmpty() -> awayPeriods[0]
                    sport == SportMode.BASKETBALL && awayPeriods.size >= 2 -> awayPeriods[0] + awayPeriods[1]
                    else -> null
                }
                val winnerHome = when {
                    homeObj.optBoolean("winner", false) -> true
                    awayObj.optBoolean("winner", false) -> false
                    homeScore != awayScore -> homeScore > awayScore
                    else -> null
                }

                val compId = comp.optString("id", ev.optString("id", ""))
                out.add(
                    FinishedEventScore(
                        eventId = compId,
                        sport = sport,
                        homeTeam = homeName,
                        awayTeam = awayName,
                        homeScore = homeScore,
                        awayScore = awayScore,
                        homeHalfScore = homeHalf,
                        awayHalfScore = awayHalf,
                        homePeriodScores = homePeriods,
                        awayPeriodScores = awayPeriods,
                        winnerHome = winnerHome,
                        statusDetail = statusType?.optString("shortDetail", "FT").orEmpty().ifBlank { "FT" }
                    )
                )
            }
        }
        return out
    }

    private fun parseFinishedTennisEvent(ev: JSONObject, out: MutableList<FinishedEventScore>) {
        fun consumeComps(comps: JSONArray?) {
            if (comps == null) return
            for (c in 0 until comps.length()) {
                val comp = comps.optJSONObject(c) ?: continue
                val statusType = comp.optJSONObject("status")?.optJSONObject("type")
                val state = statusType?.optString("state", "").orEmpty().lowercase(Locale.ROOT)
                val completed = statusType?.optBoolean("completed", false) == true
                if (state != "post" && !completed) continue

                val competitors = comp.optJSONArray("competitors") ?: continue
                if (competitors.length() < 2) continue
                val p1 = competitors.optJSONObject(0) ?: continue
                val p2 = competitors.optJSONObject(1) ?: continue
                val name1 = extractCompetitorName(p1)
                val name2 = extractCompetitorName(p2)
                if (name1.isBlank() || name2.isBlank()) continue

                val sets1 = parsePeriodScores(p1.optJSONArray("linescores"))
                val sets2 = parsePeriodScores(p2.optJSONArray("linescores"))
                var wonSets1 = 0
                var wonSets2 = 0
                val nSets = minOf(sets1.size, sets2.size)
                for (s in 0 until nSets) {
                    if (sets1[s] > sets2[s]) wonSets1++
                    else if (sets2[s] > sets1[s]) wonSets2++
                }
                val winnerHome = when {
                    p1.optBoolean("winner", false) -> true
                    p2.optBoolean("winner", false) -> false
                    wonSets1 != wonSets2 -> wonSets1 > wonSets2
                    else -> null
                }
                if (wonSets1 == 0 && wonSets2 == 0 && winnerHome != null) {
                    if (winnerHome) wonSets1 = 2 else wonSets2 = 2
                }

                out.add(
                    FinishedEventScore(
                        eventId = comp.optString("id", ev.optString("id", "")),
                        sport = SportMode.TENNIS,
                        homeTeam = name1,
                        awayTeam = name2,
                        homeScore = wonSets1,
                        awayScore = wonSets2,
                        homePeriodScores = sets1,
                        awayPeriodScores = sets2,
                        winnerHome = winnerHome,
                        statusDetail = "Final"
                    )
                )
            }
        }

        consumeComps(ev.optJSONArray("competitions"))
        val groupings = ev.optJSONArray("groupings")
        if (groupings != null) {
            for (g in 0 until groupings.length()) {
                consumeComps(groupings.optJSONObject(g)?.optJSONArray("competitions"))
            }
        }
    }

    internal fun findFinishedMatch(
        leg: TrackedLegRecord,
        pool: List<FinishedEventScore>
    ): FinishedEventScore? {
        val numericId = extractTrailingNumericId(leg.matchId)
        if (numericId != null) {
            pool.firstOrNull { extractTrailingNumericId(it.eventId) == numericId }?.let { return it }
        }
        val normH = normalizeTeam(leg.homeTeam)
        val normA = normalizeTeam(leg.awayTeam)
        if (normH.isBlank() || normA.isBlank()) return null

        // Exact normalized pair
        pool.firstOrNull {
            normalizeTeam(it.homeTeam) == normH && normalizeTeam(it.awayTeam) == normA
        }?.let { return it }

        // Fuzzy token containment (handles "SL Benfica" vs "Benfica" or "C. Alcaraz" vs "Carlos Alcaraz")
        return pool.firstOrNull { ev ->
            teamsRoughlyMatch(normH, normalizeTeam(ev.homeTeam)) &&
                teamsRoughlyMatch(normA, normalizeTeam(ev.awayTeam))
        }
    }

    internal fun gradeLeg(leg: TrackedLegRecord, score: FinishedEventScore): LegOutcome {
        val code = leg.marketCode.uppercase(Locale.ROOT).trim()
        val label = leg.marketLabel.uppercase(Locale.ROOT).trim()
        val h = score.homeScore
        val a = score.awayScore
        val total = h + a
        val line = leg.numericLine.takeIf { !it.isNaN() } ?: extractLineFromText(leg.marketLabel)

        return when (score.sport) {
            SportMode.FOOTBALL -> gradeFootballLeg(code, label, h, a, total, line, score)
            SportMode.TENNIS -> gradeTennisLeg(code, label, line, score)
            SportMode.BASKETBALL -> gradeBasketballLeg(code, label, h, a, total, line, score)
            else -> gradeProSportLeg(code, label, h, a, total, line, score)
        }
    }

    private fun gradeFootballLeg(
        code: String,
        label: String,
        h: Int,
        a: Int,
        total: Int,
        line: Double?,
        score: FinishedEventScore
    ): LegOutcome {
        // Exact Scoreline (e.g. code = "EXACT_2_1" or label contains "2-1")
        if (code.startsWith("EXACT") || label.contains("EXATO") || label.contains("CERTO")) {
            val match = Regex("(\\d+)\\s*[-:]\\s*(\\d+)").find(label.ifBlank { code.replace("_", "-") })
            if (match != null) {
                val expH = match.groupValues[1].toIntOrNull()
                val expA = match.groupValues[2].toIntOrNull()
                if (expH != null && expA != null) {
                    return if (h == expH && a == expA) LegOutcome.WON else LegOutcome.LOST
                }
            }
        }

        // 1st Half markets
        if (code.startsWith("HT_") || code.startsWith("1P_") || label.contains("1.ª PARTE") || label.contains("1P ")) {
            val h1 = score.homeHalfScore ?: return LegOutcome.PENDING
            val a1 = score.awayHalfScore ?: return LegOutcome.PENDING
            return when {
                code.endsWith("_1X") || label.contains("1X") -> if (h1 >= a1) LegOutcome.WON else LegOutcome.LOST
                code.endsWith("_X2") || label.contains("X2") -> if (a1 >= h1) LegOutcome.WON else LegOutcome.LOST
                code.endsWith("_12") || label.contains("12") -> if (h1 != a1) LegOutcome.WON else LegOutcome.LOST
                code.endsWith("_1") || label.contains("CASA") -> if (h1 > a1) LegOutcome.WON else LegOutcome.LOST
                code.endsWith("_X") || label.contains("EMPATE") -> if (h1 == a1) LegOutcome.WON else LegOutcome.LOST
                code.endsWith("_2") || label.contains("FORA") -> if (a1 > h1) LegOutcome.WON else LegOutcome.LOST
                label.contains("MAIS DE") && line != null -> if ((h1 + a1) > line) LegOutcome.WON else LegOutcome.LOST
                label.contains("MENOS DE") && line != null -> if ((h1 + a1) < line) LegOutcome.WON else LegOutcome.LOST
                else -> LegOutcome.PENDING
            }
        }

        // 2nd Half markets
        if (code.startsWith("2H_") || code.startsWith("2P_") || label.contains("2.ª PARTE") || label.contains("2P ")) {
            val h2 = score.secondHalfHome ?: return LegOutcome.PENDING
            val a2 = score.secondHalfAway ?: return LegOutcome.PENDING
            return when {
                code.endsWith("_1X") || label.contains("1X") -> if (h2 >= a2) LegOutcome.WON else LegOutcome.LOST
                code.endsWith("_X2") || label.contains("X2") -> if (a2 >= h2) LegOutcome.WON else LegOutcome.LOST
                code.endsWith("_12") || label.contains("12") -> if (h2 != a2) LegOutcome.WON else LegOutcome.LOST
                code.endsWith("_1") || label.contains("CASA") -> if (h2 > a2) LegOutcome.WON else LegOutcome.LOST
                code.endsWith("_X") || label.contains("EMPATE") -> if (h2 == a2) LegOutcome.WON else LegOutcome.LOST
                code.endsWith("_2") || label.contains("FORA") -> if (a2 > h2) LegOutcome.WON else LegOutcome.LOST
                label.contains("MAIS DE") && line != null -> if ((h2 + a2) > line) LegOutcome.WON else LegOutcome.LOST
                label.contains("MENOS DE") && line != null -> if ((h2 + a2) < line) LegOutcome.WON else LegOutcome.LOST
                else -> LegOutcome.PENDING
            }
        }

        return when {
            code == "HOME_WIN" || code == "1" || label == "VITÓRIA CASA (1)" -> if (h > a) LegOutcome.WON else LegOutcome.LOST
            code == "DRAW" || code == "X" || label == "EMPATE (X)" -> if (h == a) LegOutcome.WON else LegOutcome.LOST
            code == "AWAY_WIN" || code == "2" || label == "VITÓRIA FORA (2)" -> if (a > h) LegOutcome.WON else LegOutcome.LOST
            code == "DC_1X" || code == "1X" || label.contains("1X") -> if (h >= a) LegOutcome.WON else LegOutcome.LOST
            code == "DC_X2" || code == "X2" || label.contains("X2") -> if (a >= h) LegOutcome.WON else LegOutcome.LOST
            code == "DC_12" || code == "12" || label.contains("12") -> if (h != a) LegOutcome.WON else LegOutcome.LOST
            code == "BTTS_YES" || code == "BTTS" || label.contains("AMBAS MARCAM (SIM)") -> if (h > 0 && a > 0) LegOutcome.WON else LegOutcome.LOST
            code == "BTTS_NO" || label.contains("AMBAS MARCAM (NÃO)") -> if (h == 0 || a == 0) LegOutcome.WON else LegOutcome.LOST
            code == "OVER_15" -> if (total >= 2) LegOutcome.WON else LegOutcome.LOST
            code == "OVER_25" -> if (total >= 3) LegOutcome.WON else LegOutcome.LOST
            code == "OVER_35" -> if (total >= 4) LegOutcome.WON else LegOutcome.LOST
            code == "UNDER_25" -> if (total <= 2) LegOutcome.WON else LegOutcome.LOST
            code == "UNDER_35" -> if (total <= 3) LegOutcome.WON else LegOutcome.LOST
            code == "UNDER_45" -> if (total <= 4) LegOutcome.WON else LegOutcome.LOST
            (label.contains("MAIS DE") || label.contains("OVER")) && line != null ->
                if (total.toDouble() > line) LegOutcome.WON else LegOutcome.LOST
            (label.contains("MENOS DE") || label.contains("UNDER")) && line != null ->
                if (total.toDouble() < line) LegOutcome.WON else LegOutcome.LOST
            else -> LegOutcome.PENDING
        }
    }

    private fun gradeBasketballLeg(
        code: String,
        label: String,
        h: Int,
        a: Int,
        total: Int,
        line: Double?,
        score: FinishedEventScore
    ): LegOutcome {
        return when {
            code == "HOME_ML" -> if (h > a) LegOutcome.WON else LegOutcome.LOST
            code == "AWAY_ML" -> if (a > h) LegOutcome.WON else LegOutcome.LOST
            code == "HOME_SPREAD" && line != null -> if ((h + line) > a) LegOutcome.WON else LegOutcome.LOST
            code == "AWAY_SPREAD" && line != null -> if ((a + line) > h) LegOutcome.WON else LegOutcome.LOST
            (code == "TOTAL_OVER" || code == "ALT_SAFE_OVER") && line != null ->
                if (total.toDouble() > line) LegOutcome.WON else LegOutcome.LOST
            code == "TOTAL_UNDER" && line != null ->
                if (total.toDouble() < line) LegOutcome.WON else LegOutcome.LOST
            code == "HOME_TEAM_OVER" && line != null ->
                if (h.toDouble() > line) LegOutcome.WON else LegOutcome.LOST
            code == "Q1_OVER" && line != null -> {
                val q1 = if (score.homePeriodScores.isNotEmpty() && score.awayPeriodScores.isNotEmpty()) {
                    score.homePeriodScores[0] + score.awayPeriodScores[0]
                } else return LegOutcome.PENDING
                if (q1.toDouble() > line) LegOutcome.WON else LegOutcome.LOST
            }
            code == "Q1_UNDER" && line != null -> {
                val q1 = if (score.homePeriodScores.isNotEmpty() && score.awayPeriodScores.isNotEmpty()) {
                    score.homePeriodScores[0] + score.awayPeriodScores[0]
                } else return LegOutcome.PENDING
                if (q1.toDouble() < line) LegOutcome.WON else LegOutcome.LOST
            }
            code == "HT_OVER" && line != null -> {
                val htH = score.homeHalfScore ?: return LegOutcome.PENDING
                val htA = score.awayHalfScore ?: return LegOutcome.PENDING
                if ((htH + htA).toDouble() > line) LegOutcome.WON else LegOutcome.LOST
            }
            (label.contains("MAIS DE") || label.contains("OVER")) && line != null ->
                if (total.toDouble() > line) LegOutcome.WON else LegOutcome.LOST
            (label.contains("MENOS DE") || label.contains("UNDER")) && line != null ->
                if (total.toDouble() < line) LegOutcome.WON else LegOutcome.LOST
            else -> LegOutcome.PENDING
        }
    }

    private fun gradeTennisLeg(
        code: String,
        label: String,
        line: Double?,
        score: FinishedEventScore
    ): LegOutcome {
        val p1Won = score.winnerHome ?: (score.homeScore > score.awayScore)
        val totalSets = score.homeScore + score.awayScore
        val totalGames = score.homePeriodScores.sum() + score.awayPeriodScores.sum()
        val hasTiebreak = score.homePeriodScores.zip(score.awayPeriodScores).any { (g1, g2) ->
            (g1 == 7 && g2 == 6) || (g1 == 6 && g2 == 7)
        }
        return when {
            code == "P1_ML" -> if (p1Won) LegOutcome.WON else LegOutcome.LOST
            code == "P2_ML" -> if (!p1Won) LegOutcome.WON else LegOutcome.LOST
            code == "P1_SET1" -> {
                val g1 = score.homePeriodScores.firstOrNull() ?: return LegOutcome.PENDING
                val g2 = score.awayPeriodScores.firstOrNull() ?: return LegOutcome.PENDING
                if (g1 > g2) LegOutcome.WON else LegOutcome.LOST
            }
            code == "P2_SET1" -> {
                val g1 = score.homePeriodScores.firstOrNull() ?: return LegOutcome.PENDING
                val g2 = score.awayPeriodScores.firstOrNull() ?: return LegOutcome.PENDING
                if (g2 > g1) LegOutcome.WON else LegOutcome.LOST
            }
            code == "P1_STRAIGHT_SETS" -> if (p1Won && score.awayScore == 0) LegOutcome.WON else LegOutcome.LOST
            code == "OVER_SETS" -> if (totalSets >= 3) LegOutcome.WON else LegOutcome.LOST
            code == "TIEBREAK_YES" -> if (score.homePeriodScores.isEmpty()) LegOutcome.PENDING else if (hasTiebreak) LegOutcome.WON else LegOutcome.LOST
            code == "GAMES_OVER" && line != null -> if (totalGames == 0) LegOutcome.PENDING else if (totalGames > line) LegOutcome.WON else LegOutcome.LOST
            code == "GAMES_UNDER" && line != null -> if (totalGames == 0) LegOutcome.PENDING else if (totalGames < line) LegOutcome.WON else LegOutcome.LOST
            code == "P1_GAME_HC" && line != null -> {
                if (totalGames == 0) return LegOutcome.PENDING
                val diff = score.homePeriodScores.sum() - score.awayPeriodScores.sum()
                if ((diff + line) > 0.0) LegOutcome.WON else LegOutcome.LOST
            }
            code == "P2_GAME_HC" && line != null -> {
                if (totalGames == 0) return LegOutcome.PENDING
                val diff = score.awayPeriodScores.sum() - score.homePeriodScores.sum()
                if ((diff + line) > 0.0) LegOutcome.WON else LegOutcome.LOST
            }
            label.contains("VENCE") -> if (p1Won) LegOutcome.WON else LegOutcome.LOST
            else -> LegOutcome.PENDING
        }
    }

    private fun gradeProSportLeg(
        code: String,
        label: String,
        h: Int,
        a: Int,
        total: Int,
        line: Double?,
        score: FinishedEventScore
    ): LegOutcome {
        val homeWon = score.winnerHome ?: (h > a)
        return when {
            code == "HOME_ML" -> if (homeWon) LegOutcome.WON else LegOutcome.LOST
            code == "AWAY_ML" -> if (!homeWon && h != a) LegOutcome.WON else LegOutcome.LOST
            code == "HOME_HANDICAP" && line != null -> if ((h + line) > a) LegOutcome.WON else LegOutcome.LOST
            code == "AWAY_HANDICAP" && line != null -> if ((a + line) > h) LegOutcome.WON else LegOutcome.LOST
            (code == "TOTAL_OVER" || code == "ALT_SAFE_OVER") && line != null ->
                if (total.toDouble() > line) LegOutcome.WON else LegOutcome.LOST
            code == "TOTAL_UNDER" && line != null ->
                if (total.toDouble() < line) LegOutcome.WON else LegOutcome.LOST
            (label.contains("MAIS DE") || label.contains("OVER")) && line != null ->
                if (total.toDouble() > line) LegOutcome.WON else LegOutcome.LOST
            (label.contains("MENOS DE") || label.contains("UNDER")) && line != null ->
                if (total.toDouble() < line) LegOutcome.WON else LegOutcome.LOST
            else -> LegOutcome.PENDING
        }
    }

    /**
     * Fallback parser for legacy slips saved before v2.2.0 (where only `selectionsSummary` text existed).
     */
    internal fun parseLegacySummaryToLegs(slip: BetSlipEntity): List<TrackedLegRecord> {
        val sport = when {
            slip.title.contains("Basquet", ignoreCase = true) -> SportMode.BASKETBALL
            slip.title.contains("Ténis", ignoreCase = true) || slip.title.contains("Tenis", ignoreCase = true) -> SportMode.TENNIS
            slip.title.contains("Hóquei", ignoreCase = true) || slip.title.contains("NHL", ignoreCase = true) -> SportMode.HOCKEY
            slip.title.contains("NFL", ignoreCase = true) || slip.title.contains("Fut. Amer", ignoreCase = true) -> SportMode.AMERICAN_FOOTBALL
            slip.title.contains("MLB", ignoreCase = true) || slip.title.contains("Basebol", ignoreCase = true) -> SportMode.BASEBALL
            slip.title.contains("UFC", ignoreCase = true) || slip.title.contains("MMA", ignoreCase = true) -> SportMode.MMA
            else -> SportMode.FOOTBALL
        }
        val dateIso = slipDateFromCreated(slip.createdAtMillis)
        val out = mutableListOf<TrackedLegRecord>()
        for (line in slip.selectionsSummary.split("\n")) {
            val cleaned = line.removePrefix("•").trim()
            if (cleaned.isBlank()) continue
            val sepIdx = when {
                cleaned.indexOf("→") > 0 -> cleaned.indexOf("→")
                cleaned.indexOf("•") > 0 -> cleaned.indexOf("•")
                else -> -1
            }
            if (sepIdx <= 0) continue
            val matchPart = cleaned.substring(0, sepIdx).trim()
            val rest = cleaned.substring(sepIdx + 1).trim()
            val vsParts = matchPart.split(Regex("\\s+vs\\s+", RegexOption.IGNORE_CASE))
            if (vsParts.size < 2) continue
            val home = vsParts[0].trim()
            val away = vsParts[1].trim()
            val marketPart = rest.substringBefore("@").substringBefore("(").trim()
            val oddMatch = Regex("@\\s*([0-9]+\\.?[0-9]*)").find(rest)
            val odd = oddMatch?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.50
            val inferredCode = inferCodeFromLabel(sport, marketPart)
            val fam = if (sport == SportMode.FOOTBALL) {
                AdaptiveQuantCalibrator.classifyFootballMarketFamily(inferredCode)
            } else {
                when (sport) {
                    SportMode.BASKETBALL -> AdaptiveQuantCalibrator.FAMILY_BASKETBALL
                    SportMode.TENNIS -> AdaptiveQuantCalibrator.FAMILY_TENNIS
                    else -> AdaptiveQuantCalibrator.FAMILY_PRO_SPORTS
                }
            }
            out.add(
                TrackedLegRecord(
                    sport = sport.name,
                    matchId = "",
                    competition = "",
                    homeTeam = home,
                    awayTeam = away,
                    marketCode = inferredCode,
                    marketLabel = marketPart,
                    numericLine = extractLineFromText(marketPart) ?: Double.NaN,
                    odd = odd,
                    predictedProb = (1.0 / odd.coerceAtLeast(1.10)).coerceIn(0.15, 0.90),
                    kickoffIsoDate = dateIso,
                    marketFamily = fam
                )
            )
        }
        return out
    }

    private fun inferCodeFromLabel(sport: SportMode, label: String): String {
        val up = label.uppercase(Locale.ROOT)
        if (sport == SportMode.FOOTBALL) {
            return when {
                up.contains("1P") && up.contains("1X") -> "1P_1X"
                up.contains("1P") && up.contains("X2") -> "1P_X2"
                up.contains("2P") && up.contains("1X") -> "2P_1X"
                up.contains("2P") && up.contains("X2") -> "2P_X2"
                up.contains("1X") -> "DC_1X"
                up.contains("X2") -> "DC_X2"
                up.contains("12") -> "DC_12"
                up.contains("AMBAS MARCAM (NÃO)") -> "BTTS_NO"
                up.contains("AMBAS MARCAM") || up.contains("BTTS") -> "BTTS_YES"
                up.contains("MAIS DE 1.5") -> "OVER_15"
                up.contains("MAIS DE 2.5") -> "OVER_25"
                up.contains("MAIS DE 3.5") -> "OVER_35"
                up.contains("MENOS DE 2.5") -> "UNDER_25"
                up.contains("MENOS DE 3.5") -> "UNDER_35"
                up.contains("MENOS DE 4.5") -> "UNDER_45"
                up.contains("CASA") || up == "1" -> "HOME_WIN"
                up.contains("EMPATE") || up == "X" -> "DRAW"
                up.contains("FORA") || up == "2" -> "AWAY_WIN"
                else -> up
            }
        }
        return when {
            up.contains("MAIS DE") || up.contains("OVER") -> "TOTAL_OVER"
            up.contains("MENOS DE") || up.contains("UNDER") -> "TOTAL_UNDER"
            else -> "HOME_ML"
        }
    }

    private fun formatScoreTag(ev: FinishedEventScore): String {
        val base = "${ev.homeScore}-${ev.awayScore}"
        return if (ev.sport == SportMode.FOOTBALL && ev.homeHalfScore != null && ev.awayHalfScore != null) {
            "$base (1P ${ev.homeHalfScore}-${ev.awayHalfScore})"
        } else {
            base
        }
    }

    private fun extractCompetitorName(obj: JSONObject): String {
        val team = obj.optJSONObject("team")
        if (team != null) {
            val n = team.optString("displayName", team.optString("shortDisplayName", "")).trim()
            if (n.isNotBlank()) return n
        }
        val athlete = obj.optJSONObject("athlete")
        if (athlete != null) {
            val n = athlete.optString("displayName", athlete.optString("fullName", "")).trim()
            if (n.isNotBlank()) return n
        }
        return obj.optString("displayName", "").trim()
    }

    private fun parsePeriodScores(arr: JSONArray?): List<Int> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<Int>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val v = obj.optDouble("value", Double.NaN)
            if (!v.isNaN()) {
                out.add(v.toInt().coerceAtLeast(0))
            } else {
                obj.optString("displayValue", "").trim().toIntOrNull()?.let { out.add(it.coerceAtLeast(0)) }
            }
        }
        return out
    }

    private fun extractLineFromText(text: String): Double? {
        val m = Regex("([+-]?\\d+(?:[.,]\\d+)?)").find(text) ?: return null
        return m.groupValues[1].replace(",", ".").toDoubleOrNull()
    }

    private fun extractTrailingNumericId(id: String): String? {
        val digits = id.substringAfterLast("_").trim()
        return if (digits.length >= 5 && digits.all { it.isDigit() }) digits else null
    }

    internal fun normalizeTeam(name: String): String {
        val stripped = Normalizer.normalize(name, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\b(fc|cf|sc|ac|cd|ud|sl|sporting|club|clube|de|da|do|the)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped
    }

    private fun teamsRoughlyMatch(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return true
        if (a.length >= 4 && b.contains(a)) return true
        if (b.length >= 4 && a.contains(b)) return true
        val tokA = a.split(" ").filter { it.length >= 3 }.toSet()
        val tokB = b.split(" ").filter { it.length >= 3 }.toSet()
        if (tokA.isEmpty() || tokB.isEmpty()) return false
        val overlap = tokA.intersect(tokB).size
        return overlap >= 1 && overlap.toDouble() / minOf(tokA.size, tokB.size) >= 0.5
    }

    private fun todayPortugalIso(): String {
        val tz = TimeZone.getTimeZone("Europe/Lisbon")
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(Date())
    }

    private fun slipDateFromCreated(millis: Long): String {
        val tz = TimeZone.getTimeZone("Europe/Lisbon")
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(Date(millis))
    }

    private fun shiftIsoDate(iso: String, deltaDays: Int): String {
        val tz = TimeZone.getTimeZone("Europe/Lisbon")
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val d = runCatching { fmt.parse(iso) }.getOrNull() ?: Date()
        val cal = Calendar.getInstance(tz).apply {
            time = d
            add(Calendar.DAY_OF_MONTH, deltaDays)
        }
        return fmt.format(cal.time)
    }

    private fun addDateWindowCompact(baseIso: String, target: MutableSet<String>) {
        val tz = TimeZone.getTimeZone("Europe/Lisbon")
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val compactFmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = tz }
        val baseDate = runCatching { isoFmt.parse(baseIso) }.getOrNull() ?: return
        for (offset in listOf(-1, 0, 1)) {
            val cal = Calendar.getInstance(tz).apply {
                time = baseDate
                add(Calendar.DAY_OF_MONTH, offset)
            }
            target.add(compactFmt.format(cal.time))
        }
    }

    private fun httpGet(urlString: String): String? {
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                useCaches = false
                connectTimeout = 5_500
                readTimeout = 6_500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) BetQuantAI/2.2")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else null
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Settlement fetch error ($urlString): ${e.message}")
            null
        }
    }
}
