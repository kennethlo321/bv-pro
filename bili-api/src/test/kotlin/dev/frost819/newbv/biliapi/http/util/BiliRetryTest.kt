package dev.frost819.newbv.biliapi.http.util

import com.google.common.truth.Truth.assertThat
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpMethod
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.coroutines.cancellation.CancellationException

/** [shouldRetryOnException] 的单元测试：没送达的请求都重试，可能已送达的只重试 GET，取消不重试。 */
class BiliRetryTest {
    @Test
    fun `request that never reached the server is retried for any method`() {
        listOf(
            java.net.ConnectException("refused"),
            java.net.UnknownHostException("api.bilibili.com"),
            java.net.NoRouteToHostException(),
        ).forEach {
            assertThat(shouldRetryOnException(HttpMethod.Get, it)).isTrue()
            assertThat(shouldRetryOnException(HttpMethod.Post, it)).isTrue()
        }
    }

    /** 投币等请求可能已生效，只是回应没收到：重发会多投一次。 */
    @Test
    fun `connection lost midway is retried for GET only`() {
        assertThat(shouldRetryOnException(HttpMethod.Get, IOException("reset"))).isTrue()
        assertThat(shouldRetryOnException(HttpMethod.Post, IOException("reset"))).isFalse()
        assertThat(shouldRetryOnException(HttpMethod.Post, java.net.SocketException("Connection reset"))).isFalse()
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
