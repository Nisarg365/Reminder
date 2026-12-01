package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PulseApplication
import com.example.beeper.BeepTone
import com.example.beeper.BeeperSettings
import com.example.beeper.BeeperStatus
import com.example.service.BeeperForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BeeperUiState(
    val status: BeeperStatus = BeeperStatus(),
    val settings: BeeperSettings = BeeperSettings(),
    val isTestingBeep: Boolean = false,
    val showNotificationHint: Boolean = false,
)

class BeeperViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PulseApplication
    private val preferences = app.preferencesRepository
    private val controller = app.beeperController
    private val audioPlayer = app.audioPlayer

    private val isTestingBeep = MutableStateFlow(false)
    private val showNotificationHint = MutableStateFlow(false)

    val uiState: StateFlow<BeeperUiState> = combine(
        controller.status,
        preferences.settingsFlow,
        isTestingBeep,
        showNotificationHint,
    ) { status, settings, testing, notifHint ->
        val syncedStatus = if (status.isRunning) {
            status
        } else {
            status.copy(
                intervalSeconds = settings.intervalSeconds,
                remainingSeconds = settings.intervalSeconds,
            )
        }
        BeeperUiState(
            status = syncedStatus,
            settings = settings,
            isTestingBeep = testing,
            showNotificationHint = notifHint,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BeeperUiState(),
    )

    init {
        viewModelScope.launch {
            preferences.settingsFlow.collect { settings ->
                controller.syncIdleInterval(settings.intervalSeconds)
            }
        }
    }

    fun toggleBeeper() {
        if (uiState.value.status.isRunning) {
            turnOff()
        } else {
            turnOn()
        }
    }

    fun turnOn() {
        BeeperForegroundService.start(app)
    }

    fun turnOff() {
        BeeperForegroundService.stop(app)
    }

    fun resetCycle() {
        if (uiState.value.status.isRunning) {
            BeeperForegroundService.reset(app)
        }
    }

    fun selectIntervalSeconds(seconds: Int) {
        viewModelScope.launch {
            preferences.setIntervalSeconds(seconds)
            if (uiState.value.status.isRunning) {
                BeeperForegroundService.refreshInterval(app, seconds)
            } else {
                controller.syncIdleInterval(seconds)
            }
        }
    }

    fun selectTone(tone: BeepTone) {
        viewModelScope.launch {
            preferences.setBeepTone(tone)
            playPreviewBeep(
                tone = tone,
                volume = uiState.value.settings.volume,
                vibrate = uiState.value.settings.vibrateEnabled,
            )
        }
    }

    fun updateVolume(volume: Float) {
        viewModelScope.launch {
            preferences.setVolume(volume)
        }
    }

    fun setVibrateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setVibrateEnabled(enabled)
        }
    }

    fun testBeepNow() {
        val settings = uiState.value.settings
        playPreviewBeep(
            tone = settings.beepTone,
            volume = settings.volume,
            vibrate = settings.vibrateEnabled,
        )
    }

    private fun playPreviewBeep(tone: BeepTone, volume: Float, vibrate: Boolean) {
        if (isTestingBeep.value) return
        viewModelScope.launch {
            isTestingBeep.value = true
            try {
                audioPlayer.playBeep(tone = tone, volume = volume, vibrate = vibrate)
            } finally {
                isTestingBeep.value = false
            }
        }
    }

    fun setNotificationHintVisible(visible: Boolean) {
        showNotificationHint.value = visible
    }
}
