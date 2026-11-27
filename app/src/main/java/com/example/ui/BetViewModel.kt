package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AnalysisCacheStore
import com.example.data.BasketballRepository
import com.example.data.BetHistoryRepository
import com.example.data.BetSlipEntity
import com.example.data.GeminiRepository
import com.example.data.RadarAlertNotifier
import com.example.data.SavedUserSettings
import com.example.data.TennisRepository
import com.example.quant.AnalysisBundle
import com.example.quant.BasketballAnalysisBundle
import com.example.quant.BasketballFetchResult
import com.example.quant.BasketballMatchAnalysis
import com.example.quant.BasketballQuantEngine
import com.example.quant.BasketballSlip
import com.example.quant.BetStatus
import com.example.quant.CyclePreset
import com.example.quant.GeneratedSlip
import com.example.quant.GroundedFetchResult
import com.example.quant.MatchQuantAnalysis
import com.example.quant.ProTipsterEngine
import com.example.quant.QuantEngine
import com.example.quant.RadarSignal
import com.example.quant.RawBasketballMatchData
import com.example.quant.RawMatchData
import com.example.quant.RawTennisMatchData
import com.example.quant.RoiSummary
import com.example.quant.SelectableDay
import com.example.quant.SportMode
import com.example.quant.StakeMode
import com.example.quant.TemporalCycleInfo
import com.example.quant.TennisAnalysisBundle
import com.example.quant.TennisFetchResult
import com.example.quant.TennisMatchAnalysis
import com.example.quant.TennisQuantEngine
import com.example.quant.TennisSlip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val TAG = "BetViewModel"

sealed interface AnalysisUiState {
    data object Idle : AnalysisUiState
    data class Analyzing(val stepIndex: Int, val stepLabel: String) : AnalysisUiState
    data class Success(val bundle: AnalysisBundle) : AnalysisUiState
    data class Error(val message: String, val canRestoreCached: Boolean = false) : AnalysisUiState
}

sealed interface BasketballUiState {
    data object Idle : BasketballUiState
    data class Analyzing(val stepIndex: Int, val stepLabel: String) : BasketballUiState
    data class Success(val bundle: BasketballAnalysisBundle) : BasketballUiState
    data class Error(val message: String, val canRestoreCached: Boolean = false) : BasketballUiState
}

sealed interface TennisUiState {
    data object Idle : TennisUiState
    data class Analyzing(val stepIndex: Int, val stepLabel: String) : TennisUiState
    data class Success(val bundle: TennisAnalysisBundle) : TennisUiState
    data class Error(val message: String, val canRestoreCached: Boolean = false) : TennisUiState
}

enum class HistoryFilter(val label: String) {
    ALL("Todos"),
    PENDING("Pendentes"),
    WON("Ganhos"),
    LOST("Perdidos")
}

data class AllTodaySlateState(
    val isLoading: Boolean = false,
    val isLoadingFootball: Boolean = false,
    val isLoadingBasketball: Boolean = false,
    val isLoadingTennis: Boolean = false,
    val footballMatches: List<MatchQuantAnalysis> = emptyList(),
    val basketballMatches: List<BasketballMatchAnalysis> = emptyList(),
    val tennisMatches: List<TennisMatchAnalysis> = emptyList(),
    val lastUpdatedLabel: String = "",
    val errorMessage: String? = null
) {
    val totalCount: Int
        get() = footballMatches.size + basketballMatches.size + tennisMatches.size
}

data class BetUiState(
    val sportMode: SportMode = SportMode.FOOTBALL,
    val selectableDays: List<SelectableDay> = QuantEngine.buildSelectableDays(dayCount = 10),
    val activePreset: CyclePreset = CyclePreset.WEEKEND_FRI_SUN,
    val selectedDatesIso: Set<String> = QuantEngine.getDatesForPreset(CyclePreset.WEEKEND_FRI_SUN).toSet(),
    val cycleInfo: TemporalCycleInfo = QuantEngine.buildCycleInfoForDates(
        QuantEngine.getDatesForPreset(CyclePreset.WEEKEND_FRI_SUN)
    ),
    val stakeMode: StakeMode = StakeMode.FREEBET,
    val budgetInput: String = "5.00",
    val budgetAmount: Double = 5.0,
    val useFullLeverageSlip3: Boolean = false,
    val selectedMatchIndex: Int = 0,
    val selectedBasketballMatchIndex: Int = 0,
    val selectedTennisMatchIndex: Int = 0,
    val showFull12x12Matrix: Boolean = false,
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val savedSlipKeys: Set<String> = emptySet(),
    val savedBasketballSlipKeys: Set<String> = emptySet(),
    val savedTennisSlipKeys: Set<String> = emptySet(),
    val analysisState: AnalysisUiState = AnalysisUiState.Idle,
    val basketballState: BasketballUiState = BasketballUiState.Idle,
    val tennisState: TennisUiState = TennisUiState.Idle,
    val allTodaySlate: AllTodaySlateState = AllTodaySlateState(),
    val calibratingMatchId: String? = null,
    val liveAutoRefreshEnabled: Boolean = true,
    val isLivePulsing: Boolean = false,
    val watchedMatchKeys: Set<String> = emptySet(),
    val radarSignals: List<RadarSignal> = emptyList(),
    val latestTriggeredAlert: RadarSignal? = null
)

class BetViewModel(
    private val geminiRepository: GeminiRepository,
    private val basketballRepository: BasketballRepository = BasketballRepository(),
    private val tennisRepository: TennisRepository = TennisRepository(),
    private val historyRepository: BetHistoryRepository,
    private val cacheStore: AnalysisCacheStore? = null,
    private val radarNotifier: RadarAlertNotifier? = null
) : ViewModel() {

    private var lastFetchResult: GroundedFetchResult? = null
    private var lastBasketballFetchResult: BasketballFetchResult? = null
    private var lastTennisFetchResult: TennisFetchResult? = null

    private var allTodayFootballRaw: List<RawMatchData> = emptyList()
    private var allTodayBasketRaw: List<RawBasketballMatchData> = emptyList()
    private var allTodayTennisRaw: List<RawTennisMatchData> = emptyList()

    private val firedRadarAlertKeys = HashSet<String>()
    private val lastWatchedScoreSnapshot = HashMap<String, String>()

    private val _uiState = MutableStateFlow(BetUiState())
    val uiState: StateFlow<BetUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val savedSlips: StateFlow<List<BetSlipEntity>> = historyRepository.allSlips
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val roiSummary: StateFlow<RoiSummary> = savedSlips
        .map { BetHistoryRepository.computeRoiSummary(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = BetHistoryRepository.computeRoiSummary(emptyList())
        )

    init {
        restorePersistedState()
    }

    private fun restorePersistedState() {
        val store = cacheStore ?: return
        viewModelScope.launch {
            val validIsoSet = _uiState.value.selectableDays.map { it.isoDate }.toSet()
            val savedSettings = withContext(Dispatchers.IO) {
                store.loadSettings(validIsoSet)
            }
            if (savedSettings != null) {
                val restoredCycle = QuantEngine.buildCycleInfoForDates(savedSettings.selectedDatesIso)
                _uiState.update {
                    it.copy(
                        sportMode = savedSettings.sportMode,
                        stakeMode = savedSettings.stakeMode,
                        budgetAmount = savedSettings.budgetAmount,
                        budgetInput = String.format(java.util.Locale.US, "%.2f", savedSettings.budgetAmount),
                        useFullLeverageSlip3 = savedSettings.useFullLeverageSlip3,
                        activePreset = savedSettings.activePreset,
                        selectedDatesIso = savedSettings.selectedDatesIso,
                        cycleInfo = restoredCycle
                    )
                }
            }

            val cachedFootball = withContext(Dispatchers.IO) {
                runCatching { store.loadLatestAnalysis() }.getOrNull()
            }
            if (cachedFootball != null && cachedFootball.matches.size >= 2) {
                lastFetchResult = cachedFootball
                val snapshot = _uiState.value
                val restoredBundle = withContext(Dispatchers.Default) {
                    QuantEngine.buildAnalysisBundle(
                        fetchResult = cachedFootball,
                        stakeMode = snapshot.stakeMode,
                        totalBudget = snapshot.budgetAmount
                    )
                }
                _uiState.update { it.copy(analysisState = AnalysisUiState.Success(restoredBundle)) }
            }

            val cachedBasket = withContext(Dispatchers.IO) {
                runCatching { store.loadLatestBasketballAnalysis() }.getOrNull()
            }
            if (cachedBasket != null && cachedBasket.matches.size >= 2) {
                lastBasketballFetchResult = cachedBasket
                val snapshot = _uiState.value
                val restoredBasket = withContext(Dispatchers.Default) {
                    BasketballQuantEngine.buildAnalysisBundle(
                        fetchResult = cachedBasket,
                        stakeMode = snapshot.stakeMode,
                        totalBudget = snapshot.budgetAmount
                    )
                }
                _uiState.update { it.copy(basketballState = BasketballUiState.Success(restoredBasket)) }
            }

            val cachedTennis = withContext(Dispatchers.IO) {
                runCatching { store.loadLatestTennisAnalysis() }.getOrNull()
            }
            if (cachedTennis != null && cachedTennis.matches.size >= 2) {
                lastTennisFetchResult = cachedTennis
                val snapshot = _uiState.value
                val restoredTennis = withContext(Dispatchers.Default) {
                    TennisQuantEngine.buildAnalysisBundle(
                        fetchResult = cachedTennis,
                        stakeMode = snapshot.stakeMode,
                        totalBudget = snapshot.budgetAmount
                    )
                }
                _uiState.update { it.copy(tennisState = TennisUiState.Success(restoredTennis)) }
            }
            val savedWatched = withContext(Dispatchers.IO) {
                store.loadWatchedMatches()
            }
            if (savedWatched.isNotEmpty()) {
                _uiState.update { it.copy(watchedMatchKeys = savedWatched) }
            }
            refreshRadarSignals(triggerPushAlerts = false)
        }
    }

    private fun persistCurrentSettings() {
        val store = cacheStore ?: return
        val s = _uiState.value
        store.saveSettings(
            SavedUserSettings(
                sportMode = s.sportMode,
                stakeMode = s.stakeMode,
                budgetAmount = s.budgetAmount,
                useFullLeverageSlip3 = s.useFullLeverageSlip3,
                activePreset = s.activePreset,
                selectedDatesIso = s.selectedDatesIso
            )
        )
    }

    fun setSportMode(mode: SportMode) {
        if (_uiState.value.sportMode == mode) return
        _uiState.update { it.copy(sportMode = mode) }
        persistCurrentSettings()
    }

    fun selectCyclePreset(preset: CyclePreset) {
        val now = System.currentTimeMillis()
        val days = QuantEngine.buildSelectableDays(nowMillis = now, dayCount = 10)
        val dates = QuantEngine.getDatesForPreset(preset, nowMillis = now).toSet()
        val updatedCycle = QuantEngine.buildCycleInfoForDates(dates, nowMillis = now)
        _uiState.update {
            it.copy(
                selectableDays = days,
                activePreset = preset,
                selectedDatesIso = dates,
                cycleInfo = updatedCycle
            )
        }
        persistCurrentSettings()
    }

    fun toggleDateSelection(isoDate: String) {
        val now = System.currentTimeMillis()
        val current = _uiState.value.selectedDatesIso
        val next = if (isoDate in current) {
            if (current.size <= 1) current else current - isoDate
        } else {
            current + isoDate
        }
        val updatedCycle = QuantEngine.buildCycleInfoForDates(next, nowMillis = now)
        _uiState.update {
            it.copy(
                activePreset = CyclePreset.CUSTOM,
                selectedDatesIso = next,
                cycleInfo = updatedCycle
            )
        }
        persistCurrentSettings()
    }

    fun setStakeMode(mode: StakeMode) {
        val defaultBudget = if (mode == StakeMode.FREEBET) 5.0 else 20.0
        val currentState = _uiState.value
        val nextBudget = if (
            (currentState.stakeMode == StakeMode.FREEBET && currentState.budgetAmount == 5.0) ||
            (currentState.stakeMode == StakeMode.REAL_BANKROLL && currentState.budgetAmount == 20.0)
        ) {
            defaultBudget
        } else {
            currentState.budgetAmount
        }

        _uiState.update {
            it.copy(
                stakeMode = mode,
                budgetAmount = nextBudget,
                budgetInput = String.format(java.util.Locale.US, "%.2f", nextBudget),
                savedSlipKeys = emptySet(),
                savedBasketballSlipKeys = emptySet(),
                savedTennisSlipKeys = emptySet()
            )
        }
        persistCurrentSettings()
        recalculateLocallyIfReady()
    }

    fun onBudgetInputChanged(raw: String) {
        val sanitized = raw.replace(',', '.')
        val parsed = sanitized.toDoubleOrNull()
        _uiState.update {
            it.copy(
                budgetInput = raw,
                budgetAmount = parsed?.coerceIn(1.0, 50_000.0) ?: it.budgetAmount,
                savedSlipKeys = emptySet(),
                savedBasketballSlipKeys = emptySet(),
                savedTennisSlipKeys = emptySet()
            )
        }
        if (parsed != null && parsed >= 1.0) {
            persistCurrentSettings()
            recalculateLocallyIfReady()
        }
    }

    fun selectBudgetPreset(amount: Double) {
        _uiState.update {
            it.copy(
                budgetAmount = amount,
                budgetInput = String.format(java.util.Locale.US, "%.2f", amount),
                savedSlipKeys = emptySet(),
                savedBasketballSlipKeys = emptySet(),
                savedTennisSlipKeys = emptySet()
            )
        }
        persistCurrentSettings()
        recalculateLocallyIfReady()
    }

    fun setUseFullLeverageSlip3(useFull: Boolean) {
        _uiState.update { it.copy(useFullLeverageSlip3 = useFull) }
        persistCurrentSettings()
    }

    fun selectMatchIndex(index: Int) {
        _uiState.update { it.copy(selectedMatchIndex = index.coerceAtLeast(0)) }
    }

    fun selectBasketballMatchIndex(index: Int) {
        _uiState.update { it.copy(selectedBasketballMatchIndex = index.coerceAtLeast(0)) }
    }

    fun selectTennisMatchIndex(index: Int) {
        _uiState.update { it.copy(selectedTennisMatchIndex = index.coerceAtLeast(0)) }
    }

    fun toggleFull12x12Matrix() {
        _uiState.update { it.copy(showFull12x12Matrix = !it.showFull12x12Matrix) }
    }

    fun setHistoryFilter(filter: HistoryFilter) {
        _uiState.update { it.copy(historyFilter = filter) }
    }

    fun restoreLastCachedAnalysis() {
        val snapshot = _uiState.value
        when (snapshot.sportMode) {
            SportMode.BASKETBALL -> {
                val cached = lastBasketballFetchResult ?: return
                viewModelScope.launch {
                    val bundle = withContext(Dispatchers.Default) {
                        BasketballQuantEngine.buildAnalysisBundle(cached, snapshot.stakeMode, snapshot.budgetAmount)
                    }
                    _uiState.update { it.copy(basketballState = BasketballUiState.Success(bundle)) }
                    _snackbarMessages.tryEmit("Última análise de Basquetebol restaurada.")
                }
            }
            SportMode.TENNIS -> {
                val cached = lastTennisFetchResult ?: return
                viewModelScope.launch {
                    val bundle = withContext(Dispatchers.Default) {
                        TennisQuantEngine.buildAnalysisBundle(cached, snapshot.stakeMode, snapshot.budgetAmount)
                    }
                    _uiState.update { it.copy(tennisState = TennisUiState.Success(bundle)) }
                    _snackbarMessages.tryEmit("Última análise de Ténis restaurada.")
                }
            }
            SportMode.FOOTBALL -> {
                val cached = lastFetchResult ?: return
                viewModelScope.launch {
                    val bundle = withContext(Dispatchers.Default) {
                        QuantEngine.buildAnalysisBundle(cached, snapshot.stakeMode, snapshot.budgetAmount)
                    }
                    _uiState.update { it.copy(analysisState = AnalysisUiState.Success(bundle)) }
                    _snackbarMessages.tryEmit("Última análise de Futebol restaurada.")
                }
            }
        }
    }

    fun analyzeAndGenerateSlips() {
        when (_uiState.value.sportMode) {
            SportMode.FOOTBALL -> analyzeFootballPipeline()
            SportMode.BASKETBALL -> analyzeBasketballPipeline()
            SportMode.TENNIS -> analyzeTennisPipeline()
        }
    }

    fun analyzeSpecificSport(sport: SportMode) {
        when (sport) {
            SportMode.FOOTBALL -> analyzeFootballPipeline()
            SportMode.BASKETBALL -> analyzeBasketballPipeline()
            SportMode.TENNIS -> analyzeTennisPipeline()
        }
    }

    fun analyzeAllSportsForHourly() {
        loadAllTodayMatches(forceRefresh = true)
    }

    /**
     * Ultra-fast, zero-freeze "Todos os Jogos Hoje (Pré & Live)" loader.
     * Fetches Football (`soccer/all/scoreboard`), Basketball (NBA/WNBA/NCAA), and Tennis (ATP/WTA)
     * concurrently with strict per-sport timeouts and streams results progressively to the UI as each
     * sport finishes, computing our full high-probability quantitative models off the main thread.
     */
    fun loadAllTodayMatches(forceRefresh: Boolean = true) {
        val currentSlate = _uiState.value.allTodaySlate
        if (currentSlate.isLoading) return
        if (!forceRefresh && currentSlate.totalCount > 0) return

        viewModelScope.launch {
            val todayDates = QuantEngine.getDatesForPreset(CyclePreset.TODAY).toSet()
            val todayCycle = QuantEngine.buildCycleInfoForDates(todayDates)

            _uiState.update {
                it.copy(
                    allTodaySlate = it.allTodaySlate.copy(
                        isLoading = true,
                        isLoadingFootball = true,
                        isLoadingBasketball = true,
                        isLoadingTennis = true,
                        errorMessage = null
                    )
                )
            }

            supervisorScope {
                val fbJob = async {
                    try {
                        val payload = withTimeoutOrNull(13_000L) {
                            geminiRepository.fetchAllTodayFast(todayCycle)
                        }
                        val rawList = payload?.matches.orEmpty()
                        val analyzed = withContext(Dispatchers.Default) {
                            rawList.map { QuantEngine.analyzeMatch(it) }
                        }
                        if (rawList.isNotEmpty()) {
                            allTodayFootballRaw = rawList
                        }
                        _uiState.update { st ->
                            st.copy(
                                allTodaySlate = st.allTodaySlate.copy(
                                    isLoadingFootball = false,
                                    footballMatches = if (analyzed.isNotEmpty()) analyzed else st.allTodaySlate.footballMatches
                                )
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "All-today football load failed: ${e.message}")
                        _uiState.update { st ->
                            st.copy(allTodaySlate = st.allTodaySlate.copy(isLoadingFootball = false))
                        }
                    }
                }

                val bkJob = async {
                    try {
                        val payload = withTimeoutOrNull(13_000L) {
                            basketballRepository.fetchAllTodayFast(todayCycle)
                        }
                        val rawList = payload?.matches.orEmpty()
                        val analyzed = withContext(Dispatchers.Default) {
                            rawList.map { BasketballQuantEngine.analyzeMatch(it) }
                        }
                        if (rawList.isNotEmpty()) {
                            allTodayBasketRaw = rawList
                        }
                        _uiState.update { st ->
                            st.copy(
                                allTodaySlate = st.allTodaySlate.copy(
                                    isLoadingBasketball = false,
                                    basketballMatches = if (analyzed.isNotEmpty()) analyzed else st.allTodaySlate.basketballMatches
                                )
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "All-today basketball load failed: ${e.message}")
                        _uiState.update { st ->
                            st.copy(allTodaySlate = st.allTodaySlate.copy(isLoadingBasketball = false))
                        }
                    }
                }

                val tnJob = async {
                    try {
                        val payload = withTimeoutOrNull(13_000L) {
                            tennisRepository.fetchAllTodayFast(todayCycle)
                        }
                        val rawList = payload?.matches.orEmpty()
                        val analyzed = withContext(Dispatchers.Default) {
                            rawList.map { TennisQuantEngine.analyzeMatch(it) }
                        }
                        if (rawList.isNotEmpty()) {
                            allTodayTennisRaw = rawList
                        }
                        _uiState.update { st ->
                            st.copy(
                                allTodaySlate = st.allTodaySlate.copy(
                                    isLoadingTennis = false,
                                    tennisMatches = if (analyzed.isNotEmpty()) analyzed else st.allTodaySlate.tennisMatches
                                )
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "All-today tennis load failed: ${e.message}")
                        _uiState.update { st ->
                            st.copy(allTodaySlate = st.allTodaySlate.copy(isLoadingTennis = false))
                        }
                    }
                }

                awaitAll(fbJob, bkJob, tnJob)
            }

            val updatedStamp = formatPortugalClockNow()
            _uiState.update { st ->
                val count = st.allTodaySlate.totalCount
                st.copy(
                    allTodaySlate = st.allTodaySlate.copy(
                        isLoading = false,
                        isLoadingFootball = false,
                        isLoadingBasketball = false,
                        isLoadingTennis = false,
                        lastUpdatedLabel = updatedStamp,
                        errorMessage = if (count == 0) {
                            "Sem jogos encontrados para hoje neste momento. Verifica a ligação ou tenta novamente."
                        } else {
                            null
                        }
                    )
                )
            }
            refreshRadarSignals(triggerPushAlerts = true)
        }
    }

    fun toggleWatchMatch(sport: SportMode, matchId: String, matchLabel: String) {
        val key = ProTipsterEngine.watchKey(sport, matchId)
        val current = _uiState.value.watchedMatchKeys
        val added = key !in current
        val next = if (added) current + key else current - key
        _uiState.update { it.copy(watchedMatchKeys = next) }
        cacheStore?.saveWatchedMatches(next)

        if (!added) {
            lastWatchedScoreSnapshot.remove(key)
            _snackbarMessages.tryEmit("Alerta removido para $matchLabel.")
        } else {
            _snackbarMessages.tryEmit("🔔 $matchLabel marcado! Vais ser notificado de imediato em Live e Pré-Live.")
        }

        viewModelScope.launch {
            refreshRadarSignals(triggerPushAlerts = added)
        }
    }

    fun dismissLatestRadarAlert() {
        _uiState.update { it.copy(latestTriggeredAlert = null) }
    }

    /**
     * Scans ALL loaded Football, Basketball, and Tennis matches (from Todos Hoje + Boletins)
     * for Live & Pre-Live Radar opportunities and immediately triggers Android push notifications
     * + in-app alert banner whenever a watched (marked) game has a live goal/set/pace change or signal.
     */
    private suspend fun refreshRadarSignals(triggerPushAlerts: Boolean) {
        val snapshot = _uiState.value
        val fbList = LinkedHashMap<String, MatchQuantAnalysis>().apply {
            snapshot.allTodaySlate.footballMatches.forEach { put(it.rawMatch.id, it) }
            (snapshot.analysisState as? AnalysisUiState.Success)?.bundle?.matches?.forEach { putIfAbsent(it.rawMatch.id, it) }
        }.values.toList()
        val bkList = LinkedHashMap<String, BasketballMatchAnalysis>().apply {
            snapshot.allTodaySlate.basketballMatches.forEach { put(it.rawMatch.id, it) }
            (snapshot.basketballState as? BasketballUiState.Success)?.bundle?.matches?.forEach { putIfAbsent(it.rawMatch.id, it) }
        }.values.toList()
        val tnList = LinkedHashMap<String, TennisMatchAnalysis>().apply {
            snapshot.allTodaySlate.tennisMatches.forEach { put(it.rawMatch.id, it) }
            (snapshot.tennisState as? TennisUiState.Success)?.bundle?.matches?.forEach { putIfAbsent(it.rawMatch.id, it) }
        }.values.toList()

        val signals = withContext(Dispatchers.Default) {
            ProTipsterEngine.scanAllRadarSignals(
                footballMatches = fbList,
                basketballMatches = bkList,
                tennisMatches = tnList,
                watchedKeys = snapshot.watchedMatchKeys
            )
        }

        var newlyTriggered: RadarSignal? = null
        if (triggerPushAlerts && snapshot.watchedMatchKeys.isNotEmpty()) {
            val watchedSignals = signals.filter { it.isWatched }
            for (sig in watchedSignals) {
                val prevSnapshot = lastWatchedScoreSnapshot[sig.watchKey]
                val scoreChanged = prevSnapshot != null && prevSnapshot != sig.liveScoreOrTime
                lastWatchedScoreSnapshot[sig.watchKey] = sig.liveScoreOrTime

                val effectiveKey = if (scoreChanged) "${sig.alertKey}_${sig.liveScoreOrTime}" else sig.alertKey
                val shouldFire = (sig.isLive || sig.signalType == com.example.quant.RadarSignalType.PRE_STARTING_SOON || prevSnapshot == null) &&
                    effectiveKey !in firedRadarAlertKeys

                if (shouldFire) {
                    firedRadarAlertKeys.add(effectiveKey)
                    if (newlyTriggered == null) {
                        newlyTriggered = sig
                    }
                    val pctText = QuantFormatters.percent(sig.probability)
                    val oddText = QuantFormatters.odd(sig.fairOdd)
                    val notifTitle = if (sig.isLive) {
                        "🔥 LIVE ${sig.sport.label}: ${sig.matchTitle}"
                    } else {
                        "🔔 PRÉ-LIVE ${sig.sport.label}: ${sig.matchTitle}"
                    }
                    val notifBody = "${sig.liveScoreOrTime} • ${sig.betclicActionLabel} ($pctText, ≥@$oddText). ${sig.summary}"
                    radarNotifier?.sendRadarAlert(
                        title = notifTitle,
                        body = notifBody,
                        sport = sig.sport,
                        matchId = sig.matchId,
                        alertKey = effectiveKey
                    )
                }
            }
        }

        _uiState.update { st ->
            st.copy(
                radarSignals = signals,
                latestTriggeredAlert = newlyTriggered ?: st.latestTriggeredAlert
            )
        }
    }

    fun toggleLiveAutoRefresh() {
        val next = !_uiState.value.liveAutoRefreshEnabled
        _uiState.update { it.copy(liveAutoRefreshEnabled = next) }
        _snackbarMessages.tryEmit(
            if (next) "Atualização Live automática (20s) ativada."
            else "Atualização Live automática pausada."
        )
    }

    /**
     * Sub-second Real-Time Live Pulse:
     * Fetches ONLY scoreboards across Football, Basketball, and Tennis in parallel using
     * cached standings/rankings (`fastLivePulse = true`), updates the Todos Hoje slate
     * seamlessly without showing a blocking spinner or resetting scroll, AND syncs live
     * score/minute/status directly into any open match in Matriz Quant.
     */
    fun pulseLiveNow(silent: Boolean = false) {
        val current = _uiState.value
        if (current.isLivePulsing || current.allTodaySlate.isLoading) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLivePulsing = true) }
            try {
                val todayDates = QuantEngine.getDatesForPreset(CyclePreset.TODAY).toSet()
                val todayCycle = QuantEngine.buildCycleInfoForDates(todayDates)

                var freshFb: List<RawMatchData> = emptyList()
                var freshBk: List<RawBasketballMatchData> = emptyList()
                var freshTn: List<RawTennisMatchData> = emptyList()

                supervisorScope {
                    val fbJob = async {
                        runCatching {
                            withTimeoutOrNull(14_000L) {
                                geminiRepository.fetchAllTodayFast(todayCycle, fastLivePulse = true)
                            }?.matches.orEmpty()
                        }.getOrDefault(emptyList())
                    }
                    val bkJob = async {
                        runCatching {
                            withTimeoutOrNull(15_000L) {
                                basketballRepository.fetchAllTodayFast(todayCycle, fastLivePulse = true)
                            }?.matches.orEmpty()
                        }.getOrDefault(emptyList())
                    }
                    val tnJob = async {
                        runCatching {
                            withTimeoutOrNull(14_000L) {
                                tennisRepository.fetchAllTodayFast(todayCycle, fastLivePulse = true)
                            }?.matches.orEmpty()
                        }.getOrDefault(emptyList())
                    }
                    freshFb = fbJob.await()
                    freshBk = bkJob.await()
                    freshTn = tnJob.await()
                }

                // Preserve any user-calibrated AI sentiment or edited odds when merging fresh live scores
                val mergedFbRaw = if (freshFb.isNotEmpty()) {
                    val prevById = allTodayFootballRaw.associateBy { it.id }
                    freshFb.map { incoming ->
                        val prev = prevById[incoming.id]
                        if (prev != null && prev.marketSentimentNote.isNotBlank() && incoming.marketSentimentNote.isBlank()) {
                            incoming.copy(
                                marketSentimentNote = prev.marketSentimentNote,
                                xgCasaEstimado = prev.xgCasaEstimado,
                                xgForaEstimado = prev.xgForaEstimado,
                                odd1 = prev.odd1,
                                oddX = prev.oddX,
                                odd2 = prev.odd2,
                                oddOver25 = prev.oddOver25,
                                oddUnder35 = prev.oddUnder35,
                                oddBtts = prev.oddBtts
                            )
                        } else {
                            incoming
                        }
                    }
                } else {
                    emptyList()
                }

                val mergedBkRaw = if (freshBk.isNotEmpty()) {
                    val prevById = allTodayBasketRaw.associateBy { it.id }
                    freshBk.map { incoming ->
                        val prev = prevById[incoming.id]
                        if (prev != null && prev.marketSentimentNote.isNotBlank() && incoming.marketSentimentNote.isBlank()) {
                            incoming.copy(
                                marketSentimentNote = prev.marketSentimentNote,
                                totalLine = prev.totalLine,
                                homeSpreadLine = prev.homeSpreadLine
                            )
                        } else {
                            incoming
                        }
                    }
                } else {
                    emptyList()
                }

                val mergedTnRaw = if (freshTn.isNotEmpty()) {
                    val prevById = allTodayTennisRaw.associateBy { it.id }
                    freshTn.map { incoming ->
                        val prev = prevById[incoming.id]
                        if (prev != null && prev.marketSentimentNote.isNotBlank() && incoming.marketSentimentNote.isBlank()) {
                            incoming.copy(
                                marketSentimentNote = prev.marketSentimentNote,
                                serveHoldProb1 = prev.serveHoldProb1,
                                serveHoldProb2 = prev.serveHoldProb2
                            )
                        } else {
                            incoming
                        }
                    }
                } else {
                    emptyList()
                }

                val analyzedTriple = withContext(Dispatchers.Default) {
                    val fbA = if (mergedFbRaw.isNotEmpty()) mergedFbRaw.map { QuantEngine.analyzeMatch(it) } else null
                    val bkA = if (mergedBkRaw.isNotEmpty()) mergedBkRaw.map { BasketballQuantEngine.analyzeMatch(it) } else null
                    val tnA = if (mergedTnRaw.isNotEmpty()) mergedTnRaw.map { TennisQuantEngine.analyzeMatch(it) } else null
                    Triple(fbA, bkA, tnA)
                }

                if (mergedFbRaw.isNotEmpty()) allTodayFootballRaw = mergedFbRaw
                if (mergedBkRaw.isNotEmpty()) allTodayBasketRaw = mergedBkRaw
                if (mergedTnRaw.isNotEmpty()) allTodayTennisRaw = mergedTnRaw

                // Sync live status & live score back into active Matriz Quant / Boletins bundles
                var activeBundleChanged = false
                if (mergedFbRaw.isNotEmpty()) {
                    val liveById = mergedFbRaw.associateBy { it.id }
                    lastFetchResult?.let { cur ->
                        var touched = false
                        val updated = cur.matches.map { m ->
                            val fresh = liveById[m.id]
                            if (fresh != null && (fresh.isLive != m.isLive || fresh.liveScoreText != m.liveScoreText)) {
                                touched = true
                                m.copy(isLive = fresh.isLive, liveScoreText = fresh.liveScoreText)
                            } else m
                        }
                        if (touched) {
                            lastFetchResult = cur.copy(matches = updated)
                            activeBundleChanged = true
                        }
                    }
                }
                if (mergedBkRaw.isNotEmpty()) {
                    val liveById = mergedBkRaw.associateBy { it.id }
                    lastBasketballFetchResult?.let { cur ->
                        var touched = false
                        val updated = cur.matches.map { m ->
                            val fresh = liveById[m.id]
                            if (fresh != null && (
                                    fresh.isLive != m.isLive ||
                                    fresh.liveScoreText != m.liveScoreText ||
                                    fresh.homePeriodScores != m.homePeriodScores ||
                                    fresh.awayPeriodScores != m.awayPeriodScores
                                )
                            ) {
                                touched = true
                                m.copy(
                                    isLive = fresh.isLive,
                                    liveScoreText = fresh.liveScoreText,
                                    homePeriodScores = fresh.homePeriodScores,
                                    awayPeriodScores = fresh.awayPeriodScores
                                )
                            } else m
                        }
                        if (touched) {
                            lastBasketballFetchResult = cur.copy(matches = updated)
                            activeBundleChanged = true
                        }
                    }
                }
                if (mergedTnRaw.isNotEmpty()) {
                    val liveById = mergedTnRaw.associateBy { it.id }
                    lastTennisFetchResult?.let { cur ->
                        var touched = false
                        val updated = cur.matches.map { m ->
                            val fresh = liveById[m.id]
                            if (fresh != null && (fresh.isLive != m.isLive || fresh.liveScoreText != m.liveScoreText)) {
                                touched = true
                                m.copy(isLive = fresh.isLive, liveScoreText = fresh.liveScoreText)
                            } else m
                        }
                        if (touched) {
                            lastTennisFetchResult = cur.copy(matches = updated)
                            activeBundleChanged = true
                        }
                    }
                }

                val updatedStamp = formatPortugalClockNow()
                _uiState.update { st ->
                    st.copy(
                        isLivePulsing = false,
                        allTodaySlate = st.allTodaySlate.copy(
                            footballMatches = analyzedTriple.first ?: st.allTodaySlate.footballMatches,
                            basketballMatches = analyzedTriple.second ?: st.allTodaySlate.basketballMatches,
                            tennisMatches = analyzedTriple.third ?: st.allTodaySlate.tennisMatches,
                            lastUpdatedLabel = updatedStamp,
                            errorMessage = null
                        )
                    )
                }

                if (activeBundleChanged) {
                    recalculateLocallyIfReady()
                }
                refreshRadarSignals(triggerPushAlerts = true)

                if (!silent) {
                    val liveCount = _uiState.value.allTodaySlate.let { sl ->
                        sl.footballMatches.count { it.rawMatch.isLive } +
                            sl.basketballMatches.count { it.rawMatch.isLive } +
                            sl.tennisMatches.count { it.rawMatch.isLive }
                    }
                    _snackbarMessages.tryEmit("Live atualizado ($updatedStamp) • $liveCount jogos em direto.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Fast live pulse failed: ${e.message}")
                _uiState.update { it.copy(isLivePulsing = false) }
            }
        }
    }

    fun openMatchFromHourly(sport: SportMode, matchIndex: Int) {
        val safeIdx = matchIndex.coerceAtLeast(0)
        _uiState.update { state ->
            when (sport) {
                SportMode.FOOTBALL -> state.copy(sportMode = sport, selectedMatchIndex = safeIdx)
                SportMode.BASKETBALL -> state.copy(sportMode = sport, selectedBasketballMatchIndex = safeIdx)
                SportMode.TENNIS -> state.copy(sportMode = sport, selectedTennisMatchIndex = safeIdx)
            }
        }
        persistCurrentSettings()
    }

    /**
     * Opens ANY match (whether from the Boletins bundle or the uncapped Todos Hoje slate)
     * directly inside Matriz Quant with full calculations and live Betclic odds editing.
     */
    fun openMatchByIdFromHourly(sport: SportMode, matchId: String) {
        viewModelScope.launch {
            val snapshot = _uiState.value
            val todayCycle = QuantEngine.buildCycleInfoForDates(
                QuantEngine.getDatesForPreset(CyclePreset.TODAY).toSet()
            )
            when (sport) {
                SportMode.FOOTBALL -> {
                    val existing = lastFetchResult
                    val existingIdx = existing?.matches?.indexOfFirst { it.id == matchId } ?: -1
                    val freshRaw = allTodayFootballRaw.firstOrNull { it.id == matchId }
                    if (existing != null && existingIdx >= 0) {
                        val curItem = existing.matches[existingIdx]
                        if (freshRaw != null && (freshRaw.isLive != curItem.isLive || freshRaw.liveScoreText != curItem.liveScoreText)) {
                            val synced = existing.matches.toMutableList().apply {
                                this[existingIdx] = curItem.copy(isLive = freshRaw.isLive, liveScoreText = freshRaw.liveScoreText)
                            }
                            val updatedFetch = existing.copy(matches = synced)
                            lastFetchResult = updatedFetch
                            val bundle = withContext(Dispatchers.Default) {
                                QuantEngine.buildAnalysisBundle(updatedFetch, snapshot.stakeMode, snapshot.budgetAmount)
                            }
                            _uiState.update {
                                it.copy(
                                    sportMode = SportMode.FOOTBALL,
                                    selectedMatchIndex = existingIdx,
                                    analysisState = AnalysisUiState.Success(bundle)
                                )
                            }
                            persistCurrentSettings()
                        } else {
                            openMatchFromHourly(SportMode.FOOTBALL, existingIdx)
                        }
                        return@launch
                    }
                    val targetRaw = freshRaw ?: return@launch
                    val nextFetch = if (existing != null) {
                        existing.copy(matches = listOf(targetRaw) + existing.matches)
                    } else {
                        val seed = (listOf(targetRaw) + allTodayFootballRaw.filterNot { it.id == matchId }).take(16)
                        GroundedFetchResult(
                            cycleInfo = todayCycle,
                            matches = seed,
                            sources = emptyList(),
                            searchQueries = listOf("ESPN Todos Hoje"),
                            modelSummaryNote = "Todos os Jogos Hoje • Análise quantitativa em tempo real (Pré & Live)."
                        )
                    }
                    lastFetchResult = nextFetch
                    val bundle = withContext(Dispatchers.Default) {
                        QuantEngine.buildAnalysisBundle(nextFetch, snapshot.stakeMode, snapshot.budgetAmount)
                    }
                    val idx = bundle.matches.indexOfFirst { it.rawMatch.id == matchId }.coerceAtLeast(0)
                    _uiState.update {
                        it.copy(
                            sportMode = SportMode.FOOTBALL,
                            selectedMatchIndex = idx,
                            analysisState = AnalysisUiState.Success(bundle)
                        )
                    }
                    persistCurrentSettings()
                }
                SportMode.BASKETBALL -> {
                    val existing = lastBasketballFetchResult
                    val existingIdx = existing?.matches?.indexOfFirst { it.id == matchId } ?: -1
                    val freshRaw = allTodayBasketRaw.firstOrNull { it.id == matchId }
                    if (existing != null && existingIdx >= 0) {
                        val curItem = existing.matches[existingIdx]
                        if (freshRaw != null && (
                                freshRaw.isLive != curItem.isLive ||
                                freshRaw.liveScoreText != curItem.liveScoreText ||
                                freshRaw.homePeriodScores != curItem.homePeriodScores ||
                                freshRaw.awayPeriodScores != curItem.awayPeriodScores
                            )
                        ) {
                            val synced = existing.matches.toMutableList().apply {
                                this[existingIdx] = curItem.copy(
                                    isLive = freshRaw.isLive,
                                    liveScoreText = freshRaw.liveScoreText,
                                    homePeriodScores = freshRaw.homePeriodScores,
                                    awayPeriodScores = freshRaw.awayPeriodScores
                                )
                            }
                            val updatedFetch = existing.copy(matches = synced)
                            lastBasketballFetchResult = updatedFetch
                            val bundle = withContext(Dispatchers.Default) {
                                BasketballQuantEngine.buildAnalysisBundle(updatedFetch, snapshot.stakeMode, snapshot.budgetAmount)
                            }
                            _uiState.update {
                                it.copy(
                                    sportMode = SportMode.BASKETBALL,
                                    selectedBasketballMatchIndex = existingIdx,
                                    basketballState = BasketballUiState.Success(bundle)
                                )
                            }
                            persistCurrentSettings()
                        } else {
                            openMatchFromHourly(SportMode.BASKETBALL, existingIdx)
                        }
                        return@launch
                    }
                    val targetRaw = freshRaw ?: return@launch
                    val nextFetch = if (existing != null) {
                        existing.copy(matches = listOf(targetRaw) + existing.matches)
                    } else {
                        val seed = (listOf(targetRaw) + allTodayBasketRaw.filterNot { it.id == matchId }).take(16)
                        BasketballFetchResult(
                            cycleInfo = todayCycle,
                            matches = seed,
                            sources = emptyList(),
                            searchQueries = listOf("ESPN Basquetebol Hoje"),
                            modelSummaryNote = "Todos os Jogos Basquetebol Hoje • Mais Pontos (−σ) em tempo real."
                        )
                    }
                    lastBasketballFetchResult = nextFetch
                    val bundle = withContext(Dispatchers.Default) {
                        BasketballQuantEngine.buildAnalysisBundle(nextFetch, snapshot.stakeMode, snapshot.budgetAmount)
                    }
                    val idx = bundle.matches.indexOfFirst { it.rawMatch.id == matchId }.coerceAtLeast(0)
                    _uiState.update {
                        it.copy(
                            sportMode = SportMode.BASKETBALL,
                            selectedBasketballMatchIndex = idx,
                            basketballState = BasketballUiState.Success(bundle)
                        )
                    }
                    persistCurrentSettings()
                }
                SportMode.TENNIS -> {
                    val existing = lastTennisFetchResult
                    val existingIdx = existing?.matches?.indexOfFirst { it.id == matchId } ?: -1
                    val freshRaw = allTodayTennisRaw.firstOrNull { it.id == matchId }
                    if (existing != null && existingIdx >= 0) {
                        val curItem = existing.matches[existingIdx]
                        if (freshRaw != null && (freshRaw.isLive != curItem.isLive || freshRaw.liveScoreText != curItem.liveScoreText)) {
                            val synced = existing.matches.toMutableList().apply {
                                this[existingIdx] = curItem.copy(isLive = freshRaw.isLive, liveScoreText = freshRaw.liveScoreText)
                            }
                            val updatedFetch = existing.copy(matches = synced)
                            lastTennisFetchResult = updatedFetch
                            val bundle = withContext(Dispatchers.Default) {
                                TennisQuantEngine.buildAnalysisBundle(updatedFetch, snapshot.stakeMode, snapshot.budgetAmount)
                            }
                            _uiState.update {
                                it.copy(
                                    sportMode = SportMode.TENNIS,
                                    selectedTennisMatchIndex = existingIdx,
                                    tennisState = TennisUiState.Success(bundle)
                                )
                            }
                            persistCurrentSettings()
                        } else {
                            openMatchFromHourly(SportMode.TENNIS, existingIdx)
                        }
                        return@launch
                    }
                    val targetRaw = freshRaw ?: return@launch
                    val nextFetch = if (existing != null) {
                        existing.copy(matches = listOf(targetRaw) + existing.matches)
                    } else {
                        val seed = (listOf(targetRaw) + allTodayTennisRaw.filterNot { it.id == matchId }).take(16)
                        TennisFetchResult(
                            cycleInfo = todayCycle,
                            matches = seed,
                            sources = emptyList(),
                            searchQueries = listOf("ESPN Ténis Hoje"),
                            modelSummaryNote = "Todos os Jogos Ténis Hoje • Modelo Markov ATP/WTA em tempo real."
                        )
                    }
                    lastTennisFetchResult = nextFetch
                    val bundle = withContext(Dispatchers.Default) {
                        TennisQuantEngine.buildAnalysisBundle(nextFetch, snapshot.stakeMode, snapshot.budgetAmount)
                    }
                    val idx = bundle.matches.indexOfFirst { it.rawMatch.id == matchId }.coerceAtLeast(0)
                    _uiState.update {
                        it.copy(
                            sportMode = SportMode.TENNIS,
                            selectedTennisMatchIndex = idx,
                            tennisState = TennisUiState.Success(bundle)
                        )
                    }
                    persistCurrentSettings()
                }
            }
        }
    }

    /**
     * On-demand fast Gemini AI + Market Sentiment calibration for a single selected match in Matriz Quant.
     * Takes ~1–2s and never stalls bulk loading.
     */
    fun calibrateSingleMatchWithAi(sport: SportMode, matchId: String) {
        if (_uiState.value.calibratingMatchId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(calibratingMatchId = matchId) }
            try {
                val cycle = _uiState.value.cycleInfo
                when (sport) {
                    SportMode.FOOTBALL -> {
                        val base = lastFetchResult?.matches?.firstOrNull { it.id == matchId }
                            ?: allTodayFootballRaw.firstOrNull { it.id == matchId }
                            ?: return@launch
                        val calibrated = withContext(Dispatchers.IO) {
                            geminiRepository.calibrateSingleMatch(base, cycle)
                        }
                        lastFetchResult = lastFetchResult?.let { cur ->
                            cur.copy(matches = cur.matches.map { if (it.id == matchId) calibrated else it })
                        }
                        if (allTodayFootballRaw.any { it.id == matchId }) {
                            allTodayFootballRaw = allTodayFootballRaw.map { if (it.id == matchId) calibrated else it }
                            val updatedAnalysis = withContext(Dispatchers.Default) {
                                QuantEngine.analyzeMatch(calibrated)
                            }
                            _uiState.update { st ->
                                st.copy(
                                    allTodaySlate = st.allTodaySlate.copy(
                                        footballMatches = st.allTodaySlate.footballMatches.map {
                                            if (it.rawMatch.id == matchId) updatedAnalysis else it
                                        }
                                    )
                                )
                            }
                        }
                        recalculateLocallyIfReady()
                        _snackbarMessages.tryEmit("Sentimento IA e xG calibrados para ${calibrated.equipaCasa} vs ${calibrated.equipaFora}.")
                    }
                    SportMode.BASKETBALL -> {
                        val base = lastBasketballFetchResult?.matches?.firstOrNull { it.id == matchId }
                            ?: allTodayBasketRaw.firstOrNull { it.id == matchId }
                            ?: return@launch
                        val calibrated = withContext(Dispatchers.IO) {
                            basketballRepository.calibrateSingleMatch(base, cycle)
                        }
                        lastBasketballFetchResult = lastBasketballFetchResult?.let { cur ->
                            cur.copy(matches = cur.matches.map { if (it.id == matchId) calibrated else it })
                        }
                        if (allTodayBasketRaw.any { it.id == matchId }) {
                            allTodayBasketRaw = allTodayBasketRaw.map { if (it.id == matchId) calibrated else it }
                            val updatedAnalysis = withContext(Dispatchers.Default) {
                                BasketballQuantEngine.analyzeMatch(calibrated)
                            }
                            _uiState.update { st ->
                                st.copy(
                                    allTodaySlate = st.allTodaySlate.copy(
                                        basketballMatches = st.allTodaySlate.basketballMatches.map {
                                            if (it.rawMatch.id == matchId) updatedAnalysis else it
                                        }
                                    )
                                )
                            }
                        }
                        recalculateLocallyIfReady()
                        _snackbarMessages.tryEmit("Sentimento IA e ritmo calibrados para ${calibrated.equipaCasa} vs ${calibrated.equipaFora}.")
                    }
                    SportMode.TENNIS -> {
                        val base = lastTennisFetchResult?.matches?.firstOrNull { it.id == matchId }
                            ?: allTodayTennisRaw.firstOrNull { it.id == matchId }
                            ?: return@launch
                        val calibrated = withContext(Dispatchers.IO) {
                            tennisRepository.calibrateSingleMatch(base, cycle)
                        }
                        lastTennisFetchResult = lastTennisFetchResult?.let { cur ->
                            cur.copy(matches = cur.matches.map { if (it.id == matchId) calibrated else it })
                        }
                        if (allTodayTennisRaw.any { it.id == matchId }) {
                            allTodayTennisRaw = allTodayTennisRaw.map { if (it.id == matchId) calibrated else it }
                            val updatedAnalysis = withContext(Dispatchers.Default) {
                                TennisQuantEngine.analyzeMatch(calibrated)
                            }
                            _uiState.update { st ->
                                st.copy(
                                    allTodaySlate = st.allTodaySlate.copy(
                                        tennisMatches = st.allTodaySlate.tennisMatches.map {
                                            if (it.rawMatch.id == matchId) updatedAnalysis else it
                                        }
                                    )
                                )
                            }
                        }
                        recalculateLocallyIfReady()
                        _snackbarMessages.tryEmit("Sentimento IA e serviço calibrados para ${calibrated.jogador1} vs ${calibrated.jogador2}.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Single match AI calibration failed: ${e.message}")
                _snackbarMessages.tryEmit("Modo estatístico direto mantido (IA indisponível de momento).")
            } finally {
                _uiState.update { it.copy(calibratingMatchId = null) }
            }
        }
    }

    private fun formatPortugalClockNow(): String {
        val tz = TimeZone.getTimeZone("Europe/Lisbon")
        return SimpleDateFormat("HH:mm:ss", Locale("pt", "PT")).apply { timeZone = tz }.format(Date())
    }

    private fun analyzeFootballPipeline() {
        if (_uiState.value.analysisState is AnalysisUiState.Analyzing) return

        viewModelScope.launch {
            try {
                val selectedDates = _uiState.value.selectedDatesIso
                val cycleInfo = QuantEngine.buildCycleInfoForDates(selectedDates)
                _uiState.update {
                    it.copy(
                        cycleInfo = cycleInfo,
                        savedSlipKeys = emptySet(),
                        analysisState = AnalysisUiState.Analyzing(
                            stepIndex = 1,
                            stepLabel = "Passo 1/4 • ${cycleInfo.cycle.code}: ${cycleInfo.startDateIso} a ${cycleInfo.endDateIso} (${cycleInfo.timezoneLabel})…"
                        )
                    )
                }

                _uiState.update {
                    it.copy(
                        analysisState = AnalysisUiState.Analyzing(
                            stepIndex = 2,
                            stepLabel = "Passo 2/4 • A consultar jogos oficiais de Futebol nos dias selecionados…"
                        )
                    )
                }
                val fetched = withContext(Dispatchers.IO) {
                    geminiRepository.fetchGroundedCycleMatches(
                        cycleInfo = cycleInfo,
                        onStageUpdate = { stageMsg ->
                            _uiState.update { state ->
                                state.copy(
                                    analysisState = AnalysisUiState.Analyzing(
                                        stepIndex = 2,
                                        stepLabel = stageMsg
                                    )
                                )
                            }
                        }
                    )
                }
                lastFetchResult = fetched

                cacheStore?.let { store ->
                    withContext(Dispatchers.IO) {
                        runCatching { store.saveLatestAnalysis(fetched) }
                    }
                }

                _uiState.update {
                    it.copy(
                        analysisState = AnalysisUiState.Analyzing(
                            stepIndex = 3,
                            stepLabel = "Passo 3/4 • A calcular Poisson 12×12 + Dixon-Coles (ρ=-0.13) + Elo para ${fetched.matches.size} jogos…"
                        )
                    )
                }

                _uiState.update {
                    it.copy(
                        analysisState = AnalysisUiState.Analyzing(
                            stepIndex = 4,
                            stepLabel = "Passo 4/4 • A simular 100.000 cenários correlacionados de Monte Carlo…"
                        )
                    )
                }
                val stateSnapshot = _uiState.value
                val bundle = withContext(Dispatchers.Default) {
                    QuantEngine.buildAnalysisBundle(
                        fetchResult = fetched,
                        stakeMode = stateSnapshot.stakeMode,
                        totalBudget = stateSnapshot.budgetAmount
                    )
                }

                _uiState.update {
                    it.copy(
                        cycleInfo = fetched.cycleInfo,
                        selectedMatchIndex = 0,
                        analysisState = AnalysisUiState.Success(bundle)
                    )
                }
                refreshRadarSignals(triggerPushAlerts = true)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Football pipeline timed out", e)
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisUiState.Error(
                            message = "Tempo limite excedido ao obter dados de Futebol. Tenta novamente.",
                            canRestoreCached = lastFetchResult != null
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Football pipeline failed", e)
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisUiState.Error(
                            message = e.message ?: "Erro ao executar o pipeline de Futebol.",
                            canRestoreCached = lastFetchResult != null
                        )
                    )
                }
            }
        }
    }

    private fun analyzeBasketballPipeline() {
        if (_uiState.value.basketballState is BasketballUiState.Analyzing) return

        viewModelScope.launch {
            try {
                val selectedDates = _uiState.value.selectedDatesIso
                val cycleInfo = QuantEngine.buildCycleInfoForDates(selectedDates)
                _uiState.update {
                    it.copy(
                        cycleInfo = cycleInfo,
                        savedBasketballSlipKeys = emptySet(),
                        basketballState = BasketballUiState.Analyzing(
                            stepIndex = 1,
                            stepLabel = "Passo 1/4 • Basquetebol: ${cycleInfo.startDateIso} a ${cycleInfo.endDateIso} (${cycleInfo.timezoneLabel})…"
                        )
                    )
                }

                _uiState.update {
                    it.copy(
                        basketballState = BasketballUiState.Analyzing(
                            stepIndex = 2,
                            stepLabel = "Passo 2/4 • A consultar jogos oficiais NBA/NCAA, médias PPG e linhas…"
                        )
                    )
                }
                val fetched = withContext(Dispatchers.IO) {
                    basketballRepository.fetchBasketballMatches(
                        cycleInfo = cycleInfo,
                        onStageUpdate = { stageMsg ->
                            _uiState.update { state ->
                                state.copy(
                                    basketballState = BasketballUiState.Analyzing(
                                        stepIndex = 2,
                                        stepLabel = stageMsg
                                    )
                                )
                            }
                        }
                    )
                }
                lastBasketballFetchResult = fetched

                cacheStore?.let { store ->
                    withContext(Dispatchers.IO) {
                        runCatching { store.saveLatestBasketballAnalysis(fetched) }
                    }
                }

                _uiState.update {
                    it.copy(
                        basketballState = BasketballUiState.Analyzing(
                            stepIndex = 3,
                            stepLabel = "Passo 3/4 • A projetar pontos Q1–Q4, Handicap, Over/Under e Edge para ${fetched.matches.size} jogos…"
                        )
                    )
                }

                _uiState.update {
                    it.copy(
                        basketballState = BasketballUiState.Analyzing(
                            stepIndex = 4,
                            stepLabel = "Passo 4/4 • A simular 100.000 cenários por quartos (Q1–Q4 + Prol.) em Monte Carlo…"
                        )
                    )
                }
                val stateSnapshot = _uiState.value
                val bundle = withContext(Dispatchers.Default) {
                    BasketballQuantEngine.buildAnalysisBundle(
                        fetchResult = fetched,
                        stakeMode = stateSnapshot.stakeMode,
                        totalBudget = stateSnapshot.budgetAmount
                    )
                }

                _uiState.update {
                    it.copy(
                        cycleInfo = fetched.cycleInfo,
                        selectedBasketballMatchIndex = 0,
                        basketballState = BasketballUiState.Success(bundle)
                    )
                }
                refreshRadarSignals(triggerPushAlerts = true)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Basketball pipeline timed out", e)
                _uiState.update {
                    it.copy(
                        basketballState = BasketballUiState.Error(
                            message = "Tempo limite excedido ao obter dados de Basquetebol. Tenta novamente.",
                            canRestoreCached = lastBasketballFetchResult != null
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Basketball pipeline failed", e)
                _uiState.update {
                    it.copy(
                        basketballState = BasketballUiState.Error(
                            message = e.message ?: "Erro ao executar o pipeline de Basquetebol.",
                            canRestoreCached = lastBasketballFetchResult != null
                        )
                    )
                }
            }
        }
    }

    private fun analyzeTennisPipeline() {
        if (_uiState.value.tennisState is TennisUiState.Analyzing) return

        viewModelScope.launch {
            try {
                val selectedDates = _uiState.value.selectedDatesIso
                val cycleInfo = QuantEngine.buildCycleInfoForDates(selectedDates)
                _uiState.update {
                    it.copy(
                        cycleInfo = cycleInfo,
                        savedTennisSlipKeys = emptySet(),
                        tennisState = TennisUiState.Analyzing(
                            stepIndex = 1,
                            stepLabel = "Passo 1/4 • Ténis ATP/WTA: ${cycleInfo.startDateIso} a ${cycleInfo.endDateIso} (${cycleInfo.timezoneLabel})…"
                        )
                    )
                }

                _uiState.update {
                    it.copy(
                        tennisState = TennisUiState.Analyzing(
                            stepIndex = 2,
                            stepLabel = "Passo 2/4 • A consultar encontros oficiais ATP/WTA, rankings e superfícies…"
                        )
                    )
                }
                val fetched = withContext(Dispatchers.IO) {
                    tennisRepository.fetchTennisMatches(
                        cycleInfo = cycleInfo,
                        onStageUpdate = { stageMsg ->
                            _uiState.update { state ->
                                state.copy(
                                    tennisState = TennisUiState.Analyzing(
                                        stepIndex = 2,
                                        stepLabel = stageMsg
                                    )
                                )
                            }
                        }
                    )
                }
                lastTennisFetchResult = fetched

                cacheStore?.let { store ->
                    withContext(Dispatchers.IO) {
                        runCatching { store.saveLatestTennisAnalysis(fetched) }
                    }
                }

                _uiState.update {
                    it.copy(
                        tennisState = TennisUiState.Analyzing(
                            stepIndex = 3,
                            stepLabel = "Passo 3/4 • A calcular Markov de serviço, sets exatos e total de jogos para ${fetched.matches.size} encontros…"
                        )
                    )
                }

                _uiState.update {
                    it.copy(
                        tennisState = TennisUiState.Analyzing(
                            stepIndex = 4,
                            stepLabel = "Passo 4/4 • A simular 100.000 cenários set-a-set em Monte Carlo…"
                        )
                    )
                }
                val stateSnapshot = _uiState.value
                val bundle = withContext(Dispatchers.Default) {
                    TennisQuantEngine.buildAnalysisBundle(
                        fetchResult = fetched,
                        stakeMode = stateSnapshot.stakeMode,
                        totalBudget = stateSnapshot.budgetAmount
                    )
                }

                _uiState.update {
                    it.copy(
                        cycleInfo = fetched.cycleInfo,
                        selectedTennisMatchIndex = 0,
                        tennisState = TennisUiState.Success(bundle)
                    )
                }
                refreshRadarSignals(triggerPushAlerts = true)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tennis pipeline timed out", e)
                _uiState.update {
                    it.copy(
                        tennisState = TennisUiState.Error(
                            message = "Tempo limite excedido ao obter dados de Ténis. Tenta novamente.",
                            canRestoreCached = lastTennisFetchResult != null
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tennis pipeline failed", e)
                _uiState.update {
                    it.copy(
                        tennisState = TennisUiState.Error(
                            message = e.message ?: "Erro ao executar o pipeline de Ténis.",
                            canRestoreCached = lastTennisFetchResult != null
                        )
                    )
                }
            }
        }
    }

    private fun recalculateLocallyIfReady() {
        val snapshot = _uiState.value
        val fetchedFootball = lastFetchResult
        val fetchedBasket = lastBasketballFetchResult
        val fetchedTennis = lastTennisFetchResult

        viewModelScope.launch {
            if (fetchedFootball != null) {
                val recomputed = withContext(Dispatchers.Default) {
                    QuantEngine.buildAnalysisBundle(fetchedFootball, snapshot.stakeMode, snapshot.budgetAmount)
                }
                _uiState.update { it.copy(analysisState = AnalysisUiState.Success(recomputed)) }
            }
            if (fetchedBasket != null) {
                val recomputedBk = withContext(Dispatchers.Default) {
                    BasketballQuantEngine.buildAnalysisBundle(fetchedBasket, snapshot.stakeMode, snapshot.budgetAmount)
                }
                _uiState.update { it.copy(basketballState = BasketballUiState.Success(recomputedBk)) }
            }
            if (fetchedTennis != null) {
                val recomputedTn = withContext(Dispatchers.Default) {
                    TennisQuantEngine.buildAnalysisBundle(fetchedTennis, snapshot.stakeMode, snapshot.budgetAmount)
                }
                _uiState.update { it.copy(tennisState = TennisUiState.Success(recomputedTn)) }
            }
        }
    }

    fun updateMatchOdds(
        matchId: String,
        odd1: Double,
        oddX: Double,
        odd2: Double,
        oddOver25: Double,
        oddUnder35: Double,
        oddBtts: Double
    ) {
        val current = lastFetchResult ?: return
        val updatedMatches = current.matches.map { m ->
            if (m.id == matchId) {
                m.copy(
                    odd1 = odd1.coerceAtLeast(1.02),
                    oddX = oddX.coerceAtLeast(1.02),
                    odd2 = odd2.coerceAtLeast(1.02),
                    oddOver25 = oddOver25.coerceAtLeast(1.02),
                    oddUnder35 = oddUnder35.coerceAtLeast(1.02),
                    oddBtts = oddBtts.coerceAtLeast(1.02)
                )
            } else {
                m
            }
        }
        val updatedFetch = current.copy(matches = updatedMatches)
        lastFetchResult = updatedFetch
        val updatedMatch = updatedMatches.firstOrNull { it.id == matchId }
        if (updatedMatch != null && allTodayFootballRaw.any { it.id == matchId }) {
            allTodayFootballRaw = allTodayFootballRaw.map { if (it.id == matchId) updatedMatch else it }
            viewModelScope.launch(Dispatchers.Default) {
                val analyzed = QuantEngine.analyzeMatch(updatedMatch)
                _uiState.update { st ->
                    st.copy(
                        allTodaySlate = st.allTodaySlate.copy(
                            footballMatches = st.allTodaySlate.footballMatches.map {
                                if (it.rawMatch.id == matchId) analyzed else it
                            }
                        )
                    )
                }
            }
        }
        _uiState.update { it.copy(savedSlipKeys = emptySet()) }

        cacheStore?.let { store ->
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { store.saveLatestAnalysis(updatedFetch) }
            }
        }

        recalculateLocallyIfReady()
        _snackbarMessages.tryEmit("Odds Betclic.pt guardadas • Boletins e Monte Carlo recalculados.")
    }

    fun updateBasketballLinesAndOdds(
        matchId: String,
        totalLine: Double,
        homeSpreadLine: Double,
        q1TotalLine: Double,
        oddHomeMl: Double,
        oddAwayMl: Double,
        oddHomeSpread: Double,
        oddAwaySpread: Double,
        oddTotalOver: Double,
        oddTotalUnder: Double,
        oddQ1Over: Double,
        oddQ1Under: Double
    ) {
        val current = lastBasketballFetchResult ?: return
        val updatedMatches = current.matches.map { m ->
            if (m.id == matchId) {
                val safeTotal = totalLine.coerceIn(100.0, 290.0)
                val safeQ1 = q1TotalLine.coerceIn(20.0, 85.0)
                val safeCushion = if (m.isNbaFormat) 10.5 else 8.5
                m.copy(
                    totalLine = safeTotal,
                    homeSpreadLine = homeSpreadLine.coerceIn(-40.0, 40.0),
                    q1TotalLine = safeQ1,
                    htTotalLine = BasketballQuantEngine.roundHalf(safeTotal * 0.505),
                    homeTeamTotalLine = BasketballQuantEngine.roundHalf((safeTotal - homeSpreadLine) / 2.0),
                    altSafeTotalLine = BasketballQuantEngine.roundHalf(safeTotal - safeCushion),
                    oddHomeMl = oddHomeMl.coerceAtLeast(1.02),
                    oddAwayMl = oddAwayMl.coerceAtLeast(1.02),
                    oddHomeSpread = oddHomeSpread.coerceAtLeast(1.02),
                    oddAwaySpread = oddAwaySpread.coerceAtLeast(1.02),
                    oddTotalOver = oddTotalOver.coerceAtLeast(1.02),
                    oddTotalUnder = oddTotalUnder.coerceAtLeast(1.02),
                    oddQ1Over = oddQ1Over.coerceAtLeast(1.02),
                    oddQ1Under = oddQ1Under.coerceAtLeast(1.02)
                )
            } else {
                m
            }
        }
        val updatedFetch = current.copy(matches = updatedMatches)
        lastBasketballFetchResult = updatedFetch
        val updatedMatch = updatedMatches.firstOrNull { it.id == matchId }
        if (updatedMatch != null && allTodayBasketRaw.any { it.id == matchId }) {
            allTodayBasketRaw = allTodayBasketRaw.map { if (it.id == matchId) updatedMatch else it }
            viewModelScope.launch(Dispatchers.Default) {
                val analyzed = BasketballQuantEngine.analyzeMatch(updatedMatch)
                _uiState.update { st ->
                    st.copy(
                        allTodaySlate = st.allTodaySlate.copy(
                            basketballMatches = st.allTodaySlate.basketballMatches.map {
                                if (it.rawMatch.id == matchId) analyzed else it
                            }
                        )
                    )
                }
            }
        }
        _uiState.update { it.copy(savedBasketballSlipKeys = emptySet()) }

        cacheStore?.let { store ->
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { store.saveLatestBasketballAnalysis(updatedFetch) }
            }
        }

        recalculateLocallyIfReady()
        _snackbarMessages.tryEmit("Linhas e odds Betclic Basquetebol guardadas e recalculadas.")
    }

    fun updateTennisLinesAndOdds(
        matchId: String,
        totalGamesLine: Double,
        p1GameHcLine: Double,
        oddP1Ml: Double,
        oddP2Ml: Double,
        oddP1Set1: Double,
        oddP2Set1: Double,
        oddGamesOver: Double,
        oddGamesUnder: Double,
        oddP1Hc: Double,
        oddP2Hc: Double,
        oddStraight: Double,
        oddOverSets: Double,
        oddTiebreak: Double
    ) {
        val current = lastTennisFetchResult ?: return
        val updatedMatches = current.matches.map { m ->
            if (m.id == matchId) {
                m.copy(
                    totalGamesLine = totalGamesLine.coerceIn(14.5, 52.5),
                    p1GameHandicapLine = p1GameHcLine.coerceIn(-14.5, 14.5),
                    oddP1Ml = oddP1Ml.coerceAtLeast(1.02),
                    oddP2Ml = oddP2Ml.coerceAtLeast(1.02),
                    oddP1Set1 = oddP1Set1.coerceAtLeast(1.02),
                    oddP2Set1 = oddP2Set1.coerceAtLeast(1.02),
                    oddGamesOver = oddGamesOver.coerceAtLeast(1.02),
                    oddGamesUnder = oddGamesUnder.coerceAtLeast(1.02),
                    oddP1GameHc = oddP1Hc.coerceAtLeast(1.02),
                    oddP2GameHc = oddP2Hc.coerceAtLeast(1.02),
                    oddP1StraightSets = oddStraight.coerceAtLeast(1.02),
                    oddOverSets = oddOverSets.coerceAtLeast(1.02),
                    oddTiebreakYes = oddTiebreak.coerceAtLeast(1.02)
                )
            } else {
                m
            }
        }
        val updatedFetch = current.copy(matches = updatedMatches)
        lastTennisFetchResult = updatedFetch
        val updatedMatch = updatedMatches.firstOrNull { it.id == matchId }
        if (updatedMatch != null && allTodayTennisRaw.any { it.id == matchId }) {
            allTodayTennisRaw = allTodayTennisRaw.map { if (it.id == matchId) updatedMatch else it }
            viewModelScope.launch(Dispatchers.Default) {
                val analyzed = TennisQuantEngine.analyzeMatch(updatedMatch)
                _uiState.update { st ->
                    st.copy(
                        allTodaySlate = st.allTodaySlate.copy(
                            tennisMatches = st.allTodaySlate.tennisMatches.map {
                                if (it.rawMatch.id == matchId) analyzed else it
                            }
                        )
                    )
                }
            }
        }
        _uiState.update { it.copy(savedTennisSlipKeys = emptySet()) }

        cacheStore?.let { store ->
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { store.saveLatestTennisAnalysis(updatedFetch) }
            }
        }

        recalculateLocallyIfReady()
        _snackbarMessages.tryEmit("Linhas e odds Betclic Ténis guardadas e recalculadas.")
    }

    fun saveSlipToHistory(slip: GeneratedSlip) {
        val cycleLabel = "${_uiState.value.cycleInfo.cycle.code} • ${_uiState.value.cycleInfo.startDateIso}"
        val key = "${slip.type.code}_${slip.isFullLeverageVariant}"
        viewModelScope.launch {
            historyRepository.saveGeneratedSlip(slip, cycleLabel)
            _uiState.update { it.copy(savedSlipKeys = it.savedSlipKeys + key) }
            _snackbarMessages.tryEmit("${slip.title} guardado no histórico Room.")
        }
    }

    fun saveAllActiveSlips() {
        val success = _uiState.value.analysisState as? AnalysisUiState.Success ?: return
        val bundle = success.bundle
        val activeSlip3 = if (_uiState.value.useFullLeverageSlip3) bundle.slip3Full else bundle.slip3Base
        val slips = listOf(bundle.slip1, bundle.slip2, activeSlip3)
        val cycleLabel = "${bundle.cycleInfo.cycle.code} • ${bundle.cycleInfo.startDateIso}"
        val keys = slips.map { "${it.type.code}_${it.isFullLeverageVariant}" }.toSet()

        viewModelScope.launch {
            historyRepository.saveGeneratedSlips(slips, cycleLabel)
            _uiState.update { it.copy(savedSlipKeys = it.savedSlipKeys + keys) }
            _snackbarMessages.tryEmit("Os 3 boletins de Futebol foram registados no histórico.")
        }
    }

    fun saveBasketballSlipToHistory(slip: BasketballSlip) {
        val cycleLabel = "BASKET • ${_uiState.value.cycleInfo.startDateIso}"
        val key = "${slip.type.code}_${slip.isFullLeverageVariant}"
        viewModelScope.launch {
            historyRepository.saveBasketballSlip(slip, cycleLabel)
            _uiState.update { it.copy(savedBasketballSlipKeys = it.savedBasketballSlipKeys + key) }
            _snackbarMessages.tryEmit("${slip.title} guardado no histórico Room.")
        }
    }

    fun saveAllActiveBasketballSlips() {
        val success = _uiState.value.basketballState as? BasketballUiState.Success ?: return
        val bundle = success.bundle
        val activeSlip3 = if (_uiState.value.useFullLeverageSlip3) bundle.slip3Full else bundle.slip3Base
        val slips = listOf(bundle.slip1, bundle.slip2, activeSlip3)
        val cycleLabel = "BASKET • ${bundle.cycleInfo.startDateIso}"
        val keys = slips.map { "${it.type.code}_${it.isFullLeverageVariant}" }.toSet()

        viewModelScope.launch {
            historyRepository.saveBasketballSlips(slips, cycleLabel)
            _uiState.update { it.copy(savedBasketballSlipKeys = it.savedBasketballSlipKeys + keys) }
            _snackbarMessages.tryEmit("Os 3 boletins de Basquetebol foram registados no histórico.")
        }
    }

    fun saveTennisSlipToHistory(slip: TennisSlip) {
        val cycleLabel = "TÉNIS • ${_uiState.value.cycleInfo.startDateIso}"
        val key = "${slip.type.code}_${slip.isFullLeverageVariant}"
        viewModelScope.launch {
            historyRepository.saveTennisSlip(slip, cycleLabel)
            _uiState.update { it.copy(savedTennisSlipKeys = it.savedTennisSlipKeys + key) }
            _snackbarMessages.tryEmit("${slip.title} guardado no histórico Room.")
        }
    }

    fun saveAllActiveTennisSlips() {
        val success = _uiState.value.tennisState as? TennisUiState.Success ?: return
        val bundle = success.bundle
        val activeSlip3 = if (_uiState.value.useFullLeverageSlip3) bundle.slip3Full else bundle.slip3Base
        val slips = listOf(bundle.slip1, bundle.slip2, activeSlip3)
        val cycleLabel = "TÉNIS • ${bundle.cycleInfo.startDateIso}"
        val keys = slips.map { "${it.type.code}_${it.isFullLeverageVariant}" }.toSet()

        viewModelScope.launch {
            historyRepository.saveTennisSlips(slips, cycleLabel)
            _uiState.update { it.copy(savedTennisSlipKeys = it.savedTennisSlipKeys + keys) }
            _snackbarMessages.tryEmit("Os 3 boletins de Ténis foram registados no histórico.")
        }
    }

    fun markSlipOutcome(slip: BetSlipEntity, status: BetStatus) {
        viewModelScope.launch {
            historyRepository.updateOutcome(slip, status)
            _snackbarMessages.tryEmit("Estado atualizado para ${status.label}.")
        }
    }

    fun deleteSavedSlip(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteSlip(id)
            _snackbarMessages.tryEmit("Boletim removido do histórico.")
        }
    }

    class Factory(
        private val geminiRepository: GeminiRepository,
        private val basketballRepository: BasketballRepository = BasketballRepository(),
        private val tennisRepository: TennisRepository = TennisRepository(),
        private val historyRepository: BetHistoryRepository,
        private val cacheStore: AnalysisCacheStore? = null,
        private val radarNotifier: RadarAlertNotifier? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BetViewModel(
                geminiRepository = geminiRepository,
                basketballRepository = basketballRepository,
                tennisRepository = tennisRepository,
                historyRepository = historyRepository,
                cacheStore = cacheStore,
                radarNotifier = radarNotifier
            ) as T
        }
    }
}
