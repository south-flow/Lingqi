package com.zero.profile001.feature.modeling3d

import org.junit.Assert.*
import org.junit.Test

class SupplementFramesTest {
    @Test fun preservesTargetFrameAndCoverageWhileMakingRoom() {
        val frames = List(180) { "frame-$it" }
        val retained = retainFramesForSupplement(frames)
        assertEquals(60, retained.size)
        assertEquals(frames.first(), retained.first())
        assertEquals(frames.last(), retained.last())
        assertEquals(60, retained.distinct().size)
        val merged = retained + List(120) { "new-$it" }
        assertEquals(180, merged.size)
        assertTrue(merged.contains("new-119"))
    }

    @Test fun smallCaptureIsCopiedWithoutDiscardingFrames() {
        val frames = mutableListOf("first", "second")
        val retained = retainFramesForSupplement(frames)
        frames.clear()
        assertEquals(listOf("first", "second"), retained)
        assertTrue(retainFramesForSupplement(emptyList()).isEmpty())
    }
}
