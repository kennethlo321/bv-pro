package dev.frost819.newbv.player

import androidx.media3.common.PlaybackException
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException

/** [isTransientNetworkError] 的单元测试：哪些错误值得原线路重试一次。 */
class TransientNetworkErrorTest {
    @Test
    fun `connection failure and timeout codes are transient`() {
        listOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_TIMEOUT,
        ).forEach { code ->
            assertThat(isTransientNetworkError(code, null)).isTrue()
        }
    }

    @Test
    fun `bad http status is not transient`() {
        assertThat(isTransientNetworkError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, null)).isFalse()
    }

    @Test
    fun `socket timeout or reset in the cause chain is transient`() {
        assertThat(isTransientNetworkError(null, IOException(SocketTimeoutException()))).isTrue()
        assertThat(isTransientNetworkError(null, IOException(SocketException("reset")))).isTrue()
    }

    @Test
    fun `plain io error is not transient`() {
        assertThat(isTransientNetworkError(null, IOException("source error"))).isFalse()
    }
}
