package dev.frost819.newbv.app.ui.screen.settings

import androidx.compose.runtime.mutableIntStateOf
import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.frost819.newbv.app.ui.component.GlassListItem as ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.app.ui.component.rememberFocusSaver
import dev.frost819.newbv.app.ui.screen.settings.content.AudioVideoSetting
import dev.frost819.newbv.app.ui.screen.settings.content.InfoSetting
import dev.frost819.newbv.app.ui.screen.settings.content.OtherSetting
import dev.frost819.newbv.app.ui.screen.settings.content.StorageSetting
import dev.frost819.newbv.app.ui.screen.settings.content.UISetting
import dev.frost819.newbv.core.focus.touchClickable

/**
 * 设置页主屏幕。
 *
 * 左右两块对称的玻璃面板：左侧为设置导航列表，右侧为当前选中分类的设置项（不重复显示分类标题）。
 * D-Pad Left 从内容区返回导航列表。
 *
 * @param onNavigateToMediaCodec 跳转编解码信息页。
 * @param onNavigateToLogViewer 跳转日志查看页。
 * @param onBack 返回上一页。
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onNavigateToMediaCodec: () -> Unit = {},
    onNavigateToLogViewer: () -> Unit = {},
    onBack: () -> Unit = {},
) {
    var currentMenu by rememberSaveable { mutableStateOf(SettingsMenuNavItem.AudioVideo) }
    var focusInNav by remember { mutableStateOf(false) }
    // 左栏面板按项目实际高度收缩（下方不留空），底色层用同一高度
    var navHeightPx by remember { mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current

    val screenFocusSaver = rememberFocusSaver()
    // 右栏整体的焦点入口：从左栏按 OK 时请求它，焦点会落在右栏第一项
    val contentFocusRequester = remember { FocusRequester() }

    screenFocusSaver.RestoreFocus()

    BackHandler(onBack = onBack)

    Scaffold(modifier = modifier) { innerPadding ->
        // 整页共享一块玻璃板：焦点在左栏与右边设置项之间移动时，以 Glass Pro Launcher 的弹簧动画飞过去
        val glassHighlight = remember { dev.frost819.newbv.app.ui.component.GlassHighlightState() }
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // 两块面板的底色先画，焦点玻璃板画在其上，才不会被面板盖暗
            SettingsPanels(
                nav = { Box(it.height(with(density) { navHeightPx.toDp() }).background(PANEL_COLOR, PANEL_SHAPE)) },
                content = { Box(it.background(PANEL_COLOR, PANEL_SHAPE)) },
            )
            dev.frost819.newbv.app.ui.component.GlassHighlightLayer(state = glassHighlight, filled = true)
            androidx.compose.runtime.CompositionLocalProvider(dev.frost819.newbv.app.ui.component.LocalGlassHighlight provides glassHighlight) {
                SettingsPanels(
                    nav = { panel ->
                        SettingsNav(
                            modifier =
                                panel
                                    .onSizeChanged { navHeightPx = it.height }
                                    .onFocusChanged { focusInNav = it.hasFocus },
                            currentMenu = currentMenu,
                            onMenuChanged = { currentMenu = it },
                            isFocusing = focusInNav,
                            screenFocusSaver = screenFocusSaver,
                            onEnterContent = { runCatching { contentFocusRequester.requestFocus() } },
                        )
                    },
                    content = { panel ->
                        SettingContent(
                            modifier = panel,
                            contentFocusRequester = contentFocusRequester,
                            onBackNav = { focusInNav = true },
                            currentMenu = currentMenu,
                            onNavigateToMediaCodec = onNavigateToMediaCodec,
                            onNavigateToLogViewer = onNavigateToLogViewer,
                            screenFocusSaver = screenFocusSaver,
                        )
                    },
                )
            }
        }
    }
}

/** 面板外边距（四边相等，整体置中）、面板之间的间距、面板内距。 */
private val PANEL_MARGIN = 48.dp
private val PANEL_GAP = 24.dp
private val PANEL_PADDING = 16.dp
private val NAV_PANEL_WIDTH = 300.dp
private val PANEL_SHAPE = RoundedCornerShape(24.dp)
private val PANEL_COLOR = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.05f)

/**
 * 设置页的左右两块面板布局。底色层与内容层各调用一次，保证两层的位置完全一致。
 *
 * @param nav 左栏（分类导航），参数为该面板的尺寸 Modifier
 * @param content 右栏（当前分类的设置项）
 */
@Composable
private fun SettingsPanels(
    nav: @Composable (Modifier) -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(PANEL_MARGIN),
        horizontalArrangement = Arrangement.spacedBy(PANEL_GAP),
    ) {
        nav(Modifier.width(NAV_PANEL_WIDTH).wrapContentHeight(Alignment.Top))
        content(Modifier.weight(1f).fillMaxHeight())
    }
}

/**
 * 设置导航列表。
 */
@Composable
private fun SettingsNav(
    modifier: Modifier = Modifier,
    currentMenu: SettingsMenuNavItem,
    onMenuChanged: (SettingsMenuNavItem) -> Unit,
    isFocusing: Boolean,
    screenFocusSaver: FocusSaver,
    onEnterContent: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isFocusing) {
        if (isFocusing) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(Unit) {
        if (screenFocusSaver.savedKeyValue().isEmpty()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(PANEL_PADDING),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (item in SettingsMenuNavItem.entries) {
            val buttonModifier =
                if (currentMenu == item) {
                    Modifier
                        .focusRequester(focusRequester)
                        .focusSaverItem(screenFocusSaver, "nav_${item.name}")
                        .fillMaxWidth()
                } else {
                    Modifier
                        .focusSaverItem(screenFocusSaver, "nav_${item.name}")
                        .fillMaxWidth()
                }
            item {
                SettingsMenuButton(
                    modifier = buttonModifier,
                    text = item.displayName,
                    selected = currentMenu == item,
                    onFocus = { onMenuChanged(item) },
                    // 按 OK：选中该分类并把焦点移到右边第一项
                    onClick = {
                        onMenuChanged(item)
                        onEnterContent()
                    },
                )
            }
        }
    }
}

/**
 * 设置内容区。
 *
 * D-Pad Left 返回导航列表。
 */
@Composable
private fun SettingContent(
    modifier: Modifier = Modifier,
    onBackNav: () -> Unit,
    currentMenu: SettingsMenuNavItem,
    onNavigateToMediaCodec: () -> Unit = {},
    onNavigateToLogViewer: () -> Unit = {},
    screenFocusSaver: FocusSaver,
    contentFocusRequester: FocusRequester,
) {
    Box(
        modifier = modifier.padding(PANEL_PADDING),
    ) {
        SettingsDetail(
            modifier =
                Modifier
                    .fillMaxSize()
                    .focusRequester(contentFocusRequester)
                    .focusGroup(),
            onFocusBackMenuList = onBackNav,
        ) {
            when (currentMenu) {
                SettingsMenuNavItem.AudioVideo -> AudioVideoSetting()
                SettingsMenuNavItem.UI -> UISetting()
                SettingsMenuNavItem.Other ->
                    OtherSetting(
                        onNavigateToLogViewer = onNavigateToLogViewer,
                        screenFocusSaver = screenFocusSaver,
                    )
                SettingsMenuNavItem.Storage -> StorageSetting()
                SettingsMenuNavItem.Info ->
                    InfoSetting(
                        onOpenMediaCodec = onNavigateToMediaCodec,
                        screenFocusSaver = screenFocusSaver,
                    )
            }
        }
    }
}

/**
 * 设置内容区容器，拦截 D-Pad Left 返回导航。
 */
@Composable
private fun SettingsDetail(
    modifier: Modifier = Modifier,
    onFocusBackMenuList: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .onPreviewKeyEvent {
                    if (it.key == Key.DirectionLeft && it.type == KeyEventType.KeyDown) {
                        onFocusBackMenuList()
                        true
                    } else {
                        false
                    }
                },
    ) {
        content()
    }
}

/**
 * 导航项按钮。
 */
@Composable
private fun SettingsMenuButton(
    modifier: Modifier = Modifier,
    text: String,
    onFocus: () -> Unit,
    onClick: () -> Unit = onFocus,
    selected: Boolean,
) {
    ListItem(
        modifier =
            modifier
                .clip(RoundedCornerShape(12.dp))
                .onFocusChanged { if (it.hasFocus) onFocus() }
                .touchClickable(onClick = onClick),
        selected = selected,
        onClick = onClick,
        headlineContent = {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
            )
        },
    )
}

/**
 * 设置导航分类。
 */
enum class SettingsMenuNavItem(
    val displayName: String,
) {
    AudioVideo(str(R.string.settings_screen_1)),
    UI(str(R.string.settings_screen_2)),
    Other(str(R.string.settings_screen_3)),
    Storage(str(R.string.settings_screen_4)),
    Info(str(R.string.settings_screen_5)),
}
