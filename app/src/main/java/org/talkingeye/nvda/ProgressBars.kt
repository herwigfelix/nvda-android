package org.talkingeye.nvda

import kotlin.math.abs
import kotlin.math.pow

/** NVDA's rules for progress bars: a tone that climbs with every percent, speech every ten. */
internal class ProgressBars {

    data class Report(val beepHz: Double?, val speech: String?)

    private class State(var beeped: Int, var spoken: Int)

    private val states = object : LinkedHashMap<String, State>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, State>): Boolean = size > 16
    }

    /** What to do now that the bar [key] stands at [percent]. [mode] is off, speak, beep or both. */
    fun update(key: String, percent: Int, mode: String): Report {
        val state = states[key]
        val beep = (mode == "beep" || mode == "both") &&
            (state == null || abs(percent - state.beeped) >= BEEP_STEP)
        val speak = (mode == "speak" || mode == "both") &&
            (state == null || abs(percent - state.spoken) >= SPEECH_STEP)
        states[key] = State(
            if (beep || state == null) percent else state.beeped,
            if (speak || state == null) percent else state.spoken,
        )
        return Report(
            if (beep) MIN_HZ * 2.0.pow(percent / 25.0) else null,
            if (speak) "$percent %" else null,
        )
    }

    companion object {
        const val BEEP_MS = 40
        private const val MIN_HZ = 110.0
        private const val BEEP_STEP = 1
        private const val SPEECH_STEP = 10
    }
}
