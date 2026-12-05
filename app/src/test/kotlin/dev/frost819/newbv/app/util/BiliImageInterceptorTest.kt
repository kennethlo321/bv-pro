package dev.frost819.newbv.app.util

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * [BiliImageInterceptor.thumbnailUrl] 的单元测试。
 *
 * 验证只对 B 站 CDN 的静态图片追加缩放参数，宽度按步长取整，其余地址保持原样。
 */
class BiliImageInterceptorTest {
    @Test
    fun `hdslb 封面追加按步长取整的宽度`() {
        val url = "https://i0.hdslb.com/bfs/archive/abc.jpg"
        assertThat(BiliImageInterceptor.thumbnailUrl(url, 400)).isEqualTo("$url@480w.webp")
        assertThat(BiliImageInterceptor.thumbnailUrl(url, 480)).isEqualTo("$url@480w.webp")
        assertThat(BiliImageInterceptor.thumbnailUrl(url, 1)).isEqualTo("$url@160w.webp")
    }

    @Test
    fun `http 地址与 png 同样处理`() {
        val url = "http://i2.hdslb.com/bfs/face/x.png"
        assertThat(BiliImageInterceptor.thumbnailUrl(url, 100)).isEqualTo("$url@160w.webp")
    }

    @Test
    fun `已有参数的地址不处理`() {
        assertThat(BiliImageInterceptor.thumbnailUrl("https://i0.hdslb.com/bfs/a.jpg@100w.webp", 400)).isNull()
        assertThat(BiliImageInterceptor.thumbnailUrl("https://i0.hdslb.com/bfs/a.jpg?x=1", 400)).isNull()
    }

    @Test
    fun `非 B 站域名或动图不处理`() {
        assertThat(BiliImageInterceptor.thumbnailUrl("https://example.com/a.jpg", 400)).isNull()
        assertThat(BiliImageInterceptor.thumbnailUrl("https://i0.hdslb.com/bfs/a.gif", 400)).isNull()
    }

    @Test
    fun `宽度无效或过大时不处理`() {
        val url = "https://i0.hdslb.com/bfs/archive/abc.jpg"
        assertThat(BiliImageInterceptor.thumbnailUrl(url, 0)).isNull()
        assertThat(BiliImageInterceptor.thumbnailUrl(url, 1920)).isNull()
    }
}
