// The Filters, Adjust and Enhance tabs follow LivePaper's editor (Apache-2.0): setupAdjust / updateAdjustSlider /
// Reset all, setupEnhance / analyseForAuto and hold-to-compare, rebuilt in Compose for Prism Gallery.

package com.example.amoledgallery.ui.editor.color

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.amoledgallery.PerformanceProfile
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.design.GlassRim
import com.example.amoledgallery.ui.design.GlassSpec
import com.example.amoledgallery.ui.design.LocalGraphicsQuality
import com.example.amoledgallery.ui.design.ThemedChipAction
import com.example.amoledgallery.ui.design.ThemedSegmentedControl
import com.example.amoledgallery.ui.design.glass
import com.example.amoledgallery.ui.editor.MediaEditor
import com.example.amoledgallery.ui.editor.NormalizedRect
import com.example.amoledgallery.ui.i18n.colorStrings
import com.example.amoledgallery.ui.theme.DesignLanguage
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.isLight
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlin.math.max

enum class EditorTab { CROP, TRIM, FILTERS, ADJUST, ENHANCE }

/** Everything the Filters, Adjust and Enhance tabs edit, plus the tab and compare state. */
@Stable
class ColorEditState {
    var tab by mutableStateOf(EditorTab.CROP)
    var preset by mutableStateOf(ColorGrade.Preset.NONE)
    var intensity by mutableStateOf(1f)
    var adjust by mutableStateOf(ColorGrade())
    var enhance by mutableStateOf(Enhance())
    var selected by mutableStateOf(ColorGrade.Adjustment.EXPOSURE)
    var autoOn by mutableStateOf(false)
    var autoGrade by mutableStateOf<ColorGrade?>(null)
    var analyzing by mutableStateOf(false)

    /** Finger held on the picture: show the original. */
    var comparing by mutableStateOf(false)

    /** HDR video (tone-mapped to SDR when saved with a color edit). */
    var hdrVideo by mutableStateOf(false)

    /** Longest side of what the export processes, for Enhance's preview strength; null until known. */
    var referenceLongestSide by mutableStateOf<Int?>(null)

    val edit: ColorEdit get() = ColorEdit(adjust, enhance, if (autoOn) autoGrade else null, preset, intensity)

    /** Picking a filter starts it at full strength (LivePaper's tiles do the same). */
    fun choosePreset(p: ColorGrade.Preset) {
        preset = p
        intensity = 1f
    }

    /**
     * "Reset all" on the Adjust tab: every Adjust slider back to 0. The filter (reset with its Original tile),
     * auto-enhance and Enhance stay as they are.
     */
    fun resetAll() {
        adjust = ColorGrade()
    }
}

@Composable
fun rememberColorEditState(item: MediaItem): ColorEditState {
    val state = remember(item.id) { ColorEditState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(item.id) {
        state.referenceLongestSide = if (item.isVideo) {
            ColorEditPipeline.videoLongestSide(context, item.uri)
        } else {
            ColorEditPipeline.photoExportLongestSide(context, item.uri, MediaEditor.MAX_EXPORT_SIDE)
        }
        if (item.isVideo) state.hdrVideo = ColorEditPipeline.isHdrVideo(context, item.uri)
    }
    // The editor is gone: free the GPU context and textures.
    DisposableEffect(Unit) { onDispose { ColorEditPipeline.release() } }
    return state
}

/** A rendered preview and the bitmap it was rendered from (so a stale result is never shown rotated). */
class GradedFrame(val source: Bitmap, val image: ImageBitmap)

/**
 * The preview with Adjust and Enhance applied, re-rendered (on the GL thread, skipping intermediate values)
 * whenever the edit, the crop (for the vignette) or the picture changes. Null while there is no color edit.
 */
@Composable
fun rememberGradedPreview(state: ColorEditState, transformed: Bitmap?, crop: NormalizedRect): GradedFrame? {
    var frame by remember { mutableStateOf<GradedFrame?>(null) }
    val maxSide = when (LocalGraphicsQuality.current) {
        PerformanceProfile.LOW -> 1080
        PerformanceProfile.MEDIUM -> 1440
        else -> 2048
    }
    val edit = state.edit
    // The crop only matters for the vignette; ignoring it otherwise avoids re-renders while cropping.
    val request = PreviewRequest(transformed, edit, if (edit.grade.vignette > 0f) crop else NormalizedRect.Full, maxSide, state.referenceLongestSide)
    val latest = rememberUpdatedState(request)
    LaunchedEffect(Unit) {
        snapshotFlow { latest.value }
            .conflate()
            .collect { r ->
                val source = r.source
                frame = if (source == null || r.edit.isIdentity) {
                    null
                } else {
                    val reference = r.reference ?: max(source.width, source.height)
                    val bitmap = ColorEditPipeline.preview(source, r.edit, r.crop, reference, r.maxSide)
                    GradedFrame(source, bitmap.asImageBitmap())
                }
            }
    }
    return frame?.takeIf { it.source === transformed && !edit.isIdentity }
}

private data class PreviewRequest(
    val source: Bitmap?,
    val edit: ColorEdit,
    val crop: NormalizedRect,
    val maxSide: Int,
    val reference: Int?
)

/**
 * Hold-to-compare on the preview while Adjust or Enhance is open. It also keeps the crop handles still there
 * (the touch is taken before the crop gestures see it); on the Crop tab it does nothing.
 */
fun Modifier.holdToCompare(state: ColorEditState): Modifier = pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (state.tab == EditorTab.CROP || state.tab == EditorTab.TRIM) return@awaitEachGesture
        down.consume()
        state.comparing = true
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
                if (event.changes.none { it.pressed }) break
            }
        } finally {
            state.comparing = false
        }
    }
}

/** "Original" badge shown while comparing. */
@Composable
fun BoxScope.CompareBadge(state: ColorEditState) {
    if (!state.comparing) return
    Text(
        text = colorStrings.original,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 4.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}

/**
 * The editor's bottom area: the Crop / Filters / Adjust / Enhance switcher and the open tool's panel.
 * [picture] is the rotated / mirrored picture (for the filter thumbnails); [cropTools] is the existing rotate /
 * mirror / reset toolbar.
 */
@Composable
fun EditorBottomArea(
    state: ColorEditState,
    item: MediaItem,
    previewSource: Bitmap?,
    picture: Bitmap?,
    enabled: Boolean,
    /** The Trim tab's content; videos only, so null leaves the tab out. */
    trimTools: (@Composable () -> Unit)? = null,
    cropTools: @Composable () -> Unit
) {
    EditorDarkPalette {
        val theme = LocalAppTheme.current
        val animate = editorAnimations()
        Column(modifier = Modifier.fillMaxWidth()) {
            ThemedSegmentedControl(
                options = EditorTab.values().filter { it != EditorTab.TRIM || trimTools != null },
                selected = state.tab,
                label = {
                    when (it) {
                        EditorTab.CROP -> colorStrings.tabCrop
                        EditorTab.TRIM -> com.example.amoledgallery.ui.i18n.videoEditStrings.tabTrim
                        EditorTab.FILTERS -> colorStrings.tabFilters
                        EditorTab.ADJUST -> colorStrings.tabAdjust
                        EditorTab.ENHANCE -> colorStrings.tabEnhance
                    }
                },
                onSelect = { if (enabled) state.tab = it },
                floatingGlass = theme.language == DesignLanguage.IOS_LIQUID_GLASS,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            AnimatedContent(
                targetState = state.tab,
                transitionSpec = {
                    if (animate) {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false)
                    } else {
                        fadeIn(snap()) togetherWith fadeOut(snap()) using SizeTransform(clip = false) { _, _ -> snap() }
                    }
                },
                label = "editor_tab"
            ) { tab ->
                when (tab) {
                    EditorTab.CROP -> cropTools()
                    EditorTab.TRIM -> trimTools?.invoke()
                    EditorTab.FILTERS -> FiltersPanel(state, picture, enabled)
                    EditorTab.ADJUST -> AdjustPanel(state, enabled)
                    EditorTab.ENHANCE -> EnhancePanel(state, item, previewSource, enabled)
                }
            }
        }
    }
}

/**
 * The editor is always black, also when the app uses a light palette (HyperOS and iOS light): its controls
 * get the dark variant of the palette, keeping the user's accent.
 */
@Composable
private fun EditorDarkPalette(content: @Composable () -> Unit) {
    val theme = LocalAppTheme.current
    val palette = theme.palette
    if (!palette.isLight) {
        content()
        return
    }
    val dark = palette.copy(
        background = Color.Black,
        onBackground = Color.White,
        textMuted = Color(0xFF9A9AA0),
        surface = Color(0xFF1C1C1E),
        surfaceVariant = Color(0xFF2C2C2E),
        cardBorder = Color.White.copy(alpha = 0.12f),
        overlayScrim = Color.Black.copy(alpha = 0.6f)
    )
    CompositionLocalProvider(LocalAppTheme provides theme.copy(palette = dark), content = content)
}

/** The panel surface, following EditorToolbar: tonal card on Google, Liquid Glass on iOS, plain elsewhere. */
@Composable
internal fun EditorPanel(content: @Composable () -> Unit) {
    val theme = LocalAppTheme.current
    val palette = theme.palette
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)
    ) {
        val shape = RoundedCornerShape(28.dp)
        val surface = when (theme.language) {
            DesignLanguage.GOOGLE_EXPRESSIVE -> Modifier.clip(shape).background(lerp(palette.surfaceVariant, palette.accent, 0.12f))
            DesignLanguage.IOS_LIQUID_GLASS -> Modifier.glass(
                shape,
                GlassSpec(Color(0xFF2C2C2E).copy(alpha = 0.9f), Color(0xFF2C2C2E), 0.dp, GlassRim.Liquid),
                state = null
            )
            else -> Modifier
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(surface)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) { content() }
    }
}

@Composable
private fun AdjustPanel(state: ColorEditState, enabled: Boolean) {
    val palette = LocalAppTheme.current.palette
    val strings = colorStrings
    EditorPanel {
        AdjustmentPicker(
            selected = state.selected,
            values = state.adjust,
            label = strings::adjustment,
            enabled = enabled,
            onSelect = { state.selected = it }
        )
        Spacer(modifier = Modifier.height(8.dp))
        val adjustment = state.selected
        val value = ColorEdit.toSlider(state.adjust.get(adjustment))
        val signed = adjustment.min < 0f
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(strings.adjustment(adjustment), color = palette.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                formatSliderValue(value, signed),
                color = if (value != 0) palette.accent else palette.textMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            val canReset = enabled && !state.adjust.isIdentity
            Box(modifier = Modifier.alpha(if (canReset) 1f else 0.4f)) {
                ThemedChipAction(text = strings.resetAll, color = palette.accent, onClick = { if (canReset) state.resetAll() })
            }
        }
        ThemedEditorSlider(
            value = value,
            range = if (signed) -100..100 else 0..100,
            onValueChange = { state.adjust = state.adjust.with(adjustment, ColorEdit.fromSlider(it)) },
            label = strings.adjustment(adjustment),
            enabled = enabled,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        CompareHint()
    }
}

@Composable
private fun EnhancePanel(state: ColorEditState, item: MediaItem, previewSource: Bitmap?, enabled: Boolean) {
    val palette = LocalAppTheme.current.palette
    val strings = colorStrings
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val gpu = ColorEditPipeline.gpuAvailable
    EditorPanel {
        ThemedSwitchRow(
            title = strings.autoEnhance,
            hint = if (state.analyzing) strings.analyzing else strings.autoEnhanceHint,
            checked = state.autoOn,
            enabled = enabled && !state.analyzing,
            onCheckedChange = { on ->
                state.autoOn = on
                if (on && state.autoGrade == null) {
                    // First time: analyse the photo, or three frames of the video, in the background.
                    state.analyzing = true
                    scope.launch {
                        state.autoGrade = analyse(context, item, previewSource)
                        state.analyzing = false
                    }
                }
            },
            trailingBusy = if (state.analyzing) {
                { CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)) }
            } else null
        )
        ThemedSwitchRow(
            title = strings.fixBanding,
            hint = strings.fixBandingHint,
            checked = state.enhance.deband > 0f,
            enabled = enabled && gpu,
            onCheckedChange = { state.enhance = state.enhance.copy(deband = if (it) 1f else 0f) }
        )
        EnhanceSlider(strings.sharpen, state.enhance.sharpen, enabled && gpu) { state.enhance = state.enhance.copy(sharpen = it) }
        EnhanceSlider(strings.denoise, state.enhance.denoise, enabled && gpu) { state.enhance = state.enhance.copy(denoise = it) }
        if (!gpu) Note(strings.enhanceNeedsGpu)
        if (state.hdrVideo && !state.edit.isIdentity) Note(strings.hdrToSdrNote)
        CompareHint()
    }
}

@Composable
private fun EnhanceSlider(label: String, value: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    val palette = LocalAppTheme.current.palette
    val shown = ColorEdit.toSlider(value)
    Row(modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = palette.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text(shown.toString(), color = if (shown != 0) palette.accent else palette.textMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
    ThemedEditorSlider(
        value = shown,
        range = 0..100,
        onValueChange = { onChange(ColorEdit.fromSlider(it)) },
        label = label,
        enabled = enabled,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        color = Color(0xFFFFC857),
        fontSize = 12.sp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

@Composable
internal fun CompareHint() {
    Text(
        colorStrings.holdToCompare,
        color = LocalAppTheme.current.palette.textMuted,
        fontSize = 11.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    )
}

private suspend fun analyse(context: Context, item: MediaItem, previewSource: Bitmap?): ColorGrade = when {
    item.isVideo -> ColorEditPipeline.autoGradeForVideo(context, item.uri)
    previewSource != null -> ColorEditPipeline.autoGradeForImage(previewSource)
    else -> ColorGrade()
}
