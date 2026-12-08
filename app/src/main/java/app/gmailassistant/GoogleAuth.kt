package app.gmailassistant

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Lấy quyền đọc Gmail qua Google Play services (AuthorizationClient), gắn với tài khoản Google đã có trên máy.
 * App chỉ nhận access token ngắn hạn; quyền lâu dài do Play services giữ, nên app không lưu bí mật nào.
 */
object GoogleAuth {
    /** Chỉ quyền đọc: không gửi, sửa hay xoá thư. */
    const val GMAIL_READONLY = "https://www.googleapis.com/auth/gmail.readonly"

    sealed class Token {
        data class Ok(val accessToken: String) : Token()
        /** Cần người dùng thao tác (đồng ý lại, chọn tài khoản…): không làm được từ nền. */
        data class NeedsUi(val pendingIntent: PendingIntent?) : Token()
        data class Failed(val reason: String) : Token()
    }

    fun request(email: String): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(GMAIL_READONLY)))
        .setAccount(Account(email, "com.google"))
        .build()

    suspend fun authorize(context: Context, email: String): AuthorizationResult =
        Identity.getAuthorizationClient(context).authorize(request(email)).await()

    /** Lấy token không mở giao diện; dùng được từ nền khi người dùng đã đồng ý trước đó. */
    suspend fun silentToken(context: Context, email: String): Token = try {
        val result = authorize(context, email)
        val token = result.accessToken
        when {
            result.hasResolution() -> Token.NeedsUi(result.pendingIntent)
            token != null -> Token.Ok(token)
            else -> Token.Failed("no_token")
        }
    } catch (e: Exception) {
        Token.Failed(e.javaClass.simpleName)
    }

    /** Bỏ token Google trả 401 khỏi bộ nhớ đệm của Play services để lần sau lấy token mới. */
    suspend fun clearToken(context: Context, token: String) = withContext(Dispatchers.IO) {
        try {
            GoogleAuthUtil.clearToken(context, token)
        } catch (e: Exception) {
            // Không xoá được thì lần sau Google vẫn trả 401 và lại vào đây; không chặn lần kiểm
        }
    }
}
