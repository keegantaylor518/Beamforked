package nodomain.freeyourgadget.gadgetbridge.ui.light

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nodomain.freeyourgadget.gadgetbridge.R

/**
 * Beam's screen-level building blocks, on top of the Light kit in LightComponents.kt.
 *
 * The 0.10 rules, taken from LightOS's own tools: plain text, no dividers, no ›, no color.
 * One big light number per screen with its unit in small tracked capitals; every line under it
 * in Copy; actions in the bottom bar; one uppercase word in the top-right corner.
 */

/** Horizontal inset every Beam screen uses: one column of the 27-column Light grid. */
@Composable
fun beamInset() = 1f.lightGridUnitsAsDp()

/** Beam's vertical rhythm, in Light grid units, so every screen breathes the same way. */
object BeamSpace {
    /** Between the groups of a screen: hero, graphic, figures. */
    @Composable fun group(): Dp = 0.9f.lightGridUnitsAsDp()
    /** Between lines of figures and list items. */
    @Composable fun line(): Dp = 0.35f.lightGridUnitsAsDp()
}

/** Kept for call sites from 0.9: LightOS separates with space, not lines. */
@Composable
fun LightRule(modifier: Modifier = Modifier) {
    Spacer(modifier.height(0.dp))
}

// ---------------------------------------------------------------------------------------------
// Frame

/**
 * A Beam screen: back and title on top, an optional word in the corner, content, and an optional
 * bottom bar. With [scroll] false the content area is a fixed column the screen's parts spread
 * out in (use [BeamFill] for the stretchy part); with [scroll] true it scrolls.
 */
@Composable
fun BeamScreen(
    title: String,
    onBack: (() -> Unit)?,
    corner: LightTopBarAction? = null,
    bottom: (@Composable () -> Unit)? = null,
    scroll: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(LightThemeTokens.colors.background)) {
        LightTopBar(
            leftAction = onBack?.let { LightTopBarBackAction("Back", it) },
            center = LightTopBarCenter.Text(title),
            rightAction = corner,
        )
        if (scroll) {
            LightScrollContainer(Modifier.weight(1f)) {
                Spacer(Modifier.height(BeamSpace.line()))
                content()
                Spacer(Modifier.height(BeamSpace.group()))
            }
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .padding(top = BeamSpace.line(), bottom = BeamSpace.line() * 2),
            ) { content() }
        }
        bottom?.invoke()
    }
}

/** The part of a [BeamScreen] that grows to take whatever height is left, e.g. a chart. */
@Composable
fun ColumnScope.BeamFill(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.weight(1f).fillMaxWidth().padding(vertical = BeamSpace.group()), content = content)
}

/** Old name for a scrolling detail screen. */
@Composable
fun BeamDetailScaffold(
    title: String,
    onBack: () -> Unit,
    header: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    BeamScreen(title, onBack, scroll = true) {
        header()
        content()
    }
}

/** LightOS bottom bar, 4 grid units: ‹ LABEL › to step through days, or one word. */
@Composable
fun BeamBottomBar(
    label: String,
    onLabel: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    nextEnabled: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth().height(4f.lightGridUnitsAsDp()).padding(horizontal = 1.5f.lightGridUnitsAsDp()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onPrevious != null) BarChevron(mirrored = false, label = "Previous", enabled = true, onClick = onPrevious)
        else if (onNext != null) Spacer(Modifier.width(48.dp))
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .then(if (onLabel != null) Modifier.semantics { role = Role.Button } else Modifier)
                .lightClickable(enabled = onLabel != null) { onLabel?.invoke() },
            contentAlignment = Alignment.Center,
        ) {
            LightText(label.uppercase(), LightTextVariant.Bar, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onNext != null) BarChevron(mirrored = true, label = "Next", enabled = nextEnabled, onClick = onNext)
        else if (onPrevious != null) Spacer(Modifier.width(48.dp))
    }
}

@Composable
private fun BarChevron(mirrored: Boolean, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp)
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .lightClickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_lightos_back),
            contentDescription = null,
            modifier = Modifier.size(2f.lightGridUnitsAsDp()).graphicsLayer { if (mirrored) scaleX = -1f },
            colorFilter = ColorFilter.tint(
                if (enabled) LightThemeTokens.colors.content else LightThemeTokens.colors.contentSecondary.copy(alpha = 0.5f),
            ),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Figures

/** The one big number on a screen: value, its unit in tracked capitals, and a line under it. */
@Composable
fun BeamHero(value: String, unit: String?, subline: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = beamInset())) {
        Row(verticalAlignment = Alignment.Bottom) {
            LightText(value, LightTextVariant.Hero, Modifier.alignByBaseline(), maxLines = 1)
            if (unit != null) {
                Spacer(Modifier.width(12.dp))
                LightText(unit.uppercase(), LightTextVariant.Caps, Modifier.alignByBaseline(), maxLines = 1)
            }
        }
        if (subline != null) {
            Spacer(Modifier.height(BeamSpace.line()))
            LightText(subline, LightTextVariant.Copy, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Figures two to a line, number first ("1:12 deep", "8.4 km"), with room between lines. */
@Composable
fun BeamStatGrid(items: List<String>, modifier: Modifier = Modifier, columns: Int = 2, rows: Int = 0) {
    if (items.isEmpty() && rows == 0) return
    // Lines that won't fit half the width get the whole width instead of being cut off.
    @Suppress("NAME_SHADOWING")
    val columns = if (items.any { it.length > 17 }) 1 else columns
    // [rows] fixes the block's height so the graphic above is the same size on every page.
    @Suppress("NAME_SHADOWING")
    val items = if (rows > 0) (items.take(rows * columns) + List((rows * columns - items.size).coerceAtLeast(0)) { "" }) else items
    Column(
        modifier.fillMaxWidth().padding(horizontal = beamInset()),
        verticalArrangement = Arrangement.spacedBy(BeamSpace.line()),
    ) {
        items.chunked(columns).forEach { line ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(beamInset())) {
                for (i in 0 until columns) {
                    LightText(
                        line.getOrElse(i) { "" },
                        LightTextVariant.Copy,
                        Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * The figures at the bottom of a filling screen: always three lines tall, so the hero and the
 * graphic land in the same place on every page however many figures there are.
 */
@Composable
fun BeamFigures(items: List<String>, modifier: Modifier = Modifier) = BeamStatGrid(items, modifier, rows = 3)

/** Small tracked capitals on their own line, e.g. a lane or section name. */
@Composable
fun BeamCaps(text: String, modifier: Modifier = Modifier) {
    LightText(text.uppercase(), LightTextVariant.Caps, modifier.padding(horizontal = beamInset()), maxLines = 1)
}

/** One plain list item, LightOS menu style: uppercase Copy, no rule, no ›. */
@Composable
fun BeamListItem(
    text: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Gray but still tappable: the options not chosen in a choice list. */
    dimmed: Boolean = false,
) {
    LightText(
        text.uppercase(),
        LightTextVariant.Copy,
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.semantics { role = Role.Button } else Modifier)
            .lightClickable(enabled = enabled && onClick != null) { onClick?.invoke() }
            .padding(horizontal = beamInset(), vertical = 0.75f.lightGridUnitsAsDp()),
        secondary = !enabled || dimmed,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A two-line list item: what it is, then when and how long. Both lines white, as in Messages. */
@Composable
fun BeamTwoLineItem(first: String, second: String?, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.semantics(mergeDescendants = true) { role = Role.Button } else Modifier)
            .lightClickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = beamInset(), vertical = 0.45f.lightGridUnitsAsDp()),
    ) {
        LightText(first, LightTextVariant.Copy, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (second != null) LightText(second, LightTextVariant.Copy, secondary = true, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * One stat on the board: the number large and light, its name in tracked capitals beside it.
 * The whole line is the tap target.
 */
@Composable
fun LightBoardBlock(metric: LightMetric, tappable: Boolean = true, modifier: Modifier = Modifier) {
    val description = buildString {
        append(metric.label).append(", ").append(metric.value)
        metric.detail?.takeIf { it.isNotBlank() }?.let { append(", ").append(it) }
    }
    Row(
        modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = description
                if (tappable) role = Role.Button
            }
            .padding(horizontal = beamInset(), vertical = 0.45f.lightGridUnitsAsDp()),
        verticalAlignment = Alignment.Bottom,
    ) {
        // A board line is a number. Anything longer (a widget that still returns a phrase) drops
        // to Copy size so it can't push the board past the screen.
        val value = metric.value.replace(Regex("""(?<=\d)[.,]0$"""), "")
        val short = value.length <= 7
        // Every board line reserves the width of "00:00" for its number, so the names form a
        // straight column down the board however wide each number is.
        val numberWidth = with(androidx.compose.ui.platform.LocalDensity.current) {
            androidx.compose.ui.text.rememberTextMeasurer()
                .measure("00:00", LightThemeTokens.typography.listNumber).size.width.toDp()
        }
        LightText(
            value,
            if (short) LightTextVariant.ListNumber else LightTextVariant.Copy,
            Modifier.alignByBaseline().widthIn(min = numberWidth).then(if (short) Modifier else Modifier.widthIn(max = 220.dp)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(14.dp))
        LightText(
            metric.label.uppercase(),
            LightTextVariant.Caps,
            Modifier.alignByBaseline().weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Older pieces, restyled to the same rules for the scrolling secondary screens.

/** A figure with its label after it, number first, as in the stat grids. */
@Composable
fun LightStatRow(
    label: String,
    value: String,
    note: String? = null,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") swatch: androidx.compose.ui.graphics.Color? = null,
) {
    Row(
        modifier.fillMaxWidth()
            .padding(horizontal = beamInset())
            .padding(vertical = BeamSpace.line() / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LightText(value, LightTextVariant.Copy)
        Spacer(Modifier.width(10.dp))
        LightText(label.lowercase(), LightTextVariant.Copy, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (note != null) LightText(note, LightTextVariant.Copy, secondary = true, textAlign = TextAlign.End)
    }
}

/** A group name in tracked capitals, with room above it. */
@Composable
fun LightGroupLabel(text: String, modifier: Modifier = Modifier) {
    LightText(
        text.uppercase(),
        LightTextVariant.Caps,
        modifier.fillMaxWidth().padding(horizontal = beamInset()).padding(top = BeamSpace.group(), bottom = BeamSpace.line()),
    )
}

/** ‹ day › as a bottom bar. Tapping the label returns to today. */
@Composable
fun LightDateStepper(
    title: String,
    @Suppress("UNUSED_PARAMETER") subtitle: String?,
    canGoForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: (() -> Unit)? = null,
) {
    BeamBottomBar(title, onToday, onPrevious, onNext, canGoForward)
}

/** Big headline figure with a line under it. */
@Composable
fun LightHeadline(value: String, caption: String?) {
    BeamHero(value, null, caption, Modifier.padding(bottom = BeamSpace.group()))
}

/** Beam's fixed sizes, for graphics inside scrolling screens. */
object BeamSizes {
    val chart = 140.dp
    val week = 96.dp
    val route = 220.dp
}

/** A message in place of content, aligned with everything else on the grid. */
@Composable
fun BeamMessage(text: String) {
    LightText(
        text,
        LightTextVariant.Copy,
        Modifier.fillMaxWidth().padding(horizontal = beamInset()).padding(vertical = BeamSpace.group()),
        secondary = true,
    )
}

/** Up to three figures side by side, each with its name in capitals under it. */
@Composable
fun LightStatStrip(stats: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (stats.isEmpty()) return
    Row(modifier.fillMaxWidth().padding(horizontal = beamInset()).padding(vertical = BeamSpace.line())) {
        stats.take(3).forEach { (label, value) ->
            Column(Modifier.weight(1f)) {
                LightText(value, LightTextVariant.Copy, maxLines = 1, overflow = TextOverflow.Ellipsis)
                LightText(label.uppercase(), LightTextVariant.Caps, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A plain table: header in tracked capitals, figures in Copy, no rules. Columns past the first
 * align right.
 */
@Composable
fun LightTable(header: List<String>, rows: List<List<String>>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    val columns = maxOf(header.size, rows.maxOf { it.size })
    if (columns > 3) return LightRowBlocks(header, rows, modifier)
    Column(modifier.fillMaxWidth().padding(horizontal = beamInset())) {
        if (header.isNotEmpty()) TableLine(header, columns, LightTextVariant.Caps)
        rows.forEach { TableLine(it, columns, LightTextVariant.Copy) }
    }
}

/**
 * More than three columns don't fit the Light Phone's width without cutting every cell off, so
 * each row becomes a block: its first cell (the split number) in capitals, then its figures two
 * to a line. A bare number gets its column name after it ("3299 distance").
 */
@Composable
private fun LightRowBlocks(header: List<String>, rows: List<List<String>>, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = beamInset()), verticalArrangement = Arrangement.spacedBy(BeamSpace.group())) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                LightText(row.firstOrNull().orEmpty().uppercase(), LightTextVariant.Caps, Modifier.width(2.5f.lightGridUnitsAsDp()).padding(top = 6.dp), maxLines = 1)
                val figures = row.drop(1).mapIndexedNotNull { i, cell ->
                    if (cell.isBlank() || cell == "–") null else tidyCell(cell, header.getOrNull(i + 1))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BeamSpace.line())) {
                    figures.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(beamInset())) {
                            for (i in 0 until 2) {
                                LightText(pair.getOrElse(i) { "" }, LightTextVariant.Copy, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Whole numbers for long decimals, and the column's name after a figure that has no unit. */
private fun tidyCell(cell: String, header: String?): String {
    // A split's distance comes through in feet or metres; a third of a mile reads better as miles.
    Regex("""^(\d+(?:\.\d+)?) ft$""").find(cell)?.let { m ->
        val ft = m.groupValues[1].toDouble()
        if (ft >= 528) return "%.2f mi".format(ft / 5280)
    }
    Regex("""^(\d+(?:\.\d+)?) m$""").find(cell)?.let { m ->
        val metres = m.groupValues[1].toDouble()
        if (metres >= 1000) return "%.2f km".format(metres / 1000)
    }
    val rounded = Regex("""(\d{3,})[.,]\d+""").replace(cell) { it.groupValues[1] }
    val hasUnit = rounded.any { it.isLetter() } || rounded.contains(':')
    return if (hasUnit || header.isNullOrBlank()) rounded else "$rounded ${header.lowercase()}"
}

@Composable
private fun TableLine(cells: List<String>, columns: Int, variant: LightTextVariant) {
    Row(Modifier.fillMaxWidth().padding(vertical = BeamSpace.line() / 2), verticalAlignment = Alignment.Bottom) {
        for (i in 0 until columns) {
            LightText(
                cells.getOrElse(i) { "" }.let { if (variant == LightTextVariant.Caps) it.uppercase() else it },
                variant,
                Modifier.weight(if (i == 0) 0.7f else 1f),
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
