package com.chatora.app

import org.junit.Assert.*
import org.junit.Test

class ChatoraUpdateStatusTest {
    @Test fun noReleaseIsNotTheSameAsUpToDate() {
        val missing = ChatoraUpdateStatus.hasPublishedChannel(404)
        val present = ChatoraUpdateStatus.hasPublishedChannel(200)
        assertFalse(missing)
        assertTrue(present)
        assertNotEquals(ChatoraUpdateStatus.noUpdateMessage(present), ChatoraUpdateStatus.noUpdateMessage(missing))
    }
    @Test fun stableTagsRequireAnExplicitMonotonicBuildNumber() {
        assertEquals(6L, ChatoraUpdateStatus.releaseCode("android-v1.0.1-6")!!)
        assertNull(ChatoraUpdateStatus.releaseCode("v1.0.1"))
        assertNull(ChatoraUpdateStatus.releaseCode("android-v1.0.1-0"))
        assertNull(ChatoraUpdateStatus.releaseCode("android-v1.0.1-0006"))
    }
    @Test fun upstreamFailureIsNotReportedAsNoUpdate() {
        assertThrows(IllegalStateException::class.java) { ChatoraUpdateStatus.hasPublishedChannel(403) }
        assertThrows(IllegalStateException::class.java) { ChatoraUpdateStatus.hasPublishedChannel(500) }
    }
}
