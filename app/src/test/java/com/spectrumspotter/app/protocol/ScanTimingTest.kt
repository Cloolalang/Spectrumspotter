package com.spectrumspotter.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScanTimingTest {
    @Test
    fun acceptsTheBaselineAndRejectsOutOfRangeValues() {
        assertEquals(1.0, ScanTiming.parseSeconds("1.0")!!, 0.0)
        assertEquals(2.5, ScanTiming.parseSeconds(" 2.5 ")!!, 0.0)
        assertNull(ScanTiming.parseSeconds("0.4"))
        assertNull(ScanTiming.parseSeconds("31"))
        assertNull(ScanTiming.parseSeconds("fast"))
    }

    @Test
    fun waitsOnlyForTheUnusedPartOfTheChannelTime() {
        assertEquals(400L, ScanTiming.remainingMs(1_000L, 1_600L, 1.0))
        assertEquals(0L, ScanTiming.remainingMs(1_000L, 2_200L, 1.0))
    }
}
