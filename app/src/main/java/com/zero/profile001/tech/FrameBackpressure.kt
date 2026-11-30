package com.zero.profile001.tech

/** One frame in flight: slow inference must not become an unbounded video backlog. */
internal class FrameBackpressure {
    private var pendingId: Long? = null
    private var sentAt: Long = 0

    @Synchronized fun busy(): Boolean = pendingId != null
    @Synchronized fun acquire(id: Long, now: Long): Boolean {
        if (pendingId != null) return false
        pendingId = id
        sentAt = now
        return true
    }
    @Synchronized fun acknowledge(id: Long) {
        if (pendingId == id) pendingId = null
    }
    @Synchronized fun expired(now: Long): Boolean = pendingId != null && now - sentAt > 120_000
    @Synchronized fun reset() { pendingId = null }
}
