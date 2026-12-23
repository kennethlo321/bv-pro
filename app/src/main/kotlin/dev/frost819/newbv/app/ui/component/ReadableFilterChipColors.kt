package dev.frost819.newbv.app.ui.component

import androidx.compose.runtime.Composable
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChipDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableChipColors

/**
 * 筛选 Chip 配色。
 *
 * 组件默认的「已选且获得焦点」在本主题下底色与文字都是白色，看不到字；这里改为白底绿字。
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun readableFilterChipColors(): SelectableChipColors {
    val scheme = MaterialTheme.colorScheme
    return FilterChipDefaults.colors(
        contentColor = scheme.onSurface,
        selectedContainerColor = scheme.primaryContainer,
        selectedContentColor = scheme.onPrimaryContainer,
        focusedSelectedContainerColor = scheme.onSurface,
        focusedSelectedContentColor = scheme.primaryContainer,
    )
}
