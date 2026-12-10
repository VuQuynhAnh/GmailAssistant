package com.personalextension.gmail

/**
 * Danh sách thư đã báo, để mỗi thư chỉ báo một lần kể cả khi app bị dừng rồi chạy lại (NTF-UC01/BR-7).
 * Chỉ giữ [max] mục gần nhất: thư cũ hơn thế sẽ không quay lại trong lịch sử thay đổi của Gmail nữa.
 * Các tài khoản được kiểm cùng lúc và ghi chung danh sách này (NTF-UC01/BR-9), nên mọi thao tác đều khoá.
 */
class SeenIds(private val max: Int = DEFAULT_MAX, initial: List<String> = emptyList()) {
    private val order = ArrayDeque<String>()
    private val set = HashSet<String>()

    init {
        initial.forEach { add(it) }
    }

    /** Thêm [id]; trả `false` nếu đã có (tức đã báo rồi). */
    @Synchronized
    fun add(id: String): Boolean {
        if (!set.add(id)) return false
        order.addLast(id)
        while (order.size > max) set.remove(order.removeFirst())
        return true
    }

    @Synchronized
    operator fun contains(id: String): Boolean = id in set

    val size: Int
        @Synchronized get() = order.size

    @Synchronized
    fun serialize(): String = order.joinToString("\n")

    companion object {
        const val DEFAULT_MAX = 1000

        fun parse(text: String?, max: Int = DEFAULT_MAX): SeenIds =
            SeenIds(max, text?.split("\n")?.filter { it.isNotBlank() } ?: emptyList())
    }
}
