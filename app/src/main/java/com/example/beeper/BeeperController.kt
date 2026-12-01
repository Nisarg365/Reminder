package com.example.beeper

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class BeeperStatus(
    val isRunning: Boolean = false,
    val intervalSeconds: Int = BeeperSettings.DEFAULT_INTERVAL_SECONDS,
    val remainingSeconds: Int = BeeperSettings.DEFAULT_INTERVAL_SECONDS,
    val nextBeepEpochMillis: Long? = null,
    val beepsPlayed: Int = 0,
    val isBeepingNow: Boolean = false,
    val lastBeepEpochMillis: Long? = null,
)

class BeeperController {
    private val _status = MutableStateFlow(BeeperStatus())
    val status: StateFlow<BeeperStatus> = _status.asStateFlow()

    fun syncIdleInterval(intervalSeconds: Int) {
        _status.update { current ->
            if (current.isRunning) {
                current
            } else {
                current.copy(
                    intervalSeconds = intervalSeconds,
                    remainingSeconds = intervalSeconds,
                    nextBeepEpochMillis = null,
                )
            }
        }
    }

    fun markStarted(intervalSeconds: Int, nextBeepEpochMillis: Long) {
        _status.value = BeeperStatus(
            isRunning = true,
            intervalSeconds = intervalSeconds,
            remainingSeconds = intervalSeconds,
            nextBeepEpochMillis = nextBeepEpochMillis,
            beepsPlayed = 0,
            isBeepingNow = false,
            lastBeepEpochMillis = null,
        )
    }

    fun updateCountdown(remainingSeconds: Int, nextBeepEpochMillis: Long, intervalSeconds: Int) {
        _status.update { current ->
            current.copy(
                isRunning = true,
                intervalSeconds = intervalSeconds,
                remainingSeconds = remainingSeconds.coerceAtLeast(0),
                nextBeepEpochMillis = nextBeepEpochMillis,
            )
        }
    }

    fun markBeepTriggered(nowEpochMillis: Long, nextBeepEpochMillis: Long, intervalSeconds: Int) {
        _status.update { current ->
            current.copy(
                isRunning = true,
                intervalSeconds = intervalSeconds,
                remainingSeconds = intervalSeconds,
                nextBeepEpochMillis = nextBeepEpochMillis,
                beepsPlayed = current.beepsPlayed + 1,
                isBeepingNow = true,
                lastBeepEpochMillis = nowEpochMillis,
            )
        }
    }

    fun clearBeepingIndicator() {
        _status.update { current ->
            if (current.isBeepingNow) current.copy(isBeepingNow = false) else current
        }
    }

    fun markStopped(intervalSeconds: Int) {
        _status.value = BeeperStatus(
            isRunning = false,
            intervalSeconds = intervalSeconds,
            remainingSeconds = intervalSeconds,
            nextBeepEpochMillis = null,
            beepsPlayed = 0,
            isBeepingNow = false,
            lastBeepEpochMillis = null,
        )
    }
}
