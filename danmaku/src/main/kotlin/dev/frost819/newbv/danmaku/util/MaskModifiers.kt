package dev.frost819.newbv.danmaku.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.caverock.androidsvg.SVG
import dev.frost819.newbv.biliapi.entity.danmaku.DanmakuMaskFrame
import dev.frost819.newbv.biliapi.entity.danmaku.DanmakuMobMaskFrame
import dev.frost819.newbv.biliapi.entity.danmaku.DanmakuWebMaskFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 一帧可直接绘制的蒙版。
 *
 * 位图会被 [DanmakuMaskRenderer] 重复使用，因此刻意不是 data class：
 * 每一帧都是新的实例，界面据此得知内容已变。
 */
class DanmakuMaskImage internal constructor(
    internal val image: ImageBitmap,
)

/**
 * 把蒙版帧解码成位图。
 *
 * 蒙版每秒可变几十次。解码在后台线程进行，位图轮流重复使用，
 * 不会每帧都在主线程解码并产生新的位图垃圾。
 * 同一实例只能由一个协程依次调用。
 */
class DanmakuMaskRenderer {
    /** 三张轮替：正在绘制的那张不会同时被改写。 */
    private val bitmaps = arrayOfNulls<Bitmap>(3)
    private var next = 0
    private var pixels = IntArray(0)

    /** 解码 [frame]；数据无效时返回 null（不应用蒙版）。 */
    suspend fun render(frame: DanmakuMaskFrame): DanmakuMaskImage? =
        withContext(Dispatchers.Default) {
            runCatching {
                when (frame) {
                    is DanmakuWebMaskFrame -> renderWeb(frame)
                    is DanmakuMobMaskFrame -> renderMob(frame)
                }
            }.getOrNull()
        }

    /** WebMask：SVG。 */
    private fun renderWeb(frame: DanmakuWebMaskFrame): DanmakuMaskImage {
        val svg = SVG.getFromString(frame.svg)
        val bitmap =
            bitmap(
                svg.documentWidth.toInt().coerceAtLeast(1),
                svg.documentHeight.toInt().coerceAtLeast(1),
            )
        bitmap.eraseColor(Color.TRANSPARENT)
        svg.renderToCanvas(Canvas(bitmap))
        return DanmakuMaskImage(bitmap.asImageBitmap())
    }

    /** MobMask：1bit/pixel（MSB first），0 = 显示弹幕，1 = 挖空。 */
    private fun renderMob(frame: DanmakuMobMaskFrame): DanmakuMaskImage {
        val count = frame.width * frame.height
        if (pixels.size != count) pixels = IntArray(count)
        val image = frame.image
        for (i in 0 until count) {
            val bit = (image[i shr 3].toInt() shr (7 - (i and 7))) and 1
            pixels[i] = if (bit == 1) Color.TRANSPARENT else Color.BLACK
        }
        val bitmap = bitmap(frame.width, frame.height)
        bitmap.setPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
        return DanmakuMaskImage(bitmap.asImageBitmap())
    }

    private fun bitmap(
        width: Int,
        height: Int,
    ): Bitmap {
        val index = next
        next = (next + 1) % bitmaps.size
        val old = bitmaps[index]
        if (old != null && old.width == width && old.height == height) return old
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmaps[index] = it }
    }
}

/**
 * 弹幕蒙版 Modifier：通过 saveLayer + [BlendMode.DstIn] 实现「挖空」，仅保留蒙版非透明区域的内容。
 *
 * [mask] 只在绘制阶段读取：换帧时只重绘弹幕层，不触发重组。
 *
 * @param videoAspectRatio 视频宽高比（如 1920/1080 ≈ 1.777），用于将蒙版对齐到视频区域
 * @param mask 当前蒙版，null 时不应用任何效果
 */
fun Modifier.danmakuMask(
    videoAspectRatio: Float,
    mask: () -> DanmakuMaskImage?,
): Modifier =
    drawWithContent {
        val image = mask()?.image
        if (image == null) {
            drawContent()
            return@drawWithContent
        }
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size), Paint())
            drawContent()

            val dstWidth: Float
            val dstHeight: Float
            if (videoAspectRatio > size.width / size.height) {
                dstWidth = size.width
                dstHeight = dstWidth / videoAspectRatio
            } else {
                dstHeight = size.height
                dstWidth = dstHeight * videoAspectRatio
            }
            drawImage(
                image = image,
                dstOffset = IntOffset(((size.width - dstWidth) / 2f).toInt(), ((size.height - dstHeight) / 2f).toInt()),
                dstSize = IntSize(dstWidth.toInt(), dstHeight.toInt()),
                blendMode = BlendMode.DstIn,
            )
            canvas.restore()
        }
    }
