package com.grav.app

/** Xiaomi 13-byte 0x181B kg frame. Unsupported unit headers are rejected. */
data class ScalePacket(val kg: Double, val stable: Boolean, val loadRemoved: Boolean, val impedance: Int?)
object XiaomiScaleParser {
    fun parse(bytes: ByteArray): ScalePacket? {
        if (bytes.size != 13 || (bytes[0].toInt() and 0xff) != 0x02) return null
        fun unsigned(index: Int) = bytes[index].toInt() and 0xff
        fun littleEndian(index: Int) = unsigned(index) or (unsigned(index + 1) shl 8)
        val flags = unsigned(1)
        val kg = littleEndian(11) / 200.0
        val removed = flags and 0x80 != 0
        if (!removed && !validWeight(kg)) return null
        val impedance = littleEndian(9).takeIf { flags and 0x02 != 0 && it != 0 && it != 0xfffd }
        return ScalePacket(kg, flags and 0x20 != 0, removed, impedance)
    }
}
