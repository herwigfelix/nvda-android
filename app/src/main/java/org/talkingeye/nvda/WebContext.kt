package org.talkingeye.nvda

import android.view.accessibility.AccessibilityNodeInfo

/**
 * What NVDA says about the place of an element in a web page: the containers it is in, and its
 * table cell. Only what changed since the last element is said.
 *
 * Everything here costs calls into the browser, so it runs only for elements of a web page and
 * only for what the Document Formatting settings ask for.
 */
internal class WebContext {

    private var containers: List<AccessibilityNodeInfo> = emptyList()
    private var table: AccessibilityNodeInfo? = null
    private var row = -1
    private var column = -1
    private var headers: Headers? = null

    private class Headers(val rows: Map<Int, String>, val columns: Map<Int, String>)

    /** The words to say before [node]'s own description, in order. */
    @Synchronized
    fun enter(node: AccessibilityNodeInfo): List<String> {
        if (chromeRole(node) == null) {
            reset()
            return emptyList()
        }
        // The element itself comes first: a jump can end on a table, and a quote can be one element.
        val path = arrayListOf(node)
        var parent = parentOf(node)
        while (parent != null && path.size < MAX_DEPTH) {
            if (chromeRole(parent) == null) break
            path.add(parent)
            parent = parentOf(parent)
        }
        val known = containers
        val out = ArrayList<String>()
        for (container in path.asReversed()) {
            if (container in known) continue
            describe(container)?.let(out::add)
        }
        containers = path
        out.addAll(cell(node, path))
        return out
    }

    fun reset() {
        containers = emptyList()
        leaveTable()
    }

    private fun leaveTable() {
        table = null
        headers = null
        row = -1
        column = -1
    }

    private fun describe(container: AccessibilityNodeInfo): String? {
        val role = chromeRole(container) ?: return null
        val (option, phrase) = CONTAINERS[role] ?: return null
        if (!NvdaOptions.bool("documentFormatting.$option", true)) return null
        val words = ArrayList<String>(3)
        container.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(words::add)
        words.add(NvdaOptions.phrase(phrase))
        if (option == "reportLandmarks" && phrase != "region") words.add(NvdaOptions.phrase("landmark"))
        return words.joinToString(" ")
    }

    private fun cell(node: AccessibilityNodeInfo, path: List<AccessibilityNodeInfo>): List<String> {
        val owner = path.firstOrNull { chromeRole(it) in TABLES }
        if (owner == null || !NvdaOptions.bool("documentFormatting.reportTables", true)) {
            leaveTable()
            return emptyList()
        }
        val item = path.firstOrNull { chromeRole(it) in CELLS }?.collectionItemInfo
            ?: return emptyList()
        if (owner != table) {
            leaveTable()
            table = owner
        }
        val newRow = item.rowIndex != row
        val newColumn = item.columnIndex != column
        row = item.rowIndex
        column = item.columnIndex
        if (!newRow && !newColumn) return emptyList()

        val out = ArrayList<String>()
        val wanted = NvdaOptions.int("documentFormatting.reportTableHeaders", HEADERS_BOTH)
        if (wanted != 0 && chromeRole(node) !in HEADER_CELLS) {
            val known = headers ?: readHeaders(owner).also { headers = it }
            if (newRow && wanted != HEADERS_COLUMNS) known.rows[row]?.let(out::add)
            if (newColumn && wanted != HEADERS_ROWS) known.columns[column]?.let(out::add)
        }
        if (NvdaOptions.bool("documentFormatting.reportTableCellCoords", true)) {
            if (newRow) out.add(NvdaOptions.phrase("row").replace("%s", (row + 1).toString()))
            if (newColumn) out.add(NvdaOptions.phrase("column").replace("%s", (column + 1).toString()))
        }
        return out
    }

    private fun readHeaders(owner: AccessibilityNodeInfo): Headers {
        val rows = HashMap<Int, String>()
        val columns = HashMap<Int, String>()
        val queue = ArrayDeque(listOf(owner))
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_TABLE_NODES) {
            val current = queue.removeFirst()
            visited++
            val role = chromeRole(current)
            if (role in CELLS) {
                val item = current.collectionItemInfo ?: continue
                val target = when (role) {
                    "columnHeader" -> columns
                    "rowHeader" -> rows
                    else -> null
                } ?: continue
                val label = NodeTextHelper.extractOwnLabel(current)
                    ?: NodeTextHelper.extractDescendantText(current, 6, 24, " ") { false }
                if (label != null) {
                    target.putIfAbsent(if (target === columns) item.columnIndex else item.rowIndex, label)
                }
                continue
            }
            for (index in 0 until current.childCount) {
                val child = try {
                    current.getChild(index)
                } catch (_: Throwable) {
                    null
                }
                if (child != null) queue.addLast(child)
            }
        }
        return Headers(rows, columns)
    }

    companion object {
        private const val EXTRA_CHROME_ROLE = "AccessibilityNodeInfo.chromeRole"
        private const val MAX_DEPTH = 24
        private const val MAX_TABLE_NODES = 250
        private const val HEADERS_BOTH = 1
        private const val HEADERS_ROWS = 2
        private const val HEADERS_COLUMNS = 3

        private val TABLES = setOf("table", "grid", "treeGrid")
        private val HEADER_CELLS = setOf("columnHeader", "rowHeader")
        private val CELLS = HEADER_CELLS + setOf("cell", "gridCell")

        /** Chromium's role to the setting that decides about it and the word NVDA says. */
        private val CONTAINERS = mapOf(
            "list" to ("reportLists" to "list"),
            "descriptionList" to ("reportLists" to "list"),
            "table" to ("reportTables" to "table"),
            "grid" to ("reportTables" to "table"),
            "treeGrid" to ("reportTables" to "table"),
            "blockquote" to ("reportBlockQuotes" to "blockquote"),
            "mark" to ("reportHighlight" to "marked"),
            "article" to ("reportArticles" to "article"),
            "figure" to ("reportFigures" to "figure"),
            "group" to ("reportGroupings" to "grouping"),
            "iframe" to ("reportFrames" to "frame"),
            "region" to ("reportLandmarks" to "region"),
            "banner" to ("reportLandmarks" to "banner"),
            "complementary" to ("reportLandmarks" to "complementary"),
            "contentInfo" to ("reportLandmarks" to "contentinfo"),
            "form" to ("reportLandmarks" to "form"),
            "main" to ("reportLandmarks" to "main"),
            "navigation" to ("reportLandmarks" to "navigation"),
            "search" to ("reportLandmarks" to "search"),
        )

        private val BULLETS = setOf("•", "◦", "▪", "■", "○")

        /** The bullet of a list, which a browser gives as an element of its own. */
        fun isBullet(node: AccessibilityNodeInfo): Boolean =
            node.text?.toString()?.trim() in BULLETS && chromeRole(node) != null

        /** The role Chrome and every WebView put into the extras, or null outside the web. */
        fun chromeRole(node: AccessibilityNodeInfo): String? = try {
            node.extras?.getCharSequence(EXTRA_CHROME_ROLE)?.toString()?.ifEmpty { null }
        } catch (_: Throwable) {
            null
        }

        private fun parentOf(node: AccessibilityNodeInfo): AccessibilityNodeInfo? = try {
            node.parent
        } catch (_: Throwable) {
            null
        }
    }
}
