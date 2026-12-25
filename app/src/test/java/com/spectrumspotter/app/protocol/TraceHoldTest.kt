package com.spectrumspotter.app.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertNull(TraceHold.averageDbm(cleared.minHold))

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
        assertNull(TraceHold.averageDbm(cleared.maxHold))

        val restarted = TraceHold.update(
            cleared,
            sweep(startMhz = 800.0, stepMhz = 0.5, amplitudes = floatArrayOf(-75f, -60f, -88f)),
        )
        assertArrayEquals(floatArrayOf(-90f, -95f, -88f), restarted.minHold!!, 0.01f)
        assertArrayEquals(floatArrayOf(-75f, -60f, -88f), restarted.maxHold!!, 0.01f)
    }

    @Test
    fun holdAverageUsesEveryBinInLinearPower() {
        val amplitudes = FloatArray(11) { index ->
            if (index == 0 || index == 10) -30f else -80f
        }
        val held = TraceHold.update(
            null,
            sweep(startMhz = 801.0, stepMhz = 1.0, amplitudes = amplitudes),
        )
        val occupiedAverage = sweep(startMhz = 801.0, stepMhz = 1.0, amplitudes = amplitudes).averagePowerDbm()
        var milliwatts = 0.0
        for (dbm in amplitudes) {
            milliwatts += Math.pow(10.0, dbm / 10.0)
        }
        val expected = (10.0 * kotlin.math.log10(milliwatts / amplitudes.size)).toFloat()
        val minAverage = TraceHold.averageDbm(held.minHold)
        val maxAverage = TraceHold.averageDbm(held.maxHold)
        assertNotNull(minAverage)
        assertNotNull(maxAverage)
        assertEquals(expected, minAverage!!, 0.01f)
        assertEquals(expected, maxAverage!!, 0.01f)
        assertEquals(-80f, occupiedAverage, 0.05f)
        assertTrue(minAverage > occupiedAverage + 1f)
    }

    @Test
    fun rollingMeanUsesEveryBinOfTheLatestSweep() {
        val firstAmplitudes = FloatArray(11) { index ->
            if (index == 0 || index == 10) -30f else -80f
        }
        val first = sweep(startMhz = 801.0, stepMhz = 1.0, amplitudes = firstAmplitudes)
        val firstMean = TraceHold.averageDbm(first.amplitudesDbm)
        val occupiedAverage = first.averagePowerDbm()
        var milliwatts = 0.0
        for (dbm in firstAmplitudes) {
            milliwatts += Math.pow(10.0, dbm / 10.0)
        }
        val expectedFirst = (10.0 * kotlin.math.log10(milliwatts / firstAmplitudes.size)).toFloat()
        assertNotNull(firstMean)
        assertEquals(expectedFirst, firstMean!!, 0.01f)
        assertEquals(-80f, occupiedAverage, 0.05f)
        assertTrue(firstMean > occupiedAverage + 1f)

        val second = sweep(
            startMhz = 801.0,
            stepMhz = 1.0,
            amplitudes = FloatArray(11) { -90f },
        )
        val secondMean = TraceHold.averageDbm(second.amplitudesDbm)
        assertEquals(-90f, secondMean!!, 0.01f)
        assertTrue(kotlin.math.abs(secondMean - firstMean) > 1f)
        assertNull(TraceHold.averageDbm(null))
        assertNull(TraceHold.averageDbm(FloatArray(0)))
    }

    @Test
    fun clearedHoldHasNoAverageUntilTheNextSweep() {
        assertNull(TraceHold.averageDbm(null))
        val held = TraceHold.update(
            null,
            sweep(startMhz = 811.0, stepMhz = 1.0, amplitudes = FloatArray(11) { -80f }),
        )
        assertEquals(-80f, TraceHold.averageDbm(held.minHold)!!, 0.01f)
        val cleared = TraceHold.clearMinHold(held)
        assertNull(TraceHold.averageDbm(cleared?.minHold))
        assertEquals(-80f, TraceHold.averageDbm(cleared?.maxHold)!!, 0.01f)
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
