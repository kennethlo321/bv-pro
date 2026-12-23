package dev.frost819.newbv.app.ui.component.videocard

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.app.ui.component.rememberGlassFocusProgress
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.frost819.newbv.R
import dev.frost819.newbv.app.ui.component.GLASS_FOCUS_SCALE
import dev.frost819.newbv.app.ui.component.glassFocusSource
import dev.frost819.newbv.core.focus.touchClickable
import dev.frost819.newbv.core.interaction.InputMethod
import dev.frost819.newbv.core.interaction.currentInputMethod

/**
 * 小型视频卡片。
 *
 * 展示视频封面、播放数/弹幕数/时长、标题、UP 主名、发布时间。
 * 支持长按显示快捷操作（稍后再看/详情/UP 页）。
 *
 * 长按行为：
 * - 长按后操作按钮叠加在变暗的封面上（封面保留，关闭时无需重新加载图片）
 * - 自动将焦点移至第一个操作按钮
 * - 只吞掉触发长按的那次 OK 键（按住的重复事件和松开），之后第一次按 OK 立即生效
 *
 * @param data 卡片数据。
 * @param onClick 点击卡片回调。
 * @param onAddWatchLater 稍后再看回调（null 时不显示按钮）。
 * @param onGoToDetailPage 详情页回调（null 时不显示按钮）。
 * @param onGoToUpPage UP 主页回调（null 时不显示按钮）。
 * @param onRemoveWatchLater 移除稍后再看回调（null 时不显示按钮）。
 */
@Composable
fun SmallVideoCard(
    modifier: Modifier = Modifier,
    data: VideoCardData,
    onClick: () -> Unit,
    onAddWatchLater: (() -> Unit)? = null,
    onGoToDetailPage: (() -> Unit)? = null,
    onGoToUpPage: (() -> Unit)? = null,
    onRemoveWatchLater: (() -> Unit)? = null,
) {
    var showActions by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    // 长按触发时 OK 键仍按着：其重复按下与松开会落到新聚焦的按钮上，需吞掉
    var swallowHeldOk by remember { mutableStateOf(false) }
    val firstButtonRequester = remember { FocusRequester() }
    val isTouchMode = currentInputMethod() == InputMethod.Touch

    // 按显示顺序排列；第一个按钮接收焦点
    val actions =
        listOfNotNull(
            onRemoveWatchLater?.let { CardAction(R.drawable.remove_from_list, str(R.string.small_video_card_1), it) },
            onAddWatchLater?.let { CardAction(R.drawable.add_to_list, str(R.string.common_6), it) },
            onGoToDetailPage?.let { CardAction(R.drawable.info_24px, str(R.string.small_video_card_2), it) },
            onGoToUpPage?.let { CardAction(R.drawable.contact_page_24px, str(R.string.small_video_card_3), it) },
        )
    val openActions = {
        if (actions.isNotEmpty()) {
            swallowHeldOk = !isTouchMode
            showActions = true
        }
    }

    // 只在操作按钮显示时注册返回键回调
    if (showActions) {
        BackHandler { showActions = false }
    }

    LaunchedEffect(showActions) {
        if (showActions) firstButtonRequester.requestFocus()
    }

    // SmartTube 式整卡：封面与信息区合成一张卡，整卡放大；聚焦时信息区变白、文字变深
    val focusProgress = rememberGlassFocusProgress(focused)
    val cardShape = MaterialTheme.shapes.large
    Column(
        modifier =
            modifier
                .glassFocusSource(focused)
                .fillMaxWidth()
                .graphicsLayer {
                    val s = 1f + (GLASS_FOCUS_SCALE - 1f) * focusProgress.value
                    scaleX = s
                    scaleY = s
                    shape = cardShape
                    clip = true
                    // 整卡渲染进离屏缓冲：卡片内容不变时，玻璃框移动、放大、滚动都只合成这张贴图，
                    // 不用每帧重画封面和几十个中文字（电视 GPU 上这是卡顿的主因）
                    compositingStrategy = CompositingStrategy.Offscreen
                },
    ) {
        // 不用 TV Material 的 Card：它的缩放、边框、光晕、按压动画在这里全部关掉了，
        // 却仍要为每张卡建立一整套交互状态和动画，滚动出新一行时是主要开销。
        // 改为普通可聚焦 Box，自己处理 OK 键：松开 = 点击，按住到系统长按 = 打开操作。
        val okPress = remember { OkPress() }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.6f)
                    .onFocusChanged { focusState ->
                        focused = focusState.hasFocus
                        if (!focusState.hasFocus) {
                            showActions = false
                            okPress.reset()
                        }
                    }.onKeyEvent { event ->
                        if (!event.isOkKey()) return@onKeyEvent false
                        val native = event.nativeKeyEvent
                        when (event.type) {
                            KeyEventType.KeyDown -> {
                                if (native.repeatCount == 0) {
                                    okPress.down = true
                                    okPress.longFired = false
                                } else if (okPress.down && !okPress.longFired && (native.isLongPress || native.repeatCount >= 1)) {
                                    okPress.longFired = true
                                    openActions()
                                }
                                true
                            }

                            KeyEventType.KeyUp -> {
                                val click = okPress.down && !okPress.longFired
                                okPress.reset()
                                if (click && !showActions) onClick()
                                true
                            }

                            else -> false
                        }
                    }.focusable()
                    .touchClickable(
                        onClick = { if (!showActions) onClick() },
                        onLongClick = openActions,
                    ),
        ) {
            Box {
                CardCover(
                    cover = data.cover,
                    play = data.playString,
                    danmaku = data.danmakuString,
                    time = data.timeString,
                    progress = data.progress,
                )
                if (showActions) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.6f))
                                .padding(16.dp)
                                .onPreviewKeyEvent { event ->
                                    if (!swallowHeldOk) return@onPreviewKeyEvent false
                                    val isOk =
                                        event.key == Key.DirectionCenter ||
                                            event.key == Key.Enter ||
                                            event.key == Key.NumPadEnter
                                    val isFreshPress =
                                        event.type == KeyEventType.KeyDown &&
                                            event.nativeKeyEvent.repeatCount == 0
                                    when {
                                        // 其他键或一次全新的 OK：长按那次已结束，不再拦截
                                        !isOk || isFreshPress -> {
                                            swallowHeldOk = false
                                            false
                                        }

                                        event.type == KeyEventType.KeyUp -> {
                                            swallowHeldOk = false
                                            true
                                        }

                                        else -> true
                                    }
                                },
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        actions.forEachIndexed { index, action ->
                            IconButton(
                                onClick = action.onClick,
                                modifier =
                                    (if (index == 0) Modifier.focusRequester(firstButtonRequester) else Modifier)
                                        .touchClickable(onClick = action.onClick),
                            ) {
                                Icon(
                                    painter = painterResource(id = action.icon),
                                    contentDescription = action.label,
                                )
                            }
                        }
                    }
                }
            }
        }

        CardInfo(
            modifier = Modifier.fillMaxWidth(),
            title = data.title,
            upName = data.upName,
            pubTime = data.pubTime,
            highlighted = focused,
        )
    }
}

/** 卡片上一次 OK 键按下的进度（不是 Compose 状态：只在按键回调里读写，不触发重组）。 */
private class OkPress {
    var down = false
    var longFired = false

    fun reset() {
        down = false
        longFired = false
    }
}

private fun KeyEvent.isOkKey(): Boolean = key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter

/** 长按后显示的一个操作按钮。 */
private data class CardAction(
    @param:DrawableRes val icon: Int,
    val label: String,
    val onClick: () -> Unit,
)


/**
 * 卡片封面区域。
 *
 * 封面图片 + 底部渐变遮罩 + 播放数/弹幕数/时长统计。
 */
@Composable
private fun CardCover(
    modifier: Modifier = Modifier,
    cover: String,
    play: String,
    danmaku: String,
    time: String,
    progress: Float? = null,
) {
    Box(
        modifier =
            modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // 加载中/失败时的底色（原来由 Card 的容器色提供），只在没有图片时画
        val placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceVariant)
        AsyncImage(
            modifier =
                Modifier.fillMaxSize(),
            model = cover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            placeholder = placeholder,
            error = placeholder,
        )

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.7f),
                                ),
                        ),
                    ),
        )

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (play.isNotBlank()) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_play_count),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = play,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
            }
            if (danmaku.isNotBlank()) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_danmaku_count),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = danmaku,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = time,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                maxLines = 1,
            )
        }

        if (progress != null && progress > 0f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.3f)),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.secondary),
                )
            }
        }
    }
}

/** 上次算出的两行标题高度；所有卡片样式相同，只需计算一次（只在主线程读写）。 */
private var cachedTwoLineHeight: Triple<TextStyle, Density, Dp>? = null

/**
 * 两行中文标题的高度。
 *
 * 不用 `minLines = 2`：它按拉丁字体的行高预留空间，中文字体行高较大，
 * 只有一行标题的卡片会比旁边两行标题的矮一截。
 */
@Composable
private fun twoLineHeight(style: TextStyle): Dp {
    val density = LocalDensity.current
    val fontResolver = LocalFontFamilyResolver.current
    cachedTwoLineHeight?.let { if (it.first == style && it.second == density) return it.third }
    val height =
        TextMeasurer(fontResolver, density, LayoutDirection.Ltr, cacheSize = 0)
            .measure("國\n國", style)
            .size.height
    return with(density) { height.toDp() }.also { cachedTwoLineHeight = Triple(style, density, it) }
}

/**
 * 卡片信息区域。
 *
 * 标题（2 行省略）+ UP 主名 + 发布时间。
 */
@Composable
private fun CardInfo(
    modifier: Modifier = Modifier,
    title: String,
    upName: String,
    pubTime: String?,
    highlighted: Boolean = false,
) {
    // SmartTube 式信息区：平时深灰底浅色字；聚焦时白底深色字
    val background by animateColorAsState(
        if (highlighted) Color.White else MaterialTheme.colorScheme.surfaceVariant,
        tween(120),
        label = "card-info-bg",
    )
    val titleColor = if (highlighted) Color(0xFF1A1A1A) else MaterialTheme.colorScheme.onSurface
    val metaColor = if (highlighted) Color(0xFF5A5A5A) else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier =
            modifier
                .drawBehind { drawRect(background) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = titleColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().heightIn(min = twoLineHeight(MaterialTheme.typography.titleMedium)),
        )
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_up),
                contentDescription = null,
                tint = metaColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                modifier = Modifier.weight(1f),
                text = upName,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = metaColor,
            )
            Text(
                text = pubTime ?: "",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = metaColor,
            )
        }
    }
}

// region Previews

@Preview(showBackground = true)
@Composable
private fun SmallVideoCardPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        SmallVideoCard(
            modifier = Modifier.width(380.dp),
            data =
                VideoCardData(
                    avid = 1L,
                    cid = 10L,
                    title = "這是一個測試影片標題，可能會很長很長很長很長很長",
                    cover = "",
                    upName = "測試UP主名稱",
                    upMid = 100L,
                    playString = "12.3萬",
                    danmakuString = "9999",
                    timeString = "10:42",
                    pubTime = "7月29日",
                ),
            onClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CardCoverPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        Box(modifier = Modifier.width(380.dp)) {
            Box(modifier = Modifier.aspectRatio(1.6f)) {
                CardCover(
                    cover = "",
                    play = "12.3萬",
                    danmaku = "9999",
                    time = "10:42",
                    progress = 0.6f,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CardInfoPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        Box(modifier = Modifier.width(380.dp)) {
            CardInfo(
                title = "這是一個測試影片標題，可能會很長很長很長很長很長",
                upName = "測試UP主名稱",
                pubTime = "7月29日",
            )
        }
    }
}

// endregion
