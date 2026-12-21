package com.spectrumspotter.app.protocol

class RfeParser {
    private val buffer = ArrayList<Byte>(4096)

    fun append(data: ByteArray): List<RfeMessage> {
        data.forEach { buffer.add(it) }
        val messages = mutableListOf<RfeMessage>()
        while (true) {
            val message = nextMessage() ?: break
            messages += message
        }
        if (buffer.size > 128 * 1024) {
            buffer.clear()
        }
        return messages
    }

    fun reset() {
        buffer.clear()
    }

    private fun nextMessage(): RfeMessage? {
        skipNoise()
        if (buffer.isEmpty()) return null
        return when (buffer[0].toInt().toChar()) {
            '#' -> parseHashMessage()
            '$' -> parseDollarMessage()
            else -> parseTextLine()
        }
    }

    private fun skipNoise() {
        while (buffer.isNotEmpty()) {
            val value = buffer[0].toInt() and 0xFF
            if (value == '\r'.code || value == '\n'.code) {
                buffer.removeAt(0)
            } else {
                break
            }
        }
    }

    private fun parseHashMessage(): RfeMessage? {
        val line = takeLine() ?: return null
        return parseConfig(line)
            ?: parseIdentity(line)
            ?: parseSerial(line)
            ?: RfeMessage.Text(line)
    }

    private fun parseDollarMessage(): RfeMessage? {
        if (buffer.size < 2) return null
        return when (buffer[1].toInt().toChar()) {
            'S' -> parseSweep(extended = false, large = false)
            's' -> parseSweep(extended = true, large = false)
            'z' -> parseSweep(extended = false, large = true)
            'D' -> parseScreenDump()
            else -> takeLine()?.let { RfeMessage.Text(it) }
        }
    }

    private fun parseSweep(extended: Boolean, large: Boolean): RfeMessage? {
        val headerSize = if (large) 4 else 3
        if (buffer.size < headerSize) return null
        val sampleCount = when {
            large -> ((buffer[2].toInt() and 0xFF) shl 8) or (buffer[3].toInt() and 0xFF)
            extended -> {
                val encoded = buffer[2].toInt() and 0xFF
                (if (encoded == 0) 256 else encoded) * 16
            }
            else -> buffer[2].toInt() and 0xFF
        }
        if (sampleCount <= 0 || sampleCount > 65536) {
            buffer.removeAt(0)
            return RfeMessage.Text("Dropped invalid sweep header")
        }
        val frameSize = headerSize + sampleCount + 2
        if (buffer.size < frameSize) return null
        if (!isEol(buffer[headerSize + sampleCount], buffer[headerSize + sampleCount + 1])) {
            buffer.removeAt(0)
            return RfeMessage.Text("Resynchronised after a damaged sweep frame")
        }
        val samples = ByteArray(sampleCount) { index -> buffer[headerSize + index] }
        repeat(frameSize) { buffer.removeAt(0) }
        return RfeMessage.Sweep(samples)
    }

    private fun parseScreenDump(): RfeMessage? {
        val payload = 128 * 8
        val frameSize = 2 + payload + 2
        if (buffer.size < frameSize) return null
        repeat(frameSize) { buffer.removeAt(0) }
        return RfeMessage.Text("LCD dump received")
    }

    private fun parseTextLine(): RfeMessage? {
        val line = takeLine() ?: return null
        return if (line.isBlank()) null else RfeMessage.Text(line)
    }

    private fun takeLine(): String? {
        val end = findEol() ?: return null
        val chars = CharArray(end)
        for (i in 0 until end) {
            chars[i] = (buffer[i].toInt() and 0xFF).toChar()
        }
        repeat(end + 2) { buffer.removeAt(0) }
        return String(chars)
    }

    private fun findEol(): Int? {
        for (i in 0 until buffer.size - 1) {
            if (isEol(buffer[i], buffer[i + 1])) return i
        }
        return null
    }

    private fun isEol(first: Byte, second: Byte): Boolean {
        val a = first.toInt() and 0xFF
        val b = second.toInt() and 0xFF
        return (a == '\r'.code && b == '\n'.code) || (a == '\n'.code && b == '\r'.code)
    }

    private fun parseConfig(line: String): RfeMessage.Config? {
        if (!line.startsWith("#C2-F:") && !line.startsWith("#C2-f:")) return null
        val fields = line.substring(6).split(',')
        if (fields.size < 10) return null
        return try {
            val startMhz = fields[0].trim().toInt() / 1000.0
            val stepMhz = fields[1].trim().toInt() / 1_000_000.0
            val top = fields[2].trim().toInt()
            val bottom = fields[3].trim().toInt()
            val points = fields[4].trim().toInt()
            val expansion = fields[5].trim() == "1"
            val mode = fields[6].trim().toInt()
            val minMhz = fields[7].trim().toInt() / 1000.0
            val maxMhz = fields[8].trim().toInt() / 1000.0
            val maxSpan = fields[9].trim().toInt() / 1000.0
            val rbw = fields.getOrNull(10)?.trim()?.toIntOrNull()
            val offset = fields.getOrNull(11)?.trim()?.toIntOrNull()
            RfeMessage.Config(
                AnalyzerConfig(
                    startMhz = startMhz,
                    stepMhz = stepMhz,
                    amplitudeTopDbm = top,
                    amplitudeBottomDbm = bottom,
                    sweepPoints = points,
                    expansionActive = expansion,
                    currentMode = mode,
                    minMhz = minMhz,
                    maxMhz = maxMhz,
                    maxSpanMhz = maxSpan,
                    rbwKhz = rbw,
                    amplitudeOffsetDb = offset,
                ),
            )
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun parseIdentity(line: String): RfeMessage.Identity? {
        if (!line.startsWith("#C2-M:")) return null
        val body = line.removePrefix("#C2-M:")
        val parts = body.split(',')
        if (parts.size < 3) return null
        return try {
            RfeMessage.Identity(
                DeviceIdentity(
                    mainModel = parts[0].trim().toInt(),
                    expansionModel = parts[1].trim().toInt(),
                    firmware = parts[2].trim().substringBefore(' '),
                ),
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseSerial(line: String): RfeMessage.SerialNumber? {
        if (!line.startsWith("#Sn") || line.length < 4) return null
        return RfeMessage.SerialNumber(line.removePrefix("#Sn").trim())
    }
}
