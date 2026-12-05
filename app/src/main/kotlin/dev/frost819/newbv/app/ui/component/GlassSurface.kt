package dev.frost819.newbv.app.ui.component

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp

/**
 * 可点击的玻璃面板：播放器按钮、选集、互动按钮等共用的聚焦样式。
 *
 * 聚焦时玻璃板（[glassFocusSource]）亮起（在 [GlassHighlightBox] 内会以弹簧动画飞过来），不放大；
 * [selected] 时为淡玻璃底色。
 *
 * @param geometry 玻璃板形状，决定圆角
 * @param idleContainerColor 未聚焦、未选中时的底色
 * @param outlined 未聚焦时加一圈细玻璃边（标签等）
 */
@Composable
fun GlassSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    geometry: GlassGeometry = GlassGeometry.Row,
    idleContainerColor: Color = Color.Transparent,
    outlined: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(geometry.corner)
    val idleBorder =
        if (outlined) androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(1.dp, Color(0x66FFFFFF)), shape = shape) else androidx.tv.material3.Border.None
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        enabled = enabled,
        modifier =
            Modifier
                .glassFocusSource(focused, geometry)
                .then(modifier)
                .onFocusChanged { focused = it.hasFocus },
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        border = ClickableSurfaceDefaults.border(border = idleBorder, focusedBorder = androidx.tv.material3.Border.None, pressedBorder = androidx.tv.material3.Border.None),
        glow = ClickableSurfaceDefaults.glow(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (selected) GLASS_SELECTED else idleContainerColor,
                contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                focusedContainerColor = Color.Transparent,
                focusedContentColor = Color.White,
                pressedContainerColor = Color.Transparent,
                pressedContentColor = Color.White,
            ),
        content = content,
    )
}

/**
 * 圆形图标按钮：玻璃风格版的 tv IconButton（可 `import ...GlassIconButton as IconButton` 直接替换）。
 * 平时是淡灰圆底，聚焦时玻璃板亮起，不放大、不变白。
 */
@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) = GlassSurface(
    onClick = onClick,
    modifier = modifier.size(40.dp),
    onLongClick = onLongClick,
    enabled = enabled,
    geometry = GlassGeometry.Circle,
    idleContainerColor = MaterialTheme.colorScheme.surfaceVariant,
) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier.matchParentSize(),
        contentAlignment = androidx.compose.ui.Alignment.Center,
        content = content,
    )
}
