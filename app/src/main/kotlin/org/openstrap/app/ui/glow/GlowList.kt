package org.openstrap.app.ui.glow

import org.jetbrains.compose.resources.stringResource
import org.openstrap.ui.theme.Corner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.words.*

/*
 * The quiet tier of the glow language: a grouped list for small facts (body signals, time to recover, calories) and
 * for lists of things (workouts, contributors, settings). No glow at all, so the cards above it keep the light.
 */

/**
 * A grouped list: a [HaloCard] of rows with an optional title row ([title] left, an optional [note] right), usually
 * [MetricRow]s. With [onNote] the note is a way on ("All 9"), with a caret.
 */
@Composable
fun ListPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    note: String? = null,
    onNote: (() -> Unit)? = null,
    /** A sync marker next to the title ([StateMarker]), "Up to 09:40". */
    marker: String? = null,
    /** A neutral tag next to the title when there's no [marker] ([TitleMark]), "Partial day". */
    tag: TitleTag? = null,
    content: @Composable ColumnScope.() -> Unit,
) = HaloCard(
    modifier,
    fill = CardFill.Rows,
    title = if (title != null || note != null) {
        { HaloTitle(title.orEmpty(), note = note, onNote = onNote, marker = marker, tag = tag) }
    } else null,
    content = content,
)

/** A row icon that isn't a metric's (a workout's sport): white at 72% (spec 2.8). */
internal val SportIconTint = Ink.Secondary

/**
 * The empty value: a short dim bar drawn by the UI, never a dash character. 14 by 3 in a row or a figure, 28 by 6 in a
 * card's number's place ([onTile], section 5 row 12).
 */
@Composable
fun WaitingDash(modifier: Modifier = Modifier, onTile: Boolean = false) {
    val described = stringResource(Res.string.glow_no_value_yet)
    Box(
        modifier
            .let { if (onTile) it.size(BigNumberSpec.DashWidth, BigNumberSpec.DashHeight) else it.size(14.dp, 3.dp) }
            .background(Ink.Disabled, Corner.Pill)
            .semantics { contentDescription = described },
    )
}
