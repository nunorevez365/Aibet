package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Warning
import com.example.quant.BasketballHandicapEvaluation
import com.example.quant.BasketballMatchAnalysis
import com.example.quant.BasketballQuantEngine
import com.example.quant.BetclicLiveAlternative
import com.example.quant.BookieLineEvaluation
import com.example.quant.BookieLineVerdict
import com.example.quant.FootballLineScope
import com.example.quant.HalfTimeProfile
import com.example.quant.HandicapLineEvaluation
import com.example.quant.LiveBasketballPeriodBreakdown
import com.example.quant.LiveBasketballTelemetry
import com.example.quant.LiveFootballTelemetry
import com.example.quant.LiveTennisTelemetry
import com.example.quant.MatchQuantAnalysis
import com.example.quant.ProTipsterEngine
import com.example.quant.SecondHalf1X2Result
import com.example.quant.SportMode
import com.example.quant.TennisMatchAnalysis
import com.example.quant.TennisQuantEngine
import com.example.ui.QuantFormatters
import com.example.ui.loc
import com.example.ui.theme.MonoFontFamily
import com.example.ui.tr
import java.util.Locale

private enum class BasketballCheckerTab(val label: String) {
    TOTAL_POINTS("Total Pontos"),
    FULL_HANDICAP("Handicap"),
    SECOND_HALF("2.ª Parte"),
    TEAM_TOTALS("Pts Equipa")
}

private enum class FootballCheckerMode(val label: String) {
    GOALS("Golos & Partes"),
    HANDICAP("Handicap ±")
}

private enum class TennisCheckerTab(val label: String) {
    TOTAL_GAMES("Total Jogos"),
    GAME_HANDICAP("HC Jogos"),
    SET_HANDICAP("HC Sets")
}

/**
 * Interactive "Testar Linha Real da Betclic (Anti-Armadilha)" for Basketball.
 * Covers Total Points, Full-Game Handicap, 2nd-Half Handicap & 1X2 (the exact markets Betclic keeps open
 * when Totals are locked), plus a ranked "Plano B Betclic" alternatives list.
 */
@Composable
fun BasketballBookieLineCheckerCard(
    analysis: BasketballMatchAnalysis,
    live: LiveBasketballTelemetry,
    breakdown: LiveBasketballPeriodBreakdown = remember(analysis, live) {
        ProTipsterEngine.computeLiveBasketballPeriodBreakdown(analysis, live)
    },
    modifier: Modifier = Modifier
) {
    val whatsAppPublisher = LocalWhatsAppTipPublisher.current
    var selectedTab by remember(analysis.rawMatch.id) { mutableStateOf(BasketballCheckerTab.TOTAL_POINTS) }

    val defaultTotalLine = remember(analysis.rawMatch.id, live.isLive, live.liveProjectedTotal) {
        BasketballQuantEngine.roundHalf(
            if (live.isLive) live.liveProjectedTotal else analysis.rawMatch.totalLine
        )
    }
    var selectedLine by remember(analysis.rawMatch.id, live.isLive) { mutableDoubleStateOf(defaultTotalLine) }

    val defaultFullSpread = remember(analysis.rawMatch.id, live.isLive, breakdown.finalProjectedHome, breakdown.finalProjectedAway) {
        BasketballQuantEngine.roundHalf(-(breakdown.finalProjectedHome - breakdown.finalProjectedAway))
    }
    var selectedFullSpread by remember(analysis.rawMatch.id, live.isLive) { mutableDoubleStateOf(defaultFullSpread) }

    val default2HSpread = remember(analysis.rawMatch.id, live.isLive, breakdown.live2HProjectedHome, breakdown.live2HProjectedAway) {
        BasketballQuantEngine.roundHalf(-(breakdown.live2HProjectedHome - breakdown.live2HProjectedAway))
    }
    var selected2HSpread by remember(analysis.rawMatch.id, live.isLive) { mutableDoubleStateOf(default2HSpread) }

    var teamTotalIsHome by remember(analysis.rawMatch.id) { mutableStateOf(true) }
    val defaultTeamLine = remember(analysis.rawMatch.id, teamTotalIsHome, live.isLive, breakdown.finalProjectedHome, breakdown.finalProjectedAway) {
        val rawProj = if (teamTotalIsHome) breakdown.finalProjectedHome else breakdown.finalProjectedAway
        val floorLive = if (!live.isLive) 10.5 else (if (teamTotalIsHome) live.homePts else live.awayPts) + 0.5
        BasketballQuantEngine.roundHalf(kotlin.math.max(rawProj, floorLive))
    }
    var selectedTeamLine by remember(analysis.rawMatch.id, teamTotalIsHome, live.isLive) { mutableDoubleStateOf(defaultTeamLine) }

    var oddInput by remember(analysis.rawMatch.id, selectedTab) { mutableStateOf("") }
    val parsedOdd = oddInput.replace(',', '.').toDoubleOrNull()?.takeIf { it > 1.01 }

    val eval = remember(analysis, live, selectedLine, parsedOdd) {
        ProTipsterEngine.evaluateBasketballCustomLine(
            analysis = analysis,
            live = live,
            targetLine = selectedLine,
            betclicOddOver = parsedOdd,
            betclicOddUnder = parsedOdd
        )
    }
    val ladder = remember(analysis, live) {
        ProTipsterEngine.buildBasketballBookieLadder(analysis, live)
    }
    val fullHcEval = remember(analysis, live, breakdown, selectedFullSpread, parsedOdd) {
        ProTipsterEngine.evaluateBasketballHandicap(
            analysis = analysis,
            live = live,
            breakdown = breakdown,
            homeSpreadLine = selectedFullSpread,
            isSecondHalfOnly = false,
            betclicOddHome = parsedOdd,
            betclicOddAway = parsedOdd
        )
    }
    val secondHalf1X2 = remember(breakdown) {
        ProTipsterEngine.evaluateBasketballSecondHalf1X2(breakdown)
    }
    val secondHalfHcEval = remember(analysis, live, breakdown, selected2HSpread, parsedOdd) {
        ProTipsterEngine.evaluateBasketballHandicap(
            analysis = analysis,
            live = live,
            breakdown = breakdown,
            homeSpreadLine = selected2HSpread,
            isSecondHalfOnly = true,
            betclicOddHome = parsedOdd,
            betclicOddAway = parsedOdd
        )
    }
    val teamTotalEval = remember(analysis, live, breakdown, teamTotalIsHome, selectedTeamLine, parsedOdd) {
        ProTipsterEngine.evaluateBasketballTeamTotal(
            analysis = analysis,
            live = live,
            breakdown = breakdown,
            isHomeTeam = teamTotalIsHome,
            targetLine = selectedTeamLine,
            betclicOddOver = parsedOdd,
            betclicOddUnder = parsedOdd
        )
    }
    val alternatives = remember(analysis, live, breakdown) {
        ProTipsterEngine.buildBetclicBasketballAlternatives(analysis, live, breakdown)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("basketball_bookie_line_checker"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BookieCheckerHeader(
                title = tr("Testar Mercados Reais da Betclic", "Test Real Betclic Markets"),
                subtitle = tr(
                    "A Betclic mexeu nas linhas? Testa Total, Handicap, 2.ª Parte ou Pontos por Equipa com proteção Anti-Armadilha.",
                    "Did Betclic shift the lines? Test Total, Handicap, 2nd Half or Team Points with Anti-Trap protection."
                )
            )

            // 4 Scrollable Market Tabs — zero clipped text on any phone width
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(BasketballCheckerTab.entries) { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("basket_checker_tab_${tab.name.lowercase(Locale.ROOT)}"),
                        label = {
                            Text(
                                text = when (tab) {
                                    BasketballCheckerTab.TOTAL_POINTS -> tr("Total Pontos", "Total Points")
                                    BasketballCheckerTab.FULL_HANDICAP -> tr("Handicap", "Handicap")
                                    BasketballCheckerTab.SECOND_HALF -> tr("2.ª Parte", "2nd Half")
                                    BasketballCheckerTab.TEAM_TOTALS -> tr("Pts Equipa", "Team Pts")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.secondary
                        )
                    )
                }
            }

            when (selectedTab) {
                BasketballCheckerTab.TOTAL_POINTS -> {
                    // Interactive Line Stepper (-2 / -1 / Value / +1 / +2)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepLineButton(
                            label = "-2",
                            onClick = { selectedLine = BasketballQuantEngine.roundHalf((selectedLine - 2.0).coerceAtLeast(10.5)) },
                            testTag = "basket_checker_minus2"
                        )
                        StepLineButton(
                            label = "-1",
                            onClick = { selectedLine = BasketballQuantEngine.roundHalf((selectedLine - 1.0).coerceAtLeast(10.5)) },
                            testTag = "basket_checker_minus1"
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = tr("Linha Betclic", "Betclic Line"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f pts", selectedLine),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        StepLineButton(
                            label = "+1",
                            onClick = { selectedLine = BasketballQuantEngine.roundHalf((selectedLine + 1.0).coerceAtMost(320.5)) },
                            testTag = "basket_checker_plus1"
                        )
                        StepLineButton(
                            label = "+2",
                            onClick = { selectedLine = BasketballQuantEngine.roundHalf((selectedLine + 2.0).coerceAtMost(320.5)) },
                            testTag = "basket_checker_plus2"
                        )
                    }

                    BookieOddOptionalInput(
                        value = oddInput,
                        onValueChange = { oddInput = it },
                        testTag = "basket_checker_odd_input"
                    )

                    BookieEvaluationResultPanel(
                        eval = eval,
                        overLabel = "${tr("MAIS", "OVER")} ${String.format(Locale.US, "%.1f", eval.line)}",
                        underLabel = "${tr("MENOS", "UNDER")} ${String.format(Locale.US, "%.1f", eval.line)}",
                        onSharePick = if (whatsAppPublisher != null) {
                            {
                                val pickOver = eval.probOver >= eval.probUnder
                                val lineStr = String.format(Locale.US, "%.1f", eval.line)
                                val prob = if (pickOver) eval.probOver else eval.probUnder
                                val fairOdd = if (pickOver) eval.fairOddOver else eval.fairOddUnder
                                whatsAppPublisher(
                                    WhatsAppTipDraft(
                                        sport = SportMode.BASKETBALL,
                                        matchId = analysis.rawMatch.id,
                                        competition = analysis.rawMatch.competicao,
                                        matchTitle = "${analysis.rawMatch.equipaCasa} vs ${analysis.rawMatch.equipaFora}",
                                        selectionLabel = if (pickOver) "Total Pontos: Mais $lineStr" else "Total Pontos: Menos $lineStr",
                                        odd = parsedOdd ?: fairOdd,
                                        fairMinOdd = fairOdd,
                                        probability = prob,
                                        isLive = analysis.rawMatch.isLive,
                                        liveScoreOrTime = if (analysis.rawMatch.isLive) "LIVE ${analysis.rawMatch.liveScoreText}".trim() else analysis.rawMatch.dataHoraWet,
                                        stake = 0.0
                                    )
                                )
                            }
                        } else null
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Realistic Betclic Window Ladder (-6 to +6 pts)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr("Janela Realista Betclic (toca para testar):", "Realistic Betclic Window (tap to test):"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ladder.forEach { rowEval ->
                            val isCurrent = rowEval.line == selectedLine
                            val isGood = rowEval.verdict != BookieLineVerdict.BOOKIE_TRAP
                            val rowAccent = when (rowEval.verdict) {
                                BookieLineVerdict.BET_OVER -> MaterialTheme.colorScheme.primary
                                BookieLineVerdict.BET_UNDER -> MaterialTheme.colorScheme.secondary
                                BookieLineVerdict.BOOKIE_TRAP -> MaterialTheme.colorScheme.error
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedLine = rowEval.line }
                                    .testTag("basket_ladder_${rowEval.line}"),
                                shape = RoundedCornerShape(8.dp),
                                color = if (isCurrent) {
                                    rowAccent.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                                },
                                border = BorderStroke(
                                    width = if (isCurrent) 1.2.dp else 0.8.dp,
                                    color = if (isCurrent) rowAccent else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f pts", rowEval.line),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${tr("Mais", "Over")} ${QuantFormatters.percent(rowEval.probOver)} | ${tr("Menos", "Under")} ${QuantFormatters.percent(rowEval.probUnder)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = when (rowEval.verdict) {
                                            BookieLineVerdict.BET_OVER -> "${tr("MAIS", "OVER")} ≥@${QuantFormatters.odd(rowEval.fairOddOver)}"
                                            BookieLineVerdict.BET_UNDER -> "${tr("MENOS", "UNDER")} ≥@${QuantFormatters.odd(rowEval.fairOddUnder)}"
                                            BookieLineVerdict.BOOKIE_TRAP -> tr("EVITAR", "AVOID")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isGood) rowAccent else MaterialTheme.colorScheme.error,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                BasketballCheckerTab.FULL_HANDICAP -> {
                    val spreadSign = if (selectedFullSpread > 0) "+${String.format(Locale.US, "%.1f", selectedFullSpread)}" else String.format(Locale.US, "%.1f", selectedFullSpread)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepLineButton(
                            label = "-2",
                            onClick = { selectedFullSpread = BasketballQuantEngine.roundHalf((selectedFullSpread - 2.0).coerceAtLeast(-40.5)) },
                            testTag = "basket_hc_full_minus2"
                        )
                        StepLineButton(
                            label = "-1",
                            onClick = { selectedFullSpread = BasketballQuantEngine.roundHalf((selectedFullSpread - 1.0).coerceAtLeast(-40.5)) },
                            testTag = "basket_hc_full_minus1"
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = tr("Handicap Casa", "Home Handicap"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = spreadSign,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        StepLineButton(
                            label = "+1",
                            onClick = { selectedFullSpread = BasketballQuantEngine.roundHalf((selectedFullSpread + 1.0).coerceAtMost(40.5)) },
                            testTag = "basket_hc_full_plus1"
                        )
                        StepLineButton(
                            label = "+2",
                            onClick = { selectedFullSpread = BasketballQuantEngine.roundHalf((selectedFullSpread + 2.0).coerceAtMost(40.5)) },
                            testTag = "basket_hc_full_plus2"
                        )
                    }

                    BookieOddOptionalInput(
                        value = oddInput,
                        onValueChange = { oddInput = it },
                        testTag = "basket_hc_full_odd_input"
                    )

                    BasketballHandicapResultPanel(
                        eval = fullHcEval,
                        homeTeam = analysis.rawMatch.equipaCasa,
                        awayTeam = analysis.rawMatch.equipaFora
                    )
                }

                BasketballCheckerTab.SECOND_HALF -> {
                    // 1. Segunda Parte — Resultado (1X2) (mirrors Betclic.pt live market)
                    SecondHalf1X2Panel(
                        result = secondHalf1X2,
                        homeTeam = analysis.rawMatch.equipaCasa,
                        awayTeam = analysis.rawMatch.equipaFora,
                        isLive = live.isLive
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 2. Segunda Parte — Resultado Handicap
                    Text(
                        text = tr("Segunda Parte — Resultado Handicap", "Second Half — Handicap Result"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val spread2HSign = if (selected2HSpread > 0) "+${String.format(Locale.US, "%.1f", selected2HSpread)}" else String.format(Locale.US, "%.1f", selected2HSpread)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepLineButton(
                            label = "-1",
                            onClick = { selected2HSpread = BasketballQuantEngine.roundHalf((selected2HSpread - 1.0).coerceAtLeast(-25.5)) },
                            testTag = "basket_hc_2h_minus1"
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = tr("HC Casa 2.ª Parte", "Home 2nd Half HC"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = spread2HSign,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        StepLineButton(
                            label = "+1",
                            onClick = { selected2HSpread = BasketballQuantEngine.roundHalf((selected2HSpread + 1.0).coerceAtMost(25.5)) },
                            testTag = "basket_hc_2h_plus1"
                        )
                    }

                    // Quick Betclic 2nd-Half Handicap Chips
                    val quick2HSpreads = remember(default2HSpread) {
                        val base = listOf(-4.5, -3.5, -2.5, -1.5, 1.5, 2.5, 3.5, 4.5)
                        (base + listOf(
                            BasketballQuantEngine.roundHalf(default2HSpread - 2.0),
                            default2HSpread,
                            BasketballQuantEngine.roundHalf(default2HSpread + 2.0)
                        )).distinct().sorted()
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(quick2HSpreads) { sp ->
                            val lbl = if (sp > 0) "+${String.format(Locale.US, "%.1f", sp)}" else String.format(Locale.US, "%.1f", sp)
                            FilterChip(
                                selected = selected2HSpread == sp,
                                onClick = { selected2HSpread = sp },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("basket_2h_chip_$sp"),
                                label = {
                                    Text(
                                        text = "${tr("Casa", "Home")} $lbl",
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.tertiary
                                )
                            )
                        }
                    }

                    BookieOddOptionalInput(
                        value = oddInput,
                        onValueChange = { oddInput = it },
                        testTag = "basket_hc_2h_odd_input"
                    )

                    BasketballHandicapResultPanel(
                        eval = secondHalfHcEval,
                        homeTeam = analysis.rawMatch.equipaCasa,
                        awayTeam = analysis.rawMatch.equipaFora
                    )
                }

                BasketballCheckerTab.TEAM_TOTALS -> {
                    val minTeamFloor = if (!live.isLive) 15.5 else ((if (teamTotalIsHome) live.homePts else live.awayPts) + 0.5)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = teamTotalIsHome,
                            onClick = { teamTotalIsHome = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("basket_team_total_home"),
                            label = {
                                Text(
                                    text = "${tr("Casa", "Home")}: ${analysis.rawMatch.equipaCasa.take(12)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                        FilterChip(
                            selected = !teamTotalIsHome,
                            onClick = { teamTotalIsHome = false },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("basket_team_total_away"),
                            label = {
                                Text(
                                    text = "${tr("Fora", "Away")}: ${analysis.rawMatch.equipaFora.take(12)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.tertiary
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepLineButton(
                            label = "-2",
                            onClick = { selectedTeamLine = BasketballQuantEngine.roundHalf((selectedTeamLine - 2.0).coerceAtLeast(minTeamFloor)) },
                            testTag = "basket_team_minus2"
                        )
                        StepLineButton(
                            label = "-1",
                            onClick = { selectedTeamLine = BasketballQuantEngine.roundHalf((selectedTeamLine - 1.0).coerceAtLeast(minTeamFloor)) },
                            testTag = "basket_team_minus1"
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = tr("Linha Equipa", "Team Line"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f pts", selectedTeamLine),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        StepLineButton(
                            label = "+1",
                            onClick = { selectedTeamLine = BasketballQuantEngine.roundHalf((selectedTeamLine + 1.0).coerceAtMost(185.5)) },
                            testTag = "basket_team_plus1"
                        )
                        StepLineButton(
                            label = "+2",
                            onClick = { selectedTeamLine = BasketballQuantEngine.roundHalf((selectedTeamLine + 2.0).coerceAtMost(185.5)) },
                            testTag = "basket_team_plus2"
                        )
                    }

                    BookieOddOptionalInput(
                        value = oddInput,
                        onValueChange = { oddInput = it },
                        testTag = "basket_team_odd_input"
                    )

                    BookieEvaluationResultPanel(
                        eval = teamTotalEval,
                        overLabel = "${tr("MAIS", "OVER")} ${String.format(Locale.US, "%.1f", teamTotalEval.line)}",
                        underLabel = "${tr("MENOS", "UNDER")} ${String.format(Locale.US, "%.1f", teamTotalEval.line)}",
                        onSharePick = if (whatsAppPublisher != null) {
                            {
                                val pickOver = teamTotalEval.probOver >= teamTotalEval.probUnder
                                val teamName = if (teamTotalIsHome) analysis.rawMatch.equipaCasa else analysis.rawMatch.equipaFora
                                val lineStr = String.format(Locale.US, "%.1f", teamTotalEval.line)
                                val prob = if (pickOver) teamTotalEval.probOver else teamTotalEval.probUnder
                                val fairOdd = if (pickOver) teamTotalEval.fairOddOver else teamTotalEval.fairOddUnder
                                whatsAppPublisher(
                                    WhatsAppTipDraft(
                                        sport = SportMode.BASKETBALL,
                                        matchId = analysis.rawMatch.id,
                                        competition = analysis.rawMatch.competicao,
                                        matchTitle = "${analysis.rawMatch.equipaCasa} vs ${analysis.rawMatch.equipaFora}",
                                        selectionLabel = if (pickOver) "$teamName • Mais $lineStr pts" else "$teamName • Menos $lineStr pts",
                                        odd = parsedOdd ?: fairOdd,
                                        fairMinOdd = fairOdd,
                                        probability = prob,
                                        isLive = analysis.rawMatch.isLive,
                                        liveScoreOrTime = if (analysis.rawMatch.isLive) "LIVE ${analysis.rawMatch.liveScoreText}".trim() else analysis.rawMatch.dataHoraWet,
                                        stake = 0.0
                                    )
                                )
                            }
                        } else null
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Plano B: Open Betclic Live Alternatives
            BetclicPlanoBAlternativesSection(
                alternatives = alternatives,
                onSelectAlternative = { alt ->
                    selectedTab = when {
                        alt.marketTag.contains("2.ª Parte", ignoreCase = true) -> BasketballCheckerTab.SECOND_HALF
                        alt.marketTag.contains("Handicap Final", ignoreCase = true) -> BasketballCheckerTab.FULL_HANDICAP
                        else -> BasketballCheckerTab.TOTAL_POINTS
                    }
                },
                onShareAlternative = if (whatsAppPublisher != null) {
                    { alt ->
                        whatsAppPublisher(
                            WhatsAppTipDraft(
                                sport = SportMode.BASKETBALL,
                                matchId = analysis.rawMatch.id,
                                competition = analysis.rawMatch.competicao,
                                matchTitle = "${analysis.rawMatch.equipaCasa} vs ${analysis.rawMatch.equipaFora}",
                                selectionLabel = "${alt.marketTag}: ${alt.pickLabel}",
                                odd = alt.fairOdd,
                                fairMinOdd = alt.fairOdd,
                                probability = alt.probability,
                                isLive = analysis.rawMatch.isLive,
                                liveScoreOrTime = if (analysis.rawMatch.isLive) "LIVE ${analysis.rawMatch.liveScoreText}".trim() else analysis.rawMatch.dataHoraWet,
                                stake = 0.0,
                                note = alt.reason
                            )
                        )
                    }
                } else null
            )
        }
    }
}

@Composable
private fun SecondHalf1X2Panel(
    result: SecondHalf1X2Result,
    homeTeam: String,
    awayTeam: String,
    isLive: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("Segunda Parte — Resultado (1X2)", "Second Half — Result (1X2)"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (isLive) {
                    "${tr("Atual", "Current")} ${result.current2HHome}-${result.current2HAway} • Proj. ${String.format(Locale.US, "%.1f-%.1f", result.proj2HHome, result.proj2HAway)}"
                } else {
                    "Proj. ${String.format(Locale.US, "%.1f-%.1f", result.proj2HHome, result.proj2HAway)}"
                },
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SecondHalfOutcomeTile(
                title = homeTeam.take(12),
                prob = result.probHome2H,
                fairOdd = result.fairOddHome,
                highlighted = result.probHome2H >= 0.58 && result.probHome2H >= result.probAway2H,
                modifier = Modifier.weight(1f)
            )
            SecondHalfOutcomeTile(
                title = tr("Empate", "Draw"),
                prob = result.probDraw2H,
                fairOdd = result.fairOddDraw,
                highlighted = false,
                modifier = Modifier.weight(0.85f)
            )
            SecondHalfOutcomeTile(
                title = awayTeam.take(12),
                prob = result.probAway2H,
                fairOdd = result.fairOddAway,
                highlighted = result.probAway2H >= 0.58 && result.probAway2H > result.probHome2H,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SecondHalfOutcomeTile(
    title: String,
    prob: Double,
    fairOdd: Double,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
        },
        border = BorderStroke(
            width = if (highlighted) 1.2.dp else 0.8.dp,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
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
                text = QuantFormatters.percent(prob),
                style = MaterialTheme.typography.titleSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "≥@${QuantFormatters.odd(fairOdd)}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun BasketballHandicapResultPanel(
    eval: BasketballHandicapEvaluation,
    homeTeam: String,
    awayTeam: String
) {
    val homeFrac = eval.probHomeCovers.toFloat().coerceIn(0.05f, 0.95f)
    val homeSign = if (eval.homeSpreadLine > 0) "+${String.format(Locale.US, "%.1f", eval.homeSpreadLine)}" else String.format(Locale.US, "%.1f", eval.homeSpreadLine)
    val awaySpread = -eval.homeSpreadLine
    val awaySign = if (awaySpread > 0) "+${String.format(Locale.US, "%.1f", awaySpread)}" else String.format(Locale.US, "%.1f", awaySpread)
    val verdictAccent = if (eval.isTrap) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val verdictContainer = if (eval.isTrap) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${homeTeam.take(11)} $homeSign: ${QuantFormatters.percent(eval.probHomeCovers)} (≥@${QuantFormatters.odd(eval.fairOddHome)})",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${awayTeam.take(11)} $awaySign: ${QuantFormatters.percent(eval.probAwayCovers)} (≥@${QuantFormatters.odd(eval.fairOddAway)})",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(5.dp))
        ) {
            Box(
                modifier = Modifier
                    .weight(homeFrac)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
            )
            Box(
                modifier = Modifier
                    .weight(1f - homeFrac)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.secondary)
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = verdictContainer,
            border = BorderStroke(1.2.dp, verdictAccent.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = if (eval.isTrap) Icons.Filled.Block else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = verdictAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = loc(eval.verdictTitle),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = verdictAccent
                    )
                }
                Text(
                    text = loc(eval.verdictDetail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (eval.edgeAtOdd != null) {
                    val edgePct = eval.edgeAtOdd * 100.0
                    val edgeText = if (edgePct >= 0.0) {
                        "${tr("Valor Real nessa Odd Betclic", "Real Edge at this Betclic Odd")}: +${String.format(Locale.US, "%.1f%%", edgePct)} (${tr("A favor de ti!", "In your favor!")})"
                    } else {
                        "${tr("Margem da Casa nessa Odd", "House Margin at this Odd")}: ${String.format(Locale.US, "%.1f%%", edgePct)} (${tr("Casa em vantagem", "Bookie advantage")})"
                    }
                    Text(
                        text = edgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (edgePct >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun BetclicPlanoBAlternativesSection(
    alternatives: List<BetclicLiveAlternative>,
    onSelectAlternative: (BetclicLiveAlternative) -> Unit,
    onShareAlternative: ((BetclicLiveAlternative) -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = tr("Plano B: Alternativas Abertas na Betclic", "Plan B: Open Betclic Alternatives"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.tertiary
            )
            Text(
                text = tr(
                    "Toca para testar no verificador ou no ícone de envio para copiar/WhatsApp:",
                    "Tap to test in checker or tap the send icon to copy/WhatsApp:"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        alternatives.forEachIndexed { idx, alt ->
            val accent = if (alt.probability >= 0.68) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelectAlternative(alt) }
                    .testTag("basket_planob_alt_$idx"),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = if (onShareAlternative != null) 4.dp else 12.dp, top = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = loc(alt.marketTag),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Text(
                            text = loc(alt.pickLabel),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = loc(alt.reason),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = QuantFormatters.percent(alt.probability),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent
                        )
                        Text(
                            text = "≥@${QuantFormatters.odd(alt.fairOdd)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (onShareAlternative != null) {
                        IconButton(
                            onClick = { onShareAlternative(alt) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("planob_share_alt_$idx")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = tr("Copiar / WhatsApp", "Copy / WhatsApp"),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Anti-Trap Warning for Par/Ímpar (@1.66)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = tr(
                        "Evita sempre 'Par/Ímpar' na Betclic (@1.66 = moeda ao ar 50/50 com margem máxima para a casa).",
                        "Always avoid 'Odd/Even' on Betclic (@1.66 = 50/50 coin flip with maximum house margin)."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * Interactive "Testar Mercados Reais da Betclic" for Football:
 * - Mode 1: Golos & Partes (Jogo Todo, 1.ª Parte, 2.ª Parte, Golos Casa, Golos Fora) — live-filtered so settled lines NEVER show!
 * - Mode 2: Handicap Futebol (±0.5, ±1.5, ±2.5) powered by exact Dixon-Coles / live Poisson matrix.
 * - Ranked "Plano B Betclic Futebol" alternatives.
 */
@Composable
fun FootballBookieLineCheckerCard(
    analysis: MatchQuantAnalysis,
    halfProfile: HalfTimeProfile,
    live: LiveFootballTelemetry,
    modifier: Modifier = Modifier
) {
    val whatsAppPublisher = LocalWhatsAppTipPublisher.current
    var checkerMode by remember(analysis.rawMatch.id) { mutableStateOf(FootballCheckerMode.GOALS) }
    val defaultScope = remember(analysis.rawMatch.id, live.isLive, live.isFirstHalf) {
        if (live.isLive && live.isFirstHalf) FootballLineScope.FIRST_HALF else FootballLineScope.FULL_MATCH
    }
    var selectedScope by remember(analysis.rawMatch.id) { mutableStateOf(defaultScope) }

    val availableLines = remember(selectedScope, live.isLive, live.homeGoals, live.awayGoals, live.isFirstHalf) {
        val currentForScope = when {
            !live.isLive -> 0
            selectedScope == FootballLineScope.FULL_MATCH -> live.homeGoals + live.awayGoals
            selectedScope == FootballLineScope.FIRST_HALF -> live.homeGoals + live.awayGoals
            selectedScope == FootballLineScope.SECOND_HALF -> 0
            selectedScope == FootballLineScope.HOME_TEAM -> live.homeGoals
            else -> live.awayGoals
        }
        val base = when (selectedScope) {
            FootballLineScope.FULL_MATCH -> listOf(0.5, 1.5, 2.5, 3.5, 4.5, 5.5, 6.5, 7.5)
            FootballLineScope.FIRST_HALF, FootballLineScope.SECOND_HALF -> listOf(0.5, 1.5, 2.5, 3.5, 4.5)
            FootballLineScope.HOME_TEAM, FootballLineScope.AWAY_TEAM -> listOf(0.5, 1.5, 2.5, 3.5, 4.5, 5.5)
        }
        val openOnly = if (live.isLive) base.filter { it > currentForScope.toDouble() } else base
        openOnly.ifEmpty { listOf(currentForScope + 0.5, currentForScope + 1.5, currentForScope + 2.5) }
    }

    var selectedLine by remember(analysis.rawMatch.id, selectedScope, availableLines) {
        val desired = when (selectedScope) {
            FootballLineScope.FULL_MATCH -> if (live.isLive) (live.homeGoals + live.awayGoals) + 0.5 else 2.5
            FootballLineScope.FIRST_HALF -> if (live.isLive && live.isFirstHalf) (live.homeGoals + live.awayGoals) + 0.5 else 0.5
            FootballLineScope.SECOND_HALF -> 0.5
            FootballLineScope.HOME_TEAM -> if (live.isLive) live.homeGoals + 0.5 else 1.5
            FootballLineScope.AWAY_TEAM -> if (live.isLive) live.awayGoals + 0.5 else 0.5
        }
        mutableDoubleStateOf(availableLines.firstOrNull { it >= desired } ?: availableLines.first())
    }

    val footballHcPresets = remember { listOf(-2.5, -1.5, -0.5, 0.5, 1.5, 2.5) }
    val defaultFootballHc = remember(analysis.rawMatch.id, live.isLive, live.homeGoals, live.awayGoals) {
        val pHome = if (live.isLive) live.liveProb1 else analysis.prob1
        val pAway = if (live.isLive) live.liveProb2 else analysis.prob2
        when {
            pHome >= 0.62 -> -0.5
            pAway >= 0.62 -> 0.5
            pHome >= pAway -> -0.5
            else -> 0.5
        }
    }
    var selectedFootballHc by remember(analysis.rawMatch.id) { mutableDoubleStateOf(defaultFootballHc) }

    var oddInput by remember(analysis.rawMatch.id, checkerMode, selectedScope) { mutableStateOf("") }
    val parsedOdd = oddInput.replace(',', '.').toDoubleOrNull()?.takeIf { it > 1.01 }

    val eval = remember(analysis, halfProfile, live, selectedLine, selectedScope, parsedOdd) {
        ProTipsterEngine.evaluateFootballGoalLine(
            analysis = analysis,
            halfProfile = halfProfile,
            live = live,
            targetLine = selectedLine,
            scope = selectedScope,
            betclicOddOver = parsedOdd,
            betclicOddUnder = parsedOdd
        )
    }
    val hcEval = remember(analysis, halfProfile, live, selectedFootballHc, parsedOdd) {
        ProTipsterEngine.evaluateFootballHandicap(
            analysis = analysis,
            halfProfile = halfProfile,
            live = live,
            homeHandicapLine = selectedFootballHc,
            betclicOddHome = parsedOdd,
            betclicOddAway = parsedOdd
        )
    }
    val alternatives = remember(analysis, halfProfile, live) {
        ProTipsterEngine.buildBetclicFootballAlternatives(analysis, halfProfile, live)
    }

    val homeShort = analysis.rawMatch.equipaCasa.take(10)
    val awayShort = analysis.rawMatch.equipaFora.take(10)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("football_bookie_line_checker"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BookieCheckerHeader(
                title = tr("Verificador Betclic (Golos, Partes & Handicap)", "Betclic Checker (Goals, Halves & Handicap)"),
                subtitle = tr(
                    "Testa a linha exata ou handicap aberto na Betclic — já filtrado acima do marcador live, com Plano B automático.",
                    "Test the exact line or open handicap on Betclic — already filtered above the live score, with automatic Plan B."
                )
            )

            // Mode Toggle: Golos & Partes | Handicap ±
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FootballCheckerMode.entries.forEach { mode ->
                    FilterChip(
                        selected = checkerMode == mode,
                        onClick = { checkerMode = mode },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("football_checker_mode_${mode.name.lowercase(Locale.ROOT)}"),
                        label = {
                            Text(
                                text = when (mode) {
                                    FootballCheckerMode.GOALS -> tr("Golos & Partes", "Goals & Halves")
                                    FootballCheckerMode.HANDICAP -> tr("Handicap ±", "Handicap ±")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.secondary
                        )
                    )
                }
            }

            if (checkerMode == FootballCheckerMode.GOALS) {
                // Scope chips (Jogo Todo / 1.ª Parte / 2.ª Parte / Golos Casa / Golos Fora)
                val visibleScopes = remember(live.isLive, live.isFirstHalf) {
                    if (live.isLive && !live.isFirstHalf) {
                        FootballLineScope.entries.filter { it != FootballLineScope.FIRST_HALF }
                    } else {
                        FootballLineScope.entries
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(visibleScopes) { scope ->
                        val chipText = when (scope) {
                            FootballLineScope.HOME_TEAM -> "${tr("Casa", "Home")} ($homeShort)"
                            FootballLineScope.AWAY_TEAM -> "${tr("Fora", "Away")} ($awayShort)"
                            else -> loc(scope.label)
                        }
                        FilterChip(
                            selected = selectedScope == scope,
                            onClick = { selectedScope = scope },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("football_scope_${scope.name.lowercase(Locale.ROOT)}"),
                            label = {
                                Text(
                                    text = chipText,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.secondary
                            )
                        )
                    }
                }

                // Live-filtered Goal line chips (only strictly open lines!)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableLines) { line ->
                        FilterChip(
                            selected = selectedLine == line,
                            onClick = { selectedLine = line },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("football_line_$line"),
                            label = {
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", line)} ${tr("golos", "goals")}",
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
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

                BookieOddOptionalInput(
                    value = oddInput,
                    onValueChange = { oddInput = it },
                    testTag = "football_checker_odd_input"
                )

                BookieEvaluationResultPanel(
                    eval = eval,
                    overLabel = "${tr("ACIMA", "OVER")} ${String.format(Locale.US, "%.1f", eval.line)}",
                    underLabel = "${tr("ABAIXO", "UNDER")} ${String.format(Locale.US, "%.1f", eval.line)}",
                    onSharePick = if (whatsAppPublisher != null) {
                        {
                            val pickOver = eval.probOver >= eval.probUnder
                            val lineStr = String.format(Locale.US, "%.1f", eval.line)
                            val scopeLabel = when (selectedScope) {
                                FootballLineScope.FULL_MATCH -> "Jogo Todo"
                                FootballLineScope.FIRST_HALF -> "1.ª Parte"
                                FootballLineScope.SECOND_HALF -> "2.ª Parte"
                                FootballLineScope.HOME_TEAM -> analysis.rawMatch.equipaCasa
                                FootballLineScope.AWAY_TEAM -> analysis.rawMatch.equipaFora
                            }
                            val prob = if (pickOver) eval.probOver else eval.probUnder
                            val fairOdd = if (pickOver) eval.fairOddOver else eval.fairOddUnder
                            whatsAppPublisher(
                                WhatsAppTipDraft(
                                    sport = SportMode.FOOTBALL,
                                    matchId = analysis.rawMatch.id,
                                    competition = analysis.rawMatch.competicao,
                                    matchTitle = "${analysis.rawMatch.equipaCasa} vs ${analysis.rawMatch.equipaFora}",
                                    selectionLabel = "$scopeLabel • ${if (pickOver) "Mais" else "Menos"} $lineStr Golos",
                                    odd = parsedOdd ?: fairOdd,
                                    fairMinOdd = fairOdd,
                                    probability = prob,
                                    isLive = analysis.rawMatch.isLive,
                                    liveScoreOrTime = if (analysis.rawMatch.isLive) "LIVE ${analysis.rawMatch.liveScoreText}".trim() else analysis.rawMatch.dataHoraWet,
                                    stake = 0.0
                                )
                            )
                        }
                    } else null
                )
            } else {
                // Football Handicap Mode (±0.5, ±1.5, ±2.5)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(footballHcPresets) { hc ->
                        val sign = if (hc > 0) "+${String.format(Locale.US, "%.1f", hc)}" else String.format(Locale.US, "%.1f", hc)
                        FilterChip(
                            selected = selectedFootballHc == hc,
                            onClick = { selectedFootballHc = hc },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("football_hc_$hc"),
                            label = {
                                Text(
                                    text = "${tr("Casa", "Home")} $sign",
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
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

                BookieOddOptionalInput(
                    value = oddInput,
                    onValueChange = { oddInput = it },
                    testTag = "football_hc_odd_input"
                )

                GenericHandicapResultPanel(
                    eval = hcEval,
                    onSharePick = if (whatsAppPublisher != null) {
                        {
                            val pickA = hcEval.probSideA >= hcEval.probSideB
                            val sideLabel = if (pickA) hcEval.sideALabel else hcEval.sideBLabel
                            val prob = if (pickA) hcEval.probSideA else hcEval.probSideB
                            val fairOdd = if (pickA) hcEval.fairOddA else hcEval.fairOddB
                            whatsAppPublisher(
                                WhatsAppTipDraft(
                                    sport = SportMode.FOOTBALL,
                                    matchId = analysis.rawMatch.id,
                                    competition = analysis.rawMatch.competicao,
                                    matchTitle = "${analysis.rawMatch.equipaCasa} vs ${analysis.rawMatch.equipaFora}",
                                    selectionLabel = "Handicap: $sideLabel",
                                    odd = parsedOdd ?: fairOdd,
                                    fairMinOdd = fairOdd,
                                    probability = prob,
                                    isLive = analysis.rawMatch.isLive,
                                    liveScoreOrTime = if (analysis.rawMatch.isLive) "LIVE ${analysis.rawMatch.liveScoreText}".trim() else analysis.rawMatch.dataHoraWet,
                                    stake = 0.0
                                )
                            )
                        }
                    } else null
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            BetclicPlanoBAlternativesSection(
                alternatives = alternatives,
                onSelectAlternative = { alt ->
                    checkerMode = if (alt.marketTag.contains("Handicap", ignoreCase = true)) {
                        FootballCheckerMode.HANDICAP
                    } else {
                        FootballCheckerMode.GOALS
                    }
                },
                onShareAlternative = if (whatsAppPublisher != null) {
                    { alt ->
                        whatsAppPublisher(
                            WhatsAppTipDraft(
                                sport = SportMode.FOOTBALL,
                                matchId = analysis.rawMatch.id,
                                competition = analysis.rawMatch.competicao,
                                matchTitle = "${analysis.rawMatch.equipaCasa} vs ${analysis.rawMatch.equipaFora}",
                                selectionLabel = "${alt.marketTag}: ${alt.pickLabel}",
                                odd = alt.fairOdd,
                                fairMinOdd = alt.fairOdd,
                                probability = alt.probability,
                                isLive = analysis.rawMatch.isLive,
                                liveScoreOrTime = if (analysis.rawMatch.isLive) "LIVE ${analysis.rawMatch.liveScoreText}".trim() else analysis.rawMatch.dataHoraWet,
                                stake = 0.0,
                                note = alt.reason
                            )
                        )
                    }
                } else null
            )
        }
    }
}

/**
 * Interactive "Verificador Betclic (Ténis)":
 * - Total Jogos (with live played-games floor so settled lines are never shown)
 * - Handicap de Jogos (±1.5..±6.5)
 * - Handicap de Sets (-1.5 / +1.5)
 * - Ranked "Plano B Betclic Ténis" alternatives.
 */
@Composable
fun TennisBookieLineCheckerCard(
    analysis: TennisMatchAnalysis,
    live: LiveTennisTelemetry,
    modifier: Modifier = Modifier
) {
    val whatsAppPublisher = LocalWhatsAppTipPublisher.current
    var selectedTab by remember(analysis.rawMatch.id) { mutableStateOf(TennisCheckerTab.TOTAL_GAMES) }
    val playedLiveGames = remember(analysis.rawMatch.id, analysis.rawMatch.liveScoreText, live.isLive) {
        if (live.isLive) ProTipsterEngine.livePlayedTennisGames(analysis.rawMatch.liveScoreText) else 0
    }
    val minOpenGames = remember(playedLiveGames, live.isLive) {
        if (live.isLive) (playedLiveGames + 0.5).coerceAtLeast(12.5) else 14.5
    }
    val defaultLine = remember(analysis.rawMatch.id, minOpenGames, analysis.expectedTotalGames) {
        BasketballQuantEngine.roundHalf(
            kotlin.math.max(minOpenGames, if (live.isLive) analysis.expectedTotalGames else analysis.rawMatch.totalGamesLine)
        )
    }
    var selectedLine by remember(analysis.rawMatch.id, minOpenGames) { mutableDoubleStateOf(defaultLine) }
    var selectedGameHc by remember(analysis.rawMatch.id) {
        mutableDoubleStateOf(BasketballQuantEngine.roundHalf(analysis.rawMatch.p1GameHandicapLine))
    }
    val setHcOptions = remember(analysis.rawMatch.bestOfSets) {
        if (analysis.rawMatch.bestOfSets >= 5) listOf(-2.5, -1.5, 1.5, 2.5) else listOf(-1.5, 1.5)
    }
    var selectedSetHc by remember(analysis.rawMatch.id) {
        mutableDoubleStateOf(if (analysis.probP1Win >= analysis.probP2Win) -1.5 else 1.5)
    }

    var oddInput by remember(analysis.rawMatch.id, selectedTab) { mutableStateOf("") }
    val parsedOdd = oddInput.replace(',', '.').toDoubleOrNull()?.takeIf { it > 1.01 }

    val gamesEval = remember(analysis, live, selectedLine, parsedOdd) {
        ProTipsterEngine.evaluateTennisGamesLine(
            analysis = analysis,
            targetGamesLine = selectedLine,
            betclicOddOver = parsedOdd,
            betclicOddUnder = parsedOdd,
            live = live
        )
    }
    val gameHcEval = remember(analysis, live, selectedGameHc, parsedOdd) {
        ProTipsterEngine.evaluateTennisHandicap(
            analysis = analysis,
            live = live,
            isSetHandicap = false,
            p1HandicapLine = selectedGameHc,
            betclicOddP1 = parsedOdd,
            betclicOddP2 = parsedOdd
        )
    }
    val setHcEval = remember(analysis, live, selectedSetHc, parsedOdd) {
        ProTipsterEngine.evaluateTennisHandicap(
            analysis = analysis,
            live = live,
            isSetHandicap = true,
            p1HandicapLine = selectedSetHc,
            betclicOddP1 = parsedOdd,
            betclicOddP2 = parsedOdd
        )
    }
    val alternatives = remember(analysis, live) {
        ProTipsterEngine.buildBetclicTennisAlternatives(analysis, live)
    }

    val p1Short = TennisQuantEngine.shortSurname(analysis.rawMatch.jogador1)
    val p2Short = TennisQuantEngine.shortSurname(analysis.rawMatch.jogador2)
    val minOddP1 = (1.0 / (live.liveProbP1Win.coerceIn(0.05, 0.95) * 0.96)).coerceIn(1.05, 25.0)
    val minOddP2 = (1.0 / (live.liveProbP2Win.coerceIn(0.05, 0.95) * 0.96)).coerceIn(1.05, 25.0)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tennis_bookie_line_checker"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BookieCheckerHeader(
                title = tr("Verificador Betclic (Jogos, HC Jogos & Sets)", "Betclic Checker (Games, Game HC & Sets)"),
                subtitle = tr(
                    "Testa Total de Jogos, Handicap de Jogos ou Handicap de Sets abertos na Betclic + Plano B automático.",
                    "Test Total Games, Game Handicap or Set Handicap open on Betclic + automatic Plan B."
                )
            )

            // Minimum Fair Odds for Winner (Anti-Juice Filter)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = tr("Odd Mínima Justa (Vencedor ML)", "Minimum Fair Odd (Match Winner ML)"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$p1Short ≥ @${QuantFormatters.odd(minOddP1)}  |  $p2Short ≥ @${QuantFormatters.odd(minOddP2)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 3 Scrollable Tabs (Total Jogos | HC Jogos | HC Sets)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TennisCheckerTab.entries) { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tennis_checker_tab_${tab.name.lowercase(Locale.ROOT)}"),
                        label = {
                            Text(
                                text = when (tab) {
                                    TennisCheckerTab.TOTAL_GAMES -> tr("Total Jogos", "Total Games")
                                    TennisCheckerTab.GAME_HANDICAP -> tr("HC Jogos", "Game HC")
                                    TennisCheckerTab.SET_HANDICAP -> tr("HC Sets", "Set HC")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.secondary
                        )
                    )
                }
            }

            when (selectedTab) {
                TennisCheckerTab.TOTAL_GAMES -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepLineButton(
                            label = "-1",
                            onClick = { selectedLine = BasketballQuantEngine.roundHalf((selectedLine - 1.0).coerceAtLeast(minOpenGames)) },
                            testTag = "tennis_checker_minus1"
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (live.isLive) {
                                        "${tr("Jogos (atual", "Games (now")}: $playedLiveGames)"
                                    } else {
                                        tr("Total de Jogos Betclic", "Betclic Total Games")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", selectedLine)} ${tr("jogos", "games")}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        StepLineButton(
                            label = "+1",
                            onClick = { selectedLine = BasketballQuantEngine.roundHalf((selectedLine + 1.0).coerceAtMost(56.5)) },
                            testTag = "tennis_checker_plus1"
                        )
                    }

                    BookieOddOptionalInput(
                        value = oddInput,
                        onValueChange = { oddInput = it },
                        testTag = "tennis_checker_odd_input"
                    )

                    BookieEvaluationResultPanel(
                        eval = gamesEval,
                        overLabel = "${tr("MAIS", "OVER")} ${String.format(Locale.US, "%.1f", gamesEval.line)}",
                        underLabel = "${tr("MENOS", "UNDER")} ${String.format(Locale.US, "%.1f", gamesEval.line)}",
                        onSharePick = if (whatsAppPublisher != null) {
                            {
                                val pickOver = gamesEval.probOver >= gamesEval.probUnder
                                val lineStr = String.format(Locale.US, "%.1f", gamesEval.line)
                                val prob = if (pickOver) gamesEval.probOver else gamesEval.probUnder
                                val fairOdd = if (pickOver) gamesEval.fairOddOver else gamesEval.fairOddUnder
                                whatsAppPublisher(
                                    WhatsAppTipDraft(
                                        sport = SportMode.TENNIS,
                                        matchId = analysis.rawMatch.id,
                                        competition = analysis.rawMatch.torneio,
                                        matchTitle = "${analysis.rawMatch.jogador1} vs ${analysis.rawMatch.jogador2}",
                                        selectionLabel = if (pickOver) "Total Jogos: Mais $lineStr" else "Total Jogos: Menos $lineStr",
                                        odd = parsedOdd ?: fairOdd,
                                        fairMinOdd = fairOdd,
                                        probability = prob,
                                        isLive = analysis.rawMatch.isLive,
                                        liveScoreOrTime = if (analysis.rawMatch.isLive) "LIVE ${analysis.rawMatch.liveScoreText}".trim() else analysis.rawMatch.dataHoraWet,
                                        stake = 0.0
                                    )
                                )
                            }
                        } else null
                    )
                }

                TennisCheckerTab.GAME_HANDICAP -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepLineButton(
                            label = "-1",
                            onClick = { selectedGameHc = BasketballQuantEngine.roundHalf((selectedGameHc - 1.0).coerceAtLeast(-9.5)) },
                            testTag = "tennis_hc_minus1"
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Handicap $p1Short",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val hcSign = if (selectedGameHc > 0) "+${String.format(Locale.US, "%.1f", selectedGameHc)}" else String.format(Locale.US, "%.1f", selectedGameHc)
                                Text(
                                    text = "$hcSign ${tr("jogos", "games")}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        StepLineButton(
                            label = "+1",
                            onClick = { selectedGameHc = BasketballQuantEngine.roundHalf((selectedGameHc + 1.0).coerceAtMost(9.5)) },
                            testTag = "tennis_hc_plus1"
                        )
                    }

                    BookieOddOptionalInput(
                        value = oddInput,
                        onValueChange = { oddInput = it },
                        testTag = "tennis_hc_odd_input"
                    )

                    GenericHandicapResultPanel(
                        eval = gameHcEval,
                        onSharePick = if (whatsAppPublisher != null) {
                            {
                                val pickA = gameHcEval.probSideA >= gameHcEval.probSideB
                                val sideLabel = if (pickA) gameHcEval.sideALabel else gameHcEval.sideBLabel
                                val prob = if (pickA) gameHcEval.probSideA else gameHcEval.probSideB
                                val fairOdd = if (pickA) gameHcEval.fairOddA else gameHcEval.fairOddB
                                whatsAppPublisher(
                                    WhatsAppTipDraft(
                                        sport = SportMode.TENNIS,
                                        matchId = analysis.rawMatch.id,
                                        competition = analysis.rawMatch.torneio,
                                        matchTitle = "${analysis.rawMatch.jogador1} vs ${analysis.rawMatch.jogador2}",
                                        selectionLabel = "Handicap Jogos: $sideLabel",
                                        odd = parsedOdd ?: fairOdd,
                                        fairMinOdd = fairOdd,
                                        probability = prob,
                                        isLive = analysis.rawMatch.isLive,
                                        liveScoreOrTime = if (analysis.rawMatch.isLive) "LIVE ${analysis.rawMatch.liveScoreText}".trim() else analysis.rawMatch.dataHoraWet,
                                        stake = 0.0
                                    )
                                )
                            }
                        } else null
                    )
                }

                TennisCheckerTab.SET_HANDICAP -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(setHcOptions) { sHc ->
                            val sign = if (sHc > 0) "+${String.format(Locale.US, "%.1f", sHc)}" else String.format(Locale.US, "%.1f", sHc)
                            FilterChip(
                                selected = selectedSetHc == sHc,
                                onClick = { selectedSetHc = sHc },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tennis_set_hc_$sHc"),
                                label = {
                                    Text(
                                        text = "$p1Short $sign sets",
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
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

                    BookieOddOptionalInput(
                        value = oddInput,
                        onValueChange = { oddInput = it },
                        testTag = "tennis_set_hc_odd_input"
                    )

                    GenericHandicapResultPanel(
                        eval = setHcEval,
                        onSharePick = if (whatsAppPublisher != null) {
                            {
                                val pickA = setHcEval.probSideA >= setHcEval.probSideB
                                val sideLabel = if (pickA) setHcEval.sideALabel else setHcEval.sideBLabel
                                val prob = if (pickA) setHcEval.probSideA else setHcEval.probSideB
                                val fairOdd = if (pickA) setHcEval.fairOddA else setHcEval.fairOddB
                                whatsAppPublisher(
                                    WhatsAppTipDraft(
                                        sport = SportMode.TENNIS,
                                        matchId = analysis.rawMatch.id,
                                        competition = analysis.rawMatch.torneio,
                                        matchTitle = "${analysis.rawMatch.jogador1} vs ${analysis.rawMatch.jogador2}",
                                        selectionLabel = "Handicap Sets: $sideLabel",
                                        odd = parsedOdd ?: fairOdd,
                                        fairMinOdd = fairOdd,
                                        probability = prob,
                                        isLive = analysis.rawMatch.isLive,
                                        liveScoreOrTime = if (analysis.rawMatch.isLive) "LIVE ${analysis.rawMatch.liveScoreText}".trim() else analysis.rawMatch.dataHoraWet,
                                        stake = 0.0
                                    )
                                )
                            }
                        } else null
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            BetclicPlanoBAlternativesSection(
                alternatives = alternatives,
                onSelectAlternative = { alt ->
                    selectedTab = when {
                        alt.marketTag.contains("Sets", ignoreCase = true) -> TennisCheckerTab.SET_HANDICAP
                        alt.marketTag.contains("Jogos", ignoreCase = true) && alt.marketTag.contains("Handicap", ignoreCase = true) -> TennisCheckerTab.GAME_HANDICAP
                        else -> TennisCheckerTab.TOTAL_GAMES
                    }
                },
                onShareAlternative = if (whatsAppPublisher != null) {
                    { alt ->
                        whatsAppPublisher(
                            WhatsAppTipDraft(
                                sport = SportMode.TENNIS,
                                matchId = analysis.rawMatch.id,
                                competition = analysis.rawMatch.torneio,
                                matchTitle = "${analysis.rawMatch.jogador1} vs ${analysis.rawMatch.jogador2}",
                                selectionLabel = "${alt.marketTag}: ${alt.pickLabel}",
                                odd = alt.fairOdd,
                                fairMinOdd = alt.fairOdd,
                                probability = alt.probability,
                                isLive = analysis.rawMatch.isLive,
                                liveScoreOrTime = if (analysis.rawMatch.isLive) "LIVE ${analysis.rawMatch.liveScoreText}".trim() else analysis.rawMatch.dataHoraWet,
                                stake = 0.0,
                                note = alt.reason
                            )
                        )
                    }
                } else null
            )
        }
    }
}

@Composable
private fun GenericHandicapResultPanel(
    eval: HandicapLineEvaluation,
    onSharePick: (() -> Unit)? = null
) {
    val fracA = eval.probSideA.toFloat().coerceIn(0.05f, 0.95f)
    val verdictAccent = if (eval.isTrap) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val verdictContainer = if (eval.isTrap) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${loc(eval.sideALabel)}: ${QuantFormatters.percent(eval.probSideA)} (≥@${QuantFormatters.odd(eval.fairOddA)})",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${loc(eval.sideBLabel)}: ${QuantFormatters.percent(eval.probSideB)} (≥@${QuantFormatters.odd(eval.fairOddB)})",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(5.dp))
        ) {
            Box(
                modifier = Modifier
                    .weight(fracA)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
            )
            Box(
                modifier = Modifier
                    .weight(1f - fracA)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.secondary)
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = verdictContainer,
            border = BorderStroke(1.2.dp, verdictAccent.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = if (eval.isTrap) Icons.Filled.Block else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = verdictAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = loc(eval.verdictTitle),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = verdictAccent
                    )
                }
                Text(
                    text = loc(eval.verdictDetail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (eval.edgeAtOdd != null) {
                    val edgePct = eval.edgeAtOdd * 100.0
                    val edgeText = if (edgePct >= 0.0) {
                        "${tr("Valor Real nessa Odd Betclic", "Real Edge at this Betclic Odd")}: +${String.format(Locale.US, "%.1f%%", edgePct)} (${tr("A favor de ti!", "In your favor!")})"
                    } else {
                        "${tr("Margem da Casa nessa Odd", "House Margin at this Odd")}: ${String.format(Locale.US, "%.1f%%", edgePct)} (${tr("Casa em vantagem", "Bookie advantage")})"
                    }
                    Text(
                        text = edgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (edgePct >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
                if (onSharePick != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    OutlinedButton(
                        onClick = onSharePick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("checker_handicap_share_whatsapp"),
                        border = BorderStroke(1.dp, verdictAccent.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            contentColor = verdictAccent
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr("Copiar / Enviar Tip no WhatsApp", "Copy / Send Tip to WhatsApp"),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookieCheckerHeader(title: String, subtitle: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.GppGood,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(20.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StepLineButton(
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        val isMinus = label.startsWith("-")
        Icon(
            imageVector = if (isMinus) Icons.Filled.Remove else Icons.Filled.Add,
            contentDescription = "${tr("Ajustar linha", "Adjust line")} $label",
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(2.dp))
        Text(
            text = label.removePrefix("-").removePrefix("+"),
            style = MaterialTheme.typography.labelMedium,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun BookieOddOptionalInput(
    value: String,
    onValueChange: (String) -> Unit,
    testTag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 6) onValueChange(it) },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        label = { Text(tr("Odd da Betclic nesta linha (opcional, ex: 1.85)", "Betclic odd on this line (optional, e.g. 1.85)")) },
        placeholder = { Text(tr("Deixa vazio para ver a odd mínima justa", "Leave empty to view minimum fair odd")) }
    )
}

@Composable
private fun BookieEvaluationResultPanel(
    eval: BookieLineEvaluation,
    overLabel: String,
    underLabel: String,
    onSharePick: (() -> Unit)? = null
) {
    val overFrac = eval.probOver.toFloat().coerceIn(0.05f, 0.95f)
    val verdictAccent = when (eval.verdict) {
        BookieLineVerdict.BET_OVER -> MaterialTheme.colorScheme.primary
        BookieLineVerdict.BET_UNDER -> MaterialTheme.colorScheme.secondary
        BookieLineVerdict.BOOKIE_TRAP -> MaterialTheme.colorScheme.error
    }
    val verdictContainer = when (eval.verdict) {
        BookieLineVerdict.BET_OVER -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        BookieLineVerdict.BET_UNDER -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        BookieLineVerdict.BOOKIE_TRAP -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Dual Over vs Under probability bar (spaced cleanly so labels never collide)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$overLabel: ${QuantFormatters.percent(eval.probOver)} (≥@${QuantFormatters.odd(eval.fairOddOver)})",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "$underLabel: ${QuantFormatters.percent(eval.probUnder)} (≥@${QuantFormatters.odd(eval.fairOddUnder)})",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(5.dp))
        ) {
            Box(
                modifier = Modifier
                    .weight(overFrac)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
            )
            Box(
                modifier = Modifier
                    .weight(1f - overFrac)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.secondary)
            )
        }

        // Anti-Trap Verdict Banner
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = verdictContainer,
            border = BorderStroke(1.2.dp, verdictAccent.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = if (eval.verdict == BookieLineVerdict.BOOKIE_TRAP) {
                            Icons.Filled.Block
                        } else {
                            Icons.Filled.CheckCircle
                        },
                        contentDescription = null,
                        tint = verdictAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = loc(eval.verdictTitle),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = verdictAccent
                    )
                }
                Text(
                    text = loc(eval.verdictDetail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (eval.edgeAtProvidedOdd != null) {
                    val edgePct = eval.edgeAtProvidedOdd * 100.0
                    val edgeText = if (edgePct >= 0.0) {
                        "${tr("Valor Real nessa Odd Betclic", "Real Edge at this Betclic Odd")}: +${String.format(Locale.US, "%.1f%%", edgePct)} (${tr("A favor de ti!", "In your favor!")})"
                    } else {
                        "${tr("Margem da Casa nessa Odd", "House Margin at this Odd")}: ${String.format(Locale.US, "%.1f%%", edgePct)} (${tr("Casa em vantagem", "Bookie advantage")})"
                    }
                    Text(
                        text = edgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (edgePct >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
                if (onSharePick != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    OutlinedButton(
                        onClick = onSharePick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("checker_line_share_whatsapp"),
                        border = BorderStroke(1.dp, verdictAccent.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            contentColor = verdictAccent
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr("Copiar / Enviar Tip no WhatsApp", "Copy / Send Tip to WhatsApp"),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
