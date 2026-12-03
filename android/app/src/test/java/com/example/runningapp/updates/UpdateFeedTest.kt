package com.example.runningapp.updates

import org.junit.Assert.*
import org.junit.Test

class UpdateFeedTest {
    private val digest = "ab".repeat(32)
    private val feed = """{"packageName":"com.unopenedparachute.wayirun","versionCode":3,"versionName":"1.2.0","size":2048576,"sha256":"$digest"}"""

    @Test fun offersOnlyHigherVersionCodes() {
        assertEquals(3, parseUpdateFeed(feed, 2)?.versionCode)
        assertNull(parseUpdateFeed(feed, 3))
        assertNull(parseUpdateFeed(feed, 4))
    }

    @Test fun rejectsWrongPackageInvalidDigestUnsafeTagAndUnboundedSize() {
        for (invalid in listOf(feed.replace(PRODUCTION_PACKAGE, "com.example.runningapp.debug"),
            feed.replace(digest, "short"), feed.replace("1.2.0", "../release"), feed.replace("2048576", "200000000"))) {
            assertThrows(IllegalArgumentException::class.java) { parseUpdateFeed(invalid, 2) }
        }
    }
}
