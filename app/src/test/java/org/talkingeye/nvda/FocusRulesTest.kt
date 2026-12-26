package org.talkingeye.nvda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The trees are those of WhatsApp, as TalkOver and NVDA see them on a phone. */
class FocusRulesTest {

    /** [flags]: C clickable, L long-clickable, F focusable, S scrollable, R range, ! invisible, l list. */
    private class Node(
        val name: String,
        flags: String = "",
        override val bounds: IntArray = intArrayOf(0, 0, 10, 10),
        override val label: String? = null,
        override val hasDescription: Boolean = false,
        id: String? = null,
        override val children: List<Node> = emptyList(),
    ) : UiNode {
        override var parent: UiNode? = null
        override val visible = '!' !in flags
        override val clickable = 'C' in flags
        override val longClickable = 'L' in flags
        override val focusable = 'F' in flags
        override val scrollable = 'S' in flags
        override val hasRange = 'R' in flags
        override val checkable = false
        override val editable = false
        override val actionable = clickable || longClickable || hasRange ||
            (focusable && !scrollable && (label != null || children.isNotEmpty()))
        override val hasState = false
        override val hasActions = false
        override val isList = 'l' in flags
        override val isWeb = false
        override val isWebView = false
        override val ignored = false
        override val packageName = "com.whatsapp"
        override val viewId = id

        init {
            children.forEach { it.parent = this }
        }

        fun find(name: String): Node? = if (this.name == name) this else children.firstNotNullOfOrNull { it.find(name) }
    }

    private fun box(top: Int, bottom: Int, left: Int = 0, right: Int = 960) = intArrayOf(left, top, right, bottom)
    private fun names(nodes: List<UiNode>) = nodes.map { (it as Node).name }

    private fun chat(name: String, top: Int) = Node(
        name, "CLF", box(top, top + 171), id = "contact_row_container",
        children = listOf(
            Node(
                "$name selector", "CLF", box(top, top + 153, 0, 162), id = "contact_selector",
                children = listOf(Node("$name photo", "CLF", box(top, top + 117, 22, 139), name, true, "contact_photo")),
            ),
            Node("$name title", "", box(top, top + 49, 162, 432), name),
            Node("$name text", "", box(top + 60, top + 110, 162, 432), "Hallo"),
        ),
    )

    private val home = Node(
        "root", bounds = box(0, 2142),
        children = listOf(
            Node(
                "pager", "FS", box(153, 1907),
                children = listOf(
                    Node("search", "CF", box(288, 396, 27, 933), "Suchen", true),
                    Node("list", "LFSl", box(414, 1907), "Wische nach unten", true, children = listOf(chat("Anna", 558), chat("Ben", 729))),
                    Node("other page", "CF!", box(153, 1907)),
                ),
            ),
            Node("title", "", box(153, 279, 36, 486), "WhatsApp"),
            Node("camera", "CF", box(162, 270, 761, 869), "Kamera"),
            Node("menu", "CF", box(162, 270, 869, 960), "Optionen"),
            Node("fab", "CF", box(1745, 1871, 798, 924), "Neuer Chat"),
            Node("tab", "CF", box(1908, 2088, 0, 240), "Chats"),
        ),
    )

    @Test
    fun aChatIsOneStopAndTheHeaderComesFirst() {
        assertEquals(
            listOf("title", "camera", "menu", "search", "list", "Anna", "Ben", "fab", "tab"),
            names(FocusRules.stops(home)),
        )
        assertEquals(listOf("Anna", "Ben"), names(FocusRules.stopsInside(home.find("list")!!)))
    }

    @Test
    fun theFingerFindsTheSameElementsAsTheSwipe() {
        for (part in listOf("Anna photo", "Anna selector", "Anna title", "Anna text", "Anna")) {
            assertEquals("Anna", (FocusRules.target(home.find(part)!!) as Node).name)
        }
        assertNull(FocusRules.target(home.find("list")!!))
        assertNull(FocusRules.target(home))
        assertEquals("title", (FocusRules.target(home.find("title")!!) as Node).name)
    }

    private fun voice(outside: List<Node> = emptyList(), described: Boolean = true) = Node(
        "message", "LF", box(100, 262),
        children = listOf(
            Node(
                "main", "", box(100, 262, 209, 922), if (described) "Du, Sprachnachricht, 6 Sekunden" else null, described,
                children = listOf(
                    Node("speed", "C", box(110, 200, 220, 300), children = listOf(Node("1x", "C", label = "1X"))),
                    Node("play", "C", box(110, 200, 310, 390), "Abspielen"),
                    Node("seek", "FR", box(110, 200, 400, 800)),
                ),
            ),
        ) + outside,
    )

    @Test
    fun aVoiceMessageIsOneStopThatPlays() {
        val row = voice()
        assertTrue(FocusRules.isCollapsed(row))
        assertEquals(listOf("message"), names(FocusRules.stops(row)))
        assertEquals("message", (FocusRules.target(row.find("seek")!!) as Node).name)
        assertEquals("play", (FocusRules.primaryControl(row) as Node).name)
        assertEquals(listOf("play", "seek", "1x"), names(FocusRules.controls(row)))
    }

    @Test
    fun theTextFieldStaysBetweenItsButtons() {
        val chat = Node(
            "root", bounds = box(0, 2142),
            children = listOf(
                Node("list", "FSl", box(279, 1963), children = listOf(voice(), voice())),
                Node("emoji", "CF", box(1970, 2078, 18, 126), "Emoji"),
                Node("entry", "CF", box(1987, 2061, 126, 597), "Nachricht"),
                Node("camera", "CF", box(1970, 2078, 705, 813), "Kamera"),
                Node("record", "CF", box(1969, 2077, 831, 939), "Sprachnachricht"),
            ),
        )
        assertEquals(listOf("message", "message", "emoji", "entry", "camera", "record"), names(FocusRules.stops(chat)))
    }

    @Test
    fun rowsWithControlsOfTheirOwnStaySplit() {
        assertFalse(FocusRules.isCollapsed(voice(outside = listOf(Node("reply", "C", label = "Antworten")))))
        assertFalse(FocusRules.isCollapsed(voice(described = false)))
    }

    private fun video(top: Int, extra: List<Node> = emptyList()) = Node(
        "card $top", "", box(top, top + 800),
        children = listOf(
            Node("video $top", "CF", box(top, top + 800), "Titel, 5 Minuten", true),
            Node("channel $top", "CF", box(top + 690, top + 770, 36, 117), "Zum Kanal", true),
            Node("menu $top", "CF", box(top + 690, top + 770, 857, 947), "Aktionsmenü", true),
        ) + extra,
    )

    @Test
    fun aVideoIsOneStopAndItsButtonsAreActions() {
        val feed = Node("feed", "FSl", box(0, 2088), children = listOf(video(0), video(845)))
        assertEquals(listOf("video 0", "video 845"), names(FocusRules.stops(feed)))
        assertEquals("video 0", (FocusRules.target(feed.find("menu 0")!!) as Node).name)
        assertEquals("video 0", (FocusRules.target(feed.find("video 0")!!) as Node).name)
        assertEquals(listOf("channel 0", "menu 0"), names(FocusRules.cardControls(feed.find("video 0")!!)))
        assertTrue(FocusRules.cardControls(feed.find("menu 0")!!).isEmpty())
    }

    @Test
    fun aVideoAtTheEdgeKeepsItsActions() {
        val cut = Node(
            "card", "", box(1591, 2088),
            children = listOf(
                Node("video", "CF", box(1591, 2088), "Titel", true),
                Node("menu", "CF!", box(2296, 2386, 857, 947), "Aktionsmenü", true),
                Node("hidden", "CF!", box(1700, 1790, 857, 947), "Verborgen", true),
            ),
        )
        val feed = Node("feed", "FSl", box(0, 2088), children = listOf(video(0), cut))
        assertEquals(listOf("video 0", "video"), names(FocusRules.stops(feed)))
        assertEquals(listOf("menu"), names(FocusRules.cardControls(feed.find("video")!!)))
    }

    private fun postRow(buttons: Int) = Node(
        "post", "", box(1183, 1934),
        children = listOf(
            Node("image", "F", box(1183, 1723), "Bild", true),
            Node("text", "CF", box(1750, 1790, 36, 924), "Beitrag vom Kanal", true),
        ) + (1..buttons).map { Node("b$it", "CF", box(1808, 1898, it * 100, it * 100 + 90), "Knopf $it", true) },
    )

    @Test
    fun thePostKeepsItsPictureAndItsButtonsBecomeActions() {
        val feed = Node("feed", "FSl", box(0, 2088), children = listOf(video(0), postRow(5)))
        assertEquals(listOf("video 0", "image", "text"), names(FocusRules.stops(feed)))
        assertEquals(listOf("b1", "b2", "b3", "b4", "b5"), names(FocusRules.cardControls(feed.find("text")!!)))
        assertEquals("text", (FocusRules.target(feed.find("b3")!!) as Node).name)
        assertEquals("image", (FocusRules.target(feed.find("image")!!) as Node).name)
        // An entry with a single button, such as "Install" in a store, stays as it is.
        val store = Node("store", "FSl", box(0, 2088), children = listOf(postRow(1), postRow(1)))
        assertEquals(listOf("image", "text", "b1", "image", "text", "b1"), names(FocusRules.stops(store)))
    }

    @Test
    fun aCardWithMoreThanNamedButtonsStaysSplit() {
        val feed = Node("feed", "FSl", box(0, 2088), children = listOf(video(0, listOf(Node("seek", "R", label = "Position")))))
        assertEquals(listOf("video 0", "channel 0", "menu 0", "seek"), names(FocusRules.stops(feed)))
        val unnamed = Node("feed", "FSl", box(0, 2088), children = listOf(video(0, listOf(Node("unnamed", "C")))))
        assertEquals(listOf("video 0", "channel 0", "menu 0", "unnamed"), names(FocusRules.stops(unnamed)))
        assertEquals(3, FocusRules.stops(video(0)).size)
    }

    @Test
    fun aNoticeDoesNotPressOneOfItsButtonsByItself() {
        val notice = Node(
            "notice", "F", box(0, 250),
            children = listOf(
                Node(
                    "text", "", box(0, 250), "Hinweis", true,
                    children = listOf(Node("dismiss", "CF", label = "Schließen"), Node("more", "CF", label = "Mehr erfahren")),
                ),
            ),
        )
        assertFalse(FocusRules.isCollapsed(notice))
        assertEquals(listOf("notice", "dismiss", "more"), names(FocusRules.stops(notice)))
    }

    @Test
    fun containersGiveWayButUnlabelledButtonsStay() {
        val button = Node("button", "C", children = listOf(Node("icon")))
        assertEquals(listOf("button"), names(FocusRules.stops(button)))
        val wrapper = Node("wrapper", "C", children = listOf(Node("inner", "C", label = "Ja")))
        assertEquals(listOf("inner"), names(FocusRules.stops(wrapper)))
    }

    @Test
    fun aPlainRowIsReadTogetherButAPageIsNot() {
        fun list(height: Int) = Node(
            "list", "Sl", box(0, 1000),
            children = listOf(Node("row", "", box(0, height), children = listOf(Node("a", label = "A"), Node("b", label = "B")))),
        )
        assertEquals(listOf("row"), names(FocusRules.stops(list(100))))
        assertEquals(listOf("a", "b"), names(FocusRules.stops(list(900))))
    }
}
