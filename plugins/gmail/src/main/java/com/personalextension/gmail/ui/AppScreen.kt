package com.personalextension.gmail.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.personalextension.gmail.MainActivity
import com.personalextension.gmail.Prefs
import com.personalextension.gmail.R
import kotlinx.coroutines.delay

/** Các tab ở thanh dưới cùng. Tài khoản quản lý ở Tổng quan; tab Thiết lập chỉ có thiết lập (NTF-UC02/BR-9). */
enum class Tab(val label: String, @DrawableRes val icon: Int) {
    OVERVIEW("Tổng quan", R.drawable.gmail_ic_tab_home),
    SETTINGS("Thiết lập", R.drawable.gmail_ic_tab_settings),
    GUIDE("Hướng dẫn", R.drawable.gmail_ic_tab_help),
}

@Composable
fun AppScreen(a: MainActivity) {
    // Lần đầu mở (chưa có tài khoản) thì vào thẳng Hướng dẫn
    var tab by rememberSaveable { mutableStateOf(if (Prefs(a).accounts.isEmpty()) Tab.GUIDE else Tab.OVERVIEW) }
    LaunchedEffect(Unit) {
        // Vẽ lại định kỳ để thấy lần kiểm chạy nền vừa xong và "cách đây x phút"
        while (true) {
            delay(5_000)
            a.refresh()
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(a.snackbar) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(painterResource(t.icon), contentDescription = null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            val go: (Tab) -> Unit = { tab = it }
            when (tab) {
                Tab.OVERVIEW -> OverviewTab(a, go)
                Tab.SETTINGS -> SettingsTab(a)
                Tab.GUIDE -> GuideTab(a, go)
            }
        }
    }
}
