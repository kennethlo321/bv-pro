// 解码能力判定用的是 Media3 标为「不稳定」的接口，升级 Media3 时留意
@file:OptIn(UnstableApi::class)

package dev.frost819.newbv.app.util

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import dev.frost819.newbv.core.log.Loggers
import dev.frost819.newbv.data.datastore.Prefs
import dev.frost819.newbv.data.datastore.VideoCodec
import java.util.concurrent.ConcurrentHashMap

/**
 * 视频解码能力描述。
 *
 * 用于查询本机解码器能否处理某条 DASH 视频流。
 *
 * @property codec 视频编码。
 * @property width 视频宽度（像素）。
 * @property height 视频高度（像素）。
 * @property frameRate 帧率（fps），未知为 null。
 * @property codecs RFC 6381 编码串（如 `avc1.640034`），用于 profile/level 判定。
 */
data class VideoDecodeProfile(
    val codec: VideoCodec,
    val width: Int,
    val height: Int,
    val frameRate: Float?,
    val codecs: String?,
)

/**
 * 设备视频解码能力查询接口。
 *
 * 抽象为接口以便单测注入确定性实现（真实实现依赖 Android MediaCodec）。
 */
interface VideoCapabilityProvider {
    /**
     * 判定该视频格式是否值得尝试解码。
     *
     * 实现应在「确定无法解码」时返回 false（典型是查不到对应 MIME 的解码器）；对能力上报
     * 疑似超限、但无法确证的情况应返回 true，交由播放器运行时的解码失败回退兜底。
     * 过度保守会稳定误降档（issue #335），详见 [isOptimisticallyDecodable]。
     *
     * @param profile 待判定的视频格式。
     * @return 值得尝试解码返回 true。
     */
    fun isDecodable(profile: VideoDecodeProfile): Boolean

    /**
     * 本机硬件解码该视频格式的把握，供「自动」选择编码时排序。
     *
     * 只看 [isDecodable] 不够：不少电视没有 AV1 芯片，但系统自带软件解码器，
     * 能放却要靠 CPU 硬撑，容易掉帧发热。
     */
    fun hardwareDecode(profile: VideoDecodeProfile): HardwareDecode
}

/** 硬件解码的把握，按从好到差排列。 */
enum class HardwareDecode {
    /** 有硬件解码器，且上报支持该尺寸 / 帧率 / profile。 */
    Supported,

    /** 有硬件解码器，但上报的能力不足（厂商上报不一定可靠，仍值得一试）。 */
    BeyondReported,

    /** 没有硬件解码器。 */
    None,
}

/**
 * 判定一次格式能力查询结果是否「值得尝试解码」。
 *
 * Media3 的 `MediaCodecVideoRenderer.supportsFormat()` 把所有能力查询失败都归为
 * [C.FORMAT_EXCEEDS_CAPABILITIES]：尺寸 / 帧率 / 码率超出上报能力与 profile / level
 * 不被识别并无区分。而部分老设备（典型是 Android 5.x 电视）的 MediaCodec 能力上报
 * 并不可靠——明明能解 1080P 却上报「超出能力」，若据此硬性降档就会稳定误降
 * （issue #335：默认 1080P 每次都被迫降到 720P，手动切回 1080P 播放正常）。
 *
 * 因此这里只把「完全没有对应 MIME 的解码器」（[C.FORMAT_UNSUPPORTED_SUBTYPE] /
 * [C.FORMAT_UNSUPPORTED_TYPE]）判为不可解码，其余一律乐观放行，
 * 交给播放器运行时的解码失败回退兜底。
 *
 * @param support [MediaCodecVideoRenderer.supportsFormat] 返回的能力位掩码
 * @return 是否值得尝试解码
 */
internal fun isOptimisticallyDecodable(support: Int): Boolean {
    val formatSupport = RendererCapabilities.getFormatSupport(support)
    return formatSupport == C.FORMAT_HANDLED || formatSupport == C.FORMAT_EXCEEDS_CAPABILITIES
}

/**
 * 基于 Media3 [MediaCodecVideoRenderer.supportsFormat] 的实现。
 *
 * 复用播放器（ExoPlayer）自身的格式支持判定，涵盖 mime、profile/level、
 * 尺寸×帧率（宏块率）等。能力判定**只用于排除确定性不可解码**（无对应 MIME 解码器），
 * 尺寸 / 帧率 / profile 超限按乐观处理，详见 [isOptimisticallyDecodable]。
 * 查询异常时同样返回 true，避免因查询失败误伤正常播放（运行时回退作为兜底）。
 *
 * @param context 应用上下文（查询系统解码器能力）。
 * @param useSoftwareDecoder 是否按软件解码选择器判定；默认读取用户偏好。测试可注入固定值。
 */
class MediaCodecVideoCapabilityProvider(
    private val context: Context,
    private val useSoftwareDecoder: () -> Boolean = { Prefs.enableSoftwareVideoDecoder },
) : VideoCapabilityProvider {
    private val logger = Loggers.get("VideoCapability")

    // 单例，会被主线程和 IO 线程同时查询
    private val cache = ConcurrentHashMap<String, Boolean>()
    private val hardwareCache = ConcurrentHashMap<String, HardwareDecode>()

    override fun isDecodable(profile: VideoDecodeProfile): Boolean {
        val mime = profile.codec.mimeType ?: return true
        val software = useSoftwareDecoder()
        val key =
            "$mime|${profile.width}x${profile.height}|" +
                "${profile.frameRate}|${profile.codecs}|$software"
        return cache.getOrPut(key) { query(mime, profile, software) }
    }

    override fun hardwareDecode(profile: VideoDecodeProfile): HardwareDecode {
        val mime = profile.codec.mimeType ?: return HardwareDecode.None
        // 用户强制软解时没有硬件可言
        if (useSoftwareDecoder()) return HardwareDecode.None
        val key = "$mime|${profile.width}x${profile.height}|${profile.frameRate}|${profile.codecs}"
        return hardwareCache.getOrPut(key) {
            runCatching {
                val decoders = MediaCodecUtil.getDecoderInfos(mime, false, false).filter { it.hardwareAccelerated }
                val format = profile.toFormat(mime)
                when {
                    decoders.isEmpty() -> HardwareDecode.None
                    decoders.any { it.isFormatSupported(format) } -> HardwareDecode.Supported
                    else -> HardwareDecode.BeyondReported
                }
            }.getOrDefault(HardwareDecode.None)
                .also { logger.info { "Hardware decode ${profile.codec} ${profile.width}x${profile.height}: $it" } }
        }
    }

    private fun VideoDecodeProfile.toFormat(mime: String): Format =
        Format
            .Builder()
            .setSampleMimeType(mime)
            .setWidth(width)
            .setHeight(height)
            .apply { frameRate?.let { setFrameRate(it) } }
            .apply { codecs?.let { setCodecs(it) } }
            .build()

    private fun query(
        mime: String,
        profile: VideoDecodeProfile,
        software: Boolean,
    ): Boolean =
        runCatching {
            val format = profile.toFormat(mime)
            val selector = if (software) softwareSelector else MediaCodecSelector.DEFAULT
            val support = MediaCodecVideoRenderer.supportsFormat(context, selector, format)
            // 记录被乐观放行的「超出上报能力」结果，便于从用户日志定位厂商能力误报（如 #335）
            if (RendererCapabilities.getFormatSupport(support) == C.FORMAT_EXCEEDS_CAPABILITIES) {
                logger.info {
                    "Optimistically decodable: ${profile.codec} ${profile.width}x${profile.height}" +
                        "@${profile.frameRate} ${profile.codecs} (support=$support)"
                }
            }
            isOptimisticallyDecodable(support)
        }.getOrDefault(true)

    /**
     * 软件解码选择器，与 [dev.frost819.newbv.player.impl.exo.ExoMediaPlayer] 保持一致：
     * 仅选 `OMX.google.*` / `c2.android.*`，无软解时回退全部解码器。
     */
    private val softwareSelector =
        MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val all =
                MediaCodecUtil.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder,
                )
            all
                .filter { it.name.startsWith("OMX.google.") || it.name.startsWith("c2.android.") }
                .ifEmpty { all }
        }

    /** [VideoCodec] 对应的视频 MIME 类型，未知为 null。 */
    private val VideoCodec.mimeType: String?
        get() =
            when (this) {
                VideoCodec.AVC -> "video/avc"
                VideoCodec.HEVC -> "video/hevc"
                VideoCodec.AV1 -> "video/av01"
                VideoCodec.DVH1 -> "video/dolby-vision"
            }
}
