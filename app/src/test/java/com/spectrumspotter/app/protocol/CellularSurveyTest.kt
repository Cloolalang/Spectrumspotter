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

    @Test
    fun convertsTheUkDownlinkDefaults() {
        assertEquals(2132.3, CellularBand.L2100.downlinkMhz(223)!!, 0.001)
        assertEquals(2144.7, CellularBand.L2100.downlinkMhz(347)!!, 0.001)
        assertEquals(2117.6, CellularBand.L2100.downlinkMhz(76)!!, 0.001)
        assertEquals(2159.7, CellularBand.L2100.downlinkMhz(497)!!, 0.001)
        assertEquals(1807.6, CellularBand.L1800.downlinkMhz(1226)!!, 0.001)
        assertEquals(1846.7, CellularBand.L1800.downlinkMhz(1617)!!, 0.001)
        assertEquals(1866.5, CellularBand.L1800.downlinkMhz(1815)!!, 0.001)
        assertEquals(1821.3, CellularBand.L1800.downlinkMhz(1363)!!, 0.001)
        assertEquals(2630.0, CellularBand.L2600.downlinkMhz(2850)!!, 0.001)
        assertEquals(2680.0, CellularBand.L2600.downlinkMhz(3350)!!, 0.001)
        assertEquals(2662.9, CellularBand.L2600.downlinkMhz(3179)!!, 0.001)
        assertEquals(2360.0, CellularBand.L2300.downlinkMhz(39250)!!, 0.001)
        assertEquals(2379.8, CellularBand.L2300.downlinkMhz(39448)!!, 0.001)
        assertEquals(930.1, CellularBand.L900.downlinkMhz(3501)!!, 0.001)
        assertEquals(952.5, CellularBand.L900.downlinkMhz(3725)!!, 0.001)
    }

    @Test
    fun addsMissingUkDefaultsWithoutDuplicatingASavedEarfcn() {
        val saved = listOf(
            CellularSurvey.defaultChannels().first(),
            SurveyChannel("custom-223", CellularBand.L2100, "Site L2100", "223", CellularOperator.VF, "10"),
        )
        val merged = CellularSurvey.withMissingDefaults(saved)
        assertEquals(saved, merged.take(2))
        assertEquals(1, merged.count { it.band == CellularBand.L2100 && it.earfcnText == "223" })
        assertEquals(CellularSurvey.defaultChannels().size, merged.size)
        assertEquals("39448", merged.last().earfcnText)
    }

    @Test
    fun placesL900ImmediatelyAfterL800() {
        val saved = listOf(
            SurveyChannel("l800-6300", CellularBand.L800, "Vodafone L800", "6300", CellularOperator.VF, "10"),
            SurveyChannel("l2100-223", CellularBand.L2100, "Vodafone L2100", "223", CellularOperator.VF, "10"),
            SurveyChannel("l900-3501", CellularBand.L900, "Vodafone L900", "3501", CellularOperator.VF, "10"),
            SurveyChannel("l900-3725", CellularBand.L900, "VMO2 L900", "3725", CellularOperator.VMO2, "10"),
            SurveyChannel("l1800-1617", CellularBand.L1800, "EE L1800 1617", "1617", CellularOperator.EE, "20"),
        )
        val ordered = CellularSurvey.withL900AfterL800(saved)
        assertEquals(listOf("6300", "3501", "3725", "223", "1617"), ordered.map { it.earfcnText })
    }
}
