package com.aritxonly.myhypermodifier

import org.junit.Assert.assertEquals
import org.junit.Test

class BackdropCaptureCadenceTest {
    @Test fun samplingTracksTheDisplayInsteadOfAFixedSixtyFourMillisecondDelay() {
        assertEquals(16L, BackdropCaptureCadence.intervalMs(60f))
        assertEquals(8L, BackdropCaptureCadence.intervalMs(120f))
    }

    @Test fun unsupportedRatesHaveSafeDefaultsAndCaps() {
        assertEquals(16L, BackdropCaptureCadence.intervalMs(Float.NaN))
        assertEquals(16L, BackdropCaptureCadence.intervalMs(0f))
        assertEquals(8L, BackdropCaptureCadence.intervalMs(144f))
    }

    @Test fun unknownSettingsFallBackToFollowingTheDisplay() {
        assertEquals(-1, BackdropCaptureCadence.normalize(0))
        assertEquals(-1, BackdropCaptureCadence.normalize(144))
        assertEquals(-1, BackdropCaptureCadence.normalize(-2))
        for (rate in listOf(-1, 15, 30, 60, 90, 120)) {
            assertEquals(rate, BackdropCaptureCadence.normalize(rate))
        }
    }

    @Test fun explicitRatesOverrideAdapterAndPixelCopyMinimums() {
        for ((rate, expected) in mapOf(15 to 66L, 30 to 33L, 60 to 16L, 90 to 11L, 120 to 8L, -1 to 8L)) {
            assertEquals(expected, BackdropCaptureCadence.captureIntervalMs(rate, 120f))
        }
        assertEquals(16L, BackdropCaptureCadence.captureIntervalMs(120, 60f))
        assertEquals(11L, BackdropCaptureCadence.captureIntervalMs(-1, 90f))
        assertEquals(8L, BackdropCaptureCadence.captureIntervalMs(-1, 144f))
        assertEquals(16L, BackdropCaptureCadence.captureIntervalMs(-1, Float.NaN))
    }

    @Test fun videoWaitAccountsForCaptureTimeAndNextVsync() {
        assertEquals(0L, BackdropCaptureCadence.surfaceDelayMs(-1, 120f, 2L))
        assertEquals(0L, BackdropCaptureCadence.surfaceDelayMs(90, 60f, 2L))
        assertEquals(28L, BackdropCaptureCadence.surfaceDelayMs(30, 120f, 5L))
        assertEquals(0L, BackdropCaptureCadence.surfaceDelayMs(60, 120f, 20L))
        assertEquals(16L, BackdropCaptureCadence.surfaceDelayMs(60, 120f, 0L))
    }
}
