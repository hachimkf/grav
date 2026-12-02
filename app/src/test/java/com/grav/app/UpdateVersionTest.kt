package com.grav.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {
    @Test fun newerPatchMinorMajor() {
        assertTrue(isNewerVersion("v0.2.1", "0.2.0"))
        assertTrue(isNewerVersion("0.3", "0.2.9"))
        assertTrue(isNewerVersion("v1.0.0", "0.9.9"))
    }
    @Test fun sameOrOlderIsNotNewer() {
        assertFalse(isNewerVersion("v0.2.0", "0.2.0"))
        assertFalse(isNewerVersion("0.2", "0.2.0"))
        assertFalse(isNewerVersion("v0.1.9", "0.2.0"))
    }
    @Test fun malformedTagIsIgnored() {
        assertFalse(isNewerVersion("latest", "0.2.0"))
        assertTrue(isNewerVersion("v0.3.0-beta", "0.2.0"))
    }
}
