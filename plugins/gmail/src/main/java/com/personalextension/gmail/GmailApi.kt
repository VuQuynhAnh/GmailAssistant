package com.personalextension.gmail

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject

/**
 * Gọi Gmail REST API, chỉ đọc metadata. Hạn mức (unit): getProfile 1, history.list 2,
 * messages.get dạng metadata 20 (dạng full 60), nên không bao giờ tải nội dung thư.
 */
class GmailApi(private val http: OkHttpClient) {
    /**
     * [reason]: mã lý do Google trả kèm (vd `domainPolicy`), chỉ mã chứ không giữ câu lỗi.
     * [retryAfterMs]: Google bảo chờ bao lâu mới gọi lại (header `Retry-After`), 0 khi không nói (NTF-UC01/BR-12).
     */
    class HttpError(val code: Int, val reason: String? = null, val retryAfterMs: Long = 0) : Exception("HTTP $code")

    companion object {
        private val REASON = Regex("\"reason\"\\s*:\\s*\"([A-Za-z0-9_]+)\"")

        /** Mã lý do đầu tiên trong thân lỗi JSON của Google; không đọc được thì `null`. */
        fun errorReason(body: String?): String? = body?.let { REASON.find(it)?.groupValues?.get(1) }

        /** Header `Retry-After` dạng số giây → mili giây; dạng ngày giờ hoặc không có thì 0 (dùng mức giãn mặc định). */
        fun retryAfterMs(header: String?): Long =
            header?.trim()?.toLongOrNull()?.takeIf { it > 0 }?.times(1000) ?: 0

        /** Lỗi HTTP của Google (Gmail hay Chat) → [HttpError] chỉ giữ mã, mã lý do và thời gian bảo chờ. */
        fun httpError(response: Response): HttpError =
            HttpError(response.code, errorReason(response.body?.string()), retryAfterMs(response.header("Retry-After")))
    }

    data class Profile(val email: String, val historyId: String)
    data class History(val messageIds: List<String>, val historyId: String)
    /** [snippet]: vài chục ký tự đầu thư Gmail trả kèm dạng metadata, chỉ để hiện trên thông báo (NTF-UC01/BR-5). */
    data class Meta(
        val id: String,
        val labelIds: List<String>,
        val internalDate: Long,
        val from: String?,
        val subject: String?,
        val snippet: String?,
    )

    private val base = "https://gmail.googleapis.com/gmail/v1/users/me".toHttpUrl()

    fun profile(token: String): Profile {
        val json = get(base.newBuilder().addPathSegment("profile").build(), token)
        return Profile(json.getString("emailAddress"), json.getString("historyId"))
    }

    /**
     * Thư mới vào Hộp thư đến kể từ mốc [startHistoryId]. Mốc quá cũ thì Google trả 404:
     * bên gọi lấy lại mốc từ [profile] và không báo dồn thư cũ.
     */
    fun history(token: String, startHistoryId: String): History {
        val ids = mutableListOf<String>()
        var pageToken: String? = null
        var latest = startHistoryId
        do {
            val url = base.newBuilder().addPathSegment("history")
                .addQueryParameter("startHistoryId", startHistoryId)
                .addQueryParameter("labelId", "INBOX")
                .addQueryParameter("historyTypes", "messageAdded")
                .addQueryParameter("fields", "history/messagesAdded/message/id,historyId,nextPageToken")
                .apply { pageToken?.let { addQueryParameter("pageToken", it) } }
                .build()
            val json = get(url, token)
            latest = json.optString("historyId", latest)
            val history = json.optJSONArray("history")
            if (history != null) {
                for (i in 0 until history.length()) {
                    val added = history.getJSONObject(i).optJSONArray("messagesAdded") ?: continue
                    for (j in 0 until added.length()) {
                        added.getJSONObject(j).optJSONObject("message")?.optString("id")
                            ?.takeIf { it.isNotEmpty() }?.let(ids::add)
                    }
                }
            }
            pageToken = json.optString("nextPageToken").takeIf { it.isNotEmpty() }
        } while (pageToken != null)
        return History(ids.distinct(), latest)
    }

    /** Chỉ lấy nhãn, thời điểm nhận, người gửi, tiêu đề và đoạn trích; không tải nội dung thư. */
    fun meta(token: String, id: String): Meta {
        val url = base.newBuilder().addPathSegment("messages").addPathSegment(id)
            .addQueryParameter("format", "metadata")
            .addQueryParameter("metadataHeaders", "From")
            .addQueryParameter("metadataHeaders", "Subject")
            .addQueryParameter("fields", "id,labelIds,internalDate,snippet,payload/headers")
            .build()
        val json = get(url, token)
        val labels = json.optJSONArray("labelIds")
        val labelIds = if (labels == null) emptyList() else (0 until labels.length()).map { labels.getString(it) }
        var from: String? = null
        var subject: String? = null
        val headers = json.optJSONObject("payload")?.optJSONArray("headers")
        if (headers != null) {
            for (i in 0 until headers.length()) {
                val h = headers.getJSONObject(i)
                when (h.optString("name")) {
                    "From" -> from = h.optString("value")
                    "Subject" -> subject = h.optString("value")
                }
            }
        }
        return Meta(
            json.getString("id"),
            labelIds,
            json.optString("internalDate", "0").toLongOrNull() ?: 0,
            from,
            subject,
            json.optString("snippet").takeIf { it.isNotBlank() },
        )
    }

    private fun get(url: HttpUrl, token: String): JSONObject {
        val request = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        http.newCall(request).execute().use { response ->
            // Không đưa nội dung lỗi vào nhật ký: chỉ mã HTTP và mã lý do
            if (!response.isSuccessful) throw httpError(response)
            return JSONObject(response.body?.string() ?: "{}")
        }
    }
}
