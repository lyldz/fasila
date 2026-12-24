package com.lyldz.fasila

import com.lyldz.fasila.core.Version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {

    @Test
    fun parsesAndComparesSemVer() {
        assertEquals(Triple(0, 1, 0), Version.parse("v0.1.0"))
        assertEquals(Triple(1, 2, 3), Version.parse("1.2.3-rc1"))
        assertNull(Version.parse("invalid"))
        assertNull(Version.parse("1.invalid.3"))
        assertNull(Version.parse("1.2."))

        assertTrue(Version.isNewer("v0.2.0", "0.1.0"))
        assertTrue(Version.isNewer("0.1.1", "0.1.0"))
        assertFalse(Version.isNewer("0.1.0", "0.1.0"))
        assertFalse(Version.isNewer("0.0.9", "0.1.0"))
    }
}
