package com.spectrumspotter.app.protocol

object RfeCommands {
    fun encode(payload: String): ByteArray = encode(payload.toByteArray(Charsets.US_ASCII))

    fun encode(payload: ByteArray): ByteArray {
        val size = payload.size + 2
        require(size <= 64) { "RF Explorer commands are limited to 64 bytes" }
        return byteArrayOf('#'.code.toByte(), size.toByte()) + payload
    }

    fun requestConfig(): ByteArray = encode("C0")

    fun hold(): ByteArray = encode("CH")

    fun requestSerial(): ByteArray = encode("Cn")

    const val MEASUREMENT_TOP_DBM = -30
    const val MEASUREMENT_BOTTOM_DBM = -110

    fun analyzerConfig(
        startMhz: Double,
        stopMhz: Double,
        topDbm: Int = MEASUREMENT_TOP_DBM,
        bottomDbm: Int = MEASUREMENT_BOTTOM_DBM,
    ): ByteArray {
        val startKhz = (startMhz * 1000.0).toInt()
        val stopKhz = (stopMhz * 1000.0).toInt()
        val payload = "C2-F:%07d,%07d,%s,%s".format(
            startKhz,
            stopKhz,
            formatDbm(topDbm),
            formatDbm(bottomDbm),
        )
        return encode(payload)
    }

    private fun formatDbm(value: Int): String {
        return if (value < 0) {
            "-%03d".format(-value)
        } else {
            "%04d".format(value)
        }
    }
}
