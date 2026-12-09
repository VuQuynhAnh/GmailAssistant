package app.gmailassistant

import org.junit.Assert.assertEquals
import org.junit.Test

class SigningInfoTest {
    @Test
    fun `SHA-1 in dạng hex hoa cách bằng dấu hai chấm như Google Cloud yêu cầu`() {
        assertEquals("00:0A:FF:7F", SigningInfo.hex(byteArrayOf(0, 10, -1, 127)))
        assertEquals("", SigningInfo.hex(ByteArray(0)))
    }
}
