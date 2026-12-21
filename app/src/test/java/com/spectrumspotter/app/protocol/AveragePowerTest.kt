package com.spectrumspotter.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AveragePowerTest {
    @Test
    fun averagesOnlyTheOccupiedLteBandwidth() {
        val amplitudes = FloatArray(11) { index ->
            if (index == 0 || index == 10) -30f else -80f
        }
        val sweep = SweepTrace(
            startMhz = 801.0,
            stepMhz = 1.0,
            amplitudesDbm = amplitudes,
        )
        assertEquals(9.0, (sweep.stopMhz - sweep.startMhz) * SweepTrace.LTE_OCCUPIED_FRACTION, 0.001)
        assertEquals(-80f, sweep.averagePowerDbm(), 0.05f)
        assertTrue(sweep.averagePowerDbm() < -70f)
    }

    @Test
    fun keepsAFlatOccupiedSweepAtTheSameLevel() {
        val sweep = SweepTrace(
            startMhz = 811.0,
            stepMhz = 1.0,
            amplitudesDbm = FloatArray(11) { -80f },
        )
        assertEquals(-80f, sweep.averagePowerDbm(), 0.01f)
    }
}
