package dev.frost819.newbv.app.ui.component.dialog

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.frost819.newbv.BuildConfig
import dev.frost819.newbv.app.ui.component.GlassButton as Button
import dev.frost819.newbv.app.ui.component.GlassOutlinedButton as OutlinedButton
import androidx.tv.material3.Text
import dev.frost819.newbv.app.util.AppUpdater
import dev.frost819.newbv.core.focus.touchClickable
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * 有新版本時嘅彈窗：「立即更新」下載 APK 再交俾系統安裝，「稍後」關閉。
 * 下載期間顯示進度；關閉彈窗會取消下載。
 */
@Composable
fun UpdateDialog(
    update: AppUpdater.Result.Available,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    // 快取已下載嘅 APK，避免授權「安裝未知應用程式」返嚟後要重新下載
    var downloadedApk by remember { mutableStateOf<File?>(null) }

    val dismiss: () -> Unit = {
        job?.cancel()
        onDismiss()
    }
    val start: () -> Unit = {
        val cached = downloadedApk?.takeIf { it.exists() && it.length() > 0L }
        if (cached != null) {
            status = if (AppUpdater.install(context, cached)) null else str(R.string.update_dialog_2)
        } else if (job?.isActive != true) {
            status = null
            progress = 0f
            job =
                scope.launch {
                    val apk = AppUpdater.download(context.applicationContext, update) { p -> progress = p }
                    progress = null
                    if (apk != null) downloadedApk = apk
                    status =
                        when {
                            apk == null -> str(R.string.update_dialog_1)
                            AppUpdater.install(context, apk) -> null
                            else -> str(R.string.update_dialog_2)
                        }
                }
        }
    }

    val p = progress
    val body =
        when {
            p != null && p >= 0f -> str(R.string.update_dialog_3, (p * 100).toInt())
            p != null -> str(R.string.update_dialog_4)
            status != null -> status!!
            else ->
                buildString {
                    append(str(R.string.update_dialog_5, BuildConfig.VERSION_NAME, update.version))
                    if (update.notes.isNotBlank()) {
                        append("\n\n")
                        append(update.notes.take(400))
                    }
                }
        }

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(text = str(R.string.update_dialog_6, update.version)) },
        text = { Text(text = body) },
        confirmButton = {
            Button(
                onClick = start,
                enabled = p == null,
                modifier = Modifier.touchClickable(onClick = start),
            ) {
                Text(text = if (status != null) str(R.string.common_10) else str(R.string.update_dialog_7))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = dismiss,
                modifier = Modifier.touchClickable(onClick = dismiss),
            ) {
                Text(text = str(R.string.update_dialog_8))
            }
        },
    )
}
