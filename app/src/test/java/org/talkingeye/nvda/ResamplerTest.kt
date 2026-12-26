package org.talkingeye.nvda

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResamplerTest {

    private fun bytes(samples: List<Int>) = ByteArray(samples.size * 2) { i ->
        (samples[i / 2] shr (8 * (i % 2))).toByte()
    }

    private fun shorts(data: ByteArray) = List(data.size / 2) { i ->
        ((data[2 * i].toInt() and 0xFF) or (data[2 * i + 1].toInt() shl 8)).toShort().toInt()
    }

    private fun tone(hz: Int, rate: Int, frames: Int) =
        List(frames) { (10_000 * sin(2 * PI * hz * it / rate)).toInt() }

    @Test
    fun oneSecondStaysOneSecond() {
        val out = Resampler(22050, 48000, 1).process(bytes(tone(440, 22050, 22050)))
        assertEquals(48000, out.size / 2)
    }

    @Test
    fun chunksJoinWithoutSeams() {
        val input = bytes(tone(440, 22050, 5000))
        val whole = Resampler(22050, 48000, 1).process(input)
        val pieces = Resampler(22050, 48000, 1)
        var joined = ByteArray(0)
        var from = 0
        for (frames in listOf(1, 7, 1324, 3, 2000, 1665)) {
            joined += pieces.process(input.copyOfRange(from, from + frames * 2))
            from += frames * 2
        }
        assertArrayEquals(whole, joined)
    }

    @Test
    fun toneKeepsPitchAndShape() {
        val out = shorts(Resampler(22050, 48000, 1).process(bytes(tone(3000, 22050, 22050))))
        // Fit the ideal tone (any phase) to the middle, and see how much is left over.
        val part = 1000 until 47000
        var s = 0.0
        var c = 0.0
        for (i in part) {
            val w = 2 * PI * 3000 * i / 48000
            s += out[i] * sin(w)
            c += out[i] * kotlin.math.cos(w)
        }
        s *= 2.0 / part.count()
        c *= 2.0 / part.count()
        assertEquals(10_000.0, sqrt(s * s + c * c), 100.0)
        val left = part.maxOf {
            val w = 2 * PI * 3000 * it / 48000
            abs(out[it] - s * sin(w) - c * kotlin.math.cos(w))
        }
        assertTrue("residue $left", left < 60)
    }

    @Test
    fun loudSignalClipsInsteadOfWrapping() {
        val square = List(4000) { if (it / 20 % 2 == 0) 32767 else -32768 }
        val out = shorts(Resampler(22050, 48000, 1).process(bytes(square)))
        // A wrapped sample would jump across the whole range between two neighbours.
        assertTrue(out.zipWithNext().maxOf { (a, b) -> abs(a - b) } < 45_000)
    }

    @Test
    fun resetForgetsWhatCameBefore() {
        val resampler = Resampler(22050, 48000, 1)
        val input = bytes(tone(500, 22050, 777))
        val first = resampler.process(input)
        resampler.reset()
        assertArrayEquals(first, resampler.process(input))
    }

    @Test
    fun stereoChannelsStayApart() {
        val input = bytes(List(4000) { if (it % 2 == 0) 5000 else -3000 })
        val out = shorts(Resampler(22050, 48000, 2).process(input))
        for (i in 200 until out.size) assertEquals(if (i % 2 == 0) 5000.0 else -3000.0, out[i].toDouble(), 2.0)
    }
}
