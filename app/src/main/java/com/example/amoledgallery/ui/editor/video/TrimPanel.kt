package com.example.amoledgallery.ui.editor.video

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.amoledgallery.ui.editor.color.EditorPanel
import com.example.amoledgallery.ui.i18n.videoEditStrings
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.onAccent
import java.util.Locale
import kotlin.math.abs

/**
 * The Trim tab: a strip of frames with a handle at each end of the part that is kept, the times of the
 * selection, a sound on/off switch and "Save as GIF". [onScrub] reports the time under a handle while it is
 * dragged, so the preview above can show that frame.
 */
@Composable
fun TrimPanel(
    trim: VideoTrim,
    filmstrip: List<Bitmap>,
    enabled: Boolean,
    onTrimChange: (VideoTrim) -> Unit,
    onScrub: (Long) -> Unit,
    onSaveGif: () -> Unit,
) {
    val palette = LocalAppTheme.current.palette
    val currentTrim by rememberUpdatedState(trim)
    EditorPanel {
        TrimStrip(trim, filmstrip, enabled, onChange = { onTrimChange(it) }, onScrub = onScrub, current = { currentTrim })

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = videoEditStrings.selection(time(trim.startMs), time(trim.endMs), seconds(trim.lengthMs)),
            color = palette.onBackground,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(
                icon = if (trim.mute) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                text = if (trim.mute) videoEditStrings.muted else videoEditStrings.sound,
                highlighted = trim.mute,
                enabled = enabled,
                onClick = { onTrimChange(trim.copy(mute = !trim.mute)) },
            )
            Pill(
                icon = Icons.Rounded.Gif,
                text = videoEditStrings.saveGif,
                highlighted = false,
                enabled = enabled,
                onClick = onSaveGif,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = videoEditStrings.gifNote + if (trim.lengthMs > GifLimits.MAX_MS) "\n" + videoEditStrings.gifLongNote else "",
            color = palette.textMuted,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

private enum class TrimHandle { START, END }

@Composable
private fun TrimStrip(
    trim: VideoTrim,
    filmstrip: List<Bitmap>,
    enabled: Boolean,
    onChange: (VideoTrim) -> Unit,
    onScrub: (Long) -> Unit,
    current: () -> VideoTrim,
) {
    val palette = LocalAppTheme.current.palette
    var active by remember { mutableStateOf<TrimHandle?>(null) }
    val frames = remember(filmstrip) { filmstrip.map { it.asImageBitmap() } }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .semantics { contentDescription = videoEditStrings.tabTrim },
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surface),
        ) {
            frames.forEach { frame ->
                Image(frame, null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled, trim.durationMs) {
                    if (!enabled || trim.durationMs <= 0) return@pointerInput
                    val inset = 12.dp.toPx()
                    fun timeAt(x: Float): Long =
                        (((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f) * trim.durationMs).toLong()
                    fun xOf(t: Long) = inset + (size.width - 2 * inset) * t / trim.durationMs.toFloat()
                    detectDragGestures(
                        onDragStart = { pos ->
                            val t = current()
                            active = if (abs(pos.x - xOf(t.startMs)) <= abs(pos.x - xOf(t.endMs))) TrimHandle.START else TrimHandle.END
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val t = current()
                            val at = timeAt(change.position.x)
                            val next = when (active) {
                                TrimHandle.START -> t.copy(startMs = at.coerceIn(0, t.endMs - VideoTrim.MIN_LENGTH_MS))
                                TrimHandle.END -> t.copy(endMs = at.coerceIn(t.startMs + VideoTrim.MIN_LENGTH_MS, t.durationMs))
                                null -> t
                            }
                            onChange(next)
                            onScrub(if (active == TrimHandle.START) next.startMs else next.endMs)
                        },
                        onDragEnd = { active = null },
                        onDragCancel = { active = null },
                    )
                },
        ) {
            if (trim.durationMs <= 0) return@Canvas
            val inset = 12.dp.toPx()
            val usable = size.width - 2 * inset
            val left = inset + usable * trim.startMs / trim.durationMs
            val right = inset + usable * trim.endMs / trim.durationMs
            val shade = Color.Black.copy(alpha = 0.6f)
            // Dim what is cut away.
            drawRect(shade, Offset(inset, 0f), Size(left - inset, size.height))
            drawRect(shade, Offset(right, 0f), Size(inset + usable - right, size.height))
            // The kept part, framed in the accent colour, with a grip at each end.
            val stroke = 3.dp.toPx()
            drawRect(palette.accent, Offset(left, stroke / 2), Size(right - left, size.height - stroke), style = Stroke(stroke))
            val grip = 14.dp.toPx()
            listOf(left - grip / 2 to TrimHandle.START, right - grip / 2 to TrimHandle.END).forEach { (x, handle) ->
                drawRoundRect(
                    color = if (active == handle) Color.White else palette.accent,
                    topLeft = Offset(x, 0f),
                    size = Size(grip, size.height),
                    cornerRadius = CornerRadius(grip / 2, grip / 2),
                )
                drawLine(
                    palette.onAccent,
                    Offset(x + grip / 2, size.height * 0.35f),
                    Offset(x + grip / 2, size.height * 0.65f),
                    2.dp.toPx(),
                )
            }
        }
    }
}

@Composable
private fun Pill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    highlighted: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalAppTheme.current.palette
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (highlighted) palette.accent else palette.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (highlighted) palette.onAccent else palette.onBackground, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text, color = if (highlighted) palette.onAccent else palette.onBackground, fontSize = 14.sp)
    }
}

/** 0:03.2 */
internal fun time(ms: Long): String {
    val tenths = ms / 100
    return String.format(Locale.ROOT, "%d:%02d.%d", tenths / 600, (tenths / 10) % 60, tenths % 10)
}

/** 9.6 s */
internal fun seconds(ms: Long): String = String.format(Locale.ROOT, "%.1f s", ms / 1000.0)
