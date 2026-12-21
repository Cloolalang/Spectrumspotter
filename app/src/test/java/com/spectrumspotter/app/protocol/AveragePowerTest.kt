package com.spectrumspotter.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class AveragePowerTest {
    @Test
    fun averagesLinearPowerThenConvertsBackToDbm() {
        val sweep = SweepTrace(
            startMhz = 801.0,
            stepMhz = 0.09,
            amplitudesDbm = floatArrayOf(-30f, -40f),
        )
        assertEquals(-32.6f, sweep.averagePowerDbm(), 0.05f)
    }

    @Test
    fun keepsAFlatSweepAtTheSameLevel() {
        val sweep = SweepTrace(
            startMhz = 811.0,
            stepMhz = 0.09,
            amplitudesDbm = floatArrayOf(-80f, -80f, -80f),
        )
        assertEquals(-80f, sweep.averagePowerDbm(), 0.01f)
    }
}
