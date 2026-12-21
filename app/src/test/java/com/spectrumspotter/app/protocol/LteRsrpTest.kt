package com.spectrumspotter.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.log10

class LteRsrpTest {
    @Test
    fun convertsATenMegahertzCarrierFromMeanBinPower() {
        val mean = -80f
        val rbwKhz = 180
        val estimated = LteRsrp.estimatedDbm(mean, 10.0, rbwKhz)
        val rssi = mean + 10.0 * log10(9_000.0 / rbwKhz)
        val expected = rssi - 10.0 * log10(12.0 * 50)
        assertEquals(expected.toFloat(), estimated!!, 0.05f)
        assertEquals(-90.8f, estimated, 0.1f)
    }

    @Test
    fun usesTheResourceBlockCountForEachStandardBandwidth() {
        assertEquals(25, LteRsrp.resourceBlocks(5.0))
        assertEquals(50, LteRsrp.resourceBlocks(10.0))
        assertEquals(75, LteRsrp.resourceBlocks(15.0))
        assertEquals(100, LteRsrp.resourceBlocks(20.0))
        assertEquals(24.8f, adjustment(5.0), 0.1f)
        assertEquals(27.8f, adjustment(10.0), 0.1f)
        assertEquals(29.5f, adjustment(15.0), 0.1f)
        assertEquals(30.8f, adjustment(20.0), 0.1f)
    }

    @Test
    fun skipsASpanThatIsNotAnLteChannelBandwidth() {
        assertNull(LteRsrp.resourceBlocks(1.0))
        assertNull(LteRsrp.estimatedDbm(-70f, 1.0, 100))
        assertNull(LteRsrp.estimatedDbm(-70f, 10.0, 0))
    }

    private fun adjustment(spanMhz: Double): Float {
        val mean = -70f
        val withAdjustment = LteRsrp.estimatedDbm(mean, spanMhz, 1_000)!!
        val rssi = mean + 10.0 * log10(spanMhz * SweepTrace.LTE_OCCUPIED_FRACTION)
        return (rssi - withAdjustment).toFloat()
    }
}
