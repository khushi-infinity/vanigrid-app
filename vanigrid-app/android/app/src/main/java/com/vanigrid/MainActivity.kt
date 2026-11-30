package com.vanigrid

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.vanigrid.data.UserPreferencesRepository
import com.vanigrid.domain.VoiceLanguage
import com.vanigrid.network.VaniGridApiClient
import com.vanigrid.speech.AndroidSpeechRecognitionProvider
import com.vanigrid.ui.VaniGridViewModel
import com.vanigrid.ui.home.HomeScreen
import com.vanigrid.ui.memories.MemoriesScreen
import com.vanigrid.ui.reminders.RemindersScreen
import com.vanigrid.ui.settings.LanguageSettingsScreen
import com.vanigrid.ui.theme.VaniGridTheme
import com.vanigrid.ui.voice.VoiceScreen
import com.vanigrid.utils.WearSpeechSpeaker

private object Routes {
    const val HOME = "home"
    const val VOICE = "voice"
    const val REMINDERS = "reminders"
    const val MEMORIES = "memories"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: VaniGridViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val apiClient = VaniGridApiClient(baseUrl = BuildConfig.API_BASE_URL)
        val prefs = UserPreferencesRepository(applicationContext)
        val speechProvider = AndroidSpeechRecognitionProvider(applicationContext)
        val speaker = WearSpeechSpeaker(applicationContext)

        viewModel = VaniGridViewModel(
            api = apiClient,
            preferences = prefs,
            speechProvider = speechProvider,
            speechSpeaker = speaker,
        )

        val initialGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.updateMicPermission(initialGranted)

        setContent {
            VaniGridWearApp(viewModel = viewModel)
        }
    }

    override fun onStop() {
        super.onStop()
        if (::viewModel.isInitialized) {
            viewModel.onWatchPaused()
        }
    }
}

@Composable
private fun VaniGridWearApp(viewModel: VaniGridViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val navController = rememberSwipeDismissableNavController()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.updateMicPermission(granted)
        if (granted) {
            viewModel.startVoiceListening()
        }
    }

    VaniGridTheme {
        AppScaffold {
            SwipeDismissableNavHost(
                navController = navController,
                startDestination = Routes.HOME,
            ) {
                composable(Routes.HOME) {
                    LaunchedEffect(Unit) {
                        viewModel.refreshAll()
                    }
                    HomeScreen(
                        uiState = uiState,
                        onMicClick = {
                            navController.navigate(Routes.VOICE)
                            if (uiState.hasMicPermission) {
                                viewModel.startVoiceListening()
                            }
                        },
                        onOpenReminders = { navController.navigate(Routes.REMINDERS) },
                        onOpenMemories = { navController.navigate(Routes.MEMORIES) },
                        onOpenLanguage = { navController.navigate(Routes.SETTINGS) },
                    )
                }

                composable(Routes.VOICE) {
                    VoiceScreen(
                        uiState = uiState,
                        onRequestMicPermission = {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onStartListening = { viewModel.startVoiceListening() },
                        onStopListening = { viewModel.stopListeningAndRecognize() },
                        onCancel = {
                            viewModel.cancelVoiceSession()
                            navController.popBackStack()
                        },
                        onStopSpeaking = { viewModel.stopSpeaking() },
                        onFallbackToEnglish = {
                            viewModel.selectLanguage(VoiceLanguage.ENGLISH)
                        },
                        onRunDevFixture = { sample -> viewModel.runDevelopmentFixture(sample) },
                    )
                }

                composable(Routes.REMINDERS) {
                    RemindersScreen(
                        reminders = uiState.reminders,
                        onMarkCompleted = { id -> viewModel.markReminderCompleted(id) },
                        onDelete = { id -> viewModel.deleteReminder(id) },
                    )
                }

                composable(Routes.MEMORIES) {
                    MemoriesScreen(
                        memories = uiState.memories,
                        onAskByVoice = {
                            navController.navigate(Routes.VOICE)
                            if (uiState.hasMicPermission) {
                                viewModel.startVoiceListening()
                            }
                        },
                        onDelete = { id -> viewModel.deleteMemory(id) },
                    )
                }

                composable(Routes.SETTINGS) {
                    LanguageSettingsScreen(
                        selectedLanguage = uiState.selectedLanguage,
                        languageNotice = uiState.languageNotice,
                        onSelectLanguage = { lang ->
                            viewModel.selectLanguage(lang)
                            navController.popBackStack()
                        },
                    )
                }
            }
        }
    }
}
