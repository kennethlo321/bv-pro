package dev.frost819.newbv.app.util

import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.biliapi.http.entity.BiliApiException
import dev.frost819.newbv.biliapi.http.entity.RiskControlException
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * [toPlaybackLoadErrorMessage] 的单元测试。
 *
 * 保证播放数据加载失败时不再把英文异常信息直接丢给用户，且能识别被包装过的底层原因。
 */
class LoadErrorMessagesTest {
    @Test
    fun `risk control exception maps to risk control message`() {
        val error = RiskControlException("請求過於頻繁")

        assertThat(error.toPlaybackLoadErrorMessage()).isEqualTo("觸發風控限制，請稍後再試")
    }

    @Test
    fun `io exception maps to network message`() {
        assertThat(IOException("Connection reset").toPlaybackLoadErrorMessage())
            .isEqualTo("網路異常，請檢查網路後重試")
        assertThat(SocketTimeoutException("timeout").toPlaybackLoadErrorMessage())
            .isEqualTo("網路異常，請檢查網路後重試")
    }

    @Test
    fun `wrapped io exception maps to network message`() {
        // Given: 仓库层常见包装（业务异常包着底层 IO）
        val error = IllegalStateException("load failed", SocketTimeoutException("timeout"))

        // Then
        assertThat(error.toPlaybackLoadErrorMessage()).isEqualTo("網路異常，請檢查網路後重試")
    }

    @Test
    fun `wrapped risk control exception wins over network detection`() {
        val error = RuntimeException("wrapped", RiskControlException("風控"))

        assertThat(error.toPlaybackLoadErrorMessage()).isEqualTo("觸發風控限制，請稍後再試")
    }

    @Test
    fun `unknown exception maps to load failure message`() {
        assertThat(IllegalStateException("boom").toPlaybackLoadErrorMessage())
            .isEqualTo("影片源載入失敗，請稍後重試")
    }

    @Test
    fun `server refusal shows the server's own reason`() {
        val error = RuntimeException("wrapped", BiliApiException(-10403, "抱歉您所在地区不可观看！"))

        assertThat(error.toPlaybackLoadErrorMessage()).isEqualTo("抱歉您所在地区不可观看！")
    }

    @Test
    fun `server refusal without readable text keeps the general message`() {
        listOf("", "0", "Forbidden", null).forEach { message ->
            assertThat(BiliApiException(-403, message).toPlaybackLoadErrorMessage())
                .isEqualTo("影片源載入失敗，請稍後重試")
        }
        assertThat(BiliApiException(-404, "啥都木有").toPlaybackLoadErrorMessage())
            .isEqualTo("影片源載入失敗，請稍後重試")
    }

    @Test
    fun `cyclic cause chain does not hang`() {
        // Given: 互相引用形成的环（防御性用例，避免回溯死循环）
        val first = IllegalStateException("first")
        val second = IllegalStateException("second")
        first.initCause(second)
        second.initCause(first)

        // Then
        assertThat(first.toPlaybackLoadErrorMessage()).isEqualTo("影片源載入失敗，請稍後重試")
    }
}
