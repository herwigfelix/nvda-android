package org.talkingeye.nvda.settings

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import com.chaquo.python.Python
import org.json.JSONArray
import org.json.JSONObject
import org.talkingeye.nvda.DiagnosticLog
import org.talkingeye.nvda.R

/**
 * A panel drawn from its description in python/android_settings.py.
 *
 * The description names NVDA's configuration keys and carries NVDA's own labels, so this only
 * turns each row into a control on the [SettingsDraft].
 */
object OptionPanel {

    fun createView(context: Context, draft: SettingsDraft, category: String): View {
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fill(column, draft, category)
        return column
    }

    /** Add a category's rows and its closing note to a panel that has rows of its own. */
    fun fill(column: LinearLayout, draft: SettingsDraft, category: String) {
        val context = column.context
        if (!draft.isAvailable) {
            column.addView(SettingsControls.paragraph(context, context.getString(R.string.settings_needs_reader)))
            return
        }
        val panel = try {
            JSONObject(module().callAttr("panel", category).toString())
        } catch (problem: Throwable) {
            DiagnosticLog.add("panel $category failed: $problem")
            column.addView(SettingsControls.paragraph(context, problem.toString()))
            return
        }
        val rows = panel.getJSONArray("rows")
        for (index in 0 until rows.length()) {
            column.addView(row(column, draft, category, rows.getJSONObject(index)), wide())
        }
        val note = panel.optString("note")
        if (note.isNotEmpty()) column.addView(SettingsControls.paragraph(context, note), wide())
    }

    private fun row(column: LinearLayout, draft: SettingsDraft, category: String, row: JSONObject): View {
        val context = column.context
        val key = row.getString("key")
        val label = row.getString("label")
        val low = row.getInt("low")
        val high = row.getInt("high")
        return when (val kind = row.getString("kind")) {
            "check" -> SettingsControls.switchRow(context, label, draft.getBoolean(key, false)) { draft.set(key, it) }
            "number" -> if (high - low <= SLIDER_RANGE) {
                SettingsControls.sliderRow(context, label, draft.getInt(key, low), low, high) { draft.set(key, it) }
            } else {
                SettingsControls.numericRow(context, label, draft.getInt(key, low), low, high) { draft.set(key, it) }
            }
            "choice" -> {
                val current = draft.getString(key, "")
                var options = pairs(row.getJSONArray("options"))
                if (options.none { it.first == current }) {
                    // An output device that is not connected now. Its name follows the type.
                    options = options + (current to current.substringAfter(':'))
                }
                SettingsControls.namedChoiceRow(context, label, options, current) { draft.set(key, it) }
            }
            "multi" -> multiRow(context, label, pairs(row.getJSONArray("options")), draft, key)
            "text" -> textRow(context, label, draft, key)
            "action" -> SettingsControls.actionButton(context, label) {}.also { button ->
                button.setOnClickListener { runAction(column, draft, category, key, button) }
            }
            else -> SettingsControls.paragraph(context, "$label ($kind)")
        }
    }

    /** A button that shows what is selected and opens a list in which several can be. */
    private fun multiRow(
        context: Context,
        label: String,
        options: List<Pair<String, String>>,
        draft: SettingsDraft,
        key: String,
    ): Button {
        val button = SettingsControls.actionButton(context, label) {}
        fun chosen() = draft.getString(key, "").split(",").toSet()
        fun show() = SettingsControls.updateChoice(
            button,
            label,
            options.filter { it.first in chosen() }.joinToString(", ") { it.second },
        )
        show()
        button.setOnClickListener {
            val before = chosen()
            val checked = BooleanArray(options.size) { options[it].first in before }
            AlertDialog.Builder(context)
                .setTitle(label)
                .setMultiChoiceItems(options.map { it.second }.toTypedArray(), checked) { _, which, on ->
                    checked[which] = on
                }
                .setPositiveButton(R.string.settings_ok) { _, _ ->
                    draft.set(key, options.filterIndexed { index, _ -> checked[index] }.joinToString(",") { it.first })
                    show()
                }
                .setNegativeButton(R.string.settings_cancel, null)
                .show()
        }
        return button
    }

    private fun textRow(context: Context, label: String, draft: SettingsDraft, key: String): Button {
        val button = SettingsControls.actionButton(context, label) {}
        fun show() = SettingsControls.updateChoice(button, label, draft.getString(key, ""))
        show()
        button.setOnClickListener {
            val field = EditText(context).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                hint = label
                setText(draft.getString(key, ""))
            }
            AlertDialog.Builder(context)
                .setTitle(label)
                .setView(field)
                .setPositiveButton(R.string.settings_ok) { _, _ ->
                    draft.set(key, field.text.toString().trim())
                    show()
                }
                .setNegativeButton(R.string.settings_cancel, null)
                .show()
            field.requestFocus()
        }
        return button
    }

    /** What an action does depends on the values beside it, so they are saved first. */
    private fun runAction(
        column: LinearLayout,
        draft: SettingsDraft,
        category: String,
        key: String,
        button: Button,
    ) {
        val context = column.context
        val saved = draft.apply()
        val message = if (!saved.ok) {
            saved.summary()
        } else {
            try {
                module().callAttr("action", key).toString()
            } catch (problem: Throwable) {
                problem.toString()
            }
        }
        draft.reload(category)
        val position = column.indexOfChild(button)
        column.removeAllViews()
        fill(column, draft, category)
        AlertDialog.Builder(context)
            .setMessage(message)
            .setPositiveButton(R.string.settings_ok, null)
            .setOnDismissListener {
                SettingsControls.restoreAccessibilityFocus(null, column.getChildAt(position))
            }
            .show()
    }

    private fun pairs(options: JSONArray): List<Pair<String, String>> =
        List(options.length()) { options.getJSONArray(it).run { getString(0) to getString(1) } }

    private fun module() = Python.getInstance().getModule("android_settings")

    private fun wide() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    )

    /** A slider is only useful when a single step on it is no more than one percent. */
    private const val SLIDER_RANGE = 100
}
