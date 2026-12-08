package app.gmailassistant

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        // Mỗi lần process khởi động lại là dịp ghi lý do lần trước nó bị chết (đo ColorOS dừng app)
        RunLog.event(this, "process_start")
        RunLog.recordExitReasons(this)
        if (Prefs(this).enabled) WatchdogWorker.enqueue(this)
    }
}
