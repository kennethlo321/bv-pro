package dev.frost819.newbv.player.impl.exo

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * [ChunkedRangeDataSource] 的单元测试：用假上游模拟 CDN 的 Range 行为。
 */
class ChunkedRangeDataSourceTest {
    private val file = ByteArray(1000) { (it % 251).toByte() }

    /** 假 CDN：按 DataSpec 回对应字节；[maxRange] 模拟 Akamai「范围太大就拒绝」；[ignoreRange] 模拟回 200 整个文件。 */
    private class FakeCdn(
        private val file: ByteArray,
        private val maxRange: Long = Long.MAX_VALUE,
        private val ignoreRange: Boolean = false,
    ) : DataSource {
        val requests = mutableListOf<Pair<Long, Long>>()
        private var pos = 0
        private var end = 0
        private var headers = emptyMap<String, List<String>>()

        override fun addTransferListener(transferListener: TransferListener) = Unit

        override fun open(dataSpec: DataSpec): Long {
            requests += dataSpec.position to dataSpec.length
            if (ignoreRange) {
                pos = 0
                end = file.size
                headers = emptyMap()
                return file.size.toLong()
            }
            val wanted = if (dataSpec.length == C.LENGTH_UNSET.toLong()) file.size - dataSpec.position else dataSpec.length
            if (wanted > maxRange) throw java.io.IOException("403")
            pos = dataSpec.position.toInt()
            end = minOf(file.size, (dataSpec.position + wanted).toInt())
            headers = mapOf("Content-Range" to listOf("bytes $pos-${end - 1}/${file.size}"))
            return (end - pos).toLong()
        }

        override fun read(
            buffer: ByteArray,
            offset: Int,
            length: Int,
        ): Int {
            if (pos >= end) return C.RESULT_END_OF_INPUT
            val n = minOf(length, end - pos)
            System.arraycopy(file, pos, buffer, offset, n)
            pos += n
            return n
        }

        override fun getUri(): Uri? = null

        override fun getResponseHeaders(): Map<String, List<String>> = headers

        override fun close() = Unit
    }

    private fun spec(
        path: String = "/v/1-30080.m4s",
        position: Long = 0,
    ): DataSpec {
        val uri = mockk<Uri>()
        every { uri.path } returns path
        return DataSpec
            .Builder()
            .setUri(uri)
            .setPosition(position)
            .build()
    }

    private fun readAll(source: DataSource): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64)
        while (true) {
            val n = source.read(buf, 0, buf.size)
            if (n == C.RESULT_END_OF_INPUT) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    @Test
    fun `reads the whole file in bounded chunks when the CDN rejects big ranges`() {
        val cdn = FakeCdn(file, maxRange = 300)
        val source = ChunkedRangeDataSource(cdn, chunkSize = 256)

        assertThat(source.open(spec())).isEqualTo(1000L)
        assertThat(readAll(source)).isEqualTo(file)
        // 每段都是闭区间，没有一次超过 300 字节
        assertThat(cdn.requests.map { it.second }.all { it in 1..256 }).isTrue()
        assertThat(cdn.requests.map { it.first }).containsExactly(0L, 256L, 512L, 768L).inOrder()
    }

    @Test
    fun `seeking opens from the requested position`() {
        val source = ChunkedRangeDataSource(FakeCdn(file, maxRange = 300), chunkSize = 256)

        assertThat(source.open(spec(position = 600))).isEqualTo(400L)
        assertThat(readAll(source)).isEqualTo(file.copyOfRange(600, 1000))
    }

    @Test
    fun `server ignoring Range falls back to one plain request`() {
        val cdn = FakeCdn(file, ignoreRange = true)
        val source = ChunkedRangeDataSource(cdn, chunkSize = 256)

        source.open(spec())
        assertThat(readAll(source)).isEqualTo(file)
        // 最后一次是原样的开区间请求
        assertThat(cdn.requests.last().second).isEqualTo(C.LENGTH_UNSET.toLong())
    }

    @Test
    fun `hls playlists and flv streams are passed through untouched`() {
        val cdn = FakeCdn(file)
        val source = ChunkedRangeDataSource(cdn, chunkSize = 256)

        source.open(spec(path = "/live/index.m3u8"))
        assertThat(cdn.requests.single().second).isEqualTo(C.LENGTH_UNSET.toLong())

        val flvCdn = FakeCdn(file)
        ChunkedRangeDataSource(flvCdn, chunkSize = 256).open(spec(path = "/live/stream.flv"))
        assertThat(flvCdn.requests.single().second).isEqualTo(C.LENGTH_UNSET.toLong())
    }
}

class ContentRangeParseTest {
    @Test
    fun `parses total size from Content-Range`() {
        assertThat(ChunkedRangeDataSource.documentSizeOf("bytes 0-99/133412781")).isEqualTo(133412781L)
        assertThat(ChunkedRangeDataSource.documentSizeOf("bytes 0-99/*")).isEqualTo(C.LENGTH_UNSET.toLong())
        assertThat(ChunkedRangeDataSource.documentSizeOf(null)).isEqualTo(C.LENGTH_UNSET.toLong())
    }
}
