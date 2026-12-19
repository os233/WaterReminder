package com.example.waterreminder.data.remote

import org.junit.Assert.*
import org.junit.Test

class UpdateDownloadStateTest {
    private val expected = UpdateDownloadSession(1, "test", 15, "0.2.2", "a".repeat(64), 1)

    @Test fun installRequiresMatchingPackageAndNewerVersion() {
        assertTrue(packageMatches(expected, "app", "app", 15, 14, "0.2.2"))
        assertFalse(packageMatches(expected, "app", "other", 15, 14, "0.2.2"))
        assertFalse(packageMatches(expected, "app", null, null, 14, null))
        assertFalse(packageMatches(expected, "app", "app", 15, 15, "0.2.2"))
        assertFalse(packageMatches(expected, "app", "app", 16, 14, "0.2.2"))
        assertFalse(packageMatches(expected, "app", "app", 15, 14, "0.2.3"))
    }

    @Test fun queueIdentityRequiresIdSourceAndDestination() {
        assertTrue(expected.owns(1, expected.url, "/a/test", "/a/test", false))
        assertFalse(expected.owns(2, expected.url, "/a/test", "/a/test", true))
        assertFalse(expected.owns(1, expected.url + "?x", "/a/test", "/a/test", true))
        assertFalse(expected.owns(1, expected.url, "/b/test", "/a/test", true))
        assertFalse(expected.owns(1, expected.url, null, "/a/test", false))
        assertTrue(expected.owns(1, expected.url, null, "/a/test", true))
    }

    @Test fun interruptedEnqueueCanOnlyRecoverByUniqueFile() {
        val interrupted = expected.copy(id = -1L)
        assertFalse(interrupted.owns(9, expected.url, null, "/a/test", true))
        assertFalse(interrupted.owns(9, expected.url, "/a/other", "/a/test", false))
        assertTrue(interrupted.owns(9, expected.url, "/a/test", "/a/test", false))
    }

    @Test fun pathMustBeBoundToStableVersion() {
        assertTrue(isOfficialApk(expected.version, expected.url))
        for (name in listOf("../", "0.2.2-beta", "", "0.2.2?x", "v1")) {
            assertFalse(isOfficialApk(name, officialApkUrl(name)))
        }
    }
}
