package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SportsBaseball
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsHockey
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.quant.RadarSignal
import com.example.quant.SportMode
import com.example.ui.QuantFormatters
import com.example.ui.theme.MonoFontFamily

private enum class RadarStripFilter(val label: String, val tag: String) {
    LIVE("Ao Vivo", "radar_filter_live"),
    PRE_LIVE("Pré-Live Top", "radar_filter_pre"),
    WATCHED("Marcados", "radar_filter_watched")
}

@Composable
fun WatchMatchBellButton(
    isWatched: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val accent = if (isWatched) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = if (isWatched) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
            contentDescription = if (isWatched) "Remover alerta do jogo" else "Marcar jogo para notificação Live",
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun WatchMatchActionPill(
    isWatched: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val accent = if (isWatched) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag),
        shape = MaterialTheme.shapes.small,
        color = if (isWatched) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (isWatched) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isWatched) {
                    "Jogo Marcado no Radar • Notificações Live ATIVAS"
                } else {
                    "Marcar Jogo para Alerta Imediato (Live & Pré)"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun RadarInstantAlertBanner(
    signal: RadarSignal,
    onOpenSignal: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (signal.isLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("radar_instant_alert_banner"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.5.dp, accent),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)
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
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "ALERTA RADAR • ${signal.signalType.badge}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("radar_alert_dismiss")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Fechar alerta",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "${signal.matchTitle} • ${signal.liveScoreOrTime}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${signal.betclicActionLabel} (${QuantFormatters.percent(signal.probability)} • ≥@${QuantFormatters.odd(signal.fairOdd)}) — ${signal.summary}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = onOpenSignal,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("radar_alert_go_bet"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = "Abrir Jogo & Testar Linha Betclic →",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun MultiSportRadarStrip(
    signals: List<RadarSignal>,
    watchedCount: Int,
    onOpenSignal: (SportMode, String) -> Unit,
    onToggleWatch: (SportMode, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val liveSignals = signals.filter { it.isLive }
    val preSignals = signals.filterNot { it.isLive }
    val watchedSignals = signals.filter { it.isWatched }

    var activeFilter by rememberSaveable {
        mutableStateOf(
            when {
                liveSignals.isNotEmpty() -> RadarStripFilter.LIVE
                watchedSignals.isNotEmpty() -> RadarStripFilter.WATCHED
                else -> RadarStripFilter.PRE_LIVE
            }
        )
    }

    val displayed = when (activeFilter) {
        RadarStripFilter.LIVE -> liveSignals
        RadarStripFilter.PRE_LIVE -> preSignals
        RadarStripFilter.WATCHED -> watchedSignals
    }.take(16)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("multi_sport_radar_strip"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = if (liveSignals.isNotEmpty()) 1.5.dp else 1.dp,
            color = if (liveSignals.isNotEmpty()) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
            }
        ),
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Radar,
                        contentDescription = null,
                        tint = if (liveSignals.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Radar Live & Pré-Live (7 Desportos)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Futebol • Basquet • Ténis • NHL • NFL • MLB • UFC",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RadarStripFilter.entries.forEach { tab ->
                    val count = when (tab) {
                        RadarStripFilter.LIVE -> liveSignals.size
                        RadarStripFilter.PRE_LIVE -> preSignals.size
                        RadarStripFilter.WATCHED -> watchedCount
                    }
                    FilterChip(
                        selected = activeFilter == tab,
                        onClick = { activeFilter = tab },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag(tab.tag),
                        label = {
                            Text(
                                text = "${tab.label} ($count)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (tab == RadarStripFilter.LIVE) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            selectedLabelColor = if (tab == RadarStripFilter.LIVE) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    )
                }
            }

            if (displayed.isEmpty()) {
                Text(
                    text = when (activeFilter) {
                        RadarStripFilter.LIVE ->
                            "Sem sinais quentes ao vivo neste segundo — o Radar continua a vigiar a cada 15–20s. Vê os sinais Pré-Live Top!"
                        RadarStripFilter.WATCHED ->
                            "Ainda não marcaste nenhum jogo. Toca no sino (🔔) em qualquer jogo abaixo para receberes notificação imediata."
                        RadarStripFilter.PRE_LIVE ->
                            "Carrega os jogos de hoje para o Radar detetar as entradas Pré-Live Grau S / A+."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(items = displayed, key = { it.alertKey }) { signal ->
                        RadarSignalCard(
                            signal = signal,
                            onClick = { onOpenSignal(signal.sport, signal.matchId) },
                            onToggleWatch = { onToggleWatch(signal.sport, signal.matchId, signal.matchTitle) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarSignalCard(
    signal: RadarSignal,
    onClick: () -> Unit,
    onToggleWatch: () -> Unit
) {
    val accent = when {
        signal.isLive -> MaterialTheme.colorScheme.error
        signal.sport == SportMode.FOOTBALL || signal.sport == SportMode.BASEBALL -> MaterialTheme.colorScheme.primary
        signal.sport == SportMode.BASKETBALL || signal.sport == SportMode.AMERICAN_FOOTBALL -> MaterialTheme.colorScheme.tertiary
        signal.sport == SportMode.MMA -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }
    val sportIcon = when (signal.sport) {
        SportMode.FOOTBALL -> Icons.Filled.SportsSoccer
        SportMode.BASKETBALL -> Icons.Filled.SportsBasketball
        SportMode.TENNIS -> Icons.Filled.SportsTennis
        SportMode.HOCKEY -> Icons.Filled.SportsHockey
        SportMode.AMERICAN_FOOTBALL -> Icons.Filled.SportsFootball
        SportMode.BASEBALL -> Icons.Filled.SportsBaseball
        SportMode.MMA -> Icons.Filled.SportsMma
    }

    Surface(
        modifier = Modifier
            .width(276.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .testTag("radar_signal_${signal.matchId}"),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (signal.isLive) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                        )
                    }
                    Icon(
                        imageVector = sportIcon,
                        contentDescription = signal.sport.label,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "${signal.signalType.badge} • ${signal.liveScoreOrTime}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                WatchMatchBellButton(
                    isWatched = signal.isWatched,
                    onClick = onToggleWatch,
                    testTag = "radar_card_watch_${signal.matchId}"
                )
            }

            Text(
                text = signal.matchTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = signal.betclicActionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${QuantFormatters.percent(signal.probability)} • ≥@${QuantFormatters.odd(signal.fairOdd)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Text(
                text = signal.summary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
