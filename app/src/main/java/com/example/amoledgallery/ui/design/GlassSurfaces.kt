package com.example.amoledgallery.ui.design

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.isLight
import androidx.compose.ui.graphics.drawOutline
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import kotlin.math.max

/*
 * Glassmorphism: frosted panes floating over two soft colour glows. Unlike Liquid Glass there is no refraction;
 * the backdrop is blurred and tinted, and the pane gets a bright hairline rim with a lit top edge.
 * Without blur (Android 10-11, or Low graphics quality) the pane is a denser frosted tint instead.
 */

private val DarkPane = Color(0xFF1C1C26)
private val DarkPaneStrong = Color(0xFF181820)
private const val BLUR_MIN_DP = 24f

/** The glass for floating bars, headers and cards. */
@Composable
@ReadOnlyComposable
internal fun glassmorphismBarGlass(): GlassSpec = glassmorphismSpec(strong = false)

/** A denser pane for large surfaces (sheets, dialogs, menus) where text sits on top of busy content. */
@Composable
@ReadOnlyComposable
fun glassmorphismPanelGlass(): GlassSpec = glassmorphismSpec(strong = true)

@Composable
@ReadOnlyComposable
private fun glassmorphismSpec(strong: Boolean): GlassSpec {
    val light = LocalAppTheme.current.palette.isLight
    return if (light) {
        GlassSpec(
            tint = Color.White.copy(alpha = if (strong) 0.70f else 0.58f),
            fallback = Color.White.copy(alpha = if (strong) 0.92f else 0.86f),
            blur = 26.dp,
            rim = GlassRim.Liquid
        )
    } else {
        val pane = if (strong) DarkPaneStrong else DarkPane
        GlassSpec(
            tint = pane.copy(alpha = if (strong) 0.62f else 0.46f),
            fallback = pane.copy(alpha = if (strong) 0.94f else 0.86f),
            blur = 26.dp,
            rim = GlassRim.Liquid
        )
    }
}

/**
 * The glass pane itself. Specs written for the Liquid Glass look (rim = Liquid) are re-tinted to the
 * Glassmorphism pane; the rest (scrims, selection shades, opaque editor chips) keep their own colours.
 */
@Composable
internal fun Modifier.glassmorphismGlass(shape: Shape, spec: GlassSpec, state: HazeState?, mask: Brush?): Modifier {
    val palette = LocalAppTheme.current.palette
    val ours = spec.rim == GlassRim.Liquid && spec.blur > 0.dp
    val pane = if (ours) {
        val base = if (spec.blur >= 30.dp) glassmorphismPanelGlass() else glassmorphismBarGlass()
        base.copy(blur = max(spec.blur.value, BLUR_MIN_DP).dp)
    } else {
        spec
    }
    val blur = state != null && pane.blur > 0.dp && glassEnabled() && state !in LocalEnclosingHazeSources.current
    var result = this.clip(shape)
    result = if (blur && state != null) {
        val style = HazeStyle(
            backgroundColor = palette.background,
            tint = HazeTint(pane.tint),
            blurRadius = pane.blur,
            noiseFactor = 0f,
            fallbackTint = HazeTint(pane.fallback)
        )
        if (mask != null) result.hazeChild(state, style) { this.mask = mask } else result.hazeChild(state, style)
    } else {
        result.background(pane.fallback)
    }
    return if (spec.rim != GlassRim.None) result.glassmorphismRim(shape, palette.isLight) else result
}

/** A bright hairline rim, lit from the top-left, plus the 1 dp inner highlight along the top edge. */
fun Modifier.glassmorphismRim(shape: Shape, light: Boolean): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    // Strokes are centred on the (clipped) edge, so each is doubled to get its visible width.
    val rim = Stroke(width = 1.dp.toPx() * 2f)
    val topLight = Stroke(width = 1.6.dp.toPx() * 2f)
    val rimBrush = Brush.linearGradient(
        0f to Color.White.copy(alpha = if (light) 0.95f else 0.30f),
        0.45f to Color.White.copy(alpha = if (light) 0.70f else 0.12f),
        1f to Color.White.copy(alpha = if (light) 0.80f else 0.18f),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )
    val highlight = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (light) 0.70f else 0.16f),
        (12.dp.toPx() / size.height.coerceAtLeast(1f)).coerceIn(0.02f, 0.5f) to Color.Transparent,
        1f to Color.Transparent
    )
    val sheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (light) 0.16f else 0.045f),
        0.5f to Color.Transparent,
        1f to Color.Transparent
    )
    onDrawWithContent {
        drawOutline(outline, sheen)
        drawOutline(outline, highlight, style = topLight)
        drawOutline(outline, rimBrush, style = rim)
        if (light) drawOutline(outline, Color.Black.copy(alpha = 0.05f), style = Stroke(width = 0.5.dp.toPx() * 2f))
        drawContent()
    }
}

/** The colour glows behind everything: lilac top-left, aqua lower-right (blue and pink in light mode). */
@Composable
internal fun Modifier.glassmorphismBackground(): Modifier {
    val palette = LocalAppTheme.current.palette
    val light = palette.isLight
    val first = if (light) Color(0xFF96AAFF).copy(alpha = 0.55f) else Color(0xFF7C5CFF).copy(alpha = 0.42f)
    val second = if (light) Color(0xFFFFAAC8).copy(alpha = 0.55f) else Color(0xFF00BEC8).copy(alpha = 0.30f)
    return this
        .background(palette.background)
        .drawBehind {
            val w = size.width
            val h = size.height
            fun orb(center: Offset, radius: Float, color: Color) = drawCircle(
                Brush.radialGradient(
                    0f to color,
                    0.45f to color.copy(alpha = color.alpha * 0.55f),
                    1f to color.copy(alpha = 0f),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            orb(Offset(w * 0.12f, h * 0.10f), w * 0.85f, first)
            orb(Offset(w * 0.95f, h * 0.58f), w * 0.80f, second)
        }
}

/**
 * A glass card inside a page (settings groups, menu tiles). Pages already sit on the glow background, which a
 * blur would barely change, so this is the translucent pane and rim without a backdrop blur - cheap to scroll.
 */
@Composable
fun Modifier.glassmorphismCard(shape: Shape): Modifier {
    val light = LocalAppTheme.current.palette.isLight
    val pane = if (light) Color.White.copy(alpha = 0.58f) else DarkPane.copy(alpha = 0.50f)
    return this.clip(shape).background(pane).glassmorphismRim(shape, light)
}
