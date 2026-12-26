package org.talkingeye.nvda

import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.AlignmentSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuggestionSpan
import android.text.style.SuperscriptSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import com.chaquo.python.Python
import java.util.concurrent.ConcurrentHashMap

/**
 * NVDA's Document Formatting for the text of one element: the formatting is said where it changes,
 * inside the text, in the order NVDA uses.
 */
internal object FormattedText {

    /** The formatting of a piece of text. Null and false mean nothing special. */
    data class Format(
        val font: String? = null,
        val size: String? = null,
        val color: String? = null,
        val alignment: String? = null,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underlined: Boolean = false,
        val strikethrough: Boolean = false,
        val marked: Boolean = false,
        val position: String? = null,
        val misspelled: Boolean = false,
    )

    data class Run(val start: Int, val end: Int, val format: Format)

    /** [text] with the changes from run to run spoken in between. */
    fun speak(text: String, runs: List<Run>, phrase: (String) -> String): String {
        val out = StringBuilder()
        var last = Format()
        fun say(words: String) {
            if (out.isNotEmpty() && !out.last().isWhitespace()) out.append(' ')
            out.append(words).append(' ')
        }
        fun change(now: Format) {
            if (now.font != last.font) now.font?.let(::say)
            if (now.size != last.size) now.size?.let(::say)
            if (now.color != last.color) now.color?.let(::say)
            if (now.bold != last.bold) say(phrase(if (now.bold) "bold" else "noBold"))
            if (now.italic != last.italic) say(phrase(if (now.italic) "italic" else "noItalic"))
            if (now.strikethrough && !last.strikethrough) say(phrase("strikethrough"))
            if (now.underlined != last.underlined) say(phrase(if (now.underlined) "underlined" else "noUnderlined"))
            if (now.marked != last.marked) say(phrase(if (now.marked) "marked" else "noMarked"))
            if (now.position != last.position) say(phrase(now.position ?: "baseline"))
            if (now.alignment != last.alignment) now.alignment?.let { say(phrase(it)) }
            if (now.misspelled != last.misspelled) {
                say(phrase(if (now.misspelled) "spellingError" else "outOfSpellingError"))
            }
            last = now
        }
        for (run in runs) {
            change(run.format)
            val piece = text.substring(run.start, run.end)
            if (out.isNotEmpty() && out.last() == ' ' && piece.startsWith(" ")) {
                out.append(piece.trimStart())
            } else {
                out.append(piece)
            }
        }
        return out.toString().trim()
    }

    private val KEYS = listOf(
        "reportFontName", "reportFontSize", "reportSuperscriptsAndSubscripts",
        "reportHighlight", "reportColor", "reportAlignment",
    )

    private val attributes: Boolean
        get() = NvdaOptions.int("documentFormatting.fontAttributeReporting") != 0
    private val spelling: Boolean
        get() = NvdaOptions.int("documentFormatting.reportSpellingErrors2") and 1 != 0

    /** Whether the user asked for more than what is on from the start. */
    val wanted: Boolean
        get() = attributes || KEYS.any { it != "reportHighlight" && option(it) }

    /** The text with its formatting, or null when there is nothing to add to the plain text. */
    fun describe(context: Context, text: CharSequence?): String? {
        if (text !is Spanned || text.isEmpty()) return null
        if (!attributes && !spelling && KEYS.none { option(it) }) return null
        val runs = runs(context, text)
        if (runs.all { it.format == Format() }) return null
        return speak(text.toString(), runs, NvdaOptions::phrase)
    }

    fun hasSpellingError(text: CharSequence?, start: Int, end: Int): Boolean =
        text is Spanned && start < end &&
            text.getSpans(start, end, SuggestionSpan::class.java).any { misspelled(it) }

    private fun misspelled(span: SuggestionSpan): Boolean {
        var mask = SuggestionSpan.FLAG_MISSPELLED
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) mask = mask or SuggestionSpan.FLAG_GRAMMAR_ERROR
        return span.flags and mask != 0
    }

    private fun option(name: String): Boolean = NvdaOptions.bool("documentFormatting.$name")

    private fun runs(context: Context, text: Spanned): List<Run> {
        val out = ArrayList<Run>()
        val background = usualBackground(text)
        var start = 0
        while (start < text.length) {
            val end = text.nextSpanTransition(start, text.length, Any::class.java)
            val format = formatAt(context, text, start, end, background)
            val previous = out.lastOrNull()
            if (previous != null && previous.format == format) {
                out[out.lastIndex] = previous.copy(end = end)
            } else {
                out.add(Run(start, end, format))
            }
            start = end
        }
        return out
    }

    private fun formatAt(context: Context, text: Spanned, start: Int, end: Int, background: Int): Format {
        var format = Format()
        for (span in text.getSpans(start, end, Any::class.java)) {
            // A span that only touches this run belongs to its neighbour.
            if (text.getSpanStart(span) > start || text.getSpanEnd(span) < end) continue
            format = when (span) {
                is StyleSpan -> if (attributes) {
                    format.copy(
                        bold = format.bold || span.style and Typeface.BOLD != 0,
                        italic = format.italic || span.style and Typeface.ITALIC != 0,
                    )
                } else {
                    format
                }
                is UnderlineSpan -> if (attributes) format.copy(underlined = true) else format
                is StrikethroughSpan -> if (attributes) format.copy(strikethrough = true) else format
                is SuperscriptSpan ->
                    if (option("reportSuperscriptsAndSubscripts")) format.copy(position = "superscript") else format
                is SubscriptSpan ->
                    if (option("reportSuperscriptsAndSubscripts")) format.copy(position = "subscript") else format
                is TypefaceSpan -> if (option("reportFontName")) format.copy(font = span.family) else format
                is AbsoluteSizeSpan ->
                    if (option("reportFontSize")) format.copy(size = points(context.resources, span)) else format
                is RelativeSizeSpan ->
                    if (option("reportFontSize")) {
                        format.copy(size = "${Math.round(span.sizeChange * 100)} %")
                    } else {
                        format
                    }
                is ForegroundColorSpan ->
                    if (option("reportColor")) format.copy(color = colorName(span.foregroundColor)) else format
                is BackgroundColorSpan ->
                    if (option("reportHighlight") && visible(span.backgroundColor) != background) {
                        format.copy(marked = true)
                    } else {
                        format
                    }
                is AlignmentSpan -> if (option("reportAlignment")) {
                    format.copy(
                        alignment = when (span.alignment) {
                            Layout.Alignment.ALIGN_CENTER -> "alignCenter"
                            Layout.Alignment.ALIGN_OPPOSITE -> "alignRight"
                            else -> "alignLeft"
                        },
                    )
                } else {
                    format
                }
                is SuggestionSpan -> if (spelling && misspelled(span)) format.copy(misspelled = true) else format
                else -> format
            }
        }
        return format
    }

    /** Transparent is as good as no background. */
    private fun visible(color: Int): Int = if (Color.alpha(color) == 0) Color.TRANSPARENT else color

    /**
     * The background most of the text has. Browsers give one for every text, and only what differs
     * from the rest is highlighted.
     */
    private fun usualBackground(text: Spanned): Int {
        val lengths = HashMap<Int, Int>()
        var start = 0
        while (start < text.length) {
            val end = text.nextSpanTransition(start, text.length, BackgroundColorSpan::class.java)
            val color = text.getSpans(start, end, BackgroundColorSpan::class.java).lastOrNull()
                ?.let { visible(it.backgroundColor) } ?: Color.TRANSPARENT
            lengths[color] = (lengths[color] ?: 0) + end - start
            start = end
        }
        return lengths.maxByOrNull { it.value }?.key ?: Color.TRANSPARENT
    }

    private fun points(resources: Resources, span: AbsoluteSizeSpan): String {
        val metrics = resources.displayMetrics
        val pixels = if (span.dip) span.size * metrics.density else span.size.toFloat()
        return NvdaOptions.phrase("fontSize").replace("%s", Math.round(pixels / metrics.scaledDensity).toString())
    }

    private val colorNames = ConcurrentHashMap<Int, String>()

    private fun colorName(color: Int): String? = colorNames[color] ?: try {
        Python.getInstance().getModule("android_settings")
            .callAttr("color_name", color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF)
            .toString()
            .also { colorNames[color] = it }
    } catch (problem: Throwable) {
        DiagnosticLog.add("color name failed: ${problem.javaClass.simpleName}")
        null
    }
}
