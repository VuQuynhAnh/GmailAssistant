package com.personalextension.gmail

import org.junit.Assert.assertEquals
import org.junit.Test

class RunLogTest {
    @Test
    fun `chỉ giữ dòng tiêu đề và các dòng từ mốc trở đi`() {
        // SC: NTF-UC02-SC4
        val lines = listOf("event,ts,time", "run,100,a", "run,200,b", "", "exit,hỏng,c", "run,300,d")
        assertEquals(listOf("event,ts,time", "run,200,b", "exit,hỏng,c", "run,300,d"), RunLog.keepRecent(lines, 200))
    }

    @Test
    fun `file rỗng hoặc thiếu cột ts thì giữ nguyên`() {
        assertEquals(emptyList<String>(), RunLog.keepRecent(emptyList(), 0))
        val noTs = listOf("event,time", "run,a")
        assertEquals(noTs, RunLog.keepRecent(noTs, 0))
    }
}
