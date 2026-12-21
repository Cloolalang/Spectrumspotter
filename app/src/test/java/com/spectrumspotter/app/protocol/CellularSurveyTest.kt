package com.spectrumspotter.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CellularSurveyTest {
    @Test
    fun convertsBand20DownlinkEarfcnToMhz() {
        assertEquals(793.5, CellularBand.L800.downlinkMhz(6175)!!, 0.001)
        assertEquals(798.5, CellularBand.L800.downlinkMhz(6225)!!, 0.001)
        assertEquals(806.0, CellularBand.L800.downlinkMhz(6300)!!, 0.001)
        assertEquals(816.0, CellularBand.L800.downlinkMhz(6400)!!, 0.001)
    }

    @Test
    fun rejectsAnUplinkEarfcnForTheDownlinkBand() {
        assertNull(CellularBand.L800.downlinkMhz(24150))
    }

    @Test
    fun convertsGsmDownlinkArfcnToMhz() {
        assertEquals(935.2, CellularBand.G900.downlinkMhz(1)!!, 0.001)
        assertEquals(1805.2, CellularBand.G1800.downlinkMhz(512)!!, 0.001)
    }

    @Test
    fun roundTripsSavedChannels() {
        val saved = CellularSurvey.encode(CellularSurvey.defaultChannels())
        val loaded = CellularSurvey.decode(saved)
        assertEquals(CellularSurvey.defaultChannels().map { it.earfcnText }, loaded!!.map { it.earfcnText })
        assertEquals("Vodafone L800", loaded[2].name)
    }
}
