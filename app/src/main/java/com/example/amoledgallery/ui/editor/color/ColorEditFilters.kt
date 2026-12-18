// The Filters tab follows LivePaper's editor (Apache-2.0): setupFilters, the preset tiles with a thumbnail of
// the picture through each filter (CPU copy of the shader) and the intensity slider, rebuilt in Compose.

package com.example.amoledgallery.ui.editor.color

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.amoledgallery.ui.design.pressScale
import com.example.amoledgallery.ui.i18n.colorStrings
import com.example.amoledgallery.ui.theme.DesignLanguage
import com.example.amoledgallery.ui.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

/** Side of a filter thumbnail in pixels (the picture is 52 dp; this is sharp up to ~2.8x density). */
private const val THUMB_SIDE = 144

@Composable
internal fun FiltersPanel(state: ColorEditState, picture: Bitmap?, enabled: Boolean) {
    val palette = LocalAppTheme.current.palette
    val strings = colorStrings
    val thumbs = rememberFilterThumbnails(picture)
    // Open scrolled so the chosen filter is in view (two tiles before it, as far as the row allows).
    val tileStep = with(LocalDensity.current) { 72.dp.roundToPx() }
    val scroll = rememberScrollState((state.preset.ordinal - 2).coerceAtLeast(0) * tileStep)
    EditorPanel {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scroll)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ColorGrade.Preset.values().forEach { preset ->
                FilterTile(
                    label = strings.filter(preset),
                    thumbnail = thumbs?.get(preset.ordinal),
                    selected = state.preset == preset,
                    enabled = enabled,
                    onClick = { state.choosePreset(preset) }
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        // Intensity: kept in the layout (invisible) on Original, so the panel doesn't jump.
        val active = state.preset != ColorGrade.Preset.NONE
        val shown = ColorEdit.toSlider(state.intensity)
        Column(modifier = Modifier.alpha(if (active) 1f else 0f)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(strings.intensity, color = palette.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text("$shown %", color = palette.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            ThemedEditorSlider(
                value = shown,
                range = 0..100,
                onValueChange = { state.intensity = ColorEdit.fromSlider(it) },
                label = strings.intensity,
                enabled = enabled && active,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        CompareHint()
    }
}

/**
 * The picture through every filter, small and square, made on a background thread with the CPU copy of the
 * shader (so the thumbnails match the preview). Null until ready, or when there is no picture.
 */
@Composable
private fun rememberFilterThumbnails(picture: Bitmap?): List<ImageBitmap>? {
    // Previews and screenshot tests draw a single frame: make them right away there.
    if (LocalInspectionMode.current) return remember(picture) { picture?.let(::filterThumbnails) }
    val result by produceState<List<ImageBitmap>?>(null, picture) {
        value = null
        val src = picture ?: return@produceState
        value = withContext(Dispatchers.Default) { filterThumbnails(src) }
    }
    return result
}

private fun filterThumbnails(src: Bitmap): List<ImageBitmap> {
    val base = squareThumbnail(src, THUMB_SIDE)
    return ColorGrade.Preset.values().map { it.grade.applyTo(base).asImageBitmap() }
}

/** The centre square of [src], scaled to [side] px. */
private fun squareThumbnail(src: Bitmap, side: Int): Bitmap {
    val s = min(src.width, src.height).coerceAtLeast(1)
    val square = Bitmap.createBitmap(src, (src.width - s) / 2, (src.height - s) / 2, s, s)
    return Bitmap.createScaledBitmap(square, side, side, true)
}

@Composable
private fun FilterTile(label: String, thumbnail: ImageBitmap?, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    val palette = theme.palette
    val language = theme.language
    val interaction = remember { MutableInteractionSource() }
    // Each style's own look: Expressive rounded squares with an accent outline, iOS Photos-like tiles with a
    // white frame, HyperOS soft tiles with the accent, One UI rounded thumbnails with an accent ring.
    val shape: Shape = when (language) {
        DesignLanguage.GOOGLE_EXPRESSIVE -> RoundedCornerShape(if (selected) 20.dp else 14.dp)
        DesignLanguage.IOS_LIQUID_GLASS -> RoundedCornerShape(10.dp)
        DesignLanguage.XIAOMI_HYPEROS -> RoundedCornerShape(16.dp)
        DesignLanguage.SAMSUNG_ONEUI -> RoundedCornerShape(12.dp)
    }
    val ringColor = if (language == DesignLanguage.IOS_LIQUID_GLASS) Color.White else palette.accent
    val ring by animateColorAsState(if (selected) ringColor else Color.Transparent, label = "filter_ring")
    val labelColor = when {
        !selected -> Color.White.copy(alpha = 0.7f)
        language == DesignLanguage.IOS_LIQUID_GLASS -> Color.White
        else -> palette.accent
    }
    Column(
        modifier = Modifier
            .pressScale(interaction, 0.92f)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, interactionSource = interaction, indication = null, onClick = onClick)
            .width(64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .border(2.dp, ring, shape)
                .padding(4.dp)
                .clip(shape)
                .background(lerp(palette.surfaceVariant, palette.accent, 0.10f)),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnail != null) {
                Image(thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            label,
            color = labelColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
        // HyperOS and One UI mark the chosen filter with a small dot, like the Adjust tools.
        Box(
            Modifier
                .padding(top = 3.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(
                    if (selected && (language == DesignLanguage.XIAOMI_HYPEROS || language == DesignLanguage.SAMSUNG_ONEUI)) palette.accent
                    else Color.Transparent
                )
        )
    }
}
