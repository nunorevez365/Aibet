package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.example.quant.BasketballMarketType
import com.example.quant.BasketballMatchAnalysis
import com.example.quant.MarketSentimentInfo
import com.example.quant.MarketType
import com.example.quant.MatchQuantAnalysis
import com.example.quant.ProSportMarketType
import com.example.quant.ProSportMatchAnalysis
import com.example.quant.ProSportQuantEngine
import com.example.quant.ProTipsterEngine
import com.example.quant.SentimentLevel
import com.example.quant.SportMode
import com.example.quant.TennisMarketType
import com.example.quant.TennisMatchAnalysis
import com.example.quant.TennisQuantEngine
import com.example.ui.AllTodaySlateState
import com.example.ui.AnalysisUiState
import com.example.ui.BasketballUiState
import com.example.ui.BetUiState
import com.example.ui.ProSportUiState
import com.example.ui.QuantFormatters
import com.example.ui.TennisUiState
import com.example.ui.theme.MonoFontFamily
import com.example.ui.LocalAppStrings
import com.example.ui.loc
import com.example.ui.tr
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private enum class HourlySportFilter(val labelPt: String, val labelEn: String, val tag: String) {
    ALL("Todos", "All", "hourly_filter_all"),
    FOOTBALL("Futebol", "Football", "hourly_filter_football"),
    BASKETBALL("Basquet", "Basket", "hourly_filter_basketball"),
    TENNIS("Ténis", "Tennis", "hourly_filter_tennis"),
    HOCKEY("Hóquei", "Hockey", "hourly_filter_hockey"),
    AMERICAN_FOOTBALL("NFL", "NFL", "hourly_filter_nfl"),
    BASEBALL("Basebol", "Baseball", "hourly_filter_baseball"),
    MMA("UFC", "UFC", "hourly_filter_mma")
}

private enum class HourlyStatusFilter(val labelPt: String, val labelEn: String, val tag: String) {
    ALL("Todos", "All", "hourly_status_all"),
    BOOKIE_PT("Betclic/Betano PT", "Betclic/Betano PT", "hourly_status_bookie_pt"),
    LIVE("Ao Vivo", "Live", "hourly_status_live"),
    WATCHED("Marcados", "Watched", "hourly_status_watched"),
    PRE("Pré-Jogo", "Pre-Match", "hourly_status_pre"),
    HIGH_PROB("Alta Prob. ≥70%", "High Prob. ≥70%", "hourly_status_high_prob")
}

private data class BestSafePick(
    val label: String,
    val probability: Double,
    val odd: Double
)

private data class HourBucketGroup(
    val bucketKey: String,
    val shortChipLabel: String,
    val headerTitle: String,
    val hourBadge: String,
    val isToday: Boolean,
    val sortMillis: Long,
    val entries: List<HourlyMatchEntry>
)

private sealed interface HourlyMatchEntry {
    val uniqueKey: String
    val rawId: String
    val sport: SportMode
    val kickoffMillis: Long
    val kickoffLabel: String
    val isLive: Boolean
    val liveScoreText: String
    val searchText: String
    val isBookiePtVerified: Boolean
    val bestPick: BestSafePick?

    data class Football(
        val analysis: MatchQuantAnalysis,
        override val kickoffMillis: Long
    ) : HourlyMatchEntry {
        override val uniqueKey: String = "f_${analysis.rawMatch.id}"
        override val rawId: String = analysis.rawMatch.id
        override val sport: SportMode = SportMode.FOOTBALL
        override val kickoffLabel: String = analysis.rawMatch.dataHoraWet
        override val isLive: Boolean = analysis.rawMatch.isLive
        override val liveScoreText: String = analysis.rawMatch.liveScoreText
        override val searchText: String = com.example.quant.BetclicMatchFinderHelper.normalizeSearchText(
            "${analysis.rawMatch.equipaCasa} ${analysis.rawMatch.equipaFora} ${analysis.rawMatch.competicao}"
        )
        override val isBookiePtVerified: Boolean = com.example.quant.BetclicMatchFinderHelper.isBetclicBetanoPtVerified(
            SportMode.FOOTBALL,
            analysis.rawMatch.competicao
        )
        override val bestPick: BestSafePick? = (
            analysis.markets
                .filter { it.market != MarketType.DRAW && (!isLive || it.odd >= 1.10) }
                .ifEmpty { analysis.markets.filter { it.market != MarketType.DRAW } }
            )
            .maxByOrNull { it.trueProbability }
            ?.let { BestSafePick(it.effectiveDisplayName, it.trueProbability, it.odd) }
    }

    data class Basketball(
        val analysis: BasketballMatchAnalysis,
        override val kickoffMillis: Long
    ) : HourlyMatchEntry {
        override val uniqueKey: String = "b_${analysis.rawMatch.id}"
        override val rawId: String = analysis.rawMatch.id
        override val sport: SportMode = SportMode.BASKETBALL
        override val kickoffLabel: String = analysis.rawMatch.dataHoraWet
        override val isLive: Boolean = analysis.rawMatch.isLive
        override val liveScoreText: String = analysis.rawMatch.liveScoreText
        override val searchText: String = com.example.quant.BetclicMatchFinderHelper.normalizeSearchText(
            "${analysis.rawMatch.equipaCasa} ${analysis.rawMatch.equipaFora} ${analysis.rawMatch.competicao}"
        )
        override val isBookiePtVerified: Boolean = com.example.quant.BetclicMatchFinderHelper.isBetclicBetanoPtVerified(
            SportMode.BASKETBALL,
            analysis.rawMatch.competicao
        )
        override val bestPick: BestSafePick? = (
            analysis.markets.firstOrNull { it.market == BasketballMarketType.OVER_SAFE_1SD }
                ?: analysis.markets.firstOrNull { it.market == BasketballMarketType.OVER_ULTRA_SAFE_SD }
            )?.let {
                BestSafePick(
                    label = "Mais ${String.format(Locale.US, "%.1f", it.numericLine)} pts (Seguro)",
                    probability = it.trueProbability,
                    odd = it.odd
                )
            }
    }

    data class Tennis(
        val analysis: TennisMatchAnalysis,
        override val kickoffMillis: Long
    ) : HourlyMatchEntry {
        override val uniqueKey: String = "t_${analysis.rawMatch.id}"
        override val rawId: String = analysis.rawMatch.id
        override val sport: SportMode = SportMode.TENNIS
        override val kickoffLabel: String = analysis.rawMatch.dataHoraWet
        override val isLive: Boolean = analysis.rawMatch.isLive
        override val liveScoreText: String = analysis.rawMatch.liveScoreText
        override val searchText: String = com.example.quant.BetclicMatchFinderHelper.normalizeSearchText(
            "${analysis.rawMatch.jogador1} ${analysis.rawMatch.jogador2} ${analysis.rawMatch.torneio} ${analysis.rawMatch.circuito}"
        )
        override val isBookiePtVerified: Boolean = com.example.quant.BetclicMatchFinderHelper.isBetclicBetanoPtVerified(
            SportMode.TENNIS,
            "${analysis.rawMatch.circuito} ${analysis.rawMatch.torneio}"
        )
        override val bestPick: BestSafePick? = run {
            val winSet = if (analysis.probP1Win >= 0.5) {
                analysis.markets.firstOrNull { it.market == TennisMarketType.P1_WIN_A_SET }
            } else {
                analysis.markets.firstOrNull { it.market == TennisMarketType.P2_WIN_A_SET }
            }
            val ml = if (analysis.probP1Win >= 0.5) {
                analysis.markets.firstOrNull { it.market == TennisMarketType.P1_ML }
            } else {
                analysis.markets.firstOrNull { it.market == TennisMarketType.P2_ML }
            }
            val chosen = if (ml != null && ml.trueProbability >= 0.68) ml else (winSet ?: ml)
            chosen?.let { BestSafePick(it.lineLabel, it.trueProbability, it.odd) }
        }
    }

    data class ProSport(
        val analysis: ProSportMatchAnalysis,
        override val kickoffMillis: Long
    ) : HourlyMatchEntry {
        override val uniqueKey: String = "p_${analysis.rawMatch.sport.name}_${analysis.rawMatch.id}"
        override val rawId: String = analysis.rawMatch.id
        override val sport: SportMode = analysis.rawMatch.sport
        override val kickoffLabel: String = analysis.rawMatch.dataHoraWet
        override val isLive: Boolean = analysis.rawMatch.isLive
        override val liveScoreText: String = analysis.rawMatch.liveScoreText
        override val searchText: String = com.example.quant.BetclicMatchFinderHelper.normalizeSearchText(
            "${analysis.rawMatch.equipaCasa} ${analysis.rawMatch.equipaFora} ${analysis.rawMatch.competicao} ${analysis.rawMatch.sport.label}"
        )
        override val isBookiePtVerified: Boolean = com.example.quant.BetclicMatchFinderHelper.isBetclicBetanoPtVerified(
            analysis.rawMatch.sport,
            analysis.rawMatch.competicao
        )
        override val bestPick: BestSafePick? = (
            analysis.bestSafeMarket
                ?: analysis.bestValueMarket
                ?: analysis.markets.maxByOrNull { it.trueProbability }
            )?.let { BestSafePick(it.lineLabel, it.trueProbability, it.odd) }
    }
}

@Composable
fun MarketSentimentBanner(
    sentiment: MarketSentimentInfo,
    modifier: Modifier = Modifier
) {
    val accentColor = when (sentiment.level) {
        SentimentLevel.STRONG_CONSENSUS -> MaterialTheme.colorScheme.primary
        SentimentLevel.FAVORABLE -> MaterialTheme.colorScheme.secondary
        SentimentLevel.BALANCED -> MaterialTheme.colorScheme.tertiary
        SentimentLevel.CAUTION -> MaterialTheme.colorScheme.error
    }
    val containerColor = when (sentiment.level) {
        SentimentLevel.STRONG_CONSENSUS -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        SentimentLevel.FAVORABLE -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        SentimentLevel.BALANCED -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        SentimentLevel.CAUTION -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Insights,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${tr("Sentimento", "Sentiment")}: ${loc(sentiment.level.label)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${sentiment.score}/100",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((sentiment.score / 100f).coerceIn(0.08f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentColor)
                )
            }

            Text(
                text = loc(sentiment.summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun SingleMatchAiCalibrateButton(
    isCalibrating: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        enabled = !isCalibrating,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("matrix_calibrate_ai_button"),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f))
    ) {
        if (isCalibrating) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = tr("A calibrar Sentimento IA para este jogo…", "Calibrating AI Sentiment for this match…"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = tr("Calibrar Sentimento IA (só este jogo)", "Calibrate AI Sentiment (this match only)"),
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HourlyScheduleTab(
    uiState: BetUiState,
    onLoadAllToday: () -> Unit,
    onAnalyzeSport: (SportMode) -> Unit,
    onOpenMatchById: (SportMode, String) -> Unit,
    onToggleLiveAutoRefresh: () -> Unit = {},
    onPulseLiveNow: () -> Unit = {},
    onToggleWatchMatch: (SportMode, String, String) -> Unit = { _, _, _ -> }
) {
    var selectedSport by rememberSaveable { mutableStateOf(HourlySportFilter.ALL) }
    var selectedStatus by rememberSaveable { mutableStateOf(HourlyStatusFilter.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val slate = uiState.allTodaySlate
    val footballBundle = (uiState.analysisState as? AnalysisUiState.Success)?.bundle
    val basketBundle = (uiState.basketballState as? BasketballUiState.Success)?.bundle
    val tennisBundle = (uiState.tennisState as? TennisUiState.Success)?.bundle

    // Merge uncapped Todos Hoje slate with any active Boletins bundle matches (deduplicated by rawId)
    val mergedFootball = remember(slate.footballMatches, footballBundle) {
        val map = LinkedHashMap<String, MatchQuantAnalysis>()
        slate.footballMatches.forEach { map[it.rawMatch.id] = it }
        footballBundle?.matches?.forEach { map.putIfAbsent(it.rawMatch.id, it) }
        map.values.toList()
    }
    val mergedBasket = remember(slate.basketballMatches, basketBundle) {
        val map = LinkedHashMap<String, BasketballMatchAnalysis>()
        slate.basketballMatches.forEach { map[it.rawMatch.id] = it }
        basketBundle?.matches?.forEach { map.putIfAbsent(it.rawMatch.id, it) }
        map.values.toList()
    }
    val mergedTennis = remember(slate.tennisMatches, tennisBundle) {
        val map = LinkedHashMap<String, TennisMatchAnalysis>()
        slate.tennisMatches.forEach { map[it.rawMatch.id] = it }
        tennisBundle?.matches?.forEach { map.putIfAbsent(it.rawMatch.id, it) }
        map.values.toList()
    }
    val mergedProSports = remember(slate.proSportMatches, uiState.proSportStates) {
        val map = LinkedHashMap<String, ProSportMatchAnalysis>()
        slate.proSportMatches.forEach { m ->
            map["${m.rawMatch.sport.name}:${m.rawMatch.id}"] = m
        }
        uiState.proSportStates.values.forEach { st ->
            (st as? ProSportUiState.Success)?.bundle?.matches?.forEach { m ->
                map.putIfAbsent("${m.rawMatch.sport.name}:${m.rawMatch.id}", m)
            }
        }
        map.values.toList()
    }
    val proSportCounts = remember(mergedProSports) {
        mergedProSports.groupingBy { it.rawMatch.sport }.eachCount()
    }

    val allCombinedEntries = remember(mergedFootball, mergedBasket, mergedTennis, mergedProSports) {
        val list = ArrayList<HourlyMatchEntry>(
            mergedFootball.size + mergedBasket.size + mergedTennis.size + mergedProSports.size
        )
        mergedFootball.forEach { m ->
            list.add(HourlyMatchEntry.Football(m, resolveSortMillis(m.rawMatch.kickoffMillis, m.rawMatch.dataHoraWet)))
        }
        mergedBasket.forEach { m ->
            list.add(HourlyMatchEntry.Basketball(m, resolveSortMillis(m.rawMatch.kickoffMillis, m.rawMatch.dataHoraWet)))
        }
        mergedTennis.forEach { m ->
            list.add(HourlyMatchEntry.Tennis(m, resolveSortMillis(m.rawMatch.kickoffMillis, m.rawMatch.dataHoraWet)))
        }
        mergedProSports.forEach { m ->
            list.add(HourlyMatchEntry.ProSport(m, resolveSortMillis(m.rawMatch.kickoffMillis, m.rawMatch.dataHoraWet)))
        }
        list.sortedWith(compareByDescending<HourlyMatchEntry> { it.isLive }.thenBy { it.kickoffMillis })
    }

    val normalizedQuery = remember(searchQuery) {
        com.example.quant.BetclicMatchFinderHelper.normalizeSearchText(searchQuery)
    }

    val watchedKeys = uiState.watchedMatchKeys
    val totalBookiePtAll = remember(allCombinedEntries) { allCombinedEntries.count { it.isBookiePtVerified } }
    val filteredEntries = remember(allCombinedEntries, selectedSport, selectedStatus, normalizedQuery, watchedKeys) {
        allCombinedEntries.filter { entry ->
            val sportOk = when (selectedSport) {
                HourlySportFilter.ALL -> true
                HourlySportFilter.FOOTBALL -> entry.sport == SportMode.FOOTBALL
                HourlySportFilter.BASKETBALL -> entry.sport == SportMode.BASKETBALL
                HourlySportFilter.TENNIS -> entry.sport == SportMode.TENNIS
                HourlySportFilter.HOCKEY -> entry.sport == SportMode.HOCKEY
                HourlySportFilter.AMERICAN_FOOTBALL -> entry.sport == SportMode.AMERICAN_FOOTBALL
                HourlySportFilter.BASEBALL -> entry.sport == SportMode.BASEBALL
                HourlySportFilter.MMA -> entry.sport == SportMode.MMA
            }
            if (!sportOk) return@filter false

            val statusOk = when (selectedStatus) {
                HourlyStatusFilter.ALL -> true
                HourlyStatusFilter.BOOKIE_PT -> entry.isBookiePtVerified
                HourlyStatusFilter.LIVE -> entry.isLive
                HourlyStatusFilter.WATCHED -> ProTipsterEngine.watchKey(entry.sport, entry.rawId) in watchedKeys
                HourlyStatusFilter.PRE -> !entry.isLive
                HourlyStatusFilter.HIGH_PROB -> (entry.bestPick?.probability ?: 0.0) >= 0.70
            }
            if (!statusOk) return@filter false

            if (normalizedQuery.isNotBlank() && !entry.searchText.contains(normalizedQuery)) {
                return@filter false
            }
            true
        }
    }

    val totalLiveAll = remember(allCombinedEntries) { allCombinedEntries.count { it.isLive } }
    val totalPreAll = allCombinedEntries.size - totalLiveAll
    val liveEntries = remember(filteredEntries) { filteredEntries.filter { it.isLive } }
    val upcomingEntries = remember(filteredEntries) { filteredEntries.filterNot { it.isLive } }

    // Group upcoming matches into chronological Portugal hour slots (e.g. 15:00, 16:00, 20:00)
    val hourGroups = remember(upcomingEntries) {
        buildHourBucketGroups(upcomingEntries)
    }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // Compute exact LazyColumn item indices for 1-tap quick hour jumping
    val headerCountBeforeTimeline = if (filteredEntries.isNotEmpty() && (liveEntries.isNotEmpty() || hourGroups.isNotEmpty())) {
        8 // header + turboLiveBar + multiSportRadar + liveStatusBanner + search + sportFilters + statusFilters + quickHourBar
    } else {
        7 // header + turboLiveBar + multiSportRadar + liveStatusBanner + search + sportFilters + statusFilters
    }

    val liveSectionIndex = headerCountBeforeTimeline
    val hourGroupStartIndices = remember(hourGroups, liveEntries, headerCountBeforeTimeline) {
        val map = HashMap<String, Int>(hourGroups.size)
        var cursor = headerCountBeforeTimeline
        if (liveEntries.isNotEmpty()) {
            cursor += 1 + liveEntries.size
        }
        hourGroups.forEach { group ->
            map[group.bucketKey] = cursor
            cursor += 1 + group.entries.size
        }
        map
    }

    val nextKickoffLabel = remember(upcomingEntries) {
        upcomingEntries.firstOrNull()?.let { extractShortHourLabel(it.kickoffLabel) }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "hourly_header") {
            AllTodayHeaderCard(
                slate = slate,
                totalCount = allCombinedEntries.size,
                liveCount = totalLiveAll,
                preCount = totalPreAll,
                onLoadAllToday = onLoadAllToday
            )
        }

        item(key = "hourly_live_turbo_bar") {
            LiveTurboControlBar(
                isAutoRefreshEnabled = uiState.liveAutoRefreshEnabled,
                isPulsing = uiState.isLivePulsing,
                lastUpdatedLabel = slate.lastUpdatedLabel,
                onToggleAutoRefresh = onToggleLiveAutoRefresh,
                onPulseNow = onPulseLiveNow
            )
        }

        item(key = "hourly_multi_sport_radar") {
            MultiSportRadarStrip(
                signals = uiState.radarSignals,
                watchedCount = watchedKeys.size,
                onOpenSignal = onOpenMatchById,
                onToggleWatch = onToggleWatchMatch
            )
        }

        item(key = "hourly_live_status_strip") {
            LiveStatusQuickStrip(
                liveCount = liveEntries.size,
                nextKickoffLabel = nextKickoffLabel,
                onJumpLive = {
                    if (liveEntries.isNotEmpty()) {
                        coroutineScope.launch { listState.animateScrollToItem(liveSectionIndex) }
                    }
                }
            )
        }

        item(key = "hourly_search") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hourly_search_input"),
                singleLine = true,
                placeholder = {
                    Text(
                        text = tr("Pesquisar equipa, jogador ou liga (Pré & Live)…", "Search team, player or league (Pre & Live)…"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = tr("Pesquisar jogos", "Search matches"),
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = tr("Limpar pesquisa", "Clear search")
                            )
                        }
                    }
                },
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }

        item(key = "hourly_sport_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(HourlySportFilter.entries) { filter ->
                    val count = when (filter) {
                        HourlySportFilter.ALL -> allCombinedEntries.size
                        HourlySportFilter.FOOTBALL -> mergedFootball.size
                        HourlySportFilter.BASKETBALL -> mergedBasket.size
                        HourlySportFilter.TENNIS -> mergedTennis.size
                        HourlySportFilter.HOCKEY -> proSportCounts[SportMode.HOCKEY] ?: 0
                        HourlySportFilter.AMERICAN_FOOTBALL -> proSportCounts[SportMode.AMERICAN_FOOTBALL] ?: 0
                        HourlySportFilter.BASEBALL -> proSportCounts[SportMode.BASEBALL] ?: 0
                        HourlySportFilter.MMA -> proSportCounts[SportMode.MMA] ?: 0
                    }
                    FilterChip(
                        selected = selectedSport == filter,
                        onClick = { selectedSport = filter },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(filter.tag),
                        label = {
                            Text(
                                text = "${tr(filter.labelPt, filter.labelEn)} ($count)",
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        }

        item(key = "hourly_status_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(HourlyStatusFilter.entries) { stFilter ->
                    val chipLabel = when (stFilter) {
                        HourlyStatusFilter.BOOKIE_PT -> tr("Betclic/Betano ($totalBookiePtAll)", "Betclic/Betano ($totalBookiePtAll)")
                        HourlyStatusFilter.LIVE -> tr("Ao Vivo ($totalLiveAll)", "Live ($totalLiveAll)")
                        HourlyStatusFilter.WATCHED -> tr("Marcados (${watchedKeys.size})", "Watched (${watchedKeys.size})")
                        HourlyStatusFilter.PRE -> tr("Pré-Jogo ($totalPreAll)", "Pre-Match ($totalPreAll)")
                        else -> tr(stFilter.labelPt, stFilter.labelEn)
                    }
                    FilterChip(
                        selected = selectedStatus == stFilter,
                        onClick = { selectedStatus = stFilter },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(stFilter.tag),
                        label = {
                            Text(
                                text = chipLabel,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (stFilter == HourlyStatusFilter.LIVE) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            selectedLabelColor = if (stFilter == HourlyStatusFilter.LIVE) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.secondary
                            }
                        )
                    )
                }
            }
        }

        if (filteredEntries.isNotEmpty() && (liveEntries.isNotEmpty() || hourGroups.isNotEmpty())) {
            item(key = "hourly_quick_jump_bar") {
                QuickHourJumpBar(
                    liveCount = liveEntries.size,
                    hourGroups = hourGroups,
                    onJumpLive = {
                        coroutineScope.launch { listState.animateScrollToItem(liveSectionIndex) }
                    },
                    onJumpHour = { bucketKey ->
                        val target = hourGroupStartIndices[bucketKey]
                        if (target != null) {
                            coroutineScope.launch { listState.animateScrollToItem(target) }
                        }
                    }
                )
            }
        }

        if (filteredEntries.isEmpty()) {
            item(key = "hourly_empty") {
                HourlyEmptyCard(
                    hasAnyLoaded = allCombinedEntries.isNotEmpty(),
                    selectedSport = selectedSport,
                    isLoading = slate.isLoading,
                    errorMessage = slate.errorMessage,
                    onLoadAllToday = onLoadAllToday,
                    onLoadSport = onAnalyzeSport,
                    onResetFilters = {
                        selectedSport = HourlySportFilter.ALL
                        selectedStatus = HourlyStatusFilter.ALL
                        searchQuery = ""
                    }
                )
            }
        } else {
            if (liveEntries.isNotEmpty()) {
                item(key = "hourly_live_section_title") {
                    HourlySectionDivider(
                        title = tr(
                            "A DAR AGORA (AO VIVO) • ${liveEntries.size} ${if (liveEntries.size == 1) "JOGO" else "JOGOS"}",
                            "LIVE NOW • ${liveEntries.size} ${if (liveEntries.size == 1) "MATCH" else "MATCHES"}"
                        ),
                        accent = MaterialTheme.colorScheme.error
                    )
                }
                items(items = liveEntries, key = { "live_${it.uniqueKey}" }) { entry ->
                    val isWatched = ProTipsterEngine.watchKey(entry.sport, entry.rawId) in watchedKeys
                    HourlyMatchAnalysisCard(
                        entry = entry,
                        isWatched = isWatched,
                        onToggleWatch = { onToggleWatchMatch(entry.sport, entry.rawId, entryDisplayLabel(entry)) },
                        onClick = { onOpenMatchById(entry.sport, entry.rawId) }
                    )
                }
            }

            hourGroups.forEach { group ->
                item(key = "hour_header_${group.bucketKey}") {
                    HourSlotHeaderBar(
                        hourBadge = group.hourBadge,
                        title = group.headerTitle,
                        matchCount = group.entries.size,
                        isToday = group.isToday
                    )
                }
                items(items = group.entries, key = { "up_${group.bucketKey}_${it.uniqueKey}" }) { entry ->
                    val isWatched = ProTipsterEngine.watchKey(entry.sport, entry.rawId) in watchedKeys
                    HourlyMatchAnalysisCard(
                        entry = entry,
                        isWatched = isWatched,
                        onToggleWatch = { onToggleWatchMatch(entry.sport, entry.rawId, entryDisplayLabel(entry)) },
                        onClick = { onOpenMatchById(entry.sport, entry.rawId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveStatusQuickStrip(
    liveCount: Int,
    nextKickoffLabel: String?,
    onJumpLive: () -> Unit
) {
    val hasLive = liveCount > 0
    val accent = if (hasLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val bg = if (hasLive) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = hasLive, onClick = onJumpLive)
            .testTag("hourly_live_status_banner"),
        shape = MaterialTheme.shapes.small,
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = if (hasLive) {
                        tr(
                            "$liveCount ${if (liveCount == 1) "jogo a dar AGORA" else "jogos a dar AGORA"} (Ao Vivo)",
                            "$liveCount ${if (liveCount == 1) "match LIVE NOW" else "matches LIVE NOW"}"
                        )
                    } else if (nextKickoffLabel != null) {
                        tr(
                            "Sem jogos ao vivo agora • Próximo às $nextKickoffLabel",
                            "No live matches right now • Next at $nextKickoffLabel"
                        )
                    } else {
                        tr(
                            "Toca em Carregar para ver os jogos por hora",
                            "Tap Load to view today's matches by hour"
                        )
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (hasLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (hasLive) {
                Text(
                    text = tr("Ver Live ↓", "View Live ↓"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun QuickHourJumpBar(
    liveCount: Int,
    hourGroups: List<HourBucketGroup>,
    onJumpLive: () -> Unit,
    onJumpHour: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = tr("Ir direto para a hora (Portugal):", "Jump straight to hour (Lisbon time):"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (liveCount > 0) {
                item(key = "jump_live") {
                    Surface(
                        onClick = onJumpLive,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hour_jump_live"),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                            Text(
                                text = tr("Ao Vivo ($liveCount)", "Live ($liveCount)"),
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            items(items = hourGroups, key = { "jump_${it.bucketKey}" }) { group ->
                Surface(
                    onClick = { onJumpHour(group.bucketKey) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("hour_jump_${group.bucketKey}"),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${group.shortChipLabel} (${group.entries.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HourSlotHeaderBar(
    hourBadge: String,
    title: String,
    matchCount: Int,
    isToday: Boolean
) {
    val accent = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = accent.copy(alpha = 0.18f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AccessTime,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = hourBadge,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Text(
            text = loc(title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Text(
            text = tr(
                "$matchCount ${if (matchCount == 1) "jogo" else "jogos"}",
                "$matchCount ${if (matchCount == 1) "match" else "matches"}"
            ),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun AllTodayHeaderCard(
    slate: AllTodaySlateState,
    totalCount: Int,
    liveCount: Int,
    preCount: Int,
    onLoadAllToday: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = tr("Todos os Jogos Hoje • Pré & Live", "All Matches Today • Pre & Live"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val stamp = if (slate.lastUpdatedLabel.isNotBlank()) {
                            tr(" • Atualizado ${slate.lastUpdatedLabel}", " • Updated ${slate.lastUpdatedLabel}")
                        } else ""
                        Text(
                            text = tr(
                                "$totalCount jogos ($liveCount ao vivo • $preCount pré)$stamp",
                                "$totalCount matches ($liveCount live • $preCount pre)$stamp"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Text(
                text = tr(
                    "Motor instantâneo 7 Desportos Betclic (Futebol, Basquet, Ténis, NHL, NFL/NCAA, MLB e UFC): alta probabilidade, Live por períodos e sentimento de mercado. Toca em qualquer jogo para abrir a Matriz certa.",
                    "Instant 7-Sport Engine (Football, Basketball, Tennis, NHL, NFL/NCAA, MLB & UFC): high-probability picks, Live period tracking and market sentiment. Tap any match to open its Matrix."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = onLoadAllToday,
                enabled = !slate.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("hourly_load_all_today_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (slate.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val active = buildList {
                        if (slate.isLoadingFootball) add(tr("Futebol", "Football"))
                        if (slate.isLoadingBasketball) add(tr("Basquet", "Basketball"))
                        if (slate.isLoadingTennis) add(tr("Ténis", "Tennis"))
                        if (slate.isLoadingExtraSports) add("NHL/NFL/MLB/UFC")
                    }.joinToString(", ")
                    Text(
                        text = tr(
                            "A carregar: ${active.ifBlank { "Todos" }}…",
                            "Loading: ${active.ifBlank { "All" }}…"
                        ),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (totalCount > 0) {
                            tr("Atualizar TODOS os Jogos de Hoje", "Refresh ALL Matches Today")
                        } else {
                            tr("Carregar TODOS os Jogos de Hoje", "Load ALL Matches Today")
                        },
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HourlySectionDivider(title: String, accent: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
private fun HourlyEmptyCard(
    hasAnyLoaded: Boolean,
    selectedSport: HourlySportFilter,
    isLoading: Boolean,
    errorMessage: String?,
    onLoadAllToday: () -> Unit,
    onLoadSport: (SportMode) -> Unit,
    onResetFilters: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AccessTime,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(42.dp)
            )
            Text(
                text = if (hasAnyLoaded) {
                    tr("Nenhum jogo corresponde aos filtros", "No matches match your filters")
                } else {
                    tr("Pronto para carregar TODOS os jogos de hoje", "Ready to load ALL matches today")
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = errorMessage?.let { loc(it) } ?: if (hasAnyLoaded) {
                    tr(
                        "Limpa a pesquisa ou muda o filtro de desporto/estado (Ao Vivo / Pré-Jogo / Alta Prob.) para ver todos os jogos disponíveis.",
                        "Clear search or switch the sport/status filter (Live / Pre-Match / High Prob.) to see all available matches."
                    )
                } else {
                    tr(
                        "Toca abaixo para carregar todas as ligas de Futebol, Basquet, Ténis, NHL, NFL/NCAA, MLB e UFC de hoje em segundos.",
                        "Tap below to load today's Football, Basketball, Tennis, NHL, NFL/NCAA, MLB & UFC leagues in seconds."
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (hasAnyLoaded) {
                OutlinedButton(
                    onClick = onResetFilters,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("hourly_reset_filters_button")
                ) {
                    Text(text = tr("Mostrar Todos os Jogos Carregados", "Show All Loaded Matches"))
                }
            } else {
                Button(
                    onClick = {
                        when (selectedSport) {
                            HourlySportFilter.ALL -> onLoadAllToday()
                            HourlySportFilter.FOOTBALL -> onLoadSport(SportMode.FOOTBALL)
                            HourlySportFilter.BASKETBALL -> onLoadSport(SportMode.BASKETBALL)
                            HourlySportFilter.TENNIS -> onLoadSport(SportMode.TENNIS)
                            HourlySportFilter.HOCKEY -> onLoadSport(SportMode.HOCKEY)
                            HourlySportFilter.AMERICAN_FOOTBALL -> onLoadSport(SportMode.AMERICAN_FOOTBALL)
                            HourlySportFilter.BASEBALL -> onLoadSport(SportMode.BASEBALL)
                            HourlySportFilter.MMA -> onLoadSport(SportMode.MMA)
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("hourly_empty_load_button")
                ) {
                    Text(
                        text = if (selectedSport == HourlySportFilter.ALL) {
                            tr("Carregar TODOS os Jogos Hoje", "Load ALL Matches Today")
                        } else {
                            tr("Carregar ${selectedSport.labelPt}", "Load ${selectedSport.labelEn}")
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun entryDisplayLabel(entry: HourlyMatchEntry): String = when (entry) {
    is HourlyMatchEntry.Football -> "${entry.analysis.rawMatch.equipaCasa} vs ${entry.analysis.rawMatch.equipaFora}"
    is HourlyMatchEntry.Basketball -> "${entry.analysis.rawMatch.equipaCasa} vs ${entry.analysis.rawMatch.equipaFora}"
    is HourlyMatchEntry.Tennis -> "${TennisQuantEngine.shortSurname(entry.analysis.rawMatch.jogador1)} vs ${TennisQuantEngine.shortSurname(entry.analysis.rawMatch.jogador2)}"
    is HourlyMatchEntry.ProSport -> "${entry.analysis.rawMatch.equipaCasa} vs ${entry.analysis.rawMatch.equipaFora}"
}

@Composable
private fun HourlyMatchAnalysisCard(
    entry: HourlyMatchEntry,
    isWatched: Boolean,
    onToggleWatch: () -> Unit,
    onClick: () -> Unit
) {
    val accent = proSportAccentColor(entry.sport)
    val sportIcon = proSportIcon(entry.sport)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("hourly_card_${entry.uniqueKey}"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = if (entry.isLive) 1.5.dp else 1.dp,
            color = if (entry.isLive) MaterialTheme.colorScheme.error.copy(alpha = 0.75f) else accent.copy(alpha = 0.45f)
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val competition = when (entry) {
                is HourlyMatchEntry.Football -> entry.analysis.rawMatch.competicao
                is HourlyMatchEntry.Basketball -> entry.analysis.rawMatch.competicao
                is HourlyMatchEntry.Tennis -> "${entry.analysis.rawMatch.circuito} • ${entry.analysis.rawMatch.torneio}"
                is HourlyMatchEntry.ProSport -> entry.analysis.rawMatch.competicao
            }
            val sentiment = when (entry) {
                is HourlyMatchEntry.Football -> entry.analysis.sentiment
                is HourlyMatchEntry.Basketball -> entry.analysis.sentiment
                is HourlyMatchEntry.Tennis -> entry.analysis.sentiment
                is HourlyMatchEntry.ProSport -> entry.analysis.sentiment
            }

            // Row 1: Live/Pre status pill + Sentiment score + Watch Bell (never crushes league name!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isNoFeedLive = entry is HourlyMatchEntry.Football && entry.analysis.rawMatch.isKickoffElapsedNoFeed
                val pillBg = when {
                    isNoFeedLive -> MaterialTheme.colorScheme.tertiaryContainer
                    entry.isLive -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                }
                val pillTextColor = when {
                    isNoFeedLive -> MaterialTheme.colorScheme.tertiary
                    entry.isLive -> MaterialTheme.colorScheme.error
                    else -> accent
                }
                val pillBorder = when {
                    isNoFeedLive -> BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f))
                    entry.isLive -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    else -> null
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = pillBg,
                    border = pillBorder
                ) {
                    Text(
                        text = when {
                            isNoFeedLive -> loc(entry.liveScoreText.ifBlank { tr("EM CURSO (a atualizar placar)", "IN PLAY (updating score)") })
                            entry.isLive -> "LIVE ${loc(entry.liveScoreText.ifBlank { "" })}".trim()
                            else -> "${tr("PRÉ", "PRE")} ${extractShortHourLabel(entry.kickoffLabel)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = pillTextColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val topValueOdd = (entry as? HourlyMatchEntry.Football)?.analysis?.valueOddsMarkets?.firstOrNull()
                    if (topValueOdd != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = "+EV @${QuantFormatters.odd(topValueOdd.odd)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    SentimentCompactChip(sentiment = sentiment)
                    WatchMatchBellButton(
                        isWatched = isWatched,
                        onClick = onToggleWatch,
                        testTag = "hourly_watch_${entry.uniqueKey}"
                    )
                }
            }

            // Row 2: Sport icon + Full League / Competition name (zero clipping!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = sportIcon,
                    contentDescription = entry.sport.label,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = loc(competition),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            // Highlight banner: Best High-Probability Pick for Pré / Live (maxLines=2 prevents "Mai..." cut-off!)
            entry.bestPick?.let { pick ->
                val isHighProb = pick.probability >= 0.70
                val pickColor = if (isHighProb) MaterialTheme.colorScheme.primary else accent
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = pickColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, pickColor.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = null,
                                tint = pickColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (entry.isLive) "Live: ${loc(pick.label)}" else "Top: ${loc(pick.label)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = pickColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = pickColor.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "${QuantFormatters.percent(pick.probability)} • @${QuantFormatters.odd(pick.odd)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = pickColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Pro Tipster Sharp Grade + Units + Timing + Live / 1.ª Parte chip
            val tipsterSummary = remember(entry) {
                when (entry) {
                    is HourlyMatchEntry.Football -> {
                        val half = ProTipsterEngine.computeFootballHalfTimeProfile(entry.analysis)
                        val live = ProTipsterEngine.computeLiveFootballTelemetry(entry.analysis, half)
                        val insight = ProTipsterEngine.evaluateFootballTipster(entry.analysis, half, live)
                        val extraChip = when {
                            live.isLive && live.isFirstHalf && live.probAnotherGoal1H != null ->
                                "+1G 1P: ${QuantFormatters.percent(live.probAnotherGoal1H)}"
                            live.isLive ->
                                "+1G 2P: ${QuantFormatters.percent(live.probAnotherGoal2H)}"
                            else ->
                                "1P +0.5: ${QuantFormatters.percent(half.prob1HOver05)}"
                        }
                        insight to extraChip
                    }
                    is HourlyMatchEntry.Basketball -> {
                        val live = ProTipsterEngine.computeLiveBasketballTelemetry(entry.analysis)
                        val insight = ProTipsterEngine.evaluateBasketballTipster(entry.analysis, live)
                        val extraChip = if (live.isLive) {
                            String.format(Locale.US, "Live Seguro: +%.1f", live.liveSafeOver1SdLine)
                        } else {
                            String.format(Locale.US, "Proj: %.1f pts", entry.analysis.projectedCombinedTotal)
                        }
                        insight to extraChip
                    }
                    is HourlyMatchEntry.Tennis -> {
                        val live = ProTipsterEngine.computeLiveTennisTelemetry(entry.analysis)
                        val insight = ProTipsterEngine.evaluateTennisTipster(entry.analysis, live)
                        val extraChip = if (live.isLive) {
                            val favPct = maxOf(live.liveProbP1Win, live.liveProbP2Win)
                            "Live IA: ${QuantFormatters.percent(favPct)}"
                        } else {
                            "Piso: ${entry.analysis.rawMatch.superficie.label}"
                        }
                        insight to extraChip
                    }
                    is HourlyMatchEntry.ProSport -> {
                        val live = ProSportQuantEngine.computeLiveTelemetry(entry.analysis)
                        val insight = ProSportQuantEngine.evaluateProSportTipster(entry.analysis, live)
                        val unit = when (entry.sport) {
                            SportMode.HOCKEY -> "golos"
                            SportMode.AMERICAN_FOOTBALL -> "pts"
                            SportMode.BASEBALL -> "runs"
                            SportMode.MMA -> "Rds"
                            else -> "pts"
                        }
                        val extraChip = when {
                            entry.sport == SportMode.MMA -> {
                                val fav = maxOf(entry.analysis.probHomeMl, entry.analysis.probAwayMl)
                                if (live.isLive) "Live ${live.periodLabel}" else "Fav: ${QuantFormatters.percent(fav)} • ${entry.analysis.rawMatch.regulationPeriods} Rds"
                            }
                            live.isLive -> String.format(Locale.US, "Live Proj: %.1f %s", live.liveProjectedTotal, unit)
                            else -> String.format(Locale.US, "Proj: %.1f %s", entry.analysis.projectedTotal, unit)
                        }
                        insight to extraChip
                    }
                }
            }

            SharpMiniBadgesRow(
                grade = tipsterSummary.first.grade,
                timing = tipsterSummary.first.timing,
                units = tipsterSummary.first.recommendedUnits,
                extraChipText = tipsterSummary.second
            )

            // Sport-specific quantitative metrics
            when (entry) {
                is HourlyMatchEntry.Football -> FootballHourlyBody(entry.analysis)
                is HourlyMatchEntry.Basketball -> BasketballHourlyBody(entry.analysis)
                is HourlyMatchEntry.Tennis -> TennisHourlyBody(entry.analysis)
                is HourlyMatchEntry.ProSport -> ProSportHourlyBody(entry.analysis)
            }

            // Compact Market Sentiment + action hint
            Text(
                text = tr(
                    "Sentimento: ${sentiment.summary} • Toca para Matriz & Odds Live",
                    "Sentiment: ${loc(sentiment.summary)} • Tap for Matrix & Live Odds"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // 1-Tap Publish Tip to Private WhatsApp Group (Live & Pre-Live)
            val whatsAppPublisher = LocalWhatsAppTipPublisher.current
            if (whatsAppPublisher != null) {
                val matchTitle = when (entry) {
                    is HourlyMatchEntry.Football -> "${entry.analysis.rawMatch.equipaCasa} vs ${entry.analysis.rawMatch.equipaFora}"
                    is HourlyMatchEntry.Basketball -> "${entry.analysis.rawMatch.equipaCasa} vs ${entry.analysis.rawMatch.equipaFora}"
                    is HourlyMatchEntry.Tennis -> "${entry.analysis.rawMatch.jogador1} vs ${entry.analysis.rawMatch.jogador2}"
                    is HourlyMatchEntry.ProSport -> "${entry.analysis.rawMatch.equipaCasa} vs ${entry.analysis.rawMatch.equipaFora}"
                }
                val topPick = entry.bestPick
                val tipSelection = topPick?.label ?: tipsterSummary.first.primaryPickLabel
                val tipOdd = topPick?.odd ?: tipsterSummary.first.primaryPickOdd
                val tipProb = topPick?.probability ?: tipsterSummary.first.primaryPickProb
                val liveOrTime = if (entry.isLive) {
                    "LIVE ${entry.liveScoreText.ifBlank { "" }}".trim()
                } else {
                    entry.kickoffLabel
                }

                OutlinedButton(
                    onClick = {
                        whatsAppPublisher(
                            WhatsAppTipDraft(
                                sport = entry.sport,
                                matchId = entry.rawId,
                                competition = competition,
                                matchTitle = matchTitle,
                                selectionLabel = tipSelection,
                                odd = tipOdd,
                                probability = tipProb,
                                isLive = entry.isLive,
                                liveScoreOrTime = liveOrTime,
                                stake = 0.0,
                                recommendedUnits = tipsterSummary.first.recommendedUnits,
                                gradeLabel = "${tipsterSummary.first.grade.badge} (${tipsterSummary.first.grade.label})"
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("hourly_whatsapp_tip_${entry.uniqueKey}"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f),
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (entry.isLive) {
                            tr("Publicar Tip LIVE no WhatsApp", "Publish LIVE Tip to WhatsApp")
                        } else {
                            tr("Publicar Tip no WhatsApp", "Publish Tip to WhatsApp")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SentimentCompactChip(sentiment: MarketSentimentInfo) {
    val color = when (sentiment.level) {
        SentimentLevel.STRONG_CONSENSUS -> MaterialTheme.colorScheme.primary
        SentimentLevel.FAVORABLE -> MaterialTheme.colorScheme.secondary
        SentimentLevel.BALANCED -> MaterialTheme.colorScheme.tertiary
        SentimentLevel.CAUTION -> MaterialTheme.colorScheme.error
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = "${sentiment.score}/100",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun FootballHourlyBody(match: MatchQuantAnalysis) {
    val raw = match.rawMatch
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = tr("Casa: ${raw.equipaCasa}  vs  Fora: ${raw.equipaFora}", "Home: ${raw.equipaCasa}  vs  Away: ${raw.equipaFora}"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val topSafe = (
            match.markets
                .filter { it.market != MarketType.DRAW && (!raw.isLive || it.odd >= 1.10) }
                .ifEmpty { match.markets.filter { it.market != MarketType.DRAW } }
            )
            .sortedByDescending { it.trueProbability }
            .take(2)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            topSafe.forEach { eval ->
                HourlyMetricBox(
                    label = loc(eval.effectiveDisplayName),
                    value = "${QuantFormatters.percent(eval.trueProbability)} • @${QuantFormatters.odd(eval.odd)}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val topScores = match.topScorelines.take(3)
        if (topScores.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("Res. Exato:", "Exact Score:"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                topScores.forEach { sc ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "${sc.homeGoals}-${sc.awayGoals} (${String.format(Locale.US, "%.0f%%", sc.probability * 100)})",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BasketballHourlyBody(match: BasketballMatchAnalysis) {
    val raw = match.rawMatch
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = tr("Casa: ${raw.equipaCasa}  vs  Fora: ${raw.equipaFora}", "Home: ${raw.equipaCasa}  vs  Away: ${raw.equipaFora}"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val ultraSafe = match.markets.firstOrNull { it.market == BasketballMarketType.OVER_ULTRA_SAFE_SD }
        val safe1Sd = match.markets.firstOrNull { it.market == BasketballMarketType.OVER_SAFE_1SD }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (ultraSafe != null) {
                HourlyMetricBox(
                    label = tr("Ultra-Seguro", "Ultra-Safe"),
                    value = "${tr("Mais", "Over")} ${String.format(Locale.US, "%.1f", ultraSafe.numericLine)} • ${QuantFormatters.percent(ultraSafe.trueProbability)}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
            if (safe1Sd != null) {
                HourlyMetricBox(
                    label = tr("Seguro", "Safe"),
                    value = "${tr("Mais", "Over")} ${String.format(Locale.US, "%.1f", safe1Sd.numericLine)} • ${QuantFormatters.percent(safe1Sd.trueProbability)}",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(
            text = String.format(
                Locale.US,
                tr(
                    "Projeção: %.1f pts • Linha casa: %.1f • Vencedor Casa: %.0f%%",
                    "Projection: %.1f pts • Market line: %.1f • Home Win: %.0f%%"
                ),
                match.projectedCombinedTotal,
                raw.totalLine,
                match.probHomeWin * 100.0
            ),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

@Composable
private fun TennisHourlyBody(match: TennisMatchAnalysis) {
    val raw = match.rawMatch
    val r1 = raw.ranking1?.let { " (#$it)" } ?: ""
    val r2 = raw.ranking2?.let { " (#$it)" } ?: ""
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "${raw.jogador1}$r1  vs  ${raw.jogador2}$r2",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val winnerMarket = if (match.probP1Win >= 0.5) {
            match.markets.firstOrNull { it.market == TennisMarketType.P1_ML }
        } else {
            match.markets.firstOrNull { it.market == TennisMarketType.P2_ML }
        }
        val winSetMarket = if (match.probP1Win >= 0.5) {
            match.markets.firstOrNull { it.market == TennisMarketType.P1_WIN_A_SET }
        } else {
            match.markets.firstOrNull { it.market == TennisMarketType.P2_WIN_A_SET }
        }
        val topSetScore = match.setScoreDistribution.maxByOrNull { it.probability }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (winnerMarket != null) {
                HourlyMetricBox(
                    label = tr("Mais Provável", "Most Likely"),
                    value = "${loc(winnerMarket.lineLabel)} • ${QuantFormatters.percent(winnerMarket.trueProbability)}",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
            if (winSetMarket != null) {
                HourlyMetricBox(
                    label = tr("Segurança (≥1 Set)", "Safety (≥1 Set)"),
                    value = "${QuantFormatters.percent(winSetMarket.trueProbability)} • @${QuantFormatters.odd(winSetMarket.odd)}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (topSetScore != null) {
            val winnerShort = if (topSetScore.isPlayer1Win) {
                TennisQuantEngine.shortSurname(raw.jogador1)
            } else {
                TennisQuantEngine.shortSurname(raw.jogador2)
            }
            Text(
                text = tr(
                    "Set mais provável: $winnerShort ${topSetScore.scoreLabel} (${QuantFormatters.percent(topSetScore.probability)}) • Piso: ${raw.superficie.label}",
                    "Most likely score: $winnerShort ${topSetScore.scoreLabel} (${QuantFormatters.percent(topSetScore.probability)}) • Surface: ${raw.superficie.label}"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun ProSportHourlyBody(match: ProSportMatchAnalysis) {
    val raw = match.rawMatch
    val accent = proSportAccentColor(raw.sport)
    val unitLabel = when (raw.sport) {
        SportMode.HOCKEY -> tr("golos", "goals")
        SportMode.AMERICAN_FOOTBALL -> "pts"
        SportMode.BASEBALL -> "runs"
        SportMode.MMA -> "rounds"
        else -> "pts"
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (raw.sport == SportMode.MMA) {
                "${raw.equipaCasa}  vs  ${raw.equipaFora}"
            } else {
                tr("Casa: ${raw.equipaCasa}  vs  Fora: ${raw.equipaFora}", "Home: ${raw.equipaCasa}  vs  Away: ${raw.equipaFora}")
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val primaryMarket = match.bestSafeMarket
            ?: match.markets.maxByOrNull { it.trueProbability }
        val secondaryMarket = match.bestValueMarket
            ?.takeIf { it.market != primaryMarket?.market }
            ?: match.markets
                .filter { it.market != primaryMarket?.market }
                .maxByOrNull { it.trueProbability }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (primaryMarket != null) {
                HourlyMetricBox(
                    label = tr("Segurança Pro", "Safe Pick"),
                    value = "${loc(primaryMarket.lineLabel)} • ${QuantFormatters.percent(primaryMarket.trueProbability)}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
            if (secondaryMarket != null) {
                HourlyMetricBox(
                    label = tr("Alternativa / Valor", "Value Alternative"),
                    value = "${loc(secondaryMarket.lineLabel)} • @${QuantFormatters.odd(secondaryMarket.odd)}",
                    accent = accent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val summaryLine = if (raw.sport == SportMode.MMA) {
            String.format(
                Locale.US,
                tr(
                    "Vitória: %.0f%% vs %.0f%% • %d Rounds • Linha: %.1f %s",
                    "Win: %.0f%% vs %.0f%% • %d Rounds • Line: %.1f %s"
                ),
                match.probHomeMl * 100.0,
                match.probAwayMl * 100.0,
                raw.regulationPeriods,
                raw.totalLine,
                unitLabel
            )
        } else {
            String.format(
                Locale.US,
                tr(
                    "Projeção: %.1f–%.1f (Total %.1f %s) • Linha: %.1f • Casa %.0f%%",
                    "Projection: %.1f–%.1f (Total %.1f %s) • Line: %.1f • Home %.0f%%"
                ),
                match.projectedHome,
                match.projectedAway,
                match.projectedTotal,
                unitLabel,
                raw.totalLine,
                match.probHomeMl * 100.0
            )
        }
        Text(
            text = summaryLine,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = accent
        )
    }
}

@Composable
private fun HourlyMetricBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun buildHourBucketGroups(entries: List<HourlyMatchEntry>): List<HourBucketGroup> {
    if (entries.isEmpty()) return emptyList()
    val lisbonTz = TimeZone.getTimeZone("Europe/Lisbon")
    val todayCal = Calendar.getInstance(lisbonTz)
    val todayDayKey = String.format(
        Locale.US,
        "%04d-%02d-%02d",
        todayCal.get(Calendar.YEAR),
        todayCal.get(Calendar.MONTH) + 1,
        todayCal.get(Calendar.DAY_OF_MONTH)
    )

    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = lisbonTz }
    val shortDateFmt = SimpleDateFormat("dd/MM", Locale("pt", "PT")).apply { timeZone = lisbonTz }
    val hourFmt = SimpleDateFormat("HH", Locale.US).apply { timeZone = lisbonTz }

    val grouped = LinkedHashMap<String, MutableList<HourlyMatchEntry>>()
    val metaByKey = HashMap<String, Triple<String, String, Pair<String, Boolean>>>() // chip, title, (badge, isToday)
    val sortByKey = HashMap<String, Long>()

    for (entry in entries) {
        val ts = entry.kickoffMillis
        if (ts > 0L && ts < Long.MAX_VALUE) {
            val dateObj = java.util.Date(ts)
            val dayKey = dayFmt.format(dateObj)
            val hourStr = hourFmt.format(dateObj)
            val isToday = dayKey == todayDayKey
            val bucketKey = "${dayKey}_$hourStr"
            grouped.getOrPut(bucketKey) { mutableListOf() }.add(entry)
            if (!metaByKey.containsKey(bucketKey)) {
                val shortDate = shortDateFmt.format(dateObj)
                val chipLabel = if (isToday) "${hourStr}h" else "$shortDate ${hourStr}h"
                val headerTitle = if (isToday) {
                    "Hoje • ${hourStr}:00 – ${hourStr}:59"
                } else {
                    "$shortDate • ${hourStr}:00 – ${hourStr}:59"
                }
                val badge = "${hourStr}:00"
                metaByKey[bucketKey] = Triple(chipLabel, headerTitle, badge to isToday)
                sortByKey[bucketKey] = ts
            }
        } else {
            val rawHour = extractShortHourLabel(entry.kickoffLabel).take(2).padStart(2, '0')
            val bucketKey = "other_$rawHour"
            grouped.getOrPut(bucketKey) { mutableListOf() }.add(entry)
            if (!metaByKey.containsKey(bucketKey)) {
                val chip = if (rawHour.all { it.isDigit() }) "${rawHour}h" else "Hora PT"
                val badge = if (rawHour.all { it.isDigit() }) "${rawHour}:00" else "PT"
                metaByKey[bucketKey] = Triple(chip, "Horário $badge", badge to true)
                sortByKey[bucketKey] = Long.MAX_VALUE
            }
        }
    }

    return grouped.entries.map { (key, list) ->
        val meta = metaByKey[key]!!
        HourBucketGroup(
            bucketKey = key,
            shortChipLabel = meta.first,
            headerTitle = meta.second,
            hourBadge = meta.third.first,
            isToday = meta.third.second,
            sortMillis = sortByKey[key] ?: Long.MAX_VALUE,
            entries = list.sortedBy { it.kickoffMillis }
        )
    }.sortedBy { it.sortMillis }
}

private fun extractShortHourLabel(kickoffWet: String): String {
    val trimmed = kickoffWet.trim()
    val tokens = trimmed.split(" ")
    if (tokens.size >= 2 && tokens[1].contains(":")) {
        return tokens[1]
    }
    return trimmed.ifBlank { "Hora PT" }
}

private fun resolveSortMillis(kickoffMillis: Long, kickoffLabel: String): Long {
    if (kickoffMillis > 0L) return kickoffMillis
    val lisbonTz = TimeZone.getTimeZone("Europe/Lisbon")
    val cleaned = kickoffLabel
        .replace("WEST", "")
        .replace("WET", "")
        .trim()
    val year = Calendar.getInstance(lisbonTz).get(Calendar.YEAR)
    val patterns = listOf("yyyy-MM-dd HH:mm", "dd/MM/yyyy HH:mm", "dd/MM HH:mm")
    for (pattern in patterns) {
        val parsed = runCatching {
            val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = lisbonTz
                isLenient = true
            }
            val d = fmt.parse(cleaned)
            if (d != null && pattern == "dd/MM HH:mm") {
                val cal = Calendar.getInstance(lisbonTz).apply {
                    time = d
                    set(Calendar.YEAR, year)
                }
                cal.timeInMillis
            } else {
                d?.time
            }
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return Long.MAX_VALUE
}
