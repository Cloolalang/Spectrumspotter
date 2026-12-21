package com.spectrumspotter.app.protocol

data class PeakSample(
    val channelNumber: Int,
    val peakDbm: Float,
    val capturedAtMillis: Long,
)

object PeakHistory {
    const val WINDOW_MS = 120_000L
    const val MAX_PER_CHANNEL = 120

    fun append(history: List<PeakSample>, sample: PeakSample): List<PeakSample> {
        val cutoff = sample.capturedAtMillis - WINDOW_MS
        return (history + sample)
            .filter { it.capturedAtMillis >= cutoff }
            .groupBy { it.channelNumber }
            .flatMap { (_, samples) -> samples.takeLast(MAX_PER_CHANNEL) }
            .sortedBy { it.capturedAtMillis }
    }
}
