package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.data.AnalysisCacheStore
import com.example.data.BasketballRepository
import com.example.data.BetDatabase
import com.example.data.BetHistoryRepository
import com.example.data.FirebaseCommunityRepository
import com.example.data.GeminiRepository
import com.example.data.RadarAlertNotifier
import com.example.data.TennisRepository
import com.example.data.authStateFlow
import com.example.data.signOutGoogle
import com.example.quant.SportMode
import com.example.ui.AppLanguage
import com.example.ui.BetViewModel
import com.example.ui.CommunityViewModel
import com.example.ui.LocalAppStrings
import com.example.ui.MainScreen
import com.example.ui.components.AuthSignInScreen
import com.example.ui.stringsFor
import com.example.ui.theme.BetQuantTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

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
        val betViewModelFactory = BetViewModel.Factory(
            geminiRepository = geminiRepository,
            basketballRepository = basketballRepository,
            tennisRepository = tennisRepository,
            historyRepository = historyRepository,
            cacheStore = cacheStore,
            radarNotifier = radarNotifier
        )

        setContent {
            BetQuantTheme {
                BetQuantAppRoot(
                    betViewModelFactory = betViewModelFactory,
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

@Composable
private fun BetQuantAppRoot(
    betViewModelFactory: BetViewModel.Factory,
    pendingAlertDeepLink: Pair<SportMode, String>?,
    onConsumeAlertDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(LANG_PREFS_NAME, Context.MODE_PRIVATE)
    }
    var language by remember {
        mutableStateOf(AppLanguage.fromCode(prefs.getString(KEY_LANG, "pt")))
    }
    val toggleLanguage: () -> Unit = {
        val next = if (language == AppLanguage.PT) AppLanguage.EN else AppLanguage.PT
        prefs.edit().putString(KEY_LANG, next.code).apply()
        language = next
    }
    val appStrings = remember(language) { stringsFor(language) }

    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    CompositionLocalProvider(LocalAppStrings provides appStrings) {
        val user = currentUser
        if (user == null) {
            // Unauthenticated session: render Google Sign-In UI only.
            // Feature screens and Firestore ViewModels are NOT composed until signed in.
            AuthSignInScreen(
                language = language,
                onToggleLanguage = toggleLanguage,
                onAuthSuccess = { /* authStateFlow emits updated FirebaseUser automatically */ }
            )
        } else {
            val uid = user.uid
            // Key composition AND CommunityViewModel by uid so sign-out / account switches
            // dispose all previous Firestore listeners cleanly.
            key(uid) {
                val betViewModel: BetViewModel = viewModel(factory = betViewModelFactory)
                val communityViewModel: CommunityViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(databaseId)
                            CommunityViewModel(
                                repository = FirebaseCommunityRepository(db),
                                currentUserId = uid
                            )
                        }
                    }
                )
                MainScreen(
                    viewModel = betViewModel,
                    communityViewModel = communityViewModel,
                    language = language,
                    onToggleLanguage = toggleLanguage,
                    onSignOut = {
                        signOutGoogle(
                            credentialManager = credentialManager,
                            scope = scope
                        )
                    },
                    pendingAlertDeepLink = pendingAlertDeepLink,
                    onConsumeAlertDeepLink = onConsumeAlertDeepLink
                )
            }
        }
    }
}

private const val LANG_PREFS_NAME = "betquant_lang_prefs"
private const val KEY_LANG = "app_lang"
