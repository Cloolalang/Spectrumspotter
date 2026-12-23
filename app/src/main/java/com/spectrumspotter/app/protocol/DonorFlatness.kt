package com.spectrumspotter.app.protocol

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

enum class DonorSlot { A, B }

data class DonorCapture(
    val channelId: String,
    val channelName: String,
    val label: String,
    val startMhz: Double,
    val stepMhz: Double,
    val smoothedDbm: List<Float>,
    val sweepCount: Int,
    val flatnessDb: Float,
    val levelDbm: Float,
) {
    val stopMhz: Double
        get() = startMhz + stepMhz * (smoothedDbm.size - 1).coerceAtLeast(0)
}

object DonorFlatness {
    const val SMOOTH_MHZ = 0.4
    const val DEFAULT_DWELL_TEXT = "8"
    const val MIN_DWELL_SECONDS = 2.0
    const val MAX_DWELL_SECONDS = 30.0
    const val DEFAULT_SWEEP_TEXT = "16"
    const val MIN_SWEEPS = 1
    const val MAX_SWEEPS = 200
    const val RIPPLE_LIMIT_DB = 6f
    private const val MEANINGFUL_DB = 0.5f

    fun verdict(flatnessDb: Float): String {
        return if (flatnessDb < RIPPLE_LIMIT_DB) "OK" else "Poor"
    }

    fun flatnessText(flatnessDb: Float): String {
        return "%.1f dB".format(flatnessDb)
    }

    fun parseDwell(text: String): Double? {
        val value = text.trim().toDoubleOrNull() ?: return null
        if (value < MIN_DWELL_SECONDS || value > MAX_DWELL_SECONDS) return null
        return value
    }

    fun parseSweepCount(text: String): Int? {
        val value = text.trim().toIntOrNull() ?: return null
        if (value < MIN_SWEEPS || value > MAX_SWEEPS) return null
        return value
    }

    fun fromSweeps(
        sweeps: List<FloatArray>,
        startMhz: Double,
        stepMhz: Double,
        channelId: String,
        channelName: String,
        label: String,
    ): DonorCapture? {
        val length = sweeps.firstOrNull()?.size ?: return null
        val usable = sweeps.filter { it.size == length }
        if (usable.isEmpty() || stepMhz <= 0.0) return null
        val averaged = averageDbm(usable)
        val smoothed = smoothDbm(averaged, stepMhz, SMOOTH_MHZ)
        val occupied = occupiedIndices(smoothed.size)
        val occupiedValues = occupied.map { smoothed[it] }
        if (occupiedValues.isEmpty()) return null
        return DonorCapture(
            channelId = channelId,
            channelName = channelName,
            label = label.trim(),
            startMhz = startMhz,
            stepMhz = stepMhz,
            smoothedDbm = smoothed.toList(),
            sweepCount = usable.size,
            flatnessDb = occupiedValues.max() - occupiedValues.min(),
            levelDbm = median(occupiedValues),
        )
    }

    fun sweepMatches(sweep: SweepTrace, tune: ChannelTune): Boolean {
        return abs(sweep.startMhz - tune.startMhz) <= 0.05 &&
            abs(sweep.stopMhz - tune.stopMhz) <= 0.25
    }

    fun sameFrequencyAxis(a: DonorCapture, b: DonorCapture): Boolean {
        return a.channelId == b.channelId &&
            a.smoothedDbm.size == b.smoothedDbm.size &&
            abs(a.startMhz - b.startMhz) <= 0.05 &&
            abs(a.stepMhz - b.stepMhz) <= 0.001
    }

    fun deltaDbm(a: DonorCapture, b: DonorCapture): List<Float>? {
        if (!sameFrequencyAxis(a, b)) return null
        return a.smoothedDbm.indices.map { index -> b.smoothedDbm[index] - a.smoothedDbm[index] }
    }

    fun comparisonText(a: DonorCapture, b: DonorCapture): String {
        val flatDelta = b.flatnessDb - a.flatnessDb
        val levelDelta = b.levelDbm - a.levelDbm
        val flat = when {
            flatDelta <= -MEANINGFUL_DB -> "B is flatter by %.1f dB".format(-flatDelta)
            flatDelta >= MEANINGFUL_DB -> "A is flatter by %.1f dB".format(flatDelta)
            else -> "Flatness matches within 0.5 dB"
        }
        val level = when {
            levelDelta >= MEANINGFUL_DB -> "B is stronger by %.1f dB".format(levelDelta)
            levelDelta <= -MEANINGFUL_DB -> "A is stronger by %.1f dB".format(-levelDelta)
            else -> "level matches within 0.5 dB"
        }
        val channelNote = if (a.channelId == b.channelId) {
            ""
        } else {
            " A and B are different channels."
        }
        return "$flat, and $level.$channelNote"
    }

    fun occupiedIndices(size: Int, fraction: Double = SweepTrace.LTE_OCCUPIED_FRACTION): List<Int> {
        if (size <= 0) return emptyList()
        val count = (size * fraction).toInt().coerceAtLeast(1).coerceAtMost(size)
        val start = (size - count) / 2
        return (start until start + count).toList()
    }

    private fun averageDbm(sweeps: List<FloatArray>): FloatArray {
        val length = sweeps.first().size
        return FloatArray(length) { index ->
            var milliwatts = 0.0
            for (sweep in sweeps) {
                milliwatts += 10.0.pow(sweep[index] / 10.0)
            }
            (10.0 * log10(milliwatts / sweeps.size)).toFloat()
        }
    }

    private fun smoothDbm(dbm: FloatArray, stepMhz: Double, windowMhz: Double): FloatArray {
        val half = ((windowMhz / 2.0) / stepMhz).toInt().coerceAtLeast(0)
        if (half == 0) return dbm.copyOf()
        return FloatArray(dbm.size) { index ->
            val from = (index - half).coerceAtLeast(0)
            val to = (index + half).coerceAtMost(dbm.lastIndex)
            var milliwatts = 0.0
            for (point in from..to) {
                milliwatts += 10.0.pow(dbm[point] / 10.0)
            }
            (10.0 * log10(milliwatts / (to - from + 1))).toFloat()
        }
    }

    private fun median(values: List<Float>): Float {
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[middle]
        } else {
            (sorted[middle - 1] + sorted[middle]) / 2f
        }
    }
}
