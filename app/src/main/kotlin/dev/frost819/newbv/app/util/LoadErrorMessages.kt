package dev.frost819.newbv.app.util

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import dev.frost819.newbv.biliapi.http.entity.BiliApiException
import dev.frost819.newbv.biliapi.http.entity.RiskControlException
import java.io.IOException

/** 异常链最多回溯层数（防异常链成环）。 */
private const val MAX_CAUSE_DEPTH = 8

/** 服务器返回码：找不到内容，附带的文字固定是「啥都木有」。 */
private const val NOT_FOUND = -404

/**
 * 「拿不到播放数据」类失败的用户提示。
 *
 * 覆盖播放前的数据加载链路：获取播放地址、直播流地址、房间信息等。
 * 与 `player` 模块的 `Throwable.toPlaybackErrorMessage()` 分工：
 * 那条负责播放器自身报出的错误（解码、音频、IO），这条负责前置的数据获取失败。
 */
fun Throwable.toPlaybackLoadErrorMessage(): String =
    when {
        isRiskControl() -> str(R.string.load_error_messages_1)
        hasCause<IOException>() -> str(R.string.load_error_messages_2)
        // 地区限制、大会员专享等：直接显示服务器给的原因，「稍后重试」只会让人白等
        else -> serverRefusal() ?: str(R.string.load_error_messages_3)
    }

/** 服务器拒绝请求时给出的原因；没有可读的文字、或只是笼统的「啥都木有」时为 null。 */
private fun Throwable.serverRefusal(): String? =
    findCause<BiliApiException>()
        ?.takeIf { it.code != NOT_FOUND }
        ?.message
        ?.trim()
        ?.takeIf { text -> text.any { Character.isIdeographic(it.code) } }

/** 是否被服务器风控拦截（请求过于频繁、需要验证等）。 */
fun Throwable.isRiskControl(): Boolean = hasCause<RiskControlException>()

/** 自身或原因链中是否存在指定类型的异常（还原被包装过的底层原因）。 */
private inline fun <reified T : Throwable> Throwable.hasCause(): Boolean = findCause<T>() != null

private inline fun <reified T : Throwable> Throwable.findCause(): T? {
    var current: Throwable? = this
    var depth = 0
    while (current != null && depth < MAX_CAUSE_DEPTH) {
        if (current is T) return current
        current = current.cause
        depth++
    }
    return null
}
