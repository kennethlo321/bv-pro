package dev.frost819.newbv.app.util

import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.size.Dimension

/**
 * B 站图片缩略图拦截器。
 *
 * B 站 CDN（`*.hdslb.com`）支持在图片地址后追加 `@{宽}w.webp` 获取缩放后的 WebP。
 * 卡片封面在电视上通常只占 300～500 像素宽，直接加载原图（常见 1280 宽以上的 JPG）
 * 会浪费带宽、内存和解码时间，滚动列表时最明显。
 *
 * 只处理：hdslb.com 域名、静态图片后缀、地址中尚无 `@` 参数、已知目标宽度的请求。
 * 只指定宽度、不裁剪，因此对任何 [coil3.request.ImageRequest] 的 ContentScale 都安全。
 */
class BiliImageInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = chain.request.data as? String ?: return chain.proceed()
        val width = (chain.size.width as? Dimension.Pixels)?.px ?: return chain.proceed()
        val resized = thumbnailUrl(url, width) ?: return chain.proceed()
        return chain.withRequest(chain.request.newBuilder().data(resized).build()).proceed()
    }

    /** 缩略图地址计算，独立出来便于单元测试。 */
    companion object {
        /** 宽度按此步长向上取整，让相近尺寸的卡片共用同一份缓存。 */
        private const val WIDTH_STEP = 160

        /** 超过此宽度不再缩放（全屏背景等场景直接用原图）。 */
        private const val MAX_WIDTH = 1920

        private val STATIC_IMAGE = Regex("""\.(jpe?g|png|webp)$""", RegexOption.IGNORE_CASE)

        /**
         * 返回 [url] 的缩略图地址；不适用时返回 null。
         *
         * @param url 原始图片地址
         * @param widthPx 目标显示宽度（像素）
         */
        fun thumbnailUrl(
            url: String,
            widthPx: Int,
        ): String? {
            if (widthPx <= 0 || widthPx >= MAX_WIDTH) return null
            if ('@' in url || '?' in url) return null
            val host = url.substringAfter("://", "").substringBefore('/')
            if (!host.endsWith("hdslb.com")) return null
            if (!STATIC_IMAGE.containsMatchIn(url)) return null
            val step = ((widthPx + WIDTH_STEP - 1) / WIDTH_STEP) * WIDTH_STEP
            return "$url@${step}w.webp"
        }
    }
}
