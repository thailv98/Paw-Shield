package com.pawshield.game.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class Settings(
    val musicVolume: Float = 0.6f,
    val soundVolume: Float = 0.9f,
    /** Silences everything but remembers the volumes. */
    val muted: Boolean = false,
    val vibration: Boolean = true,
    /** No shaking or flashing screen, and simpler transitions. */
    val reduceMotion: Boolean = false,
)

/** Remembers the player's settings. Create only one per process. */
class SettingsStore(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val store = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
    ) { context.preferencesDataStoreFile("settings") }

    val settings: Flow<Settings> = store.data
        .catch { error ->
            if (error !is IOException) throw error
            Log.w(TAG, "Could not read settings", error)
            emit(emptyPreferences())
        }
        .map(::read)

    fun update(change: (Settings) -> Settings): Job = scope.launch {
        try {
            store.edit { preferences ->
                val new = change(read(preferences))
                preferences[MUSIC] = new.musicVolume
                preferences[SOUND] = new.soundVolume
                preferences[MUTED] = new.muted
                preferences[VIBRATION] = new.vibration
                preferences[REDUCE_MOTION] = new.reduceMotion
            }
        } catch (error: IOException) {
            Log.w(TAG, "Could not save settings", error)
        }
    }

    private fun read(preferences: Preferences) = Settings().let { default ->
        Settings(
            musicVolume = preferences[MUSIC] ?: default.musicVolume,
            soundVolume = preferences[SOUND] ?: default.soundVolume,
            muted = preferences[MUTED] ?: default.muted,
            vibration = preferences[VIBRATION] ?: default.vibration,
            reduceMotion = preferences[REDUCE_MOTION] ?: default.reduceMotion,
        )
    }

    private companion object {
        const val TAG = "SettingsStore"
        val MUSIC = floatPreferencesKey("music_volume")
        val SOUND = floatPreferencesKey("sound_volume")
        val MUTED = booleanPreferencesKey("muted")
        val VIBRATION = booleanPreferencesKey("vibration")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
    }
}
