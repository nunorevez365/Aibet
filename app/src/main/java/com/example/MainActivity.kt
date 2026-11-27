package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.AnalysisCacheStore
import com.example.data.BasketballRepository
import com.example.data.BetDatabase
import com.example.data.BetHistoryRepository
import com.example.data.GeminiRepository
import com.example.data.RadarAlertNotifier
import com.example.data.TennisRepository
import com.example.quant.SportMode
import com.example.ui.BetViewModel
import com.example.ui.MainScreen
import com.example.ui.theme.BetQuantTheme

class MainActivity : ComponentActivity() {

    private val pendingNotificationTarget = mutableStateOf<Pair<SportMode, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory Firebase App Check wiring with launch intent before UI/ViewModels
        configureAppCheck(this, intent)
        extractNotificationDeepLink(intent)

        // STEP 2: Edge-to-edge dark system bars
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        val database = BetDatabase.getInstance(applicationContext)
        val historyRepository = BetHistoryRepository(database.betSlipDao())
        val cacheStore = AnalysisCacheStore(applicationContext, database.cachedAnalysisDao())
        val radarNotifier = RadarAlertNotifier(applicationContext)
        val geminiRepository = GeminiRepository()
        val basketballRepository = BasketballRepository()
        val tennisRepository = TennisRepository()
        val viewModelFactory = BetViewModel.Factory(
            geminiRepository = geminiRepository,
            basketballRepository = basketballRepository,
            tennisRepository = tennisRepository,
            historyRepository = historyRepository,
            cacheStore = cacheStore,
            radarNotifier = radarNotifier
        )

        setContent {
            BetQuantTheme {
                val betViewModel: BetViewModel = viewModel(factory = viewModelFactory)
                MainScreen(
                    viewModel = betViewModel,
                    pendingAlertDeepLink = pendingNotificationTarget.value,
                    onConsumeAlertDeepLink = { pendingNotificationTarget.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractNotificationDeepLink(intent)
    }

    private fun extractNotificationDeepLink(intent: Intent?) {
        val sportName = intent?.getStringExtra(RadarAlertNotifier.EXTRA_ALERT_SPORT) ?: return
        val matchId = intent.getStringExtra(RadarAlertNotifier.EXTRA_ALERT_MATCH_ID) ?: return
        val sport = runCatching { SportMode.valueOf(sportName) }.getOrNull() ?: return
        pendingNotificationTarget.value = sport to matchId
    }
}
