package dev.frost819.newbv.app.util

import dev.frost819.newbv.biliapi.entity.DashVideo
import dev.frost819.newbv.biliapi.entity.PlayData
import dev.frost819.newbv.data.datastore.VideoCodec

/** 可选的「画质 + 编码」组合。 */
data class PlaybackCandidate(
    val quality: Int,
    val codec: VideoCodec,
)

/**
 * 汇总指定画质下可用的视频编码。
 *
 * Web 旧端点的 `support_formats[].codecs` 常为 null，导致编码表为空（表现为
 * 编码菜单空白，issue #263）；此时从 dash 流按 codec 字符串 / codecId 反推兜底。
 *
 * @param data 播放数据。
 * @param qualityId 画质 ID（qn）。
 * @return 该画质下可用编码，按 ordinal 排序。
 */
fun collectCodecs(
    data: PlayData,
    qualityId: Int,
): List<VideoCodec> {
    val fromTable = data.codec[qualityId]?.mapNotNull { VideoCodec.fromCodecString(it) } ?: emptyList()
    val fromTracks =
        data.dashVideos
            .filter { it.quality == qualityId }
            .mapNotNull { track ->
                track.codecs?.takeIf { it.isNotBlank() }?.let { VideoCodec.fromCodecString(it) }
                    ?: VideoCodec.fromCodecId(track.codecId)
            }
    return (fromTable + fromTracks).distinct().sortedBy { it.ordinal }
}

/**
 * 画质遍历顺序。
 *
 * - 存在不高于目标的画质时：只按**从高到低**遍历这些低档位。更高画质需求更大，
 *   低档位都解不了时更高档位更不可能成功，故不纳入。
 * - 可用画质**全部高于目标**时：按**从低到高**遍历，最低者最接近目标且解码风险最小。
 */
fun orderQualities(
    available: List<Int>,
    requested: Int,
): List<Int> {
    val sorted = available.filter { it > 0 }.distinct().sorted()
    val atOrBelow = sorted.filter { it <= requested }.sortedDescending()
    return atOrBelow.ifEmpty { sorted }
}

/** 判断某条 DASH 流是否属于指定编码（优先用 codecs 串，其次 codecId）。 */
fun trackMatchesCodec(
    track: DashVideo,
    codec: VideoCodec,
): Boolean {
    val codecStr = track.codecs
    return if (!codecStr.isNullOrBlank()) {
        codec.prefixes.any { codecStr.startsWith(it) }
    } else {
        VideoCodec.fromCodecId(track.codecId) == codec
    }
}

/** 查找指定画质 + 编码的 DASH 视频流。 */
fun findTrack(
    data: PlayData,
    quality: Int,
    codec: VideoCodec,
): DashVideo? = data.dashVideos.firstOrNull { it.quality == quality && trackMatchesCodec(it, codec) }

/** 该 DASH 流的解码需求。 */
fun DashVideo.toDecodeProfile(codec: VideoCodec): VideoDecodeProfile =
    VideoDecodeProfile(
        codec = codec,
        width = width,
        height = height,
        frameRate = frameRate.toFloatOrNull(),
        codecs = codecs,
    )

/** 指定了编码时的尝试次序。 */
private val FALLBACK_ORDER = listOf(VideoCodec.HEVC, VideoCodec.AV1, VideoCodec.AVC, VideoCodec.DVH1)

/** 自动：有硬件解码时越新的编码同画质下越省流量。 */
private val HARDWARE_ORDER = listOf(VideoCodec.AV1, VideoCodec.HEVC, VideoCodec.AVC, VideoCodec.DVH1)

/** 自动：只能软件解码时越旧的编码越省 CPU。 */
private val SOFTWARE_ORDER = listOf(VideoCodec.AVC, VideoCodec.HEVC, VideoCodec.AV1, VideoCodec.DVH1)

/** 超过这个短边（像素）的软件解码在电视上基本放不动。 */
private const val SOFTWARE_MAX_SHORT_SIDE = 1080

/**
 * 某画质下各编码的尝试次序。
 *
 * @param preferredCodec 用户指定的编码，排在最前；null 表示自动：先硬件解码
 *   （上报支持的在前，上报能力不足的在后），再软件解码。
 */
fun orderCodecs(
    data: PlayData,
    quality: Int,
    preferredCodec: VideoCodec?,
    capabilityProvider: VideoCapabilityProvider,
): List<VideoCodec> {
    val available = collectCodecs(data, quality)
    if (preferredCodec != null) {
        return (listOf(preferredCodec) + FALLBACK_ORDER).distinct().filter { it in available }
    }
    val hardware =
        available.associateWith { codec ->
            findTrack(data, quality, codec)?.let { capabilityProvider.hardwareDecode(it.toDecodeProfile(codec)) }
                ?: HardwareDecode.None
        }
    return available.sortedWith(
        compareBy(
            { hardware.getValue(it) },
            { (if (hardware[it] == HardwareDecode.None) SOFTWARE_ORDER else HARDWARE_ORDER).indexOf(it) },
        ),
    )
}

/**
 * 自动模式下该画质是否放得动：有任一编码能硬件解码，或尺寸小到软件解码也行。
 *
 * 只依据「有没有硬件解码器」，不看厂商上报的尺寸 / 帧率，避免误降档。
 */
private fun playsSmoothly(
    data: PlayData,
    quality: Int,
    capabilityProvider: VideoCapabilityProvider,
): Boolean =
    collectCodecs(data, quality).any { codec ->
        val track = findTrack(data, quality, codec) ?: return@any false
        minOf(track.width, track.height) <= SOFTWARE_MAX_SHORT_SIDE ||
            capabilityProvider.hardwareDecode(track.toDecodeProfile(codec)) != HardwareDecode.None
    }

/**
 * 按「目标画质优先、逐档降级 + 编码偏好」挑选首个本机可解码的组合。
 *
 * @param data 播放数据。
 * @param requestedQualityId 用户期望画质（qn）。
 * @param preferredCodec 用户偏好的编码，排在最前；null 表示自动，见 [orderCodecs]。
 * @param capabilityProvider 设备解码能力查询器。
 * @return 可解码组合；全部不可解码时返回 null（交由运行时回退兜底）。
 */
fun pickDecodableProfile(
    data: PlayData,
    requestedQualityId: Int,
    preferredCodec: VideoCodec?,
    capabilityProvider: VideoCapabilityProvider,
): PlaybackCandidate? {
    val all = orderQualities(data.dashVideos.map { it.quality }, requestedQualityId)
    val qualities =
        if (preferredCodec == null) {
            // 放不动的画质排到最后（全部放不动时维持原有次序）
            all.partition { playsSmoothly(data, it, capabilityProvider) }.let { (smooth, heavy) -> smooth + heavy }
        } else {
            all
        }
    for (quality in qualities) {
        for (codec in orderCodecs(data, quality, preferredCodec, capabilityProvider)) {
            val track = findTrack(data, quality, codec) ?: continue
            if (capabilityProvider.isDecodable(track.toDecodeProfile(codec))) {
                return PlaybackCandidate(quality, codec)
            }
        }
    }
    return null
}
