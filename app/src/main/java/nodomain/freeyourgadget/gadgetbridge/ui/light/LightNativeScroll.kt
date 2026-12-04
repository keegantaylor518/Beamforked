/*
 * Ported from the Light SDK (github.com/lightphone/light-sdk, sdk/ui LightScrollView.kt).
 * Copyright (c) 2026 The Light Phone. MIT License; see LICENSE-light-sdk.
 * Changes: package, grid helper names, lazy variant and previews removed.
 */
package nodomain.freeyourgadget.gadgetbridge.ui.light

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val SCROLLBAR_WIDTH_UNITS = 2f
private const val SCROLLBAR_INSIDE_VERTICAL_PADDING_UNITS = 1f
private const val MIN_THUMB_FRACTION = 0.1f
private const val MAX_THUMB_FRACTION = 0.85f

enum class LightScrollBarPosition {
    Outside,

    Inside,
}

private data class LightScrollBarGeometry(
    val trackWidthPx: Float,
    val trackHeightPx: Float,
    val touchWidthPx: Float,
    val contentScrollOffsetPx: Float,
    val maxContentScrollOffsetPx: Float,
) {
    private val contentHeightPx = trackHeightPx + maxContentScrollOffsetPx
    private val visibleContentFraction = trackHeightPx / contentHeightPx
    private val contentScrollFraction = (contentScrollOffsetPx / maxContentScrollOffsetPx).coerceIn(0f, 1f)
    private val touchLeftPx = (trackWidthPx - touchWidthPx) / 2f
    private val touchRightPx = touchLeftPx + touchWidthPx

    val thumbHeightPx = trackHeightPx * visibleContentFraction.coerceIn(MIN_THUMB_FRACTION, MAX_THUMB_FRACTION)
    val maxThumbOffsetPx = trackHeightPx - thumbHeightPx
    val thumbOffsetPx = contentScrollFraction * maxThumbOffsetPx

    fun containsTouchX(xPx: Float): Boolean =
        xPx in touchLeftPx..touchRightPx

    fun containsThumb(xPx: Float, yPx: Float): Boolean =
        containsTouchX(xPx) &&
            yPx >= thumbOffsetPx &&
            yPx <= thumbOffsetPx + thumbHeightPx

    fun contentScrollOffsetToPlaceThumbTopAt(thumbTopPx: Float): Float {
        val fraction = (thumbTopPx / maxThumbOffsetPx).coerceIn(0f, 1f)
        return fraction * maxContentScrollOffsetPx
    }
}

fun scrollBarGutterUnits(position: LightScrollBarPosition): Float = when (position) {
    LightScrollBarPosition.Outside -> SCROLLBAR_WIDTH_UNITS
    LightScrollBarPosition.Inside -> 0f
}

fun scrollViewContentWidthUnits(totalWidthUnits: Float, position: LightScrollBarPosition): Float =
    totalWidthUnits - scrollBarGutterUnits(position)

@Composable
fun LightScrollView(
    modifier: Modifier = Modifier,
    scrollBarPosition: LightScrollBarPosition = LightScrollBarPosition.Outside,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val scrollOffsetPx by remember { derivedStateOf { scrollState.value.toFloat() } }
    val contentOverflows = scrollState.maxValue > 0
    var showScrollBar by remember { mutableStateOf(false) }
    LaunchedEffect(contentOverflows) {
        if (!contentOverflows) {
            showScrollBar = false
        } else {
            withFrameMillis { }
            showScrollBar = scrollState.maxValue > 0
        }
    }
    val contentPaddingEnd = scrollBarGutterUnits(scrollBarPosition)

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = contentPaddingEnd.lightGridUnitsAsDp())
                .verticalScroll(scrollState),
            content = content,
        )
        if (showScrollBar) {
            val verticalPadding = if (scrollBarPosition == LightScrollBarPosition.Inside) {
                SCROLLBAR_INSIDE_VERTICAL_PADDING_UNITS.lightGridUnitsAsDp()
            } else {
                0.dp
            }
            LightScrollBar(
                contentScrollOffsetPx = scrollOffsetPx,
                maxContentScrollOffsetPx = scrollState.maxValue.toFloat(),
                onScrollTo = { target ->
                    scope.launch { scrollState.scrollTo(target.roundToInt()) }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(vertical = verticalPadding),
            )
        }
    }
}

@Composable
private fun LightScrollBar(
    contentScrollOffsetPx: Float,
    maxContentScrollOffsetPx: Float,
    onScrollTo: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val barColor = LightThemeTokens.colors.content
    val density = LocalDensity.current
    val trackWidth = SCROLLBAR_WIDTH_UNITS.lightGridUnitsAsDp()
    val railWidth = 1.dp
    val thumbWidth = 5.dp
    val touchWidth = thumbWidth * 6

    BoxWithConstraints(
        modifier = modifier.width(trackWidth),
        contentAlignment = Alignment.TopCenter,
    ) {
        val trackHeightPx = with(density) { maxHeight.toPx() }
        if (trackHeightPx <= 0f) return@BoxWithConstraints

        val geometry = LightScrollBarGeometry(
            trackWidthPx = with(density) { trackWidth.toPx() },
            trackHeightPx = trackHeightPx,
            touchWidthPx = with(density) { touchWidth.toPx() },
            contentScrollOffsetPx = contentScrollOffsetPx,
            maxContentScrollOffsetPx = maxContentScrollOffsetPx,
        )
        val thumbOffsetDp = with(density) { geometry.thumbOffsetPx.toDp() }
        val thumbHeightDp = with(density) { geometry.thumbHeightPx.toDp() }
        val currentOnScrollTo by rememberUpdatedState(onScrollTo)
        val currentGeometry by rememberUpdatedState(geometry)

        fun handleTrackTap(xPx: Float, yPx: Float) {
            val geometry = currentGeometry
            if (!geometry.containsTouchX(xPx)) return
            if (geometry.containsThumb(xPx, yPx)) return

            val targetThumbTopPx = yPx - geometry.thumbHeightPx / 2f
            currentOnScrollTo(geometry.contentScrollOffsetToPlaceThumbTopAt(targetThumbTopPx))
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startGeometry = currentGeometry
                        if (!startGeometry.containsThumb(down.position.x, down.position.y)) {
                            return@awaitEachGesture
                        }

                        down.consume()
                        val dragStartThumbOffsetPx = startGeometry.thumbOffsetPx
                        var dragAmountPx = 0f

                        drag(down.id) { change ->
                            change.consume()
                            val geometry = currentGeometry

                            dragAmountPx += change.position.y - change.previousPosition.y
                            val newThumbTop = (dragStartThumbOffsetPx + dragAmountPx)
                                .coerceIn(0f, geometry.maxThumbOffsetPx)
                            currentOnScrollTo(geometry.contentScrollOffsetToPlaceThumbTopAt(newThumbTop))
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        handleTrackTap(offset.x, offset.y)
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .width(railWidth)
                    .fillMaxHeight()
                    .align(Alignment.Center)
                    .background(barColor),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = thumbOffsetDp)
                    .width(trackWidth)
                    .height(thumbHeightDp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(thumbWidth)
                        .fillMaxHeight()
                        .background(barColor),
                )
            }
        }
    }
}

