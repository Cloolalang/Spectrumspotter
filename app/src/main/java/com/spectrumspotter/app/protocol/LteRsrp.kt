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

    fun estimatedDbm(meanBinDbm: Float, spanMhz: Double, rbwKhz: Int): Float? {
        val blocks = resourceBlocks(spanMhz) ?: return null
        if (rbwKhz <= 0 || spanMhz <= 0.0) return null
        val occupiedKhz = spanMhz * SweepTrace.LTE_OCCUPIED_FRACTION * 1_000.0
        val rssiDbm = meanBinDbm + 10.0 * log10(occupiedKhz / rbwKhz)
        val resourceElementAdjustment = 10.0 * log10(12.0 * blocks)
        return (rssiDbm - resourceElementAdjustment).toFloat()
    }
}
