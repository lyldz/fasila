package com.lyldz.fasila

class CoordinateParseTest {
    @org.junit.Test
    fun parsesValidAndRejectsInvalid() {
        org.junit.Assert.assertEquals(41.0082, com.lyldz.fasila.ui.parseCoordinate("41,0082", -90.0, 90.0)!!, 1e-9)
        org.junit.Assert.assertEquals(-180.0, com.lyldz.fasila.ui.parseCoordinate(" -180 ", -180.0, 180.0)!!, 0.0)
        org.junit.Assert.assertNull(com.lyldz.fasila.ui.parseCoordinate("90.1", -90.0, 90.0))
        org.junit.Assert.assertNull(com.lyldz.fasila.ui.parseCoordinate("abc", -90.0, 90.0))
        org.junit.Assert.assertNull(com.lyldz.fasila.ui.parseCoordinate("NaN", -90.0, 90.0))
        org.junit.Assert.assertNull(com.lyldz.fasila.ui.parseCoordinate("", -180.0, 180.0))
    }
}
