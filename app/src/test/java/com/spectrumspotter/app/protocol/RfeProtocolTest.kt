package com.spectrumspotter.app.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RfeProtocolTest {
    @Test
    fun requestConfigIsFramedWithBinaryLength() {
        val command = RfeCommands.requestConfig()
        assertArrayEquals(byteArrayOf('#'.code.toByte(), 4, 'C'.code.toByte(), '0'.code.toByte()), command)
    }

    @Test
    fun analyzerConfigUsesSevenDigitKhzAndFourDigitDbm() {
        val command = RfeCommands.analyzerConfig(240.0, 960.0, -10, -110)
        val payload = command.copyOfRange(2, command.size).toString(Charsets.US_ASCII)
        assertEquals("C2-F:0240000,0960000,-010,-110", payload)
        assertEquals(command.size, command[1].toInt() and 0xFF)
    }

    @Test
    fun parserReadsConfigAndSweepFromSplitUsbChunks() {
        val parser = RfeParser()
        val config = "#C2-F:0240000,6428571,-010,-110,0112,0,000,0240000,0960000,0720000,00300,+000,000\r\n"
        val samples = ByteArray(112) { index -> (160 + (index % 20)).toByte() }
        val sweep = byteArrayOf('$'.code.toByte(), 'S'.code.toByte(), 112) + samples + byteArrayOf('\r'.code.toByte(), '\n'.code.toByte())

        val first = parser.append(config.substring(0, 20).toByteArray(Charsets.US_ASCII))
        assertTrue(first.isEmpty())
        val second = parser.append(config.substring(20).toByteArray(Charsets.US_ASCII) + sweep.copyOfRange(0, 10))
        assertEquals(1, second.size)
        val parsedConfig = (second[0] as RfeMessage.Config).config
        assertEquals(240.0, parsedConfig.startMhz, 0.001)
        assertEquals(112, parsedConfig.sweepPoints)

        val third = parser.append(sweep.copyOfRange(10, sweep.size))
        val parsedSweep = (third.single() as RfeMessage.Sweep).samples
        assertArrayEquals(samples, parsedSweep)
        assertEquals(-80.0f, amplitudeByteToDbm(160.toByte()), 0.01f)
    }
}
