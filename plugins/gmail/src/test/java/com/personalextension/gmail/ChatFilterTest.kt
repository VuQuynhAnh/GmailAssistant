package com.personalextension.gmail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tin Google Chat nào được báo (NTF-UC01/BR-3, BR-4, BR-8). */
class ChatFilterTest {
    private val me = "users/111"

    private fun msg(
        type: String = ChatFilter.SPACE,
        sender: String = "users/222",
        at: Long = 2_000,
        reply: Boolean = false,
        mentions: List<String> = emptyList(),
    ) = ChatFilter.Msg(name = "spaces/A/messages/1", spaceType = type, sender = sender, createTimeMs = at, threadReply = reply, mentions = mentions)

    private fun notify(m: ChatFilter.Msg, level: String? = ChatFilter.ALL, muted: Boolean = false, readUpTo: Long = 1_000) =
        ChatFilter.shouldNotify(m, level, muted, me, readUpTo)

    @Test
    fun `tin nhắn riêng luôn báo, trừ khi tắt tiếng`() {
        assertTrue(notify(msg(type = ChatFilter.DM), level = ChatFilter.OFF))
        assertFalse(notify(msg(type = ChatFilter.DM), muted = true))
    }

    @Test
    fun `phòng nhóm theo cài đặt thông báo của phòng`() {
        // SC: NTF-UC01-SC3
        assertTrue(notify(msg(), level = ChatFilter.ALL))
        assertFalse(notify(msg(), level = ChatFilter.FOR_YOU))
        assertTrue(notify(msg(mentions = listOf(me)), level = ChatFilter.FOR_YOU))
        assertTrue(notify(msg(mentions = listOf(ChatFilter.MENTION_ALL)), level = ChatFilter.FOR_YOU))
        assertFalse(notify(msg(mentions = listOf("users/333")), level = ChatFilter.FOR_YOU))
        assertFalse(notify(msg(mentions = listOf(me)), level = ChatFilter.OFF))
    }

    @Test
    fun `cuộc trò chuyện chính chỉ báo tin mở chủ đề, trả lời thì khi được nhắc`() {
        assertTrue(notify(msg(), level = ChatFilter.MAIN))
        assertFalse(notify(msg(reply = true), level = ChatFilter.MAIN))
        assertTrue(notify(msg(reply = true, mentions = listOf(me)), level = ChatFilter.MAIN))
    }

    @Test
    fun `phòng tắt tiếng không báo kể cả khi được nhắc`() {
        assertFalse(notify(msg(mentions = listOf(me)), level = ChatFilter.ALL, muted = true))
    }

    @Test
    fun `không báo tin mình gửi và tin đã đọc ở thiết bị khác`() {
        assertFalse(notify(msg(sender = me)))
        assertFalse(notify(msg(at = 1_000), readUpTo = 1_000))
        assertTrue(notify(msg(at = 1_001), readUpTo = 1_000))
    }

    @Test
    fun `không đọc được cài đặt của phòng thì báo, thà thừa còn hơn sót`() {
        assertTrue(notify(msg(), level = null))
    }

    @Test
    fun `chỉ tài khoản Workspace mới có Google Chat API`() {
        assertTrue(ChatFilter.isWorkspace("nv@congty.example"))
        assertFalse(ChatFilter.isWorkspace("ban@gmail.com"))
        assertFalse(ChatFilter.isWorkspace("ban@GoogleMail.com"))
        assertFalse(ChatFilter.isWorkspace("khong-hop-le"))
    }

    @Test
    fun `lỗi Chat API ra mã kết quả có cách xử lý`() {
        assertEquals(ResultText.CHAT_NO_APP, ResultText.chatHttpResult(404, null))
        assertEquals(ResultText.CHAT_API_OFF, ResultText.chatHttpResult(403, "SERVICE_DISABLED"))
        assertEquals(ResultText.CHAT_GRANT, ResultText.chatHttpResult(403, "ACCESS_TOKEN_SCOPE_INSUFFICIENT"))
        assertEquals(ResultText.CHAT_BLOCKED, ResultText.chatHttpResult(403, null))
        assertEquals("http_500", ResultText.chatHttpResult(500, null))
        assertTrue(ResultText.isProblem(ResultText.CHAT_BLOCKED))
        assertTrue(ResultText.describe(ResultText.CHAT_GRANT).contains("Chat"))
        assertTrue(ResultText.accountNotice(ResultText.CHAT_BLOCKED, reauth = false)!!.contains("IT"))
        assertTrue(ResultText.accountNotice(ResultText.CHAT_NO_APP, reauth = false)!!.contains("Google Cloud"))
    }
}
