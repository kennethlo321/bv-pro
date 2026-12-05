package dev.frost819.newbv.biliapi.util

/**
 * bili-api 內會顯示畀用戶睇嘅文字。
 *
 * 呢個模組係純 JVM，冇 Android 字串資源；app 啟動時（Application.onCreate）用當前語言嘅資源覆寫 [lookup]。
 * 預設值係繁體，畀單元測試用。
 */
object BiliText {
    enum class Key(val fallback: String) {
        UnknownUser("未知使用者"),
        RiskControl("觸發風控，請稍後再試或更換API 類型"),
        Quality240("240P 極速"),
        Quality360("360P 流暢"),
        Quality480("480P 清晰"),
        DolbyVision("杜比視界"),
        AccountNotSupported("目前帳號無法登入"),
        AddToViewFailed("新增到稍後再看失敗：%1\$s"),
        DeleteToViewFailed("刪除稍後再看失敗：%1\$s"),
        CommentLikeFailed("評論點讚失敗"),
    }

    @Volatile
    var lookup: (Key) -> String = { it.fallback }

    operator fun get(key: Key): String = lookup(key)

    fun format(
        key: Key,
        vararg args: Any?,
    ): String = String.format(java.util.Locale.ROOT, lookup(key), *args)
}
