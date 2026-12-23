package dev.frost819.newbv.biliapi.http.util

import io.ktor.client.HttpClientConfig
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpMethod
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.coroutines.cancellation.CancellationException

/** 失败后最多再试的次数。 */
internal const val BILI_MAX_RETRIES = 2

/**
 * B 站接口统一的失败重试策略。
 *
 * - 根本连不上（域名解析失败、连接被拒、无路由）：任何请求都重试——请求没送达服务器，重发是安全的。
 * - 超时、连接中途断开等其余网络异常（不含 SSL 错误）：只重试 GET。POST（点赞、投币、发弹幕）
 *   可能已经在服务器生效，只是没收到回应，重发会重复执行。
 * - 服务器 5xx：只重试 GET，理由同上。
 * - 协程取消与非 I/O 异常（如反序列化错误、SSL 校验失败）：不重试。
 *
 * 等待时间按指数递增（约 0.5 秒、1 秒），上限 3 秒，避免电视上用户久等。
 */
fun HttpClientConfig<*>.installBiliRetry() {
    install(HttpRequestRetry) {
        maxRetries = BILI_MAX_RETRIES
        retryOnExceptionIf { request, cause -> shouldRetryOnException(request.method, cause) }
        retryIf { request, response -> request.method == HttpMethod.Get && response.status.value in 500..599 }
        exponentialDelay(base = 2.0, baseDelayMs = 500, maxDelayMs = 3_000)
    }
}

/** 某个异常是否值得重试（独立出来便于单元测试）。 */
internal fun shouldRetryOnException(
    method: HttpMethod,
    cause: Throwable,
): Boolean =
    when {
        cause is CancellationException && cause !is HttpRequestTimeoutException -> false
        cause.isTimeout() -> method == HttpMethod.Get
        cause is SSLException -> false
        cause is ConnectException || cause is UnknownHostException || cause is NoRouteToHostException -> true
        cause is IOException -> method == HttpMethod.Get
        else -> false
    }

private fun Throwable.isTimeout(): Boolean =
    this is HttpRequestTimeoutException ||
        this is ConnectTimeoutException ||
        this is SocketTimeoutException ||
        this is io.ktor.client.network.sockets.SocketTimeoutException
