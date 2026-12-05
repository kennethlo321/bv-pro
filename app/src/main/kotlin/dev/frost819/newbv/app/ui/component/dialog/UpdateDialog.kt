package dev.frost819.newbv.app.ui.component.dialog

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
import dev.frost819.newbv.app.ui.text.Text
import dev.frost819.newbv.app.util.AppUpdater
import dev.frost819.newbv.core.focus.touchClickable
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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

    val dismiss: () -> Unit = {
        job?.cancel()
        onDismiss()
    }
    val start: () -> Unit = {
        if (job?.isActive != true) {
            status = null
            progress = 0f
            job =
                scope.launch {
                    val apk = AppUpdater.download(context.applicationContext, update) { p -> progress = p }
                    progress = null
                    status =
                        when {
                            apk == null -> "下載失敗，請稍後再試"
                            AppUpdater.install(context, apk) -> null
                            else -> "請允許本應用程式安裝未知應用程式，然後再按「立即更新」"
                        }
                }
        }
    }

    val p = progress
    val body =
        when {
            p != null && p >= 0f -> "下載中… ${(p * 100).toInt()}%"
            p != null -> "下載中…"
            status != null -> status!!
            else ->
                buildString {
                    append("目前版本 ${BuildConfig.VERSION_NAME}，新版本 ${update.version}。")
                    if (update.notes.isNotBlank()) {
                        append("\n\n")
                        append(update.notes.take(400))
                    }
                }
        }

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(text = "發現新版本 ${update.version}") },
        text = { Text(text = body) },
        confirmButton = {
            Button(
                onClick = start,
                enabled = p == null,
                modifier = Modifier.touchClickable(onClick = start),
            ) {
                Text(text = if (status != null) "重試" else "立即更新")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = dismiss,
                modifier = Modifier.touchClickable(onClick = dismiss),
            ) {
                Text(text = "稍後")
            }
        },
    )
}
