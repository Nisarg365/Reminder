package com.example.beeper

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.beeperDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulse_five_preferences",
)

data class BeeperSettings(
    val intervalSeconds: Int = DEFAULT_INTERVAL_SECONDS,
    val beepTone: BeepTone = BeepTone.CLASSIC_BEEP,
    val volume: Float = 0.85f,
    val vibrateEnabled: Boolean = true,
) {
    companion object {
        const val DEFAULT_INTERVAL_SECONDS = 5 * 60 // 5 minutes
    }
}

class BeeperPreferencesRepository(private val context: Context) {

    private object Keys {
        val INTERVAL_SECONDS = intPreferencesKey("interval_seconds")
        val BEEP_TONE = stringPreferencesKey("beep_tone")
        val VOLUME = floatPreferencesKey("volume")
        val VIBRATE_ENABLED = booleanPreferencesKey("vibrate_enabled")
    }

    val settingsFlow: Flow<BeeperSettings> = context.beeperDataStore.data.map { prefs ->
        BeeperSettings(
            intervalSeconds = prefs[Keys.INTERVAL_SECONDS] ?: BeeperSettings.DEFAULT_INTERVAL_SECONDS,
            beepTone = BeepTone.fromId(prefs[Keys.BEEP_TONE]),
            volume = (prefs[Keys.VOLUME] ?: 0.85f).coerceIn(0.1f, 1.0f),
            vibrateEnabled = prefs[Keys.VIBRATE_ENABLED] ?: true,
        )
    }

    suspend fun setIntervalSeconds(seconds: Int) {
        context.beeperDataStore.edit { prefs ->
            prefs[Keys.INTERVAL_SECONDS] = seconds.coerceAtLeast(10)
        }
    }

    suspend fun setBeepTone(tone: BeepTone) {
        context.beeperDataStore.edit { prefs ->
            prefs[Keys.BEEP_TONE] = tone.id
        }
    }

    suspend fun setVolume(volume: Float) {
        context.beeperDataStore.edit { prefs ->
            prefs[Keys.VOLUME] = volume.coerceIn(0.1f, 1.0f)
        }
    }

    suspend fun setVibrateEnabled(enabled: Boolean) {
        context.beeperDataStore.edit { prefs ->
            prefs[Keys.VIBRATE_ENABLED] = enabled
        }
    }
}
