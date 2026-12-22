package dev.frost819.newbv.app.ui.component

import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp

/** 長㩒上／下鍵連發時嘅最小間隔（毫秒），等 LazyVerticalGrid 有時間完成捲動同下一行排版。 */
private const val VERTICAL_REPEAT_MIN_INTERVAL_MS = 140L

/** 網格仲喺捲動中時嘅最大等待上限（毫秒），避免長㩒感覺太拖慢。 */
private const val VERTICAL_REPEAT_SCROLL_GUARD_MS = 220L

/** 記錄上次垂直移動時間（唔用 Compose State，避免每次按鍵觸發重組）。 */
private class VerticalRepeatGate {
    var lastMoveAtMs: Long = 0L
}

/**
 * 封装了 TV 焦点定轴逻辑的 [LazyVerticalGrid]。
 *
 * TV 端 D-Pad 导航时，聚焦的 item 会自动滚动到屏幕上方 [pivotFraction] 比例处，
 * 避免焦点被顶部/底部遮挡。默认 0.3f（屏幕上方 30%），符合 TV 端习惯。
 *
 * 同时对长按上/下方向键的连发事件做节流：单次按下立即响应；连发过快时等待滚动与
 * 下一行排版完成，防止 Compose 的 2D 几何焦点搜索因目标行尚未 compose 而跳去相邻列。
 *
 * @param pivotFraction 焦点 item 在屏幕上的停留位置比例 (0.0 - 1.0)。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvLazyVerticalGrid(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(0.dp),
    pivotFraction: Float = 0.3f,
    content: LazyGridScope.() -> Unit,
) {
    val bringIntoViewSpec =
        remember(pivotFraction) {
            object : BringIntoViewSpec {
                override fun calculateScrollDistance(
                    offset: Float,
                    size: Float,
                    containerSize: Float,
                ): Float {
                    val targetPosition = containerSize * pivotFraction
                    return offset - targetPosition
                }
            }
        }

    CompositionLocalProvider(
        LocalBringIntoViewSpec provides bringIntoViewSpec,
    ) {
        LazyVerticalGrid(
            columns = columns,
            modifier = modifier.throttleVerticalRepeat(state),
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            horizontalArrangement = horizontalArrangement,
            content = content,
        )
    }
}

/**
 * 對長㩒上／下方向鍵嘅連發事件做節流：
 * 單次按下立即響應；連發過快或網格仲捲動緊時等下一行完成排版，避免跳去隔離欄。
 */
@Composable
internal fun Modifier.throttleVerticalRepeat(state: LazyGridState): Modifier {
    val repeatGate = remember { VerticalRepeatGate() }
    return onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val isVertical = event.key == Key.DirectionUp || event.key == Key.DirectionDown
        if (!isVertical) return@onPreviewKeyEvent false

        val now = SystemClock.uptimeMillis()
        if (event.nativeKeyEvent.repeatCount == 0) {
            repeatGate.lastMoveAtMs = now
            return@onPreviewKeyEvent false
        }

        val elapsed = now - repeatGate.lastMoveAtMs
        val tooFast =
            elapsed < VERTICAL_REPEAT_MIN_INTERVAL_MS ||
                (state.isScrollInProgress && elapsed < VERTICAL_REPEAT_SCROLL_GUARD_MS)
        if (tooFast) {
            true
        } else {
            repeatGate.lastMoveAtMs = now
            false
        }
    }
}
