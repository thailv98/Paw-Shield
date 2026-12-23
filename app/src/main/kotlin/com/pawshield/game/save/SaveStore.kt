package com.pawshield.game.save

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.pawshield.core.economy.Economy
import com.pawshield.core.economy.SaveCodec
import com.pawshield.core.economy.SaveData
import com.pawshield.core.economy.Transaction
import java.io.IOException
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Keeps the player's [SaveData] on the device. Every change is one atomic read-change-write, so a
 * reward is stored together with what it pays for, or not at all. Create only one per process.
 */
class SaveStore(context: Context, private val economy: Economy) {
    /** Independent of any screen, so that leaving right after a win does not lose it. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The name dates from when only stars were saved, and keeps those saves. */
    private val store = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
    ) { context.preferencesDataStoreFile("progress") }

    val save: Flow<SaveData> = store.data
        .catch { error ->
            if (error !is IOException) throw error
            Log.w(TAG, "Could not read the save", error)
            emit(emptyPreferences())
        }
        .map(::decode)
        .distinctUntilChanged()

    /** Applies a change from [Economy]; completes with its result, or null when it could not be saved. */
    fun <T> change(transaction: (SaveData) -> Transaction<T>): Deferred<T?> = scope.async {
        var result: T? = null
        try {
            store.edit { preferences ->
                val (save, outcome) = transaction(decode(preferences))
                write(preferences, save)
                result = outcome
            }
        } catch (error: IOException) {
            Log.w(TAG, "Could not save", error)
            result = null
        }
        result
    }

    private fun decode(preferences: Preferences) =
        SaveCodec.decode(preferences.asMap().mapKeys { it.key.name }, economy)

    private fun write(preferences: MutablePreferences, save: SaveData) {
        val entries = SaveCodec.encode(save)
        preferences.asMap().keys.filter { it.name !in entries }.forEach { preferences -= it }
        for ((name, value) in entries) {
            when (value) {
                is Int -> preferences[intPreferencesKey(name)] = value
                is Long -> preferences[longPreferencesKey(name)] = value
                is String -> preferences[stringPreferencesKey(name)] = value
                else -> error("Cannot store $name")
            }
        }
    }

    private companion object {
        const val TAG = "SaveStore"
    }
}

/** Days are counted in the local time zone, so that a new day starts at midnight where the player is. */
object Days {
    fun today(): Long {
        val calendar = Calendar.getInstance()
        val local = calendar.timeInMillis + calendar.get(Calendar.ZONE_OFFSET) + calendar.get(Calendar.DST_OFFSET)
        return Math.floorDiv(local, 86_400_000L)
    }
}
