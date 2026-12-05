package dev.frost819.newbv.app.util

import android.icu.text.Transliterator
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import dev.frost819.newbv.data.datastore.AppLanguage

/**
 * 繁體 → 简体 轉換。
 *
 * 介面文字本身係繁體；揀咗「简体中文」就喺顯示前用系統 ICU 嘅 Traditional-Simplified 規則直接轉。
 * ICU Transliterator 要 Android 10（API 29）先有，舊版本唔支援就唔提供呢個選項。
 */
object ChineseScript {
    /** 而家係咪顯示簡體。由 MainActivity 跟 Prefs 同步。 */
    @Volatile
    var simplified: Boolean = false

    val isSupported: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            runCatching { transliterator() != null }.getOrDefault(false)
    }

    private var cached: Any? = null

    private fun transliterator(): Transliterator? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        cached?.let { return it as Transliterator }
        val t =
            runCatching { Transliterator.getInstance("Traditional-Simplified") }.getOrNull()
                ?: Transliterator.getInstance("Hant-Hans")
        return t.also { cached = it }
    }

    private val cache = LruCache<String, String>(1024)

    /** 有需要就將 [text] 轉做簡體；否則原樣返回。 */
    fun convert(text: String): String {
        if (!simplified || text.isEmpty() || !isSupported) return text
        if (text.none { it.code >= 0x3400 }) return text
        cache.get(text)?.let { return it }
        val out =
            synchronized(this) {
                runCatching { transliterator()?.transliterate(text) }.getOrNull()
            } ?: text
        cache.put(text, out)
        return out
    }

    /** 轉 AnnotatedString：長度唔變就保留原有樣式，否則只保留文字。 */
    fun convert(text: AnnotatedString): AnnotatedString {
        if (!simplified) return text
        val converted = convert(text.text)
        if (converted == text.text) return text
        if (converted.length != text.text.length) return AnnotatedString(converted)
        return AnnotatedString(converted, text.spanStyles, text.paragraphStyles)
    }
}

/** 當前介面語言；改變時令所有文字重新組合。 */
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.Traditional }
