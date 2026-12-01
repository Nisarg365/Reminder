package com.example.beeper

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

class BeepAudioPlayer(private val context: Context) {

    suspend fun playBeep(
        tone: BeepTone,
        volume: Float,
        vibrate: Boolean,
    ) {
        if (vibrate) {
            triggerVibration()
        }
        val clampedVolume = volume.coerceIn(0.1f, 1.0f)

        val playedWithMediaPlayer = playViaMediaPlayer(tone, clampedVolume)
        if (!playedWithMediaPlayer) {
            val playedWithStreamTrack = playViaStreamAudioTrack(tone, clampedVolume)
            if (!playedWithStreamTrack) {
                playViaToneGenerator(clampedVolume)
            }
        }
    }

    private suspend fun playViaMediaPlayer(tone: BeepTone, volume: Float): Boolean {
        val wavFile = withContext(Dispatchers.IO) {
            try {
                val file = File(context.cacheDir, "pulse5_${tone.id}_v2.wav")
                if (!file.exists() || file.length() < 100L) {
                    val pcm = synthesizeTonePcm(tone, volume = 1.0f, trailingSilenceMs = 220)
                    val wavBytes = buildWavBytes(pcm, SAMPLE_RATE)
                    FileOutputStream(file).use { it.write(wavBytes) }
                }
                file
            } catch (_: Throwable) {
                null
            }
        } ?: return false

        return withContext(Dispatchers.IO) {
            var player: MediaPlayer? = null
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    setDataSource(wavFile.absolutePath)
                    setVolume(volume, volume)
                    prepare()
                }

                val durationMs = player.duration.toLong().coerceIn(300L, 2500L)
                val completed = withTimeoutOrNull(durationMs + 1000L) {
                    suspendCancellableCoroutine { cont ->
                        player.setOnCompletionListener {
                            if (cont.isActive) cont.resume(true)
                        }
                        player.setOnErrorListener { _, _, _ ->
                            if (cont.isActive) cont.resume(false)
                            true
                        }
                        cont.invokeOnCancellation {
                            try {
                                player.stop()
                            } catch (_: Throwable) {
                            }
                        }
                        player.start()
                    }
                } ?: true
                completed
            } catch (_: Throwable) {
                false
            } finally {
                try {
                    player?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private suspend fun playViaStreamAudioTrack(tone: BeepTone, volume: Float): Boolean =
        withContext(Dispatchers.IO) {
            val samples = synthesizeTonePcm(tone, volume = volume, trailingSilenceMs = 300)
            val minBufferBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(8192)

            var track: AudioTrack? = null
            try {
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()

                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                track = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(minBufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    return@withContext false
                }

                track.play()
                var offset = 0
                while (offset < samples.size) {
                    val written = track.write(samples, offset, samples.size - offset)
                    if (written <= 0) break
                    offset += written
                }
                delay(350L)
                true
            } catch (_: Throwable) {
                false
            } finally {
                try {
                    track?.stop()
                } catch (_: Throwable) {
                }
                try {
                    track?.release()
                } catch (_: Throwable) {
                }
            }
        }

    private suspend fun playViaToneGenerator(volume: Float) = withContext(Dispatchers.IO) {
        var generator: ToneGenerator? = null
        try {
            val scaledVolume = (volume * 100).toInt().coerceIn(20, 100)
            generator = ToneGenerator(AudioManager.STREAM_MUSIC, scaledVolume)
            generator.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
            delay(450L)
        } catch (_: Throwable) {
        } finally {
            try {
                generator?.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun triggerVibration() {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() != true) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0, 120, 90, 140)
                val amplitudes = intArrayOf(0, 200, 0, 240)
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 120, 90, 140), -1)
            }
        } catch (_: Throwable) {
        }
    }

    fun isDeviceMediaMuted(): Boolean {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        internal const val SAMPLE_RATE = 44_100

        internal fun synthesizeTonePcm(
            tone: BeepTone,
            volume: Float,
            trailingSilenceMs: Int = 0,
        ): ShortArray {
            val core = when (tone) {
                BeepTone.CLASSIC_BEEP -> {
                    // Two strong, clear 170ms 880 Hz pips separated by 90ms silence
                    val pip = generateSineBurst(freqHz = 880.0, durationMs = 170, volume = volume)
                    val gap = ShortArray((SAMPLE_RATE * 90) / 1000)
                    pip + gap + pip
                }
                BeepTone.SOFT_CHIME -> {
                    // Warm 587.33 Hz (D5) + 1174.66 Hz (D6) harmonic bell decay
                    generateBellChime(baseFreqHz = 587.33, durationMs = 600, volume = volume)
                }
                BeepTone.DIGITAL_PULSE -> {
                    // Three crisp 105ms 1046.5 Hz (C6) blips separated by 75ms silence
                    val blip = generateSineBurst(freqHz = 1046.5, durationMs = 105, volume = volume)
                    val gap = ShortArray((SAMPLE_RATE * 75) / 1000)
                    blip + gap + blip + gap + blip
                }
            }
            if (trailingSilenceMs <= 0) return core
            val tail = ShortArray((SAMPLE_RATE * trailingSilenceMs) / 1000)
            return core + tail
        }

        internal fun buildWavBytes(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
            val dataByteCount = samples.size * 2
            val totalChunkSize = 36 + dataByteCount
            val out = ByteArray(44 + dataByteCount)

            // "RIFF"
            out[0] = 'R'.code.toByte()
            out[1] = 'I'.code.toByte()
            out[2] = 'F'.code.toByte()
            out[3] = 'F'.code.toByte()
            writeIntLe(out, 4, totalChunkSize)
            // "WAVE"
            out[8] = 'W'.code.toByte()
            out[9] = 'A'.code.toByte()
            out[10] = 'V'.code.toByte()
            out[11] = 'E'.code.toByte()
            // "fmt "
            out[12] = 'f'.code.toByte()
            out[13] = 'm'.code.toByte()
            out[14] = 't'.code.toByte()
            out[15] = ' '.code.toByte()
            writeIntLe(out, 16, 16) // PCM fmt chunk size
            writeShortLe(out, 20, 1) // AudioFormat = 1 (PCM)
            writeShortLe(out, 22, 1) // NumChannels = 1 (Mono)
            writeIntLe(out, 24, sampleRate)
            writeIntLe(out, 28, sampleRate * 2) // ByteRate = SampleRate * NumChannels * BitsPerSample/8
            writeShortLe(out, 32, 2) // BlockAlign = NumChannels * BitsPerSample/8
            writeShortLe(out, 34, 16) // BitsPerSample = 16
            // "data"
            out[36] = 'd'.code.toByte()
            out[37] = 'a'.code.toByte()
            out[38] = 't'.code.toByte()
            out[39] = 'a'.code.toByte()
            writeIntLe(out, 40, dataByteCount)

            var pos = 44
            for (sample in samples) {
                val s = sample.toInt()
                out[pos++] = (s and 0xFF).toByte()
                out[pos++] = ((s ushr 8) and 0xFF).toByte()
            }
            return out
        }

        private fun writeIntLe(buf: ByteArray, offset: Int, value: Int) {
            buf[offset] = (value and 0xFF).toByte()
            buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
            buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
            buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
        }

        private fun writeShortLe(buf: ByteArray, offset: Int, value: Int) {
            buf[offset] = (value and 0xFF).toByte()
            buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        }

        private fun generateSineBurst(freqHz: Double, durationMs: Int, volume: Float): ShortArray {
            val count = (SAMPLE_RATE * durationMs) / 1000
            val fadeSamples = min(count / 5, (SAMPLE_RATE * 10) / 1000)
            val buffer = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val env = when {
                    i < fadeSamples -> i.toDouble() / fadeSamples
                    i > count - fadeSamples -> (count - i).toDouble() / fadeSamples
                    else -> 1.0
                }
                // Slight second harmonic makes the beep punchier on small phone & browser speakers
                val wave = 0.82 * sin(2.0 * PI * freqHz * t) +
                    0.18 * sin(2.0 * PI * (freqHz * 2.0) * t)
                val sample = wave * env * volume * 0.95
                buffer[i] = (sample * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            return buffer
        }

        private fun generateBellChime(baseFreqHz: Double, durationMs: Int, volume: Float): ShortArray {
            val count = (SAMPLE_RATE * durationMs) / 1000
            val attackSamples = (SAMPLE_RATE * 10) / 1000
            val buffer = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                val decay = exp(-4.2 * t)
                val wave = 0.72 * sin(2.0 * PI * baseFreqHz * t) +
                    0.28 * sin(2.0 * PI * (baseFreqHz * 2.0) * t)
                val sample = wave * attack * decay * volume * 0.95
                buffer[i] = (sample * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            return buffer
        }
    }
}
