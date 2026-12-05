package dev.frost819.newbv.app.ui.screen.main

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.NavigationRail
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.core.focus.isDpadRight
import dev.frost819.newbv.core.focus.isKeyDown
import dev.frost819.newbv.data.datastore.LeftNaviItem


/**
 * 左侧导航栏。
 *
 * 使用 Material3 [NavigationRail]，顶部为「帳戶」，
 * 中间为 6 个导航项（含直播），底部为「設定」，全部用文字。
 *
 * D-Pad 右键触发 [onFocusToContent] 将焦点移至内容区；若内容区入口当前不可聚焦
 * （如直播页滚动后入口 item 被懒列表回收），则回退到焦点系统的默认右向搜索，
 * 避免焦点卡在导航栏无法返回内容区（issue #287）。
 *
 * @param isLogin 是否已登录。
 * @param avatar 头像 URL。
 * @param selectedItem 当前选中的导航项。
 * @param onLeftNaviItemChanged 导航项切换回调。
 * @param onOpenSettings 打开设置回调。
 * @param onShowUserPanel 显示用户面板回调。
 * @param onFocusToContent 聚焦内容区回调，返回是否成功。
 * @param onLogin 登录回调。
 * @param focusSaver 焦点恢复器（由 MainScreen 共享传入）。
 * @param itemsFocusable 导航项当前能否获得焦点（侧栏收起时为 false，焦点搜索不会误入侧栏）。
 * @param entryFocusRequester 从内容区向左进入侧栏时聚焦的项（当前选中项）。
 */
@Composable
fun LeftNaviContent(
    modifier: Modifier = Modifier,
    isLogin: Boolean = false,
    avatar: String = "",
    selectedItem: LeftNaviItem,
    onLeftNaviItemChanged: (LeftNaviItem) -> Unit,
    onOpenSettings: () -> Unit,
    onShowUserPanel: () -> Unit,
    onFocusToContent: () -> Boolean,
    onLogin: () -> Unit,
    focusSaver: FocusSaver,
    itemsFocusable: () -> Boolean = { true },
    entryFocusRequester: FocusRequester? = null,
) {
    val gate = Modifier.focusProperties { canFocus = itemsFocusable() }
    val focusManager = LocalFocusManager.current
    NavigationRail(
        modifier =
            modifier
                .fillMaxHeight()
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.isDpadRight() && keyEvent.isKeyDown()) {
                        // 入口成功聚焦则消费事件；否则（入口被回收）回退到默认右向搜索，
                        // 让焦点进入内容区最近的可聚焦元素。
                        if (onFocusToContent() || focusManager.moveFocus(FocusDirection.Right)) {
                            return@onPreviewKeyEvent true
                        }
                    }
                    false
                },
        containerColor = MaterialTheme.colorScheme.surface,
        // 自己控制上下留白：电视有过扫描，聚焦项不能贴顶
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        Spacer(Modifier.height(RAIL_EDGE_PADDING))
        // 8 项一视同仁：同一列、同样间距、整体垂直居中
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(RAIL_ITEM_GAP, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RailTextItem(
                text = str(R.string.left_navi_content_1),
                selected = false,
                modifier = Modifier.then(gate).focusSaverItem(focusSaver, "user"),
                onClick = { if (isLogin) onShowUserPanel() else onLogin() },
            )
            LeftNaviItem.entries.forEach { item ->
                RailTextItem(
                    text = item.displayName,
                    selected = item == selectedItem,
                    modifier =
                        Modifier
                            .then(gate)
                            .then(if (item == selectedItem && entryFocusRequester != null) Modifier.focusRequester(entryFocusRequester) else Modifier),
                    onClick = { onLeftNaviItemChanged(item) },
                )
            }
            RailTextItem(
                text = str(R.string.left_navi_content_2),
                selected = false,
                modifier = Modifier.then(gate).focusSaverItem(focusSaver, "settings"),
                onClick = onOpenSettings,
            )
        }
        Spacer(Modifier.height(RAIL_EDGE_PADDING))
    }
}

/**
 * 侧栏文字项：与顶栏 Tab 同一套样式——当前页是玻璃胶囊，聚焦时加白色描边。
 */
@Composable
private fun RailTextItem(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Box(
        modifier =
            modifier
                .onFocusChanged { hasFocus = it.hasFocus }
                .clip(shape)
                .then(if (selected) Modifier.background(RAIL_GLASS) else Modifier)
                .then(if (hasFocus) Modifier.border(2.dp, Color(0xE6FFFFFF), shape) else Modifier)
                .clickable(interactionSource = null, indication = null, onClick = onClick)
                .height(RAIL_ITEM_HEIGHT)
                .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected || hasFocus) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

/** 侧栏上下边距：避开电视过扫描区（540dp 高的 5% 约 27dp）。 */
private val RAIL_EDGE_PADDING = 32.dp


/** 每项胶囊高度。 */
private val RAIL_ITEM_HEIGHT = 36.dp

/** 各项之间的间距（8 项等距）。 */
private val RAIL_ITEM_GAP = 16.dp

/** 与顶栏 Tab 相同的玻璃底色。 */
private val RAIL_GLASS = Brush.verticalGradient(listOf(Color(0x47FFFFFF), Color(0x26FFFFFF)))

/** 左侧导航项的显示名称扩展。 */
val LeftNaviItem.displayName: String
    get() =
        when (this) {
            LeftNaviItem.Search -> str(R.string.common_30)
            LeftNaviItem.Personal -> str(R.string.left_navi_content_3)
            LeftNaviItem.Home -> str(R.string.left_navi_content_4)
            LeftNaviItem.UGC -> str(R.string.left_navi_content_5)
            LeftNaviItem.PGC -> str(R.string.left_navi_content_6)
            LeftNaviItem.Live -> str(R.string.left_navi_content_7)
        }

@Preview(showBackground = true, heightDp = 1080)
@Composable
private fun LeftNaviContentPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        LeftNaviContent(
            isLogin = true,
            avatar = "",
            selectedItem = LeftNaviItem.Home,
            onLeftNaviItemChanged = {},
            onOpenSettings = {},
            onShowUserPanel = {},
            onFocusToContent = { true },
            onLogin = {},
            focusSaver =
                dev.frost819.newbv.app.ui.component
                    .rememberFocusSaver(),
        )
    }
}
