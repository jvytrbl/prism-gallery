package com.example.amoledgallery.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.amoledgallery.ui.i18n.editorExtraStrings
import com.example.amoledgallery.ui.theme.LocalAppTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Within this many degrees of 0 the dial settles on 0, with a light tick. */
private const val SNAP_DEGREES = 0.6f

/**
 * The straighten dial: a ruler of degree marks that slides under a fixed centre line, -45° … 45°. Dragging tilts the
 * picture; near 0 it snaps with a light tick, and a double tap goes back to 0. [onActiveChange] tells the preview to
 * show its grid while the finger is down.
 */
@Composable
fun StraightenDial(
    degrees: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    onActiveChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppTheme.current.palette
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(degrees)
    val label = String.format(Locale.ROOT, "%+.1f°", degrees).replace("+0.0", "0.0")
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (degrees == 0f) editorExtraStrings.straighten else label,
            color = if (degrees == 0f) palette.textMuted else palette.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .padding(horizontal = 8.dp)
                .semantics {
                    contentDescription = editorExtraStrings.straighten
                    stateDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(degrees, -Straighten.MAX_DEGREES..Straighten.MAX_DEGREES)
                    setProgress { target -> onChange(target.coerceIn(-Straighten.MAX_DEGREES, Straighten.MAX_DEGREES)); true }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(onDoubleTap = { onChange(0f) })
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val pxPerDegree = 9.dp.toPx()
                    // The unsnapped value under the finger, so the snap doesn't swallow small movements.
                    var raw = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { raw = current; onActiveChange(true) },
                        onDragEnd = { onActiveChange(false) },
                        onDragCancel = { onActiveChange(false) },
                    ) { change, amount ->
                        change.consume()
                        // Dragging left moves the ruler left: the value grows.
                        raw = (raw - amount / pxPerDegree).coerceIn(-Straighten.MAX_DEGREES, Straighten.MAX_DEGREES)
                        val snapped = if (abs(raw) < SNAP_DEGREES) 0f else (raw * 10).roundToInt() / 10f
                        if (snapped == 0f && current != 0f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (snapped != current) onChange(snapped)
                    }
                },
        ) {
            val pxPerDegree = 9.dp.toPx()
            val centre = size.width / 2f
            val mid = size.height / 2f
            val first = (degrees - centre / pxPerDegree).toInt() - 1
            val last = (degrees + centre / pxPerDegree).toInt() + 1
            for (d in first..last) {
                if (d < -Straighten.MAX_DEGREES || d > Straighten.MAX_DEGREES) continue
                val x = centre + (d - degrees) * pxPerDegree
                val major = d % 15 == 0
                val medium = d % 5 == 0
                val half = when {
                    major -> size.height * 0.42f
                    medium -> size.height * 0.28f
                    else -> size.height * 0.16f
                }
                // Marks fade towards the edges.
                val fade = (1f - abs(x - centre) / centre).coerceIn(0.15f, 1f)
                val color = (if (d == 0) palette.accent else Color.White).copy(alpha = fade * if (major || medium) 0.9f else 0.5f)
                drawLine(color, Offset(x, mid - half), Offset(x, mid + half), (if (major) 2.dp else 1.dp).toPx())
            }
            // The fixed centre line: where the current value is read.
            drawLine(palette.accent, Offset(centre, 0f), Offset(centre, size.height), 2.5.dp.toPx())
        }
    }
}
