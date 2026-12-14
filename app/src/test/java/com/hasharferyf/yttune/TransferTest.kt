package com.hasharferyf.yttune

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class TransferTest {
    private val id = "a".repeat(32)
    private fun parse(size: Long, type: String = "audio/mpeg", name: String = "song.mp3") =
        Transfer.parse("begin|$id|$size|$type|$name")

    @Test fun validateRequests() {
        assertNull(parse(0))
        assertNull(parse(2147483649))
        assertNull(parse(99, "text/html"))
        assertNull(parse(1, name = "extra|field"))
        assertNull(Transfer.parse("begin|short|2|video/mp4|a"))
        assertEquals("שיר.mp3", parse(100, name = "../../שיר.apk")!!.name)
        assertEquals("sample.m4a", parse(34,"audio/mp4","sample.bin")!!.name)
    }

    @Test fun enforceFraming() {
        val transfer = parse(49154)!!
        val chunk = ByteArray(49152) { it.toByte() }
        assertArrayEquals(chunk, transfer.decode(Base64.getEncoder().encodeToString(chunk), 0))
        assertArrayEquals(byteArrayOf(1,2), transfer.decode("AQI=", 49152))
        for ((payload, position) in listOf("AQI=" to 0L, "!!!" to 49152L,
            "AAAA" to 49152L, "AQI=" to 49154L, "A".repeat(65537) to 0L)) {
            assertTrue(runCatching { transfer.decode(payload, position) }.isFailure)
        }
    }
}
