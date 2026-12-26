package org.talkingeye.nvda

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.abs
import kotlin.math.roundToInt

/** NVDA's full-screen magnifier, on Android's own magnification. */
internal class Magnifier(private val service: AccessibilityService) {

    enum class Source(val key: String) {
        NAVIGATOR("magnifier.followNavigatorObject"),
        FOCUS("magnifier.followSystemFocus"),
        MOUSE("magnifier.followMouse"),
    }

    private var active = false

    private val scale: Float get() = NvdaOptions.int("magnifier.zoom", 200) / 100f

    /** Follow the settings: switched on or off, or another zoom. */
    fun optionsChanged() {
        val wanted = NvdaOptions.bool("magnifier.enabled")
        val controller = service.magnificationController
        if (wanted) {
            // Setting it again when nothing changed would take back the user's own zoom gesture.
            if (!active || abs(controller.scale - scale) > 0.01f) controller.setScale(scale, true)
        } else if (active) {
            controller.reset(true)
        }
        active = wanted
    }

    fun release() {
        if (active) service.magnificationController.reset(false)
        active = false
    }

    /** Bring what has just been reached into view. */
    fun follow(source: Source, node: AccessibilityNodeInfo) {
        if (!active || !NvdaOptions.bool(source.key, true)) return
        val controller = service.magnificationController
        val screen = Rect().also { controller.magnificationRegion.getBounds(it) }
        if (screen.isEmpty) return
        // Android zooms out by itself when another app opens. NVDA's magnifier stays on.
        if (controller.scale < MAGNIFIED) controller.setScale(scale, false)
        val zoom = controller.scale
        val centerX = controller.centerX
        val centerY = controller.centerY
        // The bounds of an element are where it is seen now, so they change with every move of the
        // view, and those read earlier are from another view.
        if (!node.refresh()) return
        val seen = Rect().also { node.getBoundsInScreen(it) }
        if (seen.isEmpty) return
        val left = unmagnified(seen.left, centerX, screen.left, screen.right, zoom)
        val right = unmagnified(seen.right, centerX, screen.left, screen.right, zoom)
        val top = unmagnified(seen.top, centerY, screen.top, screen.bottom, zoom)
        val bottom = unmagnified(seen.bottom, centerY, screen.top, screen.bottom, zoom)
        val mode = NvdaOptions.text("magnifier.fullscreenMode", "center")
        controller.setCenter(
            center(mode, left, right, centerX, screen.left, screen.right, zoom),
            center(mode, top, bottom, centerY, screen.top, screen.bottom, zoom),
            false,
        )
    }

    /** Move the view by the panning step. Returns false when it is off. */
    fun pan(horizontal: Int, vertical: Int): Boolean {
        if (!active) return false
        val controller = service.magnificationController
        val screen = Rect().also { controller.magnificationRegion.getBounds(it) }
        val step = NvdaOptions.int("magnifier.panStep", 10) / 100f / controller.scale
        return controller.setCenter(
            controller.centerX + horizontal * screen.width() * step,
            controller.centerY + vertical * screen.height() * step,
            true,
        )
    }

    companion object {
        private const val MAGNIFIED = 1.01f

        /** Where a position seen on the magnified screen is on the screen without magnification. */
        fun unmagnified(seen: Int, center: Float, screenStart: Int, screenEnd: Int, zoom: Float): Int =
            (center + (seen - (screenStart + screenEnd) / 2f) / zoom).roundToInt()

        /**
         * The new centre of the view on one axis, so that the item from [start] to [end] is shown.
         * Android keeps the view inside the screen by itself.
         */
        fun center(
            mode: String,
            start: Int,
            end: Int,
            current: Float,
            screenStart: Int,
            screenEnd: Int,
            zoom: Float,
        ): Float {
            val middle = (start + end) / 2f
            val half = (screenEnd - screenStart) / zoom / 2f
            return when (mode) {
                "border" -> when {
                    // An item larger than the view is shown from its beginning.
                    end - start > half * 2 || start < current - half -> start + half
                    end > current + half -> end - half
                    else -> current
                }
                "relative" -> {
                    val share = (middle - screenStart) / (screenEnd - screenStart)
                    middle + half - share * half * 2
                }
                // What does not fit is shown from its beginning, where its text starts.
                else -> if (end - start > half * 2) start + half else middle
            }
        }
    }
}
