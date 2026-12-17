package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CompanionPreferencesRepository
import com.example.data.CompanionPreferencesState
import com.example.data.ViewportScale
import com.example.engine.AudioRouteController
import com.example.engine.EngineRuntimeState
import com.example.engine.GeckoCompanionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoSession

data class PrimeWaUiState(
    val preferences: CompanionPreferencesState = CompanionPreferencesState(),
    val engine: EngineRuntimeState = EngineRuntimeState(),
    val showPreFlight: Boolean = true,
    val isToolbarExpanded: Boolean = true,
    val isSettingsOpen: Boolean = false,
    val showResetConfirmation: Boolean = false,
    val sessionInitialized: Boolean = false
)

class CompanionViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = CompanionPreferencesRepository(application)
    private val audioController = AudioRouteController(application)
    private val geckoManager = GeckoCompanionManager(application, audioController)

    private val localUiFlags = MutableStateFlow(LocalFlags())

    private data class LocalFlags(
        val dismissedPreFlightThisRun: Boolean = false,
        val isToolbarExpanded: Boolean = true,
        val isSettingsOpen: Boolean = false,
        val showResetConfirmation: Boolean = false,
        val sessionInitialized: Boolean = false
    )

    val uiState: StateFlow<PrimeWaUiState> = combine(
        prefsRepo.preferencesFlow,
        geckoManager.state,
        localUiFlags
    ) { prefs, engine, flags ->
        geckoManager.setSpeakerphone(prefs.speakerphoneEnabled)
        PrimeWaUiState(
            preferences = prefs,
            engine = engine,
            showPreFlight = !prefs.hasLaunchedOnce && !flags.dismissedPreFlightThisRun,
            isToolbarExpanded = flags.isToolbarExpanded,
            isSettingsOpen = flags.isSettingsOpen,
            showResetConfirmation = flags.showResetConfirmation,
            sessionInitialized = flags.sessionInitialized
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PrimeWaUiState()
    )

    fun bindHostCallbacks(
        permissionRequester: (Array<String>, (Boolean) -> Unit) -> Unit,
        filePickerRequester: (Array<String>?, Boolean, (List<Uri>) -> Unit) -> Unit,
        externalUrlOpener: (String) -> Unit
    ) {
        geckoManager.bindHostCallbacks(
            permissionRequester = permissionRequester,
            filePickerRequester = filePickerRequester,
            externalUrlOpener = externalUrlOpener
        )
    }

    fun getOrCreateSession(): GeckoSession {
        val scale = uiState.value.preferences.scale
        val session = geckoManager.ensureSession(scale)
        localUiFlags.update { it.copy(sessionInitialized = true) }
        return session
    }

    fun refreshPermissions() {
        geckoManager.refreshPermissionFlags()
    }

    fun launchCompanion() {
        localUiFlags.update { it.copy(dismissedPreFlightThisRun = true) }
        viewModelScope.launch {
            prefsRepo.markLaunchedOnce()
        }
    }

    fun toggleToolbarExpanded() {
        localUiFlags.update { it.copy(isToolbarExpanded = !it.isToolbarExpanded) }
    }

    fun openSettings() {
        localUiFlags.update { it.copy(isSettingsOpen = true) }
    }

    fun closeSettings() {
        localUiFlags.update {
            it.copy(isSettingsOpen = false, showResetConfirmation = false)
        }
    }

    fun requestResetConfirmation() {
        localUiFlags.update { it.copy(showResetConfirmation = true) }
    }

    fun dismissResetConfirmation() {
        localUiFlags.update { it.copy(showResetConfirmation = false) }
    }

    fun confirmResetSession() {
        localUiFlags.update {
            it.copy(showResetConfirmation = false, isSettingsOpen = false)
        }
        geckoManager.clearSessionAndRelink()
    }

    fun cycleViewportScale() {
        val next = uiState.value.preferences.scale.next()
        setViewportScale(next)
    }

    fun setViewportScale(scale: ViewportScale) {
        geckoManager.applyViewportScale(scale)
        viewModelScope.launch {
            prefsRepo.setViewportScale(scale)
        }
    }

    fun toggleSpeakerphone() {
        val next = !uiState.value.preferences.speakerphoneEnabled
        geckoManager.setSpeakerphone(next)
        viewModelScope.launch {
            prefsRepo.setSpeakerphoneEnabled(next)
        }
    }

    fun toggleKeepScreenOn() {
        val next = !uiState.value.preferences.keepScreenOn
        viewModelScope.launch {
            prefsRepo.setKeepScreenOn(next)
        }
    }

    fun toggleDarkTheme() {
        val next = !uiState.value.preferences.darkTheme
        viewModelScope.launch {
            prefsRepo.setDarkTheme(next)
        }
    }

    fun togglePreferredCamera() {
        geckoManager.togglePreferredCamera()
    }

    fun toggleDesktopMode() {
        geckoManager.toggleDesktopMode()
    }

    fun reloadWhatsApp() {
        geckoManager.reloadWhatsApp()
    }

    fun releaseCallAudio() {
        geckoManager.releaseCallAudioIfNeeded()
    }

    fun navigateBackInSession(): Boolean {
        return geckoManager.goBack()
    }

    override fun onCleared() {
        geckoManager.releaseCallAudioIfNeeded()
        super.onCleared()
    }
}
