package com.spectrumspotter.app.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class TraceHoldTest {
    @Test
    fun firstSweepStartsBothHoldsFromThatSweep() {
        val sweep = sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-90f, -80f, -85f))
        val held = TraceHold.update(null, sweep)
        assertArrayEquals(floatArrayOf(-90f, -80f, -85f), held.minHold, 0.01f)
        assertArrayEquals(floatArrayOf(-90f, -80f, -85f), held.maxHold, 0.01f)
        assertEquals(800.0, held.startMhz, 0.0)
        assertEquals(0.5, held.stepMhz, 0.0)
    }

    @Test
    fun laterSweepKeepsTheLowestAndHighestBin() {
        val first = TraceHold.update(
            null,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-90f, -80f, -85f)),
        )
        val held = TraceHold.update(
            first,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-70f, -95f, -85f)),
        )
        assertArrayEquals(floatArrayOf(-90f, -95f, -85f), held.minHold, 0.01f)
        assertArrayEquals(floatArrayOf(-70f, -80f, -85f), held.maxHold, 0.01f)
    }

    @Test
    fun startFrequencyChangeRestartsBothHolds() {
        val first = TraceHold.update(
            null,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-90f, -80f)),
        )
        val held = TraceHold.update(
            first,
            sweep(startMhz = 1800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-60f, -65f)),
        )
        assertArrayEquals(floatArrayOf(-60f, -65f), held.minHold, 0.01f)
        assertArrayEquals(floatArrayOf(-60f, -65f), held.maxHold, 0.01f)
        assertEquals(1800.0, held.startMhz, 0.0)
    }

    @Test
    fun stepChangeRestartsBothHoldsEvenWhenBinCountStaysTheSame() {
        val first = TraceHold.update(
            null,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-90f, -80f)),
        )
        val held = TraceHold.update(
            first,
            sweep(startMhz = 800.0, stepMhz = 1.0, amplitudes = floatArrayOf(-70f, -75f)),
        )
        assertArrayEquals(floatArrayOf(-70f, -75f), held.minHold, 0.01f)
        assertArrayEquals(floatArrayOf(-70f, -75f), held.maxHold, 0.01f)
        assertEquals(1.0, held.stepMhz, 0.0)
    }

    @Test
    fun binCountChangeRestartsBothHolds() {
        val first = TraceHold.update(
            null,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-90f, -80f)),
        )
        val held = TraceHold.update(
            first,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-60f, -61f, -62f)),
        )
        assertArrayEquals(floatArrayOf(-60f, -61f, -62f), held.minHold, 0.01f)
        assertArrayEquals(floatArrayOf(-60f, -61f, -62f), held.maxHold, 0.01f)
    }

    private fun sweep(startMhz: Double, stepMhz: Double, amplitudes: FloatArray): SweepTrace {
        return SweepTrace(
            startMhz = startMhz,
            stepMhz = stepMhz,
            amplitudesDbm = amplitudes,
            capturedAtMillis = 1L,
        )
    }
}
