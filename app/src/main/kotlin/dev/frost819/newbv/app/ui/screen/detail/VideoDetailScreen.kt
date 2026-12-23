package dev.frost819.newbv.app.ui.screen.detail

import androidx.compose.runtime.mutableIntStateOf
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

internal const val PART_LIST_DIALOG_THRESHOLD = 5
internal const val PART_LIST_DIALOG_PAGE_SIZE = 20

/**
 * 视频详情页路由注册。
 *
 * 从 [VideoDetailRoute] 读取 aid，通过 Hilt 注入 [VideoDetailViewModel]。
 */
fun NavGraphBuilder.videoDetailScreen(navController: NavController) {
    composable<VideoDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<VideoDetailRoute>()
        VideoDetailScreen(
            navController = navController,
            aid = route.aid,
        )
    }
}

/**
 * 视频详情页。
 *
 * 布局自上而下：
 * 1. 封面 + 标题/统计/UP/操作按钮
 * 2. 视频简介
 * 3. 分 P 列表（始终显示，含历史进度条）
 * 4. 合集列表（文字按钮 + 进度条）
 * 5. 相关视频（封面 + 标题 + UP + 播放量/弹幕/时长）
 */
@Composable
private fun VideoDetailScreen(
    navController: NavController,
    aid: Long,
) {
    val viewModel: VideoDetailViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is VideoDetailUiEffect.ShowToast -> {
                    ToastUtils.show(context, effect.message)
                }
                is VideoDetailUiEffect.NavigateToSeason -> {
                    // TODO(实现 PGC 番剧详情页跳转)
                }
            }
        }
    }

    // 整页共享玻璃板：焦点在按钮、标签、选集、卡片之间以弹簧动画飞动
    dev.frost819.newbv.app.ui.component.GlassHighlightBox(Modifier.fillMaxSize()) {
    when {
        state.loading && state.detail == null -> LoadingScreen()
        state.error && state.detail == null -> {
            ErrorScreen(
                message = state.errorTip,
                onRetry = { viewModel.loadVideoDetail() },
            )
        }
        state.detail != null -> {
            val commentViewModel: CommentViewModel = hiltViewModel()
            VideoDetailContent(
                detail = state.detail!!,
                state = state,
                viewModel = viewModel,
                navController = navController,
                lastPlayedCid = state.historyLastPlayedCid,
                lastPlayedTime = state.historyLastPlayedTime,
                commentViewModel = commentViewModel,
            )
        }
    }
    }
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        LoadingTip()
    }
}

@Composable
private fun ErrorScreen(
    message: String,
    onRetry: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = message.ifBlank { str(R.string.common_11) },
                color = MaterialTheme.colorScheme.onSurface,
            )
            dev.frost819.newbv.app.ui.component.GlassSurface(
                modifier =
                    Modifier
                        .focusRequester(focusRequester)
                        .touchClickable(onClick = onRetry),
                onClick = onRetry,
                idleContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                geometry = dev.frost819.newbv.app.ui.component.GlassGeometry.Row,
            ) {
                Text(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    text = str(R.string.common_10),
                )
            }
        }
    }
}

@Composable
private fun VideoDetailContent(
    detail: VideoDetail,
    state: VideoDetailUiState,
    viewModel: VideoDetailViewModel,
    navController: NavController,
    lastPlayedCid: Long,
    lastPlayedTime: Int,
    commentViewModel: CommentViewModel,
) {
    val scrollState = rememberScrollState()
    val focusSaver = rememberFocusSaver()
    focusSaver.RestoreFocus()

    var showPartListDialog by remember { mutableStateOf(false) }
    var showSeasonListDialog by remember { mutableStateOf(false) }
    var showFavoriteDialog by remember { mutableStateOf(false) }
    var seasonDialogSectionIndex by remember { mutableIntStateOf(0) }
    var seasonDialogEpisodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var seasonDialogTitle by remember { mutableStateOf("") }
    var showCommentsDialog by remember { mutableStateOf(false) }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = 64.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        VideoInfoHeader(
            detail = detail,
            isLiked = state.isLiked,
            isCoined = state.isCoined,
            isFavorite = state.isFavorite,
            isFollowing = state.isFollowing,
            onToggleLike = { viewModel.toggleLike(!state.isLiked) },
            onSendCoin = { viewModel.sendCoin() },
            onOneClickTriple = { viewModel.oneClickTripleAction() },
            onToggleFavorite = {
                if (state.isFavorite) {
                    showFavoriteDialog = true
                } else {
                    viewModel.toggleFavorite()
                }
            },
            onToggleFollow = { viewModel.toggleFollow() },
            onShowComments = { showCommentsDialog = true },
            onClickTag = { tag ->
                navController.navigate(SearchResultRoute(keyword = tag.name))
            },
            onPlayVideo = {
                val playCid = lastPlayedCid.takeIf { it != 0L } ?: detail.cid
                viewModel.updateVideoList(detail.aid, playCid, detail.title)
                navController.navigate(
                    VideoPlayerRoute(
                        aid = detail.aid,
                        cid = playCid,
                        bvid = detail.bvid,
                        title = detail.title,
                        cover = detail.cover,
                    ),
                ) {
                    popUpTo<VideoPlayerRoute> { inclusive = true }
                    launchSingleTop = true
                }
            },
            onClickUp = {
                navController.navigate(
                    UserSpaceRoute(mid = detail.author.mid, name = detail.author.name, face = detail.author.face),
                )
            },
            focusSaver = focusSaver,
        )

        if (detail.description.isNotBlank()) {
            VideoDescription(
                description = detail.description,
                focusSaver = focusSaver,
            )
        }

        VideoPartRow(
            pages = detail.pages,
            currentCid = detail.cid,
            lastPlayedCid = lastPlayedCid,
            lastPlayedTime = lastPlayedTime,
            onClick = { page ->
                viewModel.updateVideoList(detail.aid, page.cid, detail.title)
                navController.navigate(
                    VideoPlayerRoute(
                        aid = detail.aid,
                        cid = page.cid,
                        title = detail.title,
                        cover = detail.cover,
                    ),
                ) {
                    popUpTo<VideoPlayerRoute> { inclusive = true }
                    launchSingleTop = true
                }
            },
            onShowPartListDialog = { showPartListDialog = true },
            focusSaver = focusSaver,
        )

        detail.ugcSeason?.let { season ->
            season.sections.forEachIndexed { sectionIndex, section ->
                VideoUgcSeasonRow(
                    title = if (season.sections.size == 1) season.title else section.title,
                    episodes = section.episodes,
                    lastPlayedCid = lastPlayedCid,
                    lastPlayedTime = lastPlayedTime,
                    onClick = { episode ->
                        viewModel.updateVideoList(sectionIndex)
                        navController.navigate(
                            VideoPlayerRoute(
                                aid = episode.aid,
                                cid = episode.cid,
                                title = episode.title,
                                cover = episode.cover,
                            ),
                        ) {
                            popUpTo<VideoPlayerRoute> { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onShowListDialog = {
                        seasonDialogSectionIndex = sectionIndex
                        seasonDialogEpisodes = section.episodes
                        seasonDialogTitle = if (season.sections.size == 1) season.title else section.title
                        showSeasonListDialog = true
                    },
                    focusSaver = focusSaver,
                )
            }
        }

        if (detail.relatedVideos.isNotEmpty()) {
            RelatedVideoRow(
                videos = detail.relatedVideos,
                onClick = { cardData -> navController.navigateFromVideoCard(cardData) },
                navController = navController,
                focusSaver = focusSaver,
            )
        }
    }

    if (showPartListDialog) {
        VideoPartListDialog(
            pages = detail.pages,
            currentCid = detail.cid,
            lastPlayedCid = lastPlayedCid,
            lastPlayedTime = lastPlayedTime,
            onDismiss = { showPartListDialog = false },
            onSelect = { page ->
                showPartListDialog = false
                viewModel.updateVideoList(detail.aid, page.cid, detail.title)
                navController.navigate(
                    VideoPlayerRoute(
                        aid = detail.aid,
                        cid = page.cid,
                        title = detail.title,
                        cover = detail.cover,
                    ),
                ) {
                    popUpTo<VideoPlayerRoute> { inclusive = true }
                    launchSingleTop = true
                }
            },
        )
    }

    if (showSeasonListDialog) {
        VideoEpisodeListDialog(
            title = seasonDialogTitle,
            episodes = seasonDialogEpisodes,
            lastPlayedCid = lastPlayedCid,
            lastPlayedTime = lastPlayedTime,
            onDismiss = { showSeasonListDialog = false },
            onSelect = { episode ->
                showSeasonListDialog = false
                viewModel.updateVideoList(seasonDialogSectionIndex)
                navController.navigate(
                    VideoPlayerRoute(
                        aid = episode.aid,
                        cid = episode.cid,
                        title = episode.title,
                        cover = episode.cover,
                    ),
                ) {
                    popUpTo<VideoPlayerRoute> { inclusive = true }
                    launchSingleTop = true
                }
            },
        )
    }

    if (showFavoriteDialog) {
        FavoriteFolderDialog(
            folders = state.favoriteFolders,
            selectedFolderIds = state.videoFavoriteFolderIds,
            onDismiss = { showFavoriteDialog = false },
            onUpdate = { folderIds ->
                viewModel.updateFavorite(folderIds)
            },
        )
    }

    if (showCommentsDialog) {
        CommentsDialog(
            aid = detail.aid,
            mode = CommentDialogMode.Detail,
            viewModel = commentViewModel,
            onDismiss = { showCommentsDialog = false },
        )
    }
}
