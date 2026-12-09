package com.personalextension.circlesearch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Máy khởi động lại hay app vừa được cập nhật: bật lại vùng kích hoạt nếu người dùng đang bật (CTS-UC02/BR-1).
 * Hai sự kiện này được Android cho phép khởi động dịch vụ nền.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                if (CircleSettings(context).zoneEnabled) TriggerZoneService.start(context)
        }
    }
}
