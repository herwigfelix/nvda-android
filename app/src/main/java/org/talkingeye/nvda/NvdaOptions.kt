package org.talkingeye.nvda

import org.json.JSONObject

/**
 * The service's copy of NVDA's settings and of NVDA's words for them.
 *
 * NVDA's configuration in Python stays the only place where they are kept. Asking it takes the
 * interpreter lock, which speech holds while a finger is moving, so android_settings.push() sends
 * everything here once after the start and again after each change.
 */
object NvdaOptions {

    @Volatile
    private var values: Map<String, Any> = emptyMap()

    @Volatile
    private var phrases: Map<String, String> = emptyMap()

    /** Called from Python. */
    @JvmStatic
    fun update(json: String) {
        val data = JSONObject(json)
        val words = data.getJSONObject("phrases")
        phrases = words.keys().asSequence().associateWith { words.getString(it) }
        values = data.keys().asSequence().filter { it != "phrases" }.associateWith { data.get(it) }
        ReaderService.notifyOptionsChanged()
    }

    /** False until Python has sent the settings; nothing that depends on them runs before that. */
    val loaded: Boolean get() = values.isNotEmpty()

    fun bool(key: String, fallback: Boolean = false): Boolean = values[key] as? Boolean ?: fallback

    fun int(key: String, fallback: Int = 0): Int = when (val value = values[key]) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: fallback
        else -> fallback
    }

    fun text(key: String, fallback: String = ""): String = values[key]?.toString() ?: fallback

    fun list(key: String): List<String> = text(key).split(",").filter { it.isNotEmpty() }

    fun phrase(name: String): String = phrases[name] ?: name

    fun hasPhrase(name: String): Boolean = name in phrases
}
