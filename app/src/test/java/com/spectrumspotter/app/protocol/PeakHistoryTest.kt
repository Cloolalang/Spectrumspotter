package com.spectrumspotter.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class PeakHistoryTest {
    @Test
    fun dropsSamplesOlderThanTheRollingWindow() {
        val first = PeakSample("l800-6300", -80f, 1_000L, -90f)
        val latest = PeakSample("l800-6300", -70f, 1_000L + PeakHistory.WINDOW_MS + 1, -85f)
        val history = PeakHistory.append(PeakHistory.append(emptyList(), first), latest)
        assertEquals(listOf(latest), history)
    }

    @Test
    fun keepsTheNewestSampleForEachChannel() {
        val history = PeakHistory.append(
            listOf(PeakSample("l800-6300", -60f, 5_000L, -70f)),
            PeakSample("l800-6400", -55f, 6_000L, -65f),
        )
        assertEquals(listOf("l800-6300", "l800-6400"), history.map { it.channelId })
    }
}
