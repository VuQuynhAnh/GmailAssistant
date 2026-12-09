package com.personalextension.gmail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeenIdsTest {
    @Test
    fun `cùng một thư thêm hai lần chỉ lần đầu được báo`() {
        val seen = SeenIds()
        assertTrue(seen.add("a|1"))
        assertFalse(seen.add("a|1"))
    }

    @Test
    fun `nạp lại từ bộ nhớ sau khi app bị dừng vẫn nhớ thư đã báo`() {
        // SC: NTF-UC01-SC4
        val before = SeenIds()
        before.add("a|1")
        before.add("a|2")
        val after = SeenIds.parse(before.serialize())
        assertFalse(after.add("a|1"))
        assertFalse(after.add("a|2"))
        assertTrue(after.add("a|3"))
    }

    @Test
    fun `chỉ giữ số mục gần nhất, bỏ mục cũ nhất`() {
        val seen = SeenIds(max = 2)
        seen.add("1")
        seen.add("2")
        seen.add("3")
        assertEquals(2, seen.size)
        assertFalse("1" in seen)
        assertTrue("3" in seen)
    }

    @Test
    fun `chuỗi rỗng hoặc null thành danh sách rỗng`() {
        assertEquals(0, SeenIds.parse(null).size)
        assertEquals(0, SeenIds.parse("").size)
    }
}
