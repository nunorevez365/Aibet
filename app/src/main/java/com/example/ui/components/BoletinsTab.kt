package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.quant.AnalysisBundle
import com.example.quant.BasketballSlip
import com.example.quant.CrossSportSlip
import com.example.quant.CyclePreset
import com.example.quant.GeneratedSlip
import com.example.quant.GroundingSource
import com.example.quant.MonteCarloReport
import com.example.quant.ProSportSlip
import com.example.quant.QuantEngine
import com.example.quant.SelectableDay
import com.example.quant.SportMode
import com.example.quant.StakeMode
import com.example.quant.TemporalCycleInfo
import com.example.quant.TennisSlip
import com.example.ui.AnalysisUiState
import com.example.ui.BasketballUiState
import com.example.ui.BetUiState
import com.example.ui.LocalAppStrings
import com.example.ui.ProSportUiState
import com.example.ui.QuantFormatters
import com.example.ui.TennisUiState
import com.example.ui.loc
import com.example.ui.localizedSportLabel
import com.example.ui.theme.MonoFontFamily
import com.example.ui.tr

@Composable
fun BoletinsTab(
    uiState: BetUiState,
    onSelectSport: (SportMode) -> Unit,
    onSelectCyclePreset: (CyclePreset) -> Unit,
    onToggleDate: (String) -> Unit,
    onAnalyzeClick: () -> Unit,
    onRestoreCachedAnalysis: () -> Unit,
    onStakeModeChange: (StakeMode) -> Unit,
    onBudgetInputChange: (String) -> Unit,
    onBudgetPresetClick: (Double) -> Unit,
    onRiskPercentChange: (Double) -> Unit = {},
    onToggleSlip3Variant: (Boolean) -> Unit,
    onSaveSlip: (GeneratedSlip) -> Unit,
    onSaveAllSlips: () -> Unit,
    onSaveBasketballSlip: (BasketballSlip) -> Unit,
    onSaveAllBasketballSlips: () -> Unit,
    onSaveTennisSlip: (TennisSlip) -> Unit,
    onSaveAllTennisSlips: () -> Unit,
    onSaveProSportSlip: (ProSportSlip) -> Unit = {},
    onSaveAllProSportSlips: (SportMode) -> Unit = {},
    onLoadExtraMultiples: () -> Unit = {},
    onSaveCrossSportSlip: (CrossSportSlip) -> Unit = {},
    onSaveAllCrossSportSlips: () -> Unit = {},
    onOpenMatrixById: (SportMode, String) -> Unit,
    onOpenAllToday: () -> Unit = {}
) {
    val isCurrentlyLoading = when (uiState.sportMode) {
        SportMode.FOOTBALL -> uiState.analysisState is AnalysisUiState.Analyzing
        SportMode.BASKETBALL -> uiState.basketballState is BasketballUiState.Analyzing
        SportMode.TENNIS -> uiState.tennisState is TennisUiState.Analyzing
        else -> uiState.proSportStates[uiState.sportMode] is ProSportUiState.Analyzing
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "hero_header") {
            QuantHeroBanner(
                cycleInfo = uiState.cycleInfo,
                sportMode = uiState.sportMode
            )
        }

        item(key = "sport_mode_switcher") {
            SportModeSelectorRow(
                sportMode = uiState.sportMode,
                onSelectSport = onSelectSport
            )
        }

        item(key = "all_today_quick_cta") {
            val todayCount = uiState.allTodaySlate.totalCount
            OutlinedButton(
                onClick = onOpenAllToday,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("boletins_all_today_button"),
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.30f),
                    contentColor = MaterialTheme.colorScheme.secondary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (todayCount > 0) {
                        tr("TODOS os Jogos Hoje • Pré & Live ($todayCount)", "ALL Games Today • Pre & Live ($todayCount)")
                    } else {
                        tr("TODOS os Jogos Hoje • Pré & Live", "ALL Games Today • Pre & Live")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        item(key = "cycle_day_selector") {
            CycleDaySelectorCard(
                selectableDays = uiState.selectableDays,
                activePreset = uiState.activePreset,
                selectedDatesIso = uiState.selectedDatesIso,
                onSelectPreset = onSelectCyclePreset,
                onToggleDate = onToggleDate
            )
        }

        item(key = "stake_panel") {
            BankrollControlCard(
                stakeMode = uiState.stakeMode,
                budgetInput = uiState.budgetInput,
                budgetAmount = uiState.budgetAmount,
                riskPercentPerBet = uiState.riskPercentPerBet,
                onStakeModeChange = onStakeModeChange,
                onBudgetInputChange = onBudgetInputChange,
                onBudgetPresetClick = onBudgetPresetClick,
                onRiskPercentChange = onRiskPercentChange
            )
        }

        if (uiState.stakeMode == StakeMode.REAL_BANKROLL) {
            item(key = "daily_target_10_panel") {
                DailyTargetProgressCard(report = uiState.dailyTargetReport)
            }
        }

        item(key = "cta_analyze") {
            AnalyzePipelineButton(
                isLoading = isCurrentlyLoading,
                sportMode = uiState.sportMode,
                onClick = onAnalyzeClick
            )
        }

        when (uiState.sportMode) {
        SportMode.BASKETBALL -> {
            when (val bkState = uiState.basketballState) {
                is BasketballUiState.Idle -> {
                    item(key = "bk_idle") {
                        IdleMethodologyCard(sportMode = SportMode.BASKETBALL)
                    }
                }
                is BasketballUiState.Analyzing -> {
                    item(key = "bk_analyzing") {
                        PipelineProgressCard(
                            stepIndex = bkState.stepIndex,
                            stepLabel = bkState.stepLabel
                        )
                    }
                }
                is BasketballUiState.Error -> {
                    item(key = "bk_error") {
                        ErrorCard(
                            message = bkState.message,
                            canRestoreCached = bkState.canRestoreCached,
                            onRetry = onAnalyzeClick,
                            onRestoreCached = onRestoreCachedAnalysis
                        )
                    }
                }
                is BasketballUiState.Success -> {
                    val bundle = bkState.bundle
                    val activeSlips = bundle.slips.ifEmpty { listOf(bundle.slip1, bundle.slip2, bundle.slip3Base) }
                    val activeMc = bundle.monteCarloBase

                    item(key = "bk_monte_carlo") {
                        MonteCarloTelemetryCard(
                            report = activeMc,
                            stakeMode = bundle.stakeMode,
                            matchCount = bundle.matches.size,
                            summaryNote = bundle.modelSummaryNote
                        )
                    }

                    item(key = "bk_slips_header") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = tr("Boletins Basquetebol (${activeSlips.size})", "Basketball Slips (${activeSlips.size})"),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = tr("Projeção Inteligente de Pontos + Quartos • Boletins Independentes", "Smart Points Projection + Quarters • Independent Slips"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val bkAllLegs = activeSlips.flatMap { it.selections }
                                val bkLiveLegs = bkAllLegs.count { it.isLive }
                                DiversificationBadgeStrip(
                                    slipCount = activeSlips.size,
                                    uniqueMatches = bundle.uniqueMatchCount,
                                    repeatedMatches = bundle.repeatedMatchCount,
                                    preMatchLegCount = bkAllLegs.size - bkLiveLegs,
                                    liveLegCount = bkLiveLegs
                                )
                            }
                            OutlinedButton(
                                onClick = onSaveAllBasketballSlips,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("save_all_basket_slips_button"),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BookmarkAdded,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = tr("Guardar Todos os ${activeSlips.size} Boletins", "Save All ${activeSlips.size} Slips"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    items(
                        items = activeSlips,
                        key = { "bk_slip_${it.type.code}" }
                    ) { slip ->
                        val idx = activeSlips.indexOf(slip)
                        val (accentColor, accentContainer) = when (idx % 3) {
                            0 -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
                            1 -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.tertiaryContainer
                        }
                        BasketballSlipCard(
                            slip = slip,
                            accentColor = accentColor,
                            accentContainer = accentContainer,
                            isSaved = uiState.savedBasketballSlipKeys.contains("${slip.type.code}_${slip.isFullLeverageVariant}"),
                            bundle = bundle,
                            onSave = { onSaveBasketballSlip(slip) },
                            onOpenMatchById = { id -> onOpenMatrixById(SportMode.BASKETBALL, id) }
                        )
                    }

                    if (bundle.groundingSources.isNotEmpty() || bundle.searchQueries.isNotEmpty()) {
                        item(key = "bk_sources") {
                            GroundingSourcesCard(
                                sources = bundle.groundingSources,
                                queries = bundle.searchQueries
                            )
                        }
                    }
                }
            }
        }
        SportMode.TENNIS -> {
            when (val tnState = uiState.tennisState) {
                is TennisUiState.Idle -> {
                    item(key = "tn_idle") {
                        IdleMethodologyCard(sportMode = SportMode.TENNIS)
                    }
                }
                is TennisUiState.Analyzing -> {
                    item(key = "tn_analyzing") {
                        PipelineProgressCard(
                            stepIndex = tnState.stepIndex,
                            stepLabel = tnState.stepLabel
                        )
                    }
                }
                is TennisUiState.Error -> {
                    item(key = "tn_error") {
                        ErrorCard(
                            message = tnState.message,
                            canRestoreCached = tnState.canRestoreCached,
                            onRetry = onAnalyzeClick,
                            onRestoreCached = onRestoreCachedAnalysis
                        )
                    }
                }
                is TennisUiState.Success -> {
                    val bundle = tnState.bundle
                    val activeSlips = bundle.slips.ifEmpty { listOf(bundle.slip1, bundle.slip2, bundle.slip3Base) }
                    val activeMc = bundle.monteCarloBase

                    item(key = "tn_monte_carlo") {
                        MonteCarloTelemetryCard(
                            report = activeMc,
                            stakeMode = bundle.stakeMode,
                            matchCount = bundle.matches.size,
                            summaryNote = bundle.modelSummaryNote
                        )
                    }

                    item(key = "tn_slips_header") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = tr("Boletins Ténis ATP/WTA (${activeSlips.size})", "ATP/WTA Tennis Slips (${activeSlips.size})"),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = tr("Análise IA de Serviço + Sets + Jogos • Boletins Independentes", "AI Serve Analysis + Sets + Games • Independent Slips"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val tnAllLegs = activeSlips.flatMap { it.selections }
                                val tnLiveLegs = tnAllLegs.count { it.isLive }
                                DiversificationBadgeStrip(
                                    slipCount = activeSlips.size,
                                    uniqueMatches = bundle.uniqueMatchCount,
                                    repeatedMatches = bundle.repeatedMatchCount,
                                    preMatchLegCount = tnAllLegs.size - tnLiveLegs,
                                    liveLegCount = tnLiveLegs
                                )
                            }
                            OutlinedButton(
                                onClick = onSaveAllTennisSlips,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("save_all_tennis_slips_button"),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BookmarkAdded,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = tr("Guardar Todos os ${activeSlips.size} Boletins", "Save All ${activeSlips.size} Slips"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    items(
                        items = activeSlips,
                        key = { "tn_slip_${it.type.code}" }
                    ) { slip ->
                        val idx = activeSlips.indexOf(slip)
                        val (accentColor, accentContainer) = when (idx % 3) {
                            0 -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
                            1 -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.tertiaryContainer
                        }
                        TennisSlipCard(
                            slip = slip,
                            accentColor = accentColor,
                            accentContainer = accentContainer,
                            isSaved = uiState.savedTennisSlipKeys.contains("${slip.type.code}_${slip.isFullLeverageVariant}"),
                            bundle = bundle,
                            onSave = { onSaveTennisSlip(slip) },
                            onOpenMatchById = { id -> onOpenMatrixById(SportMode.TENNIS, id) }
                        )
                    }

                    if (bundle.groundingSources.isNotEmpty() || bundle.searchQueries.isNotEmpty()) {
                        item(key = "tn_sources") {
                            GroundingSourcesCard(
                                sources = bundle.groundingSources,
                                queries = bundle.searchQueries
                            )
                        }
                    }
                }
            }
        }
        SportMode.FOOTBALL -> {
        when (val state = uiState.analysisState) {
            is AnalysisUiState.Idle -> {
                item(key = "idle_state") {
                    IdleMethodologyCard(sportMode = SportMode.FOOTBALL)
                }
            }

            is AnalysisUiState.Analyzing -> {
                item(key = "analyzing_card") {
                    PipelineProgressCard(
                        stepIndex = state.stepIndex,
                        stepLabel = state.stepLabel
                    )
                }
            }

            is AnalysisUiState.Error -> {
                item(key = "error_card") {
                    ErrorCard(
                        message = state.message,
                        canRestoreCached = state.canRestoreCached,
                        onRetry = onAnalyzeClick,
                        onRestoreCached = onRestoreCachedAnalysis
                    )
                }
            }

            is AnalysisUiState.Success -> {
                val bundle = state.bundle
                val activeSlips = bundle.slips.ifEmpty { listOf(bundle.slip1, bundle.slip2, bundle.slip3Base) }
                val activeMc = bundle.monteCarloBase

                item(key = "monte_carlo") {
                    MonteCarloTelemetryCard(
                        report = activeMc,
                        stakeMode = bundle.stakeMode,
                        matchCount = bundle.matches.size,
                        summaryNote = bundle.modelSummaryNote
                    )
                }

                item(key = "adaptive_value_radar") {
                    AdaptiveAiAndValueOddsCard(
                        bundle = bundle,
                        onOpenMatchById = { id -> onOpenMatrixById(SportMode.FOOTBALL, id) }
                    )
                }

                item(key = "slips_header") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = tr("Boletins BetQuant AI (${activeSlips.size})", "BetQuant AI Slips (${activeSlips.size})"),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = tr("Motor Auto-Adaptativo • Carteira Independente de Alta Probabilidade", "Self-Adaptive Engine • Independent High-Probability Portfolio"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val fbAllLegs = activeSlips.flatMap { it.selections }
                            val fbLiveLegs = fbAllLegs.count { it.isLive }
                            DiversificationBadgeStrip(
                                slipCount = activeSlips.size,
                                uniqueMatches = bundle.uniqueMatchCount,
                                repeatedMatches = bundle.repeatedMatchCount,
                                preMatchLegCount = fbAllLegs.size - fbLiveLegs,
                                liveLegCount = fbLiveLegs
                            )
                        }
                        OutlinedButton(
                            onClick = onSaveAllSlips,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_all_slips_button"),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdded,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tr("Guardar Todos os ${activeSlips.size} Boletins", "Save All ${activeSlips.size} Slips"),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                items(
                    items = activeSlips,
                    key = { "fb_slip_${it.type.code}" }
                ) { slip ->
                    val idx = activeSlips.indexOf(slip)
                    val (accentColor, accentContainer) = when (idx % 3) {
                        0 -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
                        1 -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.tertiaryContainer
                    }
                    GeneratedSlipCard(
                        slip = slip,
                        accentColor = accentColor,
                        accentContainer = accentContainer,
                        isSaved = uiState.savedSlipKeys.contains("${slip.type.code}_${slip.isFullLeverageVariant}"),
                        bundle = bundle,
                        onSave = { onSaveSlip(slip) },
                        onOpenMatchById = { id -> onOpenMatrixById(SportMode.FOOTBALL, id) }
                    )
                }

                if (bundle.groundingSources.isNotEmpty() || bundle.searchQueries.isNotEmpty()) {
                    item(key = "grounding_sources") {
                        GroundingSourcesCard(
                            sources = bundle.groundingSources,
                            queries = bundle.searchQueries
                        )
                    }
                }
            }
        }
        }
        else -> {
            val activeSport = uiState.sportMode
            val proState = uiState.proSportStates[activeSport] ?: ProSportUiState.Idle
            val savedKeys = uiState.savedProSportSlipKeys[activeSport].orEmpty()
            when (proState) {
                is ProSportUiState.Idle -> {
                    item(key = "pro_idle_${activeSport.name}") {
                        IdleMethodologyCard(sportMode = activeSport)
                    }
                }
                is ProSportUiState.Analyzing -> {
                    item(key = "pro_analyzing_${activeSport.name}") {
                        PipelineProgressCard(
                            stepIndex = proState.stepIndex,
                            stepLabel = proState.stepLabel
                        )
                    }
                }
                is ProSportUiState.Error -> {
                    item(key = "pro_error_${activeSport.name}") {
                        ErrorCard(
                            message = proState.message,
                            canRestoreCached = proState.canRestoreCached,
                            onRetry = onAnalyzeClick,
                            onRestoreCached = onRestoreCachedAnalysis
                        )
                    }
                }
                is ProSportUiState.Success -> {
                    val bundle = proState.bundle
                    val activeSlip3 = if (uiState.useFullLeverageSlip3) bundle.slip3Full else bundle.slip3Base
                    val activeMc = if (uiState.useFullLeverageSlip3) bundle.monteCarloFull else bundle.monteCarloBase

                    item(key = "pro_mc_${activeSport.name}") {
                        MonteCarloTelemetryCard(
                            report = activeMc,
                            stakeMode = bundle.stakeMode,
                            matchCount = bundle.matches.size,
                            summaryNote = bundle.modelSummaryNote
                        )
                    }

                    item(key = "pro_slips_header_${activeSport.name}") {
                        val spAccent = proSportAccentColor(activeSport)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val sportTitle = localizedSportLabel(activeSport, LocalAppStrings.current.language)
                                Text(
                                    text = tr("Boletins $sportTitle (3)", "$sportTitle Slips (3)"),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = tr("Motor BetQuant AI • Análise por Períodos + Filtro de Risco", "BetQuant AI Engine • Period Analysis + Risk Filter"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = { onSaveAllProSportSlips(activeSport) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("save_all_pro_slips_${activeSport.name.lowercase()}"),
                                border = BorderStroke(1.dp, spAccent)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BookmarkAdded,
                                    contentDescription = null,
                                    tint = spAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = tr("Guardar Todos os Boletins", "Save All Slips"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = spAccent,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    item(key = "pro_slip_1_${activeSport.name}") {
                        ProSportSlipCard(
                            slip = bundle.slip1,
                            accentColor = MaterialTheme.colorScheme.primary,
                            accentContainer = MaterialTheme.colorScheme.primaryContainer,
                            isSaved = savedKeys.contains("${bundle.slip1.type.code}_${bundle.slip1.isFullLeverageVariant}"),
                            onSave = { onSaveProSportSlip(bundle.slip1) },
                            onOpenMatchById = { id -> onOpenMatrixById(activeSport, id) }
                        )
                    }

                    item(key = "pro_slip_2_${activeSport.name}") {
                        ProSportSlipCard(
                            slip = bundle.slip2,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            accentContainer = MaterialTheme.colorScheme.secondaryContainer,
                            isSaved = savedKeys.contains("${bundle.slip2.type.code}_${bundle.slip2.isFullLeverageVariant}"),
                            onSave = { onSaveProSportSlip(bundle.slip2) },
                            onOpenMatchById = { id -> onOpenMatrixById(activeSport, id) }
                        )
                    }

                    item(key = "pro_slip_3_${activeSport.name}") {
                        ProSportSlipCard(
                            slip = activeSlip3,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            accentContainer = MaterialTheme.colorScheme.tertiaryContainer,
                            isSaved = savedKeys.contains("${activeSlip3.type.code}_${activeSlip3.isFullLeverageVariant}"),
                            showLeverageToggle = true,
                            isFullLeverage = uiState.useFullLeverageSlip3,
                            onToggleLeverage = onToggleSlip3Variant,
                            onSave = { onSaveProSportSlip(activeSlip3) },
                            onOpenMatchById = { id -> onOpenMatrixById(activeSport, id) }
                        )
                    }

                    if (bundle.groundingSources.isNotEmpty() || bundle.searchQueries.isNotEmpty()) {
                        item(key = "pro_sources_${activeSport.name}") {
                            GroundingSourcesCard(
                                sources = bundle.groundingSources,
                                queries = bundle.searchQueries
                            )
                        }
                    }
                }
            }
        }
        }

        // === 3 EXTRA MULTIPLES: BASKETBALL & TENNIS ===
        if (uiState.extraBasketTennisSlips.isEmpty()) {
            item(key = "extra_basket_tennis_loader") {
                CrossSportMultiplesLoaderCard(
                    isLoading = uiState.isLoadingExtraMultiples,
                    onLoadExtras = onLoadExtraMultiples
                )
            }
        } else {
            item(key = "extra_basket_tennis_header") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = tr(
                                "Múltiplas Extra • Basquetebol & Ténis (${uiState.extraBasketTennisSlips.size})",
                                "Extra Multiples • Basketball & Tennis (${uiState.extraBasketTennisSlips.size})"
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = tr(
                                "3 combinações extra com gestão automática (${uiState.riskPercentPerBet.toInt()}% da banca) e pesquisa Betclic em 1 toque",
                                "3 extra combos with automatic risk management (${uiState.riskPercentPerBet.toInt()}% bankroll) & 1-tap Betclic finder"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSaveAllCrossSportSlips,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("save_all_extra_multiples_button"),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdded,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tr(
                                    "Guardar ${uiState.extraBasketTennisSlips.size} Extra",
                                    "Save ${uiState.extraBasketTennisSlips.size} Extras"
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.tertiary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uiState.extraBasketTennisSlips.size < 3 && !uiState.isLoadingExtraMultiples) {
                            OutlinedButton(
                                onClick = onLoadExtraMultiples,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("refresh_extra_multiples_button"),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = tr("Completar 3 múltiplas", "Complete 3 multiples"),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            items(
                items = uiState.extraBasketTennisSlips,
                key = { "extra_cross_${it.type.code}" }
            ) { extraSlip ->
                CrossSportSlipCard(
                    slip = extraSlip,
                    isSaved = uiState.savedCrossSportSlipKeys.contains(extraSlip.type.code),
                    onSave = { onSaveCrossSportSlip(extraSlip) },
                    onOpenMatchById = onOpenMatrixById
                )
            }
        }
    }
}

@Composable
private fun QuantHeroBanner(
    cycleInfo: TemporalCycleInfo,
    sportMode: SportMode
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 164.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_quant_hero_1795077792709),
                contentDescription = stringResource(R.string.cd_hero_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.35f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = cycleInfo.cycle.code,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = stringResource(R.string.cd_info_cycle),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${cycleInfo.currentTimeWet} ${cycleInfo.timezoneLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                val dateRangeLabel = if (cycleInfo.startDateIso == cycleInfo.endDateIso) {
                    "${loc(cycleInfo.cycle.daySpanLabel)} • ${cycleInfo.startDateIso}"
                } else {
                    "${loc(cycleInfo.cycle.daySpanLabel)} • ${cycleInfo.startDateIso} → ${cycleInfo.endDateIso}"
                }
                Text(
                    text = dateRangeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )

                val targetCompText = when (sportMode) {
                    SportMode.BASKETBALL -> tr(
                        "NBA, WNBA & NCAA • Pontos por Quarto (Q1–Q4), Handicap, Over/Under e Margem Segura",
                        "NBA, WNBA & NCAA • Quarter Points (Q1–Q4), Handicap, Over/Under & Safe Margin"
                    )
                    SportMode.TENNIS -> tr(
                        "ATP & WTA Tour • Análise IA de Serviço, Sets Exatos, Total de Jogos, Handicap e Tie-Break",
                        "ATP & WTA Tour • AI Serve Analysis, Exact Sets, Total Games, Handicap & Tie-Break"
                    )
                    SportMode.HOCKEY -> tr(
                        "NHL Hóquei no Gelo • Projeção de Golos, 3 Períodos Live, Tempo Reg. 1X/X2, Puck Line e Totais",
                        "NHL Ice Hockey • Goal Projection, 3 Live Periods, Reg. Time 1X/X2, Puck Line & Totals"
                    )
                    SportMode.AMERICAN_FOOTBALL -> tr(
                        "NFL & NCAA • Quartos Q1–Q4 + Intervalo, Spread, Totais de Pontos e Filtro de Risco",
                        "NFL & NCAA • Quarters Q1–Q4 + Halftime, Spread, Total Points & Risk Filter"
                    )
                    SportMode.BASEBALL -> tr(
                        "MLB Basebol • Runs 9 Innings, F5 1.ª Metade, Run Line ±1.5 e Totais Seguros",
                        "MLB Baseball • 9-Inning Runs, F5 First Half, Run Line ±1.5 & Safe Totals"
                    )
                    SportMode.MMA -> tr(
                        "UFC / MMA • Análise IA de Combates, Vencedor ML, Total de Rounds e Decisão vs Antes do Limite",
                        "UFC / MMA • AI Fight Analysis, Moneyline Winner, Total Rounds & Decision vs Inside Distance"
                    )
                    SportMode.FOOTBALL -> loc(cycleInfo.cycle.targetCompetitions)
                }
                Text(
                    text = targetCompText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CycleDaySelectorCard(
    selectableDays: List<SelectableDay>,
    activePreset: CyclePreset,
    selectedDatesIso: Set<String>,
    onSelectPreset: (CyclePreset) -> Unit,
    onToggleDate: (String) -> Unit
) {
    val quickPresets = listOf(
        CyclePreset.WEEKEND_FRI_SUN,
        CyclePreset.MIDWEEK_MON_THU,
        CyclePreset.TODAY
    )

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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tr("Dias & Ciclo dos Jogos", "Match Days & Cycle"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    val count = selectedDatesIso.size
                    Text(
                        text = if (count == 1) tr("1 dia", "1 day") else tr("$count dias", "$count days"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Quick Cycle Presets: Sex–Dom | Seg–Qui | Hoje
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickPresets.forEach { preset ->
                    val isSelected = activePreset == preset
                    val presetText = when (preset) {
                        CyclePreset.WEEKEND_FRI_SUN -> tr("Sex–Dom", "Fri–Sun")
                        CyclePreset.MIDWEEK_MON_THU -> tr("Seg–Qui", "Mon–Thu")
                        CyclePreset.TODAY -> tr("Hoje", "Today")
                        CyclePreset.CUSTOM -> tr("Personalizado", "Custom")
                    }
                    Surface(
                        onClick = { onSelectPreset(preset) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("cycle_preset_${preset.name.lowercase()}"),
                        shape = MaterialTheme.shapes.small,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = presetText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Individual multi-select day strip
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(selectableDays, key = { it.isoDate }) { day ->
                    val isSelected = day.isoDate in selectedDatesIso
                    val weekdayLabel = when (day.shortWeekday.trim().lowercase()) {
                        "seg" -> tr("Seg", "Mon")
                        "ter" -> tr("Ter", "Tue")
                        "qua" -> tr("Qua", "Wed")
                        "qui" -> tr("Qui", "Thu")
                        "sex" -> tr("Sex", "Fri")
                        "sáb", "sab" -> tr("Sáb", "Sat")
                        "dom" -> tr("Dom", "Sun")
                        else -> day.shortWeekday
                    }
                    Surface(
                        onClick = { onToggleDate(day.isoDate) },
                        modifier = Modifier
                            .widthIn(min = 66.dp)
                            .heightIn(min = 56.dp)
                            .testTag("day_chip_${day.isoDate}"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = weekdayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else if (day.isWeekend) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = day.dayMonth,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Text(
                text = tr(
                    "Só analisa jogos oficiais exatamente nos dias selecionados (hora de Portugal).",
                    "Analyzes official matches strictly on the selected days (Lisbon time)."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BankrollControlCard(
    stakeMode: StakeMode,
    budgetInput: String,
    budgetAmount: Double,
    riskPercentPerBet: Double,
    onStakeModeChange: (StakeMode) -> Unit,
    onBudgetInputChange: (String) -> Unit,
    onBudgetPresetClick: (Double) -> Unit,
    onRiskPercentChange: (Double) -> Unit
) {
    val portfolioAlloc = QuantEngine.computePortfolioStakeAllocation(
        stakeMode = stakeMode,
        totalBudget = budgetAmount,
        riskPercentPerBet = riskPercentPerBet,
        slipCount = 6
    )
    val presets = if (stakeMode == StakeMode.FREEBET) {
        listOf(5.0, 10.0, 15.0, 25.0)
    } else {
        listOf(10.0, 25.0, 50.0, 100.0)
    }
    val orderedModes = listOf(StakeMode.REAL_BANKROLL, StakeMode.FREEBET)
    val riskPctInt = riskPercentPerBet.toInt()
    val protectedPctInt = if (budgetAmount > 0.0) {
        ((portfolioAlloc.protectedCash / budgetAmount) * 100.0).toInt().coerceIn(0, 100)
    } else 0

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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                orderedModes.forEach { mode ->
                    val selected = stakeMode == mode
                    Surface(
                        onClick = { onStakeModeChange(mode) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mode_${mode.name.lowercase()}"),
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) {
                            if (mode == StakeMode.FREEBET) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) {
                                if (mode == StakeMode.FREEBET) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (mode == StakeMode.FREEBET) Icons.Filled.Bolt else Icons.Outlined.Savings,
                                contentDescription = null,
                                tint = if (selected) {
                                    if (mode == StakeMode.FREEBET) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (mode == StakeMode.FREEBET) tr("Freebet", "Freebet") else tr("Saldo Real", "Real Bankroll"),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Full-width amount input (never crushed on narrow screens)
            OutlinedTextField(
                value = budgetInput,
                onValueChange = onBudgetInputChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("budget_amount_input"),
                singleLine = true,
                label = {
                    Text(
                        text = if (stakeMode == StakeMode.FREEBET) {
                            tr("Valor da Freebet (€)", "Freebet Amount (€)")
                        } else {
                            tr("Banca Disponível (€)", "Available Bankroll (€)")
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                )
            )

            // Evenly spaced full-width preset buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { amount ->
                    val isSelected = kotlin.math.abs(budgetAmount - amount) < 0.01
                    Surface(
                        onClick = { onBudgetPresetClick(amount) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("preset_${amount.toInt()}"),
                        shape = MaterialTheme.shapes.small,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${amount.toInt()}€",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = MonoFontFamily,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Risk per bet selector (Real Bankroll only)
            if (stakeMode == StakeMode.REAL_BANKROLL) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Risco por Aposta (Gestão Profissional)", "Risk per Bet (Pro Bankroll Control)"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "${riskPctInt}% = ${QuantFormatters.euro(portfolioAlloc.perSlipStake)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuantEngine.RISK_PERCENT_PRESETS.forEach { pct ->
                            val isSelected = kotlin.math.abs(riskPercentPerBet - pct) < 0.01
                            val isRecommended = kotlin.math.abs(pct - QuantEngine.DEFAULT_RISK_PERCENT_PER_BET) < 0.01
                            Surface(
                                onClick = { onRiskPercentChange(pct) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("risk_preset_${pct.toInt()}"),
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    }
                                )
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isRecommended) "${pct.toInt()}% ★" else "${pct.toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Stake Allocation Breakdown Strip (6 Independent Slips)
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = tr("Gestão Automática • 6 Boletins Independentes", "Automatic Management • 6 Independent Slips"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (stakeMode == StakeMode.REAL_BANKROLL) {
                            Text(
                                text = tr(
                                    "Caixa Protegida ($protectedPctInt%): ${QuantFormatters.euro(portfolioAlloc.protectedCash)}",
                                    "Protected Reserve ($protectedPctInt%): ${QuantFormatters.euro(portfolioAlloc.protectedCash)}"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = tr(
                                    "Padrão 5% por boletim (6×0,50€ = 3,00€ em jogo; 7,00€ protegidos numa banca de 10€). Zero jogos repetidos entre boletins.",
                                    "Default 5% per slip (6×€0.50 = €3.00 deployed; €7.00 protected on €10 bankroll). Zero repeated matches across slips."
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = tr("SNR • Freebet dividida pelos boletins independentes", "SNR • Freebet split across independent slips"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AllocationPill(
                            label = if (stakeMode == StakeMode.REAL_BANKROLL) tr("Por Boletim ($riskPctInt%)", "Per Slip ($riskPctInt%)") else tr("Por Boletim", "Per Slip"),
                            value = QuantFormatters.euro(portfolioAlloc.perSlipStake),
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        AllocationPill(
                            label = tr("Total (6 Bol.)", "Total (6 Slips)"),
                            value = QuantFormatters.euro(portfolioAlloc.totalDeployed),
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        AllocationPill(
                            label = tr("Reserva ($protectedPctInt%)", "Reserve ($protectedPctInt%)"),
                            value = QuantFormatters.euro(portfolioAlloc.protectedCash),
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
private fun AllocationPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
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
private fun AnalyzePipelineButton(
    isLoading: Boolean,
    sportMode: SportMode,
    onClick: () -> Unit
) {
    val accentBg = when (sportMode) {
        SportMode.BASKETBALL, SportMode.AMERICAN_FOOTBALL -> MaterialTheme.colorScheme.tertiary
        SportMode.TENNIS, SportMode.HOCKEY -> MaterialTheme.colorScheme.secondary
        SportMode.MMA -> MaterialTheme.colorScheme.error
        SportMode.FOOTBALL, SportMode.BASEBALL -> MaterialTheme.colorScheme.primary
    }
    val accentFg = when (sportMode) {
        SportMode.BASKETBALL, SportMode.AMERICAN_FOOTBALL -> MaterialTheme.colorScheme.onTertiary
        SportMode.TENNIS, SportMode.HOCKEY -> MaterialTheme.colorScheme.onSecondary
        SportMode.MMA -> MaterialTheme.colorScheme.onError
        SportMode.FOOTBALL, SportMode.BASEBALL -> MaterialTheme.colorScheme.onPrimary
    }
    val ctaLabel = when (sportMode) {
        SportMode.BASKETBALL -> tr("Analisar Basquetebol & Gerar Boletins", "Analyze Basketball & Generate Slips")
        SportMode.TENNIS -> tr("Analisar Ténis & Gerar Boletins", "Analyze Tennis & Generate Slips")
        SportMode.HOCKEY -> tr("Analisar Hóquei NHL & Gerar Boletins", "Analyze NHL Hockey & Generate Slips")
        SportMode.AMERICAN_FOOTBALL -> tr("Analisar NFL/NCAA & Gerar Boletins", "Analyze NFL/NCAA & Generate Slips")
        SportMode.BASEBALL -> tr("Analisar Basebol MLB & Gerar Boletins", "Analyze MLB Baseball & Generate Slips")
        SportMode.MMA -> tr("Analisar UFC / MMA & Gerar Boletins", "Analyze UFC / MMA & Generate Slips")
        SportMode.FOOTBALL -> tr("Analisar Jogos & Gerar Boletins", "Analyze Matches & Generate Slips")
    }

    Button(
        onClick = onClick,
        enabled = !isLoading,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("analyze_generate_button"),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = accentBg,
            contentColor = accentFg,
            disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
            disabledContentColor = MaterialTheme.colorScheme.primary
        )
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = tr("A analisar jogos…", "Analyzing matches…"),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Icon(
                imageVector = Icons.Filled.AutoGraph,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = ctaLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PipelineProgressCard(stepIndex: Int, stepLabel: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = tr("Análise BetQuant AI Ativa", "BetQuant AI Analysis Active"),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            LinearProgressIndicator(
                progress = { (stepIndex / 4f).coerceIn(0.15f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
            Text(
                text = loc(stepLabel),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    canRestoreCached: Boolean,
    onRetry: () -> Unit,
    onRestoreCached: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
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
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = tr("Erro na Recolha de Dados", "Data Retrieval Error"),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text(
                text = loc(message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("retry_analyze_button"),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tr("Tentar Novamente", "Try Again"),
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    softWrap = false
                )
            }
            if (canRestoreCached) {
                OutlinedButton(
                    onClick = onRestoreCached,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("restore_cached_analysis_button"),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
                ) {
                    Text(
                        text = tr("Restaurar Última Análise Guardada", "Restore Last Saved Analysis"),
                        color = MaterialTheme.colorScheme.secondary,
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
private fun IdleMethodologyCard(sportMode: SportMode) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = when (sportMode) {
                    SportMode.BASKETBALL -> tr("BetQuant AI • Basquetebol Pronto", "BetQuant AI • Basketball Ready")
                    SportMode.TENNIS -> tr("BetQuant AI • Ténis Pronto", "BetQuant AI • Tennis Ready")
                    SportMode.HOCKEY -> tr("BetQuant AI • Hóquei NHL Pronto", "BetQuant AI • NHL Hockey Ready")
                    SportMode.AMERICAN_FOOTBALL -> tr("BetQuant AI • NFL / NCAA Pronto", "BetQuant AI • NFL / NCAA Ready")
                    SportMode.BASEBALL -> tr("BetQuant AI • Basebol MLB Pronto", "BetQuant AI • MLB Baseball Ready")
                    SportMode.MMA -> tr("BetQuant AI • UFC / MMA Pronto", "BetQuant AI • UFC / MMA Ready")
                    SportMode.FOOTBALL -> tr("BetQuant AI • Futebol Pronto", "BetQuant AI • Football Ready")
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = when (sportMode) {
                    SportMode.BASKETBALL -> tr(
                        "Escolhe os dias e carrega em Analisar para projetar pontos por quarto (Q1–Q4), handicaps e linhas seguras.",
                        "Select the days and tap Analyze to project quarter points (Q1–Q4), handicaps, and safe lines."
                    )
                    SportMode.TENNIS -> tr(
                        "Escolhe os dias e carrega em Analisar para analisar serviço, sets exatos, total de jogos, handicap e tie-breaks ATP/WTA.",
                        "Select the days and tap Analyze to project serve metrics, exact sets, total games, handicap, and ATP/WTA tie-breaks."
                    )
                    SportMode.HOCKEY -> tr(
                        "Escolhe os dias e carrega em Analisar para projetar golos por período (1.º–3.º), Tempo Reg. 1X/X2, Puck Line e Totais.",
                        "Select the days and tap Analyze to project goals by period (1st–3rd), Reg. Time 1X/X2, Puck Line, and Totals."
                    )
                    SportMode.AMERICAN_FOOTBALL -> tr(
                        "Escolhe os dias e carrega em Analisar para projetar pontos Q1–Q4, intervalo, Spread e Totais Seguros NFL/NCAA.",
                        "Select the days and tap Analyze to project Q1–Q4 points, halftime, Spread, and Safe Totals for NFL/NCAA."
                    )
                    SportMode.BASEBALL -> tr(
                        "Escolhe os dias e carrega em Analisar para analisar runs por inning, F5 (1.ª metade), Run Line ±1.5 e Totais MLB.",
                        "Select the days and tap Analyze to evaluate inning runs, F5 (first half), Run Line ±1.5, and MLB Totals."
                    )
                    SportMode.MMA -> tr(
                        "Escolhe os dias e carrega em Analisar para consultar previsões de vencedor UFC, Total de Rounds e Combate à Decisão.",
                        "Select the days and tap Analyze to view UFC winner forecasts, Total Rounds, and Fight Goes to Decision."
                    )
                    SportMode.FOOTBALL -> tr(
                        "Escolhe os dias e carrega em Analisar para gerar boletins otimizados, matriz de resultados prováveis e odds de valor (+EV).",
                        "Select the days and tap Analyze to generate optimized slips, probable scorelines matrix, and value odds (+EV)."
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when (sportMode) {
                    SportMode.BASKETBALL -> {
                        PipelineBadgeLine("1", tr("Jogos oficiais NBA/NCAA em tempo real nos dias escolhidos + estatísticas e linhas atualizadas", "Official live NBA/NCAA schedules on selected days + updated stats and lines"))
                        PipelineBadgeLine("2", tr("Projeção inteligente por quartos (Q1–Q4 e 1.ª Parte) com foco em alta probabilidade", "Smart quarter projection (Q1–Q4 & 1st Half) focused on high probability"))
                        PipelineBadgeLine("3", tr("Recomendações de Pontos, Handicaps, Over/Under, Gestão de Banca e Cenários IA", "Points, Handicaps, Over/Under picks, Bankroll Management & AI Scenarios"))
                    }
                    SportMode.TENNIS -> {
                        PipelineBadgeLine("1", tr("Calendário ATP & WTA em tempo real nos dias escolhidos + rankings e tipo de piso", "Real-time ATP & WTA schedule on selected days + rankings & court surface"))
                        PipelineBadgeLine("2", tr("Análise BetQuant AI de serviço, sets exatos (2-0/2-1), total de jogos e tie-break", "BetQuant AI serve analysis, exact sets (2-0/2-1), total games & tie-break"))
                        PipelineBadgeLine("3", tr("Seleção otimizada de mercados, Gestão de Banca e Simulação de Cenários IA", "Optimized market selection, Bankroll Management & AI Scenario Simulation"))
                    }
                    SportMode.HOCKEY -> {
                        PipelineBadgeLine("1", tr("Calendário NHL em tempo real + classificações, médias de golos e linhas atualizadas", "Real-time NHL schedule + standings, goal averages & updated lines"))
                        PipelineBadgeLine("2", tr("Projeção inteligente de golos + ajuste ao vivo pelos 3 períodos (20 min)", "Smart goal projection + live adjustment across all 3 periods (20 min)"))
                        PipelineBadgeLine("3", tr("Recomendações ML c/ OT, 1X/X2 Tempo Reg., Puck Line ±1.5 e Totais Seguros", "ML incl. OT, Reg. Time 1X/X2, Puck Line ±1.5 & Safe Totals picks"))
                    }
                    SportMode.AMERICAN_FOOTBALL -> {
                        PipelineBadgeLine("1", tr("Calendário NFL & NCAA + registos atualizados, médias de pontos e linhas de mercado", "NFL & NCAA schedule + updated records, scoring averages & market lines"))
                        PipelineBadgeLine("2", tr("Projeção por quartos Q1–Q4 + ajuste ao intervalo + filtro inteligente de risco", "Quarter Q1–Q4 projection + halftime adjustment + smart risk filter"))
                        PipelineBadgeLine("3", tr("Recomendações de Totais Seguros, Spread/Handicap, 1.ª Parte e Simulação IA", "Safe Totals, Spread/Handicap, 1st Half picks & AI Simulation"))
                    }
                    SportMode.BASEBALL -> {
                        PipelineBadgeLine("1", tr("Calendário MLB em tempo real + médias de runs e linhas oficiais", "Real-time MLB schedule + run averages & official lines"))
                        PipelineBadgeLine("2", tr("Análise de runs nos 9 innings + divisão F5 (1.ª metade) vs 2.ª metade", "9-inning run analysis + F5 (first half) vs second half split"))
                        PipelineBadgeLine("3", tr("Recomendações ML, Run Line ±1.5, Mais/Menos Runs Seguro e Simulação IA", "ML, Run Line ±1.5, Safe Over/Under Runs picks & AI Simulation"))
                    }
                    SportMode.MMA -> {
                        PipelineBadgeLine("1", tr("Cartaz oficial UFC (Main Card & Prelims) em tempo real + registos e odds", "Official live UFC fight card (Main Card & Prelims) + records & odds"))
                        PipelineBadgeLine("2", tr("Análise BetQuant AI de vencedor e projeção de duração por round (3 ou 5 rounds)", "BetQuant AI winner analysis & fight duration projection (3 or 5 rounds)"))
                        PipelineBadgeLine("3", tr("Recomendações Vencedor ML, Mais/Menos Rounds, Decisão vs Antes do Limite", "Moneyline Winner, Over/Under Rounds, Decision vs Inside Distance picks"))
                    }
                    SportMode.FOOTBALL -> {
                        PipelineBadgeLine("1", tr("Jogos oficiais em tempo real nos dias escolhidos + classificações, forma e odds", "Official live matches on selected days + standings, form & odds"))
                        PipelineBadgeLine("2", tr("Motor exclusivo BetQuant AI com projeção avançada de resultados e força relativa", "Exclusive BetQuant AI engine with advanced score projection & relative strength"))
                        PipelineBadgeLine("3", tr("Deteção de valor (+EV), Gestão de Banca (Real / Freebet) e Simulação de Cenários IA", "Value detection (+EV), Bankroll Management (Real / Freebet) & AI Scenarios"))
                    }
                }
            }
        }
    }
}

@Composable
private fun PipelineBadgeLine(step: String, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(20.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MonteCarloTelemetryCard(
    report: MonteCarloReport,
    stakeMode: StakeMode,
    matchCount: Int,
    summaryNote: String
) {
    val barColorPrimary = MaterialTheme.colorScheme.primary
    val barColorSecondary = MaterialTheme.colorScheme.secondary
    val barColorTertiary = MaterialTheme.colorScheme.tertiary
    val barColorMuted = MaterialTheme.colorScheme.outline

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.TrendingUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = tr("Simulação de Cenários IA", "AI Scenario Simulation"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = tr("$matchCount jogos", "$matchCount games"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (summaryNote.isNotBlank()) {
                Text(
                    text = loc(summaryNote),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KpiMetricTile(
                    label = tr("P(≥1 Green)", "P(≥1 Win)"),
                    value = QuantFormatters.percent(report.probAtLeastOneWin),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricTile(
                    label = if (stakeMode == StakeMode.FREEBET) tr("Retorno Méd.", "Avg Return") else tr("EV Líquido", "Net EV"),
                    value = QuantFormatters.signedEuro(report.expectedNetReturn),
                    accent = if (report.expectedNetReturn >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricTile(
                    label = tr("ROI Esp.", "Exp. ROI"),
                    value = QuantFormatters.signedPercentDirect(report.expectedRoiPercent),
                    accent = if (report.expectedRoiPercent >= 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }

            // Correlated Win Distribution Canvas Bar Chart
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (report.slipCount >= 4) {
                        tr("Distribuição de Boletins Ganhos (0 a ${report.slipCount} Greens)", "Winning Slips Distribution (0 to ${report.slipCount} Greens)")
                    } else {
                        tr("Distribuição Conjunta de Boletins Ganhos (Correlacionada)", "Joint Distribution of Winning Slips (Correlated)")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                ) {
                    val freqs = report.histogramFrequencies
                    val maxFreq = freqs.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
                    val count = freqs.size.coerceAtLeast(1)
                    val gap = (if (count >= 5) 8.dp else 14.dp).toPx()
                    val barWidth = (size.width - gap * (count - 1)) / count
                    val majorityIdx = ((report.slipCount + 1) / 2).coerceAtLeast(1)

                    freqs.forEachIndexed { idx, freq ->
                        val ratio = (freq / maxFreq).coerceIn(0.05f, 1f)
                        val barH = size.height * ratio
                        val left = idx * (barWidth + gap)
                        val barColor = when {
                            idx == 0 -> barColorMuted
                            idx < majorityIdx -> barColorSecondary
                            idx == count - 1 -> barColorTertiary
                            else -> barColorPrimary
                        }
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, size.height - barH),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val compact = report.histogramLabels.size >= 5
                    report.histogramLabels.forEachIndexed { idx, label ->
                        val pct = report.histogramFrequencies.getOrElse(idx) { 0f } * 100f
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = loc(label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = if (compact) String.format(java.util.Locale.US, "%.0f%%", pct) else String.format(java.util.Locale.US, "%.1f%%", pct),
                                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tr("P95 Retorno: ${QuantFormatters.signedEuro(report.percentile95Return)}", "P95 Return: ${QuantFormatters.signedEuro(report.percentile95Return)}"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val majorityNeeded = ((report.slipCount + 1) / 2).coerceAtLeast(1)
                Text(
                    text = if (report.slipCount >= 4) {
                        "P(≥$majorityNeeded/${report.slipCount}): ${QuantFormatters.percent(report.probMajorityWin)}"
                    } else {
                        "P(${report.slipCount}/${report.slipCount}): ${QuantFormatters.percent(report.probAllThreeWin)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (stakeMode == StakeMode.REAL_BANKROLL && report.slipCount >= 4) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr(
                                "Alvo +10%: ≥${report.winsNeededForTarget10}/${report.slipCount} Greens",
                                "+10% Goal: ≥${report.winsNeededForTarget10}/${report.slipCount} Wins"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "P(>0€): ${QuantFormatters.percent(report.probPositiveDay)} • P(≥+10%): ${QuantFormatters.percent(report.probDailyTarget10)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.secondary,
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
private fun DiversificationBadgeStrip(
    slipCount: Int,
    uniqueMatches: Int,
    repeatedMatches: Int,
    preMatchLegCount: Int = 0,
    liveLegCount: Int = 0
) {
    val isZeroRepeat = repeatedMatches == 0 && uniqueMatches > 0
    val badgeColor = when {
        liveLegCount > 0 -> MaterialTheme.colorScheme.secondary
        isZeroRepeat -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }
    val bgColor = when {
        liveLegCount > 0 -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        isZeroRepeat -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    }
    val summaryText = when {
        liveLegCount == 0 && preMatchLegCount > 0 && isZeroRepeat -> tr(
            "$slipCount Boletins • 100% Pré-Jogo • Zero Repetições",
            "$slipCount Slips • 100% Pre-Match • Zero Repeats"
        )
        liveLegCount == 0 && preMatchLegCount > 0 -> tr(
            "$slipCount Boletins • 100% Pré-Jogo • $uniqueMatches Jogos",
            "$slipCount Slips • 100% Pre-Match • $uniqueMatches Matches"
        )
        liveLegCount > 0 -> tr(
            "$slipCount Boletins • $preMatchLegCount Pré-Jogo • $liveLegCount Ao Vivo (Valor OK)",
            "$slipCount Slips • $preMatchLegCount Pre-Match • $liveLegCount Live (Value OK)"
        )
        isZeroRepeat -> tr(
            "$slipCount Boletins • $uniqueMatches Jogos Únicos • Zero Repetições",
            "$slipCount Slips • $uniqueMatches Unique Matches • Zero Repeats"
        )
        else -> tr(
            "$slipCount Boletins • $uniqueMatches Jogos • Zero Mercados Repetidos",
            "$slipCount Slips • $uniqueMatches Matches • Zero Repeated Markets"
        )
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = summaryText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SlipLegStatusPill(
    isLive: Boolean,
    liveScoreText: String
) {
    val bgColor = if (isLive) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
    }
    val fgColor = if (isLive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val label = if (isLive) {
        val scorePart = liveScoreText.trim()
        if (scorePart.isNotEmpty()) tr("AO VIVO • $scorePart", "LIVE • $scorePart")
        else tr("AO VIVO", "LIVE")
    } else {
        tr("PRÉ-JOGO", "PRE-MATCH")
    }
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = bgColor,
        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isLive) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(fgColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = fgColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun KpiMetricTile(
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
private fun GeneratedSlipCard(
    slip: GeneratedSlip,
    accentColor: Color,
    accentContainer: Color,
    isSaved: Boolean,
    bundle: AnalysisBundle,
    showLeverageToggle: Boolean = false,
    isFullLeverage: Boolean = false,
    onToggleLeverage: (Boolean) -> Unit = {},
    onSave: () -> Unit,
    onOpenMatchById: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("slip_card_${slip.type.code.lowercase()}"),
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
                        text = slip.type.badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = "Odd @ ${QuantFormatters.odd(slip.combinedOdd)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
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
                            .testTag("slip3_variant_base"),
                        label = {
                            Text(
                                text = tr("Base (3–4 jogos)", "Base (3–4 legs)"),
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
                            .testTag("slip3_variant_full"),
                        label = {
                            Text(
                                text = tr("Alavancada (5–6)", "Boosted (5–6)"),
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

            // Individual legs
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
                                            text = loc(leg.effectiveDisplayName),
                                            style = MaterialTheme.typography.labelMedium,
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
                                sport = SportMode.FOOTBALL,
                                matchLabel = leg.matchLabel,
                                competition = leg.competition,
                                kickoffWet = leg.kickoffWet,
                                marketLabel = leg.effectiveDisplayName
                            )
                        }
                    }
                }
            }

            // Financial metrics footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KpiMetricTile(
                    label = "Stake",
                    value = QuantFormatters.euro(slip.stake),
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricTile(
                    label = if (slip.stakeMode == StakeMode.FREEBET) tr("Lucro Líquido", "Net Profit") else tr("Retorno Bruto", "Gross Return"),
                    value = QuantFormatters.euro(slip.potentialGrossReturn),
                    accent = accentColor,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricTile(
                    label = tr("EV Estimado", "Est. EV"),
                    value = QuantFormatters.signedEuro(slip.expectedValue),
                    accent = if (slip.expectedValue >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }

            BetclicTicketFooterActions(
                title = "${slip.type.badge} • ${loc(slip.title)}",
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
                    "${it.matchLabel} [$statusTag${loc(it.competition)} • ${it.kickoffWet}] → ${loc(it.effectiveDisplayName)} (@${QuantFormatters.odd(it.odd)})"
                },
                accentColor = accentColor,
                isSaved = isSaved,
                saveEnabled = slip.selections.isNotEmpty(),
                saveTestTag = "save_slip_${slip.type.code.lowercase()}",
                copyTestTag = "copy_slip_${slip.type.code.lowercase()}",
                onSave = onSave
            )
        }
    }
}

@Composable
private fun GroundingSourcesCard(
    sources: List<GroundingSource>,
    queries: List<String>
) {
    val count = maxOf(sources.size, queries.size)
    if (count == 0) return

    AnimatedVisibility(visible = true, enter = fadeIn()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = tr("Dados Verificados em Tempo Real", "Real-Time Verified Data"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = tr("Feed oficial sincronizado em tempo real • Motor BetQuant AI", "Official feed synced in real time • BetQuant AI Engine"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AdaptiveAiAndValueOddsCard(
    bundle: AnalysisBundle,
    onOpenMatchById: (String) -> Unit
) {
    val profile = bundle.adaptiveProfile
    val topValuePicks = bundle.matches
        .flatMap { m -> m.valueOddsMarkets.map { eval -> m to eval } }
        .sortedByDescending { it.second.edge }
        .take(6)

    val accent = when (profile.modeBadge) {
        "AUTO-DEFESA" -> MaterialTheme.colorScheme.tertiary
        "VALOR +EV" -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("boletins_adaptive_value_card"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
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
                        imageVector = Icons.Filled.AutoGraph,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = loc(profile.modeLabel),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (profile.modeBadge == "AUTO-DEFESA") {
                            "${loc(profile.modeBadge)} • ≤@${QuantFormatters.odd(profile.maxSelectionOdd)}"
                        } else {
                            "${loc(profile.modeBadge)} • ≥@${QuantFormatters.odd(profile.minOddMargin)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = loc(profile.autoAdaptationSummary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (profile.blockedMarketFamilies.isNotEmpty() || profile.boostedMarketFamilies.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(profile.blockedMarketFamilies.toList(), key = { "blk_$it" }) { fam ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = tr(
                                    "Evitou: ${com.example.quant.AdaptiveQuantCalibrator.familyDisplayName(fam)}",
                                    "Avoided: ${loc(com.example.quant.AdaptiveQuantCalibrator.familyDisplayName(fam))}"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    items(profile.boostedMarketFamilies.toList(), key = { "bst_$it" }) { fam ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = tr(
                                    "Foco IA: ${com.example.quant.AdaptiveQuantCalibrator.familyDisplayName(fam)}",
                                    "AI Focus: ${loc(com.example.quant.AdaptiveQuantCalibrator.familyDisplayName(fam))}"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (topValuePicks.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = tr("Radar Odds de Valor (+EV) • Toca para abrir Matriz:", "Value Odds Radar (+EV) • Tap to open Matrix:"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(topValuePicks, key = { "${it.first.rawMatch.id}_${it.second.market.name}" }) { (match, eval) ->
                        Surface(
                            onClick = { onOpenMatchById(match.rawMatch.id) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("boletins_value_pill_${match.rawMatch.id}"),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${match.rawMatch.equipaCasa.take(10)} vs ${match.rawMatch.equipaFora.take(10)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${eval.effectiveCode} @${QuantFormatters.odd(eval.odd)} • ${QuantFormatters.signedPercentFraction(eval.edge)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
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
