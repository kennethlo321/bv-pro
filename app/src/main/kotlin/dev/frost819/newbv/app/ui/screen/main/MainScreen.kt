package dev.frost819.newbv.app.ui.screen.main

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import dev.frost819.newbv.app.ui.component.LocalGlassHighlight
import dev.frost819.newbv.app.ui.component.GlassHighlightState
import dev.frost819.newbv.app.ui.component.GlassHighlightLayer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.FocusDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import dev.frost819.newbv.app.ui.component.rememberDoublePressExit
import dev.frost819.newbv.app.ui.component.rememberFocusSaver
import dev.frost819.newbv.app.ui.component.user.UserPanel
import dev.frost819.newbv.app.ui.screen.home.HomeContent
import dev.frost819.newbv.app.viewmodel.user.UserViewModel
import dev.frost819.newbv.data.datastore.LeftNaviItem
import dev.frost819.newbv.data.datastore.Prefs

/**
 * 主页面框架。
 *
 * 全屏内容区（[AnimatedContent] 切换）+ 左侧导航栏（平时收起，焦点进入时滑出并叠在内容上）。
 *
 * 左侧栏：用户头像（点击显示 [UserPanel]）+ 6 导航项 + 设置。
 * 内容区：Home / Search / Personal / UGC / PGC / Live（后 5 项为占位）。
 *
 * 双击返回退出：首次返回显示 Toast，3 秒内再次返回退出 App。
 *
 * @param navController 导航控制器（跳转设置/登录等页面）。
 */
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    navController: NavController,
    userViewModel: UserViewModel = hiltViewModel(),
) {
    val userUiState by userViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showUserPanel by remember { mutableStateOf(false) }
    var selectedDrawerItem by rememberSaveable { mutableStateOf(Prefs.homeLeftNavItem) }
    var focusInitialized by rememberSaveable { mutableStateOf(false) }
    // 左侧栏平时收起；焦点进入（在内容区一直向左到尽头）时滑出，叠在内容上不挤压布局
    var railFocused by remember { mutableStateOf(false) }
    var railWidthPx by remember { mutableIntStateOf(0) }
    val railShown = animateFloatAsState(if (railFocused) 1f else 0f, tween(RAIL_ANIM_MS), label = "rail")
    // 正在从内容区左边缘打开侧栏（焦点尚未进入）时也允许侧栏项获得焦点
    var railOpening by remember { mutableStateOf(false) }
    val railEntryRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val glassHighlight = remember { GlassHighlightState() }

    val homeFocusRequester = remember { FocusRequester() }
    val focusSaver = rememberFocusSaver()

    // 仅"返回 MainScreen"时恢复焦点；首次进入不恢复，
    // 否则启动阶段系统自动聚焦左侧栏头像产生的 key 会把焦点抢回头像。
    if (focusInitialized) {
        focusSaver.RestoreFocus()
    }

    val handleBack =
        rememberDoublePressExit(
            onExit = { (context as? android.app.Activity)?.finish() },
            message = str(R.string.main_screen_1),
        )

    // 返回 true 表示已把焦点移入内容区入口；返回 false 时由左侧栏回退到
    // 焦点系统的默认右向搜索（内容区入口被懒列表回收时，见 issue #287）。
    val onFocusToContent: () -> Boolean = {
        runCatching { homeFocusRequester.requestFocus() }.isSuccess
    }

    LaunchedEffect(Unit) {
        if (!focusInitialized) {
            focusInitialized = true
            // 冷启动时 Compose 会默认聚焦首个可聚焦元素（左侧栏头像），
            // 该焦点会被 FocusSaver 记录，导致 RestoreFocus 随后把焦点抢回头像。
            // 首次进入时先清除这个被污染的 key，再强制聚焦内容区。
            focusSaver.clearFocusedKey()
            onFocusToContent()
        }
    }

    // 在侧栏按 OK 选中某项后，等新页面出现再把焦点移入内容区，侧栏随之收起
    var contentFocusRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(contentFocusRequest) {
        if (contentFocusRequest == 0) return@LaunchedEffect
        // 切页动画期间旧页面仍在，先等它退场，否则焦点会落在即将被移除的旧页面上
        kotlinx.coroutines.delay(RAIL_SWITCH_SETTLE_MS)
        repeat(40) {
            if (!railFocused || onFocusToContent()) return@LaunchedEffect
            kotlinx.coroutines.delay(50)
        }
        focusManager.moveFocus(FocusDirection.Right)
    }

    BackHandler {
        handleBack()
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .onKeyEvent { event ->
                        // 内容区没有消费的左键：还能向左移就移；已到左边缘才打开侧栏
                        if (railFocused || event.type != KeyEventType.KeyDown || event.key != Key.DirectionLeft) {
                            return@onKeyEvent false
                        }
                        if (focusManager.moveFocus(FocusDirection.Left)) return@onKeyEvent true
                        railOpening = true
                        runCatching { railEntryRequester.requestFocus() }.isSuccess
                    },
        ) {
            CompositionLocalProvider(LocalGlassHighlight provides glassHighlight) {
            Box(modifier = Modifier) {
                AnimatedContent(
                    targetState = selectedDrawerItem,
                    label = "main-animated-content",
                    transitionSpec = {
                        val coefficient = 20
                        if (targetState.ordinal < initialState.ordinal) {
                            fadeIn() + slideInVertically { -it / coefficient } togetherWith
                                fadeOut() + slideOutVertically { it / coefficient }
                        } else {
                            fadeIn() + slideInVertically { it / coefficient } togetherWith
                                fadeOut() + slideOutVertically { -it / coefficient }
                        }
                    },
                ) { screen ->
                    when (screen) {
                        LeftNaviItem.Home ->
                            HomeContent(
                                navFocusRequester = homeFocusRequester,
                                navController = navController,
                                focusSaver = focusSaver,
                            )
                        LeftNaviItem.Search -> {
                            val searchInputViewModel: dev.frost819.newbv.app.viewmodel.search.SearchInputViewModel =
                                androidx.hilt.navigation.compose
                                    .hiltViewModel()
                            dev.frost819.newbv.app.ui.screen.search.SearchInputContent(
                                viewModel = searchInputViewModel,
                                focusRequester = homeFocusRequester,
                                focusSaver = focusSaver,
                                onSearch = { keyword ->
                                    searchInputViewModel.commitSearch(keyword) {
                                        navController.navigate(
                                            dev.frost819.newbv.app.ui.navigation
                                                .SearchResultRoute(keyword = keyword),
                                        )
                                    }
                                },
                            )
                        }
                        LeftNaviItem.Personal ->
                            dev.frost819.newbv.app.ui.screen.personal.PersonalContent(
                                navFocusRequester = homeFocusRequester,
                                navController = navController,
                                focusSaver = focusSaver,
                            )
                        LeftNaviItem.UGC ->
                            dev.frost819.newbv.app.ui.screen.ugc.UgcContent(
                                navFocusRequester = homeFocusRequester,
                                navController = navController,
                                focusSaver = focusSaver,
                            )
                        LeftNaviItem.PGC ->
                            dev.frost819.newbv.app.ui.screen.pgc.PgcContent(
                                navFocusRequester = homeFocusRequester,
                                navController = navController,
                                focusSaver = focusSaver,
                            )
                        LeftNaviItem.Live ->
                            dev.frost819.newbv.app.ui.screen.live.LiveContent(
                                navFocusRequester = homeFocusRequester,
                                navController = navController,
                                focusSaver = focusSaver,
                            )
                    }
                }
    
                if (showUserPanel) {
                    val userPanelFocusRequester = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        runCatching { userPanelFocusRequester.requestFocus() }
                    }
                    BackHandler { showUserPanel = false }
                    Dialog(
                        onDismissRequest = { showUserPanel = false },
                        properties =
                            DialogProperties(
                                usePlatformDefaultWidth = false,
                                dismissOnBackPress = true,
                            ),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.6f)),
                        ) {
                            UserPanel(
                                modifier =
                                    Modifier
                                        .align(Alignment.Center)
                                        .width(400.dp)
                                        .padding(12.dp),
                                focusRequester = userPanelFocusRequester,
                                onHide = { showUserPanel = false },
                                onGoUserSwitch = {
                                    showUserPanel = false
                                    navController.navigate(dev.frost819.newbv.app.ui.navigation.UserSwitchRoute)
                                },
                                onGoFollowList = {
                                    showUserPanel = false
                                    val uid = userUiState.uid
                                    if (uid != 0L) {
                                        navController.navigate(
                                            dev.frost819.newbv.app.ui.navigation
                                                .FollowRoute(mid = uid),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
            }
            // 全页共享的玻璃焦点框，画在内容上方（卡片区域挖空），焦点移动时以弹簧动画飞到新卡片
            GlassHighlightLayer(state = glassHighlight)
        }

        // 侧栏展开时压暗左侧内容，保证图标可读
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = railShown.value }
                    .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent))),
        )

        LeftNaviContent(
            modifier =
                Modifier
                    .onSizeChanged { railWidthPx = it.width }
                    .onFocusChanged {
                        railFocused = it.hasFocus
                        if (it.hasFocus) railOpening = false
                    }
                    .graphicsLayer { translationX = -railWidthPx * (1f - railShown.value) },
            isLogin = userUiState.isLogin,
            avatar = userUiState.avatar,
            selectedItem = selectedDrawerItem,
            onLeftNaviItemChanged = {
                if (it == selectedDrawerItem) {
                    if (!onFocusToContent()) focusManager.moveFocus(FocusDirection.Right)
                } else {
                    selectedDrawerItem = it
                    contentFocusRequest++
                }
            },
            onOpenSettings = {
                navController.navigate(dev.frost819.newbv.app.ui.navigation.SettingsRoute)
            },
            onFocusToContent = onFocusToContent,
            onShowUserPanel = {
                showUserPanel = true
            },
            onLogin = {
                navController.navigate(dev.frost819.newbv.app.ui.navigation.LoginRoute)
            },
            focusSaver = focusSaver,
            itemsFocusable = { railFocused || railOpening },
            entryFocusRequester = railEntryRequester,
        )
    }
}

/**
 * 占位内容（UGC/PGC/Live 等未实现的页面）。
 */
@Composable
private fun PlaceholderContent(title: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        androidx.tv.material3.Text(
            text = str(R.string.main_screen_2, title),
            style = androidx.tv.material3.MaterialTheme.typography.displaySmall,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PlaceholderContentPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        PlaceholderContent(title = "分區")
    }
}

/** 左侧栏滑出/收起动画时长（毫秒）。 */
private const val RAIL_ANIM_MS = 200

/** 侧栏切页后等旧页面退场的时间（AnimatedContent 默认约 310ms）。 */
private const val RAIL_SWITCH_SETTLE_MS = 400L
