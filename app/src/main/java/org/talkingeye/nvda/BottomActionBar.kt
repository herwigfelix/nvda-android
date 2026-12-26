package org.talkingeye.nvda

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.database.ContentObserver
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.WindowManager.LayoutParams
import kotlin.math.abs

/** What the bottom bar can do. [commandId] is the same command a gesture would run. */
internal enum class BottomAction(val commandId: String?, val labelRes: Int) {
    CANCEL(null, R.string.bottom_bar_cancel),
    BACK("BACK", R.string.bottom_bar_back),
    HOME("HOME", R.string.bottom_bar_home),
    OVERVIEW("OVERVIEW", R.string.bottom_bar_overview),
    NOTIFICATIONS("NOTIFICATIONS", R.string.bottom_bar_notifications),
    QUICK_SETTINGS("QUICK_SETTINGS", R.string.bottom_bar_quick_settings),
}

/** The arithmetic of the bar, without any Android in it. */
internal object BottomActionModel {

    private val UNLOCKED = listOf(
        BottomAction.CANCEL,
        BottomAction.BACK,
        BottomAction.HOME,
        BottomAction.OVERVIEW,
        BottomAction.NOTIFICATIONS,
        BottomAction.QUICK_SETTINGS,
    )

    /** On the lock screen only Back makes sense, and the way past it is Cancel again. */
    private val LOCKED = listOf(BottomAction.CANCEL, BottomAction.BACK, BottomAction.CANCEL)

    /**
     * The positions from the bottom edge upwards. The first one is Cancel, so a touch that only
     * grazes the edge does nothing.
     */
    fun actions(locked: Boolean): List<BottomAction> = if (locked) LOCKED else UNLOCKED

    /** The position for a finger that moved [dragPx] up, or -1 while it has not left the edge. */
    fun positionFor(dragPx: Float, slopPx: Float, stepPx: Float, count: Int): Int {
        if (count <= 0 || stepPx <= 0f || dragPx < slopPx) return -1
        return ((dragPx - slopPx) / stepPx).toInt().coerceIn(0, count - 1)
    }

    /** The strip along the bottom edge, centred, in screen pixels. */
    fun stripBounds(screenW: Int, screenH: Int, stripW: Int, stripH: Int): Rect4 {
        val width = stripW.coerceIn(0, screenW)
        val left = (screenW - width) / 2
        return Rect4(left, screenH - stripH.coerceIn(0, screenH), left + width, screenH)
    }

    data class Rect4(val left: Int, val top: Int, val right: Int, val bottom: Int)
}

/**
 * TalkOver's bottom action chooser: put a finger on the middle of the bottom edge, pull it up, and
 * the actions are spoken one after the other (Cancel, Back, Home, Recent apps, Notifications, Quick
 * settings). Lifting the finger runs the one spoken last.
 *
 * TalkOver watches the raw touches through TouchInteractionController, which means recognising
 * every gesture itself. This port leaves gestures to Android, so it gets the finger another way:
 *  - a small invisible overlay window lies over the middle of the bottom edge;
 *  - [ReaderService] excludes that strip from gesture detection (Android 11+), so a finger landing
 *    there is touch exploration at once, however fast it moves, and reaches the window as hover;
 *  - while the finger is down the window covers the whole screen, so it keeps receiving it.
 * On Android 8 to 10 the strip cannot be excluded: there the finger has to rest on the edge for a
 * moment first, or Android takes the movement for a swipe up.
 *
 * Everything here runs on the main thread.
 */
internal class BottomActionBar(
    private val service: AccessibilityService,
    private val callbacks: Callbacks,
) {

    interface Callbacks {
        fun isDeviceLocked(): Boolean
        fun onSelected(action: BottomAction, position: Int, count: Int)
        fun onPerform(action: BottomAction)

        /** Pulled up and then abandoned, for example by a second finger. */
        fun onAborted()

        /** The strip changed: gesture detection has to leave this rectangle alone, or nothing. */
        fun onStripChanged(bounds: Rect?)
    }

    private enum class State { IDLE, ARMED, ACTIVE, DECLINED }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager: WindowManager? by lazy {
        service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    }
    private val slop = ViewConfiguration.get(service).scaledTouchSlop.toFloat()

    private var view: TouchView? = null
    private var params: LayoutParams? = null
    private var strip: Rect? = null
    private var enabled = false
    private var suspended = false
    private var expanded = false
    private var state = State.IDLE
    private var downX = 0f
    private var downY = 0f
    private var position = -1
    private var actions: List<BottomAction> = emptyList()
    private val giveUp = Runnable { abort() }

    /** Changing the navigation mode does not always arrive as a configuration change. */
    private val navigationModeObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) = onConfigurationChanged()
    }

    @Volatile
    private var engagedUntil = 0L

    /** True while the bar owns the finger, so hover events for what lies underneath are noise. */
    fun ownsTouch(): Boolean = engagedUntil == Long.MAX_VALUE ||
        SystemClock.elapsedRealtime() < engagedUntil

    fun setEnabled(value: Boolean) {
        enabled = value
        sync()
    }

    /** Take the strip away while a touch is meant for the app, as with the pass-through command. */
    fun setSuspended(value: Boolean) {
        if (suspended == value) return
        suspended = value
        sync()
    }

    /** The screen turned, or the navigation mode changed. */
    fun onConfigurationChanged() {
        if (view == null) return
        reset()
        layout()
    }

    fun onTouchInteractionStart() {
        if (state == State.DECLINED) reset()
    }

    /** All fingers are off the screen, whatever happened before. */
    fun onTouchInteractionEnd() {
        if (state == State.ACTIVE) finish() else reset()
    }

    fun destroy() {
        enabled = false
        sync()
    }

    private fun sync() {
        if (enabled && !suspended) show() else hide()
    }

    private fun show() {
        if (view != null) return
        val wm = windowManager ?: return
        val touchView = TouchView(service)
        val layoutParams = LayoutParams().apply {
            type = LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            flags = LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_LAYOUT_NO_LIMITS
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.TOP or Gravity.LEFT
            title = "NVDA bottom bar"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val bounds = stripBounds()
        applyStrip(layoutParams, bounds)
        try {
            wm.addView(touchView, layoutParams)
            view = touchView
            params = layoutParams
            expanded = false
            strip = bounds
            callbacks.onStripChanged(bounds)
            service.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(NAVIGATION_MODE),
                false,
                navigationModeObserver,
            )
            DiagnosticLog.info("bottomBar shown $bounds")
        } catch (t: Throwable) {
            DiagnosticLog.add("bottomBar show failed: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    private fun hide() {
        val shown = view ?: return
        mainHandler.removeCallbacks(giveUp)
        state = State.IDLE
        position = -1
        engagedUntil = 0L
        view = null
        params = null
        expanded = false
        service.contentResolver.unregisterContentObserver(navigationModeObserver)
        try {
            windowManager?.removeViewImmediate(shown)
        } catch (t: Throwable) {
            DiagnosticLog.detailed("bottomBar remove ignored: ${t.javaClass.simpleName}")
        }
        callbacks.onStripChanged(null)
    }

    private fun screenSize(): Point {
        val size = Point()
        val wm = windowManager
        if (wm == null) {
            val metrics = service.resources.displayMetrics
            size.set(metrics.widthPixels, metrics.heightPixels)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            size.set(bounds.width(), bounds.height())
        } else {
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(size)
        }
        return size
    }

    private fun stripBounds(): Rect {
        val size = screenSize()
        val density = service.resources.displayMetrics.density
        // The Home button of a three-button navigation bar sits right here. A thinner strip leaves
        // it reachable, and a finger pulled in from the edge of the glass still crosses it.
        val heightDp = if (hasNavigationButtons()) STRIP_HEIGHT_BUTTONS_DP else STRIP_HEIGHT_DP
        val strip = BottomActionModel.stripBounds(
            size.x,
            size.y,
            (STRIP_WIDTH_DP * density).toInt(),
            (heightDp * density).toInt(),
        )
        return Rect(strip.left, strip.top, strip.right, strip.bottom)
    }

    private fun hasNavigationButtons(): Boolean = try {
        Settings.Secure.getInt(service.contentResolver, NAVIGATION_MODE, 0) != NAVIGATION_GESTURES
    } catch (_: Throwable) {
        true
    }

    private fun applyStrip(target: LayoutParams, bounds: Rect) {
        target.x = bounds.left
        target.y = bounds.top
        target.width = bounds.width()
        target.height = bounds.height()
    }

    private fun layout() {
        val shown = view ?: return
        val target = params ?: return
        if (expanded) {
            val size = screenSize()
            applyStrip(target, Rect(0, 0, size.x, size.y))
        } else {
            val bounds = stripBounds()
            applyStrip(target, bounds)
            if (bounds != strip) {
                strip = bounds
                callbacks.onStripChanged(bounds)
            }
        }
        try {
            windowManager?.updateViewLayout(shown, target)
        } catch (t: Throwable) {
            DiagnosticLog.add("bottomBar layout failed: ${t.javaClass.simpleName}")
        }
    }

    private fun setExpanded(value: Boolean) {
        if (expanded == value) return
        expanded = value
        layout()
    }

    private fun reset() {
        mainHandler.removeCallbacks(giveUp)
        state = State.IDLE
        position = -1
        engagedUntil = 0L
        setExpanded(false)
    }

    private fun onHover(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                // The finger can outrun the window while it grows; it is back now.
                mainHandler.removeCallbacks(giveUp)
                if (state == State.DECLINED) return
                if (state == State.IDLE) arm(event)
                track(event)
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                if (state == State.IDLE || state == State.DECLINED) return
                // Not proof of a lift: a second finger ends the hover too. Only the end of the
                // whole touch runs an action; when that does not follow, a finger is still down.
                DiagnosticLog.detailed("bottomBar hover exit $state")
                mainHandler.removeCallbacks(giveUp)
                mainHandler.postDelayed(giveUp, LIFT_MS)
            }
        }
    }

    private fun arm(event: MotionEvent) {
        state = State.ARMED
        downX = event.rawX
        downY = event.rawY
        position = -1
        actions = BottomActionModel.actions(callbacks.isDeviceLocked())
        engagedUntil = Long.MAX_VALUE
        setExpanded(true)
    }

    private fun track(event: MotionEvent) {
        if (state == State.ARMED && abs(event.rawX - downX) > slop * SIDEWAYS_SLOPS) {
            // Sideways along the edge: that is someone exploring, so give the finger back.
            state = State.DECLINED
            engagedUntil = 0L
            setExpanded(false)
            return
        }
        val step = STEP_DP * service.resources.displayMetrics.density
        var next = BottomActionModel.positionFor(downY - event.rawY, slop, step, actions.size)
        // Once pulled up, coming all the way back down is Cancel, not "nothing chosen yet".
        if (state == State.ACTIVE) next = next.coerceAtLeast(0)
        if (next < 0 || next == position) return
        state = State.ACTIVE
        position = next
        view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        callbacks.onSelected(actions[next], next, actions.size)
    }

    private fun finish() {
        val chosen = if (state == State.ACTIVE) actions.getOrNull(position) else null
        reset()
        // The lift itself makes the window underneath report hover; let that pass unspoken.
        engagedUntil = SystemClock.elapsedRealtime() + SETTLE_MS
        if (chosen != null) {
            DiagnosticLog.info("bottomBar perform ${chosen.name}")
            callbacks.onPerform(chosen)
        }
    }

    /**
     * A second finger came down: not this gesture any more.
     *
     * Nothing else happens until every finger is up, and then [reset] tidies up.
     */
    private fun abort() {
        val wasActive = state == State.ACTIVE
        mainHandler.removeCallbacks(giveUp)
        state = State.DECLINED
        position = -1
        DiagnosticLog.detailed("bottomBar aborted")
        if (wasActive) callbacks.onAborted()
    }

    private inner class TouchView(context: Context) : View(context) {
        init {
            // Unimportant views cannot send the event that Android waits for in onHoverEvent.
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        }

        /**
         * Android ends an exploration when the view reports the end of the hover, or 300 ms later
         * when no view does. That late end hits a second finger in the middle of its drag: the
         * drag then never finishes, and exploring by touch stays blocked on the whole screen.
         * So the exit has to be reported. The enter is not: there is nothing here to read.
         */
        override fun onHoverEvent(event: MotionEvent): Boolean {
            onHover(event)
            if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) {
                sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
            }
            return true
        }

        // Nothing to stop at when swiping from item to item.
        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.isVisibleToUser = false
        }

        @Suppress("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (state == State.ARMED || state == State.ACTIVE) abort()
            return false
        }
    }

    private companion object {
        const val STRIP_WIDTH_DP = 96f
        const val STRIP_HEIGHT_DP = 28f
        const val STRIP_HEIGHT_BUTTONS_DP = 10f
        const val STEP_DP = 47f
        const val SIDEWAYS_SLOPS = 3f
        const val NAVIGATION_MODE = "navigation_mode"
        const val NAVIGATION_GESTURES = 2

        /** The longest wait between the end of the hover and the end of the touch. */
        const val LIFT_MS = 250L
        const val SETTLE_MS = 150L
    }
}
