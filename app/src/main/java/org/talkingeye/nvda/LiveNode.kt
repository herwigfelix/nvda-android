package org.talkingeye.nvda

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** An element of the screen for [FocusRules]. Reads from the app only what is asked for, and once. */
internal class LiveNode private constructor(
    val info: AccessibilityNodeInfo,
    knownParent: LiveNode?,
    private val source: Source,
) : UiNode {

    /** What only the service can tell about an element. */
    interface Source {
        fun isActionable(node: AccessibilityNodeInfo): Boolean
        fun isSilenced(node: AccessibilityNodeInfo): Boolean
    }

    constructor(info: AccessibilityNodeInfo, source: Source) : this(info, null, source)

    override val parent: LiveNode? by lazy(LazyThreadSafetyMode.NONE) {
        knownParent ?: read { info.parent }?.let { LiveNode(it, null, source) }
    }
    override val children: List<LiveNode> by lazy(LazyThreadSafetyMode.NONE) {
        (0 until info.childCount).mapNotNull { index -> read { info.getChild(index) }?.let { LiveNode(it, this, source) } }
    }
    override val visible: Boolean by lazy(LazyThreadSafetyMode.NONE) { info.isVisibleToUser && !source.isSilenced(info) }
    override val actionable: Boolean by lazy(LazyThreadSafetyMode.NONE) {
        // Android does not tell when a button becomes clickable, so what it kept may be out of date.
        source.isActionable(info) ||
            (info.className?.endsWith("Button") == true && read { info.refresh() } == true && source.isActionable(info))
    }
    override val clickable: Boolean get() = info.isClickable
    override val longClickable: Boolean get() = info.isLongClickable
    override val focusable: Boolean get() = info.isFocusable
    override val scrollable: Boolean get() = info.isScrollable
    override val hasRange: Boolean get() = info.rangeInfo != null
    override val checkable: Boolean get() = info.isCheckable
    override val editable: Boolean get() = info.isEditable
    override val label: String? by lazy(LazyThreadSafetyMode.NONE) { NodeTextHelper.extractOwnLabel(info) }
    override val hasDescription: Boolean get() = !info.contentDescription.isNullOrBlank()
    override val hasState: Boolean get() = !NodeActions.stateOf(info).isNullOrBlank()
    override val hasActions: Boolean get() = info.actionList.any { it.id > LAST_STANDARD_ACTION && !it.label.isNullOrBlank() }
    override val isList: Boolean by lazy(LazyThreadSafetyMode.NONE) {
        val name = info.className?.toString().orEmpty()
        LIST_CLASSES.any { name.endsWith(it) } || (info.collectionInfo != null && info.isScrollable)
    }
    override val isWeb: Boolean by lazy(LazyThreadSafetyMode.NONE) { WebContext.chromeRole(info) != null }
    override val isWebView: Boolean get() = NodeTextHelper.isWebViewClassName(info.className)
    override val ignored: Boolean get() = WebContext.isBullet(info)
    override val packageName: String? get() = info.packageName?.toString()
    override val viewId: String? get() = info.viewIdResourceName?.substringAfterLast('/')
    override val bounds: IntArray by lazy(LazyThreadSafetyMode.NONE) {
        Rect().also { info.getBoundsInScreen(it) }.let { intArrayOf(it.left, it.top, it.right, it.bottom) }
    }

    override fun equals(other: Any?): Boolean = other is LiveNode && other.info == info
    override fun hashCode(): Int = info.hashCode()

    private inline fun <T> read(block: () -> T?): T? = try {
        block()
    } catch (_: Throwable) {
        null
    }

    private companion object {
        /** Ids above belong to the resources of an app: its own actions. */
        const val LAST_STANDARD_ACTION = 0x02000000
        val LIST_CLASSES = listOf("RecyclerView", "ListView", "GridView")
    }
}
