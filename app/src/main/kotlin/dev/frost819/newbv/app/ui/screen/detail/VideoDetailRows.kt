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

/**
 * 分 P 列表行。
 *
 * 始终显示（即使只有 1 个分 P），让用户看到历史进度。
 * 超过 [PART_LIST_DIALOG_THRESHOLD] 个分 P 时显示网格按钮，点击弹出分页弹窗。
 * 有历史记录且分 P 数 > 1 时显示历史跳转按钮。
 *
 * @param pages 分 P 列表。
 * @param currentCid 当前播放的 CID。
 * @param lastPlayedCid 上次播放的 CID。
 * @param lastPlayedTime 上次播放进度（秒）。
 * @param onClick 点击分 P 回调。
 * @param onShowPartListDialog 点击网格按钮回调。
 */
@Composable
internal fun VideoPartRow(
    pages: List<VideoPage>,
    currentCid: Long,
    lastPlayedCid: Long,
    lastPlayedTime: Int,
    onClick: (VideoPage) -> Unit,
    onShowPartListDialog: () -> Unit,
    focusSaver: FocusSaver,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 50.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = str(R.string.video_detail_rows_1),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (pages.size > PART_LIST_DIALOG_THRESHOLD) {
                dev.frost819.newbv.app.ui.component.GlassSurface(
                    onClick = onShowPartListDialog,
                    modifier = Modifier.touchClickable(onClick = onShowPartListDialog),
                    idleContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    geometry = dev.frost819.newbv.app.ui.component.GlassGeometry.Icon,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Apps,
                        contentDescription = str(R.string.common_12),
                        modifier =
                            Modifier
                                .padding(4.dp)
                                .size(20.dp),
                    )
                }
            }
            if (pages.size > 1 && lastPlayedCid != 0L) {
                val lastPage = pages.find { it.cid == lastPlayedCid }
                if (lastPage != null) {
                    dev.frost819.newbv.app.ui.component.GlassSurface(
                        onClick = { onClick(lastPage) },
                        modifier = Modifier.touchClickable(onClick = { onClick(lastPage) }),
                        idleContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        geometry = dev.frost819.newbv.app.ui.component.GlassGeometry.Icon,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = str(R.string.common_7),
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = str(R.string.video_detail_rows_2, lastPage.index),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }
        val focusRequester = focusSaver.focusRequesterFor("parts")
        LazyRow(
            modifier =
                Modifier
                    .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey("parts") }
                    .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(horizontal = 50.dp),
        ) {
            items(pages) { page ->
                val played = if (page.cid == lastPlayedCid) lastPlayedTime else 0
                EpisodeListButton(
                    title = page.title,
                    duration = page.duration,
                    played = played,
                    isCurrent = page.cid == currentCid,
                    onClick = { onClick(page) },
                    modifier =
                        if (page == pages.first()) {
                            Modifier.focusRequester(focusRequester).focusSaverItem(focusSaver, "part_${page.cid}")
                        } else {
                            Modifier.focusSaverItem(focusSaver, "part_${page.cid}")
                        },
                )
            }
        }
    }
}

/**
 * UGC 合集分集列表行。
 *
 * 文字按钮样式（无封面），带历史进度条。
 * 超过 [PART_LIST_DIALOG_THRESHOLD] 个分集时显示网格按钮，点击弹出分页弹窗。
 * 有历史记录且分集数 > 1 时显示历史跳转按钮。
 *
 * @param title 行标题。
 * @param episodes 分集列表。
 * @param lastPlayedCid 上次播放的 CID。
 * @param lastPlayedTime 上次播放进度（秒）。
 * @param onClick 点击分集回调。
 * @param onShowListDialog 点击网格按钮回调。
 */
@Composable
internal fun VideoUgcSeasonRow(
    title: String,
    episodes: List<Episode>,
    lastPlayedCid: Long,
    lastPlayedTime: Int,
    onClick: (Episode) -> Unit,
    onShowListDialog: () -> Unit,
    focusSaver: FocusSaver,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 50.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (episodes.size > PART_LIST_DIALOG_THRESHOLD) {
                dev.frost819.newbv.app.ui.component.GlassSurface(
                    onClick = onShowListDialog,
                    modifier = Modifier.touchClickable(onClick = onShowListDialog),
                    idleContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    geometry = dev.frost819.newbv.app.ui.component.GlassGeometry.Icon,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Apps,
                        contentDescription = str(R.string.common_12),
                        modifier =
                            Modifier
                                .padding(4.dp)
                                .size(20.dp),
                    )
                }
            }
        }
        val focusRequester = focusSaver.focusRequesterFor("seasons")
        LazyRow(
            modifier =
                Modifier
                    .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey("seasons") }
                    .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(horizontal = 50.dp),
        ) {
            items(episodes) { episode ->
                val played = if (episode.cid == lastPlayedCid) lastPlayedTime else 0
                EpisodeListButton(
                    title = episode.title,
                    duration = episode.duration,
                    played = played,
                    isCurrent = false,
                    onClick = { onClick(episode) },
                    modifier =
                        if (episode == episodes.first()) {
                            Modifier.focusRequester(focusRequester).focusSaverItem(focusSaver, "episode_${episode.cid}")
                        } else {
                            Modifier.focusSaverItem(focusSaver, "episode_${episode.cid}")
                        },
                )
            }
        }
    }
}

@Composable
internal fun RelatedVideoRow(
    videos: List<RelatedVideo>,
    onClick: (VideoCardData) -> Unit,
    navController: NavController,
    focusSaver: FocusSaver,
) {
    val watchLaterViewModel: WatchLaterViewModel = hiltViewModel()
    CollectWatchLaterEffects(watchLaterViewModel)
    Column(
        modifier = Modifier.fillMaxWidth(),
        // 获得焦点的卡片会放大并带外框，间距太小会盖住标题
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = str(R.string.common_16),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 50.dp),
        )
        val focusRequester = focusSaver.focusRequesterFor("related")
        LazyRow(
            modifier =
                Modifier
                    .onFocusChanged { if (it.hasFocus) focusSaver.saveFocusedKey("related") }
                    .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(horizontal = 50.dp),
        ) {
            items(videos) { video ->
                val cardData = VideoCardData.fromRelatedVideo(video)
                SmallVideoCard(
                    modifier =
                        if (video == videos.first()) {
                            Modifier
                                .width(200.dp)
                                .focusRequester(focusRequester)
                                .focusSaverItem(focusSaver, "related_${video.aid}")
                        } else {
                            Modifier
                                .width(200.dp)
                                .focusSaverItem(focusSaver, "related_${video.aid}")
                        },
                    data = cardData,
                    onClick = { onClick(cardData) },
                    onGoToDetailPage = { onClick(cardData) },
                    onGoToUpPage =
                        video.author?.mid?.let { mid ->
                            {
                                navController.navigate(
                                    UserSpaceRoute(
                                        mid = mid,
                                        name = video.author?.name ?: "",
                                        face = video.author?.face,
                                    ),
                                )
                            }
                        },
                    onAddWatchLater = { watchLaterViewModel.addToView(aid = video.aid) },
                )
            }
        }
    }
}
