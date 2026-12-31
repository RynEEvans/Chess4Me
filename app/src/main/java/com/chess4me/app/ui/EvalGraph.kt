package com.chess4me.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chess4me.app.data.WhiteEval
import com.chess4me.app.ui.theme.Accent

@Composable
fun EvalGraph(
    evals: List<WhiteEval>,
    currentPly: Int,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (evals.size < 2) {
            Text(
                text = "Run a game review to see the evaluation graph",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center).padding(16.dp)
            )
            return@Box
        }
        Canvas(modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .pointerInput(evals.size) {
                detectTapGestures { offset ->
                    val ply = ((offset.x / size.width) * (evals.size - 1)).toInt()
                        .coerceIn(0, evals.size - 1)
                    onSelectPly(ply)
                }
            }
        ) {
            val w = size.width
            val h = size.height
            val n = evals.size

            // Center (equal) line
            drawLine(
                color = Color(0x55FFFFFF),
                start = Offset(0f, h / 2),
                end = Offset(w, h / 2),
                strokeWidth = 1.dp.toPx()
            )

            val points = evals.mapIndexed { i, ev ->
                val x = if (n == 1) 0f else i * w / (n - 1)
                val y = h * (1f - ev.whiteShare().toFloat())
                Offset(x, y)
            }

            val fill = Path().apply {
                moveTo(points.first().x, h / 2)
                points.forEach { lineTo(it.x, it.y) }
                lineTo(points.last().x, h / 2)
                close()
            }
            drawPath(fill, color = Color(0x33E8E8E0))

            val line = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(line, color = Color(0xFFE8E8E0), style = Stroke(width = 2.dp.toPx()))

            val markerX = if (n == 1) 0f else currentPly.coerceIn(0, n - 1) * w / (n - 1)
            drawLine(
                color = Accent,
                start = Offset(markerX, 0f),
                end = Offset(markerX, h),
                strokeWidth = 2.dp.toPx()
            )
            val markerY = points[currentPly.coerceIn(0, n - 1)].y
            drawCircle(
                color = Accent,
                radius = 4.dp.toPx(),
                center = Offset(markerX, markerY)
            )
        }
    }
}
