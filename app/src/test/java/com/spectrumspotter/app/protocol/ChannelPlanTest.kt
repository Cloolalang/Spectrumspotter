package com.spectrumspotter.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelPlanTest {
    @Test
    fun centerAndSpanBecomeStartAndStop() {
        val tune = ChannelPlan.parse(ScanChannel(1, "868.3", "10"))
        requireNotNull(tune)
        assertEquals(863.3, tune.startMhz, 0.0001)
        assertEquals(873.3, tune.stopMhz, 0.0001)
    }

    @Test
    fun rejectsMissingOrZeroSpan() {
        assertNull(ChannelPlan.parse(ScanChannel(2, "433.92", "")))
        assertNull(ChannelPlan.parse(ScanChannel(2, "433.92", "0")))
    }

    @Test
    fun rejectsChannelOutsideAnalyzerRange() {
        val config = AnalyzerConfig(
            startMhz = 240.0,
            stepMhz = 1.0,
            amplitudeTopDbm = -10,
            amplitudeBottomDbm = -110,
            sweepPoints = 112,
            expansionActive = false,
            currentMode = 0,
            minMhz = 240.0,
            maxMhz = 960.0,
            maxSpanMhz = 720.0,
        )
        val error = ChannelPlan.validationError(ScanChannel(4, "100", "20"), config)
        assertTrue(error!!.contains("outside the analyzer range"))
    }

    @Test
    fun defaultPlanHasTenChannels() {
        assertEquals(10, ChannelPlan.defaultChannels().size)
        assertEquals(1, ChannelPlan.defaultChannels().first().number)
        assertEquals("806.00", ChannelPlan.defaultChannels().first().centerMhzText)
        assertEquals("10", ChannelPlan.defaultChannels().first().spanMhzText)
        assertEquals("816.00", ChannelPlan.defaultChannels()[1].centerMhzText)
        assertEquals("10", ChannelPlan.defaultChannels()[1].spanMhzText)
        assertEquals(10, ChannelPlan.defaultChannels().last().number)
        assertTrue(ChannelPlan.defaultChannels().all { it.included })
    }

    @Test
    fun excludedChannelIsSkippedByValidation() {
        val excluded = ScanChannel(3, "", "", included = false)
        assertNull(ChannelPlan.validationError(excluded, null))
        assertEquals(listOf(1), ChannelPlan.includedChannels(listOf(ScanChannel(1, "260", "20"), excluded)).map { it.number })
    }
}
