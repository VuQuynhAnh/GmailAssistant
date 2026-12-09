package com.personalextension.gmail

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant

/**
 * Gọi Google Chat API bằng quyền của người dùng, chỉ đọc (NTF-UC01/BR-4). Lỗi HTTP ném [GmailApi.HttpError]
 * (cùng dạng lỗi của Google) để lần kiểm xử lý chung với Gmail.
 */
class ChatApi(private val http: OkHttpClient) {
    /** [lastActiveMs]: lúc có tin cuối trong phòng, để chỉ đọc tin ở phòng vừa có hoạt động. */
    data class Space(val name: String, val type: String, val title: String, val lastActiveMs: Long)

    /** [text] chỉ để hiện trên thông báo, không ghi nhật ký. */
    data class Message(val msg: ChatFilter.Msg, val text: String)

    /** Cài đặt thông báo của người dùng cho một phòng; [level] theo giá trị của Chat API (ALL, FOR_YOU…). */
    data class Setting(val level: String?, val muted: Boolean)

    private val base = "https://chat.googleapis.com/v1".toHttpUrl()

    /** Mọi phòng người dùng là thành viên (phòng, nhóm chat, tin nhắn riêng). */
    fun spaces(token: String): List<Space> {
        val out = mutableListOf<Space>()
        var page: String? = null
        do {
            val url = base.newBuilder().addPathSegment("spaces")
                .addQueryParameter("pageSize", "1000")
                .apply { page?.let { addQueryParameter("pageToken", it) } }
                .build()
            val json = get(url, token)
            val arr = json.optJSONArray("spaces")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    out.add(
                        Space(
                            name = s.optString("name"),
                            type = s.optString("spaceType"),
                            title = s.optString("displayName"),
                            lastActiveMs = time(s.optString("lastActiveTime")),
                        ),
                    )
                }
            }
            page = json.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while (page != null)
        return out
    }

    /** Tên của chính người dùng trong Chat (`users/…`), tra qua thành viên của một phòng bằng địa chỉ email. */
    fun myName(token: String, space: String, email: String): String? {
        val url = base.newBuilder().addPathSegments(space).addPathSegment("members").addPathSegment(email).build()
        return get(url, token).optJSONObject("member")?.optString("name")?.takeIf { it.isNotBlank() }
    }

    fun setting(token: String, space: String): Setting {
        val json = get(userSpace(space).addPathSegment("spaceNotificationSetting").build(), token)
        return Setting(
            level = json.optString("notificationSetting").takeIf { it.isNotBlank() },
            muted = json.optString("muteSetting") == "MUTED",
        )
    }

    /** Mốc đã đọc của phòng; chưa đọc lần nào → 0. */
    fun readUpTo(token: String, space: String): Long =
        time(get(userSpace(space).addPathSegment("spaceReadState").build(), token).optString("lastReadTime"))

    /** Tin tạo sau [afterMs], cũ trước mới sau; tối đa [max] tin. */
    fun messages(token: String, space: Space, afterMs: Long, max: Int): List<Message> {
        val url = base.newBuilder().addPathSegments(space.name).addPathSegment("messages")
            .addQueryParameter("filter", "createTime > \"${Instant.ofEpochMilli(afterMs)}\"")
            .addQueryParameter("pageSize", max.toString())
            .build()
        val arr = get(url, token).optJSONArray("messages") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val m = arr.getJSONObject(i)
            val mentions = mutableListOf<String>()
            val ann = m.optJSONArray("annotations")
            if (ann != null) {
                for (j in 0 until ann.length()) {
                    val a = ann.getJSONObject(j)
                    if (a.optString("type") != "USER_MENTION") continue
                    a.optJSONObject("userMention")?.optJSONObject("user")?.optString("name")
                        ?.takeIf { it.isNotBlank() }?.let { mentions.add(it) }
                }
            }
            Message(
                ChatFilter.Msg(
                    name = m.optString("name"),
                    spaceType = space.type,
                    sender = m.optJSONObject("sender")?.optString("name").orEmpty(),
                    createTimeMs = time(m.optString("createTime")),
                    threadReply = m.optBoolean("threadReply"),
                    mentions = mentions,
                ),
                text = m.optString("text"),
            )
        }
    }

    /** `users/me/spaces/{id}`: cài đặt và trạng thái đọc của chính người dùng trong phòng. */
    private fun userSpace(space: String): HttpUrl.Builder =
        base.newBuilder().addPathSegments("users/me").addPathSegments(space)

    private fun time(text: String?): Long = try {
        if (text.isNullOrBlank()) 0 else Instant.parse(text).toEpochMilli()
    } catch (e: Exception) {
        0
    }

    private fun get(url: HttpUrl, token: String): JSONObject {
        val request = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        http.newCall(request).execute().use { response ->
            // Không đưa nội dung lỗi vào nhật ký: chỉ mã HTTP và mã lý do
            if (!response.isSuccessful) {
                throw GmailApi.HttpError(response.code, GmailApi.errorReason(response.body?.string()))
            }
            return JSONObject(response.body?.string() ?: "{}")
        }
    }
}
