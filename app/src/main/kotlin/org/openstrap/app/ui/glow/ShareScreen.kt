package org.openstrap.app.ui.glow

import org.jetbrains.compose.resources.stringResource
import org.openstrap.core.scores.logWarning
import org.openstrap.ui.phone.LocalHideTabBar
import org.openstrap.ui.phone.LocalPhone
import org.openstrap.ui.parts.ButtonPair
import org.openstrap.ui.parts.CardFill
import org.openstrap.ui.parts.ChipSize
import org.openstrap.ui.parts.SegmentPicker
import org.openstrap.ui.parts.HaloButton
import org.openstrap.ui.parts.HaloButtonSize
import org.openstrap.ui.parts.HaloButtonVariant
import org.openstrap.ui.parts.HaloCard
import org.openstrap.ui.parts.HaloChip
import org.openstrap.ui.parts.HaloIconButton
import org.openstrap.ui.parts.HaloPageColumn
import org.openstrap.ui.parts.RowSpec
import org.openstrap.ui.parts.SwitchRow
import org.openstrap.ui.parts.layout
import org.openstrap.ui.parts.rowSides
import org.openstrap.ui.theme.AppLayout
import org.openstrap.ui.theme.AppType
import org.openstrap.ui.parts.OnBack
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import org.openstrap.app.presentation.EarnedLine
import org.openstrap.ui.theme.AppIcons
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.theme.Space
import org.openstrap.app.ui.workout.FamilySummary
import org.openstrap.core.repositories.WorkoutSummaryData
import org.openstrap.core.catching
import org.openstrap.core.scores.Route
import org.openstrap.ui.words.*

/*
 * The share screen (workouts spec 2.9, boards ShareRun to ShareGame): the workout's story card, a photo of yours
 * behind it if you like, a run's route over it, then Save to the gallery or Share to another app, both as the card
 * drawn at 1080 by 1920.
 */

/** The saved picture's size in px: three to each of the card's dp. */
private const val STORY_PX_PER_DP = 3f

/** Room under the card for the photo button and its gap. */
private val PhotoRoom = 64.dp

/** How long "Saved" stays on the button. */
private const val SAVED_MS = 2_000L

/**
 * The photo behind the card: none picked, being read (Save waits, or the card would export without it), ready, or
 * unreadable. Ready and Failed remember which [photo] they answer, so a newer pick reads as Loading at once.
 */
internal sealed interface SharePhoto {
    data object None : SharePhoto
    data object Loading : SharePhoto
    data class Ready(val photo: String, val bitmap: ImageBitmap) : SharePhoto
    data class Failed(val photo: String) : SharePhoto
}

/** What to show for the picked [photo], given the latest [decoded] answer (which may still be for an earlier pick). */
internal fun sharePhotoFor(photo: String?, decoded: SharePhoto): SharePhoto = when {
    photo == null -> SharePhoto.None
    decoded is SharePhoto.Ready && decoded.photo == photo -> decoded
    decoded is SharePhoto.Failed && decoded.photo == photo -> decoded
    else -> SharePhoto.Loading
}

/** What the card is being drawn for. */
private enum class Export { Save, Share }

/**
 * The share screen for [summary]'s workout, from the [hero] its summary shows and what it [earned]. [liveRoute] is the
 * route still in memory when the workout's wasn't kept.
 */
@Composable
internal fun WorkoutShareScreen(
    summary: WorkoutSummaryData, hero: SummaryHero, earned: List<EarnedLine>, liveRoute: List<Route.Point>,
    contentPadding: PaddingValues, onClose: () -> Unit,
) {
    val a = summary.analysis
    val card = remember(summary, hero, earned) {
        storyCard(FamilySummary.familyOf(a.workout.sportType, summary.structure), summary, hero, earned)
    }
    val route = remember(summary, liveRoute) { summary.route.ifEmpty { liveRoute.filter { it.t in a.shownStart..a.end } } }
    ShareScreen(card, route, "unstrap_${a.workout.start}.png", contentPadding, onClose)
}

/** The share screen for a week's [card], from the recap's Share week. */
@Composable
internal fun WeekShareScreen(card: StoryCard.Week, fileName: String, onClose: () -> Unit) =
    // Just the navigation bar (the page adds the status bar itself): the recap's padding leaves room for the tab bar
    // this screen hides.
    ShareScreen(card, emptyList(), fileName, androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues(), onClose)

/**
 * The card for [card] in the middle at 9 by 16, close and the title over it, the photo button and a run's route
 * choices under it, then Save and Share. [route] is the workout's, drawn only on a run; the picture saves as [fileName].
 */
@Composable
private fun ShareScreen(card: StoryCard, route: List<Route.Point>, fileName: String, contentPadding: PaddingValues, onClose: () -> Unit) {
    OnBack(back = onClose)
    val hideTabBar = LocalHideTabBar.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        hideTabBar(true)
        onDispose { hideTabBar(false) }
    }
    val sharing = LocalPhone.current?.sharing
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val decoded by produceState<SharePhoto>(SharePhoto.None, picked) {
        value = picked?.let { photo ->
            sharing?.readPhoto(photo)?.let { SharePhoto.Ready(photo, it) } ?: SharePhoto.Failed(photo)
        } ?: SharePhoto.None
    }
    val photoState = sharePhotoFor(picked, decoded)
    val photo = (photoState as? SharePhoto.Ready)?.bitmap
    val canExport = photoState !is SharePhoto.Loading
    var routeMode by rememberSaveable { mutableStateOf(StoryRoute.Line) }
    var hideEnds by rememberSaveable { mutableStateOf(true) }
    val hasRoute = card is StoryCard.Run && Route.mappable(route)
    val shown = remember(route, hasRoute, routeMode, hideEnds) {
        if (!hasRoute || routeMode == StoryRoute.Off) emptyList() else if (hideEnds) StoryRouteShape.trimEnds(route) else route
    }
    val pick = sharing?.photoPicker { picked = it } ?: {}

    // Save and Share draw the card again off screen at 1080 by 1920, record it, and turn the recording into a PNG.
    var export by remember { mutableStateOf<Export?>(null) }
    // Saveable: a turn of the phone while the picture is written keeps the answer to show.
    var saved by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val layer = rememberGraphicsLayer()
    val recorded = remember(export) { CompletableDeferred<Unit>() }
    fun save() {
        export = Export.Save
    }
    LaunchedEffect(export) {
        val doing = export ?: return@LaunchedEffect
        // Clearing export ends this effect, so it waits until the picture has gone where it's going.
        try {
            recorded.await()
            val picture = catching { layer.toImageBitmap() }.onFailure { logWarning("drawing the card to share failed: $it") }.getOrNull()
            when {
                doing == Export.Save -> saved = picture != null && sharing?.savePicture(picture, fileName) == true
                picture != null -> sharing?.picture(picture)
            }
        } finally {
            export = null
        }
    }
    LaunchedEffect(saved) {
        if (saved == null) return@LaunchedEffect
        delay(SAVED_MS)
        saved = null
    }

    HaloPageColumn(contentPadding, scroll = false, pinned = {
            // Save dark and Share white, half each (workout rules, Frame: the Share bottom bar).
            run {
                val saveLabel = stringResource(
                    when (saved) {
                        true -> Res.string.glow_share_saved
                        false -> Res.string.glow_share_not_saved
                        null -> Res.string.glow_save
                    },
                )
                // Not while the photo is still being read (the card would save without it) or another export is running.
                val ready = canExport && export == null
                ButtonPair(
                    saveLabel, { if (ready) save() }, stringResource(Res.string.glow_share), { if (ready) export = Export.Share },
                    size = HaloButtonSize.Main,
                    leftIcon = if (saved == true) AppIcons.Tick02 else AppIcons.DownloadSimple, rightIcon = AppIcons.UploadSimple,
                    leftEnabled = canExport, rightEnabled = canExport,
                )
            }
        }) {
        // Close on the left, the title in the middle (board ShareRun).
        Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
            val close = stringResource(Res.string.glow_close)
            Box(Modifier.align(Alignment.CenterStart)) { HaloIconButton(AppIcons.X, close, onClose) }
            Text(stringResource(Res.string.glow_share), color = Color.White, style = AppType.pageTitle, maxLines = 1)
            // The picture for Save and Share: the same card at 1080 by 1920, recorded but never drawn on screen.
            if (export != null) Box(
                Modifier.layout { measurable, _ ->
                    val p = measurable.measure(Constraints())
                    layout(0, 0) { p.place(0, 0) }
                },
            ) {
                CompositionLocalProvider(LocalDensity provides Density(STORY_PX_PER_DP, 1f)) {
                    StoryCardView(card, photo, shown, Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; recorded.complete(Unit) })
                }
            }
        }
        // The card as large as the space allows, at 9 by 16, with the photo button right under it, so the button
        // never sits in the fade over Save and Share.
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
            val height = minOf(maxHeight - PhotoRoom, maxWidth * 16f / 9f, MaxPreviewHeight)
            val width = height * 9f / 16f
            val density = LocalDensity.current
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(width, height).clip(AppLayout.TileShape)) {
                    CompositionLocalProvider(LocalDensity provides Density(density.density * (width / StoryWidth), 1f)) {
                        StoryCardView(card, photo, shown)
                    }
                }
                Spacer(Modifier.height(Space.S12))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.S8)) {
                    HaloChip(
                        stringResource(if (photo != null) Res.string.glow_share_change_photo else Res.string.glow_share_add_photo),
                        pick, icon = AppIcons.Image,
                        size = ChipSize.Main,
                    )
                    // Remove sits beside Change in red (board HaloSharePhoto).
                    if (photo != null) HaloButton(
                        stringResource(Res.string.glow_share_remove_photo), { picked = null },
                        size = HaloButtonSize.Card, variant = HaloButtonVariant.Destructive, icon = AppIcons.X,
                    )
                }
                if (photoState is SharePhoto.Failed) {
                    Text(
                        stringResource(Res.string.glow_share_photo_failed),
                        color = Ink.Secondary, style = AppType.secondary,
                        modifier = Modifier.padding(top = Space.S8),
                    )
                }
            }
        }
        if (hasRoute) {
            // The route choices on a plain panel (board HaloShareRun): the label and the Off or Line track, then the switch.
            HaloCard(fill = CardFill.Rows) {
                Row(
                    Modifier.fillMaxWidth().rowSides().padding(vertical = RowSpec.Pad),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(Res.string.glow_share_route), color = AppType.noteColor, style = AppType.body,
                        maxLines = 1, modifier = Modifier.width(70.dp),
                    )
                    val routes = StoryRoute.entries
                    val routeNames = routes.map {
                        stringResource(
                            when (it) {
                                StoryRoute.Off -> Res.string.glow_share_route_off
                                StoryRoute.Line -> Res.string.glow_share_route_line
                            },
                        )
                    }
                    SegmentPicker(routeNames, routeMode.ordinal, { routeMode = routes[it] }, Modifier.weight(1f))
                }
                // The card gives the switch row the same sides as the Route row above.
                if (routeMode == StoryRoute.Line) SwitchRow(
                    stringResource(Res.string.glow_share_hide_ends),
                    stringResource(Res.string.glow_share_hide_ends_note, StoryRouteShape.HIDE_M.toInt()),
                    hideEnds, { hideEnds = it }, divider = true,
                )
            }
        }
    }
}


/** The tallest the preview grows on a big screen. */
private val MaxPreviewHeight = 560.dp
