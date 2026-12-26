package org.talkingeye.nvda

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioTrack
import org.json.JSONArray
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * NVDA's Audio settings that concern where the sound goes and what other apps do meanwhile:
 * output device, side, and audio ducking.
 */
object AudioRouting {

    private const val DUCK_NONE = 0
    private const val DUCK_ALWAYS = 2

    /** soundSplitState values, as in NVDA. */
    private const val SPLIT_LEFT = 3
    private const val SPLIT_RIGHT = 5

    /** Longer than the pause between two announcements, so other apps do not pump up and down. */
    private const val UNDUCK_DELAY_MS = 800L

    private val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "audio-routing").apply { isDaemon = true }
    }

    @Volatile
    private var manager: AudioManager? = null

    /** Whether the Android speech engine is talking; it plays by itself, past [EspeakAudio]. */
    @Volatile
    var engineSpeaking: () -> Boolean = { false }

    // Everything below belongs to the executor's thread.
    private var focus: AudioFocusRequest? = null
    private var release: ScheduledFuture<*>? = null

    @Volatile
    private var lastSpeechAt = 0L

    fun attach(context: Context) {
        manager = context.applicationContext.getSystemService(AudioManager::class.java)
    }

    fun detach() {
        executor.execute { abandon() }
    }

    /** What the settings screen offers: `[id, name]` for every output that is connected now. */
    @JvmStatic
    fun devicesJson(): String {
        val out = JSONArray()
        for (device in outputs()) {
            out.put(JSONArray().put(idOf(device)).put(nameOf(device)))
        }
        return out.toString()
    }

    private fun outputs(): List<AudioDeviceInfo> =
        manager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
            .filter { it.type in SELECTABLE }
            .distinctBy { idOf(it) }

    private fun idOf(device: AudioDeviceInfo): String = "${device.type}:${device.productName}"

    private fun nameOf(device: AudioDeviceInfo): String {
        val context = LocaleHelper.localizedContext(GesturePrefs.requireAppContext() ?: return idOf(device))
        return when (device.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> context.getString(R.string.audio_device_speaker)
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> context.getString(R.string.audio_device_headphones)
            else -> device.productName.toString()
        }
    }

    /**
     * Send a track to the chosen device. One that is not connected leaves the choice to Android, so
     * speech never goes missing with a headset.
     */
    fun route(track: AudioTrack) {
        val wanted = NvdaOptions.text("audio.outputDevice", "default")
        val device = if (wanted == "default") null else outputs().firstOrNull { idOf(it) == wanted }
        track.preferredDevice = device
    }

    /** Set a track's volume: [gain] from 0 to 1, on the side the sound split setting asks for. */
    @Suppress("DEPRECATION")
    fun applyVolume(track: AudioTrack, gain: Float) {
        val (left, right) = sides()
        track.setStereoVolume(gain * left, gain * right)
    }

    /** -1 for left, 1 for right, 0 for both, the way Android's speech engines want it. */
    fun pan(): Float {
        val (left, right) = sides()
        return right - left
    }

    private fun sides(): Pair<Float, Float> = when (NvdaOptions.int("audio.soundSplitState")) {
        SPLIT_LEFT -> 1f to 0f
        SPLIT_RIGHT -> 0f to 1f
        else -> 1f to 1f
    }

    /** How loud NVDA's sounds are, from 0 to 1. */
    fun soundGain(): Float = NvdaOptions.int("soundGain", 100).coerceIn(0, 100) / 100f

    fun optionsChanged() {
        executor.execute {
            if (mode() == DUCK_ALWAYS) request() else abandon()
        }
    }

    /** Speech or a sound is being played now. Cheap, and never blocks the caller. */
    fun speaking() {
        val mode = mode()
        if (mode == DUCK_NONE || mode == DUCK_ALWAYS) return
        val now = System.nanoTime() / 1_000_000
        if (now - lastSpeechAt < UNDUCK_DELAY_MS / 4) return
        lastSpeechAt = now
        executor.execute {
            request()
            release?.cancel(false)
            release = executor.schedule(::releaseWhenQuiet, UNDUCK_DELAY_MS, TimeUnit.MILLISECONDS)
        }
    }

    private fun releaseWhenQuiet() {
        if (mode() == DUCK_ALWAYS) return
        if (!EspeakAudio.idle() || engineSpeaking()) {
            release = executor.schedule(::releaseWhenQuiet, UNDUCK_DELAY_MS, TimeUnit.MILLISECONDS)
            return
        }
        abandon()
    }

    private fun mode(): Int = NvdaOptions.int("audio.audioDuckingMode")

    private fun request() {
        if (focus != null) return
        val wanted = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setOnAudioFocusChangeListener { change ->
                // Another app took the focus for good. Ask again with the next announcement.
                if (change == AudioManager.AUDIOFOCUS_LOSS) executor.execute { focus = null }
            }
            .build()
        if (manager?.requestAudioFocus(wanted) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = wanted
    }

    private fun abandon() {
        release?.cancel(false)
        release = null
        focus?.let { manager?.abandonAudioFocusRequest(it) }
        focus = null
    }

    private val SELECTABLE = buildSet {
        add(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        add(AudioDeviceInfo.TYPE_USB_DEVICE)
        add(AudioDeviceInfo.TYPE_USB_HEADSET)
        add(AudioDeviceInfo.TYPE_HDMI)
        add(AudioDeviceInfo.TYPE_LINE_ANALOG)
        add(AudioDeviceInfo.TYPE_DOCK)
        add(AudioDeviceInfo.TYPE_HEARING_AID)
        add(BLE_HEADSET)
        add(BLE_SPEAKER)
    }

    // AudioDeviceInfo.TYPE_BLE_HEADSET and TYPE_BLE_SPEAKER, which need API 31 by name.
    private const val BLE_HEADSET = 26
    private const val BLE_SPEAKER = 27
}
