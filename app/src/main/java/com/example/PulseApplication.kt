package com.example

import android.app.Application
import com.example.beeper.BeepAudioPlayer
import com.example.beeper.BeeperController
import com.example.beeper.BeeperPreferencesRepository

class PulseApplication : Application() {
    lateinit var preferencesRepository: BeeperPreferencesRepository
        private set

    lateinit var audioPlayer: BeepAudioPlayer
        private set

    val beeperController: BeeperController = BeeperController()

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = BeeperPreferencesRepository(applicationContext)
        audioPlayer = BeepAudioPlayer(applicationContext)
    }
}
