package com.zero.profile001.tech

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingAndReconstructionTest {
    private val stable = TrackingFrameResult(1, 0.9, 50.0, 50.0, 0.04, 0.0, false)

    @Test
    fun smallStableControlDoesNotKeepRelocalizing() {
        assertFalse(needsTrackingRelocalization(stable, 0.04))
        assertFalse(needsTrackingRelocalization(stable.copy(areaRatio = 0.02, relocalized = true), 0.04))
        assertTrue(needsTrackingRelocalization(stable.copy(areaRatio = 0.02), 0.04))
        assertTrue(needsTrackingRelocalization(stable.copy(areaRatio = 0.0), 0.04))
        assertTrue(needsTrackingRelocalization(stable.copy(driftPixels = 30.0), 0.04))
    }

    @Test
    fun noFramesMeansNoReconstructionRequest() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { throw AssertionError("An empty capture should never reach HTTP") }
            .build()
        assertNull(TechRouteService(client).runThreeDModelingPipeline(null, emptyList()))
    }
}
