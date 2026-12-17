package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.companionDataStore: DataStore<Preferences> by preferencesDataStore(name = "primewa_companion_prefs")

enum class ViewportScale(val label: String, val fontFactor: Float, val densityMultiplier: Float) {
    COMPACT_65("65%", 0.85f, 0.70f),
    BALANCED_80("80%", 0.95f, 0.85f),
    STANDARD_100("100%", 1.0f, 1.0f);

    fun next(): ViewportScale {
        val entries = entries
        return entries[(ordinal + 1) % entries.size]
    }
}

data class CompanionPreferencesState(
    val scale: ViewportScale = ViewportScale.BALANCED_80,
    val speakerphoneEnabled: Boolean = true,
    val keepScreenOn: Boolean = true,
    val darkTheme: Boolean = true,
    val hasLaunchedOnce: Boolean = false
)

class CompanionPreferencesRepository(private val context: Context) {

    private object Keys {
        val SCALE = stringPreferencesKey("viewport_scale")
        val SPEAKERPHONE = booleanPreferencesKey("speakerphone_enabled")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val HAS_LAUNCHED_ONCE = booleanPreferencesKey("has_launched_once")
    }

    val preferencesFlow: Flow<CompanionPreferencesState> = context.companionDataStore.data.map { prefs ->
        val scaleName = prefs[Keys.SCALE]
        val scale = ViewportScale.entries.firstOrNull { it.name == scaleName } ?: ViewportScale.BALANCED_80
        CompanionPreferencesState(
            scale = scale,
            speakerphoneEnabled = prefs[Keys.SPEAKERPHONE] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            hasLaunchedOnce = prefs[Keys.HAS_LAUNCHED_ONCE] ?: false
        )
    }

    suspend fun setViewportScale(scale: ViewportScale) {
        context.companionDataStore.edit { it[Keys.SCALE] = scale.name }
    }

    suspend fun setSpeakerphoneEnabled(enabled: Boolean) {
        context.companionDataStore.edit { it[Keys.SPEAKERPHONE] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.companionDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.companionDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun markLaunchedOnce() {
        context.companionDataStore.edit { it[Keys.HAS_LAUNCHED_ONCE] = true }
    }
}
