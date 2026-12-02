package com.grav.app

import org.junit.Assert.*
import org.junit.Test

class XiaomiScaleParserTest {
    private fun frame(flags: Int = 0x22, impedance: Int = 500, rawWeight: Int = 15000) = byteArrayOf(0x02, flags.toByte(), 0, 0, 0, 0, 0, 0, 0, impedance.toByte(), (impedance shr 8).toByte(), rawWeight.toByte(), (rawWeight shr 8).toByte())
    @Test fun `decodes little endian stable kg and impedance`() {
        val packet = XiaomiScaleParser.parse(frame())!!
        assertEquals(75.0, packet.kg, 0.001); assertTrue(packet.stable); assertFalse(packet.loadRemoved); assertEquals(500, packet.impedance)
    }
    @Test fun `removal frames never look like active weigh ins`() {
        val packet = XiaomiScaleParser.parse(frame(0xa4, rawWeight = 20))!!
        assertTrue(packet.loadRemoved); assertNull(packet.impedance)
    }
    @Test fun `rejects malformed units lengths and implausible active weights`() {
        assertNull(XiaomiScaleParser.parse(byteArrayOf()))
        assertNull(XiaomiScaleParser.parse(frame().also { it[0] = 3 }))
        assertNull(XiaomiScaleParser.parse(frame(rawWeight = 0)))
    }
    @Test fun `impedance sentinel and readiness flag respected`() {
        assertNull(XiaomiScaleParser.parse(frame(impedance = 0xfffd))!!.impedance)
        assertNull(XiaomiScaleParser.parse(frame(impedance = 0))!!.impedance)
        assertNull(XiaomiScaleParser.parse(frame(flags = 0x20))!!.impedance)
        assertFalse(XiaomiScaleParser.parse(frame(flags = 0x02))!!.stable)
    }
}
