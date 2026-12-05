package dev.frost819.newbv.player.impl.exo

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/**
 * 把「读到文件尾」的媒体请求拆成固定大小的分段请求，对播放器仍呈现为一条连续的数据流。
 *
 * 原因：B 站的 Akamai 线路（`upos-hz-mirrorakam.akamaized.net`）对超过约 32 MB 的
 * `Range`（包括开区间 `bytes=0-`）一律回 `403 Access Denied`，而 media3 打开 `.m4s`
 * 时用的正是开区间。于是只要 B 站把 Akamai 排在第一位、文件又大于 32 MB，首次播放
 * 必定 403，要等换线才能播。改成每段 [chunkSize] 字节的闭区间后，Akamai 正常回 206，
 * 其他线路（如 cosov）也照常工作。
 *
 * 规则：
 * - 首段用闭区间请求；若服务器回 206 并在 `Content-Range` 给出文件总长，就按总长计算
 *   结尾，读完一段自动接着请求下一段。
 * - 拿不到总长（服务器忽略 Range 回 200 等）就不再续段，读到上游结束为止，行为与不分段相同。
 * - HLS 播放列表（`.m3u8`）与 FLV 直播流不分段，原样透传。
 *
 * @param upstream 实际发请求的数据源（OkHttpDataSource）
 * @param chunkSize 每段字节数
 */
@OptIn(UnstableApi::class)
internal class ChunkedRangeDataSource(
    private val upstream: DataSource,
    private val chunkSize: Long = DEFAULT_CHUNK_SIZE,
) : DataSource {
    private var spec: DataSpec? = null

    /** 下一个要读的字节在文件中的绝对位置。 */
    private var nextPosition = 0L

    /** 要读到的绝对结尾（不含）；未知时为 [C.LENGTH_UNSET]。 */
    private var endPosition = UNSET

    /** 本次打开是否启用分段。 */
    private var chunked = false

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        nextPosition = dataSpec.position
        val requestedEnd = if (dataSpec.length == UNSET) UNSET else dataSpec.position + dataSpec.length
        chunked = isChunkable(dataSpec.uri) && (requestedEnd == UNSET || requestedEnd - nextPosition > chunkSize)
        if (!chunked) {
            endPosition = requestedEnd
            return upstream.open(dataSpec)
        }

        endPosition = requestedEnd
        openChunk()
        if (endPosition == UNSET) {
            endPosition = documentSizeOf(contentRangeHeader())
        }
        if (endPosition == UNSET) {
            // 拿不到总长（服务器不支持 Range 等）：放弃分段，用原请求重新打开，避免读完首段就被当成文件结尾
            upstream.close()
            chunked = false
            return upstream.open(dataSpec)
        }
        return endPosition - dataSpec.position
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        if (endPosition != UNSET && nextPosition >= endPosition) return C.RESULT_END_OF_INPUT
        var read = upstream.read(buffer, offset, length)
        // 当前段读完但文件还没完：接着请求下一段
        var guard = 0
        while (read == C.RESULT_END_OF_INPUT && chunked && endPosition != UNSET && nextPosition < endPosition && guard++ < MAX_EMPTY_CHUNKS) {
            upstream.close()
            openChunk()
            read = upstream.read(buffer, offset, length)
        }
        if (read > 0) nextPosition += read
        return read
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        spec = null
        upstream.close()
    }

    /** 从 [nextPosition] 打开下一段闭区间请求，返回上游给出的长度。 */
    private fun openChunk(): Long {
        val base = checkNotNull(spec)
        val remaining = if (endPosition == UNSET) chunkSize else minOf(chunkSize, endPosition - nextPosition)
        val chunkSpec =
            base
                .buildUpon()
                .setPosition(nextPosition)
                .setLength(remaining)
                .build()
        return upstream.open(chunkSpec)
    }

    private fun contentRangeHeader(): String? =
        upstream.responseHeaders.entries
            .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
            ?.value
            ?.firstOrNull()

    companion object {
        /** 每段 16 MB：Akamai 的上限约在 32 MB 到 64 MB 之间，留足余量。 */
        const val DEFAULT_CHUNK_SIZE = 16L * 1024 * 1024

        private const val UNSET = C.LENGTH_UNSET.toLong()

        /** 连续打开到空段的上限，防止服务器行为异常时死循环。 */
        private const val MAX_EMPTY_CHUNKS = 3

        private val CONTENT_RANGE_TOTAL = Regex("""bytes\s+\d+-\d+/(\d+)""",RegexOption.IGNORE_CASE)

        /** 从 `Content-Range: bytes 0-99/1000` 取出文件总长；格式不对或总长未知（`*`）时返回 [C.LENGTH_UNSET]。 */
        internal fun documentSizeOf(contentRange: String?): Long =
            contentRange
                ?.let { CONTENT_RANGE_TOTAL.find(it.trim()) }
                ?.groupValues
                ?.get(1)
                ?.toLongOrNull()
                ?: UNSET

        /** HLS 播放列表与 FLV 直播流不分段。 */
        internal fun isChunkable(uri: Uri): Boolean {
            val path = uri.path ?: return true
            val lower = path.lowercase()
            return !lower.endsWith(".m3u8") && !lower.endsWith(".flv")
        }
    }
}

/** 为 [upstream] 创建的每个数据源套上 [ChunkedRangeDataSource]。 */
@OptIn(UnstableApi::class)
internal class ChunkedRangeDataSourceFactory(
    private val upstream: DataSource.Factory,
    private val chunkSize: Long = ChunkedRangeDataSource.DEFAULT_CHUNK_SIZE,
) : DataSource.Factory {
    override fun createDataSource(): DataSource = ChunkedRangeDataSource(upstream.createDataSource(), chunkSize)
}
