package org.talkingeye.nvda

import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/** Something else than a tap that can be done with the focused element. */
internal class NodeAction(val label: String, val node: AccessibilityNodeInfo, val id: Int)

/** The actions an app offers for an element, and the controls of a row that is read as one. */
internal object NodeActions {

    fun stateOf(node: AccessibilityNodeInfo): CharSequence? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) node.stateDescription else null

    fun of(row: LiveNode, text: (Int) -> String): List<NodeAction> {
        val out = ArrayList<NodeAction>()
        fun add(label: String?, node: AccessibilityNodeInfo, id: Int) {
            if (!label.isNullOrBlank() && out.none { it.label == label }) out.add(NodeAction(label.trim(), node, id))
        }
        if (FocusRules.isCollapsed(row)) {
            for (control in FocusRules.controls(row).map { it as LiveNode }) {
                if (control.clickable) add(control.label, control.info, AccessibilityNodeInfo.ACTION_CLICK)
                if (control.hasRange) {
                    add(text(R.string.action_seek_forward), control.info, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    add(text(R.string.action_seek_backward), control.info, AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                }
            }
        }
        for (control in FocusRules.cardControls(row).map { it as LiveNode }) {
            add(control.label, control.info, if (control.clickable) AccessibilityNodeInfo.ACTION_CLICK else AccessibilityNodeInfo.ACTION_LONG_CLICK)
        }
        for (action in row.info.actionList) {
            when (action.id) {
                // The double tap itself.
                AccessibilityNodeInfo.ACTION_CLICK -> Unit
                AccessibilityNodeInfo.ACTION_EXPAND -> add(text(R.string.action_expand), row.info, action.id)
                AccessibilityNodeInfo.ACTION_COLLAPSE -> add(text(R.string.action_collapse), row.info, action.id)
                AccessibilityNodeInfo.ACTION_DISMISS -> add(text(R.string.action_dismiss), row.info, action.id)
                else -> add(action.label?.toString(), row.info, action.id)
            }
        }
        return out
    }
}
