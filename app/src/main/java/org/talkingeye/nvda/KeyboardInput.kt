package org.talkingeye.nvda

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent

/**
 * A connected keyboard, handled the way NVDA handles one: the NVDA modifier keys, the commands of
 * the chosen layout, what a key does to speech, and single-letter navigation in browse mode.
 *
 * Android waits for the answer before the key goes on to the app, so this only decides. The work
 * is handed to [Host], which does it on the navigation thread.
 */
internal class KeyboardInput(private val host: Host) {

    interface Host {
        fun runKeyCommand(command: String)
        fun stopSpeech()

        /** Pause what is being said, or go on with it. */
        fun pauseOrResumeSpeech()
        fun speakKeyName(name: String)

        /** A key while a web page is being read. Returns true when browse mode uses it. */
        fun onBrowseKey(code: Int, ctrl: Boolean, shift: Boolean): Boolean

        /** Whether keys belong to the computer controlled through Remote Access. */
        val controlsRemote: Boolean
        fun sendRemoteKey(code: Int, pressed: Boolean)
    }

    private var nvdaDown = 0
    private var nvdaUsed = false
    private var nvdaReleasedAt = 0L
    private var passNext = false

    /** Keys whose press was used here: the app must not get their release either. */
    private val used = HashSet<Int>()

    private var lastCommand = ""
    private var lastCommandAt = 0L

    fun onKeyEvent(event: KeyEvent): Boolean {
        if (!NvdaOptions.loaded || !isKeyboard(event)) return false
        return handle(event.keyCode, event.action == KeyEvent.ACTION_DOWN, event.repeatCount, event.metaState)
    }

    /** Volume and power keys, and the buttons of a headset, are not a keyboard. */
    private fun isKeyboard(event: KeyEvent): Boolean =
        event.keyCode !in SYSTEM_KEYS && event.device?.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC

    /** The same for a key that came through Remote Access. */
    fun onRemoteKey(code: Int, down: Boolean, metaState: Int): Boolean = handle(code, down, 0, metaState)

    private fun handle(code: Int, down: Boolean, repeat: Int, meta: Int): Boolean {
        val now = SystemClock.elapsedRealtime()
        val ctrl = meta and KeyEvent.META_CTRL_ON != 0
        val alt = meta and KeyEvent.META_ALT_ON != 0
        val shift = meta and KeyEvent.META_SHIFT_ON != 0
        val numLock = meta and KeyEvent.META_NUM_LOCK_ON != 0

        if (host.controlsRemote) {
            val nvda = nvdaDown != 0
            if (isNvdaKey(code, numLock)) nvdaDown = if (down) code else 0
            if (down && nvda && alt && code == KeyEvent.KEYCODE_TAB) {
                nvdaDown = 0
                used.add(code)
                host.runKeyCommand("REMOTE_TOGGLE_CONTROL")
            } else {
                host.sendRemoteKey(code, down)
            }
            return true
        }

        if (!down) {
            if (code == nvdaDown) {
                nvdaDown = 0
                // Only a press on its own counts towards pressing the key twice.
                nvdaReleasedAt = if (nvdaUsed) 0L else now
                return true
            }
            return used.remove(code)
        }
        if (passNext) {
            if (!KeyEvent.isModifierKey(code)) passNext = false
            return false
        }
        if (isNvdaKey(code, numLock)) {
            if (nvdaDown == code) return true
            if (now - nvdaReleasedAt < multiPressTimeout()) {
                // Pressed twice: the key's own function.
                nvdaReleasedAt = 0L
                return false
            }
            nvdaDown = code
            nvdaUsed = false
            return true
        }

        val nvda = nvdaDown != 0
        nvdaUsed = nvda
        when (code) {
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> {
                if (repeat == 0 && !nvda) host.stopSpeech()
                return false
            }
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> {
                if (repeat == 0 && !nvda) host.pauseOrResumeSpeech()
                return false
            }
        }
        if (KeyEvent.isModifierKey(code) || code == KeyEvent.KEYCODE_CAPS_LOCK) return false

        val laptop = NvdaOptions.text("keyboard.keyboardLayout", "desktop") == "laptop"
        val command = KeyCommands.find(code, nvda, ctrl, alt, shift, laptop, numLock)
        val character = isCharacter(code, numLock) && !ctrl && !alt && !nvda
        if (NvdaOptions.bool("keyboard.speakCommandKeys") && !character) {
            host.speakKeyName(name(code, nvda, ctrl, alt, shift))
        }
        if (command != null) {
            used.add(code)
            run(command, now)
            return true
        }
        if (!nvda && !alt && host.onBrowseKey(code, ctrl, shift)) {
            used.add(code)
            return true
        }
        if (character) {
            // Letters that come out small because Shift undoes Caps Lock. What typing does to
            // speech is decided where the typed character is announced.
            if (
                shift && meta and KeyEvent.META_CAPS_LOCK_ON != 0 &&
                code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z &&
                NvdaOptions.bool("keyboard.beepForLowercaseWithCapslock", true)
            ) {
                WaveEffects.beep(CAPS_BEEP_HZ, CAPS_BEEP_MS, 50, 50)
            }
        } else if (
            (code != KeyEvent.KEYCODE_ENTER && code != KeyEvent.KEYCODE_NUMPAD_ENTER) ||
            NvdaOptions.bool("keyboard.speechInterruptForEnter", true)
        ) {
            if (repeat == 0) host.stopSpeech()
        }
        return false
    }

    private fun run(command: String, now: Long) {
        if (command == KeyCommands.PASS_NEXT_KEY) {
            passNext = true
            return
        }
        val again = command == lastCommand && now - lastCommandAt < multiPressTimeout()
        lastCommand = if (again) "" else command
        lastCommandAt = now
        host.runKeyCommand(if (again && command in SPELLED_TWICE) "SPELL_LAST_PHRASE" else command)
    }

    private fun multiPressTimeout(): Int = NvdaOptions.int("keyboard.multiPressTimeout", 500)

    private fun isNvdaKey(code: Int, numLock: Boolean): Boolean = when (code) {
        KeyEvent.KEYCODE_CAPS_LOCK -> "1"
        KeyEvent.KEYCODE_NUMPAD_0 -> if (numLock) null else "2"
        KeyEvent.KEYCODE_INSERT -> "4"
        else -> null
    }?.let { it in NvdaOptions.list("keyboard.NVDAModifierKeys") } ?: false

    private fun isCharacter(code: Int, numLock: Boolean): Boolean =
        code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 ||
            code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_PERIOD ||
            code == KeyEvent.KEYCODE_SPACE ||
            code in KeyEvent.KEYCODE_GRAVE..KeyEvent.KEYCODE_AT ||
            code == KeyEvent.KEYCODE_PLUS ||
            (numLock && code in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_EQUALS)

    private fun name(code: Int, nvda: Boolean, ctrl: Boolean, alt: Boolean, shift: Boolean): String {
        val parts = ArrayList<String>(4)
        if (nvda) parts.add("NVDA")
        if (ctrl) parts.add(NvdaOptions.phrase("key.control"))
        if (alt) parts.add(NvdaOptions.phrase("key.alt"))
        if (shift) parts.add(NvdaOptions.phrase("key.shift"))
        val own = KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").lowercase()
        val nvdaName = NVDA_KEY_NAMES[code] ?: own.replace("_", "")
        parts.add(
            if (NvdaOptions.hasPhrase("key.$nvdaName")) NvdaOptions.phrase("key.$nvdaName") else own.replace('_', ' '),
        )
        return parts.joinToString("+")
    }

    private companion object {
        const val CAPS_BEEP_HZ = 3000.0
        const val CAPS_BEEP_MS = 40

        val SYSTEM_KEYS = setOf(
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        )

        /** In NVDA, pressing these twice spells what they read. */
        val SPELLED_TWICE = setOf(
            "REPORT_FOCUS",
            "READ_CURRENT_LINE",
            "READ_SELECTION",
            "ANNOUNCE_CURRENT_TITLE",
            "READ_FROM_CURRENT",
        )

        /** Where Android's name of a key is not NVDA's. */
        val NVDA_KEY_NAMES = mapOf(
            KeyEvent.KEYCODE_DPAD_UP to "uparrow",
            KeyEvent.KEYCODE_DPAD_DOWN to "downarrow",
            KeyEvent.KEYCODE_DPAD_LEFT to "leftarrow",
            KeyEvent.KEYCODE_DPAD_RIGHT to "rightarrow",
            KeyEvent.KEYCODE_DEL to "backspace",
            KeyEvent.KEYCODE_FORWARD_DEL to "delete",
            KeyEvent.KEYCODE_MOVE_HOME to "home",
            KeyEvent.KEYCODE_MOVE_END to "end",
            KeyEvent.KEYCODE_PAGE_UP to "pageup",
            KeyEvent.KEYCODE_PAGE_DOWN to "pagedown",
            KeyEvent.KEYCODE_MENU to "applications",
        )
    }
}
