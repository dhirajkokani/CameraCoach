package com.personal.cameracoach.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraModelsTest {

    @Test
    fun flashCyclesOffOnAutoOff() {
        assertEquals(FlashOption.ON, FlashOption.OFF.next())
        assertEquals(FlashOption.AUTO, FlashOption.ON.next())
        assertEquals(FlashOption.OFF, FlashOption.AUTO.next())
    }

    @Test
    fun exposureSupportAndEvCalculation() {
        val unsupported = CameraUiState()
        assertFalse(unsupported.supportsExposureCompensation)

        val supported = CameraUiState(
            exposureMinIndex = -6,
            exposureMaxIndex = 6,
            exposureStepEv = 0.5f,
            exposureIndex = 3
        )
        assertTrue(supported.supportsExposureCompensation)
        assertEquals(1.5f, supported.exposureEv, 0.001f)
    }
}
