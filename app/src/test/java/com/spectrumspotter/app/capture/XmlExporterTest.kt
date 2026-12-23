package com.spectrumspotter.app.capture

import com.spectrumspotter.app.protocol.SweepTrace
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XmlExporterTest {
    @Test
    fun namesTheXmlFileWithATimestamp() {
        val name = XmlExporter.fileName(Date(0))
        assertTrue(name.startsWith("spectrumspotter-"))
        assertTrue(name.endsWith(".xml"))
    }

    @Test
    fun writesSweepSamplesAsXml() {
        val sweep = SweepTrace(
            startMhz = 806.0,
            stepMhz = 0.1,
            amplitudesDbm = floatArrayOf(-90.5f, -80.0f),
            capturedAtMillis = 0L,
            channelNumber = 1,
        )
        val xml = XmlExporter.toXml(listOf(sweep))
        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"))
        assertTrue(xml.contains("<SpectrumSpotter sweepCount=\"1\">"))
        assertTrue(xml.contains("channel=\"1\""))
        assertTrue(xml.contains("frequencyMhz=\"806.000000\""))
        assertTrue(xml.contains("amplitudeDbm=\"-90.5\""))
        assertTrue(xml.contains("frequencyMhz=\"806.100000\""))
        assertTrue(xml.contains("</SpectrumSpotter>"))
    }

    @Test
    fun downloadsFolderIsSpectrumSpotterUnderDownloads() {
        assertEquals("SpectrumSpotter", DownloadsStore.FOLDER_NAME)
        assertEquals("Downloads/SpectrumSpotter", DownloadsStore.USER_FACING_PATH)
    }
}
