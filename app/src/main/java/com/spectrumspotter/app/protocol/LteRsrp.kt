package com.spectrumspotter.app.protocol

import kotlin.math.abs
import kotlin.math.log10

enum class SurveyMetric(val label: String) {
    PEAK("Peak"),
    AVERAGE("Average power"),
    ESTIMATED_RSRP("Estimated RSRP"),
}

object LteRsrp {
    private val resourceBlocksBySpanMhz = listOf(
        1.4 to 6,
        3.0 to 15,
        5.0 to 25,
        10.0 to 50,
        15.0 to 75,
        20.0 to 100,
    )

    fun resourceBlocks(spanMhz: Double): Int? {
        val match = resourceBlocksBySpanMhz.minByOrNull { abs(it.first - spanMhz) } ?: return null
        if (abs(match.first - spanMhz) > 0.25) return null
        return match.second
    }

    fun bandwidthAdjustmentDb(spanMhz: Double): Float? {
        val blocks = resourceBlocks(spanMhz) ?: return null
        return (10.0 * log10(12.0 * blocks)).toFloat()
    }

    fun estimatedDbm(rssiDbm: Float, spanMhz: Double): Float? {
        val adjustment = bandwidthAdjustmentDb(spanMhz) ?: return null
        if (spanMhz <= 0.0) return null
        return rssiDbm - adjustment
    }
}
