package com.quranapp.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** شريط تمرير رفيع شفاف الخلفية (بديل Slider الافتراضي) مع دعم RTL. */
@Composable
fun SlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    activeColor: Color = Color(0xFFD4AF37),
    inactiveColor: Color = Color.White.copy(alpha = 0.3f),
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var widthPx by remember { mutableFloatStateOf(1f) }
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it != 0f } ?: 1f
    val frac = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val change by rememberUpdatedState(onValueChange)
    val done by rememberUpdatedState(onValueChangeFinished)

    fun valueAt(x: Float): Float {
        val f = (x / widthPx).coerceIn(0f, 1f)
        val visual = if (rtl) 1f - f else f
        return valueRange.start + visual * span
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(30.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled, rtl, valueRange) {
                if (!enabled) return@pointerInput
                detectTapGestures { off -> change(valueAt(off.x)); done() }
            }
            .draggable(
                orientation = Orientation.Horizontal,
                enabled = enabled,
                state = rememberDraggableState { delta ->
                    val cur = (if (rtl) 1f - frac else frac) * widthPx
                    change(valueAt(cur + delta))
                },
                onDragStopped = { done() }
            )
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val trackH = 3.dp.toPx()
            val fromX = if (rtl) size.width else 0f
            val toX = if (rtl) 0f else size.width
            val thumbX = if (rtl) size.width * (1f - frac) else size.width * frac
            drawLine(inactiveColor, Offset(fromX, cy), Offset(toX, cy), strokeWidth = trackH, cap = StrokeCap.Round)
            drawLine(activeColor, Offset(fromX, cy), Offset(thumbX, cy), strokeWidth = trackH, cap = StrokeCap.Round)
            drawCircle(activeColor, radius = 6.dp.toPx(), center = Offset(thumbX, cy))
            drawCircle(Color.White.copy(alpha = 0.85f), radius = 2.dp.toPx(), center = Offset(thumbX, cy))
        }
    }
}
