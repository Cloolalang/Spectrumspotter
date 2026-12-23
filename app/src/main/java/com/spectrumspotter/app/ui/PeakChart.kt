package com.spectrumspotter.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.spectrumspotter.app.protocol.PeakHistory
import com.spectrumspotter.app.protocol.PeakSample
import com.spectrumspotter.app.protocol.SurveyMetric

private val ChartBackground = Color(0xFF101814)
private val ChartGrid = Color(0xFF2A3A32)
private val ReferenceLineColor = Color(0xFFFF00FF)
private const val ChartPad = 8f
private val ChannelColors = listOf(
    Color(0xFF7CDB8A),
    Color(0xFFF0C14A),
    Color(0xFF6CB6FF),
    Color(0xFFFF8A65),
    Color(0xFFCE93D8),
    Color(0xFF4DD0E1),
    Color(0xFFFFF176),
    Color(0xFFA5D6A7),
    Color(0xFFFFAB91),
    Color(0xFF90CAF9),
)

fun channelColor(index: Int): Color =
    ChannelColors[index.mod(ChannelColors.size)]

private fun metricCaption(metric: SurveyMetric): String = when (metric) {
    SurveyMetric.PEAK -> "Each scan adds a point. The right edge is now."
    SurveyMetric.AVERAGE ->
        "Average power across the occupied LTE bandwidth, 90% of the channel span. Each scan adds a point. The right edge is now."
    SurveyMetric.ESTIMATED_RSRP ->
        "Estimated RSRP is the occupied-carrier average power, taken as RSSI, minus the LTE bandwidth adjustment. Each scan adds a point. The right edge is now."
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeakChart(
    history: List<PeakSample>,
    metric: SurveyMetric = SurveyMetric.PEAK,
    title: String = metric.label,
    labels: Map<String, String> = emptyMap(),
    seriesOrder: List<String> = emptyList(),
    colorIndexes: Map<String, Int> = emptyMap(),
    showReferenceLine: Boolean = false,
    referenceDbm: Float = -70f,
    onReferenceDbmChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val top = if (metric == SurveyMetric.ESTIMATED_RSRP) -50f else -30f
    val bottom = if (metric == SurveyMetric.ESTIMATED_RSRP) -140f else -110f
    val present = history.map { it.channelId }.toSet()
    val series = if (seriesOrder.isEmpty()) {
        history.map { it.channelId }.distinct()
    } else {
        seriesOrder.filter { it in present }
    }
    val legendIds = if (seriesOrder.isEmpty()) series else seriesOrder
    fun legendText(channelId: String): String {
        val name = labels[channelId] ?: channelId
        val latest = history.filter { it.channelId == channelId }.maxByOrNull { it.capturedAtMillis }
        val value = latest?.chartDbm(metric)?.roundToInt()
        return if (value == null) name else "$name $value"
    }
    fun colorFor(channelId: String): Color {
        colorIndexes[channelId]?.let { return channelColor(it) }
        val stableIndex = seriesOrder.indexOf(channelId)
        val index = if (stableIndex >= 0) stableIndex else series.indexOf(channelId)
        return channelColor(index.coerceAtLeast(0))
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(metricCaption(metric), style = MaterialTheme.typography.bodySmall)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .background(ChartBackground)
                .pointerInput(showReferenceLine, top, bottom) {
                    if (!showReferenceLine) return@pointerInput
                    fun dbmForY(y: Float): Float {
                        val plotHeight = (size.height - ChartPad * 2f).coerceAtLeast(1f)
                        val fraction = ((y - ChartPad) / plotHeight).coerceIn(0f, 1f)
                        return top - fraction * (top - bottom)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        onReferenceDbmChange(dbmForY(down.position.y))
                        drag(down.id) { change ->
                            change.consume()
                            onReferenceDbmChange(dbmForY(change.position.y))
                        }
                    }
                },
        ) {
            val leftPad = ChartPad
            val rightPad = ChartPad
            val topPad = ChartPad
            val bottomPad = ChartPad
            val plotWidth = size.width - leftPad - rightPad
            val plotHeight = size.height - topPad - bottomPad
            val span = (top - bottom).takeIf { it != 0f } ?: 80f

            for (i in 0..4) {
                val y = topPad + plotHeight * i / 4f
                drawLine(ChartGrid, Offset(leftPad, y), Offset(size.width - rightPad, y), strokeWidth = 1f)
            }
            for (i in 0..4) {
                val x = leftPad + plotWidth * i / 4f
                drawLine(ChartGrid, Offset(x, topPad), Offset(x, size.height - bottomPad), strokeWidth = 1f)
            }

            fun yFor(dbm: Float): Float {
                val clamped = dbm.coerceIn(bottom, top)
                return topPad + plotHeight * (top - clamped) / span
            }

            if (showReferenceLine) {
                val y = yFor(referenceDbm)
                drawLine(
                    ReferenceLineColor,
                    Offset(leftPad, y),
                    Offset(size.width - rightPad, y),
                    strokeWidth = 3.5f,
                )
            }

            if (history.isEmpty()) return@Canvas

            val now = history.maxOf { it.capturedAtMillis }
            val windowStart = now - PeakHistory.WINDOW_MS

            fun xFor(time: Long): Float {
                val fraction = ((time - windowStart).toFloat() / PeakHistory.WINDOW_MS).coerceIn(0f, 1f)
                return leftPad + plotWidth * fraction
            }

            history.groupBy { it.channelId }.forEach { (channel, samples) ->
                val ordered = samples.sortedBy { it.capturedAtMillis }
                val color = colorFor(channel)
                if (ordered.size == 1) {
                    val sample = ordered.first()
                    val level = sample.chartDbm(metric) ?: return@forEach
                    drawCircle(color, radius = 5f, center = Offset(xFor(sample.capturedAtMillis), yFor(level)))
                } else {
                    val path = Path()
                    var started = false
                    ordered.forEach { sample ->
                        val level = sample.chartDbm(metric) ?: return@forEach
                        val point = Offset(xFor(sample.capturedAtMillis), yFor(level))
                        if (!started) {
                            path.moveTo(point.x, point.y)
                            started = true
                        } else {
                            path.lineTo(point.x, point.y)
                        }
                    }
                    if (started) {
                        drawPath(path, color, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
                    }
                    val last = ordered.lastOrNull { it.chartDbm(metric) != null }
                    if (last != null) {
                        drawCircle(
                            color,
                            radius = 5f,
                            center = Offset(xFor(last.capturedAtMillis), yFor(last.chartDbm(metric)!!)),
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Earlier", style = MaterialTheme.typography.bodySmall)
            Text(
                if (showReferenceLine) {
                    "Max %.1f dBm".format(referenceDbm)
                } else if (metric == SurveyMetric.ESTIMATED_RSRP) {
                    "-50 dBm top, -140 dBm bottom"
                } else {
                    "-30 dBm top, -110 dBm bottom"
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Text("Now", style = MaterialTheme.typography.bodySmall)
        }
        if (history.isEmpty()) {
            Text(
                "Start channel scan to plot ${metric.label.lowercase()}.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (legendIds.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                legendIds.forEach { channel ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Canvas(Modifier.size(10.dp)) {
                            drawCircle(colorFor(channel))
                        }
                        Text(legendText(channel), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}
