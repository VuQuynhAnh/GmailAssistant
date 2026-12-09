package com.personalextension.core.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Máy Android 11 trở xuống không có màu theo hình nền: dùng bảng màu xanh của icon. */
private val FallbackLight = lightColorScheme(primary = Color(0xFF1A73E8))
private val FallbackDark = darkColorScheme(primary = Color(0xFF8AB4F8))

/**
 * Material You: màu lấy theo hình nền máy (Android 12+), giống app hệ thống; tự đổi theo chế độ sáng/tối.
 * Bề mặt trung tính, màu nhấn chỉ cho trạng thái và nút chính.
 */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> FallbackDark
        else -> FallbackLight
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
