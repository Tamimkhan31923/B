package com.example.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.ViewportScale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebRequestError

data class EngineRuntimeState(
    val isReady: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val currentUrl: String = WHATSAPP_WEB_URL,
    val pageTitle: String = "WhatsApp Web",
    val canGoBack: Boolean = false,
    val isDesktopMode: Boolean = true,
    val activeCallMediaGranted: Boolean = false,
    val cameraGranted: Boolean = false,
    val micGranted: Boolean = false,
    val preferFrontCamera: Boolean = true,
    val lastError: String? = null
) {
    companion object {
        const val WHATSAPP_WEB_URL = "https://web.whatsapp.com/"
    }
}

private object GeckoRuntimeSingleton {
    @Volatile
    private var runtime: GeckoRuntime? = null

    fun getOrCreate(context: Context, initialScale: ViewportScale): GeckoRuntime {
        return runtime ?: synchronized(this) {
            runtime ?: run {
                val baseDensity = context.resources.displayMetrics.density
                val settings = GeckoRuntimeSettings.Builder()
                    .javaScriptEnabled(true)
                    .automaticFontSizeAdjustment(false)
                    .fontSizeFactor(initialScale.fontFactor)
                    .displayDensityOverride(baseDensity * initialScale.densityMultiplier)
                    .consoleOutput(false)
                    .build()
                GeckoRuntime.create(context.applicationContext, settings).also {
                    runtime = it
                }
            }
        }
    }
}

class GeckoCompanionManager(
    private val appContext: Context,
    private val audioRouteController: AudioRouteController
) {
    companion object {
        private const val TAG = "PrimeWaGecko"
        const val DESKTOP_FIREFOX_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:143.0) Gecko/20100101 Firefox/143.0"
    }

    private val _state = MutableStateFlow(
        EngineRuntimeState(
            cameraGranted = hasPermission(Manifest.permission.CAMERA),
            micGranted = hasPermission(Manifest.permission.RECORD_AUDIO)
        )
    )
    val state: StateFlow<EngineRuntimeState> = _state.asStateFlow()

    private var runtime: GeckoRuntime? = null
    private var session: GeckoSession? = null

    private var onRequestAndroidPermissions: ((Array<String>, (Boolean) -> Unit) -> Unit)? = null
    private var onRequestFilePicker: ((Array<String>?, Boolean, (List<Uri>) -> Unit) -> Unit)? = null
    private var onOpenExternalUrl: ((String) -> Unit)? = null
    private var currentSpeakerphonePreference: Boolean = true

    fun bindHostCallbacks(
        permissionRequester: (Array<String>, (Boolean) -> Unit) -> Unit,
        filePickerRequester: (Array<String>?, Boolean, (List<Uri>) -> Unit) -> Unit,
        externalUrlOpener: (String) -> Unit
    ) {
        onRequestAndroidPermissions = permissionRequester
        onRequestFilePicker = filePickerRequester
        onOpenExternalUrl = externalUrlOpener
    }

    fun refreshPermissionFlags() {
        _state.update {
            it.copy(
                cameraGranted = hasPermission(Manifest.permission.CAMERA),
                micGranted = hasPermission(Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    fun ensureSession(initialScale: ViewportScale): GeckoSession {
        session?.let { return it }

        val geckoRuntime = GeckoRuntimeSingleton.getOrCreate(appContext, initialScale)
        runtime = geckoRuntime

        val sessionSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .allowJavascript(true)
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP)
            .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_DESKTOP)
            .userAgentOverride(DESKTOP_FIREFOX_UA)
            .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
            .build()

        val newSession = GeckoSession(sessionSettings).apply {
            progressDelegate = createProgressDelegate()
            navigationDelegate = createNavigationDelegate()
            contentDelegate = createContentDelegate()
            permissionDelegate = createPermissionDelegate()
            promptDelegate = createPromptDelegate()
        }

        newSession.open(geckoRuntime)
        newSession.loadUri(EngineRuntimeState.WHATSAPP_WEB_URL)
        session = newSession
        _state.update { it.copy(isReady = true, lastError = null) }
        return newSession
    }

    fun getCurrentSession(): GeckoSession? = session

    fun applyViewportScale(scale: ViewportScale) {
        runtime?.settings?.fontSizeFactor = scale.fontFactor
    }

    fun setSpeakerphone(enabled: Boolean) {
        currentSpeakerphonePreference = enabled
        if (_state.value.activeCallMediaGranted) {
            audioRouteController.applyCallAudioRoute(speakerphoneOn = enabled, inCallMode = true)
        }
    }

    fun togglePreferredCamera() {
        _state.update { it.copy(preferFrontCamera = !it.preferFrontCamera) }
    }

    fun toggleDesktopMode() {
        val nextDesktop = !_state.value.isDesktopMode
        session?.settings?.apply {
            userAgentMode = if (nextDesktop) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            viewportMode = if (nextDesktop) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }
            userAgentOverride = if (nextDesktop) DESKTOP_FIREFOX_UA else null
        }
        _state.update { it.copy(isDesktopMode = nextDesktop) }
        session?.reload()
    }

    fun reloadWhatsApp() {
        _state.update { it.copy(lastError = null) }
        val activeSession = session ?: return
        if (_state.value.currentUrl.contains("whatsapp.com", ignoreCase = true)) {
            activeSession.reload()
        } else {
            activeSession.loadUri(EngineRuntimeState.WHATSAPP_WEB_URL)
        }
    }

    fun goBack(): Boolean {
        val activeSession = session ?: return false
        return if (_state.value.canGoBack) {
            activeSession.goBack()
            true
        } else {
            false
        }
    }

    fun clearSessionAndRelink() {
        val activeRuntime = runtime ?: return
        audioRouteController.releaseAudioRoute()
        _state.update { it.copy(activeCallMediaGranted = false, lastError = null) }
        activeRuntime.storageController.clearData(StorageController.ClearFlags.ALL)
            .accept(
                {
                    session?.loadUri(EngineRuntimeState.WHATSAPP_WEB_URL)
                },
                { err ->
                    Log.w(TAG, "Failed clearing storage", err)
                    session?.loadUri(EngineRuntimeState.WHATSAPP_WEB_URL)
                }
            )
    }

    fun releaseCallAudioIfNeeded() {
        audioRouteController.releaseAudioRoute()
        _state.update { it.copy(activeCallMediaGranted = false) }
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(appContext, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun createProgressDelegate() = object : GeckoSession.ProgressDelegate {
        override fun onPageStart(session: GeckoSession, url: String) {
            _state.update {
                it.copy(
                    isLoading = true,
                    currentUrl = url,
                    lastError = null
                )
            }
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            _state.update { it.copy(isLoading = false, progress = if (success) 100 else it.progress) }
        }

        override fun onProgressChange(session: GeckoSession, progress: Int) {
            _state.update { it.copy(progress = progress, isLoading = progress in 1..99) }
        }
    }

    private fun createNavigationDelegate() = object : GeckoSession.NavigationDelegate {
        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            _state.update { it.copy(canGoBack = canGoBack) }
        }

        override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
            hasUserGesture: Boolean
        ) {
            if (!url.isNullOrBlank()) {
                _state.update { it.copy(currentUrl = url) }
            }
        }

        override fun onLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest
        ): GeckoResult<AllowOrDeny>? {
            val uri = request.uri
            val isInternalWhatsApp = uri.contains("whatsapp.com", ignoreCase = true) ||
                uri.contains("whatsapp.net", ignoreCase = true) ||
                uri.startsWith("about:") ||
                uri.startsWith("blob:") ||
                uri.startsWith("data:")

            if (isInternalWhatsApp && request.target != GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
            if (!isInternalWhatsApp && request.hasUserGesture) {
                onOpenExternalUrl?.invoke(uri)
                return GeckoResult.fromValue(AllowOrDeny.DENY)
            }
            return GeckoResult.fromValue(AllowOrDeny.ALLOW)
        }

        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
            if (!uri.contains("whatsapp.com", ignoreCase = true)) {
                onOpenExternalUrl?.invoke(uri)
            } else {
                session.loadUri(uri)
            }
            return null
        }

        override fun onLoadError(
            session: GeckoSession,
            uri: String?,
            error: WebRequestError
        ): GeckoResult<String>? {
            _state.update {
                it.copy(
                    isLoading = false,
                    lastError = "Unable to reach WhatsApp Web (${error.code}). Check your internet connection and tap Reload."
                )
            }
            return null
        }
    }

    private fun createContentDelegate() = object : GeckoSession.ContentDelegate {
        override fun onTitleChange(session: GeckoSession, title: String?) {
            if (!title.isNullOrBlank()) {
                _state.update { it.copy(pageTitle = title) }
            }
        }
    }

    private fun createPermissionDelegate() = object : GeckoSession.PermissionDelegate {
        override fun onAndroidPermissionsRequest(
            session: GeckoSession,
            permissions: Array<out String>?,
            callback: GeckoSession.PermissionDelegate.Callback
        ) {
            val list = permissions?.map { it }?.toTypedArray() ?: emptyArray()
            if (list.isEmpty()) {
                callback.grant()
                return
            }
            val requester = onRequestAndroidPermissions
            if (requester == null) {
                callback.reject()
                return
            }
            requester(list) { granted ->
                refreshPermissionFlags()
                if (granted) callback.grant() else callback.reject()
            }
        }

        override fun onMediaPermissionRequest(
            session: GeckoSession,
            uri: String,
            video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
            audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
            callback: GeckoSession.PermissionDelegate.MediaCallback
        ) {
            val missing = buildList {
                if (!video.isNullOrEmpty() && !hasPermission(Manifest.permission.CAMERA)) {
                    add(Manifest.permission.CAMERA)
                }
                if (!audio.isNullOrEmpty() && !hasPermission(Manifest.permission.RECORD_AUDIO)) {
                    add(Manifest.permission.RECORD_AUDIO)
                }
            }

            fun grantSelectedSources() {
                val preferFront = _state.value.preferFrontCamera
                val chosenVideo = video?.let { sources ->
                    sources.firstOrNull { src ->
                        val name = src.name ?: ""
                        if (preferFront) {
                            name.contains("front", ignoreCase = true) ||
                                name.contains("facing 1", ignoreCase = true)
                        } else {
                            name.contains("back", ignoreCase = true) ||
                                name.contains("facing 0", ignoreCase = true)
                        }
                    } ?: sources.firstOrNull()
                }
                val chosenAudio = audio?.firstOrNull()
                if (chosenVideo != null || chosenAudio != null) {
                    _state.update { it.copy(activeCallMediaGranted = true) }
                    audioRouteController.applyCallAudioRoute(
                        speakerphoneOn = currentSpeakerphonePreference,
                        inCallMode = true
                    )
                    callback.grant(chosenVideo, chosenAudio)
                } else {
                    callback.reject()
                }
            }

            if (missing.isEmpty()) {
                grantSelectedSources()
            } else {
                val requester = onRequestAndroidPermissions
                if (requester == null) {
                    callback.reject()
                } else {
                    requester(missing.toTypedArray()) { granted ->
                        refreshPermissionFlags()
                        if (granted) grantSelectedSources() else callback.reject()
                    }
                }
            }
        }

        override fun onContentPermissionRequest(
            session: GeckoSession,
            perm: GeckoSession.PermissionDelegate.ContentPermission
        ): GeckoResult<Int>? {
            val isWhatsApp = perm.uri.contains("whatsapp.com", ignoreCase = true)
            return when (perm.permission) {
                GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION,
                GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE,
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> {
                    if (isWhatsApp) {
                        GeckoResult.fromValue(
                            GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                        )
                    } else {
                        GeckoResult.fromValue(
                            GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                        )
                    }
                }
                else -> super.onContentPermissionRequest(session, perm)
            }
        }
    }

    private fun createPromptDelegate() = object : GeckoSession.PromptDelegate {
        override fun onFilePrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.FilePrompt
        ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
            val picker = onRequestFilePicker ?: return super.onFilePrompt(session, prompt)
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            val allowMultiple =
                prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
            picker(prompt.mimeTypes, allowMultiple) { uris ->
                if (uris.isNotEmpty()) {
                    result.complete(prompt.confirm(appContext, uris.toTypedArray()))
                } else {
                    result.complete(prompt.dismiss())
                }
            }
            return result
        }
    }
}
