package org.openstrap.ui.presentation

/**
 * A number for the dot font (Halo System board, Dots): up to four digits run together ("8225"), five and up are
 * grouped in threes by a thin space ([DOT_GROUP_SPACE], "26 120"), never a comma or a dot, so a dot only ever means a
 * decimal. Any commas in [text] are dropped first; digits after a decimal dot are left alone.
 */
fun dotGrouped(text: String): String = DOT_GROUPED_RUN.replace(text.replace(",", "")) { m ->
    m.value.reversed().chunked(DOT_GROUP).joinToString(DOT_GROUP_SPACE.toString()).reversed()
}

private val DOT_GROUPED_RUN = Regex("""(?<![.\d])\d{5,}""")
private const val DOT_GROUP = 3

/** The thin space between a big dot number's groups: narrower than a word space (DotFont draws it one column). */
const val DOT_GROUP_SPACE = '\u2009'
