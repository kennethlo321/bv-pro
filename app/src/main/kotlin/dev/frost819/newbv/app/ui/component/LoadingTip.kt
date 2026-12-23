package dev.frost819.newbv.app.ui.component

import dev.frost819.newbv.core.l10n.str
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.frost819.newbv.R

/**
 * 半透明黑底的转圈提示框，与播放器「緩衝中…」同一外观（白色细圈 + 24sp 文字）。
 *
 * @param text 提示文字
 */
@Composable
fun ProgressTip(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(0.5f)),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(16.dp, 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp).padding(8.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
            Text(text = text, fontSize = 24.sp, color = Color.White)
        }
    }
}

/**
 * 加载中提示组件：外观同播放器缓冲提示。
 */
@Composable
fun LoadingTip(modifier: Modifier = Modifier) {
    ProgressTip(text = stringResource(id = R.string.loading), modifier = modifier)
}

/**
 * 加载失败提示组件。
 *
 * 显示 "加载失败" 文本，用于网络超时或请求报错场景；知道具体原因时用 [text] 说明。
 */
@Composable
fun ErrorTip(
    modifier: Modifier = Modifier,
    text: String? = null,
) {
    Text(
        modifier = modifier,
        text = text ?: stringResource(id = R.string.load_failed),
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/**
 * 列表底部统一提示组件。
 *
 * 封装加载/错误/无更多三种状态的判断逻辑，供所有分页列表页复用。
 *
 * 状态优先级：loading > error > noMore。
 * - [isLoading] 为 true 时显示 [LoadingTip]。
 * - [isError] 为 true 时显示 [ErrorTip]。
 * - [hasMore] 为 false 且列表非空时显示 [LIST_END_TEXT]。
 *
 * @param isLoading 是否正在加载。
 * @param isError 是否加载失败（超时或报错）。
 * @param hasMore 是否还有更多数据。
 * @param itemsIsEmpty 列表是否为空（空列表时不显示"没有更多"）。
 * @param errorText 具体的失败原因，null 时显示「加载失败」。
 * @param emptyText 全部加载完仍没有内容时的提示，null 时不显示。
 */
@Composable
fun ListFooterTip(
    isLoading: Boolean,
    isError: Boolean,
    hasMore: Boolean,
    itemsIsEmpty: Boolean,
    modifier: Modifier = Modifier,
    errorText: String? = null,
    emptyText: String? = null,
) {
    when {
        isLoading && itemsIsEmpty -> {
            // 首次载入：列表还是空的，把提示放到整个画面正中，而不是贴在列表顶部
            ScreenCenteredBox(modifier = modifier) { LoadingTip() }
        }

        isLoading -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                LoadingTip()
            }
        }

        isError && itemsIsEmpty -> {
            ScreenCenteredBox(modifier = modifier) { ErrorTip(text = errorText) }
        }

        isError -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                ErrorTip(text = errorText)
            }
        }

        !hasMore && itemsIsEmpty && emptyText != null -> {
            ScreenCenteredBox(modifier = modifier) { ErrorTip(text = emptyText) }
        }

        !hasMore && !itemsIsEmpty -> {
            Text(
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                text = LIST_END_TEXT,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * 让内容的垂直中心落在窗口正中：量出自身在窗口中的顶部位置 y，把高度设为「窗口高 - 2y」。
 * 用在 LazyGrid 的 item 里（item 不能 fillMaxSize）。位置未量到（或者未计到高度）前先隐藏，避免喺顶部闪一下。
 */
@Composable
private fun ScreenCenteredBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val density = LocalDensity.current
    var top by remember { mutableStateOf<Float?>(null) }
    // 上方已有轮播图等内容、起点低过屏幕中线时，没法再以整个屏幕居中，改为在剩余空间居中
    val heightPx = top?.let { if (it * 2 < windowHeight) windowHeight - 2 * it else (windowHeight - it).coerceAtLeast(0f) }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .onGloballyPositioned { top = it.positionInWindow().y }
                .then(if (heightPx != null) Modifier.height(with(density) { heightPx.toDp() }) else Modifier)
                .graphicsLayer { alpha = if (heightPx == null) 0f else 1f },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 列表已全部载入时的底部提示。 */
internal val LIST_END_TEXT: String get() = str(R.string.loading_tip_1)

// region Previews

@Preview(showBackground = true)
@Composable
private fun LoadingTipPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        LoadingTip()
    }
}

@Preview(showBackground = true)
@Composable
private fun ErrorTipPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        ErrorTip()
    }
}

@Preview(showBackground = true)
@Composable
private fun ListFooterTipLoadingPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        ListFooterTip(isLoading = true, isError = false, hasMore = true, itemsIsEmpty = true)
    }
}

@Preview(showBackground = true)
@Composable
private fun ListFooterTipErrorPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        ListFooterTip(isLoading = false, isError = true, hasMore = true, itemsIsEmpty = true)
    }
}

@Preview(showBackground = true)
@Composable
private fun ListFooterTipNoMorePreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        ListFooterTip(isLoading = false, isError = false, hasMore = false, itemsIsEmpty = false)
    }
}

// endregion
