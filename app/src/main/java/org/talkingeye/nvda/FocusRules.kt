package org.talkingeye.nvda

/** What the focus rules need to know about an element. Keeps them testable without a phone. */
internal interface UiNode {
    val parent: UiNode?
    val children: List<UiNode>
    val visible: Boolean

    /** Takes the focus because something can be done with it. */
    val actionable: Boolean
    val clickable: Boolean
    val longClickable: Boolean
    val focusable: Boolean
    val scrollable: Boolean
    val hasRange: Boolean
    val checkable: Boolean
    val editable: Boolean

    /** Its own words, not those of the elements inside it. */
    val label: String?
    val hasDescription: Boolean
    val hasState: Boolean
    val hasActions: Boolean

    /** A list or grid whose direct children are its rows. */
    val isList: Boolean
    val isWeb: Boolean
    val isWebView: Boolean

    /** Never read, such as the bullet in front of a web list's item. */
    val ignored: Boolean
    val packageName: String?
    val viewId: String?

    /** Left, top, right, bottom on the screen. */
    val bounds: IntArray
}

/**
 * Which elements a swipe or a finger stops at, and in which order, after TalkOver:
 *
 * - An element inside which others can be focused is a stop only when it has words left to say.
 * - A row of a list is one stop, with the texts in it.
 * - A row that one of its parts describes completely, such as a WhatsApp voice message, is one stop,
 *   and its buttons become actions (TalkOver's CollapsedControlRow).
 * - A card, such as a video on YouTube, whose whole area is one described element with buttons laid
 *   over it, is one stop as well, and those buttons become its actions. So do the small buttons below
 *   the text of a post.
 * - What an app draws around its list is read before or after the list and never in the middle of
 *   it (TalkOver's FlickReadingOrder).
 */
internal object FocusRules {

    private const val MAX_DEPTH = 40
    private const val MAX_NODES = 800
    private const val MAX_CLIMB = 12
    private const val SPEAK_BUDGET = 200
    private const val DESCRIBER_DEPTH = 2
    private const val DESCRIBER_COVERAGE_PERCENT = 25
    private const val CONTROL_DEPTH = 8
    private const val MAX_COLLAPSED_CONTROLS = 4
    private const val CARD_COVERAGE_PERCENT = 90
    private const val CARD_DEPTH = 4
    private const val MAX_CARD_CONTROLS = 10
    private const val POST_TEXT_PERCENT = 80
    private const val POST_BUTTON_PERCENT = 40
    private const val MIN_POST_BUTTONS = 3

    /** A row higher than this part of its list is a page in a list's clothes. */
    private const val MAX_ROW_PERCENT = 60

    /** WhatsApp's picture beside a chat: the row's own actions already do all it does. */
    private const val WHATSAPP = "com.whatsapp"
    private const val WHATSAPP_ROW = "contact_row_container"
    private val WHATSAPP_PICTURES = setOf("contact_selector", "contact_photo", "parent_stack_photo")

    // Single elements

    fun isStop(node: UiNode): Boolean {
        if (!node.visible || node.ignored || isDuplicate(node) || cardFor(node) != null) return false
        if (node.actionable) return actionableIsStop(node)
        if (isRow(node)) return true
        return node.label != null && !isCovered(node)
    }

    private fun actionableIsStop(node: UiNode): Boolean {
        if (node.isWeb || node.isWebView) return true
        if (node.scrollable && node.children.isNotEmpty()) return node.label != null
        if (hasOwnWords(node) || node.hasRange || node.editable) return true
        if (node.children.isEmpty()) return node.clickable || node.longClickable || node.hasActions
        // Without words it gives way to what can be focused inside it. If there is nothing, it is
        // an unlabelled button, and that must stay within reach.
        return hasWordsInside(node, intArrayOf(0)) || !hasActionableInside(node, intArrayOf(0))
    }

    private fun hasOwnWords(node: UiNode): Boolean = node.label != null || node.hasState || node.checkable

    private fun hasWordsInside(node: UiNode, budget: IntArray): Boolean = node.children.any { child ->
        budget[0]++ < SPEAK_BUDGET && child.visible && !child.actionable && !child.ignored &&
            (hasOwnWords(child) || hasWordsInside(child, budget))
    }

    private fun hasActionableInside(node: UiNode, budget: IntArray): Boolean = node.children.any { child ->
        budget[0]++ < SPEAK_BUDGET && child.visible && (child.actionable || hasActionableInside(child, budget))
    }

    /** A row of a list that nothing can be done with, but whose texts belong together. */
    private fun isRow(node: UiNode): Boolean {
        if (node.isWeb || node.scrollable || node.children.isEmpty()) return false
        val list = node.parent ?: return false
        if (!list.isList || list.isWeb) return false
        val listHeight = list.bounds[3] - list.bounds[1]
        val height = node.bounds[3] - node.bounds[1]
        return height * 100 <= listHeight * MAX_ROW_PERCENT &&
            (hasOwnWords(node) || hasWordsInside(node, intArrayOf(0)))
    }

    /** Whether the texts inside [node] are read with it instead of on their own. */
    fun covers(node: UiNode): Boolean =
        !node.scrollable && !node.isWebView && (node.actionable || isRow(node))

    private fun isCovered(node: UiNode): Boolean = ancestors(node).any { covers(it) }

    private fun ancestors(node: UiNode): Sequence<UiNode> = generateSequence(node.parent) { it.parent }.take(MAX_DEPTH)

    private fun isDuplicate(node: UiNode): Boolean =
        node.viewId in WHATSAPP_PICTURES && node.packageName?.startsWith(WHATSAPP) == true &&
            ancestors(node).take(4).any { it.viewId == WHATSAPP_ROW && it.actionable }

    // Rows whose controls are offered as actions

    /** Whether [row] is one stop that speaks for the controls inside it. */
    fun isCollapsed(row: UiNode): Boolean {
        if (!row.actionable || row.isWeb || row.scrollable || row.children.isEmpty()) return false
        if (row.label != null || row.hasState) return false
        val describer = describer(row, row.bounds, DESCRIBER_DEPTH) ?: return false
        val inside = controls(describer)
        // Without a tap of its own the row takes that of a button, so it must be clear which one. Of the
        // two below a notice one may well be "Dismiss".
        if (!row.clickable && inside.size > 1 && inside.none { it.hasRange }) return false
        return inside.size in 1..MAX_COLLAPSED_CONTROLS && controls(row).size == inside.size
    }

    private fun describer(node: UiNode, row: IntArray, depth: Int): UiNode? {
        for (child in node.children) {
            if (!child.visible || takesInput(child)) continue
            if (child.hasDescription && covered(row, child.bounds) >= DESCRIBER_COVERAGE_PERCENT) return child
            if (depth > 1) describer(child, row, depth - 1)?.let { return it }
        }
        return null
    }

    /** How much of [outer] lies under [inner], in percent. */
    private fun covered(outer: IntArray, inner: IntArray): Long {
        val area = (outer[2] - outer[0]).toLong() * (outer[3] - outer[1])
        val width = (minOf(outer[2], inner[2]) - maxOf(outer[0], inner[0])).coerceAtLeast(0).toLong()
        val height = (minOf(outer[3], inner[3]) - maxOf(outer[1], inner[1])).coerceAtLeast(0)
        return if (area <= 0) 0 else width * height * 100 / area
    }

    private fun takesInput(node: UiNode): Boolean =
        node.clickable || node.longClickable || node.focusable || node.hasRange || node.editable || node.checkable

    /** The controls inside [row], the ones nearest to it first: pause comes before the speed. */
    fun controls(row: UiNode): List<UiNode> {
        val found = ArrayList<UiNode>()
        var level = row.children
        var depth = 0
        while (level.isNotEmpty() && depth++ < CONTROL_DEPTH) {
            val next = ArrayList<UiNode>()
            for (node in level) {
                if (!node.visible) continue
                val usable = node.clickable || node.longClickable || node.hasRange || node.editable || node.checkable
                // A frame without a name around a named button is not a control of its own.
                if (usable && (node.label != null || node.children.isEmpty())) found.add(node) else next.addAll(node.children)
            }
            level = next
        }
        return found
    }

    /** What a double tap on a collapsed row means: its play button and not its slider. */
    fun primaryControl(row: UiNode): UiNode? {
        val clickable = controls(row).filter { it.clickable }
        return clickable.firstOrNull { it.label != null } ?: clickable.firstOrNull()
    }

    // Cards

    /** A group in which [main] speaks for [controls], and for all the rest as well when it [covers] the group. */
    private class Card(val main: UiNode, val controls: List<UiNode>, val covers: Boolean)

    private fun card(group: UiNode): Card? {
        if (group.actionable || group.isWeb || group.scrollable || group.children.size < 2) return null
        if ((sequenceOf(group) + ancestors(group)).take(CARD_DEPTH).none { it.parent?.isList == true }) return null
        val main = group.children.firstOrNull {
            it.visible && it.clickable && it.hasDescription && covered(group.bounds, it.bounds) >= CARD_COVERAGE_PERCENT
        } ?: return post(group)
        // With those that the edge of the screen cuts off: they work all the same.
        val controls = group.children.filter { it != main }.flatMap { listOf(it) + inside(it) }.filter {
            val cutOff = it.bounds[1] >= group.bounds[3] || it.bounds[3] <= group.bounds[1]
            (it.visible || cutOff) && takesInput(it)
        }
        return Card(main, controls, covers = true).takeIf { controls.size in 1..MAX_CARD_CONTROLS && controls.all(::isButton) }
    }

    /** A text over the whole width with a row of small buttons, such as a post on YouTube. */
    private fun post(group: UiNode): Card? {
        val (wide, small) = group.children.filter { it.visible && it.clickable }.partition { widthPercent(it, group) >= POST_TEXT_PERCENT }
        val main = wide.singleOrNull()?.takeIf { it.label != null } ?: return null
        val buttonsOnly = small.all { isButton(it) && it.children.isEmpty() && widthPercent(it, group) <= POST_BUTTON_PERCENT }
        return Card(main, small, covers = false).takeIf { buttonsOnly && small.size in MIN_POST_BUTTONS..MAX_CARD_CONTROLS }
    }

    private fun isButton(node: UiNode): Boolean = node.label != null && (node.clickable || node.longClickable) &&
        !node.hasRange && !node.editable && !node.checkable && !node.scrollable

    private fun widthPercent(node: UiNode, group: UiNode): Int =
        (node.bounds[2] - node.bounds[0]) * 100 / (group.bounds[2] - group.bounds[0]).coerceAtLeast(1)

    private fun inside(node: UiNode, depth: Int = 0): List<UiNode> =
        if (depth >= CONTROL_DEPTH) emptyList() else node.children.flatMap { listOf(it) + inside(it, depth + 1) }

    /** The element that speaks for [node] because both are in the same card. */
    private fun cardFor(node: UiNode): UiNode? {
        val card = ancestors(node).take(CARD_DEPTH).firstNotNullOfOrNull { card(it) } ?: return null
        return card.main.takeIf { it != node && (card.covers || node in card.controls) }
    }

    /** The buttons of the card that [main] speaks for. */
    fun cardControls(main: UiNode): List<UiNode> =
        main.parent?.let { card(it) }?.takeIf { it.main == main }?.controls.orEmpty()

    // The screen

    /** The stops below [root], in reading order. [visited] counts the elements looked at. */
    fun stops(root: UiNode, visited: IntArray = intArrayOf(0)): List<UiNode> {
        val out = ArrayList<UiNode>()
        collect(root, out, false, 0, visited)
        return around(mainList(out), out)
    }

    /** The stops inside [container] without itself, in the order the app gives them. */
    fun stopsInside(container: UiNode): List<UiNode> {
        val out = ArrayList<UiNode>()
        val budget = intArrayOf(0)
        val inside = covers(container)
        for (child in container.children) collect(child, out, inside, 1, budget)
        return out
    }

    private fun collect(node: UiNode, out: MutableList<UiNode>, covered: Boolean, depth: Int, budget: IntArray) {
        if (depth >= MAX_DEPTH || budget[0]++ >= MAX_NODES || !node.visible || isDuplicate(node)) return
        val card = card(node)
        if (card != null) {
            for (child in node.children) {
                if (child == card.main) out.add(child)
                else if (!card.covers && child !in card.controls) collect(child, out, covered, depth + 1, budget)
            }
            return
        }
        val row = !node.actionable && !covered && isRow(node)
        val stop = !node.ignored &&
            if (node.actionable) actionableIsStop(node) else row || (!covered && node.label != null)
        if (stop) out.add(node)
        if (stop && isCollapsed(node)) return
        val covers = !node.scrollable && !node.isWebView && (node.actionable || row)
        for (child in node.children) collect(child, out, covered || covers, depth + 1, budget)
    }

    /** The element to focus for a finger or an input focus on [node], or null when it has none. */
    fun target(node: UiNode): UiNode? {
        cardFor(node)?.let { return it }
        val chain = (sequenceOf(node) + ancestors(node)).take(MAX_CLIMB).toList()
        chain.firstOrNull { it.actionable && isCollapsed(it) }?.let { return it }
        for ((index, candidate) in chain.withIndex()) {
            // The area behind the rows of a list is not worth a word.
            if (candidate.scrollable && !candidate.isWeb && (index > 0 || candidate.children.isNotEmpty())) return null
            if (isStop(candidate)) return candidate
        }
        return null
    }

    /** The list that makes up the screen: the largest one with at least two stops in it. */
    private fun mainList(stops: List<UiNode>): UiNode? {
        val counts = LinkedHashMap<UiNode, Int>()
        for (stop in stops) {
            val list = ancestors(stop).lastOrNull { it.scrollable && it.isList && !it.isWeb } ?: continue
            counts[list] = (counts[list] ?: 0) + 1
        }
        return counts.filterValues { it >= 2 }.keys.maxByOrNull { list ->
            (list.bounds[2] - list.bounds[0]).toLong() * (list.bounds[3] - list.bounds[1])
        }
    }

    private fun around(list: UiNode?, stops: List<UiNode>): List<UiNode> {
        if (list == null) return stops
        val area = list.bounds
        val inside = stops.filter { stop -> stop == list || ancestors(stop).any { it == list } }
        val outside = stops - inside.toSet()
        // Beside a second column nothing is above or below the list.
        if (outside.any { it.bounds[2] <= area[0] || it.bounds[0] >= area[2] }) return stops
        val middle = (area[1] + area[3]) / 2
        val (above, below) = outside.partition { (it.bounds[1] + it.bounds[3]) / 2 < middle }
        return byRows(above) + inside + byRows(below)
    }

    /** From top to bottom, and from left to right what stands beside each other. */
    private fun byRows(stops: List<UiNode>): List<UiNode> {
        val rows = ArrayList<MutableList<UiNode>>()
        for (stop in stops.sortedBy { it.bounds[1] }) {
            val row = rows.lastOrNull()
            if (row != null && beside(row.first().bounds, stop.bounds)) row.add(stop) else rows.add(mutableListOf(stop))
        }
        return rows.flatMap { row -> row.sortedBy { it.bounds[0] } }
    }

    /** Whether the middle of each is at the height of the other. */
    private fun beside(a: IntArray, b: IntArray): Boolean =
        (a[1] + a[3]) / 2 in b[1]..b[3] && (b[1] + b[3]) / 2 in a[1]..a[3]
}
