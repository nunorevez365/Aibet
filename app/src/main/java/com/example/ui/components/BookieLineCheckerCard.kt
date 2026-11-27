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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.quant.BasketballMatchAnalysis
import com.example.quant.BasketballQuantEngine
import com.example.quant.BookieLineEvaluation
import com.example.quant.BookieLineVerdict
import com.example.quant.FootballLineScope
import com.example.quant.HalfTimeProfile
import com.example.quant.LiveBasketballTelemetry
import com.example.quant.LiveFootballTelemetry
import com.example.quant.LiveTennisTelemetry
import com.example.quant.MatchQuantAnalysis
import com.example.quant.ProTipsterEngine
import com.example.quant.TennisMatchAnalysis
import com.example.quant.TennisQuantEngine
import com.example.ui.QuantFormatters
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

/**
 * Interactive "Testar Linha Real da Betclic (Anti-Armadilha)" for Basketball.
 * Solves the real-world bookmaker problem: when Betclic blocks ideal -1σ lines and only opens
 * a tight window around the mean, the user types/steps the EXACT line Betclic is offering right now
 * and immediately gets MAIS vs MENOS probabilities, Fair Odd, and Anti-Trap verdict + realistic ladder.
 */
@Composable
fun BasketballBookieLineCheckerCard(
    analysis: BasketballMatchAnalysis,
    live: LiveBasketballTelemetry,
    modifier: Modifier = Modifier
) {
    val defaultLine = remember(analysis.rawMatch.id, live.isLive, live.liveProjectedTotal) {
        BasketballQuantEngine.roundHalf(
            if (live.isLive) live.liveProjectedTotal else analysis.rawMatch.totalLine
        )
    }
    var selectedLine by remember(analysis.rawMatch.id, live.isLive) { mutableDoubleStateOf(defaultLine) }
    var oddInput by remember(analysis.rawMatch.id) { mutableStateOf("") }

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
                title = "Testar Linha Real da Betclic",
                subtitle = "A Betclic bloqueou as linhas baixas? Ajusta aqui a linha exata que aparece lá agora para ver se vale MAIS, MENOS ou se é armadilha."
            )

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
                            text = "Linha Betclic",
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
                overLabel = "MAIS ${String.format(Locale.US, "%.1f", eval.line)}",
                underLabel = "MENOS ${String.format(Locale.US, "%.1f", eval.line)}"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Realistic Betclic Window Ladder (-6 to +6 pts)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Janela Realista Betclic (toca para testar):",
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
                                text = "Mais ${QuantFormatters.percent(rowEval.probOver)} | Menos ${QuantFormatters.percent(rowEval.probUnder)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = when (rowEval.verdict) {
                                    BookieLineVerdict.BET_OVER -> "MAIS ≥@${QuantFormatters.odd(rowEval.fairOddOver)}"
                                    BookieLineVerdict.BET_UNDER -> "MENOS ≥@${QuantFormatters.odd(rowEval.fairOddUnder)}"
                                    BookieLineVerdict.BOOKIE_TRAP -> "EVITAR"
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
    }
}

/**
 * Interactive "Testar Linha Real da Betclic (Anti-Armadilha)" for Football (Full Match, 1H, 2H).
 */
@Composable
fun FootballBookieLineCheckerCard(
    analysis: MatchQuantAnalysis,
    halfProfile: HalfTimeProfile,
    live: LiveFootballTelemetry,
    modifier: Modifier = Modifier
) {
    val defaultScope = remember(analysis.rawMatch.id, live.isLive, live.isFirstHalf) {
        if (live.isLive && live.isFirstHalf) FootballLineScope.FIRST_HALF else FootballLineScope.FULL_MATCH
    }
    var selectedScope by remember(analysis.rawMatch.id) { mutableStateOf(defaultScope) }
    val availableLines = when (selectedScope) {
        FootballLineScope.FULL_MATCH -> listOf(0.5, 1.5, 2.5, 3.5, 4.5, 5.5)
        FootballLineScope.FIRST_HALF, FootballLineScope.SECOND_HALF -> listOf(0.5, 1.5, 2.5)
    }
    var selectedLine by remember(analysis.rawMatch.id, selectedScope) {
        mutableDoubleStateOf(
            when (selectedScope) {
                FootballLineScope.FULL_MATCH -> if (live.isLive) (live.homeGoals + live.awayGoals) + 0.5 else 2.5
                FootballLineScope.FIRST_HALF -> if (live.isLive && live.isFirstHalf) (live.homeGoals + live.awayGoals) + 0.5 else 0.5
                FootballLineScope.SECOND_HALF -> 0.5
            }.coerceIn(availableLines.first(), availableLines.last())
        )
    }
    var oddInput by remember(analysis.rawMatch.id) { mutableStateOf("") }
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
                title = "Testar Linha Real da Betclic (Golos)",
                subtitle = "Escolhe a parte e a linha exata aberta na Betclic agora para saber se tem valor em MAIS, MENOS ou se é armadilha."
            )

            // Scope chips (Jogo Todo / 1.ª Parte / 2.ª Parte)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FootballLineScope.entries.forEach { scope ->
                    FilterChip(
                        selected = selectedScope == scope,
                        onClick = { selectedScope = scope },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("football_scope_${scope.name.lowercase(Locale.ROOT)}"),
                        label = {
                            Text(
                                text = scope.label,
                                maxLines = 1,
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

            // Goal line chips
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
                                text = "${String.format(Locale.US, "%.1f", line)} golos",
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
                overLabel = "MAIS ${String.format(Locale.US, "%.1f", eval.line)}",
                underLabel = "MENOS ${String.format(Locale.US, "%.1f", eval.line)}"
            )
        }
    }
}

/**
 * Interactive "Testar Linha Real da Betclic (Anti-Armadilha)" for Tennis Total Games + Fair Winner Odds.
 */
@Composable
fun TennisBookieLineCheckerCard(
    analysis: TennisMatchAnalysis,
    live: LiveTennisTelemetry,
    modifier: Modifier = Modifier
) {
    val defaultLine = remember(analysis.rawMatch.id) {
        BasketballQuantEngine.roundHalf(analysis.rawMatch.totalGamesLine)
    }
    var selectedLine by remember(analysis.rawMatch.id) { mutableDoubleStateOf(defaultLine) }
    var oddInput by remember(analysis.rawMatch.id) { mutableStateOf("") }
    val parsedOdd = oddInput.replace(',', '.').toDoubleOrNull()?.takeIf { it > 1.01 }

    val eval = remember(analysis, selectedLine, parsedOdd) {
        ProTipsterEngine.evaluateTennisGamesLine(
            analysis = analysis,
            targetGamesLine = selectedLine,
            betclicOddOver = parsedOdd,
            betclicOddUnder = parsedOdd
        )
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
                title = "Testar Linha Real da Betclic (Ténis)",
                subtitle = "Confirma se a linha de Total de Jogos ou a odd do vencedor na Betclic tem valor real ou foi cortada pela casa."
            )

            // Minimum Fair Odds for Winner (Anti-Juice Filter)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Odd Mínima Justa (Vencedor)",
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
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StepLineButton(
                    label = "-1",
                    onClick = { selectedLine = BasketballQuantEngine.roundHalf((selectedLine - 1.0).coerceAtLeast(14.5)) },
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
                            text = "Total de Jogos Betclic",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f jogos", selectedLine),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                StepLineButton(
                    label = "+1",
                    onClick = { selectedLine = BasketballQuantEngine.roundHalf((selectedLine + 1.0).coerceAtMost(50.5)) },
                    testTag = "tennis_checker_plus1"
                )
            }

            BookieOddOptionalInput(
                value = oddInput,
                onValueChange = { oddInput = it },
                testTag = "tennis_checker_odd_input"
            )

            BookieEvaluationResultPanel(
                eval = eval,
                overLabel = "MAIS ${String.format(Locale.US, "%.1f", eval.line)}",
                underLabel = "MENOS ${String.format(Locale.US, "%.1f", eval.line)}"
            )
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
            contentDescription = "Ajustar linha $label",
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
        label = { Text("Odd da Betclic nesta linha (opcional, ex: 1.85)") },
        placeholder = { Text("Deixa vazio para ver a odd mínima justa") }
    )
}

@Composable
private fun BookieEvaluationResultPanel(
    eval: BookieLineEvaluation,
    overLabel: String,
    underLabel: String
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
        // Dual Over vs Under probability bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$overLabel: ${QuantFormatters.percent(eval.probOver)} (≥@${QuantFormatters.odd(eval.fairOddOver)})",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "$underLabel: ${QuantFormatters.percent(eval.probUnder)} (≥@${QuantFormatters.odd(eval.fairOddUnder)})",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary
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
                        text = eval.verdictTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = verdictAccent
                    )
                }
                Text(
                    text = eval.verdictDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (eval.edgeAtProvidedOdd != null) {
                    val edgePct = eval.edgeAtProvidedOdd * 100.0
                    val edgeText = if (edgePct >= 0.0) {
                        "Valor Real nessa Odd Betclic: +${String.format(Locale.US, "%.1f%%", edgePct)} (A favor de ti!)"
                    } else {
                        "Margem da Casa nessa Odd: ${String.format(Locale.US, "%.1f%%", edgePct)} (Casa em vantagem)"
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
