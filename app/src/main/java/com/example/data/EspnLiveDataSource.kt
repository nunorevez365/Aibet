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
import java.util.Calendar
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
        // Portugal (Betclic.pt & Betano.pt)
        LeagueConfig("por.1", "Liga Portugal Betclic", 1.35, 1640.0),
        LeagueConfig("por.2", "Liga Portugal 2", 1.28, 1500.0),
        LeagueConfig("por.taca.portugal", "Taça de Portugal", 1.38, 1580.0),
        LeagueConfig("por.taca.liga", "Taça da Liga", 1.38, 1580.0),
        // UEFA & Seleções
        LeagueConfig("uefa.champions", "UEFA Champions League", 1.48, 1780.0),
        LeagueConfig("uefa.europa", "UEFA Europa League", 1.42, 1690.0),
        LeagueConfig("uefa.europa.conf", "UEFA Conference League", 1.38, 1620.0),
        LeagueConfig("uefa.nations", "UEFA Nations League", 1.35, 1700.0),
        // Top 5 Europa + 2.ªs Divisões & Taças (sempre na Betclic & Betano PT)
        LeagueConfig("eng.1", "Premier League", 1.48, 1740.0),
        LeagueConfig("eng.2", "Championship", 1.36, 1590.0),
        LeagueConfig("eng.fa", "FA Cup", 1.40, 1660.0),
        LeagueConfig("eng.league_cup", "EFL Cup", 1.40, 1660.0),
        LeagueConfig("esp.1", "LaLiga", 1.34, 1710.0),
        LeagueConfig("esp.2", "LaLiga 2", 1.24, 1540.0),
        LeagueConfig("esp.copa_del_rey", "Copa del Rey", 1.38, 1650.0),
        LeagueConfig("ita.1", "Serie A", 1.32, 1700.0),
        LeagueConfig("ita.2", "Serie B", 1.26, 1530.0),
        LeagueConfig("ita.coppa_italia", "Coppa Italia", 1.36, 1650.0),
        LeagueConfig("ger.1", "Bundesliga", 1.56, 1700.0),
        LeagueConfig("ger.2", "2. Bundesliga", 1.50, 1560.0),
        LeagueConfig("ger.dfb_pokal", "DFB-Pokal", 1.52, 1640.0),
        LeagueConfig("fra.1", "Ligue 1", 1.38, 1660.0),
        LeagueConfig("fra.2", "Ligue 2", 1.24, 1520.0),
        LeagueConfig("fra.coupe_de_france", "Coupe de France", 1.40, 1600.0),
        // Principais Ligas Europeias Betclic.pt & Betano.pt
        LeagueConfig("ned.1", "Eredivisie", 1.55, 1620.0),
        LeagueConfig("bel.1", "Pro League Bélgica", 1.44, 1590.0),
        LeagueConfig("tur.1", "Turquia Süper Lig", 1.44, 1590.0),
        LeagueConfig("sco.1", "Escócia Premiership", 1.40, 1550.0),
        LeagueConfig("gre.1", "Grécia Super League", 1.32, 1540.0),
        LeagueConfig("aut.1", "Áustria Bundesliga", 1.46, 1560.0),
        LeagueConfig("sui.1", "Suíça Super League", 1.46, 1550.0),
        LeagueConfig("den.1", "Dinamarca Superliga", 1.44, 1550.0),
        LeagueConfig("pol.1", "Polónia Ekstraklasa", 1.34, 1510.0),
        // Américas & Arábia (Betclic.pt & Betano.pt)
        LeagueConfig("bra.1", "Brasileirão Série A", 1.30, 1620.0),
        LeagueConfig("arg.1", "Argentina Liga Profesional", 1.18, 1580.0),
        LeagueConfig("ksa.1", "Arábia Saudita Pro League", 1.48, 1560.0),
        LeagueConfig("conmebol.libertadores", "Copa Libertadores", 1.32, 1630.0),
        LeagueConfig("conmebol.sudamericana", "Copa Sudamericana", 1.26, 1560.0),
        LeagueConfig("usa.1", "MLS", 1.50, 1560.0),
        LeagueConfig("mex.1", "México Liga MX", 1.40, 1570.0)
    )

    private val extendedCatalogBySlug: Map<String, LeagueConfig> = (
        leagueCatalog + listOf(
            // Portugal & Taças
            LeagueConfig("por.2", "Liga Portugal 2", 1.28, 1500.0),
            LeagueConfig("por.taca.portugal", "Taça de Portugal", 1.38, 1580.0),
            // Inglaterra
            LeagueConfig("eng.2", "Championship", 1.36, 1590.0),
            LeagueConfig("eng.3", "League One", 1.36, 1510.0),
            LeagueConfig("eng.4", "League Two", 1.34, 1460.0),
            LeagueConfig("eng.5", "National League", 1.38, 1410.0),
            LeagueConfig("eng.w.1", "Inglaterra WSL F.", 1.52, 1560.0),
            // Espanha
            LeagueConfig("esp.2", "LaLiga 2", 1.24, 1540.0),
            LeagueConfig("esp.w.1", "Espanha Liga F.", 1.50, 1550.0),
            // Alemanha
            LeagueConfig("ger.2", "2. Bundesliga", 1.50, 1560.0),
            LeagueConfig("ger.3", "3. Liga", 1.44, 1480.0),
            LeagueConfig("ger.dfb_pokal", "DFB-Pokal", 1.52, 1640.0),
            // Itália
            LeagueConfig("ita.2", "Serie B", 1.26, 1530.0),
            LeagueConfig("ita.coppa_italia", "Coppa Italia", 1.36, 1650.0),
            // França
            LeagueConfig("fra.2", "Ligue 2", 1.24, 1520.0),
            LeagueConfig("fra.coupe_de_france", "Coupe de France", 1.40, 1600.0),
            // Resto da Europa (Betclic.pt)
            LeagueConfig("ned.2", "Eerste Divisie", 1.56, 1490.0),
            LeagueConfig("bel.1", "Pro League Bélgica", 1.44, 1590.0),
            LeagueConfig("tur.1", "Turquia Süper Lig", 1.44, 1590.0),
            LeagueConfig("sco.1", "Escócia Premiership", 1.40, 1550.0),
            LeagueConfig("sco.2", "Escócia Championship", 1.34, 1460.0),
            LeagueConfig("aut.1", "Áustria Bundesliga", 1.46, 1560.0),
            LeagueConfig("sui.1", "Suíça Super League", 1.46, 1550.0),
            LeagueConfig("gre.1", "Grécia Super League", 1.32, 1540.0),
            LeagueConfig("den.1", "Dinamarca Superliga", 1.44, 1550.0),
            LeagueConfig("nor.1", "Noruega Eliteserien", 1.48, 1530.0),
            LeagueConfig("swe.1", "Suécia Allsvenskan", 1.42, 1520.0),
            LeagueConfig("pol.1", "Polónia Ekstraklasa", 1.34, 1510.0),
            LeagueConfig("cze.1", "Chéquia First League", 1.38, 1530.0),
            LeagueConfig("rou.1", "Roménia Liga I", 1.28, 1490.0),
            LeagueConfig("rus.1", "Rússia Premier League", 1.34, 1550.0),
            LeagueConfig("irl.1", "Irlanda Premier Div.", 1.32, 1450.0),
            // Ásia & Oceânia (J-League, K-League, A-League, Arábia Saudita, etc.)
            LeagueConfig("jpn.1", "Japão J1 League", 1.36, 1560.0),
            LeagueConfig("kor.1", "Coreia K League 1", 1.32, 1540.0),
            LeagueConfig("aus.1", "Austrália A-League", 1.52, 1510.0),
            LeagueConfig("aus.w.1", "Austrália A-League F.", 1.50, 1480.0),
            LeagueConfig("ksa.1", "Arábia Saudita Pro League", 1.48, 1560.0),
            LeagueConfig("chn.1", "China Super League", 1.40, 1490.0),
            LeagueConfig("ind.1", "Índia Super League", 1.42, 1440.0),
            LeagueConfig("tha.1", "Tailândia League 1", 1.40, 1440.0),
            LeagueConfig("afc.champions", "AFC Champions League", 1.40, 1570.0),
            // Américas & Competições Internacionais
            LeagueConfig("bra.1", "Brasileirão Série A", 1.30, 1620.0),
            LeagueConfig("bra.2", "Brasileirão Série B", 1.18, 1510.0),
            LeagueConfig("arg.1", "Argentina Liga Profesional", 1.18, 1580.0),
            LeagueConfig("col.1", "Colômbia Primera A", 1.24, 1530.0),
            LeagueConfig("chi.1", "Chile Primera División", 1.36, 1510.0),
            LeagueConfig("uru.1", "Uruguai Primera División", 1.26, 1500.0),
            LeagueConfig("per.1", "Peru Liga 1", 1.34, 1480.0),
            LeagueConfig("ecu.1", "Equador LigaPro", 1.32, 1510.0),
            LeagueConfig("mex.1", "México Liga MX", 1.40, 1570.0),
            LeagueConfig("mex.2", "México Liga de Expansión", 1.30, 1460.0),
            LeagueConfig("usa.1", "MLS", 1.50, 1560.0),
            LeagueConfig("usa.nwsl", "EUA NWSL F.", 1.38, 1520.0),
            LeagueConfig("uefa.wchampions", "UEFA Champions F.", 1.56, 1620.0),
            LeagueConfig("conmebol.libertadores", "Copa Libertadores", 1.32, 1630.0),
            LeagueConfig("conmebol.sudamericana", "Copa Sudamericana", 1.26, 1560.0),
            LeagueConfig("caf.champions", "CAF Champions League", 1.24, 1510.0),
            LeagueConfig("fifa.friendly", "Amigáveis Internacionais", 1.36, 1620.0),
            LeagueConfig("fifa.friendly.w", "Amigáveis Internacionais F.", 1.52, 1540.0),
            LeagueConfig("fifa.worldq.uefa", "Qualificação Mundial (UEFA)", 1.42, 1650.0),
            LeagueConfig("fifa.worldq.conmebol", "Qualificação Mundial (CONMEBOL)", 1.26, 1660.0),
            LeagueConfig("fifa.worldq.concacaf", "Qualificação Mundial (CONCACAF)", 1.36, 1540.0),
            LeagueConfig("fifa.worldq.afc", "Qualificação Mundial (Ásia)", 1.38, 1540.0),
            LeagueConfig("fifa.worldq.caf", "Qualificação Mundial (África)", 1.22, 1530.0),
            LeagueConfig("uefa.euroq", "Qualificação Euro", 1.40, 1640.0),
            LeagueConfig("uefa.nations.w", "UEFA Nations League F.", 1.48, 1580.0),
            LeagueConfig("afc.asian.cup", "Taça Asiática (AFC)", 1.36, 1550.0),
            LeagueConfig("caf.nations", "CAN (Taça das Nações Africanas)", 1.20, 1560.0),
            LeagueConfig("concacaf.champions", "CONCACAF Champions Cup", 1.44, 1560.0),
            LeagueConfig("concacaf.gold", "CONCACAF Gold Cup", 1.36, 1560.0),
            LeagueConfig("por.taca.liga", "Taça da Liga", 1.38, 1580.0),
            LeagueConfig("eng.w.2", "Inglaterra Championship F.", 1.46, 1470.0),
            LeagueConfig("fra.w.1", "França Première Ligue F.", 1.54, 1560.0),
            LeagueConfig("ger.w.1", "Alemanha Frauen-Bundesliga", 1.56, 1570.0),
            LeagueConfig("ita.w.1", "Itália Serie A F.", 1.50, 1520.0),
            LeagueConfig("bra.copa_do_brasil", "Copa do Brasil", 1.26, 1600.0),
            LeagueConfig("arg.copa_argentina", "Copa Argentina", 1.22, 1540.0),
            LeagueConfig("jpn.2", "Japão J2 League", 1.30, 1470.0),
            LeagueConfig("kor.2", "Coreia K League 2", 1.28, 1460.0),
            LeagueConfig("sco.fa", "Taça da Escócia", 1.44, 1520.0),
            LeagueConfig("bel.2", "Bélgica Challenger Pro", 1.44, 1480.0),
            LeagueConfig("tur.2", "Turquia 1. Lig", 1.36, 1480.0),
            LeagueConfig("sui.2", "Suíça Challenge League", 1.52, 1470.0),
            LeagueConfig("aut.2", "Áustria 2. Liga", 1.48, 1470.0),
            LeagueConfig("gre.2", "Grécia Super League 2", 1.20, 1430.0),
            LeagueConfig("den.2", "Dinamarca 1st Division", 1.44, 1470.0),
            LeagueConfig("nor.2", "Noruega OBOS-ligaen", 1.50, 1460.0),
            LeagueConfig("swe.2", "Suécia Superettan", 1.40, 1460.0)
        )
        ).associateBy { it.slug }

    private val americasLateNightSlugs = setOf(
        "bra.1", "bra.2", "arg.1", "col.1", "chi.1", "uru.1", "per.1", "ecu.1",
        "mex.1", "mex.2", "usa.1", "usa.nwsl", "conmebol.libertadores", "conmebol.sudamericana"
    )

    private val standingsCache = ConcurrentHashMap<String, Map<String, TeamSeasonStats>>()
    private val activeTodayLeagueSlugs = ConcurrentHashMap<String, Set<String>>()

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
            // Expand query days by -1/+1 around selected Lisbon dates so US-Eastern ESPN buckets
            // NEVER miss late-evening European or post-midnight Americas games; strict Europe/Lisbon
            // filtering still guarantees only matches on `allowedDatesWet` are kept.
            val compactDays = expandCompactDaysAround(selectedCycleInfo.exactDatesIso)

            val tier1PrioritySlugs = setOf(
                "por.1", "por.2", "por.taca.portugal", "por.taca.liga",
                "uefa.champions", "uefa.europa", "uefa.europa.conf", "uefa.nations",
                "eng.1", "esp.1", "ita.1", "ger.1", "fra.1", "ned.1", "bel.1", "tur.1"
            )
            val orderedLeagues = if (selectedCycleInfo.cycle == TemporalCycle.CYCLE_A_MIDWEEK) {
                val midweekSlugs = setOf("uefa.champions", "uefa.europa", "uefa.europa.conf", "eng.league_cup", "esp.copa_del_rey", "por.taca.portugal", "por.taca.liga", "uefa.nations")
                leagueCatalog.sortedBy { if (it.slug in midweekSlugs) 0 else if (it.slug in tier1PrioritySlugs) 1 else 2 }
            } else {
                leagueCatalog.sortedBy { if (it.slug in tier1PrioritySlugs) 0 else 1 }
            }

            val successHttp = AtomicInteger(0)
            val failedHttp = AtomicInteger(0)

            val outcomes = withTimeoutOrNull(13_500L) {
                fetchAcrossLeagues(
                    leagues = orderedLeagues,
                    compactDays = compactDays,
                    allowedDatesWet = allowedDatesWet,
                    successHttp = successHttp,
                    failedHttp = failedHttp
                )
            } ?: emptyList()

            val allDatedMatches = outcomes.flatMap { it.matches }
            val allSources = outcomes.mapNotNull { it.source }.distinctBy { it.uri }
            val observedNearbyDates = outcomes
                .flatMap { it.observedUpcomingDatesWet }
                .distinct()
                .sorted()

            // Prioritize upcoming PRE-MATCH fixtures first (kickoff > now + 5 min) so already-started
            // live matches with goals scored never crowd out clean pre-match tickets, while keeping
            // up to 10 confirmed live matches for live Matrix/Radar and quiet-day live-value fallback.
            val nowFetchMs = System.currentTimeMillis()
            val dedupedAll = allDatedMatches
                .sortedWith(
                    compareByDescending<DatedMatch> {
                        com.example.quant.BetclicMatchFinderHelper.betclicPopularityBonus(
                            com.example.quant.SportMode.FOOTBALL,
                            it.match.competicao
                        )
                    }.thenBy { it.kickoffMillis }
                )
                .distinctBy { "${it.match.equipaCasa.lowercase(Locale.ROOT)}_${it.match.equipaFora.lowercase(Locale.ROOT)}" }

            val upcomingPreMatch = dedupedAll
                .filter { !it.isLive && !it.match.isKickoffElapsedNoFeed && (it.kickoffMillis == 0L || it.kickoffMillis > nowFetchMs + 5L * 60_000L) }
                .take(30)
            val confirmedLive = dedupedAll
                .filter { it.isLive && !it.match.isKickoffElapsedNoFeed }
                .take(10)
            val sortedMatches = (upcomingPreMatch + confirmedLive)
                .map { it.match }
                .take(38)

            val diag = when {
                sortedMatches.size >= 2 -> null
                successHttp.get() == 0 && failedHttp.get() > 0 -> {
                    "Falha de ligação à rede ao consultar os servidores oficiais. Verifica a ligação à internet e tenta novamente."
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
     * Complete global "Todos os Jogos Hoje (Pré & Live)" fetch:
     * Queries BOTH ESPN's `soccer/all/scoreboard` AND all 68+ global Betclic-matching leagues
     * (Portugal 1/2/Taça, Europe 1st/2nd/3rd tiers, Japão J1, Coreia K1, Austrália A-League,
     * Arábia Saudita, América do Sul, Feminino & Taças) concurrently with high parallelism.
     *
     * Records which leagues have games today in `activeTodayLeagueSlugs` so subsequent 15–20s
     * `fastLivePulse = true` ticks only refresh active leagues + `soccer/all` (~1s total, zero lag).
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
            val todayWetIso = formatDateToPortugalIso(Date())
            val includesToday = todayWetIso in allowedDatesWet
            val globalQueryDays = expandCompactDaysAround(todayCycleInfo.exactDatesIso)
            val lisbonCal = Calendar.getInstance(TimeZone.getTimeZone("Europe/Lisbon"))
            val yesterdayCompact = run {
                val prev = (lisbonCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) }
                SimpleDateFormat("yyyyMMdd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("Europe/Lisbon")
                }.format(prev.time)
            }
            val cacheBuster = System.currentTimeMillis() / 5_000L

            val successHttp = AtomicInteger(0)
            val failedHttp = AtomicInteger(0)

            val explicitEventsBySlug = ConcurrentHashMap<String, MutableMap<String, JSONObject>>()
            val seenExplicitEventIds = ConcurrentHashMap.newKeySet<String>()
            val globalEventsById = LinkedHashMap<String, JSONObject>()
            val observedDates = LinkedHashSet<String>()
            val leagueNamesBySlug = ConcurrentHashMap<String, String>()

            val cachedActiveSlugs = activeTodayLeagueSlugs[todayWetIso]
            val useFullCatalogSweep = !fastLivePulse || cachedActiveSlugs.isNullOrEmpty()
            val targetSlugs: List<String> = if (useFullCatalogSweep) {
                extendedCatalogBySlug.keys.toList()
            } else {
                cachedActiveSlugs!!.toList()
            }

            val httpTimeout = if (fastLivePulse) 3_800 else 4_800
            val sweepCeilingMs = if (useFullCatalogSweep) 13_500L else 7_500L

            // 1. Run global LIVE `soccer/all/scoreboard` (no `dates=` for freshest live state!),
            //    date-specific `soccer/all/scoreboard?dates=...`, AND parallel multi-league sweep concurrently!
            withTimeoutOrNull(sweepCeilingMs) {
                coroutineScope {
                    val globalLiveJob = async {
                        if (includesToday) {
                            val liveAllUrl = "https://site.api.espn.com/apis/site/v2/sports/soccer/all/scoreboard?limit=500&_t=$cacheBuster"
                            val body = httpGet(liveAllUrl, successHttp, failedHttp, timeoutMs = httpTimeout + 1_200)
                            if (body != null) {
                                synchronized(globalEventsById) {
                                    collectGlobalSoccerEvents(body, globalEventsById, observedDates, leagueNamesBySlug)
                                }
                            }
                        }
                    }

                    val globalDatedJob = async {
                        for (dayCompact in globalQueryDays) {
                            val allUrl = "https://site.api.espn.com/apis/site/v2/sports/soccer/all/scoreboard?dates=$dayCompact&limit=500&_t=$cacheBuster"
                            val body = httpGet(allUrl, successHttp, failedHttp, timeoutMs = httpTimeout + 1_200)
                            if (body != null) {
                                synchronized(globalEventsById) {
                                    collectGlobalSoccerEvents(body, globalEventsById, observedDates, leagueNamesBySlug)
                                }
                            }
                        }
                    }

                    val semaphore = Semaphore(18)
                    val leagueJobs = targetSlugs.map { slug ->
                        async {
                            runCatching {
                                val leagueDays = buildList {
                                    addAll(compactDays)
                                    if (yesterdayCompact != null && slug in americasLateNightSlugs && yesterdayCompact !in this) {
                                        add(yesterdayCompact)
                                    }
                                }
                                val bucket = LinkedHashMap<String, JSONObject>()
                                if (fastLivePulse && includesToday) {
                                    val liveSlugUrl = "https://site.api.espn.com/apis/site/v2/sports/soccer/$slug/scoreboard?limit=100&_t=$cacheBuster"
                                    val liveBody = semaphore.withPermit {
                                        httpGet(liveSlugUrl, successHttp, failedHttp, timeoutMs = httpTimeout)
                                    }
                                    if (liveBody != null) {
                                        collectScoreboardEvents(liveBody, bucket, HashSet())
                                    }
                                }
                                for (dayCompact in leagueDays) {
                                    val url = "https://site.api.espn.com/apis/site/v2/sports/soccer/$slug/scoreboard?dates=$dayCompact&limit=100&_t=$cacheBuster"
                                    val body = semaphore.withPermit {
                                        httpGet(url, successHttp, failedHttp, timeoutMs = httpTimeout)
                                    } ?: continue
                                    val localDates = HashSet<String>()
                                    collectScoreboardEvents(body, bucket, localDates)
                                }
                                if (bucket.isNotEmpty()) {
                                    explicitEventsBySlug[slug] = bucket
                                    seenExplicitEventIds.addAll(bucket.keys)
                                }
                            }
                        }
                    }

                    globalLiveJob.await()
                    globalDatedJob.await()
                    leagueJobs.awaitAll()
                }
            }

            // 2. Merge explicit per-league events + `soccer/all` with LIVE-STATE PRIORITY
            //    so a live ("in") or higher-clock payload ALWAYS overrides a stale ("pre") payload!
            fun isMatchingTodayEvent(ev: JSONObject): Boolean {
                val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return false
                val status = resolveEventStatus(ev, comp)
                if (status.isPost) return false
                if (includesToday && status.isLive) return true
                val utcStr = comp.optString("date", ev.optString("date", ""))
                val wetIso = extractPortugalIsoDate(utcStr)
                return wetIso != null && wetIso in allowedDatesWet
            }

            val mergedEventById = LinkedHashMap<String, Pair<String, JSONObject>>()
            val discoveredActiveSlugs = HashSet<String>()

            // Explicit catalog leagues first (preserves exact Betclic/PT league slugs)
            for ((slug, evMap) in explicitEventsBySlug) {
                for ((eventId, ev) in evMap) {
                    val existing = mergedEventById[eventId]
                    if (existing == null || shouldReplaceEvent(existing.second, ev)) {
                        mergedEventById[eventId] = slug to ev
                    }
                }
            }

            // Merge global `soccer/all` events — upgrade existing event if global has fresher LIVE/POST state!
            for ((eventId, ev) in globalEventsById) {
                val existing = mergedEventById[eventId]
                if (existing == null) {
                    val slug = resolveEventLeagueSlug(ev)
                    mergedEventById[eventId] = slug to ev
                } else if (shouldReplaceEvent(existing.second, ev)) {
                    // Keep the clean catalog slug while upgrading the JSON event to the fresher live payload!
                    mergedEventById[eventId] = existing.first to ev
                }
            }

            val groupedBySlug = LinkedHashMap<String, MutableList<JSONObject>>()
            for ((_, pair) in mergedEventById) {
                val (slug, ev) = pair
                if (!isMatchingTodayEvent(ev)) continue
                groupedBySlug.getOrPut(slug) { mutableListOf() }.add(ev)
                if (slug in extendedCatalogBySlug || isQueryableEspnSlug(slug)) {
                    discoveredActiveSlugs.add(slug)
                }
            }

            // 2b. Targeted Per-Event Live Summary Probe:
            //     If any match's scheduled kickoff is ALREADY 2..125 min in the past yet the scoreboard
            //     still reports "pre" (common on ESPN international/women's/smaller leagues), probe
            //     ESPN's per-event `/summary?event=...` endpoint concurrently to pull real live score/clock!
            val nowMs = System.currentTimeMillis()
            if (includesToday && groupedBySlug.isNotEmpty()) {
                probeInWindowStalePreEvents(
                    groupedBySlug = groupedBySlug,
                    nowMillis = nowMs,
                    cacheBuster = cacheBuster,
                    successHttp = successHttp,
                    failedHttp = failedHttp
                )
            }

            // Cache ALL active league slugs for today so 12-15s live pulses stay fast AND complete
            if (includesToday && discoveredActiveSlugs.isNotEmpty()) {
                val mergedActive = (activeTodayLeagueSlugs[todayWetIso].orEmpty() + discoveredActiveSlugs)
                activeTodayLeagueSlugs[todayWetIso] = mergedActive
            }

            val allDated = mutableListOf<DatedMatch>()
            val sources = mutableListOf<GroundingSource>()

            if (groupedBySlug.isNotEmpty()) {
                // In fastLivePulse mode, reuse in-memory cached standings (zero extra HTTP latency!)
                val activeKnownSlugs = groupedBySlug.keys.filter { it in extendedCatalogBySlug }.take(18)
                val missingStandingsSlugs = if (fastLivePulse) {
                    emptyList()
                } else {
                    activeKnownSlugs.filter { !standingsCache.containsKey(it) }
                }
                if (missingStandingsSlugs.isNotEmpty()) {
                    withTimeoutOrNull(4_000L) {
                        coroutineScope {
                            val sem = Semaphore(10)
                            missingStandingsSlugs.map { slug ->
                                async {
                                    val st = sem.withPermit { fetchLeagueStandings(slug, timeoutMs = 3_500) }
                                    if (st.isNotEmpty()) standingsCache[slug] = st
                                }
                            }.awaitAll()
                        }
                    }
                }

                for ((slug, eventsInLeague) in groupedBySlug) {
                    val rawFallbackName = leagueNamesBySlug[slug]
                        ?: resolveEventLeagueName(eventsInLeague.firstOrNull())
                        ?: slug
                    val config = extendedCatalogBySlug[slug] ?: LeagueConfig(
                        slug = slug,
                        displayName = prettifyLeagueDisplayName(rawFallbackName, slug),
                        defaultAvgGoalsPerTeam = 1.35,
                        baseElo = 1560.0
                    )
                    // Skip obscure college/youth/reserve leagues pulled from soccer/all that don't exist on Betclic/Betano PT
                    if (slug !in extendedCatalogBySlug &&
                        com.example.quant.BetclicMatchFinderHelper.isObscureNonBookieLeague(config.displayName)
                    ) {
                        continue
                    }
                    val standings = standingsCache[slug].orEmpty()
                    allDated.addAll(
                        parseScoreboardEvents(
                            events = eventsInLeague,
                            league = config,
                            standings = standings,
                            allowedDatesWet = allowedDatesWet,
                            includesToday = includesToday,
                            nowMillis = nowMs
                        )
                    )
                }

                sources.add(
                    GroundingSource(
                        title = "ESPN Global • ${groupedBySlug.size} Ligas de Futebol Hoje",
                        uri = "https://www.espn.com/soccer/scoreboard"
                    )
                )
            }

            val sortedMatches = allDated
                .sortedWith(compareByDescending<DatedMatch> { it.isLive }.thenBy { it.kickoffMillis })
                .map { it.match }
                .distinctBy { "${it.equipaCasa.lowercase(Locale.ROOT)}_${it.equipaFora.lowercase(Locale.ROOT)}" }
                .take(350)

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
        val semaphore = Semaphore(16)

        val jobs = leagues.map { league ->
            async {
                runCatching {
                    val uniqueEventsById = LinkedHashMap<String, JSONObject>()
                    val observedDates = LinkedHashSet<String>()

                    // 1. Query day-by-day using single-date `?dates=YYYYMMDD` (avoids ESPN HTTP 400 on hyphenated ranges)
                    for (dayCompact in compactDays) {
                        val url = "https://site.api.espn.com/apis/site/v2/sports/soccer/${league.slug}/scoreboard?dates=$dayCompact"
                        val body = semaphore.withPermit { httpGet(url, successHttp, failedHttp, timeoutMs = 4_800) } ?: continue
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

    private data class ResolvedEventStatus(
        val stateRank: Int, // 3 = post, 2 = in/live, 1 = pre
        val isLive: Boolean,
        val isPost: Boolean,
        val clockLabel: String,
        val clockSeconds: Double
    )

    internal fun shouldReplaceEvent(existing: JSONObject, candidate: JSONObject): Boolean {
        val compOld = existing.optJSONArray("competitions")?.optJSONObject(0)
        val compNew = candidate.optJSONArray("competitions")?.optJSONObject(0)
        val stOld = resolveEventStatus(existing, compOld)
        val stNew = resolveEventStatus(candidate, compNew)
        if (stNew.stateRank != stOld.stateRank) return stNew.stateRank > stOld.stateRank
        if (stNew.isLive) {
            if (stNew.clockSeconds > stOld.clockSeconds) return true
            val scoreOld = extractTotalGoals(compOld)
            val scoreNew = extractTotalGoals(compNew)
            if (scoreNew > scoreOld) return true
            if (stNew.clockLabel.isNotBlank() && stOld.clockLabel.isBlank()) return true
        }
        return false
    }

    private fun extractTotalGoals(comp: JSONObject?): Int {
        val arr = comp?.optJSONArray("competitors") ?: return 0
        var total = 0
        for (i in 0 until arr.length()) {
            total += arr.optJSONObject(i)?.optString("score", "0")?.toIntOrNull() ?: 0
        }
        return total
    }

    private fun resolveEventStatus(event: JSONObject, comp: JSONObject?): ResolvedEventStatus {
        val statusObj = comp?.optJSONObject("status") ?: event.optJSONObject("status")
        val typeObj = statusObj?.optJSONObject("type")
        val rawState = typeObj?.optString("state", "").orEmpty().lowercase(Locale.ROOT)
        val typeName = typeObj?.optString("name", "").orEmpty().uppercase(Locale.ROOT)
        val completed = typeObj?.optBoolean("completed", false) == true
        val clockSec = statusObj?.optDouble("clock", 0.0)?.takeIf { !it.isNaN() } ?: 0.0
        val displayClock = statusObj?.optString("displayClock", "").orEmpty().trim()
        val shortDetail = typeObj?.optString("shortDetail", "").orEmpty().trim()

        val isPost = rawState == "post" || completed ||
            typeName.contains("FULL_TIME") || typeName.contains("FINAL") ||
            typeName.contains("POSTPONED") || typeName.contains("CANCELED") || typeName.contains("CANCELLED")

        val isExplicitlyPre = rawState == "pre" ||
            typeName.contains("SCHEDULED") ||
            typeName.contains("PRE_MATCH") ||
            typeName == "STATUS_PRE"

        val period = statusObj?.optInt("period", 0) ?: 0
        val liveByName = !isExplicitlyPre && (
            typeName.contains("IN_PROGRESS") || typeName.contains("FIRST_HALF") ||
                typeName.contains("SECOND_HALF") || typeName.contains("HALFTIME") ||
                typeName.contains("EXTRA_TIME") || typeName.contains("PENALT") ||
                typeName.contains("OVERTIME") || typeName.contains("LIVE")
            )

        fun isActiveLiveClock(text: String): Boolean {
            if (text.isBlank()) return false
            if (text.equals("HT", ignoreCase = true) || text.equals("Half", ignoreCase = true)) return true
            if (!text.contains("'")) return false
            val minute = Regex("(\\d+)").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            return minute > 0
        }

        val hasActiveShortDetail = isActiveLiveClock(shortDetail)
        val hasActiveDisplayClock = isActiveLiveClock(displayClock)

        val isLive = !isPost && !isExplicitlyPre && (
            rawState == "in" ||
                liveByName ||
                clockSec > 0.0 ||
                period > 0 ||
                hasActiveShortDetail ||
                hasActiveDisplayClock
            )

        val liveClockText = if (isLive) {
            when {
                hasActiveShortDetail -> shortDetail
                hasActiveDisplayClock -> displayClock
                clockSec > 0.0 -> "${(clockSec / 60.0).toInt().coerceAtLeast(1)}'"
                period > 0 -> "${period}P"
                else -> ""
            }
        } else {
            ""
        }

        val rank = when {
            isPost -> 3
            isLive -> 2
            else -> 1
        }
        return ResolvedEventStatus(
            stateRank = rank,
            isLive = isLive,
            isPost = isPost,
            clockLabel = liveClockText,
            clockSeconds = clockSec
        )
    }

    private fun isQueryableEspnSlug(slug: String): Boolean {
        return slug.contains(".") && !slug.startsWith("espn_") && slug != "soccer.world" && slug.length in 4..32
    }

    internal fun prettifyLeagueDisplayName(rawName: String, slug: String): String {
        val lower = "${rawName.lowercase(Locale.ROOT)} ${slug.lowercase(Locale.ROOT)}"
        return when {
            lower.contains("womens-international-friendly") || slug == "fifa.friendly.w" ->
                "Amigáveis Internacionais F."
            lower.contains("international-friendly") || slug == "fifa.friendly" ->
                "Amigáveis Internacionais"
            lower.contains("womens") && lower.contains("friendly") ->
                "Amigável Feminino"
            rawName.contains("-") && rawName.none { it == ' ' } -> {
                rawName
                    .replace(Regex("^20\\d{2}-"), "")
                    .split("-", "_")
                    .filter { it.isNotBlank() }
                    .joinToString(" ") { part ->
                        part.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
                    }
                    .ifBlank { rawName }
            }
            else -> rawName
        }
    }

    internal fun estimateElapsedFootballMinuteLabel(elapsedMins: Long): String {
        return when {
            elapsedMins <= 45L -> "${elapsedMins.coerceAtLeast(1L)}'"
            elapsedMins in 46L..60L -> "HT"
            else -> "${(elapsedMins - 15L).coerceIn(46L, 90L)}'"
        }
    }

    /**
     * Probes ESPN's per-event `/summary?event={id}` endpoint for up to 10 in-window matches
     * whose kickoff has already passed (2..125 min ago) yet scoreboard still reports "pre".
     * Upgrades the event's competition JSON in place whenever ESPN's match center has live/post state.
     */
    private suspend fun probeInWindowStalePreEvents(
        groupedBySlug: MutableMap<String, MutableList<JSONObject>>,
        nowMillis: Long,
        cacheBuster: Long,
        successHttp: AtomicInteger,
        failedHttp: AtomicInteger
    ) {
        data class ProbeTarget(val slug: String, val index: Int, val eventId: String, val event: JSONObject)
        val targets = mutableListOf<ProbeTarget>()
        for ((slug, list) in groupedBySlug) {
            list.forEachIndexed { idx, ev ->
                val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return@forEachIndexed
                val st = resolveEventStatus(ev, comp)
                if (st.isLive || st.isPost) return@forEachIndexed
                val utcStr = comp.optString("date", ev.optString("date", ""))
                val kickoffMs = parseUtcDate(utcStr)?.time ?: return@forEachIndexed
                val elapsedMin = (nowMillis - kickoffMs) / 60_000L
                val eventId = ev.optString("id", "").trim()
                if (elapsedMin in 2L..125L && eventId.isNotBlank() && eventId.all { it.isDigit() }) {
                    targets.add(ProbeTarget(slug, idx, eventId, ev))
                }
            }
        }
        if (targets.isEmpty()) return

        val capped = targets.take(16)
        val summaryUpdates = ConcurrentHashMap<String, JSONObject>()
        withTimeoutOrNull(4_000L) {
            coroutineScope {
                val sem = Semaphore(8)
                capped.map { t ->
                    async {
                        runCatching {
                            val probeSlug = if (isQueryableEspnSlug(t.slug)) t.slug else "all"
                            val url = "https://site.api.espn.com/apis/site/v2/sports/soccer/$probeSlug/summary?event=${t.eventId}&_t=$cacheBuster"
                            val body = sem.withPermit {
                                httpGet(url, successHttp, failedHttp, timeoutMs = 2_400)
                            } ?: return@runCatching
                            val root = JSONObject(body)
                            val headerComp = root.optJSONObject("header")
                                ?.optJSONArray("competitions")
                                ?.optJSONObject(0) ?: return@runCatching
                            summaryUpdates[t.eventId] = headerComp
                        }
                    }
                }.awaitAll()
            }
        }

        if (summaryUpdates.isEmpty()) return
        for (t in capped) {
            val headerComp = summaryUpdates[t.eventId] ?: continue
            val comp = t.event.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val headerStatus = headerComp.optJSONObject("status")
            if (headerStatus != null) {
                comp.put("status", headerStatus)
                t.event.put("status", headerStatus)
            }
            val headerCompetitors = headerComp.optJSONArray("competitors")
            val compCompetitors = comp.optJSONArray("competitors")
            if (headerCompetitors != null && compCompetitors != null) {
                val scoreBySide = HashMap<String, String>()
                for (i in 0 until headerCompetitors.length()) {
                    val hc = headerCompetitors.optJSONObject(i) ?: continue
                    val side = hc.optString("homeAway", "").lowercase(Locale.ROOT)
                    val sc = hc.optString("score", "").trim()
                    if (side.isNotBlank() && sc.isNotBlank()) scoreBySide[side] = sc
                }
                for (i in 0 until compCompetitors.length()) {
                    val cc = compCompetitors.optJSONObject(i) ?: continue
                    val side = cc.optString("homeAway", "").lowercase(Locale.ROOT)
                    scoreBySide[side]?.let { cc.put("score", it) }
                }
            }
        }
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
            val existing = targetById[id]
            if (existing == null || shouldReplaceEvent(existing, ev)) {
                targetById[id] = ev
            }

            val comp = ev.optJSONArray("competitions")?.optJSONObject(0)
            val status = resolveEventStatus(ev, comp)
            if (!status.isPost) {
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

    internal fun parseScoreboardJsonForTest(
        body: String,
        slug: String,
        displayName: String,
        allowedDatesWet: Set<String>,
        includesToday: Boolean,
        nowMillis: Long
    ): List<RawMatchData> {
        val bucket = LinkedHashMap<String, JSONObject>()
        collectScoreboardEvents(body, bucket, HashSet())
        val cfg = extendedCatalogBySlug[slug] ?: LeagueConfig(
            slug = slug,
            displayName = prettifyLeagueDisplayName(displayName, slug),
            defaultAvgGoalsPerTeam = 1.35,
            baseElo = 1560.0
        )
        return parseScoreboardEvents(
            events = bucket.values.toList(),
            league = cfg,
            standings = emptyMap(),
            allowedDatesWet = allowedDatesWet,
            includesToday = includesToday,
            nowMillis = nowMillis
        ).map { it.match }
    }

    private fun parseScoreboardEvents(
        events: List<JSONObject>,
        league: LeagueConfig,
        standings: Map<String, TeamSeasonStats>,
        allowedDatesWet: Set<String>,
        includesToday: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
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

            val status = resolveEventStatus(event, comp)
            // Skip already finished games; keep upcoming ("pre") and live ("in") fixtures
            if (status.isPost) return@forEachIndexed

            val utcStr = comp.optString("date", event.optString("date", ""))
            val parsedDate = parseUtcDate(utcStr) ?: return@forEachIndexed
            val wetIsoDate = formatDateToPortugalIso(parsedDate)
            // Keep any currently live game when viewing Today (handles post-midnight Americas kickoffs),
            // otherwise strictly keep fixtures matching the selected Portugal WET/WEST dates.
            if (!(includesToday && status.isLive) && wetIsoDate !in allowedDatesWet) return@forEachIndexed

            // Clock-aware protection:
            // - Never mark a match live if kickoff is still >10 min in the future with 0-0 & 0' clock.
            // - If > 125 min past kickoff and still "pre" with no live feed, drop zombie finished game.
            // - If 5..115 min past kickoff and still "pre", mark as in-progress without score feed.
            val msUntilKickoff = parsedDate.time - nowMillis
            val elapsedMinutes = (nowMillis - parsedDate.time) / 60_000L
            if (!status.isLive && includesToday && elapsedMinutes > 125L) {
                return@forEachIndexed
            }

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
            val hScoreStr = homeObj.optString("score", "0").ifBlank { "0" }
            val aScoreStr = awayObj.optString("score", "0").ifBlank { "0" }
            val hScoreInt = hScoreStr.toIntOrNull() ?: 0
            val aScoreInt = aScoreStr.toIntOrNull() ?: 0
            // Guard against upstream feeds falsely marking a future pre-match as "in" before kickoff
            val prematureFakeLive = msUntilKickoff > 10L * 60_000L &&
                hScoreInt == 0 && aScoreInt == 0 &&
                status.clockSeconds <= 0.0 && status.clockLabel.isBlank()
            val confirmedLive = status.isLive && !prematureFakeLive
            val isElapsedNoFeed = !confirmedLive && includesToday && elapsedMinutes in 5L..115L
            val isLiveMatch = confirmedLive || isElapsedNoFeed
            val liveScoreText = when {
                confirmedLive -> {
                    val clock = status.clockLabel
                    if (clock.isNotBlank()) "$hScoreStr-$aScoreStr ($clock)" else "$hScoreStr-$aScoreStr (Ao Vivo)"
                }
                isElapsedNoFeed -> {
                    val est = estimateElapsedFootballMinuteLabel(elapsedMinutes)
                    "EM CURSO (~$est • a atualizar)"
                }
                else -> ""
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
                            "Feed Oficial (${league.displayName})",
                            extractedOdds.fromProviderName?.let { "Odds Oficiais" }
                        ),
                        kickoffMillis = parsedDate.time,
                        isLive = isLiveMatch,
                        liveScoreText = liveScoreText,
                        isKickoffElapsedNoFeed = isElapsedNoFeed,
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
            fromProviderName = if (realOdd1 != null && realOdd2 != null) "Odds Oficiais" else null,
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

    /**
     * Expands selected Portugal WET/WEST ISO dates to include (D-1, D, D+1) compact query buckets
     * so ESPN's US-Eastern day partitioning never omits post-midnight or early-morning Betclic/Betano games.
     */
    internal fun expandCompactDaysAround(isoDates: List<String>): List<String> {
        val tz = TimeZone.getTimeZone("Europe/Lisbon")
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val compactFmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = tz }
        val set = LinkedHashSet<String>()
        for (iso in isoDates) {
            val d = runCatching { isoFmt.parse(iso) }.getOrNull() ?: continue
            for (delta in listOf(-1, 0, 1)) {
                val cal = Calendar.getInstance(tz).apply {
                    time = d
                    add(Calendar.DAY_OF_MONTH, delta)
                }
                set.add(compactFmt.format(cal.time))
            }
        }
        return set.toList()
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
