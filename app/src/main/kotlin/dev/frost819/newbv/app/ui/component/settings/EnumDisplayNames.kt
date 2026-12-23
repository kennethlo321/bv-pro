package dev.frost819.newbv.app.ui.component.settings

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import dev.frost819.newbv.biliapi.entity.IpFamilyPreference
import dev.frost819.newbv.data.datastore.ActionAfterPlay
import dev.frost819.newbv.data.datastore.ApiType
import dev.frost819.newbv.data.datastore.Audio
import dev.frost819.newbv.data.datastore.HomeTopNavItem
import dev.frost819.newbv.data.datastore.PersonalTopNavItem
import dev.frost819.newbv.data.datastore.PlaySpeed
import dev.frost819.newbv.data.datastore.Resolution
import dev.frost819.newbv.data.datastore.AppLanguage
import dev.frost819.newbv.data.datastore.VideoCodec

/** 画质显示名称。 */
val Resolution.displayName: String
    get() =
        when (this) {
            Resolution.R240P -> "240P"
            Resolution.R360P -> "360P"
            Resolution.R480P -> "480P"
            Resolution.R720P -> "720P"
            Resolution.R720P60 -> "720P60"
            Resolution.R1080P -> "1080P"
            Resolution.R1080PPlus -> "1080P+"
            Resolution.R1080P60 -> "1080P60"
            Resolution.R4K -> "4K"
            Resolution.RHdr -> "HDR"
            Resolution.RDolby -> "Dolby"
            Resolution.R8K -> "8K"
        }

/** 视频编码显示名称。 */
val VideoCodec.displayName: String
    get() =
        when (this) {
            VideoCodec.AVC -> "AVC/H.264"
            VideoCodec.HEVC -> "HEVC/H.265"
            VideoCodec.AV1 -> "AV1"
            VideoCodec.DVH1 -> "DV H.1"
        }

/** 默认视频编码的选项；[codec] 为 null 表示自动。 */
enum class VideoCodecOption(
    val codec: VideoCodec?,
) {
    Auto(null),
    AVC(VideoCodec.AVC),
    HEVC(VideoCodec.HEVC),
    AV1(VideoCodec.AV1),
    DVH1(VideoCodec.DVH1),
    ;

    val displayName: String
        get() = codec?.displayName ?: str(R.string.video_codec_auto)

    companion object {
        fun of(codec: VideoCodec?): VideoCodecOption = entries.first { it.codec == codec }
    }
}

/** 音频编码显示名称。 */
val Audio.displayName: String
    get() =
        when (this) {
            Audio.A64K -> "64K"
            Audio.A132K -> "132K"
            Audio.A192K -> "192K"
            Audio.ADolbyAtoms -> "Dolby Atmos"
            Audio.AHiRes -> "Hi-Res"
        }

/** 播放速度显示名称。 */
val PlaySpeed.displayName: String
    get() =
        when (this) {
            PlaySpeed.X0_5 -> "0.5x"
            PlaySpeed.X1 -> "1x"
            PlaySpeed.X1_25 -> "1.25x"
            PlaySpeed.X1_5 -> "1.5x"
            PlaySpeed.X2 -> "2x"
        }

/** 播放结束动作显示名称。 */
val ActionAfterPlay.displayName: String
    get() =
        when (this) {
            ActionAfterPlay.Pause -> str(R.string.enum_display_names_1)
            ActionAfterPlay.PlayNext -> str(R.string.common_1)
            ActionAfterPlay.Exit -> str(R.string.enum_display_names_2)
            ActionAfterPlay.PlayRelated -> str(R.string.enum_display_names_3)
        }

/** 接口类型显示名称。 */
val ApiType.displayName: String
    get() =
        when (this) {
            ApiType.Web -> "Web"
            ApiType.App -> "App"
        }

/** 网络地址族偏好显示名称。 */
val IpFamilyPreference.displayName: String
    get() =
        when (this) {
            IpFamilyPreference.Auto -> str(R.string.enum_display_names_4)
            IpFamilyPreference.PreferIpv4 -> str(R.string.enum_display_names_5)
            IpFamilyPreference.PreferIpv6 -> str(R.string.enum_display_names_6)
            IpFamilyPreference.Ipv4Only -> str(R.string.enum_display_names_7)
        }

/** 介面語言顯示名稱。 */
val AppLanguage.displayName: String
    get() =
        when (this) {
            AppLanguage.Traditional -> str(R.string.language_traditional)
            AppLanguage.Simplified -> str(R.string.language_simplified)
        }

/** 首页 Tab 显示名称。 */
val HomeTopNavItem.displayName: String
    get() =
        when (this) {
            HomeTopNavItem.Dynamics -> str(R.string.common_3)
            HomeTopNavItem.Recommend -> str(R.string.common_4)
            HomeTopNavItem.Popular -> str(R.string.common_5)
        }

/** 个人页 Tab 显示名称。 */
val PersonalTopNavItem.displayName: String
    get() =
        when (this) {
            PersonalTopNavItem.ToView -> str(R.string.common_6)
            PersonalTopNavItem.History -> str(R.string.common_7)
            PersonalTopNavItem.Favorite -> str(R.string.common_8)
            PersonalTopNavItem.FollowingSeason -> str(R.string.common_9)
        }
