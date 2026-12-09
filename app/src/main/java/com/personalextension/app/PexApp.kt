package com.personalextension.app

import android.app.Application
import com.personalextension.core.PluginSwitch

class PexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Gắn trước mọi thứ khác để bắt cả lỗi lúc tiện ích khởi động (APP-UC02)
        CrashLog.install(this)
        // Tiện ích đã tắt không được khởi động gì khi process chạy lại (PLG-UC01)
        for (plugin in PluginRegistry.all) {
            if (PluginSwitch.isEnabled(this, plugin.id)) plugin.onProcessStart(this)
        }
    }
}
