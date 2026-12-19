package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsBaseball
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsHockey
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.Timer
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.quant.AdaptiveQuantCalibrator
import com.example.quant.BasketballAnalysisBundle
import com.example.quant.BasketballMarketEvaluation
import com.example.quant.BasketballMarketType
import com.example.quant.BasketballMatchAnalysis
import com.example.quant.BasketballQuantEngine
import com.example.quant.BasketballSlip
import com.example.quant.LiveBasketballPeriodBreakdown
import com.example.quant.TrackedLegRecord
import com.example.quant.LiveBasketballTelemetry
import com.example.quant.LivePeriodRow
import com.example.quant.LivePeriodStatus
import com.example.quant.ProTipsterEngine
import com.example.quant.SafeOverTier
import com.example.quant.SportMode
import com.example.quant.StakeMode
import com.example.ui.BasketballUiState
import com.example.ui.BetUiState
import com.example.ui.LocalAppStrings
import com.example.ui.QuantFormatters
import com.example.ui.loc
import com.example.ui.localizedSportLabel
import com.example.ui.localizedSportShortLabel
import com.example.ui.tr
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun SportModeSelectorRow(
    sportMode: SportMode,
    onSelectSport: (SportMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val entries = SportMode.entries
    val listState = rememberLazyListState()
    LaunchedEffect(sportMode) {
        val idx = entries.indexOf(sportMode).coerceAtLeast(0)
        listState.animateScrollToItem(idx)
    }

    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(entries, key = { _, mode -> mode.name }) { _, mode ->
            val selected = sportMode == mode
            val accent = when (mode) {
                SportMode.FOOTBALL -> MaterialTheme.colorScheme.primary
                SportMode.BASKETBALL -> MaterialTheme.colorScheme.tertiary
                SportMode.TENNIS -> MaterialTheme.colorScheme.secondary
                SportMode.HOCKEY -> MaterialTheme.colorScheme.secondary
                SportMode.AMERICAN_FOOTBALL -> MaterialTheme.colorScheme.tertiary
                SportMode.BASEBALL -> MaterialTheme.colorScheme.primary
                SportMode.MMA -> MaterialTheme.colorScheme.error
            }
            val container = when (mode) {
                SportMode.FOOTBALL -> MaterialTheme.colorScheme.primaryContainer
                SportMode.BASKETBALL -> MaterialTheme.colorScheme.tertiaryContainer
                SportMode.TENNIS -> MaterialTheme.colorScheme.secondaryContainer
                SportMode.HOCKEY -> MaterialTheme.colorScheme.secondaryContainer
                SportMode.AMERICAN_FOOTBALL -> MaterialTheme.colorScheme.tertiaryContainer
                SportMode.BASEBALL -> MaterialTheme.colorScheme.primaryContainer
                SportMode.MMA -> MaterialTheme.colorScheme.errorContainer
            }

            Surface(
                onClick = { onSelectSport(mode) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("sport_mode_${mode.name.lowercase()}"),
                shape = MaterialTheme.shapes.medium,
                color = if (selected) container else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) accent else MaterialTheme.colorScheme.outline
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val appLang = LocalAppStrings.current.language
                    Icon(
                        imageVector = when (mode) {
                            SportMode.FOOTBALL -> Icons.Filled.SportsSoccer
                            SportMode.BASKETBALL -> Icons.Filled.SportsBasketball
                            SportMode.TENNIS -> Icons.Filled.SportsTennis
                            SportMode.HOCKEY -> Icons.Filled.SportsHockey
                            SportMode.AMERICAN_FOOTBALL -> Icons.Filled.SportsFootball
                            SportMode.BASEBALL -> Icons.Filled.SportsBaseball
                            SportMode.MMA -> Icons.Filled.SportsMma
                        },
                        contentDescription = localizedSportLabel(mode, appLang),
                        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = localizedSportShortLabel(mode, appLang),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun BasketballSlipCard(
    slip: BasketballSlip,
    accentColor: Color,
    accentContainer: Color,
    isSaved: Boolean,
    bundle: BasketballAnalysisBundle,
    showLeverageToggle: Boolean = false,
    isFullLeverage: Boolean = false,
    onToggleLeverage: (Boolean) -> Unit = {},
    onSave: () -> Unit,
    onOpenMatchById: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("basket_slip_card_${slip.type.code.lowercase()}"),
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
                    Text(
                        text = loc(slip.type.badge),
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
                            .testTag("basket_slip3_base"),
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
                            .testTag("basket_slip3_full"),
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

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                slip.selections.forEach { leg ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable {
                                onOpenMatchById(leg.matchId)
                            },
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        SlipLegStatusPill(
                                            isLive = leg.isLive,
                                            liveScoreText = leg.liveScoreText
                                        )
                                        Text(
                                            text = "${loc(leg.competition)} • ${leg.kickoffWet}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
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
                                sport = SportMode.BASKETBALL,
                                matchLabel = leg.matchLabel,
                                competition = leg.competition,
                                kickoffWet = leg.kickoffWet,
                                marketLabel = leg.lineLabel
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasketKpiTile("Stake", QuantFormatters.euro(slip.stake), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                BasketKpiTile(
                    label = if (slip.stakeMode == StakeMode.FREEBET) tr("Lucro Líquido", "Net Profit") else tr("Retorno Bruto", "Gross Return"),
                    value = QuantFormatters.euro(slip.potentialGrossReturn),
                    accent = accentColor,
                    modifier = Modifier.weight(1f)
                )
                BasketKpiTile(
                    label = tr("EV Estimado", "Est. EV"),
                    value = QuantFormatters.signedEuro(slip.expectedValue),
                    accent = if (slip.expectedValue >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }

            BetclicTicketFooterActions(
                title = "${tr("Basquetebol", "Basketball")} • ${loc(slip.title)}",
                combinedOdd = slip.combinedOdd,
                combinedTrueProb = slip.combinedTrueProb,
                edgePercent = slip.edgePercent,
                stake = slip.stake,
                legSummaries = slip.selections.map {
                    val statusTag = if (it.isLive && it.liveScoreText.isNotBlank()) {
                        "AO VIVO ${it.liveScoreText} • "
                    } else if (it.isLive) {
                        "AO VIVO • "
                    } else {
                        "PRÉ-JOGO • "
                    }
                    "${it.matchLabel} [$statusTag${loc(it.competition)} • ${it.kickoffWet}] → ${loc(it.lineLabel)} (@${QuantFormatters.odd(it.odd)})"
                },
                accentColor = accentColor,
                isSaved = isSaved,
                saveEnabled = slip.selections.isNotEmpty(),
                saveTestTag = "save_basket_slip_${slip.type.code.lowercase()}",
                copyTestTag = "copy_basket_slip_${slip.type.code.lowercase()}",
                onSave = onSave
            )
        }
    }
}

@Composable
private fun BasketKpiTile(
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
fun BasketballMatrixContent(
    uiState: BetUiState,
    onSelectSport: (SportMode) -> Unit,
    onSelectMatch: (Int) -> Unit,
    onUpdateLinesAndOdds: (String, Double, Double, Double, Double, Double, Double, Double, Double, Double, Double, Double) -> Unit,
    onCalibrateMatchAi: (String) -> Unit = {},
    onToggleLiveAutoRefresh: () -> Unit = {},
    onPulseLiveNow: () -> Unit = {},
    onToggleWatchMatch: (SportMode, String, String) -> Unit = { _, _, _ -> },
    onNavigateToAnalyze: () -> Unit
) {
    val successState = uiState.basketballState as? BasketballUiState.Success
    if (successState == null || successState.bundle.matches.isEmpty()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "sport_switch_empty") {
                SportModeSelectorRow(sportMode = uiState.sportMode, onSelectSport = onSelectSport)
            }
            item(key = "basket_empty_card") {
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
                            imageVector = Icons.Filled.SportsBasketball,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = tr("Matriz de Quartos & Pontos", "Quarters & Points Matrix"),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = tr(
                                "Executa a análise de Basquetebol no separador Boletins para ver projeções Q1–Q4, margens e todos os mercados Betclic.",
                                "Run the Basketball analysis in the Slips tab to view Q1–Q4 projections, margins, and all Betclic markets."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onNavigateToAnalyze,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("empty_basket_matrix_go_boletins")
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
    val idIndex = uiState.selectedBasketballMatchId?.let { targetId ->
        matches.indexOfFirst { it.rawMatch.id == targetId }
    } ?: -1
    val safeIndex = if (idIndex >= 0) idIndex else uiState.selectedBasketballMatchIndex.coerceIn(0, matches.lastIndex)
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
        EditBasketballOddsDialog(
            match = selectedMatch,
            onDismiss = { showOddsDialog = false },
            onConfirm = { totalL, spreadL, q1L, oHml, oAml, oHsp, oAsp, oOver, oUnder, oQ1O, oQ1U ->
                onUpdateLinesAndOdds(
                    selectedMatch.rawMatch.id,
                    totalL, spreadL, q1L, oHml, oAml, oHsp, oAsp, oOver, oUnder, oQ1O, oQ1U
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
        item(key = "basket_matrix_sport_toggle") {
            SportModeSelectorRow(sportMode = uiState.sportMode, onSelectSport = onSelectSport)
        }

        item(key = "basket_match_selector") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Projeção Basquetebol", "Basketball Projection"),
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
                            modifier = Modifier.testTag("basket_prev_match")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = tr("Jogo anterior", "Previous match")
                            )
                        }
                        IconButton(
                            onClick = { if (safeIndex < matches.lastIndex) onSelectMatch(safeIndex + 1) },
                            enabled = safeIndex < matches.lastIndex,
                            modifier = Modifier.testTag("basket_next_match")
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
                        val homeShort = shortTeamLabel(match.rawMatch.equipaCasa)
                        val awayShort = shortTeamLabel(match.rawMatch.equipaFora)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectMatch(idx) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("basket_matrix_chip_$idx"),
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
                                    text = "${idx + 1}. $homeShort vs $awayShort",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.tertiary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.tertiary
                            )
                        )
                    }
                }
            }
        }

        if (selectedMatch.rawMatch.isLive) {
            item(key = "basket_live_turbo_${selectedMatch.rawMatch.id}") {
                LiveTurboControlBar(
                    isAutoRefreshEnabled = uiState.liveAutoRefreshEnabled,
                    isPulsing = uiState.isLivePulsing,
                    lastUpdatedLabel = uiState.allTodaySlate.lastUpdatedLabel,
                    onToggleAutoRefresh = onToggleLiveAutoRefresh,
                    onPulseNow = onPulseLiveNow
                )
            }
        }

        item(key = "basket_watch_pill_${selectedMatch.rawMatch.id}") {
            val isWatched = com.example.quant.ProTipsterEngine.watchKey(SportMode.BASKETBALL, selectedMatch.rawMatch.id) in uiState.watchedMatchKeys
            WatchMatchActionPill(
                isWatched = isWatched,
                onClick = {
                    onToggleWatchMatch(
                        SportMode.BASKETBALL,
                        selectedMatch.rawMatch.id,
                        "${selectedMatch.rawMatch.equipaCasa} vs ${selectedMatch.rawMatch.equipaFora}"
                    )
                },
                testTag = "basket_matrix_watch_pill"
            )
        }

        item(key = "basket_intel_${selectedMatch.rawMatch.id}") {
            BasketballIntelCard(match = selectedMatch)
        }

        item(key = "basket_calibrate_ai_${selectedMatch.rawMatch.id}") {
            SingleMatchAiCalibrateButton(
                isCalibrating = uiState.calibratingMatchId == selectedMatch.rawMatch.id,
                onClick = { onCalibrateMatchAi(selectedMatch.rawMatch.id) }
            )
        }

        val liveTelemetry = ProTipsterEngine.computeLiveBasketballTelemetry(selectedMatch)
        val proInsight = ProTipsterEngine.evaluateBasketballTipster(selectedMatch, liveTelemetry)
        val periodBreakdown = ProTipsterEngine.computeLiveBasketballPeriodBreakdown(selectedMatch, liveTelemetry)

        item(key = "basket_pro_tipster_${selectedMatch.rawMatch.id}") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (liveTelemetry.isLive) {
                    LiveBasketballPulseCard(
                        liveTelemetry = liveTelemetry,
                        rawMatch = selectedMatch.rawMatch
                    )
                }
                ProTipsterRadarCard(
                    insight = proInsight,
                    bankrollAmount = uiState.budgetAmount,
                    stakeMode = uiState.stakeMode,
                    whatsAppDraft = WhatsAppTipDraft(
                        sport = SportMode.BASKETBALL,
                        matchId = selectedMatch.rawMatch.id,
                        competition = selectedMatch.rawMatch.competicao,
                        matchTitle = "${selectedMatch.rawMatch.equipaCasa} vs ${selectedMatch.rawMatch.equipaFora}",
                        selectionLabel = proInsight.primaryPickLabel,
                        odd = proInsight.primaryPickOdd,
                        probability = proInsight.primaryPickProb,
                        isLive = selectedMatch.rawMatch.isLive,
                        liveScoreOrTime = if (selectedMatch.rawMatch.isLive) {
                            "LIVE ${selectedMatch.rawMatch.liveScoreText}".trim()
                        } else {
                            selectedMatch.rawMatch.dataHoraWet
                        },
                        stake = 0.0,
                        recommendedUnits = proInsight.recommendedUnits,
                        gradeLabel = "${proInsight.grade.badge} (${proInsight.grade.label})"
                    )
                )
                BasketballBookieLineCheckerCard(
                    analysis = selectedMatch,
                    live = liveTelemetry,
                    breakdown = periodBreakdown
                )
            }
        }

        item(key = "basket_safe_over_sd_${selectedMatch.rawMatch.id}") {
            BasketballSafeOverSdCard(
                match = selectedMatch,
                live = liveTelemetry,
                breakdown = periodBreakdown
            )
        }

        item(key = "basket_quarters_${selectedMatch.rawMatch.id}") {
            QuarterProjectionCard(
                match = selectedMatch,
                live = liveTelemetry,
                breakdown = periodBreakdown
            )
        }

        item(key = "basket_margin_${selectedMatch.rawMatch.id}") {
            MarginDistributionCard(match = selectedMatch)
        }

        item(key = "basket_markets_${selectedMatch.rawMatch.id}") {
            BasketballMarketTableCard(
                match = selectedMatch,
                markets = selectedMatch.markets,
                onEditOddsClick = { showOddsDialog = true }
            )
        }
    }
}

@Composable
private fun BasketballIntelCard(match: BasketballMatchAnalysis) {
    val raw = match.rawMatch
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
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
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (raw.isLive && raw.liveScoreText.isNotBlank()) "${tr("AO VIVO", "LIVE")} • ${raw.liveScoreText}" else raw.dataHoraWet,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (raw.isLive) FontWeight.Bold else FontWeight.Normal,
                    color = if (raw.isLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = tr("CASA", "HOME"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = raw.equipaCasa,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = tr("FORA", "AWAY"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = raw.equipaFora,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            MarketSentimentBanner(sentiment = match.sentiment)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasketKpiTile(
                    label = tr("Total Projetado", "Proj. Total"),
                    value = String.format(Locale.US, "%.1f", match.projectedCombinedTotal),
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                BasketKpiTile(
                    label = tr("Margem Casa", "Home Margin"),
                    value = String.format(Locale.US, "%+.1f", match.projectedHomeMargin),
                    accent = if (match.projectedHomeMargin >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                BasketKpiTile(
                    label = tr("P(Casa)", "P(Home)"),
                    value = QuantFormatters.percent(match.probHomeWin),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = loc(raw.paceNotes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun BasketballSafeOverSdCard(
    match: BasketballMatchAnalysis,
    live: LiveBasketballTelemetry,
    breakdown: LiveBasketballPeriodBreakdown
) {
    val htSafe = match.markets.firstOrNull { it.market == BasketballMarketType.HT_OVER_SAFE_SD }
    val q1Safe = match.markets.firstOrNull { it.market == BasketballMarketType.Q1_OVER_SAFE_SD }

    val displayMean = if (live.isLive) live.liveProjectedTotal else match.projectedCombinedTotal
    val displaySigma = if (live.isLive) live.liveRemainingStdDev else match.totalStdDev
    val activeTiers = remember(match, live) {
        if (!live.isLive) {
            match.safeOverTiers
        } else {
            val curTot = (live.homePts + live.awayPts).toDouble()
            val sigma = live.liveRemainingStdDev.coerceAtLeast(3.0)
            val specs = listOf(
                "Ultra-Seguro (Live)" to 1.5,
                "Seguro (Live)" to 1.0,
                "Equilibrado (Live)" to 0.65
            )
            specs.map { (lbl, mult) ->
                val line = BasketballQuantEngine.roundHalf((live.liveProjectedTotal - mult * sigma).coerceAtLeast(curTot + 0.5))
                val eval = ProTipsterEngine.evaluateBasketballCustomLine(match, live, line)
                SafeOverTier(
                    tierLabel = lbl,
                    sigmaLabel = if (mult >= 1.4) "Máx. Seg." else if (mult >= 0.9) "Seguro" else "Equilib.",
                    linePoints = line,
                    probability = eval.probOver,
                    estimatedOdd = eval.fairOddOver
                )
            }
        }
    }

    val live2HProjTotal = breakdown.live2HProjectedHome + breakdown.live2HProjectedAway
    val live2HSafeLine = BasketballQuantEngine.roundHalf(
        (live2HProjTotal - breakdown.live2HRemainingSigma).coerceAtLeast((breakdown.live2HHomeSoFar + breakdown.live2HAwaySoFar) + 0.5)
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("basket_safe_over_sd_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = if (live.isLive) MaterialTheme.colorScheme.error.copy(alpha = 0.6f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (live.isLive) tr("Mais Pontos Seguro • LIVE", "Safe Over Points • LIVE") else tr("Mais Pontos Seguro • Alta Probabilidade", "Safe Over Points • High Probability"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (live.isLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    if (live.isLive) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = tr("AJUSTADO AO VIVO", "LIVE ADJUSTED"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (live.isLive) {
                        String.format(
                            Locale.US,
                            tr("Projeção Live: %.1f pts (atual %d-%d • %s)", "Live Projection: %.1f pts (now %d-%d • %s)"),
                            displayMean,
                            live.homePts,
                            live.awayPts,
                            live.quarterLabel
                        )
                    } else {
                        String.format(
                            Locale.US,
                            tr("Projeção IA: %.1f pts (linhas de segurança BetQuant AI)", "AI Projection: %.1f pts (BetQuant AI safety lines)"),
                            displayMean
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            activeTiers.forEachIndexed { idx, tier ->
                val tierAccent = when (idx) {
                    0 -> MaterialTheme.colorScheme.primary
                    1 -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.secondary
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = tierAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, tierAccent.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = loc(tier.tierLabel),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = tierAccent
                            )
                            Text(
                                text = "${tr("Mais", "Over")} ${String.format(Locale.US, "%.1f", tier.linePoints)} ${tr("pontos", "points")}",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = QuantFormatters.percent(tier.probability),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = tierAccent
                            )
                            Text(
                                text = "${tr("Odd justa", "Fair odd")} ≥@${QuantFormatters.odd(tier.estimatedOdd)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (live.isLive) {
                val firstHalfRow = breakdown.rows.firstOrNull { it.label == "1ª Parte" }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (firstHalfRow != null) {
                        BasketKpiTile(
                            label = if (firstHalfRow.status == LivePeriodStatus.REAL) tr("1ª Parte (REAL)", "1st Half (REAL)") else tr("1ª Parte (Live)", "1st Half (Live)"),
                            value = if (firstHalfRow.status == LivePeriodStatus.REAL) {
                                "${firstHalfRow.totalPts.toInt()} pts (${firstHalfRow.homePts.toInt()}-${firstHalfRow.awayPts.toInt()})"
                            } else {
                                "${String.format(Locale.US, "%.1f", firstHalfRow.totalPts)} pts"
                            },
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    BasketKpiTile(
                        label = tr("2ª Parte Segura (Live)", "Safe 2nd Half (Live)"),
                        value = "+${String.format(Locale.US, "%.1f", live2HSafeLine)} (Proj. ${String.format(Locale.US, "%.1f", live2HProjTotal)})",
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else if (htSafe != null || q1Safe != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (htSafe != null) {
                        BasketKpiTile(
                            label = tr("1ª Parte Segura", "Safe 1st Half"),
                            value = "+${String.format(Locale.US, "%.1f", htSafe.numericLine)} (${QuantFormatters.percent(htSafe.trueProbability)})",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (match.rawMatch.regulationPeriods == 4 && q1Safe != null) {
                        BasketKpiTile(
                            label = tr("1.º Quarto Seguro", "Safe 1st Quarter"),
                            value = "+${String.format(Locale.US, "%.1f", q1Safe.numericLine)} (${QuantFormatters.percent(q1Safe.trueProbability)})",
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        val pre2HProj = (match.projectedCombinedTotal - (match.firstHalfHome + match.firstHalfAway)).coerceAtLeast(30.0)
                        val pre2HSafe = BasketballQuantEngine.roundHalf(pre2HProj - breakdown.live2HRemainingSigma)
                        BasketKpiTile(
                            label = tr("2ª Parte Segura", "Safe 2nd Half"),
                            value = "+${String.format(Locale.US, "%.1f", pre2HSafe)} (Proj. ${String.format(Locale.US, "%.1f", pre2HProj)})",
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuarterProjectionCard(
    match: BasketballMatchAnalysis,
    live: LiveBasketballTelemetry,
    breakdown: LiveBasketballPeriodBreakdown
) {
    val hasFourQuarters = match.rawMatch.regulationPeriods == 4
    val cardTitle = when {
        hasFourQuarters && live.isLive -> tr("Quartos (Q1–Q4) & Partes • AO VIVO", "Quarters (Q1–Q4) & Halves • LIVE")
        hasFourQuarters -> tr("Quartos (Q1–Q4) & Partes • Pré-Jogo", "Quarters (Q1–Q4) & Halves • Pre-Match")
        live.isLive -> tr("1.ª Parte & 2.ª Parte (NCAA) • AO VIVO", "1st & 2nd Half (NCAA) • LIVE")
        else -> tr("1.ª Parte & 2.ª Parte (NCAA) • Pré-Jogo", "1st & 2nd Half (NCAA) • Pre-Match")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("basket_quarter_projection_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = if (live.isLive) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = null,
                    tint = if (live.isLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = cardTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            if (breakdown.isHalfTimePrecisionWindow && !breakdown.halftimeFormulaText.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("basket_halftime_precision_banner"),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = loc(breakdown.halftimeFormulaText),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            // Header Row
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(tr("Período", "Period"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.35f))
                Text(tr("Casa", "Home"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                Text(tr("Fora", "Away"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                Text("Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                Text(tr("Margem", "Margin"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            breakdown.rows.forEach { row ->
                QuarterRowItem(row = row)
            }
        }
    }
}

@Composable
private fun QuarterRowItem(row: LivePeriodRow) {
    val isReal = row.status == LivePeriodStatus.REAL
    val isLiveRow = row.status == LivePeriodStatus.LIVE
    val badgeText = when (row.status) {
        LivePeriodStatus.REAL -> "REAL"
        LivePeriodStatus.LIVE -> "LIVE"
        LivePeriodStatus.PROJECTED -> "PROJ"
    }
    val badgeColor = when (row.status) {
        LivePeriodStatus.REAL -> MaterialTheme.colorScheme.primary
        LivePeriodStatus.LIVE -> MaterialTheme.colorScheme.error
        LivePeriodStatus.PROJECTED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val rowBg = when {
        row.label.startsWith("Final") -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        isReal -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        isLiveRow -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
    }

    val homeStr = if (isReal) "${row.homePts.toInt()}" else String.format(Locale.US, "%.1f", row.homePts)
    val awayStr = if (isReal) "${row.awayPts.toInt()}" else String.format(Locale.US, "%.1f", row.awayPts)
    val totStr = if (isReal) "${row.totalPts.toInt()}" else String.format(Locale.US, "%.1f", row.totalPts)
    val marginStr = if (isReal) {
        val m = row.marginHome.toInt()
        if (m >= 0) "+$m" else "$m"
    } else {
        String.format(Locale.US, "%+.1f", row.marginHome)
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = rowBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1.35f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = loc(row.label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (row.isSummaryRow) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            Text(
                text = homeStr,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = MonoFontFamily,
                fontWeight = if (isReal) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.75f)
            )
            Text(
                text = awayStr,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = MonoFontFamily,
                fontWeight = if (isReal) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.75f)
            )
            Text(
                text = totStr,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.9f)
            )
            Text(
                text = marginStr,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = if (row.marginHome >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.85f)
            )
        }
    }
}

@Composable
private fun MarginDistributionCard(match: BasketballMatchAnalysis) {
    val c1 = MaterialTheme.colorScheme.primary
    val c2 = MaterialTheme.colorScheme.secondary
    val c3 = MaterialTheme.colorScheme.tertiary
    val c4 = MaterialTheme.colorScheme.error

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
            Text(
                text = tr("Distribuição de Margem de Vitória", "Winning Margin Distribution"),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            ) {
                val buckets = match.marginBuckets
                val maxVal = buckets.maxOfOrNull { it.second }?.coerceAtLeast(0.05f) ?: 1f
                val gap = 12.dp.toPx()
                val barWidth = (size.width - gap * (buckets.size - 1)) / buckets.size.coerceAtLeast(1)
                val colors = listOf(c1, c2, c3, c4)
                buckets.forEachIndexed { idx, (_, prob) ->
                    val barH = (prob / maxVal).coerceIn(0.06f, 1f) * size.height
                    drawRoundRect(
                        color = colors.getOrElse(idx) { c1 },
                        topLeft = Offset(idx * (barWidth + gap), size.height - barH),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                match.marginBuckets.forEach { (label, prob) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f%%", prob * 100f),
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
private fun BasketballMarketTableCard(
    match: BasketballMatchAnalysis,
    markets: List<BasketballMarketEvaluation>,
    onEditOddsClick: () -> Unit
) {
    val whatsAppPublisher = LocalWhatsAppTipPublisher.current
    val raw = match.rawMatch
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
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Mercados • Valor & Gestão", "Markets • Value & Sizing"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (whatsAppPublisher != null) {
                            Text(
                                text = tr("Toca em qualquer mercado para copiar/WhatsApp com o teu risco.", "Tap any market row to copy/WhatsApp using your risk."),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onEditOddsClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("edit_basket_odds_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tr("Ajustar Linhas & Odds Betclic.pt", "Adjust Betclic.pt Lines & Odds"),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                Text(tr("Mercado / Linha", "Market / Line"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.50f))
                Text("Odd", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.weight(0.60f))
                Text(tr("Real", "True"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.weight(0.70f))
                Text("Edge", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.weight(0.80f))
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
                    onClick = {
                        whatsAppPublisher?.invoke(
                            WhatsAppTipDraft(
                                sport = com.example.quant.SportMode.BASKETBALL,
                                matchId = raw.id,
                                competition = raw.competicao,
                                matchTitle = "${raw.equipaCasa} vs ${raw.equipaFora}",
                                selectionLabel = eval.lineLabel,
                                odd = eval.odd,
                                fairMinOdd = (1.0 / eval.trueProbability.coerceIn(0.05, 0.99)).coerceIn(1.02, 50.0),
                                probability = eval.trueProbability,
                                isLive = raw.isLive,
                                liveScoreOrTime = if (raw.isLive) "LIVE ${raw.liveScoreText}".trim() else raw.dataHoraWet,
                                stake = 0.0,
                                trackedLegs = listOf(
                                    TrackedLegRecord(
                                        sport = com.example.quant.SportMode.BASKETBALL.name,
                                        matchId = raw.id,
                                        competition = raw.competicao,
                                        homeTeam = raw.equipaCasa,
                                        awayTeam = raw.equipaFora,
                                        marketCode = eval.market.name,
                                        marketLabel = eval.lineLabel,
                                        numericLine = eval.numericLine,
                                        odd = eval.odd,
                                        predictedProb = eval.trueProbability,
                                        kickoffIsoDate = raw.dataHoraWet.take(10),
                                        marketFamily = AdaptiveQuantCalibrator.FAMILY_BASKETBALL
                                    )
                                )
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("basket_market_row_${eval.market.name}"),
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
                            text = loc(eval.lineLabel),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.50f)
                        )
                        Text(
                            text = QuantFormatters.odd(eval.odd),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(0.60f)
                        )
                        Text(
                            text = QuantFormatters.percent(eval.trueProbability),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(0.70f)
                        )
                        Text(
                            text = QuantFormatters.signedPercentFraction(eval.edge),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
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

private fun shortTeamLabel(fullName: String): String {
    val trimmed = fullName.trim()
    if (trimmed.length <= 12) return trimmed
    val parts = trimmed.split(" ").filter { it.isNotBlank() }
    val nickname = parts.lastOrNull() ?: trimmed
    return if (nickname.length >= 4) nickname else trimmed.take(12)
}

