package org.talkingeye.nvda

import android.view.KeyEvent

/** NVDA's keyboard commands, by key, for its desktop and its laptop layout. */
internal object KeyCommands {

    /** Hand the next key to the app untouched. Not one of the commands gestures can have. */
    const val PASS_NEXT_KEY = "PASS_NEXT_KEY"

    private const val CTRL = 1
    private const val ALT = 2
    private const val SHIFT = 4

    private fun key(code: Int, modifiers: Int = 0): Int = code * 8 + modifiers

    /** Together with the NVDA key, in both layouts. */
    private val common = mapOf(
        key(KeyEvent.KEYCODE_N) to "OPEN_NVDA_MENU",
        key(KeyEvent.KEYCODE_TAB) to "REPORT_FOCUS",
        key(KeyEvent.KEYCODE_T) to "ANNOUNCE_CURRENT_TITLE",
        key(KeyEvent.KEYCODE_F12) to "ANNOUNCE_CURRENT_TIME_AND_DATE",
        key(KeyEvent.KEYCODE_B, SHIFT) to "ANNOUNCE_BATTERY_STATE",
        key(KeyEvent.KEYCODE_SPACE) to "TOGGLE_BROWSE_MODE",
        key(KeyEvent.KEYCODE_C) to "READ_CLIPBOARD",
        key(KeyEvent.KEYCODE_S) to "CYCLE_SPEECH_MODE",
        key(KeyEvent.KEYCODE_R) to "OCR_CURRENT_ITEM",
        key(KeyEvent.KEYCODE_F2) to PASS_NEXT_KEY,
        key(KeyEvent.KEYCODE_D, SHIFT) to "CYCLE_DUCKING_MODE",
        key(KeyEvent.KEYCODE_C, CTRL) to "SAVE_CONFIGURATION",
        key(KeyEvent.KEYCODE_ESCAPE, CTRL) to "TOGGLE_SCREEN_CURTAIN",
        key(KeyEvent.KEYCODE_TAB, ALT) to "REMOTE_TOGGLE_CONTROL",
        key(KeyEvent.KEYCODE_W, SHIFT) to "TOGGLE_MAGNIFIER",
        key(KeyEvent.KEYCODE_EQUALS, SHIFT) to "MAGNIFIER_ZOOM_IN",
        key(KeyEvent.KEYCODE_PLUS, SHIFT) to "MAGNIFIER_ZOOM_IN",
        key(KeyEvent.KEYCODE_MINUS, SHIFT) to "MAGNIFIER_ZOOM_OUT",
    )

    private val desktop = mapOf(
        key(KeyEvent.KEYCODE_DPAD_DOWN) to "SAY_ALL_FROM_CURRENT",
        key(KeyEvent.KEYCODE_DPAD_UP) to "READ_CURRENT_LINE",
        key(KeyEvent.KEYCODE_DPAD_UP, SHIFT) to "READ_SELECTION",
        key(KeyEvent.KEYCODE_DPAD_LEFT, CTRL) to "SELECT_PREVIOUS_SETTING",
        key(KeyEvent.KEYCODE_DPAD_RIGHT, CTRL) to "SELECT_NEXT_SETTING",
        key(KeyEvent.KEYCODE_DPAD_UP, CTRL) to "SELECTED_SETTING_PREVIOUS_ACTION",
        key(KeyEvent.KEYCODE_DPAD_DOWN, CTRL) to "SELECTED_SETTING_NEXT_ACTION",
        key(KeyEvent.KEYCODE_NUMPAD_4) to "PREVIOUS",
        key(KeyEvent.KEYCODE_NUMPAD_6) to "NEXT",
        key(KeyEvent.KEYCODE_NUMPAD_5) to "READ_FROM_CURRENT",
        key(KeyEvent.KEYCODE_NUMPAD_8) to "PREV_CONTAINER",
        key(KeyEvent.KEYCODE_NUMPAD_2) to "NEXT_CONTAINER",
        key(KeyEvent.KEYCODE_NUMPAD_ENTER) to "PERFORM_CLICK",
    )

    /** The number pad on its own, while Num Lock is off. */
    private val numpad = mapOf(
        key(KeyEvent.KEYCODE_NUMPAD_7) to "REVIEW_PREV_LINE",
        key(KeyEvent.KEYCODE_NUMPAD_8) to "REVIEW_CURRENT_LINE",
        key(KeyEvent.KEYCODE_NUMPAD_9) to "REVIEW_NEXT_LINE",
        key(KeyEvent.KEYCODE_NUMPAD_4) to "REVIEW_PREV_WORD",
        key(KeyEvent.KEYCODE_NUMPAD_5) to "REVIEW_CURRENT_WORD",
        key(KeyEvent.KEYCODE_NUMPAD_6) to "REVIEW_NEXT_WORD",
        key(KeyEvent.KEYCODE_NUMPAD_1) to "REVIEW_PREV_CHAR",
        key(KeyEvent.KEYCODE_NUMPAD_2) to "REVIEW_CURRENT_CHAR",
        key(KeyEvent.KEYCODE_NUMPAD_3) to "REVIEW_NEXT_CHAR",
        key(KeyEvent.KEYCODE_NUMPAD_ADD) to "SAY_ALL_FROM_CURRENT",
    )

    private val laptop = mapOf(
        key(KeyEvent.KEYCODE_A) to "SAY_ALL_FROM_CURRENT",
        key(KeyEvent.KEYCODE_L) to "READ_CURRENT_LINE",
        key(KeyEvent.KEYCODE_S, SHIFT) to "READ_SELECTION",
        key(KeyEvent.KEYCODE_ENTER) to "PERFORM_CLICK",
        key(KeyEvent.KEYCODE_DPAD_UP) to "REVIEW_PREV_LINE",
        key(KeyEvent.KEYCODE_DPAD_DOWN) to "REVIEW_NEXT_LINE",
        key(KeyEvent.KEYCODE_PERIOD, SHIFT) to "REVIEW_CURRENT_LINE",
        key(KeyEvent.KEYCODE_DPAD_LEFT, CTRL) to "REVIEW_PREV_WORD",
        key(KeyEvent.KEYCODE_DPAD_RIGHT, CTRL) to "REVIEW_NEXT_WORD",
        key(KeyEvent.KEYCODE_PERIOD, CTRL) to "REVIEW_CURRENT_WORD",
        key(KeyEvent.KEYCODE_DPAD_LEFT) to "REVIEW_PREV_CHAR",
        key(KeyEvent.KEYCODE_DPAD_RIGHT) to "REVIEW_NEXT_CHAR",
        key(KeyEvent.KEYCODE_PERIOD) to "REVIEW_CURRENT_CHAR",
        key(KeyEvent.KEYCODE_DPAD_LEFT, SHIFT) to "PREVIOUS",
        key(KeyEvent.KEYCODE_DPAD_RIGHT, SHIFT) to "NEXT",
        key(KeyEvent.KEYCODE_O, SHIFT) to "READ_FROM_CURRENT",
        key(KeyEvent.KEYCODE_DPAD_UP, SHIFT) to "PREV_CONTAINER",
        key(KeyEvent.KEYCODE_DPAD_DOWN, SHIFT) to "NEXT_CONTAINER",
        key(KeyEvent.KEYCODE_DPAD_LEFT, SHIFT or CTRL) to "SELECT_PREVIOUS_SETTING",
        key(KeyEvent.KEYCODE_DPAD_RIGHT, SHIFT or CTRL) to "SELECT_NEXT_SETTING",
        key(KeyEvent.KEYCODE_DPAD_UP, SHIFT or CTRL) to "SELECTED_SETTING_PREVIOUS_ACTION",
        key(KeyEvent.KEYCODE_DPAD_DOWN, SHIFT or CTRL) to "SELECTED_SETTING_NEXT_ACTION",
    )

    fun find(
        code: Int,
        nvda: Boolean,
        ctrl: Boolean,
        alt: Boolean,
        shift: Boolean,
        laptopLayout: Boolean,
        numLock: Boolean,
    ): String? {
        val wanted = key(code, (if (ctrl) CTRL else 0) or (if (alt) ALT else 0) or (if (shift) SHIFT else 0))
        if (nvda) {
            return (if (laptopLayout) laptop else desktop)[wanted] ?: common[wanted]
        }
        // The laptop layout exists for keyboards without a number pad, but does not take one away.
        return if (numLock) null else numpad[wanted]
    }

    /** Browse mode: one key jumps to the next element of its kind, with Shift to the previous. */
    val webElements: Map<Int, WebElement> = mapOf(
        KeyEvent.KEYCODE_H to WebElement.HEADING,
        KeyEvent.KEYCODE_1 to WebElement.HEADING_1,
        KeyEvent.KEYCODE_2 to WebElement.HEADING_2,
        KeyEvent.KEYCODE_3 to WebElement.HEADING_3,
        KeyEvent.KEYCODE_4 to WebElement.HEADING_4,
        KeyEvent.KEYCODE_5 to WebElement.HEADING_5,
        KeyEvent.KEYCODE_6 to WebElement.HEADING_6,
        KeyEvent.KEYCODE_K to WebElement.LINK,
        KeyEvent.KEYCODE_U to WebElement.UNVISITED_LINK,
        KeyEvent.KEYCODE_V to WebElement.VISITED_LINK,
        KeyEvent.KEYCODE_F to WebElement.FORM_FIELD,
        KeyEvent.KEYCODE_B to WebElement.BUTTON,
        KeyEvent.KEYCODE_E to WebElement.EDIT,
        KeyEvent.KEYCODE_X to WebElement.CHECK_BOX,
        KeyEvent.KEYCODE_R to WebElement.RADIO_BUTTON,
        KeyEvent.KEYCODE_C to WebElement.COMBO_BOX,
        KeyEvent.KEYCODE_L to WebElement.LIST,
        KeyEvent.KEYCODE_I to WebElement.LIST_ITEM,
        KeyEvent.KEYCODE_T to WebElement.TABLE,
        KeyEvent.KEYCODE_D to WebElement.LANDMARK,
        KeyEvent.KEYCODE_G to WebElement.GRAPHIC,
        KeyEvent.KEYCODE_Q to WebElement.BLOCK_QUOTE,
        KeyEvent.KEYCODE_M to WebElement.FRAME,
    )
}

/**
 * The kinds of elements NVDA jumps to in web pages. [html] is the name Chromium knows them by, [id]
 * the one NVDA's settings and phrases use.
 */
internal enum class WebElement(val html: String, val id: String) {
    HEADING("HEADING", "heading"),
    HEADING_1("H1", "heading1"),
    HEADING_2("H2", "heading2"),
    HEADING_3("H3", "heading3"),
    HEADING_4("H4", "heading4"),
    HEADING_5("H5", "heading5"),
    HEADING_6("H6", "heading6"),
    LINK("LINK", "link"),
    UNVISITED_LINK("UNVISITED_LINK", "unvisitedLink"),
    VISITED_LINK("VISITED_LINK", "visitedLink"),
    FORM_FIELD("CONTROL", "formField"),
    BUTTON("BUTTON", "button"),
    EDIT("TEXT_FIELD", "edit"),
    CHECK_BOX("CHECKBOX", "checkBox"),
    RADIO_BUTTON("RADIO", "radioButton"),
    COMBO_BOX("COMBOBOX", "comboBox"),
    LIST("LIST", "list"),
    LIST_ITEM("LIST_ITEM", "listItem"),
    TABLE("TABLE", "table"),
    LANDMARK("LANDMARK", "landmark"),
    GRAPHIC("GRAPHIC", "graphic"),
    BLOCK_QUOTE("BLOCKQUOTE", "blockQuote"),
    FRAME("FRAME", "frame"),
    ;

    companion object {
        fun byId(id: String): WebElement? = entries.firstOrNull { it.id == id }
    }
}
