package com.spectrumspotter.app.protocol

data class HeldTraces(
    val startMhz: Double,
    val stepMhz: Double,
    val minHold: FloatArray?,
    val maxHold: FloatArray?,
) {
    fun matches(sweep: SweepTrace): Boolean {
        val size = sweep.amplitudesDbm.size
        return startMhz == sweep.startMhz &&
            stepMhz == sweep.stepMhz &&
            (minHold == null || minHold.size == size) &&
            (maxHold == null || maxHold.size == size)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HeldTraces) return false
        return startMhz == other.startMhz &&
            stepMhz == other.stepMhz &&
            holdsEqual(minHold, other.minHold) &&
            holdsEqual(maxHold, other.maxHold)
    }

    override fun hashCode(): Int {
        var result = startMhz.hashCode()
        result = 31 * result + stepMhz.hashCode()
        result = 31 * result + (minHold?.contentHashCode() ?: 0)
        result = 31 * result + (maxHold?.contentHashCode() ?: 0)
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
            minHold = nextHold(previous.minHold, amplitudes) { held, current -> minOf(held, current) },
            maxHold = nextHold(previous.maxHold, amplitudes) { held, current -> maxOf(held, current) },
        )
    }

    fun clearMinHold(previous: HeldTraces?): HeldTraces? {
        return keepIfAny(previous?.copy(minHold = null))
    }

    fun clearMaxHold(previous: HeldTraces?): HeldTraces? {
        return keepIfAny(previous?.copy(maxHold = null))
    }

    fun averageDbm(hold: FloatArray?): Float? {
        if (hold == null || hold.isEmpty()) return null
        var milliwatts = 0.0
        for (dbm in hold) {
            milliwatts += Math.pow(10.0, dbm / 10.0)
        }
        return (10.0 * kotlin.math.log10(milliwatts / hold.size)).toFloat()
    }

    private fun nextHold(
        previous: FloatArray?,
        amplitudes: FloatArray,
        combine: (Float, Float) -> Float,
    ): FloatArray {
        if (previous == null || previous.size != amplitudes.size) {
            return amplitudes.copyOf()
        }
        return FloatArray(amplitudes.size) { index ->
            combine(previous[index], amplitudes[index])
        }
    }

    private fun keepIfAny(held: HeldTraces?): HeldTraces? {
        if (held == null || (held.minHold == null && held.maxHold == null)) return null
        return held
    }
}

private fun holdsEqual(left: FloatArray?, right: FloatArray?): Boolean {
    return when {
        left == null && right == null -> true
        left == null || right == null -> false
        else -> left.contentEquals(right)
    }
}
