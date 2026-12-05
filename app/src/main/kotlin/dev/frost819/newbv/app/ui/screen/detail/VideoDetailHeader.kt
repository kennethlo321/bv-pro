package dev.frost819.newbv.app.ui.screen.detail

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import dev.frost819.newbv.app.ui.component.glassFocusSource
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SuggestionChip
import androidx.tv.material3.SuggestionChipDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.LoadingTip
import dev.frost819.newbv.app.ui.component.UpActionButton
import dev.frost819.newbv.app.ui.component.comment.CommentDialogMode
import dev.frost819.newbv.app.ui.component.comment.CommentsDialog
import dev.frost819.newbv.app.ui.component.dialog.EpisodeListButton
import dev.frost819.newbv.app.ui.component.dialog.EpisodeListDialog
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.app.ui.component.rememberFocusSaver
import dev.frost819.newbv.app.ui.component.videocard.SmallVideoCard
import dev.frost819.newbv.app.ui.component.videocard.VideoCardData
import dev.frost819.newbv.app.ui.navigation.SearchResultRoute
import dev.frost819.newbv.app.ui.navigation.UserSpaceRoute
import dev.frost819.newbv.app.ui.navigation.VideoDetailRoute
import dev.frost819.newbv.app.ui.navigation.VideoPlayerRoute
import dev.frost819.newbv.app.ui.navigation.navigateFromVideoCard
import dev.frost819.newbv.app.util.ToastUtils
import dev.frost819.newbv.app.util.toWanString
import dev.frost819.newbv.app.viewmodel.comment.CommentViewModel
import dev.frost819.newbv.app.viewmodel.common.CollectWatchLaterEffects
import dev.frost819.newbv.app.viewmodel.common.WatchLaterViewModel
import dev.frost819.newbv.app.viewmodel.detail.VideoDetailUiEffect
import dev.frost819.newbv.app.viewmodel.detail.VideoDetailUiState
import dev.frost819.newbv.app.viewmodel.detail.VideoDetailViewModel
import dev.frost819.newbv.biliapi.entity.FavoriteFolderMetadata
import dev.frost819.newbv.biliapi.entity.video.RelatedVideo
import dev.frost819.newbv.biliapi.entity.video.Tag
import dev.frost819.newbv.biliapi.entity.video.VideoDetail
import dev.frost819.newbv.biliapi.entity.video.VideoPage
import dev.frost819.newbv.biliapi.entity.video.season.Episode
import dev.frost819.newbv.core.focus.focusInvertedColors
import dev.frost819.newbv.core.focus.touchClickable
import java.text.SimpleDateFormat
import java.util.Locale

/** 视频详情页顶部信息区（封面、标题、UP 主、统计与操作按钮）。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun VideoInfoHeader(
    detail: VideoDetail,
    isLiked: Boolean,
    isCoined: Boolean,
    isFavorite: Boolean,
    isFollowing: Boolean,
    onToggleLike: () -> Unit,
    onSendCoin: () -> Unit,
    onOneClickTriple: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleFollow: () -> Unit,
    onShowComments: () -> Unit,
    onClickTag: (Tag) -> Unit,
    onPlayVideo: () -> Unit,
    onClickUp: () -> Unit,
    focusSaver: FocusSaver,
) {
    val coverFocusRequester = focusSaver.focusRequesterFor("cover")
    val upFocusRequester = focusSaver.focusRequesterFor("up")
    val followFocusRequester = focusSaver.focusRequesterFor("follow")
    val likeFocusRequester = focusSaver.focusRequesterFor("like")
    val coinFocusRequester = focusSaver.focusRequesterFor("coin")
    val favoriteFocusRequester = focusSaver.focusRequesterFor("favorite")
    val commentsFocusRequester = focusSaver.focusRequesterFor("comments")
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    LaunchedEffect(Unit) {
        if (focusSaver.let { it.savedKeyValue() }.isEmpty()) {
            runCatching { coverFocusRequester.requestFocus() }
        }
    }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 50.dp, vertical = 16.dp),
        // 封面与右侧信息列垂直居中对齐
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var coverFocused by remember { mutableStateOf(false) }
        Card(
            modifier =
                Modifier
                    .glassFocusSource(coverFocused)
                    .focusRequester(coverFocusRequester)
                    .onFocusChanged {
                        coverFocused = it.hasFocus
                        if (it.hasFocus) focusSaver.saveFocusedKey("cover")
                    }
                    .weight(3f)
                    .fillMaxHeight()
                    .aspectRatio(1.6f)
                    .touchClickable(onClick = onPlayVideo),
            onClick = onPlayVideo,
            shape = CardDefaults.shape(MaterialTheme.shapes.large),
            // 与首页卡片一致：玻璃外圈代替描边，放大倍数与玻璃板相同
            scale = CardDefaults.scale(focusedScale = dev.frost819.newbv.app.ui.component.GLASS_FOCUS_SCALE),
            border = CardDefaults.border(focusedBorder = Border.None),
            glow = CardDefaults.glow(),
        ) {
            AsyncImage(
                modifier = Modifier.fillMaxSize(),
                model = detail.cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
            )
        }

        Spacer(modifier = Modifier.width(24.dp))

        Column(
            modifier = Modifier.weight(7f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = detail.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val stat = detail.stat
                StatText(str(R.string.video_detail_header_1, stat.view.toWanString()))
                StatSeparator()
                StatText(str(R.string.video_detail_header_2, stat.danmaku.toWanString()))
                StatSeparator()
                StatText(str(R.string.video_detail_header_3, stat.like.toWanString()))
                StatSeparator()
                StatText(str(R.string.video_detail_header_4, stat.coin.toWanString()))
                StatSeparator()
                StatText(str(R.string.video_detail_header_5, stat.favorite.toWanString()))
                StatSeparator()
                StatText(str(R.string.video_detail_header_6, dateFormat.format(detail.publishDate)))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                dev.frost819.newbv.app.ui.component.GlassSurface(
                    onClick = onClickUp,
                    modifier =
                        Modifier
                            .focusRequester(upFocusRequester)
                            .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey("up") }
                            .touchClickable(onClick = onClickUp),
                    idleContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    geometry = dev.frost819.newbv.app.ui.component.GlassGeometry.Icon,
                ) {
                    Row(
                        modifier =
                            Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AsyncImage(
                            model = detail.author.face,
                            contentDescription = null,
                            modifier =
                                Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Text(
                            text = detail.author.name,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                UpActionButton(
                    text = if (isFollowing) str(R.string.common_32) else str(R.string.common_3),
                    icon = if (isFollowing) Icons.Rounded.PersonAdd else Icons.Outlined.PersonAdd,
                    highlighted = isFollowing,
                    onClick = onToggleFollow,
                    modifier =
                        Modifier
                            .focusRequester(followFocusRequester)
                            .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey("follow") },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UpActionButton(
                    text = str(R.string.common_18),
                    icon = if (isLiked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                    highlighted = isLiked,
                    onClick = onToggleLike,
                    onLongClick = onOneClickTriple,
                    modifier =
                        Modifier
                            .focusRequester(likeFocusRequester)
                            .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey("like") },
                )
                UpActionButton(
                    text = str(R.string.common_19),
                    icon = if (isCoined) Icons.Rounded.Paid else Icons.Outlined.Paid,
                    highlighted = isCoined,
                    onClick = onSendCoin,
                    modifier =
                        Modifier
                            .focusRequester(coinFocusRequester)
                            .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey("coin") },
                )
                UpActionButton(
                    text = str(R.string.common_8),
                    icon = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                    highlighted = isFavorite,
                    onClick = onToggleFavorite,
                    modifier =
                        Modifier
                            .focusRequester(favoriteFocusRequester)
                            .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey("favorite") },
                )
                UpActionButton(
                    text = str(R.string.common_17),
                    icon = Icons.AutoMirrored.Outlined.Comment,
                    highlighted = false,
                    onClick = onShowComments,
                    modifier =
                        Modifier
                            .focusRequester(commentsFocusRequester)
                            .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey("comments") },
                )
            }

            if (detail.tags.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(detail.tags) { tag ->
                        val tagKey = "tag_${tag.id}"
                        dev.frost819.newbv.app.ui.component.GlassSurface(
                            onClick = { onClickTag(tag) },
                            modifier =
                                Modifier
                                    .focusRequester(focusSaver.focusRequesterFor(tagKey))
                                    .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey(tagKey) }
                                    .touchClickable(onClick = { onClickTag(tag) }),
                                    geometry = dev.frost819.newbv.app.ui.component.GlassGeometry.Pill,
                            outlined = true,
                        ) {
                            Text(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                text = tag.name,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 统计数字文本。 */
@Composable
internal fun StatText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 统计数字之间的分隔符。 */
@Composable
internal fun StatSeparator() {
    Text(
        text = "·",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
    )
}

/** 可展开的视频简介。 */
@Composable
internal fun VideoDescription(
    description: String,
    focusSaver: FocusSaver,
) {
    var expanded by remember { mutableStateOf(false) }
    val focusRequester = focusSaver.focusRequesterFor("description")

    dev.frost819.newbv.app.ui.component.GlassSurface(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 50.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey("description") }
                .touchClickable(onClick = { expanded = !expanded }),
        idleContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        onClick = { expanded = !expanded },
        geometry = dev.frost819.newbv.app.ui.component.GlassGeometry.Row,
    ) {
        Text(
            modifier =
                Modifier
                    .padding(16.dp)
                    .animateContentSize(),
            text = description,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
