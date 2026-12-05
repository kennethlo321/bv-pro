package dev.frost819.newbv.player

/**
 * 播放器配置选项。
 *
 * @param userAgent 自定义 User-Agent，用于 HTTP 请求
 * @param referer 自定义 Referer，用于 B 站防盗链验证
 * @param enableSoftwareVideoDecoder 是否强制使用软件视频解码（用于不支持硬解的编码）
 * @param fastFailover 点播用：卡住的线路尽快报错（读取超时 [FAST_FAILOVER_READ_TIMEOUT_MS]、
 *   播放器内部只重试 1 次），交给上层原线路重试 / 换线 / 重新取地址。
 *   默认读取超时 10 秒、内部重试 3 次，线路卡死时要约 40 秒才报错。直播不开启。
 */
data class VideoPlayerOptions(
    val userAgent: String? = null,
    val referer: String? = null,
    val enableSoftwareVideoDecoder: Boolean = false,
    val fastFailover: Boolean = false,
)

/** [VideoPlayerOptions.fastFailover] 下媒体请求的读取超时（毫秒）。 */
const val FAST_FAILOVER_READ_TIMEOUT_MS = 6_000L

/** [VideoPlayerOptions.fastFailover] 下播放器对同一请求的内部重试次数。 */
const val FAST_FAILOVER_LOADABLE_RETRIES = 1
