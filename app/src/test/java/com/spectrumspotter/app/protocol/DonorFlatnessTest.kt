package com.spectrumspotter.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DonorFlatnessTest {
    @Test
    fun measuresNotchDepthAcrossTheOccupiedCarrier() {
        val amplitudes = FloatArray(21) { index -> if (index in 8..12) -72f else -60f }
        val capture = DonorFlatness.fromSweeps(
            sweeps = listOf(amplitudes),
            startMhz = 801.0,
            stepMhz = 0.5,
            channelId = "l800-6300",
            channelName = "Vodafone L800",
            label = "bearing 20",
        )
        assertNotNull(capture)
        assertEquals(12f, capture!!.flatnessDb, 0.05f)
        assertEquals(-60f, capture.levelDbm, 0.05f)
        assertEquals(1, capture.sweepCount)
        assertEquals("bearing 20", capture.label)
    }

    @Test
    fun averagesSweepsInLinearPowerBeforeSmoothing() {
        val low = FloatArray(11) { -70f }
        val high = FloatArray(11) { -60f }
        val capture = DonorFlatness.fromSweeps(
            sweeps = listOf(low, high),
            startMhz = 806.0,
            stepMhz = 1.0,
            channelId = "ch",
            channelName = "Test",
            label = "",
        )
        val expected = (10.0 * kotlin.math.log10((1e-7 + 1e-6) / 2.0)).toFloat()
        assertEquals(expected, capture!!.levelDbm, 0.05f)
        assertEquals(0f, capture.flatnessDb, 0.05f)
    }

    @Test
    fun smoothingReducesASinglePointSpike() {
        val amplitudes = FloatArray(21) { -70f }
        amplitudes[10] = -40f
        val capture = DonorFlatness.fromSweeps(
            sweeps = listOf(amplitudes),
            startMhz = 1800.0,
            stepMhz = 0.1,
            channelId = "ch",
            channelName = "Test",
            label = "",
        )
        assertTrue(capture!!.flatnessDb < 30f)
        assertTrue(capture.flatnessDb > 3f)
    }

    @Test
    fun comparesAFlatterStrongerPosition() {
        val notched = FloatArray(21) { index -> if (index in 8..12) -72f else -60f }
        val flat = FloatArray(21) { -58f }
        val first = capture(notched, "l800-6300")
        val second = capture(flat, "l800-6300")
        assertEquals(-12f, second.flatnessDb - first.flatnessDb, 0.05f)
        assertEquals(2f, second.levelDbm - first.levelDbm, 0.05f)
        assertEquals(
            "B is flatter by 12.0 dB, and B is stronger by 2.0 dB.",
            DonorFlatness.comparisonText(first, second),
        )
        assertNotNull(DonorFlatness.deltaDbm(first, second))
    }

    @Test
    fun refusesADeltaWhenTheChannelsDiffer() {
        val shape = FloatArray(21) { -60f }
        val first = capture(shape, "a")
        val second = first.copy(channelId = "other", channelName = "Other")
        assertNull(DonorFlatness.deltaDbm(first, second))
        assertTrue(DonorFlatness.comparisonText(first, second).contains("different channels"))
    }

    @Test
    fun rippleBelowSixDbIsOkAndSixDbOrMoreIsPoor() {
        assertEquals("OK", DonorFlatness.verdict(0f))
        assertEquals("OK", DonorFlatness.verdict(5.9f))
        assertEquals("Poor", DonorFlatness.verdict(6f))
        assertEquals("Poor", DonorFlatness.verdict(12f))
        assertEquals("5.9 dB", DonorFlatness.flatnessText(5.9f))
        assertEquals("6.0 dB", DonorFlatness.flatnessText(6f))
    }

    @Test
    fun dwellAcceptsTheAntennaRange() {
        assertEquals(8.0, DonorFlatness.parseDwell("8")!!, 0.001)
        assertNull(DonorFlatness.parseDwell("1"))
        assertNull(DonorFlatness.parseDwell("31"))
    }

    @Test
    fun sweepCountAcceptsTheCaptureRange() {
        assertEquals(16, DonorFlatness.parseSweepCount("16"))
        assertEquals(1, DonorFlatness.parseSweepCount("1"))
        assertEquals(200, DonorFlatness.parseSweepCount("200"))
        assertNull(DonorFlatness.parseSweepCount("0"))
        assertNull(DonorFlatness.parseSweepCount("201"))
        assertNull(DonorFlatness.parseSweepCount("8.5"))
    }

    private fun capture(amplitudes: FloatArray, id: String): DonorCapture =
        DonorFlatness.fromSweeps(
            sweeps = listOf(amplitudes),
            startMhz = 801.0,
            stepMhz = 0.5,
            channelId = id,
            channelName = "Vodafone L800",
            label = "",
        )!!
}
