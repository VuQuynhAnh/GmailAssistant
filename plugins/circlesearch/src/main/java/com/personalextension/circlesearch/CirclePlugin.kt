package com.personalextension.circlesearch

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.personalextension.core.Plugin

/** Tiện ích Khoanh tìm: giữ vùng kích hoạt hay bấm ô Cài đặt nhanh → chụp → khoanh → Google Lens / Gemini. */
object CirclePlugin : Plugin {
    const val ID = "circlesearch"

    override val id = ID
    override val title = "Khoanh tìm"
    override val description = "Giữ một vùng ở mép màn hình vài giây, khoanh thứ cần tìm rồi tra bằng Google Lens hoặc Gemini."
    override val icon = R.drawable.circle_ic_launcher_fg
    override val iconColor = 0xFF00897B

    override val components = listOf(
        TriggerZoneService::class.java.name,
        CaptureService::class.java.name,
        CaptureTileService::class.java.name,
        BootReceiver::class.java.name,
    )

    override fun launchIntent(context: Context) = Intent(context, MainActivity::class.java)

    /** Process chạy lại (vd ColorOS dọn nền rồi mở lại app): bật lại vùng nếu đang bật và còn quyền nổi */
    override fun onProcessStart(context: Context) {
        if (!TriggerZoneService.running && canRunZone(context)) TriggerZoneService.start(context)
    }

    /** Bật lại tiện ích: vùng hiện lại nếu trước đó đang bật (CTS-UC02/BR-5) */
    override fun onEnable(context: Context) {
        if (canRunZone(context)) TriggerZoneService.start(context)
    }

    /** Tắt tiện ích: gỡ vùng, xoá ảnh tạm; lựa chọn "bật vùng" giữ nguyên để bật lại là có vùng */
    override fun onDisable(context: Context) {
        TriggerZoneService.stop(context)
        ShareTargets.clear(context)
    }

    private fun canRunZone(context: Context) = CircleSettings(context).zoneEnabled && Settings.canDrawOverlays(context)
}
