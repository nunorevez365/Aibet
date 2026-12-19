package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.quant.ProTipsterEngine
import com.example.quant.SportMode
import com.example.ui.components.BoletinsTab
import com.example.ui.components.CommunityVipTab
import com.example.ui.components.GlobalAnnouncementCard
import com.example.ui.components.HistoryRoiTab
import com.example.ui.components.HourlyScheduleTab
import com.example.ui.components.LicenseLockOverlay
import com.example.ui.components.LocalAdminSlipPublisher
import com.example.ui.components.QuantMatrixTab
import com.example.ui.components.RadarInstantAlertBanner
import com.example.ui.theme.DeepSlateNavy
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianVoid
import kotlinx.coroutines.delay

private data class QuantNavTab(
    val labelSelector: (AppStrings) -> String,
    val testTag: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val QUANT_TABS = listOf(
    QuantNavTab(
        labelSelector = { it.tabSlips },
        testTag = "nav_tab_boletins",
        selectedIcon = Icons.Filled.ReceiptLong,
        unselectedIcon = Icons.Outlined.ReceiptLong
    ),
    QuantNavTab(
        labelSelector = { it.tabAll },
        testTag = "nav_tab_hourly",
        selectedIcon = Icons.Filled.Schedule,
        unselectedIcon = Icons.Outlined.Schedule
    ),
    QuantNavTab(
        labelSelector = { it.tabMatrix },
        testTag = "nav_tab_matrix",
        selectedIcon = Icons.Filled.GridOn,
        unselectedIcon = Icons.Outlined.GridOn
    ),
    QuantNavTab(
        labelSelector = { it.tabRoi },
        testTag = "nav_tab_history",
        selectedIcon = Icons.Filled.Analytics,
        unselectedIcon = Icons.Outlined.Analytics
    ),
    QuantNavTab(
        labelSelector = { it.tabVip },
        testTag = "nav_tab_vip",
        selectedIcon = Icons.Filled.Groups,
        unselectedIcon = Icons.Outlined.Groups
    )
)

@Composable
fun MainScreen(
    viewModel: BetViewModel,
    communityViewModel: CommunityViewModel,
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
    onSignOut: () -> Unit,
    pendingAlertDeepLink: Pair<SportMode, String>? = null,
    onConsumeAlertDeepLink: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedSlips by viewModel.savedSlips.collectAsStateWithLifecycle()
    val roiSummary by viewModel.roiSummary.collectAsStateWithLifecycle()
    val communityState by communityViewModel.uiState.collectAsStateWithLifecycle()
    val appStrings = LocalAppStrings.current
    val isEn = language == AppLanguage.EN

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showVersionDialog by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission granted or gracefully falls back to in-app alert banner */ }

    val handleToggleWatch: (SportMode, String, String) -> Unit = { sport, matchId, label ->
        val key = ProTipsterEngine.watchKey(sport, matchId)
        val willAdd = key !in uiState.watchedMatchKeys
        if (willAdd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.toggleWatchMatch(sport, matchId, label)
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        communityViewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Handle tapping an Android Radar notification: open that exact match directly in Matriz Quant
    LaunchedEffect(pendingAlertDeepLink) {
        val target = pendingAlertDeepLink ?: return@LaunchedEffect
        viewModel.openMatchByIdFromHourly(target.first, target.second)
        selectedTab = 2
        viewModel.dismissLatestRadarAlert()
        onConsumeAlertDeepLink()
    }

    // Agile real-time Radar loop (only active when user holds an active license)
    val hasWatched = uiState.watchedMatchKeys.isNotEmpty()
    LaunchedEffect(
        uiState.liveAutoRefreshEnabled,
        selectedTab,
        hasWatched,
        communityState.hasActiveLicense
    ) {
        if (
            communityState.hasActiveLicense &&
            uiState.liveAutoRefreshEnabled &&
            (hasWatched || selectedTab == 1 || selectedTab == 2)
        ) {
            if ((selectedTab == 1 || selectedTab == 2) && uiState.allTodaySlate.lastUpdatedLabel.isNotBlank()) {
                viewModel.pulseLiveNow(silent = true)
            }
            val intervalMs = if (hasWatched) 12_000L else 15_000L
            while (true) {
                delay(intervalMs)
                viewModel.pulseLiveNow(silent = true)
            }
        }
    }

    // System back button returns to Boletins tab before exiting the app
    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    val backgroundBrush = remember {
        Brush.verticalGradient(
            colors = listOf(ObsidianVoid, DeepSlateNavy, ObsidianVoid)
        )
    }

    val adminSlipPublisher: ((String, String, Double, String) -> Unit)? = remember(
        communityState.isAdmin,
        uiState.sportMode,
        isEn
    ) {
        if (communityState.isAdmin) {
            { title, selections, combinedOdd, confidence ->
                communityViewModel.adminPublishTip(
                    sport = uiState.sportMode.name,
                    title = title,
                    selectionsText = selections,
                    combinedOdd = combinedOdd,
                    confidenceLabel = confidence,
                    note = "BetQuant AI Official",
                    sendToTelegram = true,
                    isEn = isEn
                )
            }
        } else null
    }

    val hideNavChrome = communityState.isProfileLoading || communityState.isLockedByLicense
    var pendingWhatsAppDraft by remember { mutableStateOf<com.example.ui.components.WhatsAppTipDraft?>(null) }

    CompositionLocalProvider(
        LocalAdminSlipPublisher provides adminSlipPublisher,
        com.example.ui.components.LocalWhatsAppTipPublisher provides { draft ->
            pendingWhatsAppDraft = draft
        }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
        ) {
            val useNavigationRail = maxWidth >= 640.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            actionColor = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                bottomBar = {
                    if (!useNavigationRail && !hideNavChrome) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            tonalElevation = 4.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            QUANT_TABS.forEachIndexed { index, tab ->
                                val isSelected = selectedTab == index
                                val tabLabel = tab.labelSelector(appStrings)
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = {
                                        selectedTab = index
                                        if (index == 1) {
                                            viewModel.loadAllTodayMatches(forceRefresh = false)
                                        }
                                    },
                                    modifier = Modifier.testTag(tab.testTag),
                                    icon = {
                                        Icon(
                                            imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tabLabel
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tabLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail && !hideNavChrome) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                        ) {
                            Spacer(modifier = Modifier.height(16.dp))
                            QUANT_TABS.forEachIndexed { index, tab ->
                                val isSelected = selectedTab == index
                                val tabLabel = tab.labelSelector(appStrings)
                                NavigationRailItem(
                                    selected = isSelected,
                                    onClick = {
                                        selectedTab = index
                                        if (index == 1) {
                                            viewModel.loadAllTodayMatches(forceRefresh = false)
                                        }
                                    },
                                    modifier = Modifier.testTag(tab.testTag),
                                    icon = {
                                        Icon(
                                            imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tabLabel
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tabLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 840.dp)
                        ) {
                            val liveTotalCount = remember(uiState.allTodaySlate) {
                                uiState.allTodaySlate.footballMatches.count { it.rawMatch.isLive } +
                                    uiState.allTodaySlate.basketballMatches.count { it.rawMatch.isLive } +
                                    uiState.allTodaySlate.tennisMatches.count { it.rawMatch.isLive } +
                                    uiState.allTodaySlate.proSportMatches.count { it.rawMatch.isLive }
                            }
                            AppVersionTopBar(
                                language = language,
                                onToggleLanguage = onToggleLanguage,
                                liveCount = liveTotalCount,
                                isPulsing = uiState.isLivePulsing,
                                onLiveQuickAction = {
                                    if (communityState.hasActiveLicense) {
                                        viewModel.pulseLiveNow(silent = false)
                                        if (selectedTab != 1) {
                                            selectedTab = 1
                                            viewModel.loadAllTodayMatches(forceRefresh = false)
                                        }
                                    }
                                },
                                onVersionClick = { showVersionDialog = true }
                            )

                            val showTopAnnouncementOrSupport =
                                (communityState.settings.globalAnnouncement.isNotBlank() ||
                                    communityState.settings.supportContact.isNotBlank()) &&
                                    !communityState.isProfileLoading
                            if (showTopAnnouncementOrSupport) {
                                GlobalAnnouncementCard(
                                    text = communityState.settings.globalAnnouncement,
                                    supportContact = communityState.settings.supportContact,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }

                            when {
                                communityState.isProfileLoading -> {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                communityState.isLockedByLicense -> {
                                    Box(modifier = Modifier.weight(1f)) {
                                        LicenseLockOverlay(
                                            state = communityState,
                                            onSignOut = {
                                                communityViewModel.detachListenersBeforeSignOut()
                                                onSignOut()
                                            },
                                            onRedeemKey = { code -> communityViewModel.redeemLicenseKey(code, isEn) },
                                            onRefresh = communityViewModel::bootstrapSession
                                        )
                                    }
                                }
                                else -> {
                                    uiState.latestTriggeredAlert?.let { alertSignal ->
                                        RadarInstantAlertBanner(
                                            signal = alertSignal,
                                            onOpenSignal = {
                                                viewModel.openMatchByIdFromHourly(alertSignal.sport, alertSignal.matchId)
                                                viewModel.dismissLatestRadarAlert()
                                                selectedTab = 2
                                            },
                                            onDismiss = viewModel::dismissLatestRadarAlert
                                        )
                                    }

                                    Crossfade(
                                        targetState = selectedTab,
                                        animationSpec = tween(220),
                                        label = "quant_tab_transition",
                                        modifier = Modifier.weight(1f)
                                    ) { tabIndex ->
                                        when (tabIndex) {
                                            0 -> BoletinsTab(
                                                uiState = uiState,
                                                onSelectSport = viewModel::setSportMode,
                                                onSelectCyclePreset = viewModel::selectCyclePreset,
                                                onToggleDate = viewModel::toggleDateSelection,
                                                onAnalyzeClick = viewModel::analyzeAndGenerateSlips,
                                                onRestoreCachedAnalysis = viewModel::restoreLastCachedAnalysis,
                                                onStakeModeChange = viewModel::setStakeMode,
                                                onBudgetInputChange = viewModel::onBudgetInputChanged,
                                                onBudgetPresetClick = viewModel::selectBudgetPreset,
                                                onRiskPercentChange = viewModel::setRiskPercentPerBet,
                                                onToggleSlip3Variant = viewModel::setUseFullLeverageSlip3,
                                                onSaveSlip = viewModel::saveSlipToHistory,
                                                onSaveAllSlips = viewModel::saveAllActiveSlips,
                                                onSaveBasketballSlip = viewModel::saveBasketballSlipToHistory,
                                                onSaveAllBasketballSlips = viewModel::saveAllActiveBasketballSlips,
                                                onSaveTennisSlip = viewModel::saveTennisSlipToHistory,
                                                onSaveAllTennisSlips = viewModel::saveAllActiveTennisSlips,
                                                onSaveProSportSlip = viewModel::saveProSportSlipToHistory,
                                                onSaveAllProSportSlips = viewModel::saveAllActiveProSportSlips,
                                                onLoadExtraMultiples = { viewModel.loadBasketAndTennisForExtras(silent = false) },
                                                onSaveCrossSportSlip = viewModel::saveCrossSportSlipToHistory,
                                                onSaveAllCrossSportSlips = viewModel::saveAllCrossSportSlips,
                                                onOpenMatrixById = { sport, matchId ->
                                                    viewModel.openMatchByIdFromHourly(sport, matchId)
                                                    selectedTab = 2
                                                },
                                                onOpenAllToday = {
                                                    selectedTab = 1
                                                    viewModel.loadAllTodayMatches(forceRefresh = false)
                                                }
                                            )
                                            1 -> HourlyScheduleTab(
                                                uiState = uiState,
                                                onLoadAllToday = { viewModel.loadAllTodayMatches(forceRefresh = true) },
                                                onAnalyzeSport = viewModel::analyzeSpecificSport,
                                                onOpenMatchById = { sport, matchId ->
                                                    viewModel.openMatchByIdFromHourly(sport, matchId)
                                                    selectedTab = 2
                                                },
                                                onToggleLiveAutoRefresh = viewModel::toggleLiveAutoRefresh,
                                                onPulseLiveNow = { viewModel.pulseLiveNow(silent = false) },
                                                onToggleWatchMatch = handleToggleWatch
                                            )
                                            2 -> QuantMatrixTab(
                                                uiState = uiState,
                                                onSelectSport = viewModel::setSportMode,
                                                onSelectMatch = viewModel::selectMatchIndex,
                                                onSelectBasketballMatch = viewModel::selectBasketballMatchIndex,
                                                onSelectTennisMatch = viewModel::selectTennisMatchIndex,
                                                onSelectProSportMatch = viewModel::selectProSportMatch,
                                                onToggleFullMatrix = viewModel::toggleFull12x12Matrix,
                                                onUpdateMatchOdds = viewModel::updateMatchOdds,
                                                onUpdateFootballLiveScore = viewModel::updateFootballManualLiveScore,
                                                onClearFootballLiveScore = viewModel::clearFootballManualLiveScore,
                                                onUpdateBasketballOdds = viewModel::updateBasketballLinesAndOdds,
                                                onUpdateTennisOdds = viewModel::updateTennisLinesAndOdds,
                                                onUpdateProSportOdds = viewModel::updateProSportLinesAndOdds,
                                                onCalibrateMatchAi = viewModel::calibrateSingleMatchWithAi,
                                                onToggleLiveAutoRefresh = viewModel::toggleLiveAutoRefresh,
                                                onPulseLiveNow = { viewModel.pulseLiveNow(silent = false) },
                                                onToggleWatchMatch = handleToggleWatch,
                                                onNavigateToAnalyze = { selectedTab = 0 }
                                            )
                                            3 -> HistoryRoiTab(
                                                slips = savedSlips,
                                                roiSummary = roiSummary,
                                                adaptiveProfile = uiState.adaptiveProfile,
                                                isAutoSettling = uiState.isAutoSettlingSlips,
                                                lastAutoSettleMessage = uiState.lastAutoSettleMessage,
                                                activeFilter = uiState.historyFilter,
                                                onAutoSettleNow = { viewModel.autoSettlePendingSlips(userInitiated = true) },
                                                onFilterChange = viewModel::setHistoryFilter,
                                                onMarkOutcome = viewModel::markSlipOutcome,
                                                onDeleteSlip = viewModel::deleteSavedSlip
                                            )
                                            else -> CommunityVipTab(
                                                state = communityState,
                                                onSignOut = {
                                                    communityViewModel.detachListenersBeforeSignOut()
                                                    onSignOut()
                                                },
                                                onRedeemKey = { code -> communityViewModel.redeemLicenseKey(code, isEn) },
                                                onRefresh = communityViewModel::bootstrapSession,
                                                onSendChat = { msg -> communityViewModel.sendChatMessage(msg, isEn) },
                                                onAdminUpdateLicense = { uid, op, days ->
                                                    communityViewModel.adminUpdateUserLicense(uid, op, days, isEn)
                                                },
                                                onAdminGenerateKey = { days, label ->
                                                    communityViewModel.adminGenerateKey(days, label, isEn)
                                                },
                                                onAdminPublishTip = { sport, title, sel, odd, conf, note, tg ->
                                                    communityViewModel.adminPublishTip(
                                                        sport = sport,
                                                        title = title,
                                                        selectionsText = sel,
                                                        combinedOdd = odd,
                                                        confidenceLabel = conf,
                                                        note = note,
                                                        sendToTelegram = tg,
                                                        isEn = isEn
                                                    )
                                                },
                                                onAdminUpdateTipStatus = communityViewModel::adminUpdateTipStatus,
                                                onAdminDeleteTip = communityViewModel::adminDeleteTip,
                                                onAdminDeleteChat = communityViewModel::adminDeleteChat,
                                                onAdminSaveSettings = { settings ->
                                                    communityViewModel.adminSaveSettings(settings, isEn)
                                                },
                                                onAdminSaveTelegramSecret = { token, ch ->
                                                    communityViewModel.adminSaveTelegramSecret(token, ch, isEn)
                                                }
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
    }

    pendingWhatsAppDraft?.let { activeDraft ->
        val riskPctInt = uiState.riskPercentPerBet.toInt()
        val riskHint = if (uiState.stakeMode == com.example.quant.StakeMode.REAL_BANKROLL) {
            tr(
                "Gestão automática: ${riskPctInt}% da banca (${QuantFormatters.euro(uiState.recommendedSingleStake)}) — edita acima se quiseres arriscar mais.",
                "Auto risk management: ${riskPctInt}% of bankroll (${QuantFormatters.euro(uiState.recommendedSingleStake)}) — edit above to risk more."
            )
        } else {
            tr(
                "Modo Freebet ativo (${QuantFormatters.euro(uiState.recommendedSingleStake)}) — edita a stake livremente.",
                "Freebet mode active (${QuantFormatters.euro(uiState.recommendedSingleStake)}) — edit stake freely."
            )
        }
        com.example.ui.components.WhatsAppTipPublishDialog(
            draft = activeDraft,
            defaultRiskStake = uiState.recommendedSingleStake,
            riskHintLabel = riskHint,
            onDismiss = { pendingWhatsAppDraft = null },
            onSaveTipToHistory = { draft, selectionText, odd, stake, noteText ->
                val summary = buildString {
                    if (draft.competition.isNotBlank()) {
                        appendLine(draft.competition)
                    }
                    append(selectionText.trim())
                    if (noteText.isNotBlank()) {
                        append("\nNota: ${noteText.trim()}")
                    }
                }
                viewModel.saveWhatsAppTipToHistory(
                    sport = draft.sport,
                    matchTitle = draft.matchTitle,
                    selectionSummary = summary,
                    odd = odd,
                    stake = stake,
                    trueProbability = draft.probability,
                    isLive = draft.isLive,
                    trackedLegs = draft.trackedLegs
                )
            }
        )
    }

    if (showVersionDialog) {
        AlertDialog(
            onDismissRequest = { showVersionDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.NewReleases,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = tr(
                        "BetQuant AI v${BuildConfig.VERSION_NAME} (Build #${BuildConfig.VERSION_CODE})",
                        "BetQuant AI v${BuildConfig.VERSION_NAME} (Build #${BuildConfig.VERSION_CODE})"
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = tr(
                        stringResource(R.string.app_version_changelog),
                        "• Daily +10% Net Target & Real Stop-Win / Stop-Loss (v2.7.1): Live daily P&L tracker counting both wins and losses settled today, triggering STOP-WIN at +10% (+€1.00 on €10) to lock in real profits and STOP-LOSS at -15% to protect 85% of your bankroll.\n" +
                            "• +10% Net Sweet-Spot Calibration (4/6 Wins = +10%+ Net): All 6 independent zero-repeat slips are calibrated around the ~@2.00–@2.35 corridor so 3/6 holds breakeven and 4/6 reaches +10% net, with honest simulated P(>€0) and P(≥+10%) telemetry.\n" +
                            "• True Self-Adjusting AI (Market Cooldowns): Blocks cold market families & leagues, caps risk in AUTO-DEFENSE (@1.16–@1.72), and recalibrates Football, Basketball, and Tennis live.\n" +
                            "• Default €10 / 5% Bankroll Management (€0.50 × 6 = €3.00 deployed • €7.00 reserve), Betclic.pt & Betano.pt 40+ league coverage, 1-tap WhatsApp copy, Private Chat header link, Cloud VIP Licenses, and Live Radar."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showVersionDialog = false },
                    modifier = Modifier.testTag("app_version_dialog_close_button")
                ) {
                    Text(text = appStrings.versionDialogClose)
                }
            }
        )
    }
}

@Composable
private fun AppVersionTopBar(
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
    liveCount: Int,
    isPulsing: Boolean,
    onLiveQuickAction: () -> Unit,
    onVersionClick: () -> Unit
) {
    val badgeCd = stringResource(R.string.cd_app_version_badge)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = "BQ",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Quick PT / EN language switcher
                Surface(
                    onClick = onToggleLanguage,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("topbar_language_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = language.badge,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Quick LIVE Pulse & 1-tap refresh pill
                val hasLive = liveCount > 0
                Surface(
                    onClick = onLiveQuickAction,
                    shape = RoundedCornerShape(8.dp),
                    color = if (hasLive) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (hasLive) MaterialTheme.colorScheme.error.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("topbar_live_pulse_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (isPulsing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 2.dp,
                                color = if (hasLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        } else if (hasLive) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(MaterialTheme.colorScheme.error, CircleShape)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Atualizar Live",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = if (hasLive) "LIVE $liveCount" else "LIVE",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (hasLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Surface(
                    onClick = onVersionClick,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = badgeCd }
                        .testTag("app_version_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NewReleases,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(
                                R.string.app_version_badge_format,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.VERSION_CODE
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }
}
