package org.talkingeye.nvda.settings

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import org.talkingeye.nvda.GesturePrefs
import org.talkingeye.nvda.R

/**
 * NVDA's Vision panel: the screen curtain and the highlighter.
 */
object VisionPanel {

    fun createView(context: Context, draft: SettingsDraft): View {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        column.addView(
            SettingsControls.switchRow(
                context,
                context.getString(R.string.nvda_touch_screen_curtain),
                draft.getBoolean("screenCurtain", GesturePrefs.screenCurtain(context)),
            ) { checked ->
                draft.set("screenCurtain", checked)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        OptionPanel.fill(column, draft, "vision")
        return column
    }
}
