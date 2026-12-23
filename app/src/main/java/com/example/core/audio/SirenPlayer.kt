package com.example.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

class SirenPlayer(private val onStateChanged: (Boolean) -> Unit) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playJob: Job? = null

    @Volatile
    var isPlaying: Boolean = false
        private set

    fun start() {
        if (isPlaying) return
        isPlaying = true
        onStateChanged(true)

        playJob = scope.launch {
            val sampleRate = 22050
            val chunkSamples = sampleRate / 10 // 100ms chunks
            val buffer = ShortArray(chunkSamples)
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(minBuf, chunkSamples * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                isPlaying = false
                onStateChanged(false)
                return@launch
            }

            try {
                track.play()
                val startMs = System.currentTimeMillis()
                var phase = 0.0
                var tick = 0
                while (isActive && isPlaying && (System.currentTimeMillis() - startMs) < MAX_SIREN_DURATION_MS) {
                    val freq = if ((tick / 3) % 2 == 0) 920.0 else 1380.0
                    val step = 2.0 * PI * freq / sampleRate
                    for (i in 0 until chunkSamples) {
                        buffer[i] = (sin(phase) * 28000.0).toInt().toShort()
                        phase += step
                        if (phase >= 2.0 * PI) phase -= 2.0 * PI
                    }
                    track.write(buffer, 0, chunkSamples)
                    tick++
                }
            } catch (_: Exception) {
                // Safe stop
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {
                }
                isPlaying = false
                onStateChanged(false)
            }
        }
    }

    fun stop() {
        isPlaying = false
        playJob?.cancel()
        playJob = null
        onStateChanged(false)
    }

    companion object {
        private const val MAX_SIREN_DURATION_MS = 30_000L
    }
}
