package dev.frost819.newbv.app.util

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import dev.frost819.newbv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.coroutines.coroutineContext

/**
 * 應用更新：讀本 app 自己 GitHub 倉庫嘅最新 Release。
 *
 * - 倉庫：[BuildConfig.GITHUB_REPO]（`AppConfiguration.githubRepo`），公開倉庫，唔使 token。
 *   倉庫未公開或者仲未有 Release 時，GitHub 返回 404，當已經係最新版本。
 * - Release 嘅 tag（例如 `v2.0.1`）同目前版本名比較，大過先算有更新；APK 由 Release 附件下載。
 */
object AppUpdater {
    private const val PREFS = "app_updater"
    private const val KEY_LAST_CHECK_DAY = "last_check_day"
    private const val API = "https://api.github.com"
    private const val TIMEOUT_MS = 15_000

    sealed interface Result {
        /** 未設定更新來源（冇倉庫）。 */
        data object NotConfigured : Result

        /** 已經係最新版本。 */
        data object UpToDate : Result

        /** 有新版本。[assetUrl] 係 GitHub API 嘅附件網址。 */
        data class Available(
            val version: String,
            val assetUrl: String,
            val notes: String,
        ) : Result

        /** 檢查失敗（網絡等）。 */
        data object Failed : Result
    }

    private val repo get() = BuildConfig.GITHUB_REPO
    val isConfigured: Boolean get() = repo.isNotBlank()

    /** 檢查更新。 */
    suspend fun check(currentVersion: String): Result =
        withContext(Dispatchers.IO) {
            if (!isConfigured) return@withContext Result.NotConfigured
            runCatching {
                val conn = open("$API/repos/$repo/releases/latest", "application/vnd.github+json")
                try {
                    when (conn.responseCode) {
                        HttpURLConnection.HTTP_OK -> Unit
                        // 倉庫未公開或者仲未有任何 Release
                        HttpURLConnection.HTTP_NOT_FOUND -> return@runCatching Result.UpToDate
                        else -> return@runCatching Result.Failed
                    }
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val version = json.optString("tag_name").removePrefix("v").trim()
                    val assets = json.optJSONArray("assets")
                    var assetUrl: String? = null
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val a = assets.getJSONObject(i)
                            if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                                assetUrl = a.optString("url")
                                break
                            }
                        }
                    }
                    if (assetUrl.isNullOrBlank() || compareVersions(version, currentVersion) <= 0) {
                        Result.UpToDate
                    } else {
                        Result.Available(version, assetUrl, json.optString("body").trim())
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(Result.Failed)
        }

    /**
     * 每日第一次開 app 先檢查；今日已經成功檢查過就唔再問。
     * 檢查失敗唔記錄，下次開 app 會再試。只喺有新版本時返回結果。
     */
    suspend fun checkDaily(
        context: Context,
        currentVersion: String,
    ): Result.Available? {
        if (!isConfigured) return null
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = todayKey()
        if (prefs.getInt(KEY_LAST_CHECK_DAY, 0) == today) return null
        val result = check(currentVersion)
        if (result != Result.Failed) prefs.edit().putInt(KEY_LAST_CHECK_DAY, today).apply()
        return result as? Result.Available
    }

    /** 下載 APK 到快取，[onProgress] 收 0..1（大小未知時收 -1）。失敗返回 null。 */
    suspend fun download(
        context: Context,
        update: Result.Available,
        onProgress: (Float) -> Unit,
    ): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                // GitHub 會 302 去下載伺服器，HttpURLConnection 會自己跟
                val conn = open(update.assetUrl, "application/octet-stream")
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                    val total = conn.contentLength.toLong()
                    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val file = File(dir, "update.apk")
                    conn.inputStream.use { input ->
                        file.outputStream().use { output ->
                            val buf = ByteArray(64 * 1024)
                            var done = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                done += n
                                onProgress(if (total > 0) done.toFloat() / total else -1f)
                            }
                        }
                    }
                    file
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

    /**
     * 交俾系統安裝。Android 8+ 未允許「安裝未知應用程式」就先打開設定頁，返回 false。
     */
    fun install(
        context: Context,
        apk: File,
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val intent =
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updateprovider", apk)
        val intent =
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** 俾用家睇嘅結果文字。 */
    fun message(result: Result): String =
        when (result) {
            Result.NotConfigured -> str(R.string.app_updater_1)
            Result.UpToDate -> str(R.string.app_updater_2)
            is Result.Available -> str(R.string.app_updater_3, result.version)
            Result.Failed -> str(R.string.app_updater_4)
        }

    /** 逐段比較數字版本（`2.0.1` > `2.0`）；非數字部分當 0。 */
    internal fun compareVersions(
        a: String,
        b: String,
    ): Int {
        val pa = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val pb = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val c = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    private fun todayKey(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
    }

    private fun open(
        url: String,
        accept: String,
    ): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", accept)
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
}
