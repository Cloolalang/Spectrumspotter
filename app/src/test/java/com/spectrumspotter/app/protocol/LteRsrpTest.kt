package com.spectrumspotter.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10

class LteRsrpTest {
    @Test
    fun convertsATenMegahertzCarrierFromOccupiedAveragePower() {
        val rssi = -80f
        val estimated = LteRsrp.estimatedDbm(rssi, 10.0)
        val expected = rssi - 10.0 * log10(12.0 * 50)
        assertEquals(expected.toFloat(), estimated!!, 0.05f)
        assertEquals(-107.8f, estimated, 0.1f)
        assertTrue(estimated < rssi)
    }

    @Test
    fun usesTheResourceBlockCountForEachStandardBandwidth() {
        assertEquals(25, LteRsrp.resourceBlocks(5.0))
        assertEquals(50, LteRsrp.resourceBlocks(10.0))
        assertEquals(75, LteRsrp.resourceBlocks(15.0))
        assertEquals(100, LteRsrp.resourceBlocks(20.0))
        assertEquals(24.8f, LteRsrp.bandwidthAdjustmentDb(5.0)!!, 0.1f)
        assertEquals(27.8f, LteRsrp.bandwidthAdjustmentDb(10.0)!!, 0.1f)
        assertEquals(29.5f, LteRsrp.bandwidthAdjustmentDb(15.0)!!, 0.1f)
        assertEquals(30.8f, LteRsrp.bandwidthAdjustmentDb(20.0)!!, 0.1f)
        assertEquals(24.8f, -70f - LteRsrp.estimatedDbm(-70f, 5.0)!!, 0.1f)
        assertEquals(27.8f, -70f - LteRsrp.estimatedDbm(-70f, 10.0)!!, 0.1f)
        assertEquals(29.5f, -70f - LteRsrp.estimatedDbm(-70f, 15.0)!!, 0.1f)
        assertEquals(30.8f, -70f - LteRsrp.estimatedDbm(-70f, 20.0)!!, 0.1f)
    }

    @Test
    fun skipsASpanThatIsNotAnLteChannelBandwidth() {
        assertNull(LteRsrp.resourceBlocks(1.0))
        assertNull(LteRsrp.estimatedDbm(-70f, 1.0))
    }
}
