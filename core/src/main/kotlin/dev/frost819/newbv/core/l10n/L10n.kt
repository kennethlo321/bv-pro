package dev.frost819.newbv.core.l10n

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import java.util.Locale

/**
 * 介面文字（字串資源）。
 *
 * - 簡體放 `res/values`，繁體放 `res/values-zh-rTW`；用 app 內「語言」設定揀，唔跟系統語言。
 * - [init] 喺 Application 啟動時調用；MainActivity 用 [wrap] 包住自己嘅 Context。
 * - 換語言要重新啟動 app（見 MainActivity），所以一次性初始化嘅文字（例如 enum 名）都會跟住變。
 * - JVM 單元測試冇 Android 資源，可以用 [testLookup] 代替。
 */
object L10n {
    @Volatile
    private var context: Context? = null

    /** 單元測試用：直接由資源 id 攞文字。 */
    @Volatile
    var testLookup: ((Int) -> String)? = null

    fun locale(simplified: Boolean): Locale = if (simplified) Locale.SIMPLIFIED_CHINESE else Locale.TRADITIONAL_CHINESE

    /** 返回用指定語言讀資源嘅 Context。 */
    fun wrap(
        base: Context,
        simplified: Boolean,
    ): Context {
        val locale = locale(simplified)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    fun init(
        appContext: Context,
        simplified: Boolean,
    ) {
        context = wrap(appContext, simplified)
    }

    fun get(
        @StringRes id: Int,
        vararg args: Any?,
    ): String {
        testLookup?.let { lookup ->
            val pattern = lookup(id)
            return if (args.isEmpty()) pattern else String.format(Locale.ROOT, pattern, *args)
        }
        val res = checkNotNull(context) { "L10n not initialised" }.resources
        return if (args.isEmpty()) res.getString(id) else res.getString(id, *args)
    }
}

/** 讀介面文字：`str(R.string.xxx)`、`str(R.string.xxx, arg1, …)`。 */
fun str(
    @StringRes id: Int,
    vararg args: Any?,
): String = L10n.get(id, *args)
