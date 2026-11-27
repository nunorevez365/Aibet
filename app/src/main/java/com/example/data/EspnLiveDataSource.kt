package com.example.data

import android.util.Log
import com.example.quant.GroundingSource
import com.example.quant.QuantEngine
import com.example.quant.RawMatchData
import com.example.quant.TemporalCycle
import com.example.quant.TemporalCycleInfo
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.round

private const val TAG = "EspnLiveDataSource"

/**
 * Real-time public soccer fixtures, season standings, and live odds client using ESPN's
 * official JSON endpoints (zero API key, zero Gemini quota consumption).
 *
 * IMPORTANT: ESPN's soccer scoreboard endpoint frequently rejects hyphenated cross-day ranges
 * (`?dates=YYYYMMDD-YYYYMMDD`) with HTTP 400 or empty arrays. We therefore query day-by-day
 * using single-date `?dates=YYYYMMDD` requests (plus a default `/scoreboard` fallback still
 * strictly filtered by Portugal WET/WEST dates) across all major European & Portuguese leagues.
 */
class EspnLiveDataSource {

    private data class LeagueConfig(
        val slug: String,
        val displayName: String,
        val defaultAvgGoalsPerTeam: Double,
        val baseElo: Double
    )

    private data class TeamSeasonStats(
        val teamId: String,
        val teamName: String,
        val gamesPlayed: Int,
        val goalsFor: Int,
        val goalsAgainst: Int,
        val points: Int
    ) {
        val gfPerGame: Double get() = if (gamesPlayed > 0) goalsFor.toDouble() / gamesPlayed else 1.35
        val gaPerGame: Double get() = if (gamesPlayed > 0) goalsAgainst.toDouble() / gamesPlayed else 1.35
        val ppg: Double get() = if (gamesPlayed > 0) points.toDouble() / gamesPlayed else 1.35
    }

    private data class DatedMatch(
        val kickoffMillis: Long,
        val isLive: Boolean,
        val match: RawMatchData
    )

    private data class LeagueFetchOutcome(
        val matches: List<DatedMatch>,
        val source: GroundingSource?,
        val observedUpcomingDatesWet: Set<String>
    )

    private val leagueCatalog = listOf(
        LeagueConfig("por.1", "Liga Portugal Betclic", 1.35, 1640.0),
        LeagueConfig("eng.1", "Premier League", 1.48, 1740.0),
        LeagueConfig("esp.1", "LaLiga", 1.34, 1710.0),
        LeagueConfig("ger.1", "Bundesliga", 1.56, 1700.0),
        LeagueConfig("ita.1", "Serie A", 1.32, 1700.0),
        LeagueConfig("fra.1", "Ligue 1", 1.38, 1660.0),
        LeagueConfig("uefa.champions", "UEFA Champions League", 1.48, 1780.0),
        LeagueConfig("uefa.europa", "UEFA Europa League", 1.42, 1690.0),
        LeagueConfig("uefa.europa.conf", "UEFA Conference League", 1.38, 1620.0),
        LeagueConfig("ned.1", "Eredivisie", 1.55, 1620.0),
        LeagueConfig("eng.fa", "FA Cup", 1.40, 1660.0),
        LeagueConfig("eng.league_cup", "EFL Cup", 1.40, 1660.0),
        LeagueConfig("esp.copa_del_rey", "Copa del Rey", 1.38, 1650.0),
        LeagueConfig("uefa.nations", "UEFA Nations League", 1.35, 1700.0)
    )

    private val extendedCatalogBySlug: Map<String, LeagueConfig> = (
        leagueCatalog + listOf(
            LeagueConfig("por.2", "Liga Portugal 2", 1.28, 1500.0),
            LeagueConfig("eng.2", "Championship", 1.36, 1590.0),
            LeagueConfig("esp.2", "LaLiga 2", 1.24, 1540.0),
            LeagueConfig("ita.2", "Serie B", 1.26, 1530.0),
            LeagueConfig("ger.2", "2. Bundesliga", 1.50, 1560.0),
            LeagueConfig("fra.2", "Ligue 2", 1.24, 1520.0),
            LeagueConfig("tur.1", "Süper Lig", 1.44, 1590.0),
            LeagueConfig("bel.1", "Pro League Bélgica", 1.44, 1590.0),
            LeagueConfig("sco.1", "Premiership Escócia", 1.40, 1550.0),
            LeagueConfig("bra.1", "Brasileirão Série A", 1.30, 1620.0),
            LeagueConfig("arg.1", "Liga Profesional Argentina", 1.18, 1580.0),
            LeagueConfig("usa.1", "MLS", 1.50, 1560.0),
            LeagueConfig("ksa.1", "Saudi Pro League", 1.48, 1560.0),
            LeagueConfig("mex.1", "Liga MX", 1.40, 1570.0),
            LeagueConfig("conmebol.libertadores", "Copa Libertadores", 1.32, 1630.0)
        )
        ).associateBy { it.slug }

    private val standingsCache = ConcurrentHashMap<String, Map<String, TeamSeasonStats>>()

    data class EspnFetchPayload(
        val effectiveCycleInfo: TemporalCycleInfo,
        val matches: List<RawMatchData>,
        val sources: List<GroundingSource>,
        val expandedWindow: Boolean,
        val diagnosticError: String? = null
    )

    suspend fun fetchConfirmedMatches(selectedCycleInfo: TemporalCycleInfo): EspnFetchPayload =
        withContext(Dispatchers.IO) {
            val allowedDatesWet = selectedCycleInfo.exactDatesIso.toSet()
            val compactDays = selectedCycleInfo.exactDatesIso
                .mapNotNull { isoToCompactDate(it) }
                .distinct()

            val orderedLeagues = if (selectedCycleInfo.cycle == TemporalCycle.CYCLE_A_MIDWEEK) {
                val prioritySlugs = setOf("uefa.champions", "uefa.europa", "uefa.europa.conf", "eng.league_cup", "esp.copa_del_rey", "uefa.nations")
                leagueCatalog.sortedBy { if (it.slug in prioritySlugs) 0 else 1 }
            } else {
                leagueCatalog
            }

            val successHttp = AtomicInteger(0)
            val failedHttp = AtomicInteger(0)

            val outcomes = fetchAcrossLeagues(
                leagues = orderedLeagues,
                compactDays = compactDays,
                allowedDatesWet = allowedDatesWet,
                successHttp = successHttp,
                failedHttp = failedHttp
            )

            val allDatedMatches = outcomes.flatMap { it.matches }
            val allSources = outcomes.mapNotNull { it.source }.distinctBy { it.uri }
            val observedNearbyDates = outcomes
                .flatMap { it.observedUpcomingDatesWet }
                .distinct()
                .sorted()

            // Prioritize live ("in") games first, then upcoming ("pre") strictly chronologically by Portugal hour
            val sortedMatches = allDatedMatches
                .sortedWith(compareByDescending<DatedMatch> { it.isLive }.thenBy { it.kickoffMillis })
                .map { it.match }
                .distinctBy { "${it.equipaCasa.lowercase(Locale.ROOT)}_${it.equipaFora.lowercase(Locale.ROOT)}" }
                .take(14)

            val diag = when {
                sortedMatches.size >= 2 -> null
                successHttp.get() == 0 && failedHttp.get() > 0 -> {
                    "Falha de ligação à rede ao consultar os servidores oficiais (ESPN). Verifica a ligação à internet e tenta novamente."
                }
                sortedMatches.size == 1 -> {
                    val only = sortedMatches.first()
                    "Apenas 1 jogo oficial encontrado (${only.equipaCasa} vs ${only.equipaFora}) nos dias escolhidos. Marca mais 1 dia para gerar boletins combinados."
                }
                else -> {
                    val rangeLabel = if (selectedCycleInfo.startDateIso == selectedCycleInfo.endDateIso) {
                        selectedCycleInfo.startDateIso
                    } else {
                        "${selectedCycleInfo.startDateIso} a ${selectedCycleInfo.endDateIso}"
                    }
                    val hint = if (observedNearbyDates.isNotEmpty()) {
                        val pretty = observedNearbyDates.take(4).joinToString(", ") { formatIsoToShortPt(it) }
                        " Próximos dias com jogos confirmados: $pretty."
                    } else {
                        ""
                    }
                    "Sem jogos oficiais agendados nas ligas principais entre $rangeLabel.$hint"
                }
            }

            EspnFetchPayload(
                effectiveCycleInfo = selectedCycleInfo,
                matches = sortedMatches,
                sources = allSources,
                expandedWindow = false,
                diagnosticError = diag
            )
        }

    /**
     * Ultra-fast global "Todos os Jogos Hoje (Pré & Live)" fetch using ESPN's single-endpoint
     * `soccer/all/scoreboard?dates=YYYYMMDD` (covers ~90% of Betclic daily football slate in 1 call),
     * augmented with parallel standings for major leagues and odds/form-calibrated xG for all others.
     * When `fastLivePulse = true`, reuses cached standings so live score/clock updates complete in ~400ms.
     */
    suspend fun fetchAllTodayMatches(
        todayCycleInfo: TemporalCycleInfo,
        fastLivePulse: Boolean = false
    ): EspnFetchPayload =
        withContext(Dispatchers.IO) {
            val allowedDatesWet = todayCycleInfo.exactDatesIso.toSet()
            val compactDays = todayCycleInfo.exactDatesIso
                .mapNotNull { isoToCompactDate(it) }
                .distinct()

            val successHttp = AtomicInteger(0)
            val failedHttp = AtomicInteger(0)

            val uniqueEventsById = LinkedHashMap<String, JSONObject>()
            val observedDates = LinkedHashSet<String>()
            val leagueNamesBySlug = HashMap<String, String>()

            // 1. Primary fast call: ESPN global soccer/all/scoreboard (single request per date!)
            val httpTimeout = if (fastLivePulse) 4_500 else 7_000
            for (dayCompact in compactDays) {
                val allUrl = "https://site.api.espn.com/apis/site/v2/sports/soccer/all/scoreboard?dates=$dayCompact"
                val body = httpGet(allUrl, successHttp, failedHttp, timeoutMs = httpTimeout)
                if (body != null) {
                    collectGlobalSoccerEvents(body, uniqueEventsById, observedDates, leagueNamesBySlug)
                }
            }

            // Filter to live ("in") or upcoming ("pre") matching today's Portugal date
            val matchingGlobal = uniqueEventsById.values.filter { ev ->
                val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return@filter false
                val state = comp.optJSONObject("status")?.optJSONObject("type")?.optString("state", "")
                    .orEmpty().lowercase(Locale.ROOT)
                if (state == "post") return@filter false
                val utcStr = comp.optString("date", ev.optString("date", ""))
                val wetIso = extractPortugalIsoDate(utcStr)
                wetIso != null && wetIso in allowedDatesWet
            }

            val allDated = mutableListOf<DatedMatch>()
            val sources = mutableListOf<GroundingSource>()

            if (matchingGlobal.isNotEmpty()) {
                val grouped = LinkedHashMap<String, MutableList<JSONObject>>()
                for (ev in matchingGlobal) {
                    val slug = resolveEventLeagueSlug(ev)
                    grouped.getOrPut(slug) { mutableListOf() }.add(ev)
                }

                // In fastLivePulse mode, reuse in-memory cached standings (zero extra HTTP latency!).
                val activeKnownSlugs = grouped.keys.filter { it in extendedCatalogBySlug }.take(12)
                val missingStandingsSlugs = if (fastLivePulse) {
                    emptyList()
                } else {
                    activeKnownSlugs.filter { !standingsCache.containsKey(it) }
                }
                if (missingStandingsSlugs.isNotEmpty()) {
                    withTimeoutOrNull(4_500L) {
                        coroutineScope {
                            val sem = Semaphore(8)
                            missingStandingsSlugs.map { slug ->
                                async {
                                    val st = sem.withPermit { fetchLeagueStandings(slug, timeoutMs = 4_000) }
                                    if (st.isNotEmpty()) standingsCache[slug] = st
                                }
                            }.awaitAll()
                        }
                    }
                }

                for ((slug, eventsInLeague) in grouped) {
                    val config = extendedCatalogBySlug[slug] ?: LeagueConfig(
                        slug = slug,
                        displayName = leagueNamesBySlug[slug]
                            ?: resolveEventLeagueName(eventsInLeague.firstOrNull())
                            ?: slug.replace(".", " ").uppercase(Locale.ROOT),
                        defaultAvgGoalsPerTeam = 1.35,
                        baseElo = 1560.0
                    )
                    val standings = standingsCache[slug].orEmpty()
                    allDated.addAll(
                        parseScoreboardEvents(
                            events = eventsInLeague,
                            league = config,
                            standings = standings,
                            allowedDatesWet = allowedDatesWet
                        )
                    )
                }

                sources.add(
                    GroundingSource(
                        title = "ESPN Global • Todos os Jogos de Futebol Hoje",
                        uri = "https://www.espn.com/soccer/scoreboard"
                    )
                )
            }

            // 2. Fallback: only run full catalog sweep on non-pulse loads when global returned < 6 games
            if (!fastLivePulse && allDated.size < 6) {
                val fallbackOutcomes = withTimeoutOrNull(7_000L) {
                    fetchAcrossLeagues(
                        leagues = leagueCatalog,
                        compactDays = compactDays,
                        allowedDatesWet = allowedDatesWet,
                        successHttp = successHttp,
                        failedHttp = failedHttp
                    )
                }.orEmpty()
                allDated.addAll(fallbackOutcomes.flatMap { it.matches })
                sources.addAll(fallbackOutcomes.mapNotNull { it.source })
            }

            val sortedMatches = allDated
                .sortedWith(compareByDescending<DatedMatch> { it.isLive }.thenBy { it.kickoffMillis })
                .map { it.match }
                .distinctBy { "${it.equipaCasa.lowercase(Locale.ROOT)}_${it.equipaFora.lowercase(Locale.ROOT)}" }
                .take(120)

            val diag = if (sortedMatches.isEmpty() && successHttp.get() == 0 && failedHttp.get() > 0) {
                "Sem ligação aos servidores oficiais de Futebol. Verifica a internet."
            } else {
                null
            }

            EspnFetchPayload(
                effectiveCycleInfo = todayCycleInfo,
                matches = sortedMatches,
                sources = sources.distinctBy { it.uri },
                expandedWindow = false,
                diagnosticError = diag
            )
        }

    private fun collectGlobalSoccerEvents(
        body: String,
        targetById: MutableMap<String, JSONObject>,
        observedUpcomingDates: MutableSet<String>,
        leagueNamesBySlug: MutableMap<String, String>
    ) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return
        val leaguesArr = json.optJSONArray("leagues")
        if (leaguesArr != null) {
            for (l in 0 until leaguesArr.length()) {
                val lg = leaguesArr.optJSONObject(l) ?: continue
                val slug = lg.optString("slug", "").trim().lowercase(Locale.ROOT)
                val name = lg.optString("name", lg.optString("abbreviation", "")).trim()
                if (slug.isNotBlank() && name.isNotBlank()) {
                    leagueNamesBySlug[slug] = name
                }
            }
        }
        collectScoreboardEvents(body, targetById, observedUpcomingDates)
    }

    private fun resolveEventLeagueSlug(event: JSONObject): String {
        val seasonSlug = event.optJSONObject("season")?.optString("slug", "").orEmpty().trim()
        val leagueSlug = event.optJSONObject("league")?.optString("slug", "").orEmpty().trim()
        val uid = event.optString("uid", "")
        if (leagueSlug.isNotBlank()) return leagueSlug.lowercase(Locale.ROOT)
        // Sometimes ESPN puts slug in links[0].href like ".../league/eng.1"
        val links = event.optJSONArray("links")
        if (links != null) {
            for (i in 0 until links.length()) {
                val href = links.optJSONObject(i)?.optString("href", "").orEmpty()
                val match = Regex("/league/([a-z0-9._-]+)", RegexOption.IGNORE_CASE).find(href)
                if (match != null) return match.groupValues[1].lowercase(Locale.ROOT)
            }
        }
        if (seasonSlug.isNotBlank() && !seasonSlug.equals("regular-season", ignoreCase = true)) {
            return seasonSlug.lowercase(Locale.ROOT)
        }
        return if (uid.isNotBlank()) "espn_${uid.take(12)}" else "soccer.world"
    }

    private fun resolveEventLeagueName(event: JSONObject?): String? {
        if (event == null) return null
        val direct = event.optJSONObject("league")?.optString("name", "")?.trim()
        if (!direct.isNullOrBlank()) return direct
        val shortDirect = event.optJSONObject("league")?.optString("shortName", "")?.trim()
        if (!shortDirect.isNullOrBlank()) return shortDirect
        val seasonName = event.optJSONObject("season")?.optString("displayName", "")?.trim()
        if (!seasonName.isNullOrBlank() && seasonName.length > 4 && !seasonName.all { it.isDigit() || it == '-' }) {
            return seasonName
        }
        return null
    }

    private suspend fun fetchAcrossLeagues(
        leagues: List<LeagueConfig>,
        compactDays: List<String>,
        allowedDatesWet: Set<String>,
        successHttp: AtomicInteger,
        failedHttp: AtomicInteger
    ): List<LeagueFetchOutcome> = coroutineScope {
        val semaphore = Semaphore(8)

        val jobs = leagues.map { league ->
            async {
                runCatching {
                    val uniqueEventsById = LinkedHashMap<String, JSONObject>()
                    val observedDates = LinkedHashSet<String>()

                    // 1. Query day-by-day using single-date `?dates=YYYYMMDD` (avoids ESPN HTTP 400 on hyphenated ranges)
                    for (dayCompact in compactDays) {
                        val url = "https://site.api.espn.com/apis/site/v2/sports/soccer/${league.slug}/scoreboard?dates=$dayCompact"
                        val body = semaphore.withPermit { httpGet(url, successHttp, failedHttp) } ?: continue
                        collectScoreboardEvents(body, uniqueEventsById, observedDates)
                    }

                    // 2. Safety check: if single-day queries returned zero matching events for this league,
                    //    also inspect the default `/scoreboard` (no `?dates=`) to catch current tournament matchdays
                    //    AND collect nearby upcoming dates for helpful diagnostics.
                    val hasMatchAfterDays = uniqueEventsById.values.any { ev ->
                        val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return@any false
                        val utcStr = comp.optString("date", ev.optString("date", ""))
                        val wetIso = extractPortugalIsoDate(utcStr)
                        wetIso != null && wetIso in allowedDatesWet
                    }
                    if (!hasMatchAfterDays) {
                        val defaultUrl = "https://site.api.espn.com/apis/site/v2/sports/soccer/${league.slug}/scoreboard"
                        val body = semaphore.withPermit { httpGet(defaultUrl, successHttp, failedHttp) }
                        if (body != null) {
                            collectScoreboardEvents(body, uniqueEventsById, observedDates)
                        }
                    }

                    val matchingEvents = uniqueEventsById.values.filter { ev ->
                        val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return@filter false
                        val utcStr = comp.optString("date", ev.optString("date", ""))
                        val wetIso = extractPortugalIsoDate(utcStr)
                        wetIso != null && wetIso in allowedDatesWet
                    }

                    if (matchingEvents.isEmpty()) {
                        return@runCatching LeagueFetchOutcome(
                            matches = emptyList(),
                            source = null,
                            observedUpcomingDatesWet = observedDates
                        )
                    }

                    val standingsMap = semaphore.withPermit { fetchLeagueStandings(league.slug) }
                    val parsed = parseScoreboardEvents(
                        events = matchingEvents,
                        league = league,
                        standings = standingsMap,
                        allowedDatesWet = allowedDatesWet
                    )

                    val source = if (parsed.isNotEmpty()) {
                        GroundingSource(
                            title = "ESPN • ${league.displayName}",
                            uri = "https://www.espn.com/soccer/scoreboard/_/league/${league.slug}"
                        )
                    } else {
                        null
                    }
                    LeagueFetchOutcome(
                        matches = parsed,
                        source = source,
                        observedUpcomingDatesWet = observedDates
                    )
                }.onFailure { err ->
                    Log.w(TAG, "ESPN fetch skipped for ${league.slug}: ${err.message}")
                }.getOrNull()
            }
        }

        jobs.awaitAll().filterNotNull()
    }

    private fun collectScoreboardEvents(
        body: String,
        targetById: MutableMap<String, JSONObject>,
        observedUpcomingDates: MutableSet<String>
    ) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return
        val events = json.optJSONArray("events") ?: return
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val id = ev.optString("id", "").ifBlank { "ev_${targetById.size}_$i" }
            targetById.putIfAbsent(id, ev)

            val comp = ev.optJSONArray("competitions")?.optJSONObject(0)
            val statusState = comp?.optJSONObject("status")
                ?.optJSONObject("type")
                ?.optString("state", "")
                .orEmpty()
                .lowercase(Locale.ROOT)
            if (statusState != "post") {
                val utcStr = comp?.optString("date", ev.optString("date", "")) ?: ev.optString("date", "")
                extractPortugalIsoDate(utcStr)?.let { observedUpcomingDates.add(it) }
            }
        }
    }

    private fun fetchLeagueStandings(slug: String, timeoutMs: Int = 9_000): Map<String, TeamSeasonStats> {
        val url = "https://site.api.espn.com/apis/v2/sports/soccer/$slug/standings"
        val body = runCatching { httpGet(url, null, null, timeoutMs) }.getOrNull() ?: return emptyMap()
        return runCatching { parseStandingsMap(JSONObject(body)) }.getOrDefault(emptyMap())
    }

    private fun parseStandingsMap(root: JSONObject): Map<String, TeamSeasonStats> {
        val map = mutableMapOf<String, TeamSeasonStats>()

        fun consumeEntries(entries: JSONArray?) {
            if (entries == null) return
            for (i in 0 until entries.length()) {
                val entry = entries.optJSONObject(i) ?: continue
                val team = entry.optJSONObject("team") ?: continue
                val teamId = team.optString("id", "").trim()
                val teamName = team.optString("displayName", team.optString("name", "")).trim()
                if (teamId.isBlank() && teamName.isBlank()) continue

                val statsArr = entry.optJSONArray("stats") ?: JSONArray()
                var gp = 0
                var gf = 0
                var ga = 0
                var pts = 0
                for (s in 0 until statsArr.length()) {
                    val stat = statsArr.optJSONObject(s) ?: continue
                    val name = stat.optString("name", "")
                    val value = stat.optDouble("value", Double.NaN)
                    if (value.isNaN()) continue
                    when (name) {
                        "gamesPlayed" -> gp = value.toInt()
                        "pointsFor" -> gf = value.toInt()
                        "pointsAgainst" -> ga = value.toInt()
                        "points" -> pts = value.toInt()
                    }
                }
                val record = TeamSeasonStats(teamId, teamName, gp, gf, ga, pts)
                if (teamId.isNotBlank()) map[teamId] = record
                if (teamName.isNotBlank()) map[teamName.lowercase(Locale.ROOT)] = record
            }
        }

        consumeEntries(root.optJSONObject("standings")?.optJSONArray("entries"))
        val children = root.optJSONArray("children")
        if (children != null) {
            for (c in 0 until children.length()) {
                val child = children.optJSONObject(c) ?: continue
                consumeEntries(child.optJSONObject("standings")?.optJSONArray("entries"))
            }
        }
        return map
    }

    private fun parseScoreboardEvents(
        events: List<JSONObject>,
        league: LeagueConfig,
        standings: Map<String, TeamSeasonStats>,
        allowedDatesWet: Set<String>
    ): List<DatedMatch> {
        val results = mutableListOf<DatedMatch>()
        val leagueAvgGf = standings.values
            .filter { it.gamesPlayed >= 3 }
            .map { it.gfPerGame }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.coerceIn(1.05, 1.85)
            ?: league.defaultAvgGoalsPerTeam

        events.forEachIndexed { idx, event ->
            val eventId = event.optString("id", "ev_$idx")
            val comp = event.optJSONArray("competitions")?.optJSONObject(0) ?: return@forEachIndexed

            val statusState = comp.optJSONObject("status")
                ?.optJSONObject("type")
                ?.optString("state", "")
                .orEmpty()
                .lowercase(Locale.ROOT)
            // Skip already finished games; keep upcoming ("pre") and live ("in") fixtures
            if (statusState == "post") return@forEachIndexed

            val utcStr = comp.optString("date", event.optString("date", ""))
            val parsedDate = parseUtcDate(utcStr) ?: return@forEachIndexed
            val wetIsoDate = formatDateToPortugalIso(parsedDate)
            // STRICT filter: discard any fixture not falling on the user's selected WET/WEST dates!
            if (wetIsoDate !in allowedDatesWet) return@forEachIndexed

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

            val homeTeamObj = homeObj.optJSONObject("team") ?: return@forEachIndexed
            val awayTeamObj = awayObj.optJSONObject("team") ?: return@forEachIndexed
            val homeName = homeTeamObj.optString("displayName", homeTeamObj.optString("shortDisplayName", "")).trim()
            val awayName = awayTeamObj.optString("displayName", awayTeamObj.optString("shortDisplayName", "")).trim()
            if (homeName.isBlank() || awayName.isBlank()) return@forEachIndexed

            val homeId = homeTeamObj.optString("id", "")
            val awayId = awayTeamObj.optString("id", "")

            val homeStats = standings[homeId] ?: standings[homeName.lowercase(Locale.ROOT)]
            val awayStats = standings[awayId] ?: standings[awayName.lowercase(Locale.ROOT)]

            var (xgHome, xgAway) = estimateEmpiricalXg(
                homeStats = homeStats,
                awayStats = awayStats,
                homeForm = homeObj.optString("form", ""),
                awayForm = awayObj.optString("form", ""),
                leagueAvg = leagueAvgGf
            )

            var eloHome = estimateEmpiricalElo(homeStats, homeObj.optString("form", ""), league.baseElo)
            var eloAway = estimateEmpiricalElo(awayStats, awayObj.optString("form", ""), league.baseElo)

            val extractedOdds = extractRealOrBaselineOdds(
                oddsArray = comp.optJSONArray("odds"),
                xgHome = xgHome,
                xgAway = xgAway
            )

            // When a league from global `soccer/all` has no separate standings table fetched,
            // anchor xG & Elo cleanly using real live market odds + W-D-L records so probability precision stays razor-sharp!
            if ((homeStats == null || awayStats == null) && extractedOdds.fromProviderName != null) {
                val inv1 = 1.0 / extractedOdds.odd1.coerceAtLeast(1.04)
                val invX = 1.0 / extractedOdds.oddX.coerceAtLeast(1.04)
                val inv2 = 1.0 / extractedOdds.odd2.coerceAtLeast(1.04)
                val sumInv = (inv1 + invX + inv2).coerceAtLeast(0.01)
                val p1 = (inv1 / sumInv).coerceIn(0.05, 0.90)
                val p2 = (inv2 / sumInv).coerceIn(0.05, 0.90)

                val marketTotal = extractedOdds.realOverUnder?.coerceIn(1.75, 4.10) ?: (xgHome + xgAway).coerceIn(2.15, 3.15)
                val strengthShare = ((p1 + 0.5 * (1.0 - p1 - p2))).coerceIn(0.22, 0.78)
                val marketXgH = (marketTotal * strengthShare).coerceIn(0.45, 3.25)
                val marketXgA = (marketTotal * (1.0 - strengthShare)).coerceIn(0.35, 3.00)
                xgHome = round2(xgHome * 0.30 + marketXgH * 0.70)
                xgAway = round2(xgAway * 0.30 + marketXgA * 0.70)

                val ratio = (p1 / p2).coerceIn(0.10, 10.0)
                val marketEloGap = (ln(ratio) / ln(10.0) * 260.0).coerceIn(-340.0, 340.0)
                eloHome = round((league.baseElo + marketEloGap / 2.0).coerceIn(1350.0, 2050.0))
                eloAway = round((league.baseElo - marketEloGap / 2.0).coerceIn(1350.0, 2050.0))
            }

            val kickoffWet = formatDateToPortugalLabel(parsedDate)
            val isLiveMatch = statusState == "in"
            val liveScoreText = if (isLiveMatch) {
                val hScore = homeObj.optString("score", "0").ifBlank { "0" }
                val aScore = awayObj.optString("score", "0").ifBlank { "0" }
                val clock = comp.optJSONObject("status")?.optJSONObject("type")?.optString("shortDetail", "").orEmpty().trim()
                if (clock.isNotBlank()) "$hScore-$aScore ($clock)" else "$hScore-$aScore (Ao Vivo)"
            } else {
                ""
            }
            val formInfo = buildFormSummary(
                homeName,
                homeObj.optString("form", ""),
                awayName,
                awayObj.optString("form", ""),
                extractedOdds.fromProviderName
            )
            val initialSentimentScore = computeInitialSoccerSentiment(
                hasLiveOdds = extractedOdds.fromProviderName != null,
                homeForm = homeObj.optString("form", ""),
                awayForm = awayObj.optString("form", ""),
                odd1 = extractedOdds.odd1,
                odd2 = extractedOdds.odd2
            )

            results.add(
                DatedMatch(
                    kickoffMillis = parsedDate.time,
                    isLive = isLiveMatch,
                    match = RawMatchData(
                        id = "espn_${league.slug}_$eventId",
                        dataHoraWet = kickoffWet,
                        competicao = league.displayName,
                        equipaCasa = homeName,
                        equipaFora = awayName,
                        xgCasaEstimado = xgHome,
                        xgForaEstimado = xgAway,
                        lesoesChave = formInfo,
                        eloCasaEstimado = eloHome,
                        eloForaEstimado = eloAway,
                        odd1 = extractedOdds.odd1,
                        oddX = extractedOdds.oddX,
                        odd2 = extractedOdds.odd2,
                        oddOver25 = extractedOdds.oddOver25,
                        oddUnder35 = extractedOdds.oddUnder35,
                        oddBtts = extractedOdds.oddBtts,
                        fontesVerificadas = listOfNotNull(
                            "ESPN (${league.displayName})",
                            extractedOdds.fromProviderName?.let { "Odds: $it" }
                        ),
                        kickoffMillis = parsedDate.time,
                        isLive = isLiveMatch,
                        liveScoreText = liveScoreText,
                        marketSentimentScore = initialSentimentScore,
                        marketSentimentNote = ""
                    )
                )
            )
        }
        return results
    }

    private fun estimateEmpiricalXg(
        homeStats: TeamSeasonStats?,
        awayStats: TeamSeasonStats?,
        homeForm: String,
        awayForm: String,
        leagueAvg: Double
    ): Pair<Double, Double> {
        val priorGames = 4.0

        val homeAttack = if (homeStats != null && homeStats.gamesPlayed > 0) {
            (homeStats.goalsFor + priorGames * leagueAvg) / (homeStats.gamesPlayed + priorGames)
        } else {
            leagueAvg * formMultiplier(homeForm)
        }
        val homeDefense = if (homeStats != null && homeStats.gamesPlayed > 0) {
            (homeStats.goalsAgainst + priorGames * leagueAvg) / (homeStats.gamesPlayed + priorGames)
        } else {
            leagueAvg / formMultiplier(homeForm)
        }

        val awayAttack = if (awayStats != null && awayStats.gamesPlayed > 0) {
            (awayStats.goalsFor + priorGames * leagueAvg) / (awayStats.gamesPlayed + priorGames)
        } else {
            leagueAvg * formMultiplier(awayForm)
        }
        val awayDefense = if (awayStats != null && awayStats.gamesPlayed > 0) {
            (awayStats.goalsAgainst + priorGames * leagueAvg) / (awayStats.gamesPlayed + priorGames)
        } else {
            leagueAvg / formMultiplier(awayForm)
        }

        val rawHomeXg = ((homeAttack * awayDefense) / leagueAvg) * 1.11
        val rawAwayXg = ((awayAttack * homeDefense) / leagueAvg) * 0.91

        return round2(rawHomeXg.coerceIn(0.45, 3.30)) to round2(rawAwayXg.coerceIn(0.35, 3.00))
    }

    private fun formMultiplier(form: String): Double {
        if (form.isBlank()) return 1.0
        val recent = form.uppercase(Locale.ROOT).takeLast(5)
        var score = 0.0
        for (ch in recent) {
            score += when (ch) {
                'W' -> 1.0
                'D' -> 0.0
                'L' -> -1.0
                else -> 0.0
            }
        }
        val normalized = score / max(1, recent.length)
        return (1.0 + normalized * 0.14).coerceIn(0.84, 1.18)
    }

    private fun estimateEmpiricalElo(
        stats: TeamSeasonStats?,
        form: String,
        baseElo: Double
    ): Double {
        val seasonAdj = if (stats != null && stats.gamesPlayed >= 2) {
            val ppgDelta = (stats.ppg - 1.38) * 145.0
            val gdPerGame = (stats.goalsFor - stats.goalsAgainst).toDouble() / stats.gamesPlayed
            ppgDelta + (gdPerGame * 55.0)
        } else {
            0.0
        }
        val formAdj = (formMultiplier(form) - 1.0) * 180.0
        return round(baseElo + seasonAdj + formAdj).coerceIn(1350.0, 2050.0)
    }

    private data class ExtractedOdds(
        val odd1: Double,
        val oddX: Double,
        val odd2: Double,
        val oddOver25: Double,
        val oddUnder35: Double,
        val oddBtts: Double,
        val fromProviderName: String?,
        val realOverUnder: Double? = null
    )

    private fun extractRealOrBaselineOdds(
        oddsArray: JSONArray?,
        xgHome: Double,
        xgAway: Double
    ): ExtractedOdds {
        var providerName: String? = null
        var realOdd1: Double? = null
        var realOddX: Double? = null
        var realOdd2: Double? = null
        var realOverUnder: Double? = null

        if (oddsArray != null && oddsArray.length() > 0) {
            val first = oddsArray.optJSONObject(0)
            if (first != null) {
                providerName = first.optJSONObject("provider")?.optString("name", null)
                realOdd1 = parseEspnOddObject(first.optJSONObject("homeTeamOdds"))
                realOddX = parseEspnOddObject(first.optJSONObject("drawOdds"))
                realOdd2 = parseEspnOddObject(first.optJSONObject("awayTeamOdds"))
                val ou = first.optDouble("overUnder", Double.NaN)
                if (!ou.isNaN() && ou in 1.25..5.5) {
                    realOverUnder = ou
                }
            }
        }

        val rawMatrix = QuantEngine.buildDixonColesMatrix(xgHome, xgAway, rho = QuantEngine.DIXON_COLES_RHO)
        var p1 = 0.0
        var pX = 0.0
        var p2 = 0.0
        var pO25 = 0.0
        var pU35 = 0.0
        var pBtts = 0.0
        for (h in 0 until QuantEngine.MATRIX_SIZE) {
            for (a in 0 until QuantEngine.MATRIX_SIZE) {
                val p = rawMatrix[h][a]
                when {
                    h > a -> p1 += p
                    h == a -> pX += p
                    else -> p2 += p
                }
                if (h + a >= 3) pO25 += p
                if (h + a <= 3) pU35 += p
                if (h >= 1 && a >= 1) pBtts += p
            }
        }

        val margin = 1.055
        fun fairToBookOdd(prob: Double): Double {
            val safe = prob.coerceIn(0.05, 0.90)
            return round2((1.0 / (safe * margin)).coerceIn(1.08, 18.0))
        }

        return ExtractedOdds(
            odd1 = realOdd1 ?: fairToBookOdd(p1),
            oddX = realOddX ?: fairToBookOdd(pX),
            odd2 = realOdd2 ?: fairToBookOdd(p2),
            oddOver25 = fairToBookOdd(pO25),
            oddUnder35 = fairToBookOdd(pU35),
            oddBtts = fairToBookOdd(pBtts),
            fromProviderName = if (realOdd1 != null && realOdd2 != null) providerName ?: "ESPN Odds" else null,
            realOverUnder = realOverUnder
        )
    }

    private fun parseEspnOddObject(obj: JSONObject?): Double? {
        if (obj == null) return null
        val dec = obj.optDouble("decimal", Double.NaN)
        if (!dec.isNaN() && dec > 1.02) return round2(dec)

        val moneyLineNum = obj.optDouble("moneyLine", Double.NaN)
        if (!moneyLineNum.isNaN() && abs(moneyLineNum) >= 100.0) {
            return americanToDecimal(moneyLineNum)
        }
        val oddsStr = obj.optString("odds", "").trim()
        val parsedStr = oddsStr.replace("+", "").toDoubleOrNull()
        if (parsedStr != null && abs(parsedStr) >= 100.0) {
            return americanToDecimal(parsedStr)
        }
        return null
    }

    internal fun americanToDecimal(american: Double): Double {
        val raw = if (american > 0.0) {
            1.0 + (american / 100.0)
        } else {
            1.0 + (100.0 / abs(american))
        }
        return round2(raw.coerceIn(1.04, 25.0))
    }

    private fun buildFormSummary(
        home: String,
        homeForm: String,
        away: String,
        awayForm: String,
        oddsProvider: String?
    ): String {
        val parts = mutableListOf<String>()
        if (homeForm.isNotBlank() || awayForm.isNotBlank()) {
            parts.add("Forma recente: $home (${homeForm.ifBlank { "—" }}) vs $away (${awayForm.ifBlank { "—" }})")
        }
        if (oddsProvider != null) {
            parts.add("Odds 1X2 ao vivo ($oddsProvider) • Editável para Betclic.pt")
        } else {
            parts.add("Odds de mercado base • Toca em 'Ajustar Odds Betclic.pt' na Matriz para editar ao cêntimo")
        }
        return parts.joinToString(" • ")
    }

    private fun computeInitialSoccerSentiment(
        hasLiveOdds: Boolean,
        homeForm: String,
        awayForm: String,
        odd1: Double,
        odd2: Double
    ): Int {
        var score = if (hasLiveOdds) 66 else 56
        val favOdd = minOf(odd1, odd2)
        if (favOdd <= 1.75) score += 8
        val formGap = abs(formMultiplier(homeForm) - formMultiplier(awayForm))
        if (formGap >= 0.08) score += 6
        return score.coerceIn(35, 92)
    }

    internal fun isoToCompactDate(isoDate: String): String? {
        val cleaned = isoDate.trim().replace("-", "")
        return if (cleaned.length == 8 && cleaned.all { it.isDigit() }) cleaned else null
    }

    private fun formatIsoToShortPt(isoDate: String): String {
        val parts = isoDate.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}" else isoDate
    }

    internal fun parseUtcDate(isoUtc: String): Date? {
        if (isoUtc.isBlank()) return null
        val utcTz = TimeZone.getTimeZone("UTC")
        val parsers = listOf(
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mmXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ssZ"
        )
        for (pattern in parsers) {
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

    private fun extractPortugalIsoDate(isoUtc: String): String? {
        val date = parseUtcDate(isoUtc) ?: return null
        return formatDateToPortugalIso(date)
    }

    private fun formatDateToPortugalIso(date: Date): String {
        val lisbonTz = TimeZone.getTimeZone("Europe/Lisbon")
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = lisbonTz }.format(date)
    }

    private fun formatDateToPortugalLabel(date: Date): String {
        val lisbonTz = TimeZone.getTimeZone("Europe/Lisbon")
        val out = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "PT")).apply {
            timeZone = lisbonTz
        }
        val suffix = if (lisbonTz.inDaylightTime(date)) "WEST" else "WET"
        return "${out.format(date)} $suffix"
    }

    private fun httpGet(
        urlString: String,
        successCounter: AtomicInteger?,
        failedCounter: AtomicInteger?,
        timeoutMs: Int = 9_000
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
                    Log.w(TAG, "HTTP $code for $urlString")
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

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0
}
