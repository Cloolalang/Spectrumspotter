package com.spectrumspotter.app.protocol

object ScanTiming {
    const val BASELINE_SECONDS = 1.0
    const val MIN_SECONDS = 0.5
    const val MAX_SECONDS = 30.0
    const val BASELINE_TEXT = "1.0"

    fun parseSeconds(text: String): Double? {
        val value = text.trim().toDoubleOrNull() ?: return null
        if (value < MIN_SECONDS || value > MAX_SECONDS) return null
        return value
    }

    fun remainingMs(startedAtMillis: Long, nowMillis: Long, dwellSeconds: Double): Long {
        val dwellMs = (dwellSeconds * 1000.0).toLong()
        val elapsed = (nowMillis - startedAtMillis).coerceAtLeast(0)
        return (dwellMs - elapsed).coerceAtLeast(0)
    }
}
