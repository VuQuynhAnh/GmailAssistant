package app.gmailassistant.ui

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
import app.gmailassistant.MainActivity
import app.gmailassistant.Prefs
import app.gmailassistant.R
import kotlinx.coroutines.delay

/** Các tab ở thanh dưới cùng. */
enum class Tab(val label: String, @DrawableRes val icon: Int) {
    OVERVIEW("Tổng quan", R.drawable.ic_tab_home),
    ACCOUNTS("Tài khoản", R.drawable.ic_tab_person),
    SETTINGS("Thiết lập", R.drawable.ic_tab_settings),
    LOG("Nhật ký", R.drawable.ic_tab_list),
    GUIDE("Hướng dẫn", R.drawable.ic_tab_help),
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
                Tab.ACCOUNTS -> AccountsTab(a)
                Tab.SETTINGS -> SettingsTab(a)
                Tab.LOG -> LogTab(a)
                Tab.GUIDE -> GuideTab(a, go)
            }
        }
    }
}
