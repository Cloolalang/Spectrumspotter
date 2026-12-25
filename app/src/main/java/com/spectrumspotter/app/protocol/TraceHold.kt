package com.spectrumspotter.app.protocol

data class HeldTraces(
    val startMhz: Double,
    val stepMhz: Double,
    val minHold: FloatArray,
    val maxHold: FloatArray,
) {
    fun matches(sweep: SweepTrace): Boolean {
        return startMhz == sweep.startMhz &&
            stepMhz == sweep.stepMhz &&
            minHold.size == sweep.amplitudesDbm.size &&
            maxHold.size == sweep.amplitudesDbm.size
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HeldTraces) return false
        return startMhz == other.startMhz &&
            stepMhz == other.stepMhz &&
            minHold.contentEquals(other.minHold) &&
            maxHold.contentEquals(other.maxHold)
    }

    override fun hashCode(): Int {
        var result = startMhz.hashCode()
        result = 31 * result + stepMhz.hashCode()
        result = 31 * result + minHold.contentHashCode()
        result = 31 * result + maxHold.contentHashCode()
        return result
    }
}

object TraceHold {
    fun update(previous: HeldTraces?, sweep: SweepTrace): HeldTraces {
        val amplitudes = sweep.amplitudesDbm
        if (previous == null || !previous.matches(sweep)) {
            return HeldTraces(
                startMhz = sweep.startMhz,
                stepMhz = sweep.stepMhz,
                minHold = amplitudes.copyOf(),
                maxHold = amplitudes.copyOf(),
            )
        }
        return HeldTraces(
            startMhz = previous.startMhz,
            stepMhz = previous.stepMhz,
            minHold = FloatArray(amplitudes.size) { index ->
                minOf(previous.minHold[index], amplitudes[index])
            },
            maxHold = FloatArray(amplitudes.size) { index ->
                maxOf(previous.maxHold[index], amplitudes[index])
            },
        )
    }
}
