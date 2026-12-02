package com.example.data

import android.util.Log
import com.example.quant.GroundingSource
import com.example.quant.ProSportQuantEngine
import com.example.quant.RawProSportMatchData
import com.example.quant.SportMode
import com.example.quant.TemporalCycleInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.round

private const val TAG = "EspnProSportsSource"

/**
 * Real-time ESPN public JSON data source for additional Betclic.pt sports:
 * - NHL Ice Hockey (`hockey/nhl`)
 * - NFL & NCAA College Football (`football/nfl`, `football/college-football`)
 * - MLB Baseball (`baseball/mlb`)
 * - UFC / MMA (`mma/ufc`)
 *
 * Uses zero HTTP cache (`useCaches = false`, `Cache-Control: no-cache`, cache-buster) and expands
 * US-Eastern date buckets (D-1 + D) so post-midnight Portugal (WET/WEST) tip-offs and live games
 * are always fresh and never dropped.
 */
class EspnProSportsDataSource {

    private data class EndpointConfig(
        val sportPath: String,
        val leagueSlug: String,
        val displayName: String,
        val defaultScoringPerTeam: Double,
        val homeBoost: Double,
        val regulationPeriods: Int,
        val periodMinutes: Int,
        val extraParams: String = "limit=100"
    )

    private data class TeamStats(
        val id: String,
        val name: String,
        val avgFor: Double,
        val avgAgainst: Double,
        val winPct: Double
    )

    private data class DatedProMatch(
        val kickoffMillis: Long,
        val isLive: Boolean,
        val priority: Int,
        val match: RawProSportMatchData
    )

    data class ProSportFetchPayload(
        val sport: SportMode,
        val effectiveCycleInfo: TemporalCycleInfo,
        val matches: List<RawProSportMatchData>,
        val sources: List<GroundingSource>,
        val diagnosticError: String? = null,
        val expandedUpcomingWindow: Boolean = false
    )

    private val standingsCache = ConcurrentHashMap<String, Map<String, TeamStats>>()

    private fun endpointsFor(sport: SportMode): List<EndpointConfig> = when (sport) {
        SportMode.HOCKEY -> listOf(
            EndpointConfig("hockey", "nhl", "NHL", 3.05, 0.24, 3, 20, "limit=100"),
            EndpointConfig("hockey", "mens-college-hockey", "NCAA Hóquei", 2.95, 0.28, 3, 20, "limit=150")
        )
        SportMode.AMERICAN_FOOTBALL -> listOf(
            EndpointConfig("football", "nfl", "NFL", 22.8, 2.2, 4, 15, "limit=100"),
            EndpointConfig("football", "college-football", "NCAA Football", 27.5, 3.0, 4, 15, "groups=80&limit=200")
        )
        SportMode.BASEBALL -> listOf(
            EndpointConfig("baseball", "mlb", "MLB", 4.40, 0.28, 9, 1, "limit=100"),
            EndpointConfig("baseball", "college-baseball", "NCAA Basebol", 5.20, 0.35, 9, 1, "limit=150")
        )
        SportMode.MMA -> listOf(
            EndpointConfig("mma", "ufc", "UFC", 2.5, 0.0, 3, 5, "limit=60")
        )
        else -> emptyList()
    }

    suspend fun fetchMatches(
        sport: SportMode,
        cycleInfo: TemporalCycleInfo,
        uncappedToday: Boolean = false,
        fastLivePulse: Boolean = false
    ): ProSportFetchPayload = withContext(Dispatchers.IO) {
        val configs = endpointsFor(sport)
        val allowedDatesWet = cycleInfo.exactDatesIso.toSet()
        val queryDays = expandCompactDaysForUsTimezone(cycleInfo.exactDatesIso)
        val todayWetIso = formatDateToPortugalIso(Date())
        val includesToday = todayWetIso in allowedDatesWet
        val cacheBuster = System.currentTimeMillis() / 5_000L

        val successHttp = AtomicInteger(0)
        val failedHttp = AtomicInteger(0)
        val semaphore = Semaphore(10)

        data class EndpointFetchBundle(
            val cfg: EndpointConfig,
            val priority: Int,
            val events: List<JSONObject>,
            val standings: Map<String, TeamStats>,
            val strictParsed: List<DatedProMatch>,
            val observedDates: Set<String>
        )

        val perEndpointRaw = coroutineScope {
            configs.mapIndexed { idx, cfg ->
                async {
                    runCatching {
                        val uniqueEvents = LinkedHashMap<String, JSONObject>()
                        val observedDates = LinkedHashSet<String>()

                        // ALWAYS query default `/scoreboard` (gives live + active upcoming slate/week/card!)
                        // AND expanded D-1/D/D+1 date buckets concurrently.
                        val urls = buildList {
                            add("https://site.api.espn.com/apis/site/v2/sports/${cfg.sportPath}/${cfg.leagueSlug}/scoreboard?${cfg.extraParams}&_t=$cacheBuster")
                            if (sport != SportMode.MMA) {
                                for (d in queryDays) {
                                    add("https://site.api.espn.com/apis/site/v2/sports/${cfg.sportPath}/${cfg.leagueSlug}/scoreboard?dates=$d&${cfg.extraParams}&_t=$cacheBuster")
                                }
                            }
                        }

                        val bodies = coroutineScope {
                            urls.map { u ->
                                async { semaphore.withPermit { httpGet(u, successHttp, failedHttp, if (fastLivePulse) 5_500 else 8_000) } }
                            }.awaitAll().filterNotNull()
                        }
                        for (body in bodies) {
                            collectEvents(body, uniqueEvents, observedDates)
                        }

                        val cacheKey = "${cfg.sportPath}_${cfg.leagueSlug}"
                        val standings = if (sport == SportMode.MMA) {
                            emptyMap()
                        } else {
                            standingsCache[cacheKey] ?: if (fastLivePulse) {
                                emptyMap()
                            } else {
                                val fetched = semaphore.withPermit { fetchStandings(cfg) }
                                if (fetched.isNotEmpty()) standingsCache[cacheKey] = fetched
                                fetched
                            }
                        }

                        val eventList = uniqueEvents.values.toList()
                        val strictParsed = if (sport == SportMode.MMA) {
                            parseMmaEvents(eventList, cfg, allowedDatesWet, includesToday, allowUpcomingFallback = false, priority = idx)
                        } else {
                            parseTeamSportEvents(eventList, sport, cfg, standings, allowedDatesWet, includesToday, allowUpcomingFallback = false, priority = idx)
                        }

                        EndpointFetchBundle(cfg, idx, eventList, standings, strictParsed, observedDates.toSet())
                    }.onFailure { err ->
                        Log.w(TAG, "ProSport fetch failed for ${cfg.leagueSlug}: ${err.message}")
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }

        var usedUpcomingFallback = false
        val allParsed = mutableListOf<DatedProMatch>()
        val allSources = mutableListOf<GroundingSource>()

        val strictTotal = perEndpointRaw.sumOf { it.strictParsed.size }
        if (strictTotal >= 2 || (uncappedToday && strictTotal >= 1)) {
            for (b in perEndpointRaw) {
                allParsed.addAll(b.strictParsed)
                if (b.strictParsed.isNotEmpty()) {
                    allSources.add(GroundingSource("Feed Oficial • ${b.cfg.displayName}", "https://www.espn.com/${b.cfg.leagueSlug}/scoreboard"))
                }
            }
        } else {
            // Automatic upcoming-slate recovery:
            // Hockey/NFL/MLB/UFC often play on adjacent days or weekly cards (e.g. UFC Sat, NFL Sun/Mon/Thu,
            // NHL next evening). Rather than returning empty data, pull the next confirmed official ESPN slate!
            val extraFutureDays = if (!fastLivePulse && sport != SportMode.MMA) {
                buildUpcomingCompactDays(todayWetIso, countDays = 4)
            } else emptyList()

            for (b in perEndpointRaw) {
                val combinedEvents = LinkedHashMap<String, JSONObject>()
                for (ev in b.events) {
                    val id = ev.optString("id", "")
                    if (id.isNotBlank()) combinedEvents[id] = ev
                }
                if (combinedEvents.size < 4 && extraFutureDays.isNotEmpty()) {
                    val extraBodies = coroutineScope {
                        extraFutureDays.map { d ->
                            async {
                                val u = "https://site.api.espn.com/apis/site/v2/sports/${b.cfg.sportPath}/${b.cfg.leagueSlug}/scoreboard?dates=$d&${b.cfg.extraParams}&_t=$cacheBuster"
                                semaphore.withPermit { httpGet(u, successHttp, failedHttp, 6_000) }
                            }
                        }.awaitAll().filterNotNull()
                    }
                    for (eb in extraBodies) {
                        collectEvents(eb, combinedEvents, LinkedHashSet())
                    }
                }
                val fallbackParsed = if (sport == SportMode.MMA) {
                    parseMmaEvents(combinedEvents.values.toList(), b.cfg, allowedDatesWet, includesToday, allowUpcomingFallback = true, priority = b.priority)
                } else {
                    parseTeamSportEvents(combinedEvents.values.toList(), sport, b.cfg, b.standings, allowedDatesWet, includesToday, allowUpcomingFallback = true, priority = b.priority)
                }
                if (fallbackParsed.isNotEmpty()) {
                    usedUpcomingFallback = true
                    allParsed.addAll(fallbackParsed)
                    allSources.add(
                        GroundingSource(
                            "Feed Oficial • ${b.cfg.displayName} (Próxima Jornada)",
                            "https://www.espn.com/${b.cfg.leagueSlug}/scoreboard"
                        )
                    )
                }
            }
        }

        val cap = if (uncappedToday) 120 else 18
        val sorted = allParsed
            .sortedWith(
                compareByDescending<DatedProMatch> { it.isLive }
                    .thenBy { it.priority }
                    .thenBy { it.kickoffMillis }
            )
            .map { it.match }
            .distinctBy { "${it.competicao}_${it.equipaCasa.lowercase(Locale.ROOT)}_${it.equipaFora.lowercase(Locale.ROOT)}" }
            .take(cap)

        val observed = perEndpointRaw.flatMap { it.observedDates }.distinct().sorted()

        val diag = when {
            sorted.isNotEmpty() || uncappedToday -> null
            successHttp.get() == 0 && failedHttp.get() > 0 ->
                "Falha de ligação ao consultar ${sport.label}. Verifica a internet."
            else -> {
                val hint = if (observed.isNotEmpty()) {
                    " Próximas datas confirmadas: ${observed.take(4).joinToString(", ") { formatIsoToShortPt(it) }}."
                } else {
                    " (Modalidade possivelmente em pausa de época oficial)."
                }
                "Sem jogos oficiais de ${sport.label} no calendário atual.$hint"
            }
        }

        ProSportFetchPayload(
            sport = sport,
            effectiveCycleInfo = cycleInfo,
            matches = sorted,
            sources = allSources.distinctBy { it.uri },
            diagnosticError = diag,
            expandedUpcomingWindow = usedUpcomingFallback
        )
    }

    internal fun shouldReplaceEvent(existing: JSONObject, candidate: JSONObject): Boolean {
        fun rank(ev: JSONObject): Int {
            val st = ev.optJSONArray("competitions")?.optJSONObject(0)
                ?.optJSONObject("status")?.optJSONObject("type")
                ?.optString("state", "").orEmpty().lowercase(Locale.ROOT)
            return when (st) {
                "post" -> 3
                "in" -> 2
                else -> 1
            }
        }
        val rOld = rank(existing)
        val rNew = rank(candidate)
        if (rNew != rOld) return rNew > rOld
        if (rNew == 2) return true // prefer freshest live snapshot
        return false
    }

    private fun collectEvents(
        body: String,
        target: MutableMap<String, JSONObject>,
        observedDates: MutableSet<String>
    ) {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return
        val events = root.optJSONArray("events") ?: return
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val id = ev.optString("id", "").ifBlank { "ev_${target.size}_$i" }
            val existing = target[id]
            if (existing == null || shouldReplaceEvent(existing, ev)) {
                target[id] = ev
            }
            val comp = ev.optJSONArray("competitions")?.optJSONObject(0)
            val state = comp?.optJSONObject("status")?.optJSONObject("type")?.optString("state", "")
                .orEmpty().lowercase(Locale.ROOT)
            if (state != "post") {
                val utc = comp?.optString("date", ev.optString("date", "")) ?: ev.optString("date", "")
                extractPortugalIsoDate(utc)?.let { observedDates.add(it) }
            }
        }
    }

    private fun fetchStandings(cfg: EndpointConfig): Map<String, TeamStats> {
        val url = "https://site.api.espn.com/apis/v2/sports/${cfg.sportPath}/${cfg.leagueSlug}/standings"
        val body = runCatching { httpGet(url, null, null, 7_500) }.getOrNull() ?: return emptyMap()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyMap()
        val map = mutableMapOf<String, TeamStats>()

        fun consume(entries: JSONArray?) {
            if (entries == null) return
            for (i in 0 until entries.length()) {
                val entry = entries.optJSONObject(i) ?: continue
                val team = entry.optJSONObject("team") ?: continue
                val id = team.optString("id", "").trim()
                val name = team.optString("displayName", team.optString("name", "")).trim()
                if (id.isBlank() && name.isBlank()) continue
                val statsArr = entry.optJSONArray("stats") ?: JSONArray()
                var avgFor = Double.NaN
                var avgAg = Double.NaN
                var totFor = Double.NaN
                var totAg = Double.NaN
                var gp = Double.NaN
                var wins = 0.0
                var losses = 0.0
                var winPct = Double.NaN

                for (s in 0 until statsArr.length()) {
                    val st = statsArr.optJSONObject(s) ?: continue
                    val n = st.optString("name", "")
                    val v = st.optDouble("value", Double.NaN)
                    if (v.isNaN()) continue
                    when (n) {
                        "avgPointsFor", "avgGoalsFor" -> avgFor = v
                        "avgPointsAgainst", "avgGoalsAgainst" -> avgAg = v
                        "pointsFor", "goalsFor" -> totFor = v
                        "pointsAgainst", "goalsAgainst" -> totAg = v
                        "gamesPlayed" -> gp = v
                        "wins" -> wins = v
                        "losses" -> losses = v
                        "winPercent" -> winPct = v
                    }
                }
                val denom = when {
                    !gp.isNaN() && gp >= 1.0 -> gp
                    wins + losses >= 1.0 -> wins + losses
                    else -> 1.0
                }
                val pf = when {
                    !avgFor.isNaN() && avgFor > 0.5 -> avgFor
                    !totFor.isNaN() && totFor > 0.5 -> totFor / denom
                    else -> cfg.defaultScoringPerTeam
                }
                val pa = when {
                    !avgAg.isNaN() && avgAg > 0.5 -> avgAg
                    !totAg.isNaN() && totAg > 0.5 -> totAg / denom
                    else -> cfg.defaultScoringPerTeam
                }
                val wp = when {
                    !winPct.isNaN() && winPct in 0.0..1.0 -> winPct
                    wins + losses > 0 -> (wins / (wins + losses)).coerceIn(0.10, 0.90)
                    else -> 0.50
                }
                val rec = TeamStats(id, name, pf, pa, wp)
                if (id.isNotBlank()) map[id] = rec
                if (name.isNotBlank()) map[name.lowercase(Locale.ROOT)] = rec
            }
        }

        consume(root.optJSONObject("standings")?.optJSONArray("entries"))
        val children = root.optJSONArray("children")
        if (children != null) {
            for (c in 0 until children.length()) {
                val ch = children.optJSONObject(c) ?: continue
                consume(ch.optJSONObject("standings")?.optJSONArray("entries"))
                val grand = ch.optJSONArray("children")
                if (grand != null) {
                    for (g in 0 until grand.length()) {
                        consume(grand.optJSONObject(g)?.optJSONObject("standings")?.optJSONArray("entries"))
                    }
                }
            }
        }
        return map
    }

    private fun parseTeamSportEvents(
        events: List<JSONObject>,
        sport: SportMode,
        cfg: EndpointConfig,
        standings: Map<String, TeamStats>,
        allowedDatesWet: Set<String>,
        includesToday: Boolean,
        allowUpcomingFallback: Boolean,
        priority: Int
    ): List<DatedProMatch> {
        val out = mutableListOf<DatedProMatch>()
        val leagueAvg = standings.values.map { it.avgFor }.takeIf { it.size >= 4 }?.average()
            ?: cfg.defaultScoringPerTeam

        events.forEachIndexed { idx, event ->
            val eventId = event.optString("id", "p_$idx")
            val comp = event.optJSONArray("competitions")?.optJSONObject(0) ?: return@forEachIndexed
            val statusType = comp.optJSONObject("status")?.optJSONObject("type")
            val state = statusType?.optString("state", "").orEmpty().lowercase(Locale.ROOT)
            val completed = statusType?.optBoolean("completed", false) == true
            if (state == "post" || completed) return@forEachIndexed

            val utcStr = comp.optString("date", event.optString("date", ""))
            val parsedDate = parseUtcDate(utcStr) ?: return@forEachIndexed
            val wetIso = formatDateToPortugalIso(parsedDate)
            if (!allowUpcomingFallback && !(includesToday && state == "in") && wetIso !in allowedDatesWet) return@forEachIndexed

            val competitors = comp.optJSONArray("competitors") ?: return@forEachIndexed
            var homeObj: JSONObject? = null
            var awayObj: JSONObject? = null
            for (c in 0 until competitors.length()) {
                val item = competitors.optJSONObject(c) ?: continue
                when (item.optString("homeAway", "").lowercase(Locale.ROOT)) {
                    "home" -> homeObj = item
                    "away" -> awayObj = item
                }
            }
            if (homeObj == null || awayObj == null) return@forEachIndexed

            val homeTeam = homeObj.optJSONObject("team") ?: return@forEachIndexed
            val awayTeam = awayObj.optJSONObject("team") ?: return@forEachIndexed
            val homeName = homeTeam.optString("displayName", homeTeam.optString("shortDisplayName", "")).trim()
            val awayName = awayTeam.optString("displayName", awayTeam.optString("shortDisplayName", "")).trim()
            if (homeName.isBlank() || awayName.isBlank()) return@forEachIndexed

            val hStats = standings[homeTeam.optString("id", "")] ?: standings[homeName.lowercase(Locale.ROOT)]
            val aStats = standings[awayTeam.optString("id", "")] ?: standings[awayName.lowercase(Locale.ROOT)]
            val hWin = hStats?.winPct ?: parseRecordWinRate(homeObj.optJSONArray("records")) ?: 0.50
            val aWin = aStats?.winPct ?: parseRecordWinRate(awayObj.optJSONArray("records")) ?: 0.50

            val scaleShift = when (sport) {
                SportMode.HOCKEY -> 0.85
                SportMode.AMERICAN_FOOTBALL -> 8.5
                SportMode.BASEBALL -> 1.10
                else -> 1.0
            }
            val hOff = hStats?.avgFor ?: (leagueAvg + (hWin - 0.5) * scaleShift)
            val hDef = hStats?.avgAgainst ?: (leagueAvg - (hWin - 0.5) * scaleShift * 0.8)
            val aOff = aStats?.avgFor ?: (leagueAvg + (aWin - 0.5) * scaleShift)
            val aDef = aStats?.avgAgainst ?: (leagueAvg - (aWin - 0.5) * scaleShift * 0.8)

            var projH = round2(((hOff + aDef) / 2.0 + cfg.homeBoost / 2.0).coerceAtLeast(0.8))
            var projA = round2(((aOff + hDef) / 2.0 - cfg.homeBoost / 2.0).coerceAtLeast(0.7))

            val firstOdds = comp.optJSONArray("odds")?.optJSONObject(0)
            val providerName = firstOdds?.optJSONObject("provider")?.optString("name", null)
            val rawOu = firstOdds?.optDouble("overUnder", Double.NaN) ?: Double.NaN
            val validRange = when (sport) {
                SportMode.HOCKEY -> 4.0..9.5
                SportMode.AMERICAN_FOOTBALL -> 26.0..85.0
                SportMode.BASEBALL -> 5.5..15.0
                else -> 1.0..100.0
            }
            val totalLine = if (!rawOu.isNaN() && rawOu in validRange) {
                ProSportQuantEngine.roundHalf(rawOu)
            } else {
                ProSportQuantEngine.roundHalf(projH + projA)
            }

            val homeOddsObj = firstOdds?.optJSONObject("homeTeamOdds")
            val awayOddsObj = firstOdds?.optJSONObject("awayTeamOdds")
            var realHomeMl = parseMoneyline(homeOddsObj)
            var realAwayMl = parseMoneyline(awayOddsObj)
            val homeFav = homeOddsObj?.optBoolean("favorite", false) == true
            val awayFav = awayOddsObj?.optBoolean("favorite", false) == true
            if (realHomeMl != null && realAwayMl != null) {
                if (homeFav && !awayFav && realHomeMl > realAwayMl) {
                    val tmp = realHomeMl; realHomeMl = realAwayMl; realAwayMl = tmp
                } else if (awayFav && !homeFav && realAwayMl > realHomeMl) {
                    val tmp = realHomeMl; realHomeMl = realAwayMl; realAwayMl = tmp
                }
            }

            val rawSpread = firstOdds?.optDouble("spread", Double.NaN) ?: Double.NaN
            val homeSpreadLine = if (!rawSpread.isNaN() && abs(rawSpread) <= 35.0) {
                val mag = abs(rawSpread)
                val signed = when {
                    homeFav && !awayFav -> -mag
                    awayFav && !homeFav -> +mag
                    realHomeMl != null && realAwayMl != null -> if (realHomeMl < realAwayMl) -mag else +mag
                    else -> rawSpread
                }
                ProSportQuantEngine.roundHalf(signed)
            } else {
                when (sport) {
                    SportMode.HOCKEY, SportMode.BASEBALL -> if (projH >= projA) -1.5 else 1.5
                    else -> ProSportQuantEngine.roundHalf(-(projH - projA))
                }
            }

            // Anchor expected scoring slightly toward live market line when standings are absent
            if ((hStats == null || aStats == null) && !rawOu.isNaN() && rawOu in validRange) {
                val impliedH = ((totalLine - homeSpreadLine) / 2.0).coerceAtLeast(0.8)
                val impliedA = ((totalLine + homeSpreadLine) / 2.0).coerceAtLeast(0.7)
                projH = round2(projH * 0.40 + impliedH * 0.60)
                projA = round2(projA * 0.40 + impliedA * 0.60)
            }

            val oddHomeMl = realHomeMl ?: estimateMlFromDiff(projH - projA, sport, true)
            val oddAwayMl = realAwayMl ?: estimateMlFromDiff(projH - projA, sport, false)
            val oddHomeSpread = parseSpreadOdd(homeOddsObj) ?: 1.88
            val oddAwaySpread = parseSpreadOdd(awayOddsObj) ?: 1.88
            val oddOver = parseAmericanField(firstOdds, "overOdds") ?: 1.88
            val oddUnder = parseAmericanField(firstOdds, "underOdds") ?: 1.88

            val homePeriods = parseLinescores(homeObj.optJSONArray("linescores"))
            val awayPeriods = parseLinescores(awayObj.optJSONArray("linescores"))
            val hs = homeObj.optString("score", "0").ifBlank { "0" }
            val aScore = awayObj.optString("score", "0").ifBlank { "0" }
            val msUntilKickoff = parsedDate.time - System.currentTimeMillis()
            val prematureFakeLive = msUntilKickoff > 15L * 60_000L &&
                (hs.toIntOrNull() ?: 0) == 0 &&
                (aScore.toIntOrNull() ?: 0) == 0 &&
                homePeriods.isEmpty() && awayPeriods.isEmpty()
            val isLive = state == "in" && !prematureFakeLive
            val liveScoreText = if (isLive) {
                val clock = comp.optJSONObject("status")?.optJSONObject("type")?.optString("shortDetail", "").orEmpty().trim()
                if (clock.isNotBlank()) "$hs-$aScore ($clock)" else "$hs-$aScore (Ao Vivo)"
            } else ""

            val notes = buildString {
                append(String.format(Locale.US, "%s (%.0f%% V) vs %s (%.0f%% V)", homeName.take(15), hWin * 100, awayName.take(15), aWin * 100))
                if (providerName != null) append(" • Linhas ao vivo")
                else append(" • Linhas calibradas • Editável para Betclic.pt")
            }

            out.add(
                DatedProMatch(
                    kickoffMillis = parsedDate.time,
                    isLive = isLive,
                    priority = priority,
                    match = RawProSportMatchData(
                        id = "espn_${sport.name.lowercase(Locale.ROOT)}_${cfg.leagueSlug}_$eventId",
                        sport = sport,
                        dataHoraWet = formatDateToPortugalLabel(parsedDate),
                        competicao = cfg.displayName,
                        equipaCasa = homeName,
                        equipaFora = awayName,
                        expectedHome = projH,
                        expectedAway = projA,
                        homeWinRate = hWin,
                        awayWinRate = aWin,
                        notes = notes,
                        totalLine = totalLine,
                        homeSpreadLine = homeSpreadLine,
                        oddHomeMl = oddHomeMl,
                        oddAwayMl = oddAwayMl,
                        oddHomeSpread = oddHomeSpread,
                        oddAwaySpread = oddAwaySpread,
                        oddTotalOver = oddOver,
                        oddTotalUnder = oddUnder,
                        fontesVerificadas = listOfNotNull("Feed Oficial • ${cfg.displayName}", providerName?.let { "Linhas Oficiais" }),
                        kickoffMillis = parsedDate.time,
                        isLive = isLive,
                        liveScoreText = liveScoreText,
                        homePeriodScores = homePeriods,
                        awayPeriodScores = awayPeriods,
                        regulationPeriods = cfg.regulationPeriods,
                        periodMinutes = cfg.periodMinutes,
                        marketSentimentScore = if (providerName != null) 65 else 58
                    )
                )
            )
        }
        return out
    }

    private fun parseMmaEvents(
        events: List<JSONObject>,
        cfg: EndpointConfig,
        allowedDatesWet: Set<String>,
        includesToday: Boolean,
        allowUpcomingFallback: Boolean,
        priority: Int
    ): List<DatedProMatch> {
        val out = mutableListOf<DatedProMatch>()
        for (event in events) {
            val eventTitle = event.optString("shortName", event.optString("name", "UFC")).trim()
            val competitions = event.optJSONArray("competitions") ?: continue
            for (i in 0 until competitions.length()) {
                val comp = competitions.optJSONObject(i) ?: continue
                val compId = comp.optString("id", "${event.optString("id", "ufc")}_$i")
                val statusType = comp.optJSONObject("status")?.optJSONObject("type")
                val state = statusType?.optString("state", "").orEmpty().lowercase(Locale.ROOT)
                val completed = statusType?.optBoolean("completed", false) == true
                if (state == "post" || completed) continue

                val utcStr = comp.optString("date", event.optString("date", ""))
                val parsedDate = parseUtcDate(utcStr) ?: continue
                val wetIso = formatDateToPortugalIso(parsedDate)
                if (!allowUpcomingFallback && !(includesToday && state == "in") && wetIso !in allowedDatesWet) continue

                val competitors = comp.optJSONArray("competitors") ?: continue
                if (competitors.length() < 2) continue
                val f1Obj = competitors.optJSONObject(0) ?: continue
                val f2Obj = competitors.optJSONObject(1) ?: continue
                val f1Name = f1Obj.optJSONObject("athlete")?.optString("displayName", "")?.trim().orEmpty()
                val f2Name = f2Obj.optJSONObject("athlete")?.optString("displayName", "")?.trim().orEmpty()
                if (f1Name.isBlank() || f2Name.isBlank()) continue

                val f1WinRate = parseRecordWinRate(f1Obj.optJSONArray("records")) ?: 0.65
                val f2WinRate = parseRecordWinRate(f2Obj.optJSONArray("records")) ?: 0.65
                val firstOdds = comp.optJSONArray("odds")?.optJSONObject(0)
                val providerName = firstOdds?.optJSONObject("provider")?.optString("name", null)
                val odd1 = parseMoneyline(firstOdds?.optJSONObject("homeTeamOdds"))
                    ?: estimateMmaOdd(f1WinRate, f2WinRate, true)
                val odd2 = parseMoneyline(firstOdds?.optJSONObject("awayTeamOdds"))
                    ?: estimateMmaOdd(f1WinRate, f2WinRate, false)

                val isMain = i == 0 || comp.optJSONObject("format")?.optJSONObject("regulation")?.optInt("periods", 3) == 5
                val scheduledRounds = if (isMain) 5 else 3
                val roundsLine = if (scheduledRounds == 5) 2.5 else 2.5
                val msUntilFight = parsedDate.time - System.currentTimeMillis()
                val isLive = state == "in" && msUntilFight <= 15L * 60_000L
                val clock = comp.optJSONObject("status")?.optJSONObject("type")?.optString("shortDetail", "").orEmpty().trim()
                val liveScore = if (isLive) clock.ifBlank { "Ao Vivo" } else ""

                out.add(
                    DatedProMatch(
                        kickoffMillis = parsedDate.time,
                        isLive = isLive,
                        priority = priority,
                        match = RawProSportMatchData(
                            id = "espn_mma_ufc_$compId",
                            sport = SportMode.MMA,
                            dataHoraWet = formatDateToPortugalLabel(parsedDate),
                            competicao = eventTitle.ifBlank { "UFC" },
                            equipaCasa = f1Name,
                            equipaFora = f2Name,
                            expectedHome = roundsLine / 2.0,
                            expectedAway = roundsLine / 2.0,
                            homeWinRate = f1WinRate,
                            awayWinRate = f2WinRate,
                            notes = "UFC ($scheduledRounds Rounds) • Registo ${(f1WinRate * 100).toInt()}% vs ${(f2WinRate * 100).toInt()}%",
                            totalLine = roundsLine,
                            homeSpreadLine = 0.0,
                            oddHomeMl = odd1,
                            oddAwayMl = odd2,
                            oddHomeSpread = 1.88,
                            oddAwaySpread = 1.88,
                            oddTotalOver = 1.85,
                            oddTotalUnder = 1.90,
                            fontesVerificadas = listOfNotNull("Feed Oficial • UFC", providerName?.let { "Odds Oficiais" }),
                            kickoffMillis = parsedDate.time,
                            isLive = isLive,
                            liveScoreText = liveScore,
                            regulationPeriods = scheduledRounds,
                            periodMinutes = 5,
                            marketSentimentScore = if (providerName != null) 66 else 58
                        )
                    )
                )
            }
        }
        return out
    }

    private fun parseLinescores(arr: JSONArray?): List<Int> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<Int>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val v = obj.optDouble("value", Double.NaN)
            if (!v.isNaN()) out.add(v.toInt().coerceAtLeast(0))
            else obj.optString("displayValue", "").trim().toIntOrNull()?.let { out.add(it.coerceAtLeast(0)) }
        }
        return out
    }

    private fun parseRecordWinRate(records: JSONArray?): Double? {
        if (records == null || records.length() == 0) return null
        val summary = records.optJSONObject(0)?.optString("summary", "").orEmpty().trim()
        val parts = summary.split("-")
        if (parts.size < 2) return null
        val w = parts[0].toDoubleOrNull() ?: return null
        val l = parts[1].toDoubleOrNull() ?: return null
        return if (w + l > 0.0) (w / (w + l)).coerceIn(0.15, 0.90) else null
    }

    private fun estimateMlFromDiff(diff: Double, sport: SportMode, isHome: Boolean): Double {
        val sd = when (sport) {
            SportMode.HOCKEY -> 2.4
            SportMode.AMERICAN_FOOTBALL -> 13.5
            SportMode.BASEBALL -> 3.4
            else -> 3.0
        }
        val pHome = com.example.quant.BasketballQuantEngine.normalCdf(diff / sd).coerceIn(0.12, 0.88)
        val p = if (isHome) pHome else (1.0 - pHome)
        return round2((1.0 / (p * 1.055)).coerceIn(1.08, 12.0))
    }

    private fun estimateMmaOdd(w1: Double, w2: Double, isFirst: Boolean): Double {
        val p1 = (0.50 + (w1 - w2) * 0.70).coerceIn(0.22, 0.78)
        val p = if (isFirst) p1 else 1.0 - p1
        return round2((1.0 / (p * 1.055)).coerceIn(1.12, 9.0))
    }

    private fun parseMoneyline(obj: JSONObject?): Double? {
        if (obj == null) return null
        val ml = obj.optDouble("moneyLine", Double.NaN)
        if (!ml.isNaN() && abs(ml) >= 100.0) return americanToDecimal(ml)
        return null
    }

    private fun parseSpreadOdd(obj: JSONObject?): Double? {
        if (obj == null) return null
        val sp = obj.optDouble("spreadOdds", Double.NaN)
        if (!sp.isNaN() && abs(sp) >= 100.0) return americanToDecimal(sp)
        return null
    }

    private fun parseAmericanField(obj: JSONObject?, key: String): Double? {
        if (obj == null) return null
        val v = obj.optDouble(key, Double.NaN)
        if (!v.isNaN() && abs(v) >= 100.0) return americanToDecimal(v)
        return null
    }

    private fun americanToDecimal(american: Double): Double {
        val raw = if (american > 0.0) 1.0 + (american / 100.0) else 1.0 + (100.0 / abs(american))
        return round2(raw.coerceIn(1.04, 22.0))
    }

    internal fun expandCompactDaysForUsTimezone(isoDates: List<String>): List<String> {
        val lisbonTz = TimeZone.getTimeZone("Europe/Lisbon")
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = lisbonTz }
        val compactFmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = lisbonTz }
        val set = LinkedHashSet<String>()
        for (iso in isoDates) {
            val d = runCatching { isoFmt.parse(iso) }.getOrNull() ?: continue
            for (delta in listOf(-1, 0, 1)) {
                val cal = Calendar.getInstance(lisbonTz).apply {
                    time = d
                    add(Calendar.DAY_OF_MONTH, delta)
                }
                set.add(compactFmt.format(cal.time))
            }
        }
        return set.toList()
    }

    private fun buildUpcomingCompactDays(todayIso: String, countDays: Int): List<String> {
        val lisbonTz = TimeZone.getTimeZone("Europe/Lisbon")
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = lisbonTz }
        val compactFmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = lisbonTz }
        val base = runCatching { isoFmt.parse(todayIso) }.getOrNull() ?: Date()
        return (1..countDays).map { offset ->
            val cal = Calendar.getInstance(lisbonTz).apply {
                time = base
                add(Calendar.DAY_OF_MONTH, offset)
            }
            compactFmt.format(cal.time)
        }
    }

    private fun parseUtcDate(isoUtc: String): Date? {
        if (isoUtc.isBlank()) return null
        val utcTz = TimeZone.getTimeZone("UTC")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mmXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = utcTz
                    isLenient = false
                }.parse(isoUtc)
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun extractPortugalIsoDate(isoUtc: String): String? =
        parseUtcDate(isoUtc)?.let { formatDateToPortugalIso(it) }

    private fun formatDateToPortugalIso(date: Date): String {
        val tz = TimeZone.getTimeZone("Europe/Lisbon")
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(date)
    }

    private fun formatDateToPortugalLabel(date: Date): String {
        val tz = TimeZone.getTimeZone("Europe/Lisbon")
        val out = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "PT")).apply { timeZone = tz }
        val suffix = if (tz.inDaylightTime(date)) "WEST" else "WET"
        return "${out.format(date)} $suffix"
    }

    private fun formatIsoToShortPt(iso: String): String {
        val p = iso.split("-")
        return if (p.size == 3) "${p[2]}/${p[1]}" else iso
    }

    private fun httpGet(
        urlString: String,
        successCounter: AtomicInteger?,
        failedCounter: AtomicInteger?,
        timeoutMs: Int = 8_000
    ): String? {
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                useCaches = false
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) BetQuantAI/1.0")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate")
                setRequestProperty("Pragma", "no-cache")
            }
            try {
                val code = conn.responseCode
                if (code in 200..299) {
                    successCounter?.incrementAndGet()
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    failedCounter?.incrementAndGet()
                    null
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            failedCounter?.incrementAndGet()
            Log.w(TAG, "HTTP error for $urlString: ${e.message}")
            null
        }
    }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
}
