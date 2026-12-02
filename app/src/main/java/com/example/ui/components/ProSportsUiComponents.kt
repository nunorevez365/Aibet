package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsBaseball
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsHockey
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material.icons.filled.Timer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.quant.AdaptiveQuantCalibrator
import com.example.quant.BetclicLiveAlternative
import com.example.quant.BookieLineVerdict
import com.example.quant.LivePeriodStatus
import com.example.quant.ProSportAnalysisBundle
import com.example.quant.TrackedLegRecord
import com.example.quant.ProSportCheckerScope
import com.example.quant.ProSportLiveTelemetry
import com.example.quant.ProSportMarketEvaluation
import com.example.quant.ProSportMatchAnalysis
import com.example.quant.ProSportQuantEngine
import com.example.quant.ProSportSlip
import com.example.quant.SportMode
import com.example.quant.StakeMode
import com.example.ui.BetUiState
import com.example.ui.LocalAppStrings
import com.example.ui.ProSportUiState
import com.example.ui.QuantFormatters
import com.example.ui.loc
import com.example.ui.localizedSportLabel
import com.example.ui.localizedSportShortLabel
import com.example.ui.tr
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

fun proSportIcon(sport: SportMode): ImageVector = when (sport) {
    SportMode.HOCKEY -> Icons.Filled.SportsHockey
    SportMode.AMERICAN_FOOTBALL -> Icons.Filled.SportsFootball
    SportMode.BASEBALL -> Icons.Filled.SportsBaseball
    SportMode.MMA -> Icons.Filled.SportsMma
    else -> Icons.Filled.SportsHockey
}

@Composable
fun proSportAccentColor(sport: SportMode): Color = when (sport) {
    SportMode.HOCKEY -> MaterialTheme.colorScheme.secondary
    SportMode.AMERICAN_FOOTBALL -> MaterialTheme.colorScheme.tertiary
    SportMode.BASEBALL -> MaterialTheme.colorScheme.primary
    SportMode.MMA -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.primary
}

@Composable
fun proSportContainerColor(sport: SportMode): Color = when (sport) {
    SportMode.HOCKEY -> MaterialTheme.colorScheme.secondaryContainer
    SportMode.AMERICAN_FOOTBALL -> MaterialTheme.colorScheme.tertiaryContainer
    SportMode.BASEBALL -> MaterialTheme.colorScheme.primaryContainer
    SportMode.MMA -> MaterialTheme.colorScheme.errorContainer
    else -> MaterialTheme.colorScheme.primaryContainer
}

@Composable
fun ProSportSlipCard(
    slip: ProSportSlip,
    accentColor: Color,
    accentContainer: Color,
    isSaved: Boolean,
    showLeverageToggle: Boolean = false,
    isFullLeverage: Boolean = false,
    onToggleLeverage: (Boolean) -> Unit = {},
    onSave: () -> Unit,
    onOpenMatchById: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pro_slip_card_${slip.sport.name.lowercase()}_${slip.type.code.lowercase()}"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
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
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accentContainer
                ) {
                    val appLang = LocalAppStrings.current.language
                    Text(
                        text = "${localizedSportShortLabel(slip.sport, appLang)} • ${loc(slip.type.badge)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = "Odd @ ${QuantFormatters.odd(slip.combinedOdd)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = loc(slip.title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = loc(slip.subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (showLeverageToggle) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isFullLeverage,
                        onClick = { onToggleLeverage(false) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("pro_slip3_base"),
                        label = {
                            Text(
                                text = tr("Base (3 Jogos)", "Base (3 Picks)"),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentContainer,
                            selectedLabelColor = accentColor
                        )
                    )
                    FilterChip(
                        selected = isFullLeverage,
                        onClick = { onToggleLeverage(true) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("pro_slip3_full"),
                        label = {
                            Text(
                                text = tr("Máxima (4–5)", "Max (4–5)"),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentContainer,
                            selectedLabelColor = accentColor
                        )
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (slip.selections.isEmpty()) {
                Text(
                    text = tr(
                        "Sem jogos suficientes com edge válido para este boletim no ciclo atual.",
                        "Not enough matches with valid edge for this slip in the current cycle."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    slip.selections.forEach { leg ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onOpenMatchById(leg.matchId) },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = leg.matchLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${loc(leg.competition)} • ${leg.kickoffWet}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = loc(leg.lineLabel),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = accentColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "P=${QuantFormatters.percent(leg.trueProbability)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = QuantFormatters.odd(leg.odd),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = "Edge ${QuantFormatters.signedPercentFraction(leg.edge)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (leg.edge >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                BetclicLegFinderStrip(
                                    sport = slip.sport,
                                    matchLabel = leg.matchLabel,
                                    competition = leg.competition,
                                    kickoffWet = leg.kickoffWet,
                                    marketLabel = leg.lineLabel
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProSportKpiTile("Stake", QuantFormatters.euro(slip.stake), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                ProSportKpiTile(
                    label = if (slip.stakeMode == StakeMode.FREEBET) tr("Lucro Líquido", "Net Profit") else tr("Retorno Bruto", "Gross Return"),
                    value = QuantFormatters.euro(slip.potentialGrossReturn),
                    accent = accentColor,
                    modifier = Modifier.weight(1f)
                )
                ProSportKpiTile(
                    label = tr("EV Estimado", "Est. EV"),
                    value = QuantFormatters.signedEuro(slip.expectedValue),
                    accent = if (slip.expectedValue >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }

            BetclicTicketFooterActions(
                title = "${localizedSportLabel(slip.sport, LocalAppStrings.current.language)} • ${loc(slip.title)}",
                combinedOdd = slip.combinedOdd,
                combinedTrueProb = slip.combinedTrueProb,
                edgePercent = slip.edgePercent,
                stake = slip.stake,
                legSummaries = slip.selections.map {
                    "${it.matchLabel} [${loc(it.competition)} • ${it.kickoffWet}] → ${loc(it.lineLabel)} (@${QuantFormatters.odd(it.odd)})"
                },
                accentColor = accentColor,
                isSaved = isSaved,
                saveEnabled = slip.selections.isNotEmpty(),
                saveTestTag = "save_pro_slip_${slip.sport.name.lowercase()}_${slip.type.code.lowercase()}",
                copyTestTag = "copy_pro_slip_${slip.sport.name.lowercase()}_${slip.type.code.lowercase()}",
                onSave = onSave
            )
        }
    }
}

@Composable
private fun ProSportKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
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
                style = MaterialTheme.typography.titleMedium,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ProSportMatrixContent(
    uiState: BetUiState,
    sport: SportMode,
    onSelectSport: (SportMode) -> Unit,
    onSelectMatch: (SportMode, Int) -> Unit,
    onUpdateLinesAndOdds: (SportMode, String, Double, Double, Double, Double, Double, Double, Double, Double) -> Unit,
    onCalibrateMatchAi: (SportMode, String) -> Unit = { _, _ -> },
    onToggleLiveAutoRefresh: () -> Unit = {},
    onPulseLiveNow: () -> Unit = {},
    onToggleWatchMatch: (SportMode, String, String) -> Unit = { _, _, _ -> },
    onNavigateToAnalyze: () -> Unit
) {
    val accent = proSportAccentColor(sport)
    val accentContainer = proSportContainerColor(sport)
    val successState = uiState.proSportStates[sport] as? ProSportUiState.Success

    if (successState == null || successState.bundle.matches.isEmpty()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "pro_sport_switch_empty") {
                SportModeSelectorRow(sportMode = uiState.sportMode, onSelectSport = onSelectSport)
            }
            item(key = "pro_empty_card_${sport.name}") {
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
                            imageVector = proSportIcon(sport),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(44.dp)
                        )
                        val sportName = localizedSportLabel(sport, LocalAppStrings.current.language)
                        Text(
                            text = "${tr("Matriz Quant", "Quant Matrix")} • $sportName",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = tr(
                                "Executa a análise de $sportName no separador Boletins ou toca num jogo no separador Todos para abrir a matriz completa, períodos ao vivo e verificador Betclic.",
                                "Run the $sportName analysis in the Slips tab or tap a match in the All tab to open the full matrix, live periods, and Betclic checker."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onNavigateToAnalyze,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("empty_pro_matrix_go_boletins_${sport.name.lowercase()}")
                        ) {
                            Text(text = LocalAppStrings.current.tabSlips)
                        }
                    }
                }
            }
        }
        return
    }

    val matches = successState.bundle.matches
    val selectedId = uiState.selectedProSportMatchIds[sport]
    val idIndex = if (selectedId != null) matches.indexOfFirst { it.rawMatch.id == selectedId } else -1
    val safeIndex = if (idIndex >= 0) idIndex else (uiState.selectedProSportMatchIndices[sport] ?: 0).coerceIn(0, matches.lastIndex)
    val selectedMatch = matches[safeIndex]
    val liveTelemetry = remember(selectedMatch) { ProSportQuantEngine.computeLiveTelemetry(selectedMatch) }
    val tipsterInsight = remember(selectedMatch, liveTelemetry) {
        ProSportQuantEngine.evaluateProSportTipster(selectedMatch, liveTelemetry)
    }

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
        EditProSportOddsDialog(
            match = selectedMatch,
            onDismiss = { showOddsDialog = false },
            onConfirm = { totalL, hcL, oHml, oAml, oHhc, oAhc, oOver, oUnder ->
                onUpdateLinesAndOdds(
                    sport,
                    selectedMatch.rawMatch.id,
                    totalL, hcL, oHml, oAml, oHhc, oAhc, oOver, oUnder
                )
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
        item(key = "pro_matrix_sport_toggle") {
            SportModeSelectorRow(sportMode = uiState.sportMode, onSelectSport = onSelectSport)
        }

        item(key = "pro_match_selector_${sport.name}") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${tr("Projeção", "Projection")} ${localizedSportLabel(sport, LocalAppStrings.current.language)}",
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
                            onClick = { if (safeIndex > 0) onSelectMatch(sport, safeIndex - 1) },
                            enabled = safeIndex > 0,
                            modifier = Modifier.testTag("pro_prev_match_${sport.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = tr("Jogo anterior", "Previous match")
                            )
                        }
                        IconButton(
                            onClick = { if (safeIndex < matches.lastIndex) onSelectMatch(sport, safeIndex + 1) },
                            enabled = safeIndex < matches.lastIndex,
                            modifier = Modifier.testTag("pro_next_match_${sport.name.lowercase()}")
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
                    itemsIndexed(matches) { idx, match ->
                        val isSelected = idx == safeIndex
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectMatch(sport, idx) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pro_matrix_chip_${sport.name.lowercase()}_$idx"),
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
                                    text = "${idx + 1}. ${compactProTeam(match.rawMatch.equipaCasa)} vs ${compactProTeam(match.rawMatch.equipaFora)}",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentContainer,
                                selectedLabelColor = accent,
                                selectedLeadingIconColor = accent
                            )
                        )
                    }
                }
            }
        }

        if (selectedMatch.rawMatch.isLive) {
            item(key = "pro_live_turbo_${selectedMatch.rawMatch.id}") {
                LiveTurboControlBar(
                    isAutoRefreshEnabled = uiState.liveAutoRefreshEnabled,
                    isPulsing = uiState.isLivePulsing,
                    lastUpdatedLabel = uiState.allTodaySlate.lastUpdatedLabel,
                    onToggleAutoRefresh = onToggleLiveAutoRefresh,
                    onPulseNow = onPulseLiveNow
                )
            }
        }

        item(key = "pro_watch_pill_${selectedMatch.rawMatch.id}") {
            val matchLabel = "${selectedMatch.rawMatch.equipaCasa} vs ${selectedMatch.rawMatch.equipaFora}"
            WatchMatchActionPill(
                isWatched = "${sport.name}:${selectedMatch.rawMatch.id}" in uiState.watchedMatchKeys,
                onClick = { onToggleWatchMatch(sport, selectedMatch.rawMatch.id, matchLabel) },
                testTag = "pro_matrix_watch_${selectedMatch.rawMatch.id}"
            )
        }

        item(key = "pro_match_header_${selectedMatch.rawMatch.id}") {
            ProSportHeaderCard(
                match = selectedMatch,
                live = liveTelemetry,
                accent = accent,
                accentContainer = accentContainer,
                onEditOdds = { showOddsDialog = true }
            )
        }

        item(key = "pro_periods_card_${selectedMatch.rawMatch.id}") {
            ProSportPeriodsCard(
                match = selectedMatch,
                live = liveTelemetry,
                accent = accent
            )
        }

        item(key = "pro_tipster_card_${selectedMatch.rawMatch.id}") {
            ProTipsterRadarCard(
                insight = tipsterInsight,
                bankrollAmount = uiState.budgetAmount,
                stakeMode = uiState.stakeMode,
                whatsAppDraft = WhatsAppTipDraft(
                    sport = sport,
                    matchId = selectedMatch.rawMatch.id,
                    competition = selectedMatch.rawMatch.competicao,
                    matchTitle = "${selectedMatch.rawMatch.equipaCasa} vs ${selectedMatch.rawMatch.equipaFora}",
                    selectionLabel = tipsterInsight.primaryPickLabel,
                    odd = tipsterInsight.primaryPickOdd,
                    probability = tipsterInsight.primaryPickProb,
                    isLive = selectedMatch.rawMatch.isLive,
                    liveScoreOrTime = if (selectedMatch.rawMatch.isLive) {
                        "LIVE ${selectedMatch.rawMatch.liveScoreText}".trim()
                    } else {
                        selectedMatch.rawMatch.dataHoraWet
                    },
                    stake = 0.0,
                    recommendedUnits = tipsterInsight.recommendedUnits,
                    gradeLabel = "${tipsterInsight.grade.badge} (${tipsterInsight.grade.label})"
                )
            )
        }

        item(key = "pro_sentiment_${selectedMatch.rawMatch.id}") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MarketSentimentBanner(sentiment = selectedMatch.sentiment)
                SingleMatchAiCalibrateButton(
                    isCalibrating = uiState.calibratingMatchId == selectedMatch.rawMatch.id,
                    onClick = { onCalibrateMatchAi(sport, selectedMatch.rawMatch.id) }
                )
            }
        }

        item(key = "pro_bookie_checker_${selectedMatch.rawMatch.id}") {
            ProSportBookieLineCheckerCard(
                match = selectedMatch,
                live = liveTelemetry,
                accent = accent
            )
        }

        item(key = "pro_markets_table_${selectedMatch.rawMatch.id}") {
            ProSportMarketsTableCard(
                match = selectedMatch,
                accent = accent
            )
        }
    }
}

@Composable
private fun ProSportHeaderCard(
    match: ProSportMatchAnalysis,
    live: ProSportLiveTelemetry,
    accent: Color,
    accentContainer: Color,
    onEditOdds: () -> Unit
) {
    val raw = match.rawMatch
    val unitLabel = when (raw.sport) {
        SportMode.HOCKEY -> tr("golos", "goals")
        SportMode.AMERICAN_FOOTBALL -> "pts"
        SportMode.BASEBALL -> "runs"
        SportMode.MMA -> "rounds"
        else -> tr("unid.", "units")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pro_match_header_${raw.id}"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.6f)),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = proSportIcon(raw.sport),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${raw.competicao} • ${raw.dataHoraWet}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onEditOdds,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("edit_pro_odds_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.7f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Editar linhas Betclic",
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Betclic",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Text(
                text = "${raw.equipaCasa} vs ${raw.equipaFora}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (live.isLive) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${tr("AO VIVO", "LIVE")} • ${raw.liveScoreText.ifBlank { loc(live.periodLabel) }}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = loc(live.paceStatusLabel),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = loc(live.liveHeadline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            val homeWinP = if (live.isLive) live.liveHomeWinProb else match.probHomeMl
            val awayWinP = if (live.isLive) live.liveAwayWinProb else match.probAwayMl
            val projTotal = if (live.isLive) live.liveProjectedTotal else match.projectedTotal

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProSportKpiTile(
                    label = compactProTeam(raw.equipaCasa),
                    value = QuantFormatters.percent(homeWinP),
                    accent = accent,
                    modifier = Modifier.weight(1f)
                )
                ProSportKpiTile(
                    label = if (live.isLive) tr("Proj. Live", "Live Proj.") else tr("Proj. Total", "Total Proj."),
                    value = String.format(Locale.US, "%.1f %s", projTotal, unitLabel),
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                ProSportKpiTile(
                    label = compactProTeam(raw.equipaFora),
                    value = QuantFormatters.percent(awayWinP),
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }

            if (raw.notes.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = accentContainer.copy(alpha = 0.35f)
                ) {
                    Text(
                        text = loc(raw.notes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProSportPeriodsCard(
    match: ProSportMatchAnalysis,
    live: ProSportLiveTelemetry,
    accent: Color
) {
    val raw = match.rawMatch
    val title = when (raw.sport) {
        SportMode.HOCKEY -> tr("Períodos NHL (1.º • 2.º • 3.º) & Tempo Reg.", "NHL Periods (1st • 2nd • 3rd) & Reg. Time")
        SportMode.AMERICAN_FOOTBALL -> tr("Quartos NFL/NCAA (Q1–Q4) & Intervalo", "NFL/NCAA Quarters (Q1–Q4) & Halftime")
        SportMode.BASEBALL -> tr("Innings MLB (F5 1.ª Metade vs Bullpen 2.ª)", "MLB Innings (F5 1st Half vs 2nd Bullpen)")
        SportMode.MMA -> tr("Projeção por Rounds UFC", "UFC Round Projection")
        else -> tr("Períodos & Partes", "Periods & Halves")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pro_periods_card_${raw.id}"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (live.isLive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = if (live.isLive) tr("AJUSTE LIVE", "LIVE ADJUST") else tr("PRÉ-LIVE", "PRE-LIVE"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (live.isLive) MaterialTheme.colorScheme.error else accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (live.isMidpointBreak) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = tr(
                            "PONTO DE INTERVALO DETETADO: 1.ª metade fechada — projeção final de alta precisão (${String.format(Locale.US, "%.1f", live.liveProjectedTotal)} total • Mais Seguro ${String.format(Locale.US, "%.1f", live.liveSafeOverLine)}).",
                            "MIDPOINT BREAK DETECTED: 1st half locked — high-precision final projection (${String.format(Locale.US, "%.1f", live.liveProjectedTotal)} total • Safe Over ${String.format(Locale.US, "%.1f", live.liveSafeOverLine)})."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            // 1.ª Parte vs 2.ª Parte summary tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val fhTot = live.firstHalfHome + live.firstHalfAway
                val shTot = live.secondHalfHome + live.secondHalfAway
                ProSportKpiTile(
                    label = tr("1.ª Metade", "1st Half"),
                    value = String.format(Locale.US, "%.1f (%.1f-%.1f)", fhTot, live.firstHalfHome, live.firstHalfAway),
                    accent = accent,
                    modifier = Modifier.weight(1f)
                )
                ProSportKpiTile(
                    label = tr("2.ª Metade", "2nd Half"),
                    value = String.format(Locale.US, "%.1f (%.1f-%.1f)", shTot, live.secondHalfHome, live.secondHalfAway),
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }

            // Individual period rows
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                live.periods.forEach { row ->
                    val statusColor = when (row.status) {
                        LivePeriodStatus.REAL -> MaterialTheme.colorScheme.primary
                        LivePeriodStatus.LIVE -> MaterialTheme.colorScheme.error
                        LivePeriodStatus.PROJECTED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val statusTag = when (row.status) {
                        LivePeriodStatus.REAL -> "REAL"
                        LivePeriodStatus.LIVE -> "LIVE"
                        LivePeriodStatus.PROJECTED -> "PROJ"
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = row.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = statusTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "%.1f – %.1f  |  Tot %.1f", row.homeValue, row.awayValue, row.totalValue),
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = MonoFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProSportBookieLineCheckerCard(
    match: ProSportMatchAnalysis,
    live: ProSportLiveTelemetry,
    accent: Color
) {
    val raw = match.rawMatch
    val scopes = remember(raw.sport) {
        if (raw.sport == SportMode.MMA) {
            listOf(ProSportCheckerScope.TOTAL)
        } else {
            ProSportCheckerScope.entries
        }
    }
    var selectedScope by remember(raw.id) { mutableStateOf(ProSportCheckerScope.TOTAL) }

    fun defaultLineFor(scope: ProSportCheckerScope): Double = when (scope) {
        ProSportCheckerScope.TOTAL -> if (live.isLive) {
            ProSportQuantEngine.roundHalf(kotlin.math.max(live.liveProjectedTotal, (live.homeScore + live.awayScore) + 0.5))
        } else raw.totalLine
        ProSportCheckerScope.HANDICAP -> raw.homeSpreadLine
        ProSportCheckerScope.HOME_TEAM -> ProSportQuantEngine.roundHalf(
            if (live.isLive) kotlin.math.max(live.liveProjectedHome, live.homeScore + 0.5) else match.projectedHome
        )
        ProSportCheckerScope.AWAY_TEAM -> ProSportQuantEngine.roundHalf(
            if (live.isLive) kotlin.math.max(live.liveProjectedAway, live.awayScore + 0.5) else match.projectedAway
        )
        ProSportCheckerScope.SECOND_HALF -> ProSportQuantEngine.roundHalf(live.secondHalfHome + live.secondHalfAway)
    }

    var lineText by remember(raw.id, selectedScope, live.liveProjectedTotal) {
        mutableStateOf(String.format(Locale.US, "%.1f", defaultLineFor(selectedScope)))
    }
    var oddText by remember(raw.id, selectedScope) { mutableStateOf("") }

    val parsedLine = lineText.replace(',', '.').toDoubleOrNull() ?: defaultLineFor(selectedScope)
    val parsedOdd = oddText.replace(',', '.').toDoubleOrNull()
    val eval = remember(match, live, selectedScope, parsedLine, parsedOdd) {
        ProSportQuantEngine.evaluateCustomLine(match, live, selectedScope, parsedLine, parsedOdd)
    }
    val alternatives = remember(match, live) {
        ProSportQuantEngine.buildBetclicAlternatives(match, live)
    }

    val verdictAccent = when (eval.verdict) {
        BookieLineVerdict.BOOKIE_TRAP -> MaterialTheme.colorScheme.error
        BookieLineVerdict.BET_OVER -> MaterialTheme.colorScheme.primary
        BookieLineVerdict.BET_UNDER -> MaterialTheme.colorScheme.secondary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pro_bookie_checker_${raw.id}"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = tr("Verificador Anti-Armadilha Betclic", "Betclic Anti-Trap Line Checker"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = tr(
                            "Testa a linha exata aberta agora na Betclic + Plano B automático",
                            "Test the exact open Betclic line + automatic Plan B"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (scopes.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(scopes) { scope ->
                        FilterChip(
                            selected = selectedScope == scope,
                            onClick = { selectedScope = scope },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pro_checker_scope_${scope.name.lowercase()}"),
                            label = { Text(text = loc(scope.label), maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = lineText,
                    onValueChange = { lineText = it },
                    label = {
                        Text(
                            if (selectedScope == ProSportCheckerScope.HANDICAP) tr("Handicap Casa", "Home Handicap")
                            else tr("Linha Betclic", "Betclic Line")
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pro_checker_line_input")
                )
                OutlinedTextField(
                    value = oddText,
                    onValueChange = { oddText = it },
                    label = { Text(tr("Odd (opcional)", "Odd (optional)")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pro_checker_odd_input")
                )
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = verdictAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, verdictAccent.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (eval.verdict == BookieLineVerdict.BOOKIE_TRAP) Icons.Filled.GppBad else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = verdictAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = loc(eval.verdictTitle),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = verdictAccent
                        )
                    }
                    Text(
                        text = loc(eval.verdictDetail),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (selectedScope == ProSportCheckerScope.HANDICAP) {
                                "${tr("Casa Cobre", "Home Covers")}: ${QuantFormatters.percent(eval.probOver)} (@${QuantFormatters.odd(eval.fairOddOver)})"
                            } else {
                                "${tr("Mais", "Over")}: ${QuantFormatters.percent(eval.probOver)} (@${QuantFormatters.odd(eval.fairOddOver)})"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (selectedScope == ProSportCheckerScope.HANDICAP) {
                                "${tr("Fora Cobre", "Away Covers")}: ${QuantFormatters.percent(eval.probUnder)} (@${QuantFormatters.odd(eval.fairOddUnder)})"
                            } else {
                                "${tr("Menos", "Under")}: ${QuantFormatters.percent(eval.probUnder)} (@${QuantFormatters.odd(eval.fairOddUnder)})"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (alternatives.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = tr("Plano B Betclic (Alternativas Disponíveis)", "Betclic Plan B (Open Alternatives)"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    alternatives.forEach { alt ->
                        ProSportAlternativeRow(alt = alt, accent = accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProSportAlternativeRow(
    alt: BetclicLiveAlternative,
    accent: Color
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${loc(alt.marketTag)} • ${loc(alt.pickLabel)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = loc(alt.reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = QuantFormatters.percent(alt.probability),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "≥@${QuantFormatters.odd(alt.fairOdd)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ProSportMarketsTableCard(
    match: ProSportMatchAnalysis,
    accent: Color
) {
    val whatsAppPublisher = LocalWhatsAppTipPublisher.current
    val raw = match.rawMatch
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pro_markets_table_${match.rawMatch.id}"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Speed,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Todos os Mercados Betclic (${match.markets.size})", "All Betclic Markets (${match.markets.size})"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (whatsAppPublisher != null) {
                        Text(
                            text = tr("Toca em qualquer mercado para copiar/WhatsApp com o teu risco.", "Tap any market to copy/WhatsApp using your risk."),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                match.markets.forEach { m ->
                    ProSportMarketRow(
                        eval = m,
                        accent = accent,
                        onShare = if (whatsAppPublisher != null) {
                            {
                                whatsAppPublisher(
                                    WhatsAppTipDraft(
                                        sport = raw.sport,
                                        matchId = raw.id,
                                        competition = raw.competicao,
                                        matchTitle = "${raw.equipaCasa} vs ${raw.equipaFora}",
                                        selectionLabel = m.lineLabel,
                                        odd = m.odd,
                                        fairMinOdd = ProSportQuantEngine.fairBetclicOdd(m.trueProbability),
                                        probability = m.trueProbability,
                                        isLive = raw.isLive,
                                        liveScoreOrTime = if (raw.isLive) "LIVE ${raw.liveScoreText}".trim() else raw.dataHoraWet,
                                        stake = 0.0,
                                        trackedLegs = listOf(
                                            TrackedLegRecord(
                                                sport = raw.sport.name,
                                                matchId = raw.id,
                                                competition = raw.competicao,
                                                homeTeam = raw.equipaCasa,
                                                awayTeam = raw.equipaFora,
                                                marketCode = m.market.name,
                                                marketLabel = m.lineLabel,
                                                numericLine = m.numericLine,
                                                odd = m.odd,
                                                predictedProb = m.trueProbability,
                                                kickoffIsoDate = raw.dataHoraWet.take(10),
                                                marketFamily = AdaptiveQuantCalibrator.FAMILY_PRO_SPORTS
                                            )
                                        )
                                    )
                                )
                            }
                        } else null
                    )
                }
            }
        }
    }
}

@Composable
private fun ProSportMarketRow(
    eval: ProSportMarketEvaluation,
    accent: Color,
    onShare: (() -> Unit)? = null
) {
    val edgeColor = if (eval.edge >= 0.015) MaterialTheme.colorScheme.primary
    else if (eval.edge >= 0.0) MaterialTheme.colorScheme.secondary
    else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = { onShare?.invoke() },
        enabled = onShare != null,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = loc(eval.lineLabel),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${tr("Prob. Real", "Real Prob.")} ${QuantFormatters.percent(eval.trueProbability)} • ${tr("Justa", "Fair")} @${QuantFormatters.odd(ProSportQuantEngine.fairBetclicOdd(eval.trueProbability))}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "@${QuantFormatters.odd(eval.odd)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    text = "Edge ${QuantFormatters.signedPercentFraction(eval.edge)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = edgeColor
                )
            }
            if (onShare != null) {
                Spacer(modifier = Modifier.width(8.dp))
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

@Composable
private fun EditProSportOddsDialog(
    match: ProSportMatchAnalysis,
    onDismiss: () -> Unit,
    onConfirm: (Double, Double, Double, Double, Double, Double, Double, Double) -> Unit
) {
    val raw = match.rawMatch
    var totalLine by remember { mutableStateOf(String.format(Locale.US, "%.1f", raw.totalLine)) }
    var spreadLine by remember { mutableStateOf(String.format(Locale.US, "%.1f", raw.homeSpreadLine)) }
    var oddHml by remember { mutableStateOf(String.format(Locale.US, "%.2f", raw.oddHomeMl)) }
    var oddAml by remember { mutableStateOf(String.format(Locale.US, "%.2f", raw.oddAwayMl)) }
    var oddHhc by remember { mutableStateOf(String.format(Locale.US, "%.2f", raw.oddHomeSpread)) }
    var oddAhc by remember { mutableStateOf(String.format(Locale.US, "%.2f", raw.oddAwaySpread)) }
    var oddOver by remember { mutableStateOf(String.format(Locale.US, "%.2f", raw.oddTotalOver)) }
    var oddUnder by remember { mutableStateOf(String.format(Locale.US, "%.2f", raw.oddTotalUnder)) }

    fun parse(txt: String, fallback: Double): Double = txt.replace(',', '.').toDoubleOrNull() ?: fallback

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                tr(
                    "Calibrar Odds Betclic (${localizedSportShortLabel(raw.sport, LocalAppStrings.current.language)})",
                    "Calibrate Betclic Odds (${localizedSportShortLabel(raw.sport, LocalAppStrings.current.language)})"
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${raw.equipaCasa} vs ${raw.equipaFora}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = totalLine,
                        onValueChange = { totalLine = it },
                        label = { Text(tr("Linha Total", "Total Line")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = spreadLine,
                        onValueChange = { spreadLine = it },
                        label = { Text(tr("HC Casa", "Home HC")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = oddHml,
                        onValueChange = { oddHml = it },
                        label = { Text(tr("Odd Casa ML", "Home ML Odd")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = oddAml,
                        onValueChange = { oddAml = it },
                        label = { Text(tr("Odd Fora ML", "Away ML Odd")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = oddOver,
                        onValueChange = { oddOver = it },
                        label = { Text(tr("Odd Mais", "Over Odd")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = oddUnder,
                        onValueChange = { oddUnder = it },
                        label = { Text(tr("Odd Menos", "Under Odd")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = oddHhc,
                        onValueChange = { oddHhc = it },
                        label = { Text(tr("Odd HC Casa", "Home HC Odd")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = oddAhc,
                        onValueChange = { oddAhc = it },
                        label = { Text(tr("Odd HC Fora", "Away HC Odd")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        parse(totalLine, raw.totalLine),
                        parse(spreadLine, raw.homeSpreadLine),
                        parse(oddHml, raw.oddHomeMl).coerceAtLeast(1.03),
                        parse(oddAml, raw.oddAwayMl).coerceAtLeast(1.03),
                        parse(oddHhc, raw.oddHomeSpread).coerceAtLeast(1.03),
                        parse(oddAhc, raw.oddAwaySpread).coerceAtLeast(1.03),
                        parse(oddOver, raw.oddTotalOver).coerceAtLeast(1.03),
                        parse(oddUnder, raw.oddTotalUnder).coerceAtLeast(1.03)
                    )
                }
            ) {
                Text(tr("Recalcular", "Recalculate"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Cancelar", "Cancel"))
            }
        }
    )
}

private fun compactProTeam(full: String): String {
    val parts = full.trim().split(" ")
    return if (parts.size >= 2 && full.length > 13) parts.last().take(12) else full.take(12)
}
