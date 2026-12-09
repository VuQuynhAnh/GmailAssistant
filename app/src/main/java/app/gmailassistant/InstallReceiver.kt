package app.gmailassistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/** Kết quả cài bản cập nhật: cần người dùng xác nhận thì mở màn xác nhận của hệ thống; lỗi thì báo lên màn hình. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                }
                if (confirm == null) {
                    Updater.installMessage.value = "Không mở được màn xác nhận cài đặt"
                    return
                }
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(confirm)
                    Updater.installMessage.value = "Bấm Cập nhật/Cài đặt ở màn của hệ thống"
                } catch (e: Exception) {
                    Updater.installMessage.value = "Không mở được màn xác nhận cài đặt: ${e.javaClass.simpleName}"
                }
            }
            // Cài xong thì process cũ bị dừng; app mở lại là bản mới
            PackageInstaller.STATUS_SUCCESS -> RunLog.event(context, "update_installed")
            else -> {
                val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
                RunLog.event(context, "update_failed", "status=$status")
                Updater.installMessage.value = when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "Đã huỷ cài đặt"
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> "Máy chặn cài đặt (bảo vệ cài đặt của ColorOS?). $detail"
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> "Bản tải về khác khoá ký với bản đang cài, không cài đè được. $detail"
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Không đủ bộ nhớ để cài"
                    else -> "Cài không thành công (mã $status). $detail"
                }
            }
        }
    }
}
