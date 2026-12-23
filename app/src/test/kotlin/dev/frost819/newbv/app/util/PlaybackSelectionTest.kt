package dev.frost819.newbv.app.util

import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.biliapi.entity.DashVideo
import dev.frost819.newbv.biliapi.entity.PlayData
import dev.frost819.newbv.data.datastore.VideoCodec
import org.junit.jupiter.api.Test

/**
 * [PlaybackSelection] 纯函数单测。
 *
 * 覆盖：编码表兜底（#263）、画质遍历顺序、能力感知选流（#288）。
 */
class PlaybackSelectionTest {
    private fun dashVideo(
        quality: Int,
        codecId: Int,
        codecs: String,
        width: Int = 1920,
        height: Int = 1080,
        frameRate: String = "30",
    ) = DashVideo(
        quality = quality,
        baseUrl = "https://example.com/$quality-$codecId.m4s",
        bandwidth = 1_000_000,
        codecId = codecId,
        width = width,
        height = height,
        frameRate = frameRate,
        backUrl = emptyList(),
        codecs = codecs,
    )

    private fun playData(
        videos: List<DashVideo>,
        codec: Map<Int, List<String>> = emptyMap(),
    ) = PlayData(dashVideos = videos, dashAudios = emptyList(), codec = codec)

    private fun capability(vararg decodable: VideoCodec): VideoCapabilityProvider =
        capabilityByProfile { it.codec in decodable }

    private fun capabilityByProfile(predicate: (VideoDecodeProfile) -> Boolean): VideoCapabilityProvider =
        object : VideoCapabilityProvider {
            override fun isDecodable(profile: VideoDecodeProfile): Boolean = predicate(profile)

            override fun hardwareDecode(profile: VideoDecodeProfile) = HardwareDecode.None
        }

    /** 什么编码都有软件解码、只有 [hardware] 里的有硬件解码的设备。 */
    private fun device(vararg hardware: Pair<VideoCodec, HardwareDecode>): VideoCapabilityProvider =
        object : VideoCapabilityProvider {
            override fun isDecodable(profile: VideoDecodeProfile): Boolean = true

            override fun hardwareDecode(profile: VideoDecodeProfile) = hardware.toMap()[profile.codec] ?: HardwareDecode.None
        }

    private fun allCodecs(
        quality: Int,
        width: Int = 1920,
        height: Int = 1080,
    ) = listOf(
        dashVideo(quality, 7, "avc1.640028", width, height),
        dashVideo(quality, 12, "hev1.1.6.L120.90", width, height),
        dashVideo(quality, 13, "av01.0.08M.08", width, height),
    )

    private fun auto(
        videos: List<DashVideo>,
        device: VideoCapabilityProvider,
        requested: Int = 80,
    ) = pickDecodableProfile(playData(videos), requested, preferredCodec = null, capabilityProvider = device)

    @Test
    fun `auto picks AV1 when the device decodes it in hardware`() {
        val tv =
            device(
                VideoCodec.AVC to HardwareDecode.Supported,
                VideoCodec.HEVC to HardwareDecode.Supported,
                VideoCodec.AV1 to HardwareDecode.Supported,
            )
        assertThat(auto(allCodecs(80), tv)).isEqualTo(PlaybackCandidate(80, VideoCodec.AV1))
    }

    @Test
    fun `auto avoids AV1 that only software can decode`() {
        val tv = device(VideoCodec.AVC to HardwareDecode.Supported, VideoCodec.HEVC to HardwareDecode.Supported)
        assertThat(auto(allCodecs(80), tv)).isEqualTo(PlaybackCandidate(80, VideoCodec.HEVC))

        val oldTv = device(VideoCodec.AVC to HardwareDecode.Supported)
        assertThat(auto(allCodecs(80), oldTv)).isEqualTo(PlaybackCandidate(80, VideoCodec.AVC))
    }

    @Test
    fun `auto prefers a codec whose reported limits fit`() {
        val tv = device(VideoCodec.AV1 to HardwareDecode.BeyondReported, VideoCodec.HEVC to HardwareDecode.Supported)
        assertThat(auto(allCodecs(120, 3840, 2160), tv, requested = 120))
            .isEqualTo(PlaybackCandidate(120, VideoCodec.HEVC))
    }

    @Test
    fun `auto never lowers the quality because of reported limits`() {
        val tv = device(VideoCodec.AVC to HardwareDecode.BeyondReported)
        assertThat(auto(allCodecs(80) + allCodecs(64, 1280, 720), tv)).isEqualTo(PlaybackCandidate(80, VideoCodec.AVC))
    }

    @Test
    fun `auto without any hardware decoder uses the lightest codec`() {
        assertThat(auto(allCodecs(80), device())).isEqualTo(PlaybackCandidate(80, VideoCodec.AVC))
    }

    @Test
    fun `auto skips 4K that only software can decode`() {
        val tv = device(VideoCodec.AVC to HardwareDecode.Supported)
        val uhd = allCodecs(120, 3840, 2160).filter { it.codecId != 7 }
        assertThat(auto(uhd + allCodecs(80), tv, requested = 120)).isEqualTo(PlaybackCandidate(80, VideoCodec.AVC))
        // 只有 4K 可选时照放
        assertThat(auto(uhd, tv, requested = 120)).isEqualTo(PlaybackCandidate(120, VideoCodec.HEVC))
    }

    @Test
    fun `chosen codec is kept even when only software decodes it`() {
        val tv = device(VideoCodec.AVC to HardwareDecode.Supported)
        val candidate =
            pickDecodableProfile(playData(allCodecs(80)), 80, preferredCodec = VideoCodec.AV1, capabilityProvider = tv)
        assertThat(candidate).isEqualTo(PlaybackCandidate(80, VideoCodec.AV1))
    }

    @Test
    fun `collectCodecs falls back to dash tracks when codec table empty`() {
        // Given: Web codec 表为空（support_formats.codecs=null）
        val data = playData(listOf(dashVideo(80, 12, "hev1.1.6.L120.90")))

        // When
        val codecs = collectCodecs(data, 80)

        // Then
        assertThat(codecs).containsExactly(VideoCodec.HEVC)
    }

    @Test
    fun `collectCodecs merges table and tracks and sorts by ordinal`() {
        val data =
            playData(
                videos = listOf(dashVideo(80, 7, "avc1.640028"), dashVideo(80, 13, "av01.0.08M.08")),
                codec = mapOf(80 to listOf("hev1.1.6.L120.90")),
            )

        assertThat(collectCodecs(data, 80))
            .containsExactly(VideoCodec.AVC, VideoCodec.HEVC, VideoCodec.AV1)
            .inOrder()
    }

    @Test
    fun `orderQualities excludes higher qualities when lower ones available`() {
        // desired=80（1080P），可用 64/80/120 → 只用 <=80 的低档位，从高到低
        assertThat(orderQualities(listOf(120, 64, 80), 80)).containsExactly(80, 64).inOrder()
    }

    @Test
    fun `orderQualities all above desired picks lowest first`() {
        // 无 <=80 的档位，全部高于目标 → 从低到高
        assertThat(orderQualities(listOf(120, 127), 80)).containsExactly(120, 127).inOrder()
    }

    @Test
    fun `pickDecodableProfile prefers preferred codec at requested quality`() {
        val data =
            playData(
                listOf(
                    dashVideo(80, 7, "avc1.640028"),
                    dashVideo(80, 12, "hev1.1.6.L120.90"),
                ),
            )

        val candidate =
            pickDecodableProfile(
                data = data,
                requestedQualityId = 80,
                preferredCodec = VideoCodec.AVC,
                capabilityProvider = capability(VideoCodec.AVC, VideoCodec.HEVC),
            )

        assertThat(candidate).isEqualTo(PlaybackCandidate(80, VideoCodec.AVC))
    }

    @Test
    fun `pickDecodableProfile switches codec when preferred not decodable`() {
        // AVC 4K 超出能力，HEVC 4K 可解
        val data =
            playData(
                listOf(
                    dashVideo(120, 7, "avc1.640034", width = 2160, height = 3840, frameRate = "60"),
                    dashVideo(120, 12, "hev1.1.6.L153.90", width = 2160, height = 3840, frameRate = "60"),
                ),
            )

        val candidate =
            pickDecodableProfile(
                data = data,
                requestedQualityId = 120,
                preferredCodec = VideoCodec.AVC,
                capabilityProvider = capability(VideoCodec.HEVC),
            )

        assertThat(candidate).isEqualTo(PlaybackCandidate(120, VideoCodec.HEVC))
    }

    @Test
    fun `pickDecodableProfile lowers quality when no codec at requested quality decodable`() {
        // 4K 全部不可解，降到 1080P AVC
        val data =
            playData(
                listOf(
                    dashVideo(120, 7, "avc1.640034", width = 2160, height = 3840),
                    dashVideo(120, 12, "hev1.1.6.L153.90", width = 2160, height = 3840),
                    dashVideo(80, 7, "avc1.640028"),
                ),
            )

        // AVC 硬解只支持到 1080P，4K AVC 视为超能力
        val candidate =
            pickDecodableProfile(
                data,
                requestedQualityId = 120,
                preferredCodec = VideoCodec.AVC,
                capabilityProvider = capabilityByProfile { it.codec == VideoCodec.AVC && it.height <= 1080 },
            )

        assertThat(candidate).isEqualTo(PlaybackCandidate(80, VideoCodec.AVC))
    }

    @Test
    fun `pickDecodableProfile returns null when nothing decodable`() {
        val data = playData(listOf(dashVideo(120, 7, "avc1.640034", width = 2160, height = 3840)))

        val candidate =
            pickDecodableProfile(data, requestedQualityId = 120, preferredCodec = VideoCodec.AVC, capability())

        assertThat(candidate).isNull()
    }

    @Test
    fun `collectCodecs returns empty for unknown quality`() {
        val data = playData(listOf(dashVideo(80, 7, "avc1.640028")))

        assertThat(collectCodecs(data, 120)).isEmpty()
    }

    @Test
    fun `findTrack matches quality and codec`() {
        val target = dashVideo(120, 12, "hev1.1.6.L153.90", 2160, 3840)
        val data = playData(listOf(dashVideo(120, 7, "avc1.640034", 2160, 3840), target))

        assertThat(findTrack(data, 120, VideoCodec.HEVC)).isEqualTo(target)
        assertThat(findTrack(data, 80, VideoCodec.AVC)).isNull()
    }

    @Test
    fun `pickDecodableProfile all above requested picks lowest`() {
        // 目标 720P，但只提供 1080P/4K → 选最低的 1080P
        val data =
            playData(
                listOf(
                    dashVideo(120, 7, "avc1.640034", 2160, 3840),
                    dashVideo(80, 7, "avc1.640028"),
                ),
            )

        val candidate =
            pickDecodableProfile(
                data = data,
                requestedQualityId = 64,
                preferredCodec = VideoCodec.AVC,
                capabilityProvider = capability(VideoCodec.AVC),
            )

        assertThat(candidate).isEqualTo(PlaybackCandidate(80, VideoCodec.AVC))
    }

    @Test
    fun `trackMatchesCodec uses codecs string then codecId`() {
        assertThat(trackMatchesCodec(dashVideo(80, 7, "hvc1.1.6.L120.90"), VideoCodec.HEVC)).isTrue()
        assertThat(trackMatchesCodec(dashVideo(80, 7, "avc1.640028"), VideoCodec.HEVC)).isFalse()
        // codecs 为空时用 codecId 兜底
        assertThat(trackMatchesCodec(dashVideo(80, 12, ""), VideoCodec.HEVC)).isTrue()
    }
}
