package nodomain.freeyourgadget.gadgetbridge.ui.light

import nodomain.freeyourgadget.gadgetbridge.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.annotation.DrawableRes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

enum class LightTextVariant { Title, Heading, Copy, Button, Detail, Fine, Hero, ListNumber, Caps, Bar }

@Composable
fun LightText(
    text: String,
    variant: LightTextVariant = LightTextVariant.Copy,
    modifier: Modifier = Modifier,
    secondary: Boolean = false,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    color: androidx.compose.ui.graphics.Color? = null,
) {
    val style: TextStyle = when (variant) {
        LightTextVariant.Title -> LightThemeTokens.typography.title
        LightTextVariant.Heading -> LightThemeTokens.typography.heading
        LightTextVariant.Copy -> LightThemeTokens.typography.copy
        LightTextVariant.Button -> LightThemeTokens.typography.button
        LightTextVariant.Detail -> LightThemeTokens.typography.detail
        LightTextVariant.Fine -> LightThemeTokens.typography.fine
        LightTextVariant.Hero -> LightThemeTokens.typography.hero
        LightTextVariant.ListNumber -> LightThemeTokens.typography.listNumber
        LightTextVariant.Caps -> LightThemeTokens.typography.caps
        LightTextVariant.Bar -> LightThemeTokens.typography.bar
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = (if (textAlign == null) style else style.copy(textAlign = textAlign)).copy(
            color = color ?: if (secondary) LightThemeTokens.colors.contentSecondary else LightThemeTokens.colors.content,
        ),
        maxLines = maxLines,
        overflow = overflow,
    )
}

data class LightTopBarAction(
    val label: String,
    val contentDescription: String = label,
    val onClick: (() -> Unit)? = null,
    val enabled: Boolean = true,
    @DrawableRes val iconRes: Int? = null,
)

fun LightTopBarBackAction(contentDescription: String, onClick: () -> Unit) =
    LightTopBarAction(
        label = "",
        contentDescription = contentDescription,
        onClick = onClick,
        iconRes = R.drawable.ic_lightos_back,
    )

sealed interface LightTopBarCenter {
    data class Text(val value: String, val onClick: (() -> Unit)? = null) : LightTopBarCenter
    data class TwoLine(val first: String, val second: String, val onClick: (() -> Unit)? = null) : LightTopBarCenter
}

@Composable
fun LightTopBar(
    leftAction: LightTopBarAction? = null,
    center: LightTopBarCenter? = null,
    rightAction: LightTopBarAction? = null,
    modifier: Modifier = Modifier,
) {
    // LightOS top bar: 3 grid units tall, Fine text (Light SDK LightTopBar.kt).
    val height = 3f.lightGridUnitsAsDp()
    Box(modifier.fillMaxWidth().height(height).padding(horizontal = 1f.lightGridUnitsAsDp())) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            LightTopBarActionView(leftAction, Modifier.widthIn(max = 120.dp))
            Spacer(Modifier.weight(1f))
            LightTopBarActionView(rightAction, Modifier.widthIn(max = 160.dp))
        }
        Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            when (val value = center) {
                is LightTopBarCenter.Text -> LightText(
                    value.value, LightTextVariant.Fine,
                    Modifier.widthIn(max = 170.dp)
                        .then(if (value.onClick != null) Modifier.semantics {
                            role = Role.Button
                            contentDescription = value.value
                        } else Modifier)
                        .lightClickable(enabled = value.onClick != null) { value.onClick?.invoke() },
                    textAlign = TextAlign.Center,
                    // One line always: a long title ends in … instead of wrapping under the bar.
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                is LightTopBarCenter.TwoLine -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LightText(value.first, LightTextVariant.Detail)
                    LightText(value.second, LightTextVariant.Detail)
                }
                null -> Unit
            }
        }
    }
}

@Composable
private fun LightTopBarActionView(action: LightTopBarAction?, modifier: Modifier) {
    if (action == null) return
    val actionModifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                role = Role.Button
                contentDescription = action.contentDescription
                if (!action.enabled || action.onClick == null) disabled()
            }
            .lightClickable(enabled = action.enabled && action.onClick != null) { action.onClick?.invoke() }
    if (action.iconRes != null) {
        Box(actionModifier, contentAlignment = Alignment.Center) {
            Image(
                painter = painterResource(action.iconRes),
                contentDescription = null,
                modifier = Modifier.size(2f.lightGridUnitsAsDp()),
                colorFilter = ColorFilter.tint(
                    if (action.enabled) LightThemeTokens.colors.content else LightThemeTokens.colors.contentSecondary,
                ),
            )
        }
    } else {
        // A word in the corner, LightOS style: tracked capitals (MENU, WEEK).
        Box(actionModifier, contentAlignment = Alignment.Center) {
            LightText(
                text = action.label.uppercase(),
                variant = LightTextVariant.Bar,
                secondary = !action.enabled,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun LightRow(
    title: String,
    detail: String? = null,
    trailing: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val clickHandler = onClick
    val interactionModifier = if (clickHandler != null) {
        Modifier.semantics {
            role = Role.Button
            contentDescription = buildString {
                append(title)
                if (!detail.isNullOrBlank()) append(", ").append(detail)
            }
        }
    } else Modifier
    Row(
        modifier = modifier.fillMaxWidth()
            .then(interactionModifier)
            .lightClickable(enabled = clickHandler != null) { clickHandler?.invoke() }
            .padding(
                horizontal = 1f.lightGridUnitsAsDp(),
                vertical = LightSpacing.rowVertical,
            )
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // LightOS menus are uppercase words with nothing under them; a row that only shows
        // information keeps its second line.
        Column(Modifier.weight(1f)) {
            LightText(if (clickHandler != null) title.uppercase() else title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null && clickHandler == null) LightText(detail, LightTextVariant.Copy, secondary = true)
        }
        if (trailing != null) LightText(
            trailing,
            LightTextVariant.Copy,
            Modifier.widthIn(max = 140.dp),
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/** LightOS-style line-and-dot switch for settings rows, with native switch semantics. */
@Composable
fun LightSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    enabled: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        modifier = modifier.fillMaxWidth()
            .padding(horizontal = 1f.lightGridUnitsAsDp(), vertical = LightSpacing.rowVertical)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(Modifier.size(width = 12.dp, height = 1.dp))
        }
        Column(Modifier.weight(1f)) {
            LightText(title, secondary = !enabled)
            if (detail != null) LightText(detail, LightTextVariant.Detail, secondary = true)
        }
        AndroidView(
            factory = { viewContext -> nodomain.freeyourgadget.gadgetbridge.ui.light.LightSwitch(viewContext, null) },
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            update = { lightSwitch ->
                lightSwitch.isEnabled = enabled
                lightSwitch.setOnCheckedChangeListener(null)
                if (lightSwitch.isChecked != checked) lightSwitch.isChecked = checked
                lightSwitch.contentDescription = buildString {
                    append(title)
                    append(", ").append(context.getString(if (checked) R.string.on else R.string.off))
                }
                lightSwitch.setOnCheckedChangeListener { _, next -> onCheckedChange(next) }
            },
        )
    }
}

@Composable
fun LightSectionLabel(text: String, modifier: Modifier = Modifier) {
    LightText(text, LightTextVariant.Detail, modifier.padding(top = LightSpacing.section, bottom = LightSpacing.textGap), secondary = true)
}

@Composable
fun LightStateMessage(message: String, modifier: Modifier = Modifier) {
    LightText(message, modifier = modifier.padding(vertical = LightSpacing.section))
}

@Composable
fun LightTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val colors = LightThemeTokens.colors
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth()
            .padding(vertical = LightSpacing.rowVertical)
            .semantics { contentDescription = hint },
        textStyle = LightThemeTokens.typography.copy.copy(color = colors.content),
        cursorBrush = SolidColor(colors.content),
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        decorationBox = { innerTextField ->
            Box {
                if (value.isEmpty()) {
                    LightText(hint, LightTextVariant.Copy, secondary = true)
                }
                innerTextField()
            }
        },
    )
}

@Composable
fun LightEmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = LightSpacing.section),
    ) {
        LightText(title, LightTextVariant.Heading)
        LightText(message, LightTextVariant.Detail, secondary = true)
    }
}

data class LightMetric(
    val label: String,
    val value: String,
    val detail: String? = null,
    val target: String? = null,
    val progress: Float? = null,
)

@Composable
fun LightMetricRow(metric: LightMetric, modifier: Modifier = Modifier) {
    val description = buildString {
        append(metric.label).append(", ").append(metric.value)
        metric.detail?.takeIf { it.isNotBlank() }?.let { append(", ").append(it) }
        metric.target?.let { append(", target ").append(it) }
    }
    Column(
        modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 1f.lightGridUnitsAsDp(), vertical = LightSpacing.rowVertical),
    ) {
        Row(Modifier.fillMaxWidth()) {
            LightText(metric.label, LightTextVariant.Detail, Modifier.weight(1f))
            LightText(metric.value, modifier = Modifier.widthIn(max = 160.dp), textAlign = TextAlign.End)
        }
        if (metric.target != null && metric.progress != null) {
            LightText("${metric.value} / ${metric.target}", LightTextVariant.Detail, secondary = true)
            Spacer(Modifier.height(LightSpacing.textGap))
            LightProgressBar(metric.progress)
        } else if (metric.progress != null) {
            if (metric.detail != null) LightText(metric.detail, LightTextVariant.Detail, secondary = true)
            Spacer(Modifier.height(LightSpacing.textGap))
            LightProgressBar(metric.progress)
        } else if (metric.detail != null) {
            LightText(metric.detail, LightTextVariant.Detail, secondary = true)
        }
    }
}

@Composable
fun LightDetailFrame(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 1f.lightGridUnitsAsDp())) {
        LightText(title, LightTextVariant.Heading)
        if (subtitle != null) {
            LightText(subtitle, LightTextVariant.Detail, secondary = true)
        }
        content()
    }
}

@Composable
fun LightMetricSection(
    title: String,
    metrics: List<LightMetric>,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        LightSectionLabel(title, Modifier.padding(horizontal = 1f.lightGridUnitsAsDp()))
        if (metrics.isEmpty()) {
            LightStateMessage("No data for this section", Modifier.padding(horizontal = 1f.lightGridUnitsAsDp()))
        } else {
            metrics.forEach { LightMetricRow(it) }
        }
    }
}

@Composable
fun LightChartFrame(
    title: String,
    hasData: Boolean,
    emptyMessage: String = "No chart data available",
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 1f.lightGridUnitsAsDp())) {
        LightSectionLabel(title)
        if (hasData) content() else LightStateMessage(emptyMessage)
    }
}

@Composable
fun LightProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth()
            .height(0.5f.lightGridUnitsAsDp())
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f)
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(0.1f.lightGridUnitsAsDp()).background(LightThemeTokens.colors.content))
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(0.5f.lightGridUnitsAsDp()).background(LightThemeTokens.colors.content))
    }
}

@Composable
fun LightScrollContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // LightOS scroll view with its own scrollbar in the right gutter (Light SDK LightScrollView).
    LightScrollView(modifier.fillMaxSize(), scrollBarPosition = LightScrollBarPosition.Outside, content = content)
}
