package dev.frost819.newbv.app.util

import android.content.Context
import android.content.Intent
import kotlin.system.exitProcess

/**
 * 重新啟動 app（例如改咗介面語言）。
 *
 * 由主畫面重新開過，再結束現有進程，令一次性初始化嘅文字都用返新語言。
 */
fun Context.restartApp() {
    val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
    val component = launch.component ?: return
    startActivity(Intent.makeRestartActivityTask(component))
    exitProcess(0)
}
