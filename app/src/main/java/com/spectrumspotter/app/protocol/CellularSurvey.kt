package com.spectrumspotter.app.protocol

enum class CellularOperator(val label: String) {
    VF("VF"),
    VMO2("VMO2"),
    EE("EE"),
    H3G("H3G"),
}

enum class RadioKind { LTE, GSM }

enum class CellularBand(
    val label: String,
    val kind: RadioKind,
    val downlinkLowMhz: Double,
    val earfcnOffset: Int,
    val earfcnFirst: Int,
    val earfcnLast: Int,
) {
    G900("G900", RadioKind.GSM, 935.0, 0, 0, 124),
    G1800("G1800", RadioKind.GSM, 1805.2, 512, 512, 885),
    L700("L700", RadioKind.LTE, 758.0, 9210, 9210, 9659),
    L800("L800", RadioKind.LTE, 791.0, 6150, 6150, 6449),
    L900("L900", RadioKind.LTE, 925.0, 3450, 3450, 3799),
    L1400("L1400", RadioKind.LTE, 1452.0, 9920, 9920, 10359),
    L1800("L1800", RadioKind.LTE, 1805.0, 1200, 1200, 1949),
    L2100("L2100", RadioKind.LTE, 2110.0, 0, 0, 599),
    L2300("L2300", RadioKind.LTE, 2300.0, 38650, 38650, 39649),
    L2600("L2600", RadioKind.LTE, 2620.0, 2750, 2750, 3449),
    ;

    val channelNumberLabel: String
        get() = if (kind == RadioKind.GSM) "DL ARFCN" else "DL EARFCN"

    fun downlinkMhz(channelNumber: Int): Double? {
        return when (this) {
            G900 -> gsm900DownlinkMhz(channelNumber)
            G1800 -> if (channelNumber in earfcnFirst..earfcnLast) {
                downlinkLowMhz + 0.2 * (channelNumber - earfcnOffset)
            } else {
                null
            }
            else -> if (channelNumber in earfcnFirst..earfcnLast) {
                downlinkLowMhz + 0.1 * (channelNumber - earfcnOffset)
            } else {
                null
            }
        }
    }

    companion object {
        fun fromLabel(label: String): CellularBand? = entries.firstOrNull { it.label == label }
    }
}

data class SurveyChannel(
    val id: String,
    val band: CellularBand,
    val name: String,
    val earfcnText: String,
    val operator: CellularOperator,
    val spanMhzText: String,
    val included: Boolean = true,
    val peakMhz: Double? = null,
    val peakDbm: Float? = null,
    val averageDbm: Float? = null,
    val estimatedRsrpDbm: Float? = null,
    val measurementError: String? = null,
) {
    fun downlinkMhz(): Double? {
        val number = earfcnText.trim().toIntOrNull() ?: return null
        return band.downlinkMhz(number)
    }

    fun tune(): ChannelTune? {
        val center = downlinkMhz() ?: return null
        val span = spanMhzText.trim().toDoubleOrNull() ?: return null
        if (span <= 0.0) return null
        return ChannelTune(center, span)
    }
}

object CellularSurvey {
    const val CONFIG_NAME = "Cellular Survey"
    const val MAX_SCANNED_PER_BAND = 10
    const val DEFAULTS_REVISION = 4

    fun defaultChannels(): List<SurveyChannel> = listOf(
        SurveyChannel("l800-6175", CellularBand.L800, "H3G L800", "6175", CellularOperator.H3G, "5"),
        SurveyChannel("l800-6225", CellularBand.L800, "EE L800", "6225", CellularOperator.EE, "5"),
        SurveyChannel("l800-6300", CellularBand.L800, "Vodafone L800", "6300", CellularOperator.VF, "10"),
        SurveyChannel("l800-6400", CellularBand.L800, "VMO2 L800", "6400", CellularOperator.VMO2, "10"),
        SurveyChannel("l900-3501", CellularBand.L900, "Vodafone L900", "3501", CellularOperator.VF, "10"),
        SurveyChannel("l900-3725", CellularBand.L900, "VMO2 L900", "3725", CellularOperator.VMO2, "10"),
        SurveyChannel("l2100-223", CellularBand.L2100, "Vodafone L2100", "223", CellularOperator.VF, "10"),
        SurveyChannel("l2100-347", CellularBand.L2100, "VMO2 L2100", "347", CellularOperator.VMO2, "10"),
        SurveyChannel("l2100-76", CellularBand.L2100, "H3G L2100", "76", CellularOperator.H3G, "15"),
        SurveyChannel("l2100-497", CellularBand.L2100, "EE L2100", "497", CellularOperator.EE, "20"),
        SurveyChannel("l1800-1226", CellularBand.L1800, "VMO2 L1800", "1226", CellularOperator.VMO2, "5"),
        SurveyChannel("l1800-1617", CellularBand.L1800, "EE L1800 1617", "1617", CellularOperator.EE, "20"),
        SurveyChannel("l1800-1815", CellularBand.L1800, "EE L1800 1815", "1815", CellularOperator.EE, "20"),
        SurveyChannel("l1800-1363", CellularBand.L1800, "H3G L1800", "1363", CellularOperator.H3G, "20"),
        SurveyChannel("l2600-2850", CellularBand.L2600, "Vodafone L2600", "2850", CellularOperator.VF, "20"),
        SurveyChannel("l2600-3350", CellularBand.L2600, "EE L2600 3350", "3350", CellularOperator.EE, "20"),
        SurveyChannel("l2600-3179", CellularBand.L2600, "EE L2600 3179", "3179", CellularOperator.EE, "15"),
        SurveyChannel("l2300-39250", CellularBand.L2300, "VMO2 L2300 39250", "39250", CellularOperator.VMO2, "20"),
        SurveyChannel("l2300-39448", CellularBand.L2300, "VMO2 L2300 39448", "39448", CellularOperator.VMO2, "20"),
    )

    fun withMissingDefaults(saved: List<SurveyChannel>): List<SurveyChannel> {
        val present = saved.map { it.band to it.earfcnText.trim() }.toSet()
        val missing = defaultChannels().filter { (it.band to it.earfcnText) !in present }
        return saved + missing
    }

    fun withL900AfterL800(channels: List<SurveyChannel>): List<SurveyChannel> {
        val l900 = channels.filter { it.band == CellularBand.L900 }
        if (l900.isEmpty()) return channels
        val others = channels.filter { it.band != CellularBand.L900 }
        val l800End = others.indexOfLast { it.band == CellularBand.L800 }
        if (l800End < 0) return channels
        return others.subList(0, l800End + 1) + l900 + others.subList(l800End + 1, others.size)
    }

    fun includedChannels(channels: List<SurveyChannel>): List<SurveyChannel> =
        channels.filter { it.included }

    fun includedCount(channels: List<SurveyChannel>, band: CellularBand): Int =
        channels.count { it.band == band && it.included }

    fun validationError(channel: SurveyChannel, config: AnalyzerConfig?): String? {
        if (!channel.included) return null
        val tune = channel.tune()
            ?: return "${channel.name} needs a downlink ${channel.band.channelNumberLabel} in ${channel.band.label} and a span greater than 0 MHz."
        if (config == null) return null
        if (tune.startMhz < config.minMhz || tune.stopMhz > config.maxMhz) {
            return "${channel.name} is outside the analyzer range %.3f–%.3f MHz.".format(config.minMhz, config.maxMhz)
        }
        if (tune.spanMhz > config.maxSpanMhz) {
            return "${channel.name} span is wider than the analyzer maximum of %.3f MHz.".format(config.maxSpanMhz)
        }
        return null
    }

    fun encode(channels: List<SurveyChannel>): String =
        channels.joinToString("\n") { channel ->
            listOf(
                channel.id,
                channel.band.label,
                channel.name.replace('\t', ' ').replace('\n', ' '),
                channel.earfcnText,
                channel.operator.label,
                channel.spanMhzText,
                if (channel.included) "1" else "0",
            ).joinToString("\t")
        }

    fun decode(saved: String?): List<SurveyChannel>? {
        if (saved.isNullOrBlank()) return null
        val channels = saved.lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 7) return@mapNotNull null
            val band = CellularBand.fromLabel(parts[1]) ?: return@mapNotNull null
            val operator = CellularOperator.entries.firstOrNull { it.label == parts[4] } ?: return@mapNotNull null
            SurveyChannel(
                id = parts[0],
                band = band,
                name = parts[2],
                earfcnText = parts[3],
                operator = operator,
                spanMhzText = parts[5],
                included = parts[6] == "1",
            )
        }.toList()
        return channels.ifEmpty { null }
    }
}

private fun gsm900DownlinkMhz(arfcn: Int): Double? = when (arfcn) {
    0 -> 935.0
    in 1..124 -> 935.0 + 0.2 * arfcn
    in 975..1023 -> 935.0 + 0.2 * (arfcn - 1024)
    else -> null
}
