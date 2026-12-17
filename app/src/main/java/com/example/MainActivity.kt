package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.CompanionViewModel
import com.example.ui.components.CompanionToolbar
import com.example.ui.components.PreFlightOverlay
import com.example.ui.components.SettingsSheet
import com.example.ui.theme.PrimeWaTheme
import org.mozilla.geckoview.GeckoView

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: CompanionViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.preferences.keepScreenOn) {
                if (uiState.preferences.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            PrimeWaTheme(darkTheme = uiState.preferences.darkTheme) {
                PrimeWaScreen(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun PrimeWaScreen(viewModel: CompanionViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var pendingPermissionCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    var pendingFileCallback by remember { mutableStateOf<((List<Uri>) -> Unit)?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.refreshPermissions()
        val allGranted = results.values.all { it }
        pendingPermissionCallback?.invoke(allGranted)
        pendingPermissionCallback = null
    }

    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        pendingFileCallback?.invoke(listOfNotNull(uri))
        pendingFileCallback = null
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.invoke(uris)
        pendingFileCallback = null
    }

    LaunchedEffect(Unit) {
        viewModel.bindHostCallbacks(
            permissionRequester = { perms, callback ->
                pendingPermissionCallback = callback
                permissionLauncher.launch(perms)
            },
            filePickerRequester = { mimeTypes, allowMultiple, callback ->
                pendingFileCallback = callback
                val types = mimeTypes?.takeIf { it.isNotEmpty() } ?: arrayOf("*/*")
                if (allowMultiple) {
                    multiFileLauncher.launch(types)
                } else {
                    singleFileLauncher.launch(types)
                }
            },
            externalUrlOpener = { url ->
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            }
        )
    }

    BackHandler(enabled = !uiState.showPreFlight && uiState.engine.canGoBack) {
        viewModel.navigateBackInSession()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (uiState.showPreFlight) {
            PreFlightOverlay(
                cameraGranted = uiState.engine.cameraGranted,
                micGranted = uiState.engine.micGranted,
                onGrantPermissionsAndLaunch = {
                    val missing = buildList {
                        if (!uiState.engine.micGranted) add(Manifest.permission.RECORD_AUDIO)
                        if (!uiState.engine.cameraGranted) add(Manifest.permission.CAMERA)
                    }
                    if (missing.isEmpty()) {
                        viewModel.launchCompanion()
                    } else {
                        pendingPermissionCallback = {
                            viewModel.launchCompanion()
                        }
                        permissionLauncher.launch(missing.toTypedArray())
                    }
                },
                onLaunchDirectly = {
                    viewModel.launchCompanion()
                },
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            val session = remember { viewModel.getOrCreateSession() }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding()
            ) {
                CompanionToolbar(
                    isExpanded = uiState.isToolbarExpanded,
                    isLoading = uiState.engine.isLoading,
                    progress = uiState.engine.progress,
                    canGoBack = uiState.engine.canGoBack,
                    activeCallMediaGranted = uiState.engine.activeCallMediaGranted,
                    speakerphoneEnabled = uiState.preferences.speakerphoneEnabled,
                    currentScale = uiState.preferences.scale,
                    onBack = { viewModel.navigateBackInSession() },
                    onToggleSpeaker = { viewModel.toggleSpeakerphone() },
                    onCycleScale = { viewModel.cycleViewportScale() },
                    onReload = { viewModel.reloadWhatsApp() },
                    onOpenSettings = { viewModel.openSettings() },
                    onToggleExpand = { viewModel.toggleToolbarExpanded() }
                )

                uiState.engine.lastError?.let { errorMsg ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { viewModel.reloadWhatsApp() },
                                modifier = Modifier.testTag("error_retry_button")
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AndroidView(
                        factory = { ctx ->
                            GeckoView(ctx).apply {
                                setSession(session)
                            }
                        },
                        update = { geckoView ->
                            if (geckoView.session !== session) {
                                geckoView.setSession(session)
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("geckoview_host")
                    )

                    DisposableEffect(Unit) {
                        onDispose {
                            // Keep session alive across ViewModel scope; Activity release only detaches view
                        }
                    }
                }
            }
        }
    }

    if (uiState.isSettingsOpen) {
        SettingsSheet(
            uiState = uiState,
            onDismiss = { viewModel.closeSettings() },
            onSelectScale = { viewModel.setViewportScale(it) },
            onToggleSpeakerphone = { viewModel.toggleSpeakerphone() },
            onToggleKeepScreenOn = { viewModel.toggleKeepScreenOn() },
            onTogglePreferredCamera = { viewModel.togglePreferredCamera() },
            onToggleDesktopMode = { viewModel.toggleDesktopMode() },
            onToggleDarkTheme = { viewModel.toggleDarkTheme() },
            onRequestPermissions = {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                )
            },
            onReleaseCallAudio = { viewModel.releaseCallAudio() },
            onRequestResetSession = { viewModel.requestResetConfirmation() },
            onConfirmResetSession = { viewModel.confirmResetSession() },
            onDismissResetConfirmation = { viewModel.dismissResetConfirmation() }
        )
    }
}
