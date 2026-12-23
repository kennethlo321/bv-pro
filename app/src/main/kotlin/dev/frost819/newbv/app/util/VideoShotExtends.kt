package dev.frost819.newbv.app.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.collection.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntRect
import dev.frost819.newbv.biliapi.entity.video.VideoShot
import dev.frost819.newbv.biliapi.http.BiliHttpApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap

/**
 * 取得指定时间点的缩略图帧。
 *
 * 通过二分查找定位最近的帧索引，计算该帧在大图网格中的位置，
 * 返回包含完整大图和子矩形区域的 [SpriteFrame]。
 *
 * @param time 目标时间（秒）
 * @param cache 大图下载与解码缓存
 * @return 缩略图帧信息；数据不完整或下载失败时为 null（不显示预览）
 */
suspend fun VideoShot.getSpriteFrame(
    time: Int,
    cache: VideoShotImageCache,
): SpriteFrame? {
    val singleImgCount = imageCountX * imageCountY
    if (times.isEmpty() || singleImgCount <= 0) return null
    val index = findClosestValueIndex(times, time.coerceIn(0, UShort.MAX_VALUE.toInt()).toUShort())
    val imagesIndex = index / singleImgCount
    val imageIndex = index % singleImgCount

    val url = images.getOrNull(imagesIndex) ?: return null
    val spriteSheet = cache.getImage(imagesIndex, url)?.asImageBitmap() ?: return null

    val cellWidth = spriteSheet.width / imageCountX
    val cellHeight = spriteSheet.height / imageCountY
    if (cellWidth == 0 || cellHeight == 0) return null

    val left = (imageIndex % imageCountX) * cellWidth
    val top = (imageIndex / imageCountX) * cellHeight

    return SpriteFrame(
        spriteSheet = spriteSheet,
        srcRect = IntRect(left, top, left + cellWidth, top + cellHeight),
    )
}

/**
 * 二分查找最接近目标值的索引。
 */
private fun findClosestValueIndex(
    array: List<UShort>,
    target: UShort,
): Int {
    var left = 0
    var right = array.size - 1
    while (left < right) {
        val mid = left + (right - left) / 2
        if (array[mid] < target) {
            left = mid + 1
        } else {
            right = mid
        }
    }
    return left
}

/**
 * 缩略图大图的下载与解码缓存。
 *
 * 拖动到某处才下载该处的大图：多数人看视频时并不拖动，没必要一开始就把几 MB 全部下载。
 * 下载在自己的作用域中进行，不会因按住方向键时位置不断变化而被取消重来。
 * 保留最近 3 张位图（RGB_565 以节省内存）和少量原始数据。使用完毕必须 [close]。
 */
class VideoShotImageCache(
    private val download: suspend (String) -> ByteArray = { BiliHttpApi.download(it) },
    private val decode: (ByteArray) -> Bitmap? = { BitmapFactory.decodeByteArray(it, 0, it.size, bitmapOptions) },
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bitmaps = LruCache<Int, Bitmap>(3)
    private val files =
        object : LruCache<Int, ByteArray>(MAX_FILE_BYTES) {
            override fun sizeOf(
                key: Int,
                value: ByteArray,
            ): Int = value.size
        }
    private val tasks = ConcurrentHashMap<Int, Deferred<Bitmap?>>()
    private val failedAt = ConcurrentHashMap<Int, Long>()

    companion object {
        private const val MAX_FILE_BYTES = 4 * 1024 * 1024

        /** 下载失败后隔这么久才再试，避免断网时每移动一格就重新请求。 */
        private const val RETRY_AFTER_MS = 5_000L

        private val bitmapOptions =
            BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
                inScaled = false
            }
    }

    /**
     * 取得第 [index] 张大图；未缓存则从 [url] 下载并解码。相同大图的并发请求共用同一个任务。
     *
     * @return 位图；下载或解码失败时为 null
     */
    suspend fun getImage(
        index: Int,
        url: String,
    ): Bitmap? {
        bitmaps.get(index)?.let { return it }
        failedAt[index]?.let { if (clock() - it < RETRY_AFTER_MS) return null }
        // 已结束的任务不再沿用：成功的在 bitmaps 里，失败的由上面的间隔控制
        val task =
            tasks[index]?.takeIf { it.isActive }
                ?: scope.async { load(index, url) }.also { tasks[index] = it }
        return try {
            task.await()
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive() // 调用方被取消则照常抛出，否则是缓存已关闭
            null
        }
    }

    private suspend fun load(
        index: Int,
        url: String,
    ): Bitmap? =
        try {
            val bytes = files.get(index) ?: download(url)
            val bitmap = decode(bytes) ?: error("not an image")
            files.put(index, bytes)
            bitmaps.put(index, bitmap)
            failedAt.remove(index)
            bitmap
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failedAt[index] = clock()
            null
        }

    /** 停止下载；之后不再使用本实例。 */
    fun close() {
        scope.cancel()
    }
}

/**
 * 缩略图帧信息。
 *
 * @property spriteSheet 完整的 sprite sheet 位图
 * @property srcRect 目标帧在 sprite sheet 中的矩形区域
 */
data class SpriteFrame(
    val spriteSheet: ImageBitmap,
    val srcRect: IntRect,
)
