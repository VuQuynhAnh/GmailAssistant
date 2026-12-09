package com.personalextension.gmail

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Khởi động lại máy, cập nhật app, hoặc đổi quyền báo thức chính xác đều làm mất báo thức đang chờ.
 * Chỉ đặt lại báo thức, không bật dịch vụ nền ở đây (Android 15 cấm bật một số loại dịch vụ từ lúc khởi động).
 */
class RecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        RunLog.event(app, "recover", intent.action?.substringAfterLast('.') ?: "")
        if (Prefs(app).enabled) AlarmScheduler.scheduleIn(app, 30_000, "recover")
    }
}
