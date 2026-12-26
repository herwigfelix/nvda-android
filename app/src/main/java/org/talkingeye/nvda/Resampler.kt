package org.talkingeye.nvda

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Converts 16 bit PCM to the device's own sample rate, chunk by chunk without seams.
 *
 * Android grants its fast audio path only to tracks at the rate the hardware runs at, and
 * eSpeak speaks at 22050 Hz. This is a windowed sinc filter with one table row per output phase.
 */
internal class Resampler(private val inRate: Int, private val outRate: Int, private val channels: Int) {

    private val divisor = gcd(inRate, outRate)
    private val step = inRate / divisor
    private val phases = outRate / divisor
    private val table = buildTable()

    /** The last [TAPS] - 1 input frames, so a chunk continues where the one before it ended. */
    private var history = ShortArray((TAPS - 1) * channels)

    /** Position of the next output frame, in 1/[phases] of an input frame. */
    private var position = 0L

    /** Forget the previous audio: what follows does not continue it. */
    fun reset() {
        history.fill(0)
        position = 0L
    }

    /** Little-endian PCM in, little-endian PCM out. A trailing incomplete frame is ignored. */
    fun process(data: ByteArray): ByteArray {
        val frames = data.size / (2 * channels)
        if (frames == 0) return ByteArray(0)
        val lead = (TAPS - 1) * channels
        val samples = ShortArray(lead + frames * channels)
        history.copyInto(samples)
        for (i in 0 until frames * channels) {
            samples[lead + i] = ((data[2 * i].toInt() and 0xFF) or (data[2 * i + 1].toInt() shl 8)).toShort()
        }

        val end = frames.toLong() * phases
        val count = if (position >= end) 0 else ((end - position + step - 1) / step).toInt()
        val out = ByteArray(count * channels * 2)
        var write = 0
        repeat(count) {
            val first = (position / phases).toInt() * channels
            val row = (position % phases).toInt() * TAPS
            for (channel in 0 until channels) {
                var sum = 0f
                for (tap in 0 until TAPS) {
                    sum += samples[first + tap * channels + channel] * table[row + tap]
                }
                val value = sum.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out[write++] = value.toByte()
                out[write++] = (value shr 8).toByte()
            }
            position += step
        }
        position -= end
        history = samples.copyOfRange(samples.size - lead, samples.size)
        return out
    }

    private fun buildTable(): FloatArray {
        val cutoff = minOf(1.0, outRate.toDouble() / inRate) * PASSBAND
        val rows = FloatArray(phases * TAPS)
        for (phase in 0 until phases) {
            val center = TAPS / 2 - 1 + phase.toDouble() / phases
            var sum = 0.0
            val row = DoubleArray(TAPS) { tap ->
                val x = tap - center
                val sinc = if (x == 0.0) cutoff else sin(PI * cutoff * x) / (PI * x)
                val window = 0.5 + 0.5 * cos(PI * (x / (TAPS / 2)).coerceIn(-1.0, 1.0))
                (sinc * window).also { sum += it }
            }
            // Every phase passes a constant signal unchanged, or the phases would hum.
            for (tap in 0 until TAPS) rows[phase * TAPS + tap] = (row[tap] / sum).toFloat()
        }
        return rows
    }

    private companion object {
        const val TAPS = 24
        const val PASSBAND = 0.95

        tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    }
}
