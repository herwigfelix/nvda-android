package org.talkingeye.nvda

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Keeps the audio output awake while the phone is being used.
 *
 * Android lets the output sleep about 0.1 s after the last sound, and waking it took around
 * 60 ms on a Pixel 9 Pro, heard as a delay before nearly every announcement. A silent loop
 * started with the touch hides that: the output is awake before the gesture is finished. The
 * loop stops after the time NVDA's Audio settings give, so an unused phone still sleeps. The same
 * settings can put a faint noise into it, for headsets that take silence for a reason to sleep.
 */
object AudioKeepAlive {

    private const val IDLE_SECONDS = 5
    /** The noise at 100 %: clearly audible, and far from painful in a headset. */
    private const val MAX_NOISE = 0.05
    private const val RENEW_MS = 1_000L
    private const val FALLBACK_RATE = 48_000

    private val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "audio-keep-alive").apply { isDaemon = true }
    }

    @Volatile
    private var renewedAt = 0L

    // Everything below belongs to the executor's thread.
    private var track: AudioTrack? = null
    private var stopTask: ScheduledFuture<*>? = null

    /** Something was touched or is being said. Cheap, and never blocks the caller. */
    fun touch() {
        val now = System.nanoTime() / 1_000_000
        if (now - renewedAt < RENEW_MS || idleSeconds() == 0) return
        renewedAt = now
        executor.execute(::renew)
    }

    private fun idleSeconds(): Int = NvdaOptions.int("audio.audioAwakeTime", IDLE_SECONDS)

    /** Another device, or another volume of the noise: build the loop anew. */
    fun optionsChanged() {
        executor.execute {
            renewedAt = 0L
            drop()
        }
    }

    /** The reader was turned off. */
    fun release() {
        executor.execute {
            stopTask?.cancel(false)
            renewedAt = 0L
            drop()
        }
    }

    private fun renew() {
        stopTask?.cancel(false)
        try {
            val current = track ?: build().also { track = it }
            if (current.playState != AudioTrack.PLAYSTATE_PLAYING) current.play()
        } catch (problem: Throwable) {
            DiagnosticLog.add("AudioKeepAlive failed: $problem")
            drop()
        }
        stopTask = executor.schedule(
            {
                renewedAt = 0L
                try {
                    track?.pause()
                } catch (problem: Throwable) {
                    drop()
                }
            },
            idleSeconds().toLong(),
            TimeUnit.SECONDS,
        )
    }

    private fun build(): AudioTrack {
        val rate = EspeakAudio.nativeRate() ?: FALLBACK_RATE
        val frames = rate / 10
        val noise = NvdaOptions.int("audio.whiteNoiseVolume").coerceIn(0, 100)
        val random = java.util.Random()
        val peak = Short.MAX_VALUE * MAX_NOISE * noise / 100
        val samples = ShortArray(frames) {
            if (noise == 0) 0 else ((random.nextDouble() * 2 - 1) * peak).toInt().toShort()
        }
        val built = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(frames * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        built.write(samples, 0, frames)
        built.setLoopPoints(0, frames, -1)
        AudioRouting.route(built)
        return built
    }

    private fun drop() {
        try {
            track?.release()
        } catch (ignored: Throwable) {
        }
        track = null
    }
}
