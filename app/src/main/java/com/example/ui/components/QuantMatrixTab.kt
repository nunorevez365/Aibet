package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.quant.AdaptiveQuantCalibrator
import com.example.quant.MarketEvaluation
import com.example.quant.MatchQuantAnalysis
import com.example.quant.ProTipsterEngine
import com.example.quant.QuantEngine
import com.example.quant.SportMode
import com.example.quant.TrackedLegRecord
import com.example.ui.AnalysisUiState
import com.example.ui.BetUiState
import com.example.ui.QuantFormatters
import com.example.ui.loc
import com.example.ui.theme.MonoFontFamily
import com.example.ui.tr

@Composable
fun QuantMatrixTab(
    uiState: BetUiState,
    onSelectSport: (SportMode) -> Unit,
    onSelectMatch: (Int) -> Unit,
    onSelectBasketballMatch: (Int) -> Unit,
    onSelectTennisMatch: (Int) -> Unit,
    onSelectProSportMatch: (SportMode, Int) -> Unit = { _, _ -> },
    onToggleFullMatrix: () -> Unit,
    onUpdateMatchOdds: (String, Double, Double, Double, Double, Double, Double) -> Unit,
    onUpdateFootballLiveScore: (String, Int, Int, Int, Boolean) -> Unit = { _, _, _, _, _ -> },
    onClearFootballLiveScore: (String) -> Unit = {},
    onUpdateBasketballOdds: (String, Double, Double, Double, Double, Double, Double, Double, Double, Double, Double, Double) -> Unit,
    onUpdateTennisOdds: (String, Double, Double, Double, Double, Double, Double, Double, Double, Double, Double, Double, Double, Double) -> Unit,
    onUpdateProSportOdds: (SportMode, String, Double, Double, Double, Double, Double, Double, Double, Double) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onCalibrateMatchAi: (SportMode, String) -> Unit = { _, _ -> },
    onToggleLiveAutoRefresh: () -> Unit = {},
    onPulseLiveNow: () -> Unit = {},
    onToggleWatchMatch: (SportMode, String, String) -> Unit = { _, _, _ -> },
    onNavigateToAnalyze: () -> Unit
) {
    if (uiState.sportMode == SportMode.BASKETBALL) {
        BasketballMatrixContent(
            uiState = uiState,
            onSelectSport = onSelectSport,
            onSelectMatch = onSelectBasketballMatch,
            onUpdateLinesAndOdds = onUpdateBasketballOdds,
            onCalibrateMatchAi = { matchId -> onCalibrateMatchAi(SportMode.BASKETBALL, matchId) },
            onToggleLiveAutoRefresh = onToggleLiveAutoRefresh,
            onPulseLiveNow = onPulseLiveNow,
            onToggleWatchMatch = onToggleWatchMatch,
            onNavigateToAnalyze = onNavigateToAnalyze
        )
        return
    }
    if (uiState.sportMode == SportMode.TENNIS) {
        TennisMatrixContent(
            uiState = uiState,
            onSelectSport = onSelectSport,
            onSelectMatch = onSelectTennisMatch,
            onUpdateLinesAndOdds = onUpdateTennisOdds,
            onCalibrateMatchAi = { matchId -> onCalibrateMatchAi(SportMode.TENNIS, matchId) },
            onToggleLiveAutoRefresh = onToggleLiveAutoRefresh,
            onPulseLiveNow = onPulseLiveNow,
            onToggleWatchMatch = onToggleWatchMatch,
            onNavigateToAnalyze = onNavigateToAnalyze
        )
        return
    }
    if (uiState.sportMode.isExtraProSport) {
        ProSportMatrixContent(
            uiState = uiState,
            sport = uiState.sportMode,
            onSelectSport = onSelectSport,
            onSelectMatch = onSelectProSportMatch,
            onUpdateLinesAndOdds = onUpdateProSportOdds,
            onCalibrateMatchAi = onCalibrateMatchAi,
            onToggleLiveAutoRefresh = onToggleLiveAutoRefresh,
            onPulseLiveNow = onPulseLiveNow,
            onToggleWatchMatch = onToggleWatchMatch,
            onNavigateToAnalyze = onNavigateToAnalyze
        )
        return
    }

    val successState = uiState.analysisState as? AnalysisUiState.Success
    if (successState == null || successState.bundle.matches.isEmpty()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "matrix_sport_toggle_empty") {
                SportModeSelectorRow(sportMode = uiState.sportMode, onSelectSport = onSelectSport)
            }
            item(key = "matrix_empty_state") {
                EmptyMatrixState(onNavigateToAnalyze = onNavigateToAnalyze)
            }
        }
        return
    }

    val matches = successState.bundle.matches
    val idIndex = uiState.selectedMatchId?.let { targetId ->
        matches.indexOfFirst { it.rawMatch.id == targetId }
    } ?: -1
    val safeIndex = if (idIndex >= 0) idIndex else uiState.selectedMatchIndex.coerceIn(0, matches.lastIndex)
    val selectedMatch = matches[safeIndex]
    var showOddsDialog by remember(selectedMatch.rawMatch.id) { mutableStateOf(false) }
    val chipRowState = rememberLazyListState()
    val matrixListState = rememberLazyListState()

    LaunchedEffect(safeIndex, matches.size) {
        if (matches.isNotEmpty()) {
            chipRowState.animateScrollToItem(safeIndex)
        }
    }
    LaunchedEffect(selectedMatch.rawMatch.id) {
        matrixListState.scrollToItem(0)
    }

    if (showOddsDialog) {
        EditBetclicOddsDialog(
            match = selectedMatch,
            onDismiss = { showOddsDialog = false },
            onConfirm = { o1, oX, o2, o25, u35, btts ->
                onUpdateMatchOdds(selectedMatch.rawMatch.id, o1, oX, o2, o25, u35, btts)
                showOddsDialog = false
            }
        )
    }

    LazyColumn(
        state = matrixListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "matrix_sport_toggle") {
            SportModeSelectorRow(sportMode = uiState.sportMode, onSelectSport = onSelectSport)
        }

        item(key = "match_selector") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Matriz Quantitativa", "Quantitative Matrix"),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tr(
                                "Jogo ${safeIndex + 1} de ${matches.size} • toca num jogo para alternar",
                                "Match ${safeIndex + 1} of ${matches.size} • tap a match to switch"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (safeIndex > 0) onSelectMatch(safeIndex - 1) },
                            enabled = safeIndex > 0,
                            modifier = Modifier.testTag("football_prev_match")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = tr("Jogo anterior", "Previous match")
                            )
                        }
                        IconButton(
                            onClick = { if (safeIndex < matches.lastIndex) onSelectMatch(safeIndex + 1) },
                            enabled = safeIndex < matches.lastIndex,
                            modifier = Modifier.testTag("football_next_match")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = tr("Próximo jogo", "Next match")
                            )
                        }
                    }
                }
                LazyRow(
                    state = chipRowState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(matches) { index, match ->
                        val isSelected = index == safeIndex
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectMatch(index) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("matrix_match_chip_$index"),
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            label = {
                                Text(
                                    text = "${index + 1}. ${match.rawMatch.equipaCasa} vs ${match.rawMatch.equipaFora}",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.secondary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.secondary
                            )
                        )
                    }
                }
            }
        }

        if (selectedMatch.rawMatch.isLive) {
            item(key = "match_live_turbo_${selectedMatch.rawMatch.id}") {
                LiveTurboControlBar(
                    isAutoRefreshEnabled = uiState.liveAutoRefreshEnabled,
                    isPulsing = uiState.isLivePulsing,
                    lastUpdatedLabel = uiState.allTodaySlate.lastUpdatedLabel,
                    onToggleAutoRefresh = onToggleLiveAutoRefresh,
                    onPulseNow = onPulseLiveNow
                )
            }
        }

        val showManualLiveSync = selectedMatch.rawMatch.isLive ||
            (selectedMatch.rawMatch.kickoffMillis > 0L &&
                System.currentTimeMillis() >= selectedMatch.rawMatch.kickoffMillis - 120_000L)
        if (showManualLiveSync) {
            item(key = "match_manual_live_sync_${selectedMatch.rawMatch.id}") {
                ManualBetclicLiveScoreCard(
                    match = selectedMatch,
                    onApplyScore = { h, a, min, isHt ->
                        onUpdateFootballLiveScore(selectedMatch.rawMatch.id, h, a, min, isHt)
                    },
                    onResetAuto = { onClearFootballLiveScore(selectedMatch.rawMatch.id) }
                )
            }
        }

        item(key = "match_watch_pill_${selectedMatch.rawMatch.id}") {
            val isWatched = ProTipsterEngine.watchKey(SportMode.FOOTBALL, selectedMatch.rawMatch.id) in uiState.watchedMatchKeys
            WatchMatchActionPill(
                isWatched = isWatched,
                onClick = {
                    onToggleWatchMatch(
                        SportMode.FOOTBALL,
                        selectedMatch.rawMatch.id,
                        "${selectedMatch.rawMatch.equipaCasa} vs ${selectedMatch.rawMatch.equipaFora}"
                    )
                },
                testTag = "football_matrix_watch_pill"
            )
        }

        item(key = "match_intel_${selectedMatch.rawMatch.id}") {
            MatchIntelCard(match = selectedMatch)
        }

        item(key = "match_calibrate_ai_${selectedMatch.rawMatch.id}") {
            SingleMatchAiCalibrateButton(
                isCalibrating = uiState.calibratingMatchId == selectedMatch.rawMatch.id,
                onClick = { onCalibrateMatchAi(SportMode.FOOTBALL, selectedMatch.rawMatch.id) }
            )
        }

        item(key = "match_pro_tipster_${selectedMatch.rawMatch.id}") {
            val proTriple = remember(selectedMatch) {
                val half = ProTipsterEngine.computeFootballHalfTimeProfile(selectedMatch)
                val live = ProTipsterEngine.computeLiveFootballTelemetry(selectedMatch, half)
                val insight = ProTipsterEngine.evaluateFootballTipster(selectedMatch, half, live)
                Triple(half, live, insight)
            }
            val teamGoalsProfile = remember(selectedMatch, proTriple) {
                ProTipsterEngine.computeFootballTeamGoalsProfile(
                    analysis = selectedMatch,
                    halfProfile = proTriple.first,
                    live = proTriple.second
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ProTipsterRadarCard(
                    insight = proTriple.third,
                    bankrollAmount = uiState.budgetAmount,
                    stakeMode = uiState.stakeMode,
                    whatsAppDraft = WhatsAppTipDraft(
                        sport = SportMode.FOOTBALL,
                        matchId = selectedMatch.rawMatch.id,
                        competition = selectedMatch.rawMatch.competicao,
                        matchTitle = "${selectedMatch.rawMatch.equipaCasa} vs ${selectedMatch.rawMatch.equipaFora}",
                        selectionLabel = proTriple.third.primaryPickLabel,
                        odd = proTriple.third.primaryPickOdd,
                        probability = proTriple.third.primaryPickProb,
                        isLive = selectedMatch.rawMatch.isLive,
                        liveScoreOrTime = if (selectedMatch.rawMatch.isLive) {
                            "LIVE ${selectedMatch.rawMatch.liveScoreText}".trim()
                        } else {
                            selectedMatch.rawMatch.dataHoraWet
                        },
                        stake = 0.0,
                        recommendedUnits = proTriple.third.recommendedUnits,
                        gradeLabel = "${proTriple.third.grade.badge} (${proTriple.third.grade.label})"
                    )
                )
                FootballHalfTimeAnalysisCard(
                    halfProfile = proTriple.first,
                    liveTelemetry = proTriple.second,
                    rawMatch = selectedMatch.rawMatch
                )
                FootballTeamGoalsLiveCard(
                    profile = teamGoalsProfile,
                    rawMatch = selectedMatch.rawMatch
                )
                FootballBookieLineCheckerCard(
                    analysis = selectedMatch,
                    halfProfile = proTriple.first,
                    live = proTriple.second
                )
            }
        }

        item(key = "dixon_coles_matrix_${selectedMatch.rawMatch.id}") {
            DixonColesHeatmapCard(
                match = selectedMatch,
                showFull12x12 = uiState.showFull12x12Matrix,
                onToggleFullMatrix = onToggleFullMatrix
            )
        }

        item(key = "market_valuation_${selectedMatch.rawMatch.id}") {
            MarketValuationTableCard(
                match = selectedMatch,
                markets = selectedMatch.markets,
                valueOddsMarkets = selectedMatch.valueOddsMarkets,
                onEditOddsClick = { showOddsDialog = true }
            )
        }
    }
}

@Composable
private fun ManualBetclicLiveScoreCard(
    match: MatchQuantAnalysis,
    onApplyScore: (Int, Int, Int, Boolean) -> Unit,
    onResetAuto: () -> Unit
) {
    val raw = match.rawMatch
    val parsedScore = remember(raw.id, raw.liveScoreText, raw.isKickoffElapsedNoFeed) {
        if (raw.isKickoffElapsedNoFeed) {
            0 to 0
        } else {
            val m = Regex("(\\d+)\\s*-\\s*(\\d+)").find(raw.liveScoreText)
            val h = m?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 15) ?: 0
            val a = m?.groupValues?.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 15) ?: 0
            h to a
        }
    }
    val parsedMinAndHt = remember(raw.id, raw.liveScoreText, raw.kickoffMillis) {
        val upper = raw.liveScoreText.uppercase()
        val isHt = upper.contains("HT") || upper.contains("INT")
        val minMatch = Regex("(\\d{1,3})\\s*['+]").find(raw.liveScoreText)
        val parsedMin = minMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        val fallbackMin = if (raw.kickoffMillis > 0L) {
            val elapsed = ((System.currentTimeMillis() - raw.kickoffMillis) / 60_000L).toInt()
            when {
                elapsed <= 45 -> elapsed.coerceIn(1, 45)
                elapsed in 46..60 -> 45
                else -> (elapsed - 15).coerceIn(46, 90)
            }
        } else {
            35
        }
        (parsedMin ?: fallbackMin) to isHt
    }

    var homeGoals by remember(raw.id, raw.liveScoreText) { mutableStateOf(parsedScore.first) }
    var awayGoals by remember(raw.id, raw.liveScoreText) { mutableStateOf(parsedScore.second) }
    var minute by remember(raw.id, raw.liveScoreText) { mutableStateOf(parsedMinAndHt.first) }
    var isHalfTime by remember(raw.id, raw.liveScoreText) { mutableStateOf(parsedMinAndHt.second) }

    val highlightAmber = raw.isKickoffElapsedNoFeed
    val borderColor = if (highlightAmber) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val badgeColor = if (highlightAmber) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("manual_betclic_live_score_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(if (highlightAmber) 1.5.dp else 1.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        imageVector = Icons.Filled.Speed,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (highlightAmber) {
                            tr("Sem placar Live • Sincronizar Manual", "No Live Score • Manual Sync")
                        } else {
                            tr("Ajustar Placar Live", "Adjust Live Score")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onResetAuto,
                    modifier = Modifier.testTag("manual_live_reset_auto")
                ) {
                    Text(
                        text = "Auto Sync",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Text(
                text = if (highlightAmber) {
                    tr(
                        "Este jogo já começou mas o marcador automático está indisponível. Introduz o resultado e minuto atuais para recalcular ao segundo.",
                        "This match has started but the automatic scoreboard is unavailable. Enter the current score and minute to recalculate instantly."
                    )
                } else {
                    tr(
                        "Se o placar ao vivo estiver adiantado (ex.: golo acabado de marcar), ajusta aqui o resultado e minuto para recalcular as previsões.",
                        "If the live score is ahead (e.g., a goal just scored), adjust the score and minute here to recalculate predictions."
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScoreStepperPill(
                    label = raw.equipaCasa.take(11),
                    valueText = "$homeGoals",
                    onDecrement = { if (homeGoals > 0) homeGoals -= 1 },
                    onIncrement = { if (homeGoals < 15) homeGoals += 1 },
                    tagPrefix = "live_home_goals",
                    modifier = Modifier.weight(1f)
                )
                ScoreStepperPill(
                    label = raw.equipaFora.take(11),
                    valueText = "$awayGoals",
                    onDecrement = { if (awayGoals > 0) awayGoals -= 1 },
                    onIncrement = { if (awayGoals < 15) awayGoals += 1 },
                    tagPrefix = "live_away_goals",
                    modifier = Modifier.weight(1f)
                )
                ScoreStepperPill(
                    label = tr("Minuto", "Minute"),
                    valueText = if (isHalfTime) "HT" else "${minute}'",
                    onDecrement = {
                        isHalfTime = false
                        minute = (minute - 5).coerceAtLeast(1)
                    },
                    onIncrement = {
                        isHalfTime = false
                        minute = (minute + 5).coerceAtMost(95)
                    },
                    tagPrefix = "live_minute",
                    modifier = Modifier.weight(1f)
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val quickPresets = listOf(
                    Triple("15'", 15, false),
                    Triple("30'", 30, false),
                    Triple("HT", 45, true),
                    Triple("60'", 60, false),
                    Triple("75'", 75, false)
                )
                itemsIndexed(quickPresets) { _, (lbl, mVal, htFlag) ->
                    val active = if (htFlag) isHalfTime else (!isHalfTime && minute == mVal)
                    FilterChip(
                        selected = active,
                        onClick = {
                            minute = mVal
                            isHalfTime = htFlag
                        },
                        label = {
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            Button(
                onClick = { onApplyScore(homeGoals, awayGoals, minute, isHalfTime) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("apply_manual_betclic_score_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                val preview = if (isHalfTime) "$homeGoals-$awayGoals (HT)" else "$homeGoals-$awayGoals (${minute}')"
                Text(
                    text = tr("Aplicar $preview e Recalcular Live", "Apply $preview & Recalculate Live"),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ScoreStepperPill(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(
                    onClick = onDecrement,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("${tagPrefix}_dec")
                ) {
                    Text(text = "−", fontWeight = FontWeight.ExtraBold)
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
                TextButton(
                    onClick = onIncrement,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("${tagPrefix}_inc")
                ) {
                    Text(text = "+", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun EmptyMatrixState(onNavigateToAnalyze: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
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
                    imageVector = Icons.Filled.GridOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = tr("Matriz Sem Dados", "No Matrix Data Yet"),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = tr(
                        "Executa primeiro uma análise no separador Boletins ou escolhe um jogo em Todos para ver a matriz completa.",
                        "Run an analysis in the Slips tab first or tap any match in All to open its full matrix."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onNavigateToAnalyze,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("empty_matrix_go_boletins")
                ) {
                    Text(text = tr("Boletins", "Slips"))
                }
            }
        }
    }
}

@Composable
private fun MatchIntelCard(match: MatchQuantAnalysis) {
    val raw = match.rawMatch
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = loc(raw.competicao),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (raw.isLive && raw.liveScoreText.isNotBlank()) {
                        tr("AO VIVO • ${raw.liveScoreText}", "LIVE • ${raw.liveScoreText}")
                    } else {
                        raw.dataHoraWet
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (raw.isLive) FontWeight.Bold else FontWeight.Normal,
                    color = if (raw.isLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tr("Casa: ${raw.equipaCasa}", "Home: ${raw.equipaCasa}"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = tr("Fora: ${raw.equipaFora}", "Away: ${raw.equipaFora}"),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            MarketSentimentBanner(sentiment = match.sentiment)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IntelStatBox(
                    title = tr("Índice Casa", "Home Index"),
                    value = QuantFormatters.xg(match.adjustedLambdaHome),
                    sub = tr("Ataque ${QuantFormatters.xg(raw.xgCasaEstimado)}", "Attack ${QuantFormatters.xg(raw.xgCasaEstimado)}"),
                    modifier = Modifier.weight(1f)
                )
                IntelStatBox(
                    title = tr("Índice Fora", "Away Index"),
                    value = QuantFormatters.xg(match.adjustedLambdaAway),
                    sub = tr("Ataque ${QuantFormatters.xg(raw.xgForaEstimado)}", "Attack ${QuantFormatters.xg(raw.xgForaEstimado)}"),
                    modifier = Modifier.weight(1f)
                )
                IntelStatBox(
                    title = tr("Força Relativa", "Rel. Strength"),
                    value = String.format(java.util.Locale.US, "%+.0f", match.eloDiffWithHomeAdvantage),
                    sub = tr("Prob. Casa ${QuantFormatters.percent(match.eloExpectedHomeScore)}", "Home Prob. ${QuantFormatters.percent(match.eloExpectedHomeScore)}"),
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MedicalServices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = tr("Lesões, Castigos & Notícias", "Injuries, Suspensions & News"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = loc(raw.lesoesChave),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IntelStatBox(
    title: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DixonColesHeatmapCard(
    match: MatchQuantAnalysis,
    showFull12x12: Boolean,
    onToggleFullMatrix: () -> Unit
) {
    val gridSize = if (showFull12x12) QuantEngine.MATRIX_SIZE else 6
    val maxProb = match.scoreMatrix12x12
        .flatten()
        .maxOrNull()
        ?.coerceAtLeast(0.01) ?: 0.15

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = tr("Matriz de Resultados Prováveis", "Probable Scorelines Matrix"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = tr(
                            "Distribuição de Placares BetQuant AI (Linhas: Casa, Colunas: Fora)",
                            "BetQuant AI Score Distribution (Rows: Home, Columns: Away)"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onToggleFullMatrix,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("toggle_matrix_size_button")
                ) {
                    Text(
                        text = if (showFull12x12) tr("Vista Compacta", "Compact View") else tr("Ver Matriz Completa", "View Full Matrix"),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Top 6 Most Probable Exact Scorelines (Resultados Corretos Betclic + Cobertura Top-3)
            val whatsAppPublisher = LocalWhatsAppTipPublisher.current
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr(
                            "Resultados Certos • Top ${match.topScorelines.size} (toca p/ WhatsApp)",
                            "Exact Scores • Top ${match.topScorelines.size} (tap for WhatsApp)"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (match.exactScoreTop3CoverageProb > 0.0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "Top-3: ${QuantFormatters.percent(match.exactScoreTop3CoverageProb)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(match.topScorelines) { rank, score ->
                        val isTopPick = rank == 0
                        val raw = match.rawMatch
                        val scoreLabel = "Resultado Certo ${score.homeGoals}-${score.awayGoals}"
                        Surface(
                            onClick = {
                                whatsAppPublisher?.invoke(
                                    WhatsAppTipDraft(
                                        sport = SportMode.FOOTBALL,
                                        matchId = raw.id,
                                        competition = raw.competicao,
                                        matchTitle = "${raw.equipaCasa} vs ${raw.equipaFora}",
                                        selectionLabel = scoreLabel,
                                        odd = score.fairBetclicOdd,
                                        fairMinOdd = score.fairBetclicOdd,
                                        probability = score.probability,
                                        isLive = raw.isLive,
                                        liveScoreOrTime = if (raw.isLive) "LIVE ${raw.liveScoreText}".trim() else raw.dataHoraWet,
                                        stake = 0.0,
                                        trackedLegs = listOf(
                                            TrackedLegRecord(
                                                sport = SportMode.FOOTBALL.name,
                                                matchId = raw.id,
                                                competition = raw.competicao,
                                                homeTeam = raw.equipaCasa,
                                                awayTeam = raw.equipaFora,
                                                marketCode = "EXACT_${score.homeGoals}_${score.awayGoals}",
                                                marketLabel = scoreLabel,
                                                odd = score.fairBetclicOdd,
                                                predictedProb = score.probability,
                                                kickoffIsoDate = raw.dataHoraWet.take(10),
                                                marketFamily = "EXACT_SCORE"
                                            )
                                        )
                                    )
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("matrix_exact_score_${score.homeGoals}_${score.awayGoals}"),
                            shape = RoundedCornerShape(8.dp),
                            color = if (isTopPick) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                width = if (isTopPick) 1.5.dp else 1.dp,
                                color = if (isTopPick) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (isTopPick) "#1 • ${score.homeGoals} - ${score.awayGoals}" else "${score.homeGoals} - ${score.awayGoals}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isTopPick) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (whatsAppPublisher != null) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = tr("Copiar / WhatsApp", "Copy / WhatsApp"),
                                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${QuantFormatters.percent(score.probability)} • @${QuantFormatters.odd(score.fairBetclicOdd)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Heatmap Matrix Grid
            val hScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(hScroll),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Header row (away goals)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier.size(width = 36.dp, height = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tr("C\\F", "H\\A"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    for (a in 0 until gridSize) {
                        Box(
                            modifier = Modifier.size(width = 48.dp, height = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = a.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                // Data rows (home goals)
                for (h in 0 until gridSize) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(width = 36.dp, height = 34.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = h.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        for (a in 0 until gridSize) {
                            val p = match.scoreMatrix12x12[h][a]
                            val intensity = (p / maxProb).toFloat().coerceIn(0f, 1f)
                            val cellColor = when {
                                h > a -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f + intensity * 0.58f)
                                h == a -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f + intensity * 0.55f)
                                else -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f + intensity * 0.58f)
                            }
                            Box(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 34.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cellColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (p >= 0.001) String.format(java.util.Locale.US, "%.1f", p * 100.0) else "·",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (intensity > 0.55f) FontWeight.Bold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketValuationTableCard(
    match: MatchQuantAnalysis,
    markets: List<MarketEvaluation>,
    valueOddsMarkets: List<MarketEvaluation> = emptyList(),
    onEditOddsClick: () -> Unit
) {
    val whatsAppPublisher = LocalWhatsAppTipPublisher.current
    val raw = match.rawMatch

    fun shareFootballMarket(eval: MarketEvaluation) {
        whatsAppPublisher?.invoke(
            WhatsAppTipDraft(
                sport = SportMode.FOOTBALL,
                matchId = raw.id,
                competition = raw.competicao,
                matchTitle = "${raw.equipaCasa} vs ${raw.equipaFora}",
                selectionLabel = eval.effectiveDisplayName,
                odd = eval.odd,
                fairMinOdd = (1.0 / eval.trueProbability.coerceIn(0.05, 0.99)).coerceIn(1.02, 50.0),
                probability = eval.trueProbability,
                isLive = raw.isLive,
                liveScoreOrTime = if (raw.isLive) "LIVE ${raw.liveScoreText}".trim() else raw.dataHoraWet,
                stake = 0.0,
                trackedLegs = listOf(
                    TrackedLegRecord(
                        sport = SportMode.FOOTBALL.name,
                        matchId = raw.id,
                        competition = raw.competicao,
                        homeTeam = raw.equipaCasa,
                        awayTeam = raw.equipaFora,
                        marketCode = eval.market.name,
                        marketLabel = eval.effectiveDisplayName,
                        odd = eval.odd,
                        predictedProb = eval.trueProbability,
                        kickoffIsoDate = raw.dataHoraWet.take(10),
                        marketFamily = AdaptiveQuantCalibrator.classifyFootballMarketFamily(eval.market.name)
                    )
                )
            )
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Odds de Valor (+EV) & Gestão", "Value Odds (+EV) & Sizing"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (whatsAppPublisher != null) {
                            Text(
                                text = tr(
                                    "Toca em qualquer valor ou mercado para copiar/WhatsApp com o teu risco.",
                                    "Tap any value chip or market row to copy/WhatsApp using your risk."
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (valueOddsMarkets.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tr("Odds de Valor Detetadas (${valueOddsMarkets.size}) • Toca p/ WhatsApp:", "Value Odds Detected (${valueOddsMarkets.size}) • Tap for WhatsApp:"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(valueOddsMarkets) { idx, ev ->
                                    Surface(
                                        onClick = { shareFootballMarket(ev) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("matrix_value_chip_$idx"),
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                Text(
                                                    text = "${loc(ev.effectiveCode)} • @${QuantFormatters.odd(ev.odd)}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Text(
                                                    text = "${loc(ev.valueOddBadge ?: "+EV")} • Edge ${QuantFormatters.signedPercentFraction(ev.edge)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = MonoFontFamily,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                            if (whatsAppPublisher != null) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                                    contentDescription = tr("Publicar Tip no WhatsApp", "Publish Tip to WhatsApp"),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onEditOddsClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("edit_betclic_odds_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tr("Ajustar Odds Betclic.pt", "Adjust Betclic Odds"),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Column headers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(tr("Mercado", "Market"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.25f))
                Text(tr("Odd", "Odd"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.weight(0.70f))
                Text(tr("Real/Casa", "Real/Book"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.20f))
                Text("Edge", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.weight(0.90f))
                Text("Stake", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.weight(0.80f))
                if (whatsAppPublisher != null) {
                    Spacer(modifier = Modifier.width(22.dp))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            markets.forEach { eval ->
                val isPositive = eval.edge > 0.0
                val rowBg = if (isPositive) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                }
                Surface(
                    onClick = { shareFootballMarket(eval) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("matrix_market_row_${eval.market.name}"),
                    shape = RoundedCornerShape(8.dp),
                    color = rowBg
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = loc(eval.effectiveCode),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = QuantFormatters.odd(eval.odd),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(0.70f)
                        )
                        Text(
                            text = "${QuantFormatters.percent(eval.trueProbability)}/${QuantFormatters.percent(eval.impliedProbability)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(1.20f)
                        )
                        Text(
                            text = QuantFormatters.signedPercentFraction(eval.edge),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(0.90f)
                        )
                        Text(
                            text = if (eval.quarterKellyFraction > 0.0) {
                                QuantFormatters.percent(eval.quarterKellyFraction)
                            } else {
                                "0.0%"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (eval.quarterKellyFraction > 0.0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(0.80f)
                        )
                        if (whatsAppPublisher != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = tr("Copiar / WhatsApp", "Copy / WhatsApp"),
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
