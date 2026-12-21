package com.spectrumspotter.app.protocol

data class AnalyzerConfig(
    val startMhz: Double,
    val stepMhz: Double,
    val amplitudeTopDbm: Int,
    val amplitudeBottomDbm: Int,
    val sweepPoints: Int,
    val expansionActive: Boolean,
    val currentMode: Int,
    val minMhz: Double,
    val maxMhz: Double,
    val maxSpanMhz: Double,
    val rbwKhz: Int? = null,
    val amplitudeOffsetDb: Int? = null,
) {
    val stopMhz: Double
        get() = startMhz + stepMhz * (sweepPoints - 1).coerceAtLeast(0)
}

data class DeviceIdentity(
    val mainModel: Int,
    val expansionModel: Int,
    val firmware: String,
) {
    val mainModelName: String
        get() = modelName(mainModel)

    val expansionModelName: String
        get() = if (expansionModel == 255) "None" else modelName(expansionModel)
}

data class SweepTrace(
    val startMhz: Double,
    val stepMhz: Double,
    val amplitudesDbm: FloatArray,
    val capturedAtMillis: Long = System.currentTimeMillis(),
    val channelNumber: Int? = null,
) {
    val stopMhz: Double
        get() = startMhz + stepMhz * (amplitudesDbm.size - 1).coerceAtLeast(0)

    fun frequencyMhz(index: Int): Double = startMhz + stepMhz * index

    fun peakIndex(): Int {
        var peak = 0
        for (i in 1 until amplitudesDbm.size) {
            if (amplitudesDbm[i] > amplitudesDbm[peak]) peak = i
        }
        return peak
    }

    fun averagePowerDbm(): Float {
        if (amplitudesDbm.isEmpty()) return Float.NEGATIVE_INFINITY
        val spanMhz = (stopMhz - startMhz).coerceAtLeast(0.0)
        val centerMhz = (startMhz + stopMhz) / 2.0
        val halfOccupiedMhz = spanMhz * LTE_OCCUPIED_FRACTION / 2.0
        val occupied = amplitudesDbm.indices.filter { index ->
            val frequency = frequencyMhz(index)
            frequency >= centerMhz - halfOccupiedMhz && frequency <= centerMhz + halfOccupiedMhz
        }
        val points = occupied.ifEmpty { amplitudesDbm.indices.toList() }
        var milliwatts = 0.0
        for (index in points) {
            milliwatts += Math.pow(10.0, amplitudesDbm[index] / 10.0)
        }
        return (10.0 * kotlin.math.log10(milliwatts / points.size)).toFloat()
    }

    companion object {
        const val LTE_OCCUPIED_FRACTION = 0.90
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SweepTrace) return false
            return startMhz == other.startMhz &&
            stepMhz == other.stepMhz &&
            channelNumber == other.channelNumber &&
            amplitudesDbm.contentEquals(other.amplitudesDbm)
    }

    override fun hashCode(): Int {
        var result = startMhz.hashCode()
        result = 31 * result + stepMhz.hashCode()
        result = 31 * result + amplitudesDbm.contentHashCode()
        result = 31 * result + (channelNumber ?: 0)
        return result
    }
}

sealed class RfeMessage {
    data class Config(val config: AnalyzerConfig) : RfeMessage()
    data class Identity(val identity: DeviceIdentity) : RfeMessage()
    data class SerialNumber(val serial: String) : RfeMessage()
    data class Sweep(val samples: ByteArray) : RfeMessage()
    data class Text(val line: String) : RfeMessage()
}

fun modelName(code: Int): String = when (code) {
    0 -> "433M"
    1 -> "868M"
    2 -> "915M"
    3 -> "WSUB1G"
    4 -> "2.4G"
    5 -> "WSUB3G"
    6 -> "6G"
    10 -> "WSUB1G+"
    60 -> "RF Generator"
    255 -> "None"
    else -> "Model $code"
}

fun amplitudeByteToDbm(value: Byte): Float = (value.toInt() and 0xFF) / -2.0f
