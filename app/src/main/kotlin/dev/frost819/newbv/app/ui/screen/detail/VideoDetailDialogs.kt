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

/** 收藏夹选择弹窗。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun FavoriteFolderDialog(
    folders: List<FavoriteFolderMetadata>,
    selectedFolderIds: Set<Long>,
    onDismiss: () -> Unit,
    onUpdate: (List<Long>) -> Unit,
) {
    val selectedIds = remember { androidx.compose.runtime.mutableStateListOf<Long>() }
    val defaultFocusRequester = remember { FocusRequester() }

    LaunchedEffect(selectedFolderIds) {
        selectedIds.clear()
        selectedIds.addAll(selectedFolderIds)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier =
                Modifier
                    .focusRequester(defaultFocusRequester)
                    .onGloballyPositioned {
                        runCatching { defaultFocusRequester.requestFocus() }
                    }.width(500.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(20.dp),
        ) {
            Column {
                Text(
                    text = str(R.string.video_detail_dialogs_1),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 16.dp),
                )

                androidx.compose.foundation.layout.FlowRow(
                    modifier =
                        Modifier
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    folders.forEachIndexed { index, folder ->
                        val selected = selectedIds.contains(folder.id)
                        androidx.tv.material3.FilterChip(
                            selected = selected,
                            onClick = {
                                if (selectedIds.contains(folder.id)) {
                                    selectedIds.remove(folder.id)
                                } else {
                                    selectedIds.add(folder.id)
                                }
                                onUpdate(selectedIds.toList())
                            },
                            modifier =
                                Modifier.touchClickable(
                                    onClick = {
                                        if (selectedIds.contains(folder.id)) {
                                            selectedIds.remove(folder.id)
                                        } else {
                                            selectedIds.add(folder.id)
                                        }
                                        onUpdate(selectedIds.toList())
                                    },
                                ),
                            colors = dev.frost819.newbv.app.ui.component.readableFilterChipColors(),
                        ) {
                            Text(
                                text = folder.title,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 分 P 列表弹窗。
 *
 * 当分 P 数量超过 [PART_LIST_DIALOG_THRESHOLD] 时显示。
 * 委托给通用 [EpisodeListDialog]，每页 [PART_LIST_DIALOG_PAGE_SIZE] 个。
 *
 * @param pages 全部分 P 列表。
 * @param currentCid 当前 CID。
 * @param lastPlayedCid 上次播放 CID。
 * @param lastPlayedTime 上次播放进度（秒）。
 * @param onDismiss 关闭弹窗回调。
 * @param onSelect 选择分 P 回调。
 */
@Composable
internal fun VideoPartListDialog(
    pages: List<VideoPage>,
    currentCid: Long,
    lastPlayedCid: Long,
    lastPlayedTime: Int,
    onDismiss: () -> Unit,
    onSelect: (VideoPage) -> Unit,
) {
    EpisodeListDialog(
        title = null,
        entries = pages,
        pageSize = PART_LIST_DIALOG_PAGE_SIZE,
        keyOf = { it.cid },
        titleOf = { it.title },
        durationOf = { it.duration },
        playedOf = { if (it.cid == lastPlayedCid) lastPlayedTime else 0 },
        isCurrentOf = { it.cid == currentCid },
        tabLabelOf = { start, end -> "P$start-$end" },
        onDismiss = onDismiss,
        onSelect = onSelect,
    )
}

/**
 * UGC 合集分集列表弹窗。
 *
 * 当分集数量超过 [PART_LIST_DIALOG_THRESHOLD] 时显示。
 * 委托给通用 [EpisodeListDialog]，每页 [PART_LIST_DIALOG_PAGE_SIZE] 个。
 *
 * @param title 弹窗标题。
 * @param episodes 全部分集列表。
 * @param lastPlayedCid 上次播放 CID。
 * @param lastPlayedTime 上次播放进度（秒）。
 * @param onDismiss 关闭弹窗回调。
 * @param onSelect 选择分集回调。
 */
@Composable
internal fun VideoEpisodeListDialog(
    title: String,
    episodes: List<Episode>,
    lastPlayedCid: Long,
    lastPlayedTime: Int,
    onDismiss: () -> Unit,
    onSelect: (Episode) -> Unit,
) {
    EpisodeListDialog(
        title = title,
        entries = episodes,
        pageSize = PART_LIST_DIALOG_PAGE_SIZE,
        keyOf = { it.cid },
        titleOf = { it.title },
        durationOf = { it.duration },
        playedOf = { if (it.cid == lastPlayedCid) lastPlayedTime else 0 },
        isCurrentOf = { false },
        tabLabelOf = { start, end -> "$start-$end" },
        onDismiss = onDismiss,
        onSelect = onSelect,
    )
}
