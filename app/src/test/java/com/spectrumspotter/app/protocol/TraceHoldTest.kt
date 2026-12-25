package com.spectrumspotter.app.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TraceHoldTest {
    @Test
    fun firstSweepStartsBothHoldsFromThatSweep() {
        val sweep = sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-90f, -80f, -85f))
        val held = TraceHold.update(null, sweep)
        assertArrayEquals(floatArrayOf(-90f, -80f, -85f), held.minHold!!, 0.01f)
        assertArrayEquals(floatArrayOf(-90f, -80f, -85f), held.maxHold!!, 0.01f)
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
        assertArrayEquals(floatArrayOf(-90f, -95f, -85f), held.minHold!!, 0.01f)
        assertArrayEquals(floatArrayOf(-70f, -80f, -85f), held.maxHold!!, 0.01f)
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
        assertArrayEquals(floatArrayOf(-60f, -65f), held.minHold!!, 0.01f)
        assertArrayEquals(floatArrayOf(-60f, -65f), held.maxHold!!, 0.01f)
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
        assertArrayEquals(floatArrayOf(-70f, -75f), held.minHold!!, 0.01f)
        assertArrayEquals(floatArrayOf(-70f, -75f), held.maxHold!!, 0.01f)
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
        assertArrayEquals(floatArrayOf(-60f, -61f, -62f), held.minHold!!, 0.01f)
        assertArrayEquals(floatArrayOf(-60f, -61f, -62f), held.maxHold!!, 0.01f)
    }

    @Test
    fun clearingMinHoldLeavesMaxHoldAndRestartsMinOnTheNextSweep() {
        val first = TraceHold.update(
            null,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-90f, -80f, -85f)),
        )
        val accumulated = TraceHold.update(
            first,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-70f, -95f, -85f)),
        )
        val cleared = TraceHold.clearMinHold(accumulated)
        assertNotNull(cleared)
        assertNull(cleared!!.minHold)
        assertArrayEquals(floatArrayOf(-70f, -80f, -85f), cleared.maxHold!!, 0.01f)
        assertNull(TraceHold.averageDbm(cleared.minHold, cleared.startMhz, cleared.stepMhz))

        val restarted = TraceHold.update(
            cleared,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-75f, -60f, -88f)),
        )
        assertArrayEquals(floatArrayOf(-75f, -60f, -88f), restarted.minHold!!, 0.01f)
        assertArrayEquals(floatArrayOf(-70f, -60f, -85f), restarted.maxHold!!, 0.01f)
    }

    @Test
    fun clearingMaxHoldLeavesMinHoldAndRestartsMaxOnTheNextSweep() {
        val first = TraceHold.update(
            null,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-90f, -80f, -85f)),
        )
        val accumulated = TraceHold.update(
            first,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-70f, -95f, -85f)),
        )
        val cleared = TraceHold.clearMaxHold(accumulated)
        assertNotNull(cleared)
        assertNull(cleared!!.maxHold)
        assertArrayEquals(floatArrayOf(-90f, -95f, -85f), cleared.minHold!!, 0.01f)
        assertNull(TraceHold.averageDbm(cleared.maxHold, cleared.startMhz, cleared.stepMhz))

        val restarted = TraceHold.update(
            cleared,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-75f, -60f, -88f)),
        )
        assertArrayEquals(floatArrayOf(-90f, -95f, -88f), restarted.minHold!!, 0.01f)
        assertArrayEquals(floatArrayOf(-75f, -60f, -88f), restarted.maxHold!!, 0.01f)
    }

    @Test
    fun holdAverageMatchesTheExistingSpectrumPowerAverage() {
        val amplitudes = FloatArray(11) { index ->
            if (index == 0 || index == 10) -30f else -80f
        }
        val held = TraceHold.update(
            null,
            sweep(startMhz = 801.0, stepMhz = 1.0, amplitudes = amplitudes),
        )
        val expected = sweep(startMhz = 801.0, stepMhz = 1.0, amplitudes = amplitudes).averagePowerDbm()
        val minAverage = TraceHold.averageDbm(held.minHold, held.startMhz, held.stepMhz)
        val maxAverage = TraceHold.averageDbm(held.maxHold, held.startMhz, held.stepMhz)
        assertNotNull(minAverage)
        assertNotNull(maxAverage)
        assertEquals(expected, minAverage!!, 0.01f)
        assertEquals(expected, maxAverage!!, 0.01f)
        assertEquals(-80f, minAverage, 0.05f)
    }

    @Test
    fun clearedHoldHasNoAverageUntilTheNextSweep() {
        assertNull(TraceHold.averageDbm(null, 800.0, 0.5))
        val held = TraceHold.update(
            null,
            sweep(startMhz = 811.0, stepMhz = 1.0, amplitudes = FloatArray(11) { -80f }),
        )
        assertEquals(-80f, TraceHold.averageDbm(held.minHold, held.startMhz, held.stepMhz)!!, 0.01f)
        val cleared = TraceHold.clearMinHold(held)
        assertNull(TraceHold.averageDbm(cleared?.minHold, held.startMhz, held.stepMhz))
        assertEquals(-80f, TraceHold.averageDbm(cleared?.maxHold, held.startMhz, held.stepMhz)!!, 0.01f)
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
