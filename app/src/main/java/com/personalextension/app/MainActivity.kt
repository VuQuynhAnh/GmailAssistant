package com.personalextension.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.personalextension.app.ui.PexScreen
import com.personalextension.app.update.UpdateVersion
import com.personalextension.app.update.Updater
import com.personalextension.core.Plugin
import com.personalextension.core.PluginSwitch
import com.personalextension.core.ui.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Trạng thái nút cập nhật ở màn Cài đặt (APP-UC01). */
sealed class UpdateUi {
    data object Idle : UpdateUi()
    data object Checking : UpdateUi()
    /** `tag` rỗng: GitHub chưa có bản phát hành nào, với người dùng cũng là "chưa có bản mới". */
    data class UpToDate(val tag: String) : UpdateUi()
    /** [changes]: mục "Có gì mới" gộp từ bản đang cài tới [release] (APP-UC01/BR-3). */
    data class Available(val release: Updater.Release, val changes: UpdateVersion.Changes) : UpdateUi()
    data class Downloading(val percent: Int) : UpdateUi()
    data object Installing : UpdateUi()
    data class Error(val message: String) : UpdateUi()
}

/**
 * Màn hình của app chủ: tab Tiện ích và tab Cài đặt (giao diện ở gói `ui`). Activity giữ trạng thái và mọi hành động;
 * các tab chỉ đọc trạng thái và gọi hành động.
 */
class MainActivity : ComponentActivity() {
    /** Tăng để vẽ lại phần đọc từ hệ thống (trạng thái tiện ích) sau mỗi hành động. */
    internal val tick = mutableIntStateOf(0)
    internal val update = mutableStateOf<UpdateUi>(UpdateUi.Idle)
    internal val snackbar = SnackbarHostState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { PexScreen(this) } }
        lifecycleScope.launch {
            Updater.installMessage.collect { m ->
                if (m != null) {
                    Updater.installMessage.value = null
                    update.value = UpdateUi.Idle
                    say(m)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        autoCheckUpdate()
    }

    internal fun refresh() {
        tick.intValue++
    }

    internal fun say(message: String) {
        lifecycleScope.launch { snackbar.showSnackbar(message) }
    }

    // ---------- Lỗi gần nhất (APP-UC02) ----------

    internal fun lastCrash(): String? = CrashLog.read(this)

    internal fun copyCrash() {
        val text = CrashLog.read(this) ?: return
        getSystemService(android.content.ClipboardManager::class.java)
            ?.setPrimaryClip(android.content.ClipData.newPlainText("Lỗi Personal Extension", text))
        say("Đã chép lỗi, dán gửi người sửa app")
    }

    internal fun clearCrash() {
        CrashLog.clear(this)
        refresh()
    }

    // ---------- Tiện ích (PLG-UC01) ----------

    internal fun isEnabled(plugin: Plugin) = PluginSwitch.isEnabled(this, plugin.id)

    internal fun open(plugin: Plugin) {
        if (!isEnabled(plugin)) {
            say("Bật ${plugin.title} để mở")
            return
        }
        try {
            startActivity(plugin.launchIntent(this))
        } catch (e: Exception) {
            say("Không mở được ${plugin.title}: ${e.javaClass.simpleName}")
        }
    }

    internal fun setEnabled(plugin: Plugin, enabled: Boolean) {
        PluginRegistry.setEnabled(this, plugin, enabled)
        say(if (enabled) "Đã bật ${plugin.title}" else "Đã tắt ${plugin.title}")
        refresh()
    }

    // ---------- Cập nhật app (APP-UC01) ----------

    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }

    /** Mở app thì tự hỏi bản mới, tối đa 6 giờ một lần (APP-UC01/BR-2). */
    private fun autoCheckUpdate() {
        val u = update.value
        // Đang hỏi, đang tải/cài, hoặc đã thấy bản mới thì không hỏi lại
        if (u == UpdateUi.Checking || u is UpdateUi.Downloading || u == UpdateUi.Installing || u is UpdateUi.Available) return
        if (System.currentTimeMillis() - prefs.getLong(KEY_LAST_UPDATE_CHECK, 0) < 6 * 60 * 60 * 1000L) return
        checkUpdate()
    }

    internal fun checkUpdate() {
        update.value = UpdateUi.Checking
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, System.currentTimeMillis()).apply()
        lifecycleScope.launch {
            update.value = try {
                val release = withContext(Dispatchers.IO) { Updater.latest() }
                val installed = Updater.installedVersionCode(this@MainActivity)
                if (UpdateVersion.isNewer(release.tag, installed)) {
                    // Không đọc được danh sách bản phát hành thì vẫn còn tóm tắt của bản mới nhất
                    val notes = withContext(Dispatchers.IO) { Updater.recentNotes() }
                        .ifEmpty { listOf(UpdateVersion.Notes(release.tag, release.notes)) }
                    UpdateUi.Available(release, UpdateVersion.changesSince(notes, installed))
                } else {
                    UpdateUi.UpToDate(release.tag)
                }
            } catch (e: Updater.GithubError) {
                // Chưa có bản phát hành công khai không phải lỗi của người dùng: báo như không có bản mới
                if (e.code == 404) UpdateUi.UpToDate("") else UpdateUi.Error(UpdateVersion.errorMessage(e.code))
            } catch (e: IOException) {
                UpdateUi.Error("Không kết nối được GitHub. Kiểm mạng rồi thử lại.")
            } catch (e: Exception) {
                UpdateUi.Error("Bản phát hành mới nhất không dùng được (${e.message ?: e.javaClass.simpleName})")
            }
        }
    }

    internal fun installUpdate(release: Updater.Release) {
        // Android bắt người dùng cho phép app cài ứng dụng một lần, trong cài đặt
        if (!packageManager.canRequestPackageInstalls()) {
            say("Bật \"Cho phép cài ứng dụng\" cho Personal Extension rồi quay lại bấm Cập nhật")
            openSettings(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            return
        }
        update.value = UpdateUi.Downloading(0)
        lifecycleScope.launch {
            try {
                val apk = withContext(Dispatchers.IO) {
                    Updater.download(this@MainActivity, release) { p -> update.value = UpdateUi.Downloading(p) }
                }
                withContext(Dispatchers.IO) { Updater.install(this@MainActivity, apk) }
                update.value = UpdateUi.Installing
            } catch (e: Updater.GithubError) {
                update.value = UpdateUi.Error(UpdateVersion.errorMessage(e.code))
            } catch (e: Updater.RejectedApk) {
                update.value = UpdateUi.Error(e.message ?: "Tệp tải về không hợp lệ. Đã huỷ cài.")
            } catch (e: Exception) {
                update.value = UpdateUi.Error("Không tải hoặc cài được: ${e.javaClass.simpleName}")
            }
        }
    }

    private fun openSettings(action: String) {
        try {
            startActivity(Intent(action, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            say("Máy không mở được trang cài đặt này")
        }
    }

    private companion object {
        const val PREFS = "pex_app"
        const val KEY_LAST_UPDATE_CHECK = "last_update_check_at"
    }
}
