package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.quant.BetclicMatchFinderHelper
import com.example.quant.CrossSportSlip
import com.example.quant.CrossSportSlipType
import com.example.quant.SportMode
import com.example.quant.StakeMode
import com.example.ui.AppLanguage
import com.example.ui.LocalAppStrings
import com.example.ui.QuantFormatters
import com.example.ui.loc
import com.example.ui.theme.MonoFontFamily
import com.example.ui.tr
import kotlinx.coroutines.delay

/**
 * Compact Betclic.pt Match Finder strip embedded inside every ticket leg so users can
 * immediately see the exact Sport › Competition › Kickoff › Market path AND copy the
 * cleanest team/player search keyword in 1 tap to paste into Betclic's search bar.
 */
@Composable
fun BetclicLegFinderStrip(
    sport: SportMode,
    matchLabel: String,
    competition: String,
    kickoffWet: String,
    marketLabel: String,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val isEn = LocalAppStrings.current.language == AppLanguage.EN
    val searchKeyword = remember(matchLabel, sport) {
        BetclicMatchFinderHelper.extractSearchKeyword(matchLabel, sport)
    }
    val betclicPath = remember(sport, competition, kickoffWet, marketLabel, isEn) {
        BetclicMatchFinderHelper.formatBetclicPath(
            sport = sport,
            competition = competition,
            kickoffWet = kickoffWet,
            marketLabel = marketLabel,
            isEn = isEn
        )
    }
    var copiedKeyword by remember(searchKeyword) { mutableStateOf(false) }

    LaunchedEffect(copiedKeyword) {
        if (copiedKeyword) {
            delay(2_000L)
            copiedKeyword = false
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Betclic: $betclicPath",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Surface(
            onClick = {
                clipboard.setText(AnnotatedString(searchKeyword))
                copiedKeyword = true
            },
            shape = RoundedCornerShape(6.dp),
            color = if (copiedKeyword) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
            border = BorderStroke(
                1.dp,
                if (copiedKeyword) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .heightIn(min = 32.dp)
                .testTag("betclic_copy_search_${searchKeyword.lowercase().take(12)}")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (copiedKeyword) Icons.Filled.Check else Icons.Filled.Search,
                    contentDescription = tr("Copiar nome para procurar na Betclic", "Copy name to search on Betclic"),
                    tint = if (copiedKeyword) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (copiedKeyword) {
                        tr("Copiado!", "Copied!")
                    } else {
                        "\"${searchKeyword.take(12)}\""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (copiedKeyword) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun CrossSportMultiplesLoaderCard(
    isLoading: Boolean,
    onLoadExtras: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extra_multiples_loader_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SportsBasketball,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(20.dp)
                )
                Icon(
                    imageVector = Icons.Filled.SportsTennis,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = tr("3 Múltiplas Extra • Basquetebol & Ténis", "3 Extra Multiples • Basketball & Tennis"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = tr(
                    "Gera automaticamente 3 múltiplas adicionais com jogos reais de NBA/NCAA e ATP/WTA (Basket Seguro, Ténis Elite e Combo Híbrida), com atalho de pesquisa Betclic em cada jogo.",
                    "Automatically generates 3 extra multiples with real NBA/NCAA and ATP/WTA games (Safe Basketball, Elite Tennis, and Hybrid Combo), complete with Betclic search shortcuts on every leg."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onLoadExtras,
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("load_extra_basket_tennis_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onTertiary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tr("A carregar jogos de Basket & Ténis…", "Loading Basketball & Tennis games…"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = tr("Gerar 3 Múltiplas Extra (Basket & Ténis)", "Generate 3 Extra Multiples (Basket & Tennis)"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun CrossSportSlipCard(
    slip: CrossSportSlip,
    isSaved: Boolean,
    onSave: () -> Unit,
    onOpenMatchById: (SportMode, String) -> Unit
) {
    val isEn = LocalAppStrings.current.language == AppLanguage.EN
    val accentColor: Color = when (slip.type) {
        CrossSportSlipType.BASKET_SAFE -> MaterialTheme.colorScheme.tertiary
        CrossSportSlipType.TENNIS_ELITE -> MaterialTheme.colorScheme.primary
        CrossSportSlipType.BASKET_TENNIS_COMBO -> MaterialTheme.colorScheme.secondary
    }
    val accentContainer: Color = when (slip.type) {
        CrossSportSlipType.BASKET_SAFE -> MaterialTheme.colorScheme.tertiaryContainer
        CrossSportSlipType.TENNIS_ELITE -> MaterialTheme.colorScheme.primaryContainer
        CrossSportSlipType.BASKET_TENNIS_COMBO -> MaterialTheme.colorScheme.secondaryContainer
    }
    val badgeText = if (isEn) slip.type.badgeEn else slip.type.badgePt

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cross_slip_card_${slip.type.code.lowercase()}"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.6f)),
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
                    color = accentContainer,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                slip.selections.forEach { leg ->
                    val sportEmoji = if (leg.sport == SportMode.BASKETBALL) "🏀" else "🎾"
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onOpenMatchById(leg.sport, leg.matchId) },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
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
                                        text = "$sportEmoji ${leg.matchLabel}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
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
                                sport = leg.sport,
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
                CrossSportKpiTile(
                    label = "Stake",
                    value = QuantFormatters.euro(slip.stake),
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                CrossSportKpiTile(
                    label = if (slip.stakeMode == StakeMode.FREEBET) tr("Lucro Líquido", "Net Profit") else tr("Retorno Bruto", "Gross Return"),
                    value = QuantFormatters.euro(slip.potentialGrossReturn),
                    accent = accentColor,
                    modifier = Modifier.weight(1f)
                )
                CrossSportKpiTile(
                    label = tr("EV Estimado", "Est. EV"),
                    value = QuantFormatters.signedEuro(slip.expectedValue),
                    accent = if (slip.expectedValue >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }

            BetclicTicketFooterActions(
                title = "${loc(slip.title)}",
                combinedOdd = slip.combinedOdd,
                combinedTrueProb = slip.combinedTrueProb,
                edgePercent = slip.edgePercent,
                stake = slip.stake,
                legSummaries = slip.selections.map { leg ->
                    val em = if (leg.sport == SportMode.BASKETBALL) "🏀" else "🎾"
                    "$em ${leg.matchLabel} [${loc(leg.competition)} • ${leg.kickoffWet}] → ${loc(leg.lineLabel)} (@${QuantFormatters.odd(leg.odd)})"
                },
                accentColor = accentColor,
                isSaved = isSaved,
                saveEnabled = slip.selections.isNotEmpty(),
                saveTestTag = "save_cross_slip_${slip.type.code.lowercase()}",
                copyTestTag = "copy_cross_slip_${slip.type.code.lowercase()}",
                onSave = onSave
            )
        }
    }
}

@Composable
private fun CrossSportKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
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
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
