package dev.frost819.newbv.app.util

import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.biliapi.entity.video.VideoShot
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

/** 缩略图数据不完整或下载失败时不显示预览，且不会崩溃或不停重试。 */
class VideoShotImageCacheTest {
    private var downloads = 0
    private var now = 1_000L
    private val cache =
        VideoShotImageCache(
            download = {
                downloads++
                throw java.io.IOException("offline")
            },
            decode = { null },
            clock = { now },
        )

    private fun shot(
        times: List<Int>,
        images: List<String> = listOf("u"),
        cells: Int = 10,
    ) = VideoShot(times.map { it.toUShort() }, images, cells, cells, 160, 90)

    @Test
    fun `incomplete data gives no preview`() =
        runBlocking {
            assertThat(shot(emptyList()).getSpriteFrame(5, cache)).isNull()
            assertThat(shot(listOf(1, 2), images = emptyList()).getSpriteFrame(5, cache)).isNull()
            assertThat(shot(listOf(1, 2), cells = 0).getSpriteFrame(5, cache)).isNull()
            assertThat(downloads).isEqualTo(0)
        }

    @Test
    fun `failed download is not repeated at once`() =
        runBlocking {
            val shot = shot(listOf(1, 2, 3))
            repeat(20) { assertThat(shot.getSpriteFrame(it, cache)).isNull() }
            assertThat(downloads).isEqualTo(1)

            now += 6_000
            assertThat(shot.getSpriteFrame(2, cache)).isNull()
            assertThat(downloads).isEqualTo(2)
        }
}
