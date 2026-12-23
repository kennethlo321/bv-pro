package dev.frost819.newbv.danmaku.util

import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.biliapi.entity.danmaku.DanmakuMaskFrame
import dev.frost819.newbv.biliapi.entity.danmaku.DanmakuMobMaskFrame
import dev.frost819.newbv.biliapi.entity.danmaku.DanmakuWebMaskFrame
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [DanmakuMaskRenderer] 的解码与位图复用，以及 [danmakuMask] 的绘制。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MaskModifiersRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val renderer = DanmakuMaskRenderer()

    private fun web(svg: String) = DanmakuWebMaskFrame(range = 0L until 1000L, svg = svg)

    private fun mob(
        width: Int,
        height: Int,
        vararg image: Int,
    ) = DanmakuMobMaskFrame(
        range = 0L until 1000L,
        width = width,
        height = height,
        image = image.map { it.toByte() }.toByteArray(),
    )

    private fun render(frame: DanmakuMaskFrame) = runBlocking { renderer.render(frame) }

    @Test
    fun `mob mask cuts out the set bits`() {
        val bitmap = render(mob(8, 2, 0b10101010, 0b11001100))!!.image.asAndroidBitmap()

        assertThat(bitmap.width).isEqualTo(8)
        assertThat(bitmap.height).isEqualTo(2)
        assertThat((0 until 4).map { bitmap.getPixel(it, 0) })
            .containsExactly(Color.TRANSPARENT, Color.BLACK, Color.TRANSPARENT, Color.BLACK)
            .inOrder()
        assertThat((0 until 4).map { bitmap.getPixel(it, 1) })
            .containsExactly(Color.TRANSPARENT, Color.TRANSPARENT, Color.BLACK, Color.BLACK)
            .inOrder()
    }

    @Test
    fun `bitmaps are reused after three frames`() {
        val images = (1..4).map { render(mob(8, 1, it))!! }

        val bitmaps = images.map { it.image.asAndroidBitmap() }
        assertThat(bitmaps[1]).isNotSameInstanceAs(bitmaps[0])
        assertThat(bitmaps[2]).isNotSameInstanceAs(bitmaps[0])
        assertThat(bitmaps[3]).isSameInstanceAs(bitmaps[0])
        // 每帧仍是新的实例，否则界面不会重绘
        assertThat(images[3]).isNotEqualTo(images[0])
    }

    @Test
    fun `web mask renders at the size of the svg`() {
        val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="10" height="6"><rect width="10" height="6" fill="black"/></svg>"""

        val image = render(web(svg))!!.image

        assertThat(image.width).isEqualTo(10)
        assertThat(image.height).isEqualTo(6)
    }

    @Test
    fun `broken data gives no mask`() {
        assertThat(render(web("<<<not svg>>>"))).isNull()
        assertThat(render(mob(100, 100, 1))).isNull()
    }

    @Test
    fun `mask is drawn for every aspect ratio and can change`() {
        var mask by mutableStateOf<DanmakuMaskImage?>(null)
        var ratio by mutableStateOf(1.77f)
        composeRule.setContent { Box(Modifier.size(100.dp).danmakuMask(ratio) { mask }) }
        composeRule.waitForIdle()

        listOf(2.0f, 1.0f, 0.5f).forEach {
            ratio = it
            mask = render(mob(8, 1, 0xF0))
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        }
        mask = null
        composeRule.waitForIdle()
    }
}
