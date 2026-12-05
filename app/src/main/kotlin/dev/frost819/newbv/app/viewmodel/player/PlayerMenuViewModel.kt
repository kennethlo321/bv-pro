package dev.frost819.newbv.app.viewmodel.player

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.runtime.compositionLocalOf
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * 播放器菜单 ViewModel。
 *
 * 管理设置菜单的 UI 状态：当前选中的 Tab、选中的设置项。
 * 不涉及数据加载或播放控制，纯 UI 状态。
 */
@HiltViewModel
class PlayerMenuViewModel
    @Inject
    constructor() : ViewModel() {
        private val _menuState = MutableStateFlow(PlayerMenuState())
        val menuState = _menuState.asStateFlow()

        /** 选中导航 Tab。 */
        fun selectNavItem(item: VideoPlayerMenuNavItem) {
            _menuState.update {
                it.copy(
                    selectedNavItem = item,
                    selectedPictureItem = null,
                    selectedDanmakuItem = null,
                    selectedClosedCaptionItem = null,
                )
            }
        }

        /** 选中画质/编码/宽高比/音轨中的子项。 */
        fun selectPictureItem(item: VideoPlayerPictureMenuItem?) {
            _menuState.update { it.copy(selectedPictureItem = item) }
        }

        /** 选中弹幕设置中的子项。 */
        fun selectDanmakuItem(item: VideoPlayerDanmakuMenuItem?) {
            _menuState.update { it.copy(selectedDanmakuItem = item) }
        }

        /** 选中字幕设置中的子项。 */
        fun selectClosedCaptionItem(item: VideoPlayerClosedCaptionMenuItem?) {
            _menuState.update { it.copy(selectedClosedCaptionItem = item) }
        }

        /** 关闭所有子项选择。 */
        fun clearSelection() {
            _menuState.update {
                it.copy(
                    selectedPictureItem = null,
                    selectedDanmakuItem = null,
                    selectedClosedCaptionItem = null,
                )
            }
        }
    }

/**
 * 播放器菜单 UI 状态。
 */
data class PlayerMenuState(
    val selectedNavItem: VideoPlayerMenuNavItem = VideoPlayerMenuNavItem.PlaySpeed,
    val selectedPictureItem: VideoPlayerPictureMenuItem? = null,
    val selectedDanmakuItem: VideoPlayerDanmakuMenuItem? = null,
    val selectedClosedCaptionItem: VideoPlayerClosedCaptionMenuItem? = null,
)

/** 设置菜单导航 Tab。 */
enum class VideoPlayerMenuNavItem(
    val displayName: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    PlaySpeed(str(R.string.player_menu_view_model_1), Icons.Outlined.Speed),
    Picture(str(R.string.common_22), Icons.Outlined.Image),
    Danmaku(str(R.string.common_23), Icons.Outlined.ClearAll),
    DanmakuFilter(str(R.string.common_24), Icons.Outlined.Block),
    ClosedCaption(str(R.string.player_menu_view_model_2), Icons.Outlined.ClosedCaption),
}

/** 画质设置子项。 */
enum class VideoPlayerPictureMenuItem(
    val displayName: String,
) {
    Resolution(str(R.string.player_menu_view_model_3)),
    Codec(str(R.string.player_menu_view_model_4)),
    AspectRatio(str(R.string.player_menu_view_model_5)),
    Audio(str(R.string.player_menu_view_model_6)),
}

/** 弹幕设置子项。 */
enum class VideoPlayerDanmakuMenuItem(
    val displayName: String,
) {
    Switch(str(R.string.player_menu_view_model_7)),
    Size(str(R.string.player_menu_view_model_8)),
    Opacity(str(R.string.player_menu_view_model_9)),
    SpeedFactor(str(R.string.player_menu_view_model_10)),
    Area(str(R.string.player_menu_view_model_11)),
    Mask(str(R.string.player_menu_view_model_12)),
}

/** 弹幕屏蔽子项。 */
enum class VideoPlayerDanmakuFilterMenuItem(
    val displayName: String,
) {
    BlockColorful(str(R.string.player_menu_view_model_13)),
    BlockRepeat(str(R.string.player_menu_view_model_14)),
    BlockByUserFilter(str(R.string.player_menu_view_model_15)),
    AiCloudLevel(str(R.string.player_menu_view_model_16)),
}

/** 字幕设置子项。 */
enum class VideoPlayerClosedCaptionMenuItem(
    val displayName: String,
) {
    Switch(str(R.string.player_menu_view_model_7)),
    Size(str(R.string.player_menu_view_model_8)),
    Opacity(str(R.string.player_menu_view_model_9)),
    Padding(str(R.string.player_menu_view_model_17)),
}

/**
 * 菜单焦点状态。
 *
 * 三态焦点模型：
 * - [MenuNav] — 焦点在右侧导航列表
 * - [Menu] — 焦点在中间子项列表
 * - [Items] — 焦点在最左侧选项值面板
 */
enum class MenuFocusState {
    MenuNav,
    Menu,
    Items,
}

/**
 * 菜单焦点状态数据，通过 CompositionLocal 传递给子组件。
 */
data class MenuFocusStateData(
    val focusState: MenuFocusState = MenuFocusState.MenuNav,
)

/**
 * 菜单焦点状态 CompositionLocal。
 */
val LocalMenuFocusStateData = compositionLocalOf { MenuFocusStateData() }
