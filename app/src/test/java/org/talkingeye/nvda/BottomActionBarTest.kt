package org.talkingeye.nvda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BottomActionBarTest {

    private fun position(drag: Float, count: Int = 6) =
        BottomActionModel.positionFor(drag, slopPx = 20f, stepPx = 100f, count = count)

    @Test
    fun nothingIsChosenBeforeTheFingerLeavesTheEdge() {
        assertEquals(-1, position(0f))
        assertEquals(-1, position(19f))
        assertEquals(-1, position(-300f))
    }

    @Test
    fun startsWithCancelAndClimbsOneActionPerStep() {
        val actions = BottomActionModel.actions(locked = false)
        val spoken = listOf(20f, 120f, 220f, 320f, 420f, 520f).map { actions[position(it)] }
        assertEquals(
            listOf(
                BottomAction.CANCEL,
                BottomAction.BACK,
                BottomAction.HOME,
                BottomAction.OVERVIEW,
                BottomAction.NOTIFICATIONS,
                BottomAction.QUICK_SETTINGS,
            ),
            spoken,
        )
    }

    @Test
    fun staysOnTheLastActionHoweverFarTheFingerGoes() {
        assertEquals(5, position(5000f))
    }

    @Test
    fun lockScreenOffersOnlyBack() {
        val actions = BottomActionModel.actions(locked = true)
        assertEquals(listOf(BottomAction.BACK), actions.filter { it != BottomAction.CANCEL })
        assertEquals(BottomAction.CANCEL, actions[position(5000f, actions.size)])
    }

    @Test
    fun everyActionIsACommandAGestureCanRunToo() {
        for (action in BottomAction.entries) {
            val id = action.commandId
            if (id == null) assertEquals(BottomAction.CANCEL, action)
            else assertEquals(id, action.name)
        }
    }

    @Test
    fun stripIsCentredOnTheBottomEdge() {
        assertEquals(
            BottomActionModel.Rect4(412, 2316, 668, 2400),
            BottomActionModel.stripBounds(1080, 2400, 256, 84),
        )
        assertEquals(
            BottomActionModel.Rect4(0, 0, 100, 50),
            BottomActionModel.stripBounds(100, 50, 256, 84),
        )
    }

    @Test
    fun twoFingerDoubleTapControlsMediaByDefault() {
        assertEquals("MEDIA_CONTROL", GesturePrefs.defaultCommand("2finger_2tap"))
    }

    @Test
    fun speechGoesOnAtAWordNearWhereItWasPaused() {
        val text = "eins zwei drei vier"
        assertEquals(0, SpeechController.resumeOffset(text, 5000, 0f))
        assertEquals(0, SpeechController.resumeOffset(text, 500, 0.01f))
        // 9 characters in, which is the last one of "zwei".
        assertEquals(5, SpeechController.resumeOffset(text, 2200, 0.01f))
        assertEquals(15, SpeechController.resumeOffset(text, 60000, 0.01f))
    }

    @Test
    fun tapsMeanTheSameInBothGestureLayouts() {
        val expected = mapOf(
            "2finger_1tap" to "PAUSE_OR_RESUME_FEEDBACK",
            "2finger_2tap" to "MEDIA_CONTROL",
            "3finger_2tap" to "CYCLE_SPEECH_MODE",
            "3finger_3tap" to "TOGGLE_SCREEN_CURTAIN",
            "4finger_1tap_top" to "SCROLL_TO_TOP",
            "4finger_1tap_bottom" to "SCROLL_TO_BOTTOM",
        )
        for (layout in listOf(GesturePrefs.LAYOUT_TALKBACK, GesturePrefs.LAYOUT_NVDA)) {
            for ((gesture, command) in expected) {
                assertEquals(command, GesturePrefs.defaultCommand(layout, GesturePrefs.MODE_OBJECT, gesture))
            }
        }
    }

    @Test
    fun speechHistoryStepsBackFromTheNewest() {
        val history = SpeechHistory(capacity = 3)
        assertNull(history.previous())
        listOf("one", "two", "two", "three", "four").forEach(history::add)
        assertEquals("four", history.previous())
        assertEquals("three", history.previous())
        assertEquals("two", history.previous())
        assertNull(history.previous())
        assertEquals("three", history.next())
        assertEquals("four", history.next())
        assertNull(history.next())
        history.previous()
        history.add("five")
        assertEquals("five", history.previous())
    }
}
