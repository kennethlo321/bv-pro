package dev.frost819.newbv.app.util

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import dev.frost819.newbv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private const val MAX_REDIRECTS = 5
    private const val PROGRESS_THROTTLE_MS = 100L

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
    private val _prompt = MutableStateFlow<Result.Available?>(null)

    /**
     * 而家要問用家嘅更新，冇就係 null。成個 app 得 MainActivity 一個彈窗睇住佢，
     * 所以開 app 嘅自動檢查同設定頁嘅「檢查更新」唔會疊埋兩個。
     */
    val prompt: StateFlow<Result.Available?> = _prompt.asStateFlow()

    /** 彈窗問用家裝唔裝 [update]。 */
    fun offer(update: Result.Available) {
        _prompt.value = update
    }

    /** 收起彈窗：用家揀咗稍後，或者已經交咗俾系統安裝。 */
    fun closePrompt() {
        _prompt.value = null
    }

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
                    val version = json.optString("tag_name").trim().trimStart('v', 'V').trim()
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

    /** 用家自己撳「檢查更新」。查到就當今日檢查過，自動檢查唔會再彈一次。 */
    suspend fun checkNow(
        context: Context,
        currentVersion: String,
    ): Result {
        val result = check(currentVersion)
        if (result != Result.Failed && result != Result.NotConfigured) {
            prefs(context).edit { putInt(KEY_LAST_CHECK_DAY, todayKey()) }
        }
        return result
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
        val prefs = prefs(context)
        val today = todayKey()
        if (prefs.getInt(KEY_LAST_CHECK_DAY, 0) == today) return null
        val result = check(currentVersion)
        // 等緊結果嗰陣，用家可能已經喺設定頁自己檢查過
        if (prefs.getInt(KEY_LAST_CHECK_DAY, 0) == today) return null
        if (result != Result.Failed) prefs.edit { putInt(KEY_LAST_CHECK_DAY, today) }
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
                // GitHub 會 302 去下載伺服器，手動跟轉址以支援多層轉址並確保連線釋放
                var conn = open(update.assetUrl, "application/octet-stream", followRedirects = false)
                var tmpFile: File? = null
                try {
                    var redirects = 0
                    while (conn.responseCode in 300..399 && redirects < MAX_REDIRECTS) {
                        val location = conn.getHeaderField("Location") ?: return@runCatching null
                        conn.disconnect()
                        conn =
                            (URL(location).openConnection() as HttpURLConnection).apply {
                                connectTimeout = TIMEOUT_MS
                                readTimeout = TIMEOUT_MS
                                instanceFollowRedirects = false
                            }
                        redirects++
                    }
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                    val total = conn.contentLength.toLong()
                    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val targetFile = File(dir, "update.apk")
                    val staging = File(dir, "update.apk.tmp").also { tmpFile = it }
                    var done = 0L
                    var lastReportedPct = -1
                    var lastReportAtMs = 0L
                    conn.inputStream.use { input ->
                        staging.outputStream().use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                done += n
                                val now = System.currentTimeMillis()
                                if (total > 0) {
                                    val ratio = (done.toFloat() / total).coerceIn(0f, 1f)
                                    val pct = (ratio * 100).toInt()
                                    if (pct != lastReportedPct && (now - lastReportAtMs >= PROGRESS_THROTTLE_MS || pct >= 100)) {
                                        lastReportedPct = pct
                                        lastReportAtMs = now
                                        onProgress(ratio)
                                    }
                                } else if (now - lastReportAtMs >= PROGRESS_THROTTLE_MS) {
                                    lastReportAtMs = now
                                    onProgress(-1f)
                                }
                            }
                        }
                    }
                    // 校驗下載完整：已知總長時必須位元組數完全吻合，且檔案非空
                    if (done <= 0L || (total > 0L && done != total)) {
                        staging.delete()
                        return@runCatching null
                    }
                    if (!staging.renameTo(targetFile)) {
                        staging.delete()
                        return@runCatching null
                    }
                    tmpFile = null
                    targetFile
                } catch (t: Throwable) {
                    tmpFile?.delete()
                    throw t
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
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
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

    /**
     * 逐段比較數字版本（`2.0.1` > `2.0`），並正確處理預發布後綴（`2.1` > `2.1-beta1`）。
     */
    internal fun compareVersions(
        a: String,
        b: String,
    ): Int {
        val (aCore, aPre) = splitVersion(a)
        val (bCore, bPre) = splitVersion(b)
        val pa = aCore.split('.').map { it.toIntOrNull() ?: 0 }
        val pb = bCore.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val c = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return when {
            aPre == null && bPre == null -> 0
            aPre == null -> 1
            bPre == null -> -1
            else -> aPre.compareTo(bPre, ignoreCase = true)
        }
    }

    private fun splitVersion(version: String): Pair<String, String?> {
        val trimmed = version.trim().trimStart('v', 'V').trim()
        val idx = trimmed.indexOf('-')
        return if (idx < 0) {
            trimmed to null
        } else {
            trimmed.substring(0, idx) to trimmed.substring(idx + 1).ifBlank { null }
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun todayKey(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
    }

    private fun open(
        url: String,
        accept: String,
        followRedirects: Boolean = true,
    ): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = followRedirects
            setRequestProperty("Accept", accept)
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
}
