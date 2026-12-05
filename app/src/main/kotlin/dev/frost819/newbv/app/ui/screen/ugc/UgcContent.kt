package dev.frost819.newbv.app.ui.screen.ugc

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import dev.frost819.newbv.app.ui.component.LoadingTip
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.ListFooterTip
import dev.frost819.newbv.app.ui.component.TopNav
import dev.frost819.newbv.app.ui.component.TopNavItem
import dev.frost819.newbv.app.ui.component.TvLazyVerticalGrid
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.app.ui.component.videocard.SmallVideoCard
import dev.frost819.newbv.app.ui.component.videocard.VideoCardData
import dev.frost819.newbv.app.ui.navigation.navigateFromVideoCard
import dev.frost819.newbv.app.util.formatHourMinSec
import dev.frost819.newbv.app.util.toWanString
import dev.frost819.newbv.app.viewmodel.ugc.UgcViewModel
import dev.frost819.newbv.biliapi.entity.ugc.UgcTypeV2
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.material3.Scaffold as Material3Scaffold

/**
 * UGC 分区顶部导航项。
 *
 * 仅包含一级分区（有 channelId 的 [UgcTypeV2]）。
 *
 * @property ugcTypeV2 对应的 UGC 分区类型。
 */
enum class UgcTabItem(
    val ugcTypeV2: UgcTypeV2,
    override val displayName: String,
) : TopNavItem {
    Douga(UgcTypeV2.Douga, str(R.string.ugc_content_1)),
    Game(UgcTypeV2.Game, str(R.string.ugc_content_2)),
    Kichiku(UgcTypeV2.Kichiku, str(R.string.ugc_content_3)),
    Music(UgcTypeV2.Music, str(R.string.ugc_content_4)),
    Dance(UgcTypeV2.Dance, str(R.string.ugc_content_5)),
    Cinephile(UgcTypeV2.Cinephile, str(R.string.common_35)),
    Ent(UgcTypeV2.Ent, str(R.string.ugc_content_6)),
    Knowledge(UgcTypeV2.Knowledge, str(R.string.ugc_content_7)),
    Tech(UgcTypeV2.Tech, str(R.string.ugc_content_8)),
    Information(UgcTypeV2.Information, str(R.string.ugc_content_9)),
    Food(UgcTypeV2.Food, str(R.string.ugc_content_10)),
    Car(UgcTypeV2.Car, str(R.string.ugc_content_11)),
    Fashion(UgcTypeV2.Fashion, str(R.string.ugc_content_12)),
    Sports(UgcTypeV2.Sports, str(R.string.ugc_content_13)),
    Animal(UgcTypeV2.Animal, str(R.string.ugc_content_14)),
}

/**
 * UGC 分区内容（TopNav + 4 列网格）。
 *
 * 顶部 Tab 切换分区，内容区为视频网格 + 无限滚动。
 * 菜单键刷新当前分区数据。
 *
 * @param navFocusRequester 顶部 Tab 的焦点请求器。
 * @param navController 导航控制器。
 * @param focusSaver 焦点恢复器（由 MainScreen 共享传入）。
 * @param viewModel UGC ViewModel。
 */
@Composable
fun UgcContent(
    navFocusRequester: FocusRequester,
    navController: NavController,
    focusSaver: FocusSaver,
    viewModel: UgcViewModel = hiltViewModel(),
) {
    var selectedTab by rememberSaveable { mutableStateOf(UgcTabItem.Douga) }
    var focusOnContent by remember { mutableStateOf(false) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // 首次載入（列表仲係空）嘅「載入中」用全畫面置中嘅覆蓋層顯示，唔放入列表，
    // 避免列表入面嘅提示喺量度位置之前出現喺頂部，變成上面一個、中間一個。
    Box(modifier = Modifier.fillMaxSize()) {
        Material3Scaffold(
            // 透明：MainActivity 的 Surface 已铺满同色背景，重复铺底会让电视 GPU 每帧多填一次全屏
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopNav(
                    modifier = Modifier.focusRequester(navFocusRequester),
                    items = UgcTabItem.entries.toList(),
                    selectedIndex = UgcTabItem.entries.indexOf(selectedTab),
                    isLargePadding = !focusOnContent,
                    onSelectedChanged = { nav ->
                        val tab = nav as UgcTabItem
                        if (tab != selectedTab) {
                            selectedTab = tab
                            viewModel.switchType(tab.ugcTypeV2)
                        }
                    },
                    onClick = { nav ->
                        val tab = nav as UgcTabItem
                        viewModel.refresh()
                    },
                )
            },
        ) { innerPadding ->
            Box(
                modifier =
                    Modifier
                        .padding(innerPadding)
                        .onFocusChanged { focusOnContent = it.hasFocus }
                        .onPreviewKeyEvent { event ->
                            if (event.key == Key.Menu && event.type == KeyEventType.KeyUp) {
                                viewModel.refresh()
                                navFocusRequester.requestFocus()
                                return@onPreviewKeyEvent true
                            }
                            false
                        },
            ) {
                UgcGrid(
                    viewModel = viewModel,
                    navController = navController,
                    focusSaver = focusSaver,
                )
            }
        }
        if (uiState.loading && uiState.items.isEmpty()) {
            LoadingTip(modifier = Modifier.align(Alignment.Center))
        }
    }
}

/**
 * UGC 视频网格。
 *
 * 4 列网格 + 无限滚动，距离底部 20 条时触发加载更多。
 */
@Composable
private fun UgcGrid(
    viewModel: UgcViewModel,
    navController: NavController,
    focusSaver: FocusSaver,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()

    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index
        }.distinctUntilChanged()
            .filter { index ->
                index != null && index >= state.items.size - 20
            }.collect {
                viewModel.loadMore()
            }
    }

    TvLazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(24.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(
            items = state.items,
            key = { index, _ -> index },
        ) { index, item ->
            val cardData =
                remember(item) {
                    VideoCardData(
                        avid = item.aid,
                        title = item.title,
                        cover = item.cover,
                        playString = item.play.takeIf { it != -1 }.toWanString(),
                        danmakuString = item.danmaku.takeIf { it != -1 }.toWanString(),
                        timeString = (item.duration * 1000L).formatHourMinSec(),
                        upName = item.author,
                        upMid = item.authorMid,
                        pubTime = item.pubTime,
                    )
                }
            SmallVideoCard(
                modifier = Modifier.focusSaverItem(focusSaver, "ugc_$index"),
                data = cardData,
                onClick = {
                    navController.navigateFromVideoCard(cardData)
                },
                onGoToDetailPage = {
                    navController.navigateFromVideoCard(cardData, forceDetail = true)
                },
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            ListFooterTip(
                isLoading = state.loading && state.items.isNotEmpty(),
                isError = state.error,
                hasMore = state.hasMore,
                itemsIsEmpty = state.items.isEmpty(),
            )
        }
    }
}
