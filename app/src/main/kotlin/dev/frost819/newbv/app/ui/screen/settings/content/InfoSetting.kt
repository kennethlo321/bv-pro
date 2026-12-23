package dev.frost819.newbv.app.ui.screen.settings.content

import java.util.Locale
import dev.frost819.newbv.core.l10n.str
import android.app.ActivityManager
import android.content.Context
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.Display
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.frost819.newbv.BuildConfig
import dev.frost819.newbv.R
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.GlassButton as Button
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.app.ui.component.dialog.UpdateDialog
import dev.frost819.newbv.app.util.AppUpdater
import dev.frost819.newbv.app.util.ToastUtils
import dev.frost819.newbv.core.focus.touchClickable
import java.text.DecimalFormat
import kotlin.math.pow
import kotlinx.coroutines.launch

/**
 * 装置资讯页（已合并原「关于」页）。
 *
 * 左对齐的「标签：值」两栏排版：先显示应用名称与版本，再显示厂商、型号、系统、屏幕、SOC、内存、存储，
 * 最后是「編解碼資訊」同「檢查更新」兩個按鈕。
 * 「檢查更新」讀本分支自己嘅 GitHub Releases（[AppUpdater]），有新版本就彈 [UpdateDialog]；
 * 唔會用原版上游嘅更新源（改名/改簽名後裝上游 APK 會失敗或覆蓋本分支）。
 *
 * @param onOpenMediaCodec 点击"编解码信息"按钮的回调。
 */
@Composable
fun InfoSetting(
    modifier: Modifier = Modifier,
    onOpenMediaCodec: () -> Unit = {},
    screenFocusSaver: FocusSaver? = null,
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    val memoryInfo =
        remember {
            runCatching {
                val memoryInfo = ActivityManager.MemoryInfo()
                (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager)
                    .getMemoryInfo(memoryInfo)
                val df = DecimalFormat("###.##")
                Pair(
                    "${df.format(memoryInfo.availMem / 1024.0.pow(3))} GB",
                    "${df.format(memoryInfo.totalMem / 1024.0.pow(3))} GB",
                )
            }.getOrDefault(Pair("Unknown", "Unknown"))
        }

    val storageInfo =
        remember {
            runCatching {
                val statFs = StatFs(Environment.getExternalStorageDirectory().absolutePath)
                val df = DecimalFormat("###.##")
                Pair(
                    "${df.format(statFs.availableBytes / 1024.0.pow(3))} GB",
                    "${df.format(statFs.totalBytes / 1024.0.pow(3))} GB",
                )
            }.getOrDefault(Pair("Unknown", "Unknown"))
        }

    val screenInfo =
        remember {
            runCatching {
                // Context.display 要 Android 11 才有，旧系统也能用的是 DisplayManager
                val display =
                    (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
                        .getDisplay(Display.DEFAULT_DISPLAY)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val mode = display.mode
                    Triple(mode.physicalWidth, mode.physicalHeight, mode.refreshRate)
                } else {
                    // Android 5 没有显示模式，直接取屏幕的实际大小
                    val size = Point()
                    @Suppress("DEPRECATION")
                    display.getRealSize(size)
                    Triple(size.x, size.y, display.refreshRate)
                }
            }.getOrDefault(Triple(0, 0, 0f))
        }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InfoRow(str(R.string.info_setting_1), "${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}")
        InfoRow(str(R.string.info_setting_2), Build.MANUFACTURER)
        InfoRow(str(R.string.info_setting_3), "${Build.MODEL} (${Build.PRODUCT})")
        InfoRow(str(R.string.info_setting_4), "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        InfoRow(str(R.string.info_setting_5), "${screenInfo.first}×${screenInfo.second} @ ${String.format(Locale.US, "%.1f", screenInfo.third)} fps")
        if (Build.VERSION.SDK_INT >= 31) {
            InfoRow("SOC", "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}")
        }
        InfoRow(str(R.string.info_setting_6), str(R.string.info_setting_7, memoryInfo.first, memoryInfo.second))
        InfoRow(str(R.string.info_setting_8), str(R.string.info_setting_9, storageInfo.first, storageInfo.second))

        val buttonModifier = screenFocusSaver?.let { Modifier.focusSaverItem(it, "content_media_codec") } ?: Modifier
        var update by remember { mutableStateOf<AppUpdater.Result.Available?>(null) }
        update?.let { UpdateDialog(update = it, onDismiss = { update = null }) }
        val checkUpdate: () -> Unit = {
            scope.launch {
                val result = AppUpdater.check(BuildConfig.VERSION_NAME)
                if (result is AppUpdater.Result.Available) {
                    update = result
                } else {
                    ToastUtils.show(context, AppUpdater.message(result))
                }
            }
        }
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Button(
                onClick = onOpenMediaCodec,
                modifier = buttonModifier.touchClickable(onClick = onOpenMediaCodec),
            ) {
                Text(text = str(R.string.common_38))
            }
            Button(
                onClick = checkUpdate,
                modifier = Modifier.touchClickable(onClick = checkUpdate),
            ) {
                Text(text = str(R.string.info_setting_10))
            }
        }
    }
}

/** 一行资讯：左边固定宽度的灰色标签，右边白色数值，所有行的数值对齐。 */
@Composable
private fun InfoRow(
    label: String,
    value: String,
) {
    Row {
        Text(
            text = label,
            modifier = Modifier.width(120.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
