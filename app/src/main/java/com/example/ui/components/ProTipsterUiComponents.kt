package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.SportsSoccer
import com.example.quant.EntryTiming
import com.example.quant.FootballTeamGoalsLiveProfile
import com.example.quant.FootballTeamGoalsSide
import com.example.quant.HalfTimeProfile
import com.example.quant.LiveBasketballTelemetry
import com.example.quant.LiveFootballTelemetry
import com.example.quant.LiveTennisTelemetry
import com.example.quant.ProTipsterEngine
import com.example.quant.ProTipsterInsight
import com.example.quant.TeamGoalLineItem
import com.example.quant.RawBasketballMatchData
import com.example.quant.RawMatchData
import com.example.quant.RawTennisMatchData
import com.example.quant.SharpGrade
import com.example.quant.SportMode
import com.example.quant.StakeMode
import com.example.quant.TennisQuantEngine
import com.example.ui.QuantFormatters
import com.example.ui.loc
import com.example.ui.tr
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun LiveTurboControlBar(
    isAutoRefreshEnabled: Boolean,
    isPulsing: Boolean,
    lastUpdatedLabel: String,
    onToggleAutoRefresh: () -> Unit,
    onPulseNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeAccent = if (isAutoRefreshEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onToggleAutoRefresh,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("live_auto_refresh_toggle"),
                shape = RoundedCornerShape(10.dp),
                color = if (isAutoRefreshEnabled) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isAutoRefreshEnabled) Icons.Filled.PlayCircle else Icons.Filled.PauseCircle,
                        contentDescription = if (isAutoRefreshEnabled) "Auto-refresh ativo" else "Auto-refresh pausado",
                        tint = activeAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAutoRefreshEnabled) "LIVE AUTO 20s" else tr("AUTO PAUSADO", "AUTO PAUSED"),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = activeAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (lastUpdatedLabel.isNotBlank()) tr("Último: $lastUpdatedLabel", "Last: $lastUpdatedLabel") else tr("Pulso ultra-rápido", "Ultra-fast pulse"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onPulseNow,
                enabled = !isPulsing,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("live_pulse_now_button"),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f))
            ) {
                if (isPulsing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Live…",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        softWrap = false
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = tr("Atualizar em tempo real agora", "Refresh live now"),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = tr("Live Agora", "Live Now"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun ProTipsterRadarCard(
    insight: ProTipsterInsight,
    bankrollAmount: Double,
    stakeMode: StakeMode,
    modifier: Modifier = Modifier,
    whatsAppDraft: WhatsAppTipDraft? = null
) {
    val gradeAccent = sharpGradeColor(insight.grade)
    val timingAccent = entryTimingColor(insight.timing)
    val euroStake = ProTipsterEngine.computeStakeForUnits(
        units = insight.recommendedUnits,
        bankroll = bankrollAmount,
        stakeMode = stakeMode
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pro_tipster_radar_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.2.dp, gradeAccent.copy(alpha = 0.65f)),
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
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = gradeAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = tr("Radar Pro Tipster", "Pro Tipster Radar"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = loc(insight.grade.label),
                            style = MaterialTheme.typography.labelSmall,
                            color = gradeAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = gradeAccent.copy(alpha = 0.2f),
                    border = BorderStroke(1.2.dp, gradeAccent)
                ) {
                    Text(
                        text = "${tr("GRAU", "GRADE")} ${insight.grade.badge}",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = gradeAccent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Timing + Fractional Unit Sizing Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                    color = timingAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, timingAccent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = timingAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Column {
                            Text(
                                text = tr("Timing Ideal", "Ideal Timing"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = loc(insight.timing.badge),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = timingAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, gradeAccent.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = tr("Gestão de Unidades", "Unit Sizing"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (insight.recommendedUnits > 0.0) {
                                "${String.format(Locale.US, "%.1fu", insight.recommendedUnits)} • ${QuantFormatters.euro(euroStake)}"
                            } else {
                                "0.0u • ${tr("PASSAR", "PASS")}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = gradeAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Sharp Primary Pick box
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
                            text = tr("Entrada Principal Tipster", "Primary Tipster Pick"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = loc(insight.primaryPickLabel),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${QuantFormatters.percent(insight.primaryPickProb)} • @${QuantFormatters.odd(insight.primaryPickOdd)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = gradeAccent,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (!insight.trapAlert.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = tr("Alerta de risco", "Risk alert"),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = loc(insight.trapAlert),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Text(
                text = loc(insight.proReasoning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val whatsAppPublisher = LocalWhatsAppTipPublisher.current
            if (whatsAppDraft != null && whatsAppPublisher != null) {
                OutlinedButton(
                    onClick = { whatsAppPublisher(whatsAppDraft) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("pro_tipster_whatsapp_button"),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (whatsAppDraft.isLive) {
                            tr("Publicar Tip LIVE no WhatsApp", "Publish LIVE Tip to WhatsApp")
                        } else {
                            tr("Publicar Tip no WhatsApp", "Publish Tip to WhatsApp")
                        },
                        style = MaterialTheme.typography.labelLarge,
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
fun FootballHalfTimeAnalysisCard(
    halfProfile: HalfTimeProfile,
    liveTelemetry: LiveFootballTelemetry,
    rawMatch: RawMatchData,
    modifier: Modifier = Modifier
) {
    val accent1H = MaterialTheme.colorScheme.tertiary
    val accent2H = MaterialTheme.colorScheme.primary

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("football_halftime_analysis_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = if (liveTelemetry.isLive) 1.5.dp else 1.dp,
            color = if (liveTelemetry.isLive) MaterialTheme.colorScheme.error.copy(alpha = 0.7f) else accent1H.copy(alpha = 0.55f)
        ),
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        tint = if (liveTelemetry.isLive) MaterialTheme.colorScheme.error else accent1H,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = tr("1.ª Parte vs 2.ª Parte (Pré & Live)", "1st Half vs 2nd Half (Pre & Live)"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = loc(halfProfile.tacticalHalfLabel),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent1H,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (liveTelemetry.isLive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = loc(liveTelemetry.periodLabel),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (liveTelemetry.isLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // LIVE Real-Time Next-Goal Radar ("Vão marcar ainda nesta 1.ª parte?")
            if (liveTelemetry.isLive) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                            Text(
                                text = "${tr("PULSO LIVE", "LIVE PULSE")} • ${rawMatch.equipaCasa.take(12)} ${liveTelemetry.homeGoals}-${liveTelemetry.awayGoals} ${rawMatch.equipaFora.take(12)} (${loc(liveTelemetry.periodLabel)})",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (liveTelemetry.isFirstHalf && liveTelemetry.probAnotherGoal1H != null) {
                                HalfKpiPill(
                                    label = tr("+1 Golo ainda na 1P", "+1 Goal still in 1H"),
                                    value = QuantFormatters.percent(liveTelemetry.probAnotherGoal1H),
                                    accent = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            HalfKpiPill(
                                label = tr("+1 Golo na 2.ª Parte", "+1 Goal in 2nd Half"),
                                value = QuantFormatters.percent(liveTelemetry.probAnotherGoal2H),
                                accent = accent2H,
                                modifier = Modifier.weight(1f)
                            )
                            HalfKpiPill(
                                label = tr("+1 Golo no Jogo", "+1 Goal in Match"),
                                value = QuantFormatters.percent(liveTelemetry.probAnotherGoalMatch),
                                accent = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text(
                            text = "${tr("Live 1X2 Ajustado", "Adjusted Live 1X2")}: 1 (${QuantFormatters.percent(liveTelemetry.liveProb1)}) • X (${QuantFormatters.percent(liveTelemetry.liveProbX)}) • 2 (${QuantFormatters.percent(liveTelemetry.liveProb2)}) | 1X: ${QuantFormatters.percent(liveTelemetry.liveProb1X)} • X2: ${QuantFormatters.percent(liveTelemetry.liveProbX2)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // xG Distribution Split Bar: 1st Half vs 2nd Half
            val xg1H = halfProfile.lambda1HHome + halfProfile.lambda1HAway
            val xg2H = halfProfile.lambda2HHome + halfProfile.lambda2HAway
            val frac1H = (xg1H / (xg1H + xg2H).coerceAtLeast(0.01)).toFloat().coerceIn(0.25f, 0.75f)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = String.format(Locale.US, "${tr("1.ª Parte", "1st Half")}: %.2f xG (%.0f%%)", xg1H, frac1H * 100f),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent1H
                    )
                    Text(
                        text = String.format(Locale.US, "${tr("2.ª Parte", "2nd Half")}: %.2f xG (%.0f%%)", xg2H, (1f - frac1H) * 100f),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent2H
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .weight(frac1H)
                            .fillMaxHeight()
                            .background(accent1H)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f - frac1H)
                            .fillMaxHeight()
                            .background(accent2H)
                    )
                }
            }

            // Side-by-side 1.ª Parte vs 2.ª Parte Betclic Markets (Golos + Quem Ganha ou Empata 1X2 / 1X / X2)
            val whatsAppPublisher = LocalWhatsAppTipPublisher.current
            fun shareHalfPick(label: String, prob: Double, odd: Double) {
                whatsAppPublisher?.invoke(
                    WhatsAppTipDraft(
                        sport = SportMode.FOOTBALL,
                        matchId = rawMatch.id,
                        competition = rawMatch.competicao,
                        matchTitle = "${rawMatch.equipaCasa} vs ${rawMatch.equipaFora}",
                        selectionLabel = label,
                        odd = odd,
                        fairMinOdd = odd,
                        probability = prob,
                        isLive = rawMatch.isLive,
                        liveScoreOrTime = if (rawMatch.isLive) "LIVE ${rawMatch.liveScoreText}".trim() else rawMatch.dataHoraWet,
                        stake = 0.0
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HalfMarketsColumnCard(
                    title = tr("1.ª Parte (1P)", "1st Half (1H)"),
                    over05Prob = halfProfile.prob1HOver05,
                    over05Odd = halfProfile.fairOdd1HOver05,
                    over15Prob = halfProfile.prob1HOver15,
                    over15Odd = halfProfile.fairOdd1HOver15,
                    bttsProb = halfProfile.prob1HBtts,
                    p1 = halfProfile.prob1HHome,
                    odd1 = halfProfile.fairOdd1HHome,
                    pX = halfProfile.prob1HDraw,
                    oddX = halfProfile.fairOdd1HDraw,
                    p2 = halfProfile.prob1HAway,
                    odd2 = halfProfile.fairOdd1HAway,
                    p1X = halfProfile.prob1H1X,
                    odd1X = halfProfile.fairOdd1H1X,
                    pX2 = halfProfile.prob1HX2,
                    oddX2 = halfProfile.fairOdd1HX2,
                    bestPickLabel = halfProfile.best1HResultLabel,
                    bestPickProb = halfProfile.best1HResultProb,
                    bestPickOdd = halfProfile.best1HResultFairOdd,
                    accent = accent1H,
                    onShareBestPick = if (whatsAppPublisher != null && halfProfile.best1HResultLabel.isNotBlank()) {
                        { shareHalfPick("1.ª Parte • ${halfProfile.best1HResultLabel}", halfProfile.best1HResultProb, halfProfile.best1HResultFairOdd) }
                    } else null,
                    modifier = Modifier.weight(1f)
                )
                HalfMarketsColumnCard(
                    title = tr("2.ª Parte (2P)", "2nd Half (2H)"),
                    over05Prob = halfProfile.prob2HOver05,
                    over05Odd = halfProfile.fairOdd2HOver05,
                    over15Prob = halfProfile.prob2HOver15,
                    over15Odd = halfProfile.fairOdd2HOver15,
                    bttsProb = halfProfile.prob2HBtts,
                    p1 = halfProfile.prob2HHome,
                    odd1 = halfProfile.fairOdd2HHome,
                    pX = halfProfile.prob2HDraw,
                    oddX = halfProfile.fairOdd2HDraw,
                    p2 = halfProfile.prob2HAway,
                    odd2 = halfProfile.fairOdd2HAway,
                    p1X = halfProfile.prob2H1X,
                    odd1X = halfProfile.fairOdd2H1X,
                    pX2 = halfProfile.prob2HX2,
                    oddX2 = halfProfile.fairOdd2HX2,
                    bestPickLabel = halfProfile.best2HResultLabel,
                    bestPickProb = halfProfile.best2HResultProb,
                    bestPickOdd = halfProfile.best2HResultFairOdd,
                    accent = accent2H,
                    onShareBestPick = if (whatsAppPublisher != null && halfProfile.best2HResultLabel.isNotBlank()) {
                        { shareHalfPick("2.ª Parte • ${halfProfile.best2HResultLabel}", halfProfile.best2HResultProb, halfProfile.best2HResultFairOdd) }
                    } else null,
                    modifier = Modifier.weight(1f)
                )
            }

            // Team Scores in 1H + Parte com Mais Golos
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HalfKpiPill(
                    label = tr("Casa Marca 1P", "Home Scores 1H"),
                    value = QuantFormatters.percent(halfProfile.prob1HHomeScores),
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                HalfKpiPill(
                    label = tr("Fora Marca 1P", "Away Scores 1H"),
                    value = QuantFormatters.percent(halfProfile.prob1HAwayScores),
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Parte com Mais Golos + Top 4 HT/FT
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = tr("Parte com Mais Golos (Betclic)", "Highest Scoring Half (Betclic)"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HalfKpiPill(
                        label = tr("1.ª Parte", "1st Half"),
                        value = QuantFormatters.percent(halfProfile.probMoreGoals1H),
                        accent = accent1H,
                        modifier = Modifier.weight(1f)
                    )
                    HalfKpiPill(
                        label = tr("Igual", "Equal"),
                        value = QuantFormatters.percent(halfProfile.probEqualGoalsHalves),
                        accent = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    HalfKpiPill(
                        label = tr("2.ª Parte", "2nd Half"),
                        value = QuantFormatters.percent(halfProfile.probMoreGoals2H),
                        accent = accent2H,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (halfProfile.topHtFtCombos.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tr("Intervalo / Final (HT/FT • Top 4 — toca p/ WhatsApp):", "Half-Time / Full-Time (HT/FT • Top 4 — tap for WhatsApp):"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        halfProfile.topHtFtCombos.take(4).forEach { (combo, prob) ->
                            val fairHtFt = (1.0 / prob.coerceAtLeast(0.03) * 0.94).coerceAtLeast(1.05)
                            Surface(
                                onClick = { shareHalfPick("Intervalo/Final (HT/FT): $combo", prob, fairHtFt) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = combo,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "${String.format(Locale.US, "%.0f%%", prob * 100)} @${QuantFormatters.odd(fairHtFt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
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
        }
    }
}

@Composable
private fun HalfMarketsColumnCard(
    title: String,
    over05Prob: Double,
    over05Odd: Double,
    over15Prob: Double,
    over15Odd: Double,
    bttsProb: Double,
    p1: Double,
    odd1: Double,
    pX: Double,
    oddX: Double,
    p2: Double,
    odd2: Double,
    p1X: Double,
    odd1X: Double,
    pX2: Double,
    oddX2: Double,
    bestPickLabel: String,
    bestPickProb: Double,
    bestPickOdd: Double,
    accent: Color,
    onShareBestPick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            if (bestPickLabel.isNotBlank()) {
                Surface(
                    onClick = { onShareBestPick?.invoke() },
                    enabled = onShareBestPick != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = loc(bestPickLabel),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = accent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${QuantFormatters.percent(bestPickProb)} • ≥@${QuantFormatters.odd(bestPickOdd)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (onShareBestPick != null) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = tr("Copiar / WhatsApp", "Copy / WhatsApp"),
                                tint = accent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
            HalfStatRow(tr("Mais 0.5", "Over 0.5"), "${QuantFormatters.percent(over05Prob)} @${QuantFormatters.odd(over05Odd)}", accent)
            HalfStatRow(tr("Mais 1.5", "Over 1.5"), "${QuantFormatters.percent(over15Prob)} @${QuantFormatters.odd(over15Odd)}", MaterialTheme.colorScheme.onSurface)
            HalfStatRow(tr("Ambas", "BTTS"), QuantFormatters.percent(bttsProb), MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = tr("Quem Ganha / Empata:", "Winner / Draw:"),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            HalfStatRow(tr("Casa (1)", "Home (1)"), "${(p1 * 100).toInt()}% @${QuantFormatters.odd(odd1)}", MaterialTheme.colorScheme.onSurface)
            HalfStatRow(tr("Empate (X)", "Draw (X)"), "${(pX * 100).toInt()}% @${QuantFormatters.odd(oddX)}", MaterialTheme.colorScheme.onSurface)
            HalfStatRow(tr("Fora (2)", "Away (2)"), "${(p2 * 100).toInt()}% @${QuantFormatters.odd(odd2)}", MaterialTheme.colorScheme.onSurface)
            HalfStatRow("1X / X2", "${(p1X * 100).toInt()}%(@${QuantFormatters.odd(odd1X)}) / ${(pX2 * 100).toInt()}%(@${QuantFormatters.odd(oddX2)})", accent)
        }
    }
}

@Composable
private fun HalfStatRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun HalfKpiPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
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

@Composable
fun LiveBasketballPulseCard(
    liveTelemetry: LiveBasketballTelemetry,
    rawMatch: RawBasketballMatchData,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_basketball_pulse_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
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
                        imageVector = Icons.Filled.SportsBasketball,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = tr("Telemetria Live & Ritmo", "Live Telemetry & Pace"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${rawMatch.equipaCasa.take(12)} ${liveTelemetry.homePts}-${liveTelemetry.awayPts} ${rawMatch.equipaFora.take(12)} • ${loc(liveTelemetry.quarterLabel)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HalfKpiPill(
                    label = tr("Proj. Live", "Live Proj."),
                    value = String.format(Locale.US, "%.1f pts", liveTelemetry.liveProjectedTotal),
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                HalfKpiPill(
                    label = tr("Seguro", "Safe"),
                    value = "${tr("Mais", "Over")} ${String.format(Locale.US, "%.1f", liveTelemetry.liveSafeOver1SdLine)}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                HalfKpiPill(
                    label = tr("Ultra-Seguro", "Ultra-Safe"),
                    value = "${tr("Mais", "Over")} ${String.format(Locale.US, "%.1f", liveTelemetry.liveSafeOver15SdLine)}",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = loc(liveTelemetry.paceStatusLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun LiveTennisPulseCard(
    liveTelemetry: LiveTennisTelemetry,
    rawMatch: RawTennisMatchData,
    modifier: Modifier = Modifier
) {
    val p1Short = TennisQuantEngine.shortSurname(rawMatch.jogador1)
    val p2Short = TennisQuantEngine.shortSurname(rawMatch.jogador2)
    val frac1 = liveTelemetry.liveProbP1Win.toFloat().coerceIn(0.05f, 0.95f)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_tennis_pulse_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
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
                        imageVector = Icons.Filled.SportsTennis,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = tr("Projeção Live em Direto", "Live Real-Time Projection"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Sets ${liveTelemetry.setsP1}-${liveTelemetry.setsP2} • ${loc(liveTelemetry.currentSetLabel)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$p1Short: ${QuantFormatters.percent(liveTelemetry.liveProbP1Win)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "$p2Short: ${QuantFormatters.percent(liveTelemetry.liveProbP2Win)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            ) {
                Box(
                    modifier = Modifier
                        .weight(frac1)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
                Box(
                    modifier = Modifier
                        .weight(1f - frac1)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.secondary)
                )
            }

            Text(
                text = loc(liveTelemetry.liveHeadline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharpMiniBadgesRow(
    grade: SharpGrade,
    timing: EntryTiming,
    units: Double,
    extraChipText: String,
    modifier: Modifier = Modifier
) {
    val gradeColor = sharpGradeColor(grade)
    val timingColor = entryTimingColor(timing)

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = gradeColor.copy(alpha = 0.18f),
            border = BorderStroke(1.dp, gradeColor.copy(alpha = 0.6f))
        ) {
            Text(
                text = if (units > 0.0) {
                    "${tr("Grau", "Grade")} ${grade.badge} • ${String.format(Locale.US, "%.1fu", units)}"
                } else {
                    grade.badge
                },
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = gradeColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }

        Surface(
            shape = RoundedCornerShape(6.dp),
            color = timingColor.copy(alpha = 0.14f)
        ) {
            Text(
                text = loc(timing.badge),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = timingColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }

        if (extraChipText.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Text(
                    text = loc(extraChipText),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun sharpGradeColor(grade: SharpGrade): Color = when (grade) {
    SharpGrade.S_ELITE -> MaterialTheme.colorScheme.primary
    SharpGrade.A_SHARP -> MaterialTheme.colorScheme.secondary
    SharpGrade.B_SOLID -> MaterialTheme.colorScheme.tertiary
    SharpGrade.C_WAIT -> MaterialTheme.colorScheme.onSurfaceVariant
    SharpGrade.AVOID -> MaterialTheme.colorScheme.error
}

@Composable
private fun entryTimingColor(timing: EntryTiming): Color = when (timing) {
    EntryTiming.LIVE_HOT -> MaterialTheme.colorScheme.error
    EntryTiming.ENTER_PRE -> MaterialTheme.colorScheme.primary
    EntryTiming.WAIT_LIVE_15 -> MaterialTheme.colorScheme.tertiary
    EntryTiming.WAIT_Q1_DIP -> MaterialTheme.colorScheme.secondary
    EntryTiming.PASS_TRAP -> MaterialTheme.colorScheme.error
}

/**
 * Real-Time & Pre-Live "Golos por Equipa (Betclic)" card showing each team's live goals,
 * game-state momentum, sentiment score, remaining xG, and exact Acima/Abaixo X.5 probabilities
 * with minimum fair Betclic odds.
 */
@Composable
fun FootballTeamGoalsLiveCard(
    profile: FootballTeamGoalsLiveProfile,
    rawMatch: RawMatchData? = null,
    modifier: Modifier = Modifier
) {
    val headerAccent = if (profile.isLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val whatsAppPublisher = LocalWhatsAppTipPublisher.current
    val matchTitle = rawMatch?.let { "${it.equipaCasa} vs ${it.equipaFora}" }
        ?: "${profile.home.teamName} vs ${profile.away.teamName}"

    fun shareTeamGoalPick(selectionLabel: String, prob: Double, fairOdd: Double) {
        whatsAppPublisher?.invoke(
            WhatsAppTipDraft(
                sport = SportMode.FOOTBALL,
                matchId = rawMatch?.id.orEmpty(),
                competition = rawMatch?.competicao.orEmpty(),
                matchTitle = matchTitle,
                selectionLabel = selectionLabel,
                odd = fairOdd,
                fairMinOdd = fairOdd,
                probability = prob,
                isLive = profile.isLive,
                liveScoreOrTime = if (profile.isLive) {
                    rawMatch?.liveScoreText?.takeIf { it.isNotBlank() }?.let { "LIVE $it" } ?: profile.clockLabel
                } else {
                    rawMatch?.dataHoraWet.orEmpty().ifBlank { profile.clockLabel }
                },
                stake = 0.0
            )
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("football_team_goals_live_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = if (profile.isLive) 1.4.dp else 1.dp,
            color = headerAccent.copy(alpha = 0.65f)
        ),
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SportsSoccer,
                        contentDescription = null,
                        tint = headerAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = tr("Golos por Equipa (Betclic)", "Team Goals (Betclic)"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = loc(profile.clockLabel),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = headerAccent
                        )
                    }
                }
                if (profile.isLive) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = "REAL-TIME",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Sentiment & Game-State Strip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = loc(profile.tacticalSentimentNote),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            if (whatsAppPublisher != null) {
                Text(
                    text = tr(
                        "Toca em qualquer linha Acima/Abaixo ou na Melhor Entrada para copiar/WhatsApp com o teu risco.",
                        "Tap any Over/Under line or Best Entry to copy/WhatsApp using your risk."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Home Team Goals Panel
            TeamGoalsSidePanel(
                side = profile.home,
                isLive = profile.isLive,
                accent = MaterialTheme.colorScheme.primary,
                onShareLine = if (whatsAppPublisher != null) {
                    { selection, prob, fairOdd -> shareTeamGoalPick(selection, prob, fairOdd) }
                } else null
            )

            // Away Team Goals Panel
            TeamGoalsSidePanel(
                side = profile.away,
                isLive = profile.isLive,
                accent = MaterialTheme.colorScheme.secondary,
                onShareLine = if (whatsAppPublisher != null) {
                    { selection, prob, fairOdd -> shareTeamGoalPick(selection, prob, fairOdd) }
                } else null
            )

            // Top Team-Goal Recommendation Highlight
            Surface(
                onClick = {
                    shareTeamGoalPick(
                        selectionLabel = profile.topRecommendationLabel,
                        prob = profile.topRecommendationProb,
                        fairOdd = profile.topRecommendationFairOdd
                    )
                },
                enabled = whatsAppPublisher != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("football_team_goals_top_pick"),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Melhor Entrada • Golos por Equipa", "Best Entry • Team Goals"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = loc(profile.topRecommendationLabel),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = QuantFormatters.percent(profile.topRecommendationProb),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${tr("Odd justa", "Fair odd")} ≥@${QuantFormatters.odd(profile.topRecommendationFairOdd)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (whatsAppPublisher != null) {
                        Spacer(modifier = Modifier.width(8.dp))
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
}

@Composable
private fun TeamGoalsSidePanel(
    side: FootballTeamGoalsSide,
    isLive: Boolean,
    accent: Color,
    onShareLine: ((selection: String, prob: Double, fairOdd: Double) -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = accent.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = if (side.isHome) tr("CASA", "HOME") else tr("FORA", "AWAY"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = side.teamName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isLive) {
                    Text(
                        text = "${side.currentGoals}g • ${tr("xG rest", "rem xG")} ${String.format(Locale.US, "%.2f", side.remainingXg)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1,
                        softWrap = false
                    )
                } else {
                    Text(
                        text = "xG ${String.format(Locale.US, "%.2f", side.remainingXg)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = loc(side.momentumTag),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${tr("Sentimento", "Sentiment")} ${side.sentimentScore}/100",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (side.sentimentScore >= 65) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                )
            }

            side.lines.forEach { item ->
                TeamGoalBetclicLineRow(
                    teamName = side.teamName,
                    item = item,
                    onShareLine = onShareLine
                )
            }
        }
    }
}

@Composable
private fun TeamGoalBetclicLineRow(
    teamName: String,
    item: TeamGoalLineItem,
    onShareLine: ((selection: String, prob: Double, fairOdd: Double) -> Unit)? = null
) {
    val lineText = String.format(Locale.US, "%.1f", item.line).replace('.', ',')
    val lineDot = String.format(Locale.US, "%.1f", item.line)
    val overStrong = !item.isTrap && item.isBestEdgeOver
    val underStrong = !item.isTrap && !item.isBestEdgeOver

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Acima de X,5
        Surface(
            onClick = {
                onShareLine?.invoke("$teamName • Mais $lineDot Golos", item.probOver, item.fairOddOver)
            },
            enabled = onShareLine != null,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("team_goal_over_${teamName.take(8)}_$lineDot"),
            shape = RoundedCornerShape(8.dp),
            color = if (overStrong) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            },
            border = BorderStroke(
                width = if (overStrong) 1.2.dp else 0.8.dp,
                color = if (overStrong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${tr("Acima", "Over")} $lineText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = QuantFormatters.percent(item.probOver),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (overStrong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "≥@${QuantFormatters.odd(item.fairOddOver)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    if (onShareLine != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = tr("Copiar / WhatsApp", "Copy / WhatsApp"),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }

        // Abaixo de X,5
        Surface(
            onClick = {
                onShareLine?.invoke("$teamName • Menos $lineDot Golos", item.probUnder, item.fairOddUnder)
            },
            enabled = onShareLine != null,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("team_goal_under_${teamName.take(8)}_$lineDot"),
            shape = RoundedCornerShape(8.dp),
            color = if (underStrong) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            },
            border = BorderStroke(
                width = if (underStrong) 1.2.dp else 0.8.dp,
                color = if (underStrong) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${tr("Abaixo", "Under")} $lineText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = QuantFormatters.percent(item.probUnder),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (underStrong) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "≥@${QuantFormatters.odd(item.fairOddUnder)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    if (onShareLine != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = tr("Copiar / WhatsApp", "Copy / WhatsApp"),
                            tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}
