package app.gmailassistant

import org.junit.Assert.assertEquals
import org.junit.Test

class RunLogTest {
    @Test
    fun `lần kiểm bấm tay hoặc từ tiện ích không tính vào số đo chu kỳ`() {
        // SC: NTF-UC02-SC4
        val rows = listOf("alarm", "manual", "widget", "service").mapIndexed { i, trigger ->
            mapOf("event" to "run", "ts" to "${i * 60_000}", "trigger" to trigger, "window" to "day", "screen" to "on")
        } + mapOf("event" to "exit", "ts" to "1")
        assertEquals(listOf(0L, 180_000L), RunLog.runPoints(rows).map { it.ts })
    }
}
