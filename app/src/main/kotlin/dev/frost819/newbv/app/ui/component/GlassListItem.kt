package dev.frost819.newbv.app.ui.component

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme

/**
 * 全 app 统一的列表行：与首页卡片、侧栏同一套玻璃焦点风格。
 *
 * - 聚焦：玻璃板（[glassFocusSource]）。页面提供了共享图层时，以 Glass Pro Launcher 的弹簧动画从上一行飞过来；
 *   否则在本行淡入。
 * - 选中（当前值 / 当前分类）而未聚焦：一层淡玻璃底色，与顶栏、侧栏的选中胶囊一致。
 * - 不放大、不用 Material 的浅色填充，文字聚焦时为白色。
 *
 * 参数与 tv-material3 [ListItem] 相同，可直接替换（`import ...GlassListItem as ListItem`）。
 */
@Composable
fun GlassListItem(
    selected: Boolean,
    onClick: () -> Unit,
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    overlineContent: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val onSurface = MaterialTheme.colorScheme.onSurface
    ListItem(
        selected = selected,
        onClick = onClick,
        headlineContent = headlineContent,
        modifier =
            Modifier
                .glassFocusSource(focused, GlassGeometry.Row)
                .then(modifier)
                .onFocusChanged { focused = it.hasFocus },
        enabled = enabled,
        onLongClick = onLongClick,
        overlineContent = overlineContent,
        supportingContent = supportingContent,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        shape = ListItemDefaults.shape(shape = GLASS_ROW_SHAPE),
        scale = ListItemDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f, selectedScale = 1f, disabledScale = 1f, focusedSelectedScale = 1f, focusedDisabledScale = 1f, pressedSelectedScale = 1f),
        colors =
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = onSurface,
                focusedContainerColor = Color.Transparent,
                focusedContentColor = Color.White,
                pressedContainerColor = Color.Transparent,
                pressedContentColor = Color.White,
                selectedContainerColor = GLASS_SELECTED,
                selectedContentColor = Color.White,
                focusedSelectedContainerColor = Color.Transparent,
                focusedSelectedContentColor = Color.White,
                pressedSelectedContainerColor = Color.Transparent,
                pressedSelectedContentColor = Color.White,
            ),
    )
}

/** 列表行圆角，与 [GlassGeometry.Row] 一致。 */
private val GLASS_ROW_SHAPE = RoundedCornerShape(GlassGeometry.Row.corner)

/** 选中未聚焦时的淡玻璃底色（与顶栏/侧栏选中胶囊的平均亮度相近）。 */
val GLASS_SELECTED = Color(0x33FFFFFF)
