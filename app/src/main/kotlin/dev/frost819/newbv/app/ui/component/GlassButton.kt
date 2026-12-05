package dev.frost819.newbv.app.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButtonDefaults

/**
 * 全 app 统一的按钮：玻璃胶囊。聚焦时玻璃板（[glassFocusSource]）亮起，不放大、不变成整块白色。
 *
 * 参数与 tv-material3 Button 相同，可直接替换（`import ...GlassButton as Button`）。
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) = GlassButtonImpl(onClick, modifier, enabled, onLongClick, contentPadding, filled = true, content)

/** 次要按钮：透明底 + 细玻璃边，聚焦样式与 [GlassButton] 相同。可替换 tv OutlinedButton。 */
@Composable
fun GlassOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = OutlinedButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) = GlassButtonImpl(onClick, modifier, enabled, onLongClick, contentPadding, filled = false, content)

@Composable
private fun GlassButtonImpl(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    onLongClick: (() -> Unit)?,
    contentPadding: PaddingValues,
    filled: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassGeometry.Pill.corner)
    val idleBorder = if (filled) Border.None else Border(BorderStroke(1.dp, Color(0x66FFFFFF)), shape = shape)
    androidx.tv.material3.Button(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier =
            Modifier
                .glassFocusSource(focused, GlassGeometry.Pill)
                .then(modifier)
                .onFocusChanged { focused = it.hasFocus },
        enabled = enabled,
        contentPadding = contentPadding,
        shape = ButtonDefaults.shape(shape = shape),
        scale = ButtonDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f, disabledScale = 1f, focusedDisabledScale = 1f),
        glow = ButtonDefaults.glow(),
        border =
            ButtonDefaults.border(
                border = idleBorder,
                focusedBorder = Border.None,
                pressedBorder = Border.None,
                disabledBorder = idleBorder,
                focusedDisabledBorder = idleBorder,
            ),
        colors =
            ButtonDefaults.colors(
                containerColor = if (filled) GLASS_SELECTED else Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                focusedContainerColor = Color.Transparent,
                focusedContentColor = Color.White,
                pressedContainerColor = Color.Transparent,
                pressedContentColor = Color.White,
            ),
        content = content,
    )
}
