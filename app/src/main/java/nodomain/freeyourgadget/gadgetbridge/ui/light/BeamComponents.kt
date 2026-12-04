package nodomain.freeyourgadget.gadgetbridge.ui.light

import androidx.compose.foundation.background
import nodomain.freeyourgadget.gadgetbridge.ui.light.lightClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Beam's screen-level building blocks, on top of the Light kit in LightComponents.kt.
 *
 * Rules: one column on the Light grid, labels small and gray, values large and white,
 * thin rules between blocks, and a › on anything that opens something.
 */

/** Horizontal inset every Beam screen uses: one column of the 27-column Light grid. */
@Composable
fun beamInset() = 1f.lightGridUnitsAsDp()

@Composable
fun LightRule(modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth()
            .padding(horizontal = beamInset())
            .height(1.dp)
            .background(LightThemeTokens.colors.contentSecondary.copy(alpha = 0.35f)),
    )
}

/**
 * One stat on the board: label and › on top, the value large, its meaning beside it, and an
 * optional progress line. The whole block is the tap target, ruled off from its neighbors.
 */
@Composable
fun LightBoardBlock(metric: LightMetric, tappable: Boolean = true, modifier: Modifier = Modifier) {
    val description = buildString {
        append(metric.label).append(", ").append(metric.value)
        metric.detail?.takeIf { it.isNotBlank() }?.let { append(", ").append(it) }
    }
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description }) {
        Column(
            Modifier.fillMaxWidth()
                .padding(horizontal = beamInset())
                .padding(top = 14.dp, bottom = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LightText(metric.label, LightTextVariant.Detail, Modifier.weight(1f), secondary = true)
                if (tappable) LightText("›", LightTextVariant.Button, secondary = true)
            }
            Spacer(Modifier.height(2.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                LightText(metric.value, LightTextVariant.Heading, maxLines = 1)
                Spacer(Modifier.width(12.dp).weight(1f))
                val side = metric.target?.let { "of $it" } ?: metric.detail
                if (side != null) {
                    LightText(
                        side,
                        LightTextVariant.Detail,
                        Modifier.widthIn(max = 200.dp).padding(bottom = 4.dp),
                        secondary = true,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            metric.progress?.let {
                Spacer(Modifier.height(10.dp))
                LightProgressBar(it)
            }
        }
        LightRule()
    }
}

/** A label on the left and its value on the right, for lists of figures. */
@Composable
fun LightStatRow(
    label: String,
    value: String,
    note: String? = null,
    modifier: Modifier = Modifier,
    swatch: androidx.compose.ui.graphics.Color? = null,
) {
    Row(
        modifier.fillMaxWidth()
            .padding(horizontal = beamInset())
            .heightIn(min = 40.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (swatch != null) {
            Box(Modifier.width(10.dp).height(10.dp).background(swatch))
            Spacer(Modifier.width(10.dp))
        }
        LightText(label, LightTextVariant.Copy, Modifier.weight(1f))
        if (note != null) {
            LightText(note, LightTextVariant.Detail, Modifier.padding(end = 12.dp), secondary = true)
        }
        LightText(value, LightTextVariant.Copy, textAlign = TextAlign.End)
    }
}

/** Small gray heading above a group, with breathing room above it. */
@Composable
fun LightGroupLabel(text: String, modifier: Modifier = Modifier) {
    LightText(
        text,
        LightTextVariant.Detail,
        modifier.fillMaxWidth().padding(horizontal = beamInset()).padding(top = 20.dp, bottom = 6.dp),
        secondary = true,
    )
}

/** ‹ day › row under a detail screen's top bar. Tapping the center returns to today. */
@Composable
fun LightDateStepper(
    title: String,
    subtitle: String?,
    canGoForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = beamInset()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepperArrow("‹", "Previous", true, onPrevious)
        Column(
            Modifier.weight(1f)
                .lightClickable(enabled = onToday != null) { onToday?.invoke() },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LightText(title, LightTextVariant.Button, textAlign = TextAlign.Center)
            if (subtitle != null) LightText(subtitle, LightTextVariant.Detail, secondary = true, textAlign = TextAlign.Center)
        }
        StepperArrow("›", "Next", canGoForward, onNext)
    }
    LightRule()
}

@Composable
private fun StepperArrow(glyph: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .lightClickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LightText(glyph, LightTextVariant.Heading, secondary = !enabled)
    }
}

/** A detail screen: back, title, then scrolling content. */
@Composable
fun BeamDetailScaffold(
    title: String,
    onBack: () -> Unit,
    header: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(LightThemeTokens.colors.background)) {
        LightTopBar(
            leftAction = LightTopBarBackAction("Back", onBack),
            center = LightTopBarCenter.Text(title),
        )
        header()
        LightScrollContainer(Modifier.weight(1f)) {
            content()
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** Big headline figure with a gray line under it. */
@Composable
fun LightHeadline(value: String, caption: String?) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = beamInset()).padding(top = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        LightText(value, LightTextVariant.Heading)
        if (caption != null) LightText(caption, LightTextVariant.Detail, secondary = true)
    }
}

/**
 * Beam's fixed sizes, so every screen draws charts and spacing the same way.
 */
object BeamSizes {
    /** Any chart across a day or a workout. */
    val chart = 120.dp
    /** Seven-day comparison bars under a chart. */
    val week = 72.dp
    /** A workout's route. */
    val route = 220.dp
}

/** A message in place of content, aligned with everything else on the grid. */
@Composable
fun BeamMessage(text: String) {
    LightText(
        text,
        LightTextVariant.Copy,
        Modifier.fillMaxWidth().padding(horizontal = beamInset()).padding(vertical = 20.dp),
        secondary = true,
    )
}

/** Up to three headline figures side by side, each with its label under it. */
@Composable
fun LightStatStrip(stats: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (stats.isEmpty()) return
    Row(modifier.fillMaxWidth().padding(horizontal = beamInset()).padding(vertical = 10.dp)) {
        stats.take(3).forEach { (label, value) ->
            Column(Modifier.weight(1f)) {
                LightText(value, LightTextVariant.Copy, maxLines = 1, overflow = TextOverflow.Ellipsis)
                LightText(label, LightTextVariant.Detail, secondary = true, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A plain table: gray header, figures in rows, thin rules. Every Beam table uses Detail type so
 * five columns still fit the Light Phone's width.
 */
@Composable
fun LightTable(header: List<String>, rows: List<List<String>>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    val columns = maxOf(header.size, rows.maxOf { it.size })
    Column(modifier.fillMaxWidth().padding(horizontal = beamInset())) {
        if (header.isNotEmpty()) {
            TableLine(header, columns, secondary = true)
            Box(Modifier.fillMaxWidth().height(1.dp).background(LightThemeTokens.colors.contentSecondary.copy(alpha = 0.35f)))
        }
        rows.forEach { TableLine(it, columns, secondary = false) }
    }
}

@Composable
private fun TableLine(cells: List<String>, columns: Int, secondary: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        for (i in 0 until columns) {
            LightText(
                cells.getOrElse(i) { "" },
                LightTextVariant.Detail,
                Modifier.weight(if (i == 0) 0.7f else 1f),
                secondary = secondary,
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
