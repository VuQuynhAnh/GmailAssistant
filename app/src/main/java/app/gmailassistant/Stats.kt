package app.gmailassistant

import kotlin.math.ceil

/** Một lần kiểm trong nhật ký: thời điểm chạy và nhóm điều kiện máy (khung giờ / màn hình / Doze). */
data class RunPoint(val ts: Long, val group: String)

/** Khoảng cách giữa hai lần kiểm liền nhau, tính theo giây, gom theo nhóm của lần sau. */
data class GapStat(val group: String, val count: Int, val medianSec: Long, val p90Sec: Long, val maxSec: Long)

/**
 * Số đo chu kỳ thực tế để so với chu kỳ mục tiêu. Khoảng cách được gán cho nhóm điều kiện của lần kiểm
 * kết thúc khoảng đó: ví dụ khoảng dài kết thúc lúc máy đang Doze thì tính vào nhóm Doze.
 */
object Stats {
    fun gaps(points: List<RunPoint>): List<GapStat> {
        val sorted = points.sortedBy { it.ts }
        val byGroup = sorted.zipWithNext().groupBy({ it.second.group }, { (it.second.ts - it.first.ts) / 1000 })
        return byGroup.map { (group, list) ->
            val s = list.sorted()
            GapStat(group, s.size, percentile(s, 50), percentile(s, 90), s.last())
        }.sortedBy { it.group }
    }

    /**
     * Tổng byte từ bộ đếm cộng dồn của app (rx+tx) qua các dòng nhật ký theo thời gian.
     * Bộ đếm về 0 khi khởi động lại máy, nên chỉ cộng các phần tăng.
     */
    fun trafficBytes(counters: List<Pair<Long, Long>>): Long =
        counters.sortedBy { it.first }.zipWithNext().sumOf { (a, b) -> (b.second - a.second).coerceAtLeast(0) }

    /** Phân vị theo hạng gần nhất (nearest-rank) trên danh sách đã sắp tăng dần. */
    fun percentile(sorted: List<Long>, p: Int): Long {
        if (sorted.isEmpty()) return 0
        val idx = ceil(p / 100.0 * sorted.size).toInt() - 1
        return sorted[idx.coerceIn(0, sorted.size - 1)]
    }
}
