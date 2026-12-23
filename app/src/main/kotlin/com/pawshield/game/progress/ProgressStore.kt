package com.pawshield.game.progress

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.pawshield.core.game.StarRating
import com.pawshield.core.progress.Progress
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Saves the best star count per level on the device. Create only one per process. */
class ProgressStore(context: Context) {
    /** Independent of any screen, so that leaving right after a win does not lose the result. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val store = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
    ) { context.preferencesDataStoreFile("progress") }

    val progress: Flow<Progress> = store.data
        .catch { error ->
            if (error !is IOException) throw error
            Log.w(TAG, "Could not read progress", error)
            emit(emptyPreferences())
        }
        .map { preferences ->
            Progress(
                preferences.asMap().entries
                    .filter { (key, value) -> key.name.startsWith(STARS_PREFIX) && value is Int }
                    .associate { (key, value) -> key.name.removePrefix(STARS_PREFIX) to value as Int },
            )
        }

    /** Remembers a win. A worse result never replaces a better one. */
    fun recordWin(levelId: String, stars: Int): Job {
        require(stars in 1..StarRating.MAX_STARS)
        return scope.launch {
            try {
                store.edit { preferences ->
                    val key = intPreferencesKey(STARS_PREFIX + levelId)
                    preferences[key] = maxOf(stars, preferences[key] ?: 0)
                }
            } catch (error: IOException) {
                Log.w(TAG, "Could not save progress", error)
            }
        }
    }

    private companion object {
        const val TAG = "ProgressStore"
        const val STARS_PREFIX = "stars/"
    }
}
