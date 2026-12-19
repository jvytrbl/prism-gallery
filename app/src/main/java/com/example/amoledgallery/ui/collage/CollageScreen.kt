package com.example.amoledgallery.ui.collage

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.design.blockTouchesBelow
import com.example.amoledgallery.ui.editor.LocalOnMediaEdited
import com.example.amoledgallery.ui.editor.color.ThemedEditorSlider
import com.example.amoledgallery.ui.i18n.editorExtraStrings
import com.example.amoledgallery.ui.i18n.strings
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.onAccent
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val BackgroundChoices = listOf(
    Color(0xFF000000), Color(0xFFFFFFFF), Color(0xFF1C1C1E), Color(0xFFF2EDE4), Color(0xFF2B3A55), Color(0xFFE9C46A),
)

/**
 * Collage maker for 2-6 photos picked in the grid. The preview is drawn with the same maths as the saved image
 * (see [CollageLayout]): drag or pinch a photo to place it in its cell, hold one and drop it on another to swap
 * them. Below: the layouts for this many photos, the proportions, spacing, corner roundness and background colour.
 * Saving writes a new photo to Pictures/Collages and closes.
 */
@Composable
fun CollageScreen(items: List<MediaItem>, onClose: () -> Unit, previewPhotos: List<Bitmap>? = null) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val palette = theme.palette
    val onEdited = LocalOnMediaEdited.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // The photos in their current order (swapping reorders them), with their previews and placements.
    val order = remember(items) { mutableStateListOf(*items.indices.toList().toTypedArray()) }
    val placements = remember(items) { mutableStateListOf(*Array(items.size) { Placement() }) }
    val previews = remember(items) { mutableStateListOf<ImageBitmap?>(*arrayOfNulls(items.size)) }
    LaunchedEffect(items) {
        if (previewPhotos != null) {
            previewPhotos.forEachIndexed { i, b -> if (i < previews.size) previews[i] = b.asImageBitmap() }
            return@LaunchedEffect
        }
        items.forEachIndexed { i, item -> previews[i] = CollageRenderer.load(context, item.uri, 1280)?.asImageBitmap() }
    }

    val layouts = remember(items.size) { CollageLayout.layoutsFor(items.size) }
    var layoutIndex by remember { mutableIntStateOf(0) }
    var aspect by remember { mutableStateOf(CollageAspect.SQUARE) }
    var spacing by remember { mutableFloatStateOf(0.35f) }
    var roundness by remember { mutableFloatStateOf(0.2f) }
    var background by remember { mutableStateOf(BackgroundChoices[0]) }
    var saving by remember { mutableStateOf(false) }
    val layout = layouts.getOrElse(layoutIndex) { layouts.first() }

    BackHandler { if (!saving) onClose() }

    fun save() {
        if (saving) return
        saving = true
        val design = CollageDesign(
            items = order.map { items[it] },
            layout = layout,
            placements = order.indices.map { placements[it] },
            aspect = aspect,
            spacing = spacing,
            roundness = roundness,
            background = background.toArgb(),
        )
        scope.launch {
            val result = runCatching { CollageRenderer.save(context, design) }
            saving = false
            result.onSuccess {
                Toast.makeText(context, editorExtraStrings.collageSaved, Toast.LENGTH_SHORT).show()
                onEdited()
                onClose()
            }.onFailure {
                Toast.makeText(context, editorExtraStrings.collageFailed(it.localizedMessage), Toast.LENGTH_LONG).show()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black).blockTouchesBelow()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: close, title, save.
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !saving, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, strings.close, tint = Color.White, modifier = Modifier.size(24.dp))
                }
                Text(
                    editorExtraStrings.collage,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.accent)
                        .clickable(enabled = !saving && previews.all { it != null }, onClick = ::save)
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                ) {
                    Text(strings.save, color = palette.onAccent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // The collage itself, as big as fits.
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                val maxW = constraints.maxWidth.toFloat()
                val maxH = constraints.maxHeight.toFloat()
                val w = if (maxW / maxH > aspect.ratio) maxH * aspect.ratio else maxW
                val h = w / aspect.ratio
                val density = LocalDensity.current
                CollageCanvas(
                    width = w, height = h,
                    layout = layout,
                    photos = order.map { previews[it] },
                    placements = order.indices.map { placements[it] },
                    spacing = spacing, roundness = roundness, background = background,
                    onPlacement = { cell, p -> placements[cell] = p },
                    onSwap = { a, b ->
                        val t = order[a]; order[a] = order[b]; order[b] = t
                        // The cells differ in shape, so the swapped photos start centred again.
                        placements[a] = Placement()
                        placements[b] = Placement()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onLift = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    modifier = with(density) { Modifier.size(w.toDp(), h.toDp()) },
                )
            }

            CollageControls(
                layouts = layouts, layoutIndex = layoutIndex, onLayout = { layoutIndex = it },
                aspect = aspect, onAspect = { aspect = it },
                spacing = spacing, onSpacing = { spacing = it },
                roundness = roundness, onRoundness = { roundness = it },
                background = background, onBackground = { background = it },
                enabled = !saving,
            )
        }

        if (saving) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)).blockTouchesBelow(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = palette.accent)
            }
        }
    }
}

@Composable
private fun CollageCanvas(
    width: Float,
    height: Float,
    layout: List<Cell>,
    photos: List<ImageBitmap?>,
    placements: List<Placement>,
    spacing: Float,
    roundness: Float,
    background: Color,
    onPlacement: (Int, Placement) -> Unit,
    onSwap: (Int, Int) -> Unit,
    onLift: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppTheme.current.palette
    val gap = CollageLayout.gapPx(spacing, minOf(width, height))
    val boxes = remember(layout, width, height, gap) { layout.map { CollageLayout.cellBox(it, width, height, gap) } }
    val radius = CollageLayout.radiusPx(roundness, CollageLayout.smallestSide(boxes))
    var dragFrom by remember { mutableStateOf<Int?>(null) }
    var dragAt by remember { mutableStateOf(Offset.Zero) }
    val latestBoxes by rememberUpdatedState(boxes)
    val latestPhotos by rememberUpdatedState(photos)
    val latestPlacements by rememberUpdatedState(placements)
    fun cellAt(p: Offset) = latestBoxes.indexOfFirst { it.contains(p.x, p.y) }.takeIf { it >= 0 }

    Canvas(
        modifier = modifier
            .semantics { contentDescription = editorExtraStrings.collageHint }
            // Drag or pinch: place the photo under the fingers in its cell.
            .pointerInput(Unit) {
                var cell: Int? = null
                detectTransformGestures { centroid, pan, zoom, _ ->
                    if (dragFrom != null) return@detectTransformGestures
                    if (cell == null || cell !in latestBoxes.indices) cell = cellAt(centroid)
                    val i = cell ?: return@detectTransformGestures
                    val photo = latestPhotos.getOrNull(i) ?: return@detectTransformGestures
                    val box = latestBoxes[i]
                    var p = latestPlacements[i]
                    p = p.copy(zoom = (p.zoom * zoom).coerceIn(1f, Placement.MAX_ZOOM))
                    p = CollageLayout.pan(p, pan.x, pan.y, photo.width.toFloat(), photo.height.toFloat(), box)
                    onPlacement(i, p)
                }
            }
            // Hold and drop on another cell: swap the two photos. Inner, so it sees the movement first once lifted.
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { pos -> dragFrom = cellAt(pos); dragAt = pos; if (dragFrom != null) onLift() },
                    onDrag = { change, amount -> change.consume(); dragAt += amount },
                    onDragEnd = {
                        val from = dragFrom
                        val to = cellAt(dragAt)
                        if (from != null && to != null && from != to) onSwap(from, to)
                        dragFrom = null
                    },
                    onDragCancel = { dragFrom = null },
                )
            },
    ) {
        drawRect(background)
        boxes.forEachIndexed { i, box ->
            val shape = RoundRect(box.left, box.top, box.right, box.bottom, CornerRadius(radius, radius))
            val path = Path().apply { addRoundRect(shape) }
            val photo = photos.getOrNull(i)
            clipPath(path) {
                if (photo == null) {
                    drawRect(palette.surface, Offset(box.left, box.top), Size(box.width, box.height))
                } else {
                    val part = CollageLayout.visiblePart(photo.width.toFloat(), photo.height.toFloat(), box, placements.getOrElse(i) { Placement() })
                    drawImage(
                        image = photo,
                        srcOffset = IntOffset((part.left * photo.width).roundToInt(), (part.top * photo.height).roundToInt()),
                        srcSize = IntSize(
                            ((part.right - part.left) * photo.width).roundToInt().coerceAtLeast(1),
                            ((part.bottom - part.top) * photo.height).roundToInt().coerceAtLeast(1),
                        ),
                        dstOffset = IntOffset(box.left.roundToInt(), box.top.roundToInt()),
                        dstSize = IntSize(box.width.roundToInt(), box.height.roundToInt()),
                    )
                }
            }
            // While swapping: the lifted photo and the one it would trade places with are outlined.
            val from = dragFrom
            if (from != null && (i == from || i == cellAt(dragAt))) {
                drawPath(path, if (i == from) Color.White else palette.accent, style = Stroke(3.dp.toPx()))
            }
        }
    }
}

@Composable
private fun CollageControls(
    layouts: List<List<Cell>>,
    layoutIndex: Int,
    onLayout: (Int) -> Unit,
    aspect: CollageAspect,
    onAspect: (CollageAspect) -> Unit,
    spacing: Float,
    onSpacing: (Float) -> Unit,
    roundness: Float,
    onRoundness: (Float) -> Unit,
    background: Color,
    onBackground: (Color) -> Unit,
    enabled: Boolean,
) {
    val palette = LocalAppTheme.current.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    ) {
        Text(editorExtraStrings.collageHint, color = palette.textMuted, fontSize = 12.sp, lineHeight = 16.sp)
        Spacer(modifier = Modifier.height(10.dp))
        // Layouts (drawn as small diagrams) and proportions.
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            layouts.forEachIndexed { i, cells ->
                val selected = i == layoutIndex
                Canvas(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) palette.accent.copy(alpha = 0.25f) else Color(0xFF1C1C1E))
                        .border(1.5.dp, if (selected) palette.accent else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable(enabled = enabled) { onLayout(i) }
                        .semantics { contentDescription = "${editorExtraStrings.layout} ${i + 1}" },
                ) {
                    val inner = size.width * 0.16f
                    val gap = 2.dp.toPx()
                    val s = size.width - 2 * inner
                    cells.forEach { c ->
                        val b = CollageLayout.cellBox(c, s, s, gap)
                        drawRoundRect(
                            if (selected) palette.accent else Color.White.copy(alpha = 0.7f),
                            Offset(inner + b.left, inner + b.top), Size(b.width, b.height), CornerRadius(2.dp.toPx()),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            CollageAspect.values().forEach { a ->
                val selected = a == aspect
                Text(
                    a.label,
                    color = if (selected) palette.onAccent else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) palette.accent else Color(0xFF2C2C2E))
                        .clickable(enabled = enabled) { onAspect(a) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LabelledSlider(editorExtraStrings.spacing, spacing, enabled, onSpacing)
        LabelledSlider(editorExtraStrings.corners, roundness, enabled, onRoundness)
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(editorExtraStrings.background, color = Color.White, fontSize = 14.sp, modifier = Modifier.width(96.dp))
            (BackgroundChoices + palette.accent).forEach { colour ->
                val selected = colour == background
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(colour)
                        .border(if (selected) 3.dp else 1.dp, if (selected) palette.accent else Color.White.copy(alpha = 0.3f), CircleShape)
                        .clickable(enabled = enabled) { onBackground(colour) },
                )
            }
        }
    }
}

@Composable
private fun LabelledSlider(label: String, value: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.width(96.dp))
        ThemedEditorSlider(
            value = (value * 100).roundToInt(),
            range = 0..100,
            onValueChange = { onChange(it / 100f) },
            label = label,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
    }
}
