package com.example.amoledgallery.ui.editor.color

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tonality
import androidx.compose.material.icons.rounded.Vignette
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.amoledgallery.PerformanceProfile
import com.example.amoledgallery.ui.design.LocalGraphicsQuality
import com.example.amoledgallery.ui.design.pressScale
import com.example.amoledgallery.ui.theme.DesignLanguage
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.onAccent
import kotlin.math.abs
import kotlin.math.roundToInt

/** iOS system green, used by iOS switches. */
private val IosGreen = Color(0xFF34C759)

/** Whether small UI animations run (off on the lowest graphics quality). */
@Composable
internal fun editorAnimations(): Boolean = LocalGraphicsQuality.current != PerformanceProfile.LOW

internal fun ColorGrade.Adjustment.icon(): ImageVector = when (this) {
    ColorGrade.Adjustment.EXPOSURE -> Icons.Rounded.Exposure
    ColorGrade.Adjustment.BRIGHTNESS -> Icons.Rounded.LightMode
    ColorGrade.Adjustment.CONTRAST -> Icons.Rounded.Contrast
    ColorGrade.Adjustment.SHADOWS -> Icons.Rounded.Tonality
    ColorGrade.Adjustment.HIGHLIGHTS -> Icons.Rounded.WbSunny
    ColorGrade.Adjustment.SATURATION -> Icons.Rounded.WaterDrop
    ColorGrade.Adjustment.WARMTH -> Icons.Rounded.Thermostat
    ColorGrade.Adjustment.TINT -> Icons.Rounded.Palette
    ColorGrade.Adjustment.VIGNETTE -> Icons.Rounded.Vignette
    ColorGrade.Adjustment.FADE -> Icons.Rounded.Gradient
}

/** A slider value as shown next to the slider: "+25", "−40", "0". */
internal fun formatSliderValue(value: Int, signed: Boolean): String = when {
    signed && value > 0 -> "+$value"
    value < 0 -> "\u2212${-value}"
    else -> value.toString()
}

// ---------------------------------------------------------------------------------------------
// Slider
// ---------------------------------------------------------------------------------------------

/**
 * A whole-number slider over [range] in the design language's style. Ranges that include 0 below their
 * maximum (−100..100) fill from the centre, like the photo editors of each system.
 */
@Composable
internal fun ThemedEditorSlider(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val theme = LocalAppTheme.current
    val palette = theme.palette
    val language = theme.language
    val haptic = LocalHapticFeedback.current
    val latestValue by rememberUpdatedState(value)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val bipolar = range.first < 0

    val height: Dp = when (language) {
        DesignLanguage.XIAOMI_HYPEROS -> 32.dp
        DesignLanguage.GOOGLE_EXPRESSIVE -> 44.dp
        else -> 36.dp
    }
    // Horizontal inset so round thumbs don't get clipped at the ends.
    val inset: Dp = when (language) {
        DesignLanguage.XIAOMI_HYPEROS -> 0.dp
        DesignLanguage.GOOGLE_EXPRESSIVE -> 2.dp
        DesignLanguage.IOS_LIQUID_GLASS -> 14.dp
        else -> 11.dp
    }

    fun valueAt(x: Float, width: Float, insetPx: Float): Int {
        val usable = (width - 2 * insetPx).coerceAtLeast(1f)
        val fraction = ((x - insetPx) / usable).coerceIn(0f, 1f)
        return (range.first + fraction * (range.last - range.first)).roundToInt()
    }

    fun emit(newValue: Int) {
        val old = latestValue
        if (newValue == old) return
        // A light tick when crossing or landing on zero, the "no change" point.
        if (bipolar && (newValue == 0 || (old < 0) != (newValue < 0))) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        latestOnChange(newValue)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (enabled) 1f else 0.4f)
            .semantics {
                contentDescription = label
                stateDescription = formatSliderValue(value, bipolar)
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat(), range.last - range.first - 1)
                if (enabled) setProgress { target -> emit(target.roundToInt().coerceIn(range)); true }
            }
            .then(
                if (!enabled) Modifier else Modifier
                    .pointerInput(range, language) {
                        detectTapGestures { offset -> emit(valueAt(offset.x, size.width.toFloat(), inset.toPx())) }
                    }
                    .pointerInput(range, language) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            emit(valueAt(change.position.x, size.width.toFloat(), inset.toPx()))
                        }
                    }
            )
    ) {
        val insetPx = inset.toPx()
        val left = insetPx
        val right = size.width - insetPx
        val span = range.last - range.first
        val fraction = if (span == 0) 0f else (value - range.first).toFloat() / span
        val zeroFraction = if (bipolar) (0f - range.first) / span else 0f
        val x = left + (right - left) * fraction
        val zeroX = left + (right - left) * zeroFraction
        val cy = size.height / 2f
        when (language) {
            DesignLanguage.IOS_LIQUID_GLASS -> drawIosSlider(left, right, cy, x, zeroX, bipolar)
            DesignLanguage.XIAOMI_HYPEROS -> drawHyperOsSlider(x, zeroX, bipolar, palette.accent)
            DesignLanguage.GOOGLE_EXPRESSIVE -> drawExpressiveSlider(left, right, cy, x, zeroX, bipolar, palette.accent)
            else -> drawOneUiSlider(left, right, cy, x, zeroX, bipolar, palette.accent)
        }
    }
}

/** iOS: thin track, white fill, large white thumb with a soft shadow, a centre tick for ±ranges. */
private fun DrawScope.drawIosSlider(left: Float, right: Float, cy: Float, x: Float, zeroX: Float, bipolar: Boolean) {
    val track = 4.dp.toPx()
    drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(left, cy - track / 2), Size(right - left, track), CornerRadius(track / 2))
    val from = minOf(x, zeroX); val to = maxOf(x, zeroX)
    drawRoundRect(Color.White, Offset(from, cy - track / 2), Size(to - from, track), CornerRadius(track / 2))
    if (bipolar) drawLine(Color.White.copy(alpha = 0.7f), Offset(zeroX, cy - 7.dp.toPx()), Offset(zeroX, cy + 7.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
    val r = 13.dp.toPx()
    drawCircle(Color.Black.copy(alpha = 0.25f), r + 1.dp.toPx(), Offset(x, cy + 1.dp.toPx()))
    drawCircle(Color.White, r, Offset(x, cy))
}

/** One UI: rounded accent fill on a tonal track, white thumb ringed in the accent. */
private fun DrawScope.drawOneUiSlider(left: Float, right: Float, cy: Float, x: Float, zeroX: Float, bipolar: Boolean, accent: Color) {
    val track = 6.dp.toPx()
    drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(left, cy - track / 2), Size(right - left, track), CornerRadius(track / 2))
    val from = minOf(x, zeroX); val to = maxOf(x, zeroX)
    drawRoundRect(accent, Offset(from, cy - track / 2), Size(to - from, track), CornerRadius(track / 2))
    if (bipolar) drawCircle(Color.White.copy(alpha = 0.8f), 2.5.dp.toPx(), Offset(zeroX, cy))
    drawCircle(accent, 11.dp.toPx(), Offset(x, cy))
    drawCircle(Color.White, 7.dp.toPx(), Offset(x, cy))
}

/** HyperOS: the tall rounded "bar" slider without a thumb; the fill itself is the value. */
private fun DrawScope.drawHyperOsSlider(x: Float, zeroX: Float, bipolar: Boolean, accent: Color) {
    val radius = CornerRadius(12.dp.toPx())
    drawRoundRect(Color.White.copy(alpha = 0.14f), Offset.Zero, size, radius)
    val from = minOf(x, zeroX); val to = maxOf(x, zeroX)
    if (to - from > 0.5f) {
        // Fill as a rounded bar clipped to the track: square inner edge at the zero point when centred.
        drawRoundRect(accent, Offset(from, 0f), Size(to - from, size.height), if (bipolar) CornerRadius(4.dp.toPx()) else radius)
    }
    if (bipolar) drawLine(Color.White.copy(alpha = 0.55f), Offset(zeroX, size.height * 0.28f), Offset(zeroX, size.height * 0.72f), 2.dp.toPx(), StrokeCap.Round)
    // A short handle line at the value, as HyperOS draws on its brightness bar.
    drawLine(Color.White, Offset(x.coerceIn(6.dp.toPx(), size.width - 6.dp.toPx()), size.height * 0.3f),
        Offset(x.coerceIn(6.dp.toPx(), size.width - 6.dp.toPx()), size.height * 0.7f), 3.dp.toPx(), StrokeCap.Round)
}

/** Material 3 Expressive: a tall track split by a gap around a vertical bar handle. */
private fun DrawScope.drawExpressiveSlider(left: Float, right: Float, cy: Float, x: Float, zeroX: Float, bipolar: Boolean, accent: Color) {
    val track = 16.dp.toPx()
    val gap = 6.dp.toPx()
    val handleW = 4.dp.toPx()
    val inactive = accent.copy(alpha = 0.26f)
    val outer = CornerRadius(track / 2)
    val inner = CornerRadius(2.dp.toPx())
    fun segment(from: Float, to: Float, color: Color) {
        if (to - from <= 0.5f) return
        drawRoundRect(color, Offset(from, cy - track / 2), Size(to - from, track), if (from <= left + 0.5f || to >= right - 0.5f) outer else inner)
    }
    val handleL = x - handleW / 2 - gap
    val handleR = x + handleW / 2 + gap
    if (bipolar) {
        // Inactive on both outer sides, active between zero and the handle.
        val a = minOf(x, zeroX); val b = maxOf(x, zeroX)
        if (x >= zeroX) {
            segment(left, minOf(a, handleL), inactive)
            segment(a, handleL, accent)
            segment(handleR, right, inactive)
        } else {
            segment(left, handleL, inactive)
            segment(handleR, b, accent)
            segment(maxOf(b, handleR), right, inactive)
        }
        if (abs(x - zeroX) > gap + handleW) drawCircle(if (x >= zeroX) accent else inactive, 2.dp.toPx(), Offset(zeroX, cy))
    } else {
        segment(left, handleL, accent)
        segment(handleR, right, inactive)
    }
    drawRoundRect(accent, Offset(x - handleW / 2, cy - size.height / 2 + 2.dp.toPx()), Size(handleW, size.height - 4.dp.toPx()), CornerRadius(handleW / 2))
}

// ---------------------------------------------------------------------------------------------
// Switch
// ---------------------------------------------------------------------------------------------

/** An on/off switch in the design language's style (the Material 3 switch on Google Expressive). */
@Composable
internal fun ThemedEditorSwitch(checked: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    val palette = theme.palette
    if (theme.language == DesignLanguage.GOOGLE_EXPRESSIVE) {
        // Display only: the whole row is the toggle (see ThemedSwitchRow).
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            modifier = modifier,
            thumbContent = if (checked) {
                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
            } else null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedIconColor = palette.accent,
                checkedTrackColor = palette.accent,
                uncheckedThumbColor = palette.textMuted,
                uncheckedTrackColor = palette.surfaceVariant,
                uncheckedBorderColor = palette.textMuted
            )
        )
        return
    }
    val (width, height, thumb) = when (theme.language) {
        DesignLanguage.IOS_LIQUID_GLASS -> Triple(51.dp, 31.dp, 27.dp)
        DesignLanguage.XIAOMI_HYPEROS -> Triple(50.dp, 28.dp, 22.dp)
        else -> Triple(40.dp, 24.dp, 18.dp)
    }
    val onColor = if (theme.language == DesignLanguage.IOS_LIQUID_GLASS) IosGreen else palette.accent
    val offColor = Color.White.copy(alpha = if (theme.language == DesignLanguage.IOS_LIQUID_GLASS) 0.16f else 0.22f)
    val animate = editorAnimations()
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (animate) spring(dampingRatio = 0.7f, stiffness = 600f) else snap(),
        label = "switch_thumb"
    )
    val track by animateColorAsState(if (checked) onColor else offColor, label = "switch_track")
    val pad = (height - thumb) / 2
    val density = androidx.compose.ui.platform.LocalDensity.current
    val travelPx = with(density) { (width - thumb - pad * 2).toPx() }
    val padPx = with(density) { pad.roundToPx() }
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.4f)
            .size(width, height)
            .clip(CircleShape)
            .background(track)
    ) {
        Box(
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(padPx + (travelPx * position).roundToInt(), padPx) }
                .size(thumb)
                .then(if (theme.language == DesignLanguage.IOS_LIQUID_GLASS) Modifier.shadow(2.dp, CircleShape) else Modifier)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/** Title, optional hint and a switch; the whole row toggles. */
@Composable
internal fun ThemedSwitchRow(
    title: String,
    hint: String?,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    trailingBusy: (@Composable () -> Unit)? = null
) {
    val palette = LocalAppTheme.current.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (hint != null) Text(hint, color = palette.textMuted, fontSize = 12.sp, maxLines = 2)
        }
        // Keep long (German) hints clear of the switch.
        Spacer(modifier = Modifier.width(12.dp))
        if (trailingBusy != null) {
            trailingBusy()
            Spacer(modifier = Modifier.width(10.dp))
        }
        ThemedEditorSwitch(checked = checked, enabled = enabled)
    }
}

// ---------------------------------------------------------------------------------------------
// Adjustment picker
// ---------------------------------------------------------------------------------------------

/** A horizontally scrolling row to pick the adjustment the slider edits. */
@Composable
internal fun AdjustmentPicker(
    selected: ColorGrade.Adjustment,
    values: ColorGrade,
    label: (ColorGrade.Adjustment) -> String,
    enabled: Boolean,
    onSelect: (ColorGrade.Adjustment) -> Unit
) {
    val language = LocalAppTheme.current.language
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(if (language == DesignLanguage.GOOGLE_EXPRESSIVE) 8.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ColorGrade.Adjustment.values().forEach { adjustment ->
            AdjustmentItem(
                adjustment = adjustment,
                label = label(adjustment),
                value = values.get(adjustment),
                selected = adjustment == selected,
                enabled = enabled,
                onClick = { onSelect(adjustment) }
            )
        }
    }
}

@Composable
private fun AdjustmentItem(
    adjustment: ColorGrade.Adjustment,
    label: String,
    value: Float,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalAppTheme.current
    val palette = theme.palette
    val interaction = remember { MutableInteractionSource() }
    val modified = abs(value) >= 0.005f

    if (theme.language == DesignLanguage.GOOGLE_EXPRESSIVE) {
        // Tonal filter chip: the selected one fills with the accent.
        val container by animateColorAsState(
            if (selected) palette.accent else lerp(palette.surfaceVariant, palette.accent, 0.10f), label = "chip_bg"
        )
        val content = if (selected) palette.onAccent else palette.onBackground
        Row(
            modifier = Modifier
                .pressScale(interaction, 0.94f)
                .height(40.dp)
                .clip(CircleShape)
                .background(container)
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
                .padding(start = 12.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(adjustment.icon(), null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, color = content, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (modified) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (selected) content else palette.accent))
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .pressScale(interaction, 0.9f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .width(64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (theme.language) {
            DesignLanguage.IOS_LIQUID_GLASS -> {
                // Photos-style dial: a ring whose arc shows the value; white when selected.
                val ring = if (selected) Color.White else Color.White.copy(alpha = 0.35f)
                Box(modifier = Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(46.dp)) {
                        val stroke = 2.dp.toPx()
                        drawCircle(ring.copy(alpha = ring.alpha * 0.45f), size.minDimension / 2 - stroke, style = Stroke(stroke))
                        if (modified) {
                            drawArc(
                                color = if (value < 0f) Color.White.copy(alpha = 0.8f) else Color(0xFFFFD60A),
                                startAngle = -90f,
                                sweepAngle = 360f * value,
                                useCenter = false,
                                topLeft = Offset(stroke, stroke),
                                size = Size(size.width - 2 * stroke, size.height - 2 * stroke),
                                style = Stroke(stroke, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Icon(adjustment.icon(), null, tint = ring, modifier = Modifier.size(20.dp))
                }
            }
            DesignLanguage.XIAOMI_HYPEROS -> {
                // Rounded square tile, filled with the accent when selected.
                val bg by animateColorAsState(if (selected) palette.accent else Color.White.copy(alpha = 0.10f), label = "tile_bg")
                Box(
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(bg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(adjustment.icon(), null, tint = if (selected) palette.onAccent else Color.White, modifier = Modifier.size(22.dp))
                }
            }
            else -> {
                // One UI: tonal circle; the selected one is outlined and tinted with the accent.
                val tint = if (selected) palette.accent else Color.White
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (selected) palette.accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
                        .then(if (selected) Modifier.border(1.5.dp, palette.accent, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(adjustment.icon(), null, tint = tint, modifier = Modifier.size(22.dp))
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            label,
            color = if (selected) (if (theme.language == DesignLanguage.SAMSUNG_ONEUI) palette.accent else Color.White) else Color.White.copy(alpha = 0.7f),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
        // A dot under adjustments that are in use (iOS shows that with the ring instead).
        Box(
            Modifier
                .padding(top = 3.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(if (modified && theme.language != DesignLanguage.IOS_LIQUID_GLASS) palette.accent else Color.Transparent)
        )
    }
}
