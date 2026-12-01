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
import com.example.ui.ProSportUiState
import com.example.ui.QuantFormatters
import com.example.ui.TennisUiState
import com.example.ui.theme.MonoFontFamily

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
    onToggleSlip3Variant: (Boolean) -> Unit,
    onSaveSlip: (GeneratedSlip) -> Unit,
    onSaveAllSlips: () -> Unit,
    onSaveBasketballSlip: (BasketballSlip) -> Unit,
    onSaveAllBasketballSlips: () -> Unit,
    onSaveTennisSlip: (TennisSlip) -> Unit,
    onSaveAllTennisSlips: () -> Unit,
    onSaveProSportSlip: (ProSportSlip) -> Unit = {},
    onSaveAllProSportSlips: (SportMode) -> Unit = {},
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
                        "TODOS os Jogos Hoje • Pré & Live ($todayCount)"
                    } else {
                        "TODOS os Jogos Hoje • Pré & Live"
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
                onStakeModeChange = onStakeModeChange,
                onBudgetInputChange = onBudgetInputChange,
                onBudgetPresetClick = onBudgetPresetClick
            )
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
                    val activeSlip3 = if (uiState.useFullLeverageSlip3) bundle.slip3Full else bundle.slip3Base
                    val activeMc = if (uiState.useFullLeverageSlip3) bundle.monteCarloFull else bundle.monteCarloBase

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
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Boletins Basquetebol (3)",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Mais Pontos com Desvio Padrão (−1.5σ / −1.0σ) + Quartos + Sentimento",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    text = stringResource(R.string.label_save_all_slips),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    item(key = "bk_slip_1") {
                        BasketballSlipCard(
                            slip = bundle.slip1,
                            accentColor = MaterialTheme.colorScheme.primary,
                            accentContainer = MaterialTheme.colorScheme.primaryContainer,
                            isSaved = uiState.savedBasketballSlipKeys.contains("${bundle.slip1.type.code}_${bundle.slip1.isFullLeverageVariant}"),
                            bundle = bundle,
                            onSave = { onSaveBasketballSlip(bundle.slip1) },
                            onOpenMatchById = { id -> onOpenMatrixById(SportMode.BASKETBALL, id) }
                        )
                    }

                    item(key = "bk_slip_2") {
                        BasketballSlipCard(
                            slip = bundle.slip2,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            accentContainer = MaterialTheme.colorScheme.secondaryContainer,
                            isSaved = uiState.savedBasketballSlipKeys.contains("${bundle.slip2.type.code}_${bundle.slip2.isFullLeverageVariant}"),
                            bundle = bundle,
                            onSave = { onSaveBasketballSlip(bundle.slip2) },
                            onOpenMatchById = { id -> onOpenMatrixById(SportMode.BASKETBALL, id) }
                        )
                    }

                    item(key = "bk_slip_3") {
                        BasketballSlipCard(
                            slip = activeSlip3,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            accentContainer = MaterialTheme.colorScheme.tertiaryContainer,
                            isSaved = uiState.savedBasketballSlipKeys.contains("${activeSlip3.type.code}_${activeSlip3.isFullLeverageVariant}"),
                            bundle = bundle,
                            showLeverageToggle = true,
                            isFullLeverage = uiState.useFullLeverageSlip3,
                            onToggleLeverage = onToggleSlip3Variant,
                            onSave = { onSaveBasketballSlip(activeSlip3) },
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
                    val activeSlip3 = if (uiState.useFullLeverageSlip3) bundle.slip3Full else bundle.slip3Base
                    val activeMc = if (uiState.useFullLeverageSlip3) bundle.monteCarloFull else bundle.monteCarloBase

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
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Boletins Ténis ATP/WTA (3)",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Modelo Markov de Serviço + Sets Exatos + Total Jogos + Handicap",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    text = stringResource(R.string.label_save_all_slips),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    item(key = "tn_slip_1") {
                        TennisSlipCard(
                            slip = bundle.slip1,
                            accentColor = MaterialTheme.colorScheme.primary,
                            accentContainer = MaterialTheme.colorScheme.primaryContainer,
                            isSaved = uiState.savedTennisSlipKeys.contains("${bundle.slip1.type.code}_${bundle.slip1.isFullLeverageVariant}"),
                            bundle = bundle,
                            onSave = { onSaveTennisSlip(bundle.slip1) },
                            onOpenMatchById = { id -> onOpenMatrixById(SportMode.TENNIS, id) }
                        )
                    }

                    item(key = "tn_slip_2") {
                        TennisSlipCard(
                            slip = bundle.slip2,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            accentContainer = MaterialTheme.colorScheme.secondaryContainer,
                            isSaved = uiState.savedTennisSlipKeys.contains("${bundle.slip2.type.code}_${bundle.slip2.isFullLeverageVariant}"),
                            bundle = bundle,
                            onSave = { onSaveTennisSlip(bundle.slip2) },
                            onOpenMatchById = { id -> onOpenMatrixById(SportMode.TENNIS, id) }
                        )
                    }

                    item(key = "tn_slip_3") {
                        TennisSlipCard(
                            slip = activeSlip3,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            accentContainer = MaterialTheme.colorScheme.tertiaryContainer,
                            isSaved = uiState.savedTennisSlipKeys.contains("${activeSlip3.type.code}_${activeSlip3.isFullLeverageVariant}"),
                            bundle = bundle,
                            showLeverageToggle = true,
                            isFullLeverage = uiState.useFullLeverageSlip3,
                            onToggleLeverage = onToggleSlip3Variant,
                            onSave = { onSaveTennisSlip(activeSlip3) },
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
                val activeSlip3 = if (uiState.useFullLeverageSlip3) bundle.slip3Full else bundle.slip3Base
                val activeMc = if (uiState.useFullLeverageSlip3) bundle.monteCarloFull else bundle.monteCarloBase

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
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Boletins Quantitativos (3)",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Poisson 12×12 + Dixon-Coles Dinâmico + Sentimento IA",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                text = stringResource(R.string.label_save_all_slips),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                item(key = "slip_1") {
                    GeneratedSlipCard(
                        slip = bundle.slip1,
                        accentColor = MaterialTheme.colorScheme.primary,
                        accentContainer = MaterialTheme.colorScheme.primaryContainer,
                        isSaved = uiState.savedSlipKeys.contains("${bundle.slip1.type.code}_${bundle.slip1.isFullLeverageVariant}"),
                        bundle = bundle,
                        onSave = { onSaveSlip(bundle.slip1) },
                        onOpenMatchById = { id -> onOpenMatrixById(SportMode.FOOTBALL, id) }
                    )
                }

                item(key = "slip_2") {
                    GeneratedSlipCard(
                        slip = bundle.slip2,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        accentContainer = MaterialTheme.colorScheme.secondaryContainer,
                        isSaved = uiState.savedSlipKeys.contains("${bundle.slip2.type.code}_${bundle.slip2.isFullLeverageVariant}"),
                        bundle = bundle,
                        onSave = { onSaveSlip(bundle.slip2) },
                        onOpenMatchById = { id -> onOpenMatrixById(SportMode.FOOTBALL, id) }
                    )
                }

                item(key = "slip_3") {
                    GeneratedSlipCard(
                        slip = activeSlip3,
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        accentContainer = MaterialTheme.colorScheme.tertiaryContainer,
                        isSaved = uiState.savedSlipKeys.contains("${activeSlip3.type.code}_${activeSlip3.isFullLeverageVariant}"),
                        bundle = bundle,
                        showLeverageToggle = true,
                        isFullLeverage = uiState.useFullLeverageSlip3,
                        onToggleLeverage = onToggleSlip3Variant,
                        onSave = { onSaveSlip(activeSlip3) },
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
                                Text(
                                    text = "Boletins ${activeSport.label} (3)",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Modelo Quantitativo Betclic + Ajuste por Períodos + Anti-Armadilha",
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
                                    text = stringResource(R.string.label_save_all_slips),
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
                    "${cycleInfo.cycle.daySpanLabel} • ${cycleInfo.startDateIso}"
                } else {
                    "${cycleInfo.cycle.daySpanLabel} • ${cycleInfo.startDateIso} → ${cycleInfo.endDateIso}"
                }
                Text(
                    text = dateRangeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )

                val targetCompText = when (sportMode) {
                    SportMode.BASKETBALL -> "NBA, WNBA & NCAA • Pontos por Quarto (Q1–Q4), Handicap, Over/Under e Margem Segura Betclic"
                    SportMode.TENNIS -> "ATP & WTA Tour • Modelo Markov de Serviço, Sets Exatos, Total de Jogos, Handicap e Tie-Break"
                    SportMode.HOCKEY -> "NHL Hóquei no Gelo • Matriz Poisson 0–10, 3 Períodos Live, Tempo Reg. 1X/X2, Puck Line e Totais Betclic"
                    SportMode.AMERICAN_FOOTBALL -> "NFL & NCAA • Quartos Q1–Q4 + Intervalo, Spread, Totais de Pontos e Verificador Anti-Armadilha Betclic"
                    SportMode.BASEBALL -> "MLB Basebol • Runs 9 Innings, F5 1.ª Metade, Run Line ±1.5 e Totais Seguros Betclic"
                    SportMode.MMA -> "UFC / MMA • Modelo Elo + Sobrevivência de Rounds, Vencedor ML, Decisão vs Antes do Limite Betclic"
                    SportMode.FOOTBALL -> cycleInfo.cycle.targetCompetitions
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
                        text = "Dias & Ciclo dos Jogos",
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
                        text = if (count == 1) "1 dia" else "$count dias",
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
                                text = preset.label,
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
                                text = day.shortWeekday,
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
                text = "Só analisa jogos oficiais exatamente nos dias selecionados (hora de Portugal).",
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
    onStakeModeChange: (StakeMode) -> Unit,
    onBudgetInputChange: (String) -> Unit,
    onBudgetPresetClick: (Double) -> Unit
) {
    val allocation = QuantEngine.computeStakeAllocation(stakeMode, budgetAmount)
    val presets = if (stakeMode == StakeMode.FREEBET) {
        listOf(5.0, 10.0, 15.0, 25.0)
    } else {
        listOf(20.0, 50.0, 100.0, 250.0)
    }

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
                StakeMode.entries.forEach { mode ->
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
                                text = mode.label,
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
                            stringResource(R.string.label_budget_freebet)
                        } else {
                            stringResource(R.string.label_budget_real)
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

            // Live Stake Allocation Breakdown Strip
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
                            text = "Gestão Automática de Stake",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (stakeMode == StakeMode.REAL_BANKROLL) {
                            Text(
                                text = "Caixa Intocável (50%): ${QuantFormatters.euro(allocation.protectedCash)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                text = "SNR • Lucro Líquido em Saldo Real",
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
                            label = "B1 (40%)",
                            value = QuantFormatters.euro(allocation.slip1Stake),
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        AllocationPill(
                            label = "B2 (40%)",
                            value = QuantFormatters.euro(allocation.slip2Stake),
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        AllocationPill(
                            label = "B3 (20%)",
                            value = QuantFormatters.euro(allocation.slip3Stake),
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
        SportMode.BASKETBALL -> "Analisar Basquetebol & Gerar Boletins"
        SportMode.TENNIS -> "Analisar Ténis & Gerar Boletins"
        SportMode.HOCKEY -> "Analisar Hóquei NHL & Gerar Boletins"
        SportMode.AMERICAN_FOOTBALL -> "Analisar NFL/NCAA & Gerar Boletins"
        SportMode.BASEBALL -> "Analisar Basebol MLB & Gerar Boletins"
        SportMode.MMA -> "Analisar UFC / MMA & Gerar Boletins"
        SportMode.FOOTBALL -> stringResource(R.string.cta_analyze_generate)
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
                text = stringResource(R.string.cta_analyzing),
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
                    text = "Pipeline Quantitativo Ativo",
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
                text = stepLabel,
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
                    text = "Erro na Recolha de Dados",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text(
                text = message,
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
                    text = stringResource(R.string.cta_retry),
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
                        text = "Restaurar Última Análise Guardada",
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
                    SportMode.BASKETBALL -> "Motor Quantitativo de Basquetebol Pronto"
                    SportMode.TENNIS -> "Motor Quantitativo de Ténis Pronto"
                    SportMode.HOCKEY -> "Motor Quantitativo NHL Hóquei Pronto"
                    SportMode.AMERICAN_FOOTBALL -> "Motor Quantitativo NFL / NCAA Pronto"
                    SportMode.BASEBALL -> "Motor Quantitativo MLB Basebol Pronto"
                    SportMode.MMA -> "Motor Quantitativo UFC / MMA Pronto"
                    SportMode.FOOTBALL -> stringResource(R.string.empty_slips_title)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = when (sportMode) {
                    SportMode.BASKETBALL -> "Escolhe os dias e carrega em Analisar para projetar pontos por quarto (Q1–Q4), margens/handicaps e totais da Betclic."
                    SportMode.TENNIS -> "Escolhe os dias e carrega em Analisar para modelar serviço (hold %), sets exatos, total de jogos, handicap e tie-breaks ATP/WTA."
                    SportMode.HOCKEY -> "Escolhe os dias e carrega em Analisar para calcular golos NHL por período (1.º–3.º), Tempo Reg. 1X/X2, Puck Line e Totais Betclic."
                    SportMode.AMERICAN_FOOTBALL -> "Escolhe os dias e carrega em Analisar para projetar pontos Q1–Q4, intervalo, Spread e Totais Seguros NFL/NCAA na Betclic."
                    SportMode.BASEBALL -> "Escolhe os dias e carrega em Analisar para modelar runs por inning, F5 (1.ª metade), Run Line ±1.5 e Totais MLB na Betclic."
                    SportMode.MMA -> "Escolhe os dias e carrega em Analisar para calcular probabilidades de vencedor UFC, Total de Rounds e Combate à Decisão na Betclic."
                    SportMode.FOOTBALL -> stringResource(R.string.empty_slips_desc)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when (sportMode) {
                    SportMode.BASKETBALL -> {
                        PipelineBadgeLine("1", "Calendário oficial NBA/NCAA em tempo real nos dias escolhidos + médias PPG/OPPG e linhas")
                        PipelineBadgeLine("2", "Projeção por quartos (Q1, Q2, Q3, Q4, 1ª Parte) + distribuição Normal de margens e totais")
                        PipelineBadgeLine("3", "Mercados Betclic: Q1 Pontos, Handicap, Over/Under, Margem Segura, Kelly 1/4 e Monte Carlo 100.000×")
                    }
                    SportMode.TENNIS -> {
                        PipelineBadgeLine("1", "Calendário oficial ATP & WTA em tempo real nos dias escolhidos + rankings oficiais e superfície")
                        PipelineBadgeLine("2", "Modelo Markov exato de hold de serviço: probabilidades de sets (2-0/2-1), total de jogos e tie-break")
                        PipelineBadgeLine("3", "11 mercados Betclic: ML, 1.º Set, Mais/Menos Jogos, Handicap Jogos, Sets Exatos, Kelly 1/4 e Monte Carlo 100.000×")
                    }
                    SportMode.HOCKEY -> {
                        PipelineBadgeLine("1", "Calendário oficial NHL em tempo real + classificações, golos marcados/sofridos e linhas reais")
                        PipelineBadgeLine("2", "Matriz Poisson 0–10 golos + ajuste ao vivo pelos 3 períodos (20 min) e empate em tempo regulamentar")
                        PipelineBadgeLine("3", "Mercados Betclic: ML c/ OT, 1X/X2 Tempo Reg., Puck Line ±1.5, Mais/Menos Seguro e Monte Carlo 100.000×")
                    }
                    SportMode.AMERICAN_FOOTBALL -> {
                        PipelineBadgeLine("1", "Calendário oficial NFL & NCAA + registos reais, pontos marcados/sofridos e linhas de Spread/Total")
                        PipelineBadgeLine("2", "Projeção por quartos Q1–Q4 + trava de precisão ao intervalo + verificador Anti-Armadilha Betclic")
                        PipelineBadgeLine("3", "Mercados Betclic: Mais Seguro (−1σ), Spread/Handicap, 1.ª Parte, Equipa Total e Monte Carlo 100.000×")
                    }
                    SportMode.BASEBALL -> {
                        PipelineBadgeLine("1", "Calendário oficial MLB em tempo real + médias de runs e linhas oficiais")
                        PipelineBadgeLine("2", "Distribuição de runs nos 9 innings + divisão F5 (1.ª metade) vs Bullpen (2.ª metade)")
                        PipelineBadgeLine("3", "Mercados Betclic: ML, Run Line ±1.5, Mais/Menos Runs Seguro, Equipa Total e Monte Carlo 100.000×")
                    }
                    SportMode.MMA -> {
                        PipelineBadgeLine("1", "Cartaz oficial UFC (Main Card & Prelims) em tempo real + registos e probabilidades")
                        PipelineBadgeLine("2", "Modelo logístico de vencedor + curva de sobrevivência por round (3 ou 5 rounds)")
                        PipelineBadgeLine("3", "Mercados Betclic: Vencedor ML, Mais/Menos Rounds, Decisão vs Antes do Limite e Monte Carlo 100.000×")
                    }
                    SportMode.FOOTBALL -> {
                        PipelineBadgeLine("1", "Calendário oficial em tempo real nos dias escolhidos + classificações, golos e odds Betclic")
                        PipelineBadgeLine("2", "Motor local Kotlin: Matriz Poisson 12×12 + Dixon-Coles (ρ = -0.13) + Elo dinâmico")
                        PipelineBadgeLine("3", "Valuation: Edge real, +EV (Real / Freebet SNR), Kelly 1/4 e Monte Carlo 100.000×")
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
                        text = stringResource(R.string.label_monte_carlo_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "$matchCount jogos",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (summaryNote.isNotBlank()) {
                Text(
                    text = summaryNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KpiMetricTile(
                    label = "P(≥1 Boletim)",
                    value = QuantFormatters.percent(report.probAtLeastOneWin),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricTile(
                    label = if (stakeMode == StakeMode.FREEBET) "Retorno Médio" else "EV Líquido",
                    value = QuantFormatters.signedEuro(report.expectedNetReturn),
                    accent = if (report.expectedNetReturn >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricTile(
                    label = "ROI Esperado",
                    value = QuantFormatters.signedPercentDirect(report.expectedRoiPercent),
                    accent = if (report.expectedRoiPercent >= 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }

            // Correlated Win Distribution Canvas Bar Chart
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Distribuição Conjunta de Boletins Ganhos (Correlacionada)",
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
                    val gap = 14.dp.toPx()
                    val barWidth = (size.width - gap * (count - 1)) / count
                    val colors = listOf(barColorMuted, barColorSecondary, barColorPrimary, barColorTertiary)

                    freqs.forEachIndexed { idx, freq ->
                        val ratio = (freq / maxFreq).coerceIn(0.05f, 1f)
                        val barH = size.height * ratio
                        val left = idx * (barWidth + gap)
                        drawRoundRect(
                            color = colors.getOrElse(idx) { barColorPrimary },
                            topLeft = Offset(left, size.height - barH),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    report.histogramLabels.forEachIndexed { idx, label ->
                        val pct = report.histogramFrequencies.getOrElse(idx) { 0f } * 100f
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f%%", pct),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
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
                    text = "P95 Retorno: ${QuantFormatters.signedEuro(report.percentile95Return)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "P(3/3): ${QuantFormatters.percent(report.probAllThreeWin)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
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
                    text = slip.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = slip.subtitle,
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
                                text = stringResource(R.string.label_variant_base),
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
                                text = stringResource(R.string.label_variant_full),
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                    text = "${leg.competition} • ${leg.kickoffWet}",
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
                                        text = leg.effectiveDisplayName,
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
                    label = if (slip.stakeMode == StakeMode.FREEBET) "Lucro Líquido" else "Retorno Bruto",
                    value = QuantFormatters.euro(slip.potentialGrossReturn),
                    accent = accentColor,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricTile(
                    label = "EV Estimado",
                    value = QuantFormatters.signedEuro(slip.expectedValue),
                    accent = if (slip.expectedValue >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }

            BetclicTicketFooterActions(
                title = "${slip.type.badge} • ${slip.title}",
                combinedOdd = slip.combinedOdd,
                combinedTrueProb = slip.combinedTrueProb,
                edgePercent = slip.edgePercent,
                stake = slip.stake,
                legSummaries = slip.selections.map {
                    "${it.matchLabel} → ${it.effectiveDisplayName} (@${QuantFormatters.odd(it.odd)})"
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
    val uriHandler = LocalUriHandler.current

    AnimatedVisibility(visible = true, enter = fadeIn()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.label_sources_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (queries.isNotEmpty()) {
                    Text(
                        text = "Pesquisas: ${queries.take(4).joinToString(" • ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sources.take(10)) { source ->
                        Surface(
                            onClick = {
                                runCatching { uriHandler.openUri(source.uri) }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = source.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Outlined.OpenInNew,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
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
                        text = profile.modeLabel,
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
                        text = "${profile.modeBadge} • ≥@${QuantFormatters.odd(profile.minOddMargin)}",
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
                text = profile.autoAdaptationSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (topValuePicks.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Radar Odds de Valor (+EV) • Toca para abrir Matriz:",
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
