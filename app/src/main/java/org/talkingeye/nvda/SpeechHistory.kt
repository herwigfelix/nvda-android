package org.talkingeye.nvda

/**
 * The last things the reader said, newest last, with a position to step through them.
 *
 * Something new being said puts the position back at the end, so the first step back always
 * reaches the announcement the user just missed.
 */
internal class SpeechHistory(private val capacity: Int = 50) {

    private val entries = ArrayDeque<String>()
    private var position = -1

    @Synchronized
    fun add(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (entries.lastOrNull() != clean) {
            entries.addLast(clean)
            while (entries.size > capacity) entries.removeFirst()
        }
        position = -1
    }

    /** One entry further back, or null when there is nothing older. */
    @Synchronized
    fun previous(): String? {
        val next = if (position < 0) entries.size - 1 else position - 1
        if (next < 0) return null
        position = next
        return entries[next]
    }

    /** One entry towards the present, or null when this is the newest one. */
    @Synchronized
    fun next(): String? {
        if (position < 0 || position >= entries.size - 1) return null
        position++
        return entries[position]
    }
}
