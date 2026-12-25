package com.spectrumspotter.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.spectrumspotter.app.protocol.AnalyzerConfig
import com.spectrumspotter.app.protocol.SweepTrace

private val PlotBackground = Color(0xFF101814)
private val GridColor = Color(0xFF2A3A32)
private val TraceColor = Color(0xFF7CDB8A)
private val MinHoldColor = Color(0xFF6CB6FF)
private val MaxHoldColor = Color(0xFFF0C14A)
private const val PLOT_BOTTOM_DBM = -115f

@Composable
fun SpectrumPlot(
    sweep: SweepTrace?,
    minHold: FloatArray?,
    maxHold: FloatArray?,
    config: AnalyzerConfig?,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(280.dp)
            .background(PlotBackground),
    ) {
        val top = config?.amplitudeTopDbm?.toFloat() ?: -30f
        val bottom = PLOT_BOTTOM_DBM
        val span = (top - bottom).takeIf { it != 0f } ?: 100f

        for (i in 0..4) {
            val y = size.height * i / 4f
            drawLine(GridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        for (i in 0..4) {
            val x = size.width * i / 4f
            drawLine(GridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        }

        fun yFor(dbm: Float): Float {
            val clamped = dbm.coerceIn(bottom, top)
            return size.height * (top - clamped) / span
        }

        fun drawTrace(values: FloatArray, color: Color, stroke: Float) {
            if (values.size < 2) return
            val path = Path()
            values.forEachIndexed { index, dbm ->
                val x = size.width * index / (values.size - 1).toFloat()
                val y = yFor(dbm)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }

        minHold?.let { drawTrace(it, MinHoldColor, 2.5f) }
        maxHold?.let { drawTrace(it, MaxHoldColor, 2.5f) }
        sweep?.amplitudesDbm?.let { drawTrace(it, TraceColor, 3.5f) }
    }
}
