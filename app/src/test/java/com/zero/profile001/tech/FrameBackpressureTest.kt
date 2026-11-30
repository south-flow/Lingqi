package com.zero.profile001.tech

import org.junit.Assert.*
import org.junit.Test

class FrameBackpressureTest {
    @Test fun slowInferenceCannotBuildAFrameBacklog() {
        val gate = FrameBackpressure()
        assertTrue(gate.acquire(1, 100))
        repeat(1000) { assertFalse(gate.acquire(it + 2L, 1000)) }
        gate.acknowledge(999)
        assertTrue(gate.busy())
        gate.acknowledge(1)
        assertTrue(gate.acquire(2, 2000))
    }
    @Test fun expiredFrameRequiresRestartInsteadOfFloodingServer() {
        val gate = FrameBackpressure()
        gate.acquire(1, 100)
        assertFalse(gate.expired(1000))
        assertTrue(gate.expired(120101))
        assertFalse(gate.acquire(2, 120102))
        gate.reset()
        assertTrue(gate.acquire(2, 120103))
    }
}
