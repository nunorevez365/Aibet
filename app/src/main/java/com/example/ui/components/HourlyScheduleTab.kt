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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.quant.BasketballMarketType
import com.example.quant.BasketballMatchAnalysis
import com.example.quant.MarketSentimentInfo
import com.example.quant.MarketType
import com.example.quant.MatchQuantAnalysis
import com.example.quant.SentimentLevel
import com.example.quant.SportMode
import com.example.quant.TennisMarketType
import com.example.quant.TennisMatchAnalysis
import com.example.quant.TennisQuantEngine
import com.example.ui.AnalysisUiState
import com.example.ui.BasketballUiState
import com.example.ui.BetUiState
import com.example.ui.QuantFormatters
import com.example.ui.TennisUiState
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private enum class HourlySportFilter(val label: String, val tag: String) {
    ALL("Todos", "hourly_filter_all"),
    FOOTBALL("Futebol", "hourly_filter_football"),
    BASKETBALL("Basquet", "hourly_filter_basketball"),
    TENNIS("Ténis", "hourly_filter_tennis")
}

private sealed interface HourlyMatchEntry {
    val id: String
    val sport: SportMode
    val matchIndex: Int
    val kickoffMillis: Long
    val kickoffLabel: String
    val isLive: Boolean
    val liveScoreText: String

    data class Football(
        override val matchIndex: Int,
        val analysis: MatchQuantAnalysis,
        override val kickoffMillis: Long
    ) : HourlyMatchEntry {
        override val id: String = "f_${analysis.rawMatch.id}"
        override val sport: SportMode = SportMode.FOOTBALL
        override val kickoffLabel: String = analysis.rawMatch.dataHoraWet
        override val isLive: Boolean = analysis.rawMatch.isLive
        override val liveScoreText: String = analysis.rawMatch.liveScoreText
    }

    data class Basketball(
        override val matchIndex: Int,
        val analysis: BasketballMatchAnalysis,
        override val kickoffMillis: Long
    ) : HourlyMatchEntry {
        override val id: String = "b_${analysis.rawMatch.id}"
        override val sport: SportMode = SportMode.BASKETBALL
        override val kickoffLabel: String = analysis.rawMatch.dataHoraWet
        override val isLive: Boolean = analysis.rawMatch.isLive
        override val liveScoreText: String = analysis.rawMatch.liveScoreText
    }

    data class Tennis(
        override val matchIndex: Int,
        val analysis: TennisMatchAnalysis,
        override val kickoffMillis: Long
    ) : HourlyMatchEntry {
        override val id: String = "t_${analysis.rawMatch.id}"
        override val sport: SportMode = SportMode.TENNIS
        override val kickoffLabel: String = analysis.rawMatch.dataHoraWet
        override val isLive: Boolean = analysis.rawMatch.isLive
        override val liveScoreText: String = analysis.rawMatch.liveScoreText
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
                        text = "Sentimento: ${sentiment.level.label}",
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
                text = sentiment.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun HourlyScheduleTab(
    uiState: BetUiState,
    onAnalyzeAllSports: () -> Unit,
    onAnalyzeSport: (SportMode) -> Unit,
    onOpenMatchDetail: (SportMode, Int) -> Unit
) {
    var selectedFilter by rememberSaveable { mutableStateOf(HourlySportFilter.ALL) }

    val footballBundle = (uiState.analysisState as? AnalysisUiState.Success)?.bundle
    val basketBundle = (uiState.basketballState as? BasketballUiState.Success)?.bundle
    val tennisBundle = (uiState.tennisState as? TennisUiState.Success)?.bundle

    val isFootballLoading = uiState.analysisState is AnalysisUiState.Analyzing
    val isBasketLoading = uiState.basketballState is BasketballUiState.Analyzing
    val isTennisLoading = uiState.tennisState is TennisUiState.Analyzing
    val isAnyLoading = isFootballLoading || isBasketLoading || isTennisLoading

    val allEntries = remember(footballBundle, basketBundle, tennisBundle, selectedFilter) {
        val list = mutableListOf<HourlyMatchEntry>()
        if (selectedFilter == HourlySportFilter.ALL || selectedFilter == HourlySportFilter.FOOTBALL) {
            footballBundle?.matches?.forEachIndexed { idx, m ->
                val ts = resolveSortMillis(m.rawMatch.kickoffMillis, m.rawMatch.dataHoraWet)
                list.add(HourlyMatchEntry.Football(idx, m, ts))
            }
        }
        if (selectedFilter == HourlySportFilter.ALL || selectedFilter == HourlySportFilter.BASKETBALL) {
            basketBundle?.matches?.forEachIndexed { idx, m ->
                val ts = resolveSortMillis(m.rawMatch.kickoffMillis, m.rawMatch.dataHoraWet)
                list.add(HourlyMatchEntry.Basketball(idx, m, ts))
            }
        }
        if (selectedFilter == HourlySportFilter.ALL || selectedFilter == HourlySportFilter.TENNIS) {
            tennisBundle?.matches?.forEachIndexed { idx, m ->
                val ts = resolveSortMillis(m.rawMatch.kickoffMillis, m.rawMatch.dataHoraWet)
                list.add(HourlyMatchEntry.Tennis(idx, m, ts))
            }
        }
        list.sortedWith(compareByDescending<HourlyMatchEntry> { it.isLive }.thenBy { it.kickoffMillis })
    }

    val liveEntries = remember(allEntries) { allEntries.filter { it.isLive } }
    val upcomingEntries = remember(allEntries) { allEntries.filterNot { it.isLive } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "hourly_header") {
            HourlyHeaderCard(
                cycleLabel = "${uiState.cycleInfo.startDateIso} a ${uiState.cycleInfo.endDateIso}",
                totalCount = allEntries.size,
                liveCount = liveEntries.size,
                isFootballLoading = isFootballLoading,
                isBasketLoading = isBasketLoading,
                isTennisLoading = isTennisLoading,
                onRefreshAll = onAnalyzeAllSports
            )
        }

        item(key = "hourly_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(HourlySportFilter.entries) { filter ->
                    val count = when (filter) {
                        HourlySportFilter.ALL -> (footballBundle?.matches?.size ?: 0) +
                            (basketBundle?.matches?.size ?: 0) +
                            (tennisBundle?.matches?.size ?: 0)
                        HourlySportFilter.FOOTBALL -> footballBundle?.matches?.size ?: 0
                        HourlySportFilter.BASKETBALL -> basketBundle?.matches?.size ?: 0
                        HourlySportFilter.TENNIS -> tennisBundle?.matches?.size ?: 0
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(filter.tag),
                        label = {
                            Text(
                                text = "${filter.label} ($count)",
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

        if (allEntries.isEmpty()) {
            item(key = "hourly_empty") {
                HourlyEmptyCard(
                    selectedFilter = selectedFilter,
                    isLoading = isAnyLoading,
                    onLoadAll = onAnalyzeAllSports,
                    onLoadSport = onAnalyzeSport
                )
            }
        } else {
            if (liveEntries.isNotEmpty()) {
                item(key = "hourly_live_section_title") {
                    HourlySectionDivider(
                        title = "AO VIVO AGORA (${liveEntries.size})",
                        accent = MaterialTheme.colorScheme.error
                    )
                }
                items(items = liveEntries, key = { "live_${it.id}" }) { entry ->
                    HourlyMatchAnalysisCard(
                        entry = entry,
                        onClick = { onOpenMatchDetail(entry.sport, entry.matchIndex) }
                    )
                }
            }

            if (upcomingEntries.isNotEmpty()) {
                item(key = "hourly_upcoming_section_title") {
                    HourlySectionDivider(
                        title = "PRÓXIMOS POR HORA (PT) • ${upcomingEntries.size} JOGOS",
                        accent = MaterialTheme.colorScheme.primary
                    )
                }
                items(items = upcomingEntries, key = { "up_${it.id}" }) { entry ->
                    HourlyMatchAnalysisCard(
                        entry = entry,
                        onClick = { onOpenMatchDetail(entry.sport, entry.matchIndex) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HourlyHeaderCard(
    cycleLabel: String,
    totalCount: Int,
    liveCount: Int,
    isFootballLoading: Boolean,
    isBasketLoading: Boolean,
    isTennisLoading: Boolean,
    onRefreshAll: () -> Unit
) {
    val isAnyLoading = isFootballLoading || isBasketLoading || isTennisLoading
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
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
                        imageVector = Icons.Filled.AccessTime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Análise por Hora (Portugal)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$cycleLabel • $totalCount jogos ($liveCount ao vivo)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Text(
                text = "Todos os jogos a decorrer e próximos ordenados por hora, com sentimento de mercado, resultados corretos, Mais Pontos (−σ) e resultados mais prováveis.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = onRefreshAll,
                enabled = !isAnyLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("hourly_refresh_all_button"),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                if (isAnyLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val active = buildList {
                        if (isFootballLoading) add("Futebol")
                        if (isBasketLoading) add("Basquet")
                        if (isTennisLoading) add("Ténis")
                    }.joinToString(", ")
                    Text(
                        text = "A atualizar: $active…",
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
                        text = "Carregar / Atualizar Todos os Desportos",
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
    selectedFilter: HourlySportFilter,
    isLoading: Boolean,
    onLoadAll: () -> Unit,
    onLoadSport: (SportMode) -> Unit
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
                text = "Sem jogos carregados para ${selectedFilter.label}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Toca abaixo para consultar agora os jogos oficiais em direto e próximos por hora com análise completa e sentimento de mercado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = {
                    when (selectedFilter) {
                        HourlySportFilter.ALL -> onLoadAll()
                        HourlySportFilter.FOOTBALL -> onLoadSport(SportMode.FOOTBALL)
                        HourlySportFilter.BASKETBALL -> onLoadSport(SportMode.BASKETBALL)
                        HourlySportFilter.TENNIS -> onLoadSport(SportMode.TENNIS)
                    }
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("hourly_empty_load_button")
            ) {
                Text(
                    text = if (selectedFilter == HourlySportFilter.ALL) {
                        "Carregar Futebol, Basquet & Ténis"
                    } else {
                        "Carregar ${selectedFilter.label}"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HourlyMatchAnalysisCard(
    entry: HourlyMatchEntry,
    onClick: () -> Unit
) {
    val accent = when (entry.sport) {
        SportMode.FOOTBALL -> MaterialTheme.colorScheme.primary
        SportMode.BASKETBALL -> MaterialTheme.colorScheme.tertiary
        SportMode.TENNIS -> MaterialTheme.colorScheme.secondary
    }
    val sportIcon = when (entry.sport) {
        SportMode.FOOTBALL -> Icons.Filled.SportsSoccer
        SportMode.BASKETBALL -> Icons.Filled.SportsBasketball
        SportMode.TENNIS -> Icons.Filled.SportsTennis
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("hourly_card_${entry.id}"),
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
            // Top bar: Time / Live pill + Sport & Competition + Sentiment Score
            val competition = when (entry) {
                is HourlyMatchEntry.Football -> entry.analysis.rawMatch.competicao
                is HourlyMatchEntry.Basketball -> entry.analysis.rawMatch.competicao
                is HourlyMatchEntry.Tennis -> "${entry.analysis.rawMatch.circuito} • ${entry.analysis.rawMatch.torneio}"
            }
            val sentiment = when (entry) {
                is HourlyMatchEntry.Football -> entry.analysis.sentiment
                is HourlyMatchEntry.Basketball -> entry.analysis.sentiment
                is HourlyMatchEntry.Tennis -> entry.analysis.sentiment
            }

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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (entry.isLive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = if (entry.isLive) {
                                "AO VIVO ${entry.liveScoreText.ifBlank { "" }}".trim()
                            } else {
                                extractShortHourLabel(entry.kickoffLabel)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (entry.isLive) MaterialTheme.colorScheme.error else accent,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Icon(
                        imageVector = sportIcon,
                        contentDescription = entry.sport.label,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = competition,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))
                SentimentCompactChip(sentiment = sentiment)
            }

            // Sport-specific body
            when (entry) {
                is HourlyMatchEntry.Football -> FootballHourlyBody(entry.analysis)
                is HourlyMatchEntry.Basketball -> BasketballHourlyBody(entry.analysis)
                is HourlyMatchEntry.Tennis -> TennisHourlyBody(entry.analysis)
            }

            // Compact Market Sentiment line + tap hint
            Text(
                text = "Sentimento: ${sentiment.summary}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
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
            text = "Casa: ${raw.equipaCasa}  vs  Fora: ${raw.equipaFora}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val topSafe = match.markets
            .filter { it.market != MarketType.DRAW }
            .sortedByDescending { it.trueProbability }
            .take(2)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            topSafe.forEach { eval ->
                HourlyMetricBox(
                    label = eval.market.displayName,
                    value = "${QuantFormatters.percent(eval.trueProbability)} • @${QuantFormatters.odd(eval.odd)}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Top 3 Exact Scores (Resultados Corretos Betclic)
        val topScores = match.topScorelines.take(3)
        if (topScores.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Res. Exato:",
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
            text = "Casa: ${raw.equipaCasa}  vs  Fora: ${raw.equipaFora}",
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
                    label = "Ultra-Seguro (−1.5σ)",
                    value = "Mais ${String.format(Locale.US, "%.1f", ultraSafe.numericLine)} • ${QuantFormatters.percent(ultraSafe.trueProbability)}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
            if (safe1Sd != null) {
                HourlyMetricBox(
                    label = "Seguro (−1.0σ)",
                    value = "Mais ${String.format(Locale.US, "%.1f", safe1Sd.numericLine)} • ${QuantFormatters.percent(safe1Sd.trueProbability)}",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(
            text = String.format(
                Locale.US,
                "Projeção: %.1f pts (σ = %.1f) • Linha casa: %.1f • Vencedor Casa: %.0f%%",
                match.projectedCombinedTotal,
                match.totalStdDev,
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
                    label = "Mais Provável",
                    value = "${winnerMarket.lineLabel} • ${QuantFormatters.percent(winnerMarket.trueProbability)}",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
            if (winSetMarket != null) {
                HourlyMetricBox(
                    label = "Segurança (≥1 Set)",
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
                text = "Set mais provável: $winnerShort ${topSetScore.scoreLabel} (${QuantFormatters.percent(topSetScore.probability)}) • Piso: ${raw.superficie.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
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

private fun extractShortHourLabel(kickoffWet: String): String {
    val trimmed = kickoffWet.trim()
    val tokens = trimmed.split(" ")
    if (tokens.size >= 2 && tokens[1].contains(":")) {
        return "${tokens[0]} ${tokens[1]}"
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
            val input = if (pattern == "dd/MM HH:mm") cleaned else cleaned
            val d = fmt.parse(input)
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
