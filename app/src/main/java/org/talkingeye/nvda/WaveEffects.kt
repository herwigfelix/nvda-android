package org.talkingeye.nvda

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/**
 * Plays NVDA's short PCM WAV feedback sounds (start, exit, error, mode cues) independently of
 * [EspeakAudio], so interface chimes do not interrupt or stall active speech output.
 */
object WaveEffects {

    private const val TONE_SAMPLE_RATE = 22050
    private const val BOUNDARY_DURATION_MS = 28
    private const val BOUNDARY_AMPLITUDE = 0.22
    private const val BOUNDARY_END_HZ = 330
    private const val BOUNDARY_START_HZ = 240
    private const val STEP_START_HZ = 440
    private const val STEP_END_HZ = 880

    /** The loudest sample of a beep at 100, the same as in NVDA. */
    private const val BEEP_PEAK = 14_000

    private val endBoundaryPcm: ByteArray by lazy {
        buildTonePcm(BOUNDARY_END_HZ, BOUNDARY_DURATION_MS, BOUNDARY_AMPLITUDE)
    }

    private val startBoundaryPcm: ByteArray by lazy {
        buildTonePcm(BOUNDARY_START_HZ, BOUNDARY_DURATION_MS, BOUNDARY_AMPLITUDE)
    }

    /** Play a soft non-interrupting edge tick when object navigation reaches start or end. */
    @JvmStatic
    fun playBoundaryTick(forward: Boolean): Boolean =
        playPcm(
            pcm = if (forward) endBoundaryPcm else startBoundaryPcm,
            sampleRate = TONE_SAMPLE_RATE,
            channels = 1,
            bitsPerSample = 16,
            synchronous = false,
        )

    /** A short tick whose pitch climbs with the position, for a list the finger slides through. */
    @JvmStatic
    fun playStepTick(position: Int, count: Int): Boolean {
        val share = position.toDouble() / (count - 1).coerceAtLeast(1)
        return playPcm(
            pcm = buildTonePcm(
                (STEP_START_HZ + (STEP_END_HZ - STEP_START_HZ) * share).toInt(),
                BOUNDARY_DURATION_MS,
                BOUNDARY_AMPLITUDE,
            ),
            sampleRate = TONE_SAMPLE_RATE,
            channels = 1,
            bitsPerSample = 16,
            synchronous = false,
        )
    }

    /**
     * NVDA's beep: a sine tone with its own volume for each side, from 0 to 100. The length is
     * limited because a tone cannot be stopped.
     */
    @JvmStatic
    fun beep(hz: Double, lengthMs: Int, left: Int, right: Int): Boolean {
        val frames = TONE_SAMPLE_RATE * lengthMs.coerceIn(1, 2000) / 1000
        // Fade in and out for 2 ms: a tone that starts at full volume clicks.
        val fade = minOf(TONE_SAMPLE_RATE / 500, frames / 2).coerceAtLeast(1)
        val volumes = intArrayOf(left.coerceIn(0, 100), right.coerceIn(0, 100))
        val pcm = ByteArray(frames * 4)
        for (i in 0 until frames) {
            val envelope = minOf(1.0, i.toDouble() / fade, (frames - 1 - i).toDouble() / fade)
            val wave = sin(2.0 * PI * hz * i / TONE_SAMPLE_RATE) * envelope * BEEP_PEAK
            for (side in 0..1) {
                val sample = (wave * volumes[side] / 100).toInt()
                pcm[i * 4 + side * 2] = sample.toByte()
                pcm[i * 4 + side * 2 + 1] = (sample shr 8).toByte()
            }
        }
        DiagnosticLog.trace("beep ${hz.toInt()} Hz $lengthMs ms $left $right")
        return playPcm(pcm, TONE_SAMPLE_RATE, channels = 2, bitsPerSample = 16, synchronous = false)
    }

    private fun buildTonePcm(freqHz: Int, durationMs: Int, amplitude: Double): ByteArray {
        val sampleCount = ((TONE_SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(1)
        val pcm = ByteArray(sampleCount * 2)
        for (i in 0 until sampleCount) {
            val phase = 2.0 * PI * freqHz * i / TONE_SAMPLE_RATE
            // Smooth Hann window avoids speaker clicks on very short earcons.
            val envelope = 0.5 * (1.0 - kotlin.math.cos(2.0 * PI * i / (sampleCount - 1).coerceAtLeast(1)))
            val sample = (sin(phase) * envelope * amplitude * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcm[i * 2] = (sample and 0xFF).toByte()
            pcm[i * 2 + 1] = ((sample ushr 8) and 0xFF).toByte()
        }
        return pcm
    }

    @JvmStatic
    fun playPcm(
        pcm: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        synchronous: Boolean,
    ): Boolean {
        if (pcm.isEmpty() || sampleRate <= 0 || channels <= 0) {
            DiagnosticLog.detailed("WaveEffects invalid args len=${pcm.size} rate=$sampleRate ch=$channels")
            return false
        }
        val encoding = if (bitsPerSample == 8) {
            AudioFormat.ENCODING_PCM_8BIT
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }
        val channelMask = if (channels >= 2) {
            AudioFormat.CHANNEL_OUT_STEREO
        } else {
            AudioFormat.CHANNEL_OUT_MONO
        }
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask, encoding)
        if (minBuf <= 0) {
            DiagnosticLog.detailed("WaveEffects unsupported format rate=$sampleRate ch=$channels bits=$bitsPerSample minBuf=$minBuf")
            return false
        }
        val bytesPerFrame = (bitsPerSample / 8).coerceAtLeast(1) * channels
        val durationMs = ((pcm.size.toLong() * 1000L) / (sampleRate.toLong() * bytesPerFrame)).coerceIn(20L, 4000L)
        val rawBuffer = maxOf(minBuf, (pcm.size / 2).coerceAtLeast(minBuf))
        val bufferSize = ((rawBuffer + bytesPerFrame - 1) / bytesPerFrame) * bytesPerFrame

        val task = Runnable {
            var track: AudioTrack? = null
            try {
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(encoding)
                            .setSampleRate(sampleRate)
                            .setChannelMask(channelMask)
                            .build(),
                    )
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    DiagnosticLog.detailed("WaveEffects track not initialized state=${track.state}")
                    return@Runnable
                }
                AudioRouting.route(track)
                AudioRouting.applyVolume(track, AudioRouting.soundGain())
                track.play()
                var offset = 0
                while (offset < pcm.size) {
                    val wrote = track.write(pcm, offset, pcm.size - offset)
                    if (wrote <= 0) {
                        DiagnosticLog.detailed("WaveEffects write failed wrote=$wrote offset=$offset/${pcm.size}")
                        break
                    }
                    offset += wrote
                }
                DiagnosticLog.detailed("WaveEffects play len=$offset/${pcm.size} rate=$sampleRate ch=$channels dur=${durationMs}ms sync=$synchronous")
                val totalFrames = (offset / bytesPerFrame).toLong()
                val deadline = System.currentTimeMillis() + durationMs + 150L
                while (System.currentTimeMillis() < deadline) {
                    val head = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                    if (head >= totalFrames) break
                    try {
                        Thread.sleep(10L)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        break
                    }
                }
                try {
                    track.pause()
                    track.flush()
                    track.stop()
                } catch (_: Throwable) {
                }
            } catch (problem: Throwable) {
                DiagnosticLog.detailed("WaveEffects play failed: ${problem.javaClass.simpleName}: ${problem.message}")
            } finally {
                try {
                    track?.release()
                } catch (_: Throwable) {
                }
            }
        }

        if (synchronous) {
            task.run()
        } else {
            Thread(task, "nvda-wave-effect").apply { isDaemon = true }.start()
        }
        return true
    }
}
