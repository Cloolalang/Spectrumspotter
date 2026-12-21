package com.spectrumspotter.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class PeakHistoryTest {
    @Test
    fun dropsSamplesOlderThanTheRollingWindow() {
        val first = PeakSample(1, -80f, 1_000L)
        val latest = PeakSample(1, -70f, 1_000L + PeakHistory.WINDOW_MS + 1)
        val history = PeakHistory.append(PeakHistory.append(emptyList(), first), latest)
        assertEquals(listOf(latest), history)
    }

    @Test
    fun keepsTheNewestSampleForEachChannel() {
        val history = PeakHistory.append(
            listOf(PeakSample(1, -60f, 5_000L)),
            PeakSample(2, -55f, 6_000L),
        )
        assertEquals(listOf(1, 2), history.map { it.channelNumber })
    }
}
