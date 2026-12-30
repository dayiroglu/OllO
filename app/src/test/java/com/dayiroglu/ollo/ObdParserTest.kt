package com.dayiroglu.ollo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdParserTest {
    @Test
    fun liveValues() {
        assertEquals(60, ObdParser.speed("410D3C\r\r"))
        assertEquals(1726, ObdParser.rpm("SEARCHING...\r41 0C 1A F8\r"))
        assertEquals(90, ObdParser.coolant("410582\r"))
        assertEquals(12.6f, ObdParser.volts("12.6V\r")!!, 0.001f)
        assertNull(ObdParser.speed("NO DATA\r"))
        assertNull(ObdParser.rpm("410C1A\r"))
    }

    @Test
    fun protocol() {
        assertTrue(ObdParser.isCan("A6\r"))
        assertTrue(!ObdParser.isCan("A3\r"))
    }

    @Test
    fun faultCodes() {
        assertEquals(listOf("P0420", "P0171"), ObdParser.codes("430204200171\r", true))
        assertEquals(listOf("P0420", "P0171"), ObdParser.codes("43042001710000\r", false))
        assertEquals(listOf("P0420", "C0300", "U0100"), ObdParser.codes("008\r0:430304204300\r1:C100000000000000\r", true))
        assertEquals(emptyList<String>(), ObdParser.codes("4300\r", true))
        assertEquals(emptyList<String>(), ObdParser.codes("NO DATA\r", false))
        assertNull(ObdParser.codes("UNABLE TO CONNECT\r", true))
    }
}
