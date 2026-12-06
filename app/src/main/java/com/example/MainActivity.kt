package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.firebase.configureAppCheck
import com.example.ui.AriaViewModel
import com.example.ui.components.AriaPopupOverlay
import com.example.ui.screens.AriaStandbyScreen
import com.example.ui.theme.AriaAssistantTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AriaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModel work
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        if (intent?.action == Intent.ACTION_ASSIST) {
            viewModel.onAssistIntentLaunched()
        }

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AriaAssistantTheme(darkTheme = true) {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    val context = LocalContext.current
                    val lifecycleOwner = LocalLifecycleOwner.current

                    val micPermissionLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestPermission()
                    ) { granted ->
                        viewModel.onMicPermissionUpdated(granted)
                    }

                    LaunchedEffect(Unit) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        viewModel.onMicPermissionUpdated(granted)
                        if (!granted) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }

                    DisposableEffect(lifecycleOwner) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_RESUME -> {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    viewModel.onMicPermissionUpdated(granted)
                                    viewModel.resumeStandbyWakeIfNeeded()
                                }
                                Lifecycle.Event.ON_PAUSE -> {
                                    viewModel.pauseSpeechOnBackground()
                                }
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        AriaStandbyScreen(
                            uiState = uiState,
                            onRequestMicPermission = {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onToggleWakeListening = { enabled ->
                                viewModel.setWakeListeningEnabled(enabled)
                            },
                            onSimulateWakePhrase = {
                                viewModel.simulateWakePhrase()
                            },
                            onStartCommandMic = {
                                viewModel.startActiveCommandListening()
                            },
                            onToggleTts = {
                                viewModel.toggleTts()
                            },
                            onDraftChange = { draft ->
                                viewModel.onDraftInputChanged(draft)
                            },
                            onSubmitText = {
                                viewModel.submitTextInput()
                            },
                            onQuickQuestion = { question ->
                                viewModel.askQuickQuestion(question)
                            },
                            onOpenHistoryTurn = { turn ->
                                viewModel.openHistoryTurn(turn)
                            },
                            onClearHistory = {
                                viewModel.clearHistory()
                            }
                        )

                        AriaPopupOverlay(
                            uiState = uiState,
                            onDismiss = { viewModel.dismissPopup() },
                            onMicClick = {
                                if (uiState.hasMicPermission) {
                                    viewModel.startActiveCommandListening()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onToggleTts = { viewModel.toggleTts() },
                            onSubmitQuery = { query -> viewModel.submitTextInput(query) },
                            onQuickQuestion = { question -> viewModel.askQuickQuestion(question) }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_ASSIST) {
            viewModel.onAssistIntentLaunched()
        }
    }
}
