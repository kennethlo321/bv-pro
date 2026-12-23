package dev.frost819.newbv.biliapi.http.util

import dev.frost819.newbv.biliapi.http.entity.RiskControlException
import dev.frost819.newbv.biliapi.util.BiliText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private const val VOUCHER_KEY = "v_voucher"

/**
 * 服务器要求验证时，返回码仍是 0，只是 data 里换成一个 `v_voucher`；不处理就会被当成「没有内容」。
 *
 * 先做一次文本查找，正常响应不必为此多解析一遍 JSON（播放地址响应可达上百 KB）。
 *
 * @param rawText 完整响应文本
 * @throws RiskControlException 命中风控
 */
internal fun throwIfRiskControlled(
    json: Json,
    rawText: String,
) {
    if (!rawText.contains(VOUCHER_KEY)) return
    val data = (json.parseToJsonElement(rawText) as? JsonObject)?.get("data")
    if (data is JsonObject && VOUCHER_KEY in data) {
        throw RiskControlException(BiliText[BiliText.Key.RiskControl])
    }
}
