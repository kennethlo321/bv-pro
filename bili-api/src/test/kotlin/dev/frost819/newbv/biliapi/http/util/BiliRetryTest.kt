package dev.frost819.newbv.biliapi.http.util

import com.google.common.truth.Truth.assertThat
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpMethod
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.coroutines.cancellation.CancellationException

/** [shouldRetryOnException] 的单元测试：超时只重试 GET，其余网络异常都重试，取消不重试。 */
class BiliRetryTest {
    @Test
    fun `network failure is retried for any method`() {
        assertThat(shouldRetryOnException(HttpMethod.Get, IOException("reset"))).isTrue()
        assertThat(shouldRetryOnException(HttpMethod.Post, IOException("reset"))).isTrue()
    }

    @Test
    fun `timeout is retried for GET only`() {
        val timeout = HttpRequestTimeoutException("https://api.bilibili.com/x", 10_000L)
        assertThat(shouldRetryOnException(HttpMethod.Get, timeout)).isTrue()
        assertThat(shouldRetryOnException(HttpMethod.Post, timeout)).isFalse()
        assertThat(shouldRetryOnException(HttpMethod.Get, SocketTimeoutException())).isTrue()
        assertThat(shouldRetryOnException(HttpMethod.Post, SocketTimeoutException())).isFalse()
    }

    @Test
    fun `cancellation is never retried`() {
        assertThat(shouldRetryOnException(HttpMethod.Get, CancellationException("left screen"))).isFalse()
    }

    @Test
    fun `non-network and SSL exceptions are not retried`() {
        assertThat(shouldRetryOnException(HttpMethod.Get, IllegalArgumentException("bad"))).isFalse()
        assertThat(shouldRetryOnException(HttpMethod.Post, IllegalArgumentException("bad"))).isFalse()
        assertThat(shouldRetryOnException(HttpMethod.Get, javax.net.ssl.SSLHandshakeException("cert"))).isFalse()
    }
}
