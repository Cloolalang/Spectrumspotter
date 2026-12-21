package com.spectrumspotter.app.protocol

data class ChannelTune(
    val centerMhz: Double,
    val spanMhz: Double,
) {
    val startMhz: Double
        get() = centerMhz - spanMhz / 2.0

    val stopMhz: Double
        get() = centerMhz + spanMhz / 2.0
}

data class ScanChannel(
    val number: Int,
    val centerMhzText: String,
    val spanMhzText: String,
    val included: Boolean = true,
    val peakMhz: Double? = null,
    val peakDbm: Float? = null,
    val averageDbm: Float? = null,
    val measurementError: String? = null,
)

object ChannelPlan {
    const val CHANNEL_COUNT = 10

    fun defaultChannels(): List<ScanChannel> {
        val centers = listOf(806.0, 816.0, 400.0, 470.0, 540.0, 610.0, 680.0, 750.0, 820.0, 890.0)
        return centers.mapIndexed { index, center ->
            ScanChannel(
                number = index + 1,
                centerMhzText = when (index) {
                    0 -> "806.00"
                    1 -> "816.00"
                    else -> trimMhz(center)
                },
                spanMhzText = if (index <= 1) "10" else "20",
            )
        }
    }

    fun parse(channel: ScanChannel): ChannelTune? {
        val center = channel.centerMhzText.trim().toDoubleOrNull() ?: return null
        val span = channel.spanMhzText.trim().toDoubleOrNull() ?: return null
        if (span <= 0.0) return null
        return ChannelTune(center, span)
    }

    fun includedChannels(channels: List<ScanChannel>): List<ScanChannel> = channels.filter { it.included }

    fun validationError(channel: ScanChannel, config: AnalyzerConfig?): String? {
        if (!channel.included) return null
        val tune = parse(channel) ?: return "Channel ${channel.number} needs a center frequency and a span greater than 0 MHz."
        if (config == null) return null
        if (tune.startMhz < config.minMhz || tune.stopMhz > config.maxMhz) {
            return "Channel ${channel.number} is outside the analyzer range %.3f–%.3f MHz.".format(config.minMhz, config.maxMhz)
        }
        if (tune.spanMhz > config.maxSpanMhz) {
            return "Channel ${channel.number} span is wider than the analyzer maximum of %.3f MHz.".format(config.maxSpanMhz)
        }
        return null
    }

    fun matchesSpan(config: AnalyzerConfig, tune: ChannelTune): Boolean {
        return kotlin.math.abs(config.startMhz - tune.startMhz) <= 0.05 &&
            kotlin.math.abs(config.stopMhz - tune.stopMhz) <= 0.25
    }

    fun trimMhz(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else "%.3f".format(value)
}
