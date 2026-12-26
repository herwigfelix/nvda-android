package org.talkingeye.nvda

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The parts of NVDA's settings that are rules and need no phone. */
class NvdaSettingsTest {

    private fun speak(text: String, vararg runs: FormattedText.Run) =
        FormattedText.speak(text, runs.toList()) { "<$it>" }

    @Test
    fun formattingIsSaidWhereItChanges() {
        val plain = FormattedText.Format()
        val bold = plain.copy(bold = true)
        assertEquals(
            "one <bold> two <noBold> three",
            speak(
                "one two three",
                FormattedText.Run(0, 4, plain),
                FormattedText.Run(4, 7, bold),
                FormattedText.Run(7, 13, plain),
            ),
        )
    }

    @Test
    fun misspelledWordIsMarkedOnBothSides() {
        val plain = FormattedText.Format()
        assertEquals(
            "a <spellingError> wrod <outOfSpellingError> b",
            speak(
                "a wrod b",
                FormattedText.Run(0, 2, plain),
                FormattedText.Run(2, 6, plain.copy(misspelled = true)),
                FormattedText.Run(6, 8, plain),
            ),
        )
    }

    @Test
    fun progressBeepsEveryPercentAndSpeaksEveryTen() {
        val bars = ProgressBars()
        assertEquals(110.0, bars.update("a", 0, "both").beepHz!!, 0.001)
        assertEquals(220.0, bars.update("a", 25, "beep").beepHz!!, 0.001)
        assertNull(bars.update("a", 25, "beep").beepHz)
        assertEquals("30 %", bars.update("a", 30, "speak").speech)
        assertNull(bars.update("a", 39, "speak").speech)
        assertEquals("40 %", bars.update("a", 40, "speak").speech)
        assertNull(bars.update("a", 80, "off").speech)
    }

    @Test
    fun magnifierBringsTheItemIntoView() {
        // A 1000 pixel wide screen at twice the size shows 500 pixels.
        assertEquals(300f, Magnifier.center("center", 200, 400, 500f, 0, 1000, 2f), 0.01f)
        // Visible already: the view stays.
        assertEquals(500f, Magnifier.center("border", 400, 600, 500f, 0, 1000, 2f), 0.01f)
        assertEquals(650f, Magnifier.center("border", 800, 900, 500f, 0, 1000, 2f), 0.01f)
        assertEquals(350f, Magnifier.center("border", 100, 200, 500f, 0, 1000, 2f), 0.01f)
        // At the left end of the screen the item is at the left end of the view.
        assertEquals(250f, Magnifier.center("relative", 0, 0, 500f, 0, 1000, 2f), 0.01f)
        assertEquals(750f, Magnifier.center("relative", 1000, 1000, 500f, 0, 1000, 2f), 0.01f)
    }

    @Test
    fun magnifiedPositionsAreCountedBack() {
        assertEquals(500, Magnifier.unmagnified(500, 500f, 0, 1000, 2f))
        // The view shows 500 to 1000, so what is seen in its middle is at 750.
        assertEquals(750, Magnifier.unmagnified(500, 750f, 0, 1000, 2f))
        assertEquals(500, Magnifier.unmagnified(0, 750f, 0, 1000, 2f))
    }

    private fun command(
        code: Int,
        nvda: Boolean = true,
        ctrl: Boolean = false,
        shift: Boolean = false,
        laptop: Boolean = false,
        numLock: Boolean = false,
    ) = KeyCommands.find(code, nvda, ctrl, alt = false, shift = shift, laptopLayout = laptop, numLock = numLock)

    @Test
    fun keysFollowTheLayout() {
        assertEquals("SAY_ALL_FROM_CURRENT", command(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals("REVIEW_NEXT_LINE", command(KeyEvent.KEYCODE_DPAD_DOWN, laptop = true))
        assertEquals("SAY_ALL_FROM_CURRENT", command(KeyEvent.KEYCODE_A, laptop = true))
        assertNull(command(KeyEvent.KEYCODE_A))
        assertEquals("OPEN_NVDA_MENU", command(KeyEvent.KEYCODE_N, laptop = true))
        assertNull(command(KeyEvent.KEYCODE_N, nvda = false))
        assertNull(command(KeyEvent.KEYCODE_N, ctrl = true))
    }

    @Test
    fun numberPadIsForNvdaOnlyWithoutNumLock() {
        assertEquals("REVIEW_NEXT_CHAR", command(KeyEvent.KEYCODE_NUMPAD_3, nvda = false))
        assertNull(command(KeyEvent.KEYCODE_NUMPAD_3, nvda = false, numLock = true))
        assertEquals("NEXT", command(KeyEvent.KEYCODE_NUMPAD_6))
    }
}
