package com.personalextension.gmail

import android.app.usage.UsageStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager

/** Trạng thái máy lúc chạy một lần kiểm: dùng để biết lần kiểm trễ rơi vào điều kiện nào. */
data class DeviceState(
    val screenOn: Boolean,
    val deepIdle: Boolean,
    val lightIdle: Boolean,
    val powerSave: Boolean,
    val bucket: Int,
    val battery: Int,
    val charging: Boolean,
    val net: String,
) {
    /** Nhóm để thống kê chu kỳ: khung giờ / màn hình / Doze. */
    fun group(day: Boolean): String {
        val idle = when {
            deepIdle -> "doze"
            lightIdle -> "light"
            else -> "none"
        }
        return "${if (day) "day" else "night"}/${if (screenOn) "on" else "off"}/$idle"
    }

    companion object {
        fun capture(context: Context): DeviceState {
            val pm = context.getSystemService(PowerManager::class.java)
            val bm = context.getSystemService(BatteryManager::class.java)
            val lightIdle = if (Build.VERSION.SDK_INT >= 33) pm.isDeviceLightIdleMode else false
            val bucket = if (Build.VERSION.SDK_INT >= 28) {
                context.getSystemService(UsageStatsManager::class.java).appStandbyBucket
            } else -1
            return DeviceState(
                screenOn = pm.isInteractive,
                deepIdle = pm.isDeviceIdleMode,
                lightIdle = lightIdle,
                powerSave = pm.isPowerSaveMode,
                bucket = bucket,
                battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY),
                charging = bm.isCharging,
                net = network(context),
            )
        }

        /** wifi / cell / other / none; thêm "+v" khi Android xác nhận mạng ra được Internet. */
        private fun network(context: Context): String {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "none"
            val type = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
                else -> "other"
            }
            return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) "$type+v" else type
        }

        fun bucketName(bucket: Int): String = when (bucket) {
            UsageStatsManager.STANDBY_BUCKET_ACTIVE -> "Active"
            UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> "Working set"
            UsageStatsManager.STANDBY_BUCKET_FREQUENT -> "Frequent"
            UsageStatsManager.STANDBY_BUCKET_RARE -> "Rare"
            45 -> "Restricted"
            5 -> "Exempted"
            -1 -> "?"
            else -> bucket.toString()
        }
    }
}
