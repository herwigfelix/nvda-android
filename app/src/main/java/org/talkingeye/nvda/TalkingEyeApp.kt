package org.talkingeye.nvda

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets

/**
 * Direct-Boot safe Application entry point.
 *
 * Chaquopy's default PyApplication immediately accesses credential-encrypted filesDir inside
 * Application.onCreate(), which fails before the first unlock (BFU). This class starts Python
 * when user storage is unlocked and defers it cleanly until ACTION_USER_UNLOCKED during Direct Boot.
 */
class TalkingEyeApp : Application() {

    override fun onCreate() {
        super.onCreate()
        DeviceStorage.ensurePythonStarted(this)
        registerActivityLifecycleCallbacks(KeepClearOfSystemBars)
    }

    /**
     * From Android 15 on, an app draws under the status and navigation bars. These screens are
     * plain lists, and a control under the clock or the gesture handle is hard to touch, so every
     * screen keeps its content clear of the bars, the camera cutout and the keyboard.
     */
    private object KeepClearOfSystemBars : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
            val content = activity.findViewById<View>(android.R.id.content) ?: return
            content.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or
                        WindowInsets.Type.displayCutout() or
                        WindowInsets.Type.ime(),
                )
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                WindowInsets.CONSUMED
            }
        }

        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
