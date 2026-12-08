package app.gmailassistant

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsTest {
    @Test
    fun `phân vị theo hạng gần nhất`() {
        val s = (1L..10L).map { it * 60 }
        assertEquals(300L, Stats.percentile(s, 50))
        assertEquals(540L, Stats.percentile(s, 90))
        assertEquals(60L, Stats.percentile(listOf(60L), 90))
        assertEquals(0L, Stats.percentile(emptyList(), 50))
    }

    @Test
    fun `khoảng cách gán cho nhóm của lần kiểm kết thúc khoảng đó`() {
        val m = 60_000L
        val points = listOf(
            RunPoint(0, "day/on/none"),
            RunPoint(2 * m, "day/on/none"),
            RunPoint(4 * m, "day/off/none"),
            RunPoint(13 * m, "day/off/doze"),
        )
        val stats = Stats.gaps(points).associateBy { it.group }
        assertEquals(1, stats.getValue("day/on/none").count)
        assertEquals(120L, stats.getValue("day/on/none").maxSec)
        assertEquals(120L, stats.getValue("day/off/none").maxSec)
        assertEquals(540L, stats.getValue("day/off/doze").maxSec)
    }

    @Test
    fun `lưu lượng chỉ cộng phần tăng, bộ đếm về 0 sau khi khởi động lại máy`() {
        val counters = listOf(0L to 1000L, 1L to 3000L, 2L to 500L, 3L to 1500L)
        assertEquals(3000L, Stats.trafficBytes(counters))
    }

    @Test
    fun `nhật ký không theo thứ tự vẫn tính đúng`() {
        val stats = Stats.gaps(listOf(RunPoint(120_000, "g"), RunPoint(0, "g")))
        assertEquals(120L, stats.single().medianSec)
    }
}
