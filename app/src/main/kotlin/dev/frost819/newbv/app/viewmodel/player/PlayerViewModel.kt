package dev.frost819.newbv.app.viewmodel.player

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.frost819.newbv.app.data.VideoInfoRepository
import dev.frost819.newbv.app.entity.player.VideoAspectRatio
import dev.frost819.newbv.app.entity.player.VideoListItem
import dev.frost819.newbv.app.ui.action.player.MediaProfileSettingAction
import dev.frost819.newbv.app.ui.component.settings.displayName
import dev.frost819.newbv.app.ui.state.player.MediaProfileState
import dev.frost819.newbv.app.ui.state.player.PlayerState
import dev.frost819.newbv.app.ui.state.player.PlayerUiEffect
import dev.frost819.newbv.app.ui.state.player.PlayerUiState
import dev.frost819.newbv.app.ui.state.player.SeekerState
import dev.frost819.newbv.app.util.PlaybackCandidate
import dev.frost819.newbv.app.util.PlayerConstants
import dev.frost819.newbv.app.util.VideoCapabilityProvider
import dev.frost819.newbv.app.util.collectCodecs
import dev.frost819.newbv.app.util.findTrack
import dev.frost819.newbv.app.util.orderCodecs
import dev.frost819.newbv.app.util.orderQualities
import dev.frost819.newbv.app.util.pickDecodableProfile
import dev.frost819.newbv.app.util.toDecodeProfile
import dev.frost819.newbv.app.util.toPlaybackLoadErrorMessage
import dev.frost819.newbv.app.util.trackMatchesCodec
import dev.frost819.newbv.biliapi.entity.ApiType
import dev.frost819.newbv.biliapi.entity.DashVideo
import dev.frost819.newbv.biliapi.entity.PlayData
import dev.frost819.newbv.biliapi.entity.video.HeartbeatVideoType
import dev.frost819.newbv.biliapi.entity.video.VideoPage
import dev.frost819.newbv.biliapi.http.entity.BiliApiException
import dev.frost819.newbv.biliapi.repositories.AuthRepository
import dev.frost819.newbv.biliapi.repositories.CoinRepository
import dev.frost819.newbv.biliapi.repositories.FavoriteRepository
import dev.frost819.newbv.biliapi.repositories.LikeRepository
import dev.frost819.newbv.biliapi.repositories.OneClickTripleActionRepository
import dev.frost819.newbv.biliapi.repositories.VideoPlayRepository
import dev.frost819.newbv.core.log.Loggers
import dev.frost819.newbv.data.datastore.Audio
import dev.frost819.newbv.data.datastore.Prefs
import dev.frost819.newbv.data.datastore.Resolution
import dev.frost819.newbv.data.datastore.VideoCodec
import dev.frost819.newbv.player.AbstractVideoPlayer
import dev.frost819.newbv.player.CdnSelector
import dev.frost819.newbv.player.VideoPlayerListener
import dev.frost819.newbv.player.VideoPlayerOptions
import dev.frost819.newbv.player.impl.exo.ExoPlayerFactory
import dev.frost819.newbv.player.isNetworkError
import dev.frost819.newbv.player.isTransientNetworkError
import dev.frost819.newbv.player.looksLikeExpiredUrl
import dev.frost819.newbv.player.toPlaybackErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.Calendar
import javax.inject.Inject
import dev.frost819.newbv.data.datastore.ApiType as DataApiType

private const val PLAYER_ACTION_TIMEOUT_MS = 10_000L

/** 同时观看人数刷新间隔（cid 就绪后周期轮询）。 */
private const val ONLINE_WATCH_REFRESH_MS = 60_000L

/** 切换视频后历史进度迟到时，播放位置仍在此范围内（毫秒）才会跳过去，见 [PlayerViewModel.playNewVideo]。 */
private const val LATE_HISTORY_MAX_POSITION_MS = 10_000L

/** 原线路重试前的等待（毫秒）：给网络一点时间恢复。 */
private const val SAME_LINE_RETRY_DELAY_MS = 1_000L

/**
 * 播放地址视为「可能已过期」的时长（毫秒）。B 站地址签名约 2 小时有效，
 * 超过 90 分钟后再遇到 403 / 404，就不逐条换线路，直接重新获取地址。
 */
private const val PLAY_URL_STALE_MS = 90 * 60 * 1000L

/**
 * 音频解码失败时的回退顺序。
 *
 * 只回退 AAC 三档：Dolby Atmos / Hi-Res 的高码率压缩帧才是设备解码器输入缓冲
 * 溢出的来源（实测 32KB），换画质或视频编码都无效。
 */
private val AUDIO_FALLBACK_ORDER = listOf(Audio.A192K, Audio.A132K, Audio.A64K)

/**
 * 播放器主 ViewModel。
 *
 * 管理视频播放器生命周期、URL 解析与播放、进度同步、心跳上报、
 * 播放结束动作、上下集切换。
 *
 * 不管理弹幕播放器（由 [DanmakuViewModel] 管理）和字幕（由 [SubtitleViewModel] 管理），
 * 但会通过 UI 层协调与它们同步。
 *
 * @param videoPlayRepository 播放数据仓库（URL、弹幕、字幕、蒙版、心跳、缩略图）
 * @param videoInfoRepository 视频信息共享仓库（分集列表、详情）
 * @param authRepository 鉴权仓库（会话凭证）
 * @param likeRepository 视频点赞仓库
 * @param coinRepository 视频投币仓库
 * @param favoriteRepository 视频收藏仓库
 * @param oneClickTripleActionRepository 一键三连仓库
 * @param exoPlayerFactory ExoPlayer 工厂
 * @param videoCapabilityProvider 设备视频解码能力查询器（选流时过滤超能力组合）
 * @param cdnSelector CDN 测速选择器（开启自动选源时用于排序候选地址）
 */
@HiltViewModel
class PlayerViewModel
    @Inject
    constructor(
        private val videoPlayRepository: VideoPlayRepository,
        private val videoInfoRepository: VideoInfoRepository,
        private val authRepository: AuthRepository,
        private val exoPlayerFactory: ExoPlayerFactory,
        private val videoCapabilityProvider: VideoCapabilityProvider,
        private val likeRepository: LikeRepository,
        private val coinRepository: CoinRepository,
        private val favoriteRepository: FavoriteRepository,
        private val oneClickTripleActionRepository: OneClickTripleActionRepository,
        private val cdnSelector: CdnSelector,
    ) : ViewModel() {
        private val logger = Loggers.get("PlayerViewModel")

        /** 视频播放器实例，供 Compose `AndroidView` 绑定。 */
        var videoPlayer: AbstractVideoPlayer? by mutableStateOf(null)
            private set

        /**
         * 本播放会话是否已完成首次加载（视频详情、弹幕、播放地址）。
         *
         * 播放页被详情/UP 主空间覆盖后再返回时，页面会重新组合，但 ViewModel 与播放器仍然存活，
         * 据此跳过重复加载，避免从头播放。
         */
        var isSessionStarted: Boolean = false
            private set

        /** 标记播放会话已完成首次加载，见 [isSessionStarted]。 */
        fun markSessionStarted() {
            isSessionStarted = true
        }

        private var playData: PlayData? = null

        /** 本次播放已尝试过的「画质|编码」组合，用于解码回退去重与终止。 */
        private val attemptedDecodeProfiles = mutableSetOf<String>()

        /** 当前视频已在播放器菜单手动选过编码：之后换画质不再自动另选。 */
        private var codecChosenByUser = false

        /** 本次播放已尝试过的音轨，用于音频解码回退去重与终止。 */
        private val attemptedAudioFallbacks = mutableSetOf<Audio>()

        /** 当前视频轨道按推荐顺序排列的 CDN 候选（开启自动选源时按测速排序）。 */
        private var videoCdnCandidates: List<String> = emptyList()

        /** 当前音频轨道按推荐顺序排列的 CDN 候选。 */
        private var audioCdnCandidates: List<String> = emptyList()

        /** 运行时 CDN 回退已尝试到的候选下标。 */
        private var cdnFallbackIndex = 0

        /** 当前线路是否已经原地重试过一次（换线路或成功起播后清零）。 */
        private var sameLineRetried = false

        /** 本次是否已经重新获取过播放地址（成功起播或换片后清零），防止无限重取。 */
        private var playUrlRefreshed = false

        /** 当前播放地址的获取时间（`System.currentTimeMillis`），用于判断是否可能过期。 */
        private var playUrlFetchedAtMs = 0L

        /** 当前视频是否真正播放过；没播放过就没有可上报的进度，避免把历史进度覆盖成 0。 */
        private var currentVideoPlayed = false

        /** 已切到新视频，但播放器里仍是上一个视频的媒体；此时播放器的位置属于旧视频，不可使用。 */
        private var playerHoldsPreviousMedia = false

        /** 用户已自行选择当前视频的播放位置（拖动进度 / 回到开头），之后不再套用历史进度。 */
        private var userChosePosition = false

        private val detachedWorkScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val _uiState = MutableStateFlow(PlayerUiState())
        val uiState = _uiState.asStateFlow()

        private val _seekerState = MutableStateFlow(SeekerState())
        val seekerState = _seekerState.asStateFlow()

        /** 当前视频共享状态（交互 + 历史）。 */
        val videoSharedState = videoInfoRepository.videoSharedState

        private val _uiEffect = MutableSharedFlow<PlayerUiEffect>()
        val uiEffect = _uiEffect.asSharedFlow()

        /**
         * 切换视频时发出的事件流。
         *
         * UI 层（[VideoPlayerScreen]）收集此流，在切换视频时协调
         * [DanmakuViewModel] 和 [SubtitleViewModel] 的重载。
         */
        private val _videoSwitchEvent = MutableSharedFlow<VideoSwitchEvent>(extraBufferCapacity = 1)
        val videoSwitchEvent = _videoSwitchEvent.asSharedFlow()

        private var seekerUpdateJob: Job? = null
        private var debugInfoUpdateJob: Job? = null
        private var clockUpdateJob: Job? = null
        private var heartbeatJob: Job? = null
        private var loadVideoJob: Job? = null
        private var recoveryJob: Job? = null
        private var backToStartCountdownJob: Job? = null
        private var playNextCountdownJob: Job? = null
        private var shortcutTipJob: Job? = null
        private var previewTipCountdownJob: Job? = null
        private var onlineWatchJob: Job? = null

        private val ipUrlRegex =
            Regex("^(https?://)?(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}(:\\d{1,5})?)(/.*)?(\\?.*)?$")

        /**
         * 切换视频事件。
         *
         * @param aid 新视频 AV 号
         * @param cid 新视频 CID
         */
        data class VideoSwitchEvent(
            val aid: Long,
            val cid: Long,
        )

        private val videoPlayerListener =
            object : VideoPlayerListener {
                override fun onError(error: Exception) {
                    logger.info { "onError: $error" }
                    // 仅网络类错误值得自救：解码 / 音频管线错误换源地址不会改善，
                    // 直接进入错误态（音频回退由 onAudioDecodeUnsupported 单独处理）
                    if (error.isNetworkError() && recoverFromNetworkError(error)) return
                    // 其余错误进入错误态
                    failPlayback(error.toPlaybackErrorMessage())
                }

                override fun onVideoDecodeUnsupported() {
                    logger.info {
                        "onVideoDecodeUnsupported: qn=${_uiState.value.mediaProfileState.qualityId}, " +
                            "codec=${_uiState.value.mediaProfileState.videoCodec}"
                    }
                    recoveryJob?.cancel()
                    recoveryJob = viewModelScope.launch { handleDecodeUnsupported() }
                }

                override fun onAudioDecodeUnsupported() {
                    logger.info {
                        "onAudioDecodeUnsupported: audio=${_uiState.value.mediaProfileState.audio}, " +
                            "codec=${_uiState.value.mediaProfileState.videoCodec}"
                    }
                    recoveryJob?.cancel()
                    recoveryJob = viewModelScope.launch { handleAudioUnsupported() }
                }

                override fun onReady() {
                    logger.info { "onReady" }
                    // 起播成功：之后再出错时，原地重试与重新取地址的机会都恢复
                    sameLineRetried = false
                    playUrlRefreshed = false
                    _uiState.update {
                        it.copy(
                            playerState = PlayerState.Ready,
                            // 暂停期间缓冲完成不会触发 onPlay，需在此清掉缓冲标记，否则转圈与常亮会一直保持
                            isBuffering = it.isBuffering && it.playRequested,
                        )
                    }
                    updatePlaySpeed(forceUpdate = true)
                    startSeekerUpdater()
                    startDebugInfoUpdater()
                }

                override fun onPlay() {
                    logger.info { "onPlay" }
                    currentVideoPlayed = true
                    _uiState.update { it.copy(playerState = PlayerState.Playing, isBuffering = false) }
                    if (_uiState.value.lastPlayed > 0) {
                        seekToLastPlayed()
                        _uiState.update { it.copy(lastPlayed = 0) }
                    }
                }

                override fun onPause() {
                    logger.info { "onPause" }
                    // 出错后 ExoPlayer 会紧跟着回调 isPlaying=false，不能把错误态覆盖成暂停态
                    if (_uiState.value.playerState is PlayerState.Error) return
                    _uiState.update { it.copy(playerState = PlayerState.Paused) }
                }

                override fun onBuffering() {
                    logger.info { "onBuffering" }
                    _uiState.update { it.copy(isBuffering = true) }
                }

                override fun onEnd() {
                    logger.info { "onEnd" }
                    stopSeekerUpdater()
                    stopDebugInfoUpdater()
                    _uiState.update { it.copy(playerState = PlayerState.Ended) }
                    viewModelScope.launch { _uiEffect.emit(PlayerUiEffect.PlayEnded) }
                }

                override fun onSeekBack(seekBackIncrementMs: Long) {}

                override fun onSeekForward(seekForwardIncrementMs: Long) {}
            }

        /**
         * 初始化播放器状态。
         *
         * @param aid 视频 AV 号
         * @param cid 视频 CID
         * @param epid 番剧分集 ID（UGC 为 null）
         * @param title 视频标题
         * @param lastPlayed 上次播放位置（秒）
         * @param fromSeason 是否为番剧播放
         * @param subType 番剧子类型
         * @param seasonId 番剧 season ID
         * @param authorMid UP 主 mid
         * @param authorName UP 主名称
         */
        fun init(
            aid: Long,
            cid: Long,
            epid: Int?,
            title: String,
            lastPlayed: Int,
            fromSeason: Boolean,
            subType: Int,
            seasonId: Int,
            authorMid: Long = 0,
            authorName: String,
        ) {
            // 从番剧详情页进入时，播放列表带有该分集所属的 season，上报观看记录要用
            val episode =
                epid?.takeIf { it != 0 }?.let { id -> videoInfoRepository.videoList.value.firstOrNull { it.epid == id } }
            _uiState.update {
                it.copy(
                    aid = aid,
                    cid = cid,
                    epid = epid.takeIf { it != null && it != 0 },
                    seasonId = episode?.seasonId ?: seasonId,
                    title = title,
                    lastPlayed = lastPlayed,
                    fromSeason = fromSeason,
                    subType = episode?.subType ?: subType,
                    authorMid = authorMid,
                    authorName = authorName,
                    // 按用户偏好重置媒体格式，避免沿用上一个视频的画质/编码
                    mediaProfileState =
                        MediaProfileState(
                            qualityId = Prefs.defaultQuality.code,
                            videoCodec = Prefs.defaultVideoCodec ?: VideoCodec.AVC,
                            audio = Prefs.defaultAudio,
                        ),
                )
            }

            startClockUpdater()
            // 同时观看人数观察者：监听 cid 变化即时拉取，就绪后周期刷新
            startOnlineWatchingObserver()
        }

        /**
         * 加载视频详情（相关视频、历史进度等）。
         *
         * 视频列表由详情页在导航前通过 [VideoInfoRepository] 填充。
         * 若播放器直接打开（无详情页上下文），列表为空，仅加载详情用于相关视频和历史。
         *
         * 分 P 目标解析（与原版 BV 直进逻辑一致）：
         * - 进入时已指定分 P（cid != 0）→ 严格保留，避免把其它分 P 的进度套到所选分 P；
         * - 未指定分 P（cid == 0，如首页/推荐封面直进）→ 采用历史分 P，无历史时回退默认第一个分 P。
         * 当最终目标正是历史分 P 时才应用断点进度（[PlayerUiState.lastPlayed]）。
         *
         * @param aid 视频 AV 号
         * @param bvid 视频 BV 号（可选）
         */
        suspend fun loadVideoDetail(
            aid: Long,
            bvid: String = "",
        ) {
            videoInfoRepository.loadVideoDetail(aid, getApiType(), bvid)
            val detail = videoInfoRepository.videoDetail.value
            // 仅采纳属于当前视频的历史，避免误用其它 aid 的进度
            val matched = videoInfoRepository.videoSharedState.value?.takeIf { it.aid == aid }
            val historyCid = matched?.lastPlayedCid ?: 0L
            val historyTime = matched?.lastPlayedTime ?: 0

            _uiState.update { state ->
                val targetCid =
                    when {
                        // 已指定分 P：保留（点击指定分 P 进入时必须播放所选分 P）
                        state.cid != 0L -> state.cid
                        // 未指定且存在历史：恢复到上次看的分 P
                        historyCid != 0L -> historyCid
                        // 无历史：使用详情默认（第一个）分 P
                        else -> detail?.cid ?: state.cid
                    }
                val resumeAt =
                    resumeSeconds(state.isPgc, targetCid, historyTime.takeIf { targetCid == historyCid })
                state.copy(
                    cid = targetCid,
                    lastPlayed = resumeAt,
                    authorMid = detail?.author?.mid ?: state.authorMid,
                    authorName = detail?.author?.name ?: state.authorName,
                )
            }
        }

        /**
         * 分 P / 分集应从第几秒继续；没看过或已看完时为 0。
         *
         * @param archiveTime 投稿视频接口查到的历史进度，不属于该 cid 时为 null
         */
        private fun resumeSeconds(
            isPgc: Boolean,
            cid: Long,
            archiveTime: Int?,
        ): Int {
            val episodeTime = if (isPgc) videoInfoRepository.episodeProgress(cid) else null
            return (episodeTime ?: archiveTime ?: 0).coerceAtLeast(0)
        }

        /**
         * 启动同时观看人数观察者（[init] 时启动，随播放器会话存续）。
         *
         * 响应式监听 uiState 的 cid 变化：cid 就绪（直进时详情返回、
         * init 携带有效 cid、播放器内切集）时立即拉取，之后按
         * [ONLINE_WATCH_REFRESH_MS] 周期刷新。
         * [collectLatest] 保证切集瞬间取消旧 cid 的在途请求与等待。
         * 每轮循环读取实时 uiState，防御 cid 中途失效的边界情况。
         * 请求失败静默忽略（保留现有文案），绝不影响播放（参考 blbl 降级策略）。
         */
        private fun startOnlineWatchingObserver() {
            onlineWatchJob?.cancel()
            onlineWatchJob =
                viewModelScope.launch {
                    _uiState
                        .map { it.cid }
                        .filter { it > 0L }
                        .distinctUntilChanged()
                        .collectLatest {
                            while (isActive) {
                                val state = _uiState.value
                                if (state.cid > 0L && state.aid > 0L) {
                                    fetchOnlineWatching(state)
                                }
                                delay(ONLINE_WATCH_REFRESH_MS)
                            }
                        }
                }
        }

        /**
         * 拉取一次同时观看人数并更新 uiState。
         *
         * @param state 当前 UI 状态（提供 aid/cid）
         */
        private suspend fun fetchOnlineWatching(state: PlayerUiState) {
            runCatching {
                withTimeout(PLAYER_ACTION_TIMEOUT_MS) {
                    videoInfoRepository.getOnlineWatchingText(
                        aid = state.aid,
                        cid = state.cid,
                        preferApiType = getApiType(),
                    )
                }
            }.onSuccess { text ->
                if (text != null) _uiState.update { it.copy(onlineWatching = text) }
            }.onFailure { error ->
                if (error is CancellationException && error !is TimeoutCancellationException) throw error
                logger.error(error) { "Failed to fetch online watching count" }
            }
        }

        /** 停止同时观看人数观察者。 */
        private fun stopOnlineWatchingPolling() {
            onlineWatchJob?.cancel()
            onlineWatchJob = null
        }

        /**
         * 初始化视频播放器实例。
         *
         * 根据 Prefs 中的 API 类型设置 User-Agent 和 Referer，
         * 创建 ExoPlayer 并绑定事件监听器。
         */
        fun initVideoPlayer(context: Context) {
            if (videoPlayer != null) return
            val apiType = Prefs.apiType
            val options =
                VideoPlayerOptions(
                    userAgent =
                        PlayerConstants.getUserAgent(
                            if (apiType == DataApiType.App) ApiType.App else ApiType.Web,
                        ),
                    referer =
                        PlayerConstants.getReferer(
                            if (apiType == DataApiType.App) ApiType.App else ApiType.Web,
                        ),
                    enableSoftwareVideoDecoder = Prefs.enableSoftwareVideoDecoder,
                    // 点播线路卡住时尽快报错，交给原线路重试 / 换线 / 重新取地址
                    fastFailover = true,
                )

            val newPlayer = exoPlayerFactory.create(context.applicationContext, options)
            newPlayer.setPlayerEventListener(videoPlayerListener)
            videoPlayer = newPlayer

            val initialSpeed = Prefs.defaultPlaySpeed.speed
            _uiState.update { it.copy(playSpeed = initialSpeed) }
            newPlayer.speed = initialSpeed
        }

        /** 释放播放器资源，同步进度到 B 站。 */
        fun detachPlayer() {
            recoveryJob?.cancel()
            recoveryJob = null
            syncProgress(scope = detachedWorkScope, isDetaching = true)
            videoPlayer?.release()
            videoPlayer = null
            stopSeekerUpdater()
            stopDebugInfoUpdater()
            stopOnlineWatchingPolling()
            clockUpdateJob?.cancel()
        }

        /**
         * 播放/暂停切换；播放出错时改为重试（错误框提示「按 OK 鍵重試」）。
         *
         * 按播放意图而不是 [AbstractVideoPlayer.isPlaying] 判断：缓冲期间后者为 false，会把「暂停」误当成「播放」。
         */
        fun togglePlayPause() {
            if (isPlayIntended) pausePlayback() else play()
        }

        /** 确保播放：出错时重试，否则继续播放。 */
        fun play() {
            if (_uiState.value.playerState is PlayerState.Error) {
                retryAfterError()
            } else {
                resumePlayback()
            }
        }

        /** 当前是否处于「应该播放」的状态（含缓冲、加载中），出错与播完不算。 */
        val isPlayIntended: Boolean
            get() {
                val state = _uiState.value
                return state.playRequested &&
                    state.playerState !is PlayerState.Error &&
                    state.playerState != PlayerState.Ended
            }

        /**
         * 暂停视频，不改变其它播放器设置。
         *
         * 缓冲、加载期间同样有效：加载完成后保持暂停，不会自行起播。
         * 同时取消「即将播放下一集」倒计时，避免离开后在后台切到下一集。
         */
        fun pausePlayback() {
            cancelPlayNext()
            _uiState.update { it.copy(playRequested = false) }
            videoPlayer?.pause()
        }

        /**
         * 恢复视频播放。
         *
         * 切换视频后新媒体装载前，播放器里仍是上一个视频，此时只记下意图，装载完成后自动起播，
         * 否则旧视频会重新出声。
         */
        fun resumePlayback() {
            _uiState.update { it.copy(playRequested = true) }
            if (!playerHoldsPreviousMedia) videoPlayer?.start()
        }

        /** 切换当前视频点赞状态，并同步详情页。 */
        fun toggleVideoLike() {
            val aid = _uiState.value.aid.takeIf { it > 0L } ?: return
            val current =
                videoInfoRepository.videoSharedState.value
                    ?.takeIf { it.aid == aid }
                    ?.liked ?: false
            viewModelScope.launch {
                runCatching {
                    withTimeout(PLAYER_ACTION_TIMEOUT_MS) {
                        likeRepository.updateVideoLiked(aid = aid, like = !current, preferApiType = getApiType())
                    }
                }.onSuccess {
                    videoInfoRepository.updateVideoActionState(aid = aid, liked = !current)
                }.onFailure { error ->
                    if (error is CancellationException && error !is TimeoutCancellationException) throw error
                    logger.error(error) { "Failed to toggle video like: aid=$aid" }
                    _uiEffect.emit(PlayerUiEffect.ShowToast(str(R.string.common_41, error.message ?: str(R.string.unknown_error))))
                }
            }
        }

        /** 为当前视频投一枚硬币，并同步详情页。 */
        fun sendVideoCoin() {
            val aid = _uiState.value.aid.takeIf { it > 0L } ?: return
            viewModelScope.launch {
                runCatching {
                    withTimeout(PLAYER_ACTION_TIMEOUT_MS) {
                        coinRepository.sendVideoCoin(aid = aid, preferApiType = getApiType())
                    }
                }.onSuccess {
                    videoInfoRepository.updateVideoActionState(aid = aid, coined = true)
                }.onFailure { error ->
                    if (error is CancellationException && error !is TimeoutCancellationException) throw error
                    logger.error(error) { "Failed to send video coin: aid=$aid" }
                    _uiEffect.emit(PlayerUiEffect.ShowToast(str(R.string.common_42, error.message ?: str(R.string.unknown_error))))
                }
            }
        }

        /** 收藏当前视频到默认收藏夹，并同步详情页。 */
        fun toggleVideoFavorite() {
            val aid = _uiState.value.aid.takeIf { it > 0L } ?: return
            val current =
                videoInfoRepository.videoSharedState.value
                    ?.takeIf { it.aid == aid }
                    ?.favorited ?: false
            viewModelScope.launch {
                runCatching {
                    withTimeout(PLAYER_ACTION_TIMEOUT_MS) {
                        val folders =
                            favoriteRepository.getAllFavoriteFolderMetadataList(
                                mid = authRepository.mid ?: error(str(R.string.player_view_model_1)),
                                rid = aid,
                                preferApiType = getApiType(),
                            )
                        val selected = folders.filter { it.videoInThisFav }.map { it.id }
                        val defaultFolder = folders.firstOrNull { it.title == "默认收藏夹" }?.id
                        if (current) {
                            favoriteRepository.updateVideoToFavoriteFolder(
                                aid = aid,
                                addMediaIds = emptyList(),
                                delMediaIds = selected,
                                preferApiType = getApiType(),
                            )
                        } else {
                            favoriteRepository.updateVideoToFavoriteFolder(
                                aid = aid,
                                addMediaIds = listOfNotNull(defaultFolder),
                                delMediaIds = emptyList(),
                                preferApiType = getApiType(),
                            )
                        }
                    }
                }.onSuccess {
                    videoInfoRepository.updateVideoActionState(aid = aid, favorited = !current)
                }.onFailure { error ->
                    if (error is CancellationException && error !is TimeoutCancellationException) throw error
                    logger.error(error) { "Failed to toggle video favorite: aid=$aid" }
                    _uiEffect.emit(PlayerUiEffect.ShowToast(str(R.string.common_43, error.message ?: str(R.string.unknown_error))))
                }
            }
        }

        /** 执行当前视频一键三连，并同步详情页。 */
        fun oneClickTripleAction() {
            val aid = _uiState.value.aid.takeIf { it > 0L } ?: return
            val bvid = videoInfoRepository.videoDetail.value?.bvid
            viewModelScope.launch {
                runCatching {
                    withTimeout(PLAYER_ACTION_TIMEOUT_MS) {
                        oneClickTripleActionRepository.sendVideoOneClickTripleAction(
                            aid = aid,
                            bvid = bvid,
                            preferApiType = getApiType(),
                        )
                    }
                }.onSuccess { result ->
                    if (result != null) {
                        videoInfoRepository.updateVideoActionState(
                            aid = aid,
                            liked = result.like,
                            coined = result.coin,
                            favorited = result.fav,
                        )
                    }
                    _uiEffect.emit(PlayerUiEffect.ShowToast(str(R.string.common_44)))
                }.onFailure { error ->
                    if (error is CancellationException && error !is TimeoutCancellationException) throw error
                    logger.error(error) { "Failed to send one-click triple action: aid=$aid" }
                    _uiEffect.emit(PlayerUiEffect.ShowToast(str(R.string.common_45, error.message ?: str(R.string.unknown_error))))
                }
            }
        }

        /** 跳转到指定位置（毫秒）。 */
        fun seekToTime(time: Long) {
            cancelPlayNext()
            userChosePosition = true
            // 用户自选的位置优先于历史进度；尚未起播时先记下，起播后再跳转
            _uiState.update { it.copy(lastPlayed = if (currentVideoPlayed) 0 else (time / 1000).toInt()) }
            if (!playerHoldsPreviousMedia) videoPlayer?.seekTo(time)
            _seekerState.update { it.copy(currentTime = time) }
        }

        /** 回到开头。 */
        fun backToStart() {
            backToStartCountdownJob?.cancel()
            userChosePosition = true
            _uiState.update { it.copy(showBackToStart = false, lastPlayed = 0) }
            videoPlayer?.seekTo(0)
        }

        /** 立即播放下一集。 */
        fun playNextNow() {
            cancelPlayNext()
            val target = findNextPlayTarget()
            if (target != null) {
                playNextTarget(target)
            } else {
                showShortcutTip(str(R.string.player_view_model_2))
            }
        }

        /** 立即播放上一集。 */
        fun playPreviousNow() {
            cancelPlayNext()
            val target = findPreviousPlayTarget()
            if (target != null) {
                playNextTarget(target)
            } else {
                showShortcutTip(str(R.string.player_view_model_3))
            }
        }

        /** 显示快捷键提示；新的提示会覆盖旧提示并重新计时。 */
        fun showShortcutTip(text: String) {
            shortcutTipJob?.cancel()
            _uiState.update { it.copy(shortcutTipText = text) }
            shortcutTipJob =
                viewModelScope.launch {
                    delay(PlayerConstants.PLAYER_TIP_DURATION_MS)
                    _uiState.update { it.copy(shortcutTipText = null) }
                }
        }

        /** 取消自动播放下一集。 */
        fun cancelPlayNext() {
            playNextCountdownJob?.cancel()
            _uiState.update { it.copy(showSkipToNextEp = false) }
        }

        /**
         * 播放结束后的统一入口。
         *
         * 循环模式回到开头，否则根据 [Prefs.actionAfterPlay] 决定后续动作。
         */
        fun onPlaybackEnded() {
            if (_uiState.value.isLooping) {
                backToStart()
            } else {
                checkAndPlayNext()
            }
        }

        /**
         * 播放结束后的检查逻辑。
         *
         * 根据 Prefs.actionAfterPlay 决定：暂停 / 播放下一集 / 退出 / 播放相关视频。
         */
        fun checkAndPlayNext() {
            when (Prefs.actionAfterPlay) {
                dev.frost819.newbv.data.datastore.ActionAfterPlay.Pause -> return
                dev.frost819.newbv.data.datastore.ActionAfterPlay.Exit -> {
                    viewModelScope.launch { _uiEffect.emit(PlayerUiEffect.FinishActivity) }
                    return
                }
                dev.frost819.newbv.data.datastore.ActionAfterPlay.PlayRelated -> {
                    val firstRelated = videoInfoRepository.relatedVideos.value.firstOrNull()
                    if (firstRelated != null) {
                        startNextEpisodeCountdown(
                            NextPlayTarget.VideoItem(
                                VideoListItem(
                                    aid = firstRelated.aid,
                                    cid = firstRelated.cid,
                                    title = firstRelated.title,
                                ),
                            ),
                        )
                        return
                    }
                }
                dev.frost819.newbv.data.datastore.ActionAfterPlay.PlayNext -> { /* 继续执行 */ }
            }

            val nextTarget = findNextPlayTarget()
            if (nextTarget != null) {
                startNextEpisodeCountdown(nextTarget)
            } else {
                viewModelScope.launch { _uiEffect.emit(PlayerUiEffect.FinishActivity) }
            }
        }

        /**
         * 切换播放视频。
         *
         * 同步旧视频进度，更新 UI 状态，重新加载资源。
         * 通过 [videoSwitchEvent] 通知 UI 层协调弹幕/字幕重载。
         */
        fun playNewVideo(newVideo: VideoListItem) {
            recoveryJob?.cancel()
            recoveryJob = null
            // 用户在「即将播放下一集」倒计时期间自己选了视频：倒计时必须作废，否则稍后会被切走
            cancelPlayNext()
            videoPlayer?.pause()

            val state = _uiState.value
            val shouldUpdateDetail = state.aid != newVideo.aid
            val shouldUpdateList = videoInfoRepository.videoList.value.none { it.aid == newVideo.aid }

            syncProgress(viewModelScope)

            // 从这里起播放器的位置仍属于旧视频，直到新媒体装载完成
            currentVideoPlayed = false
            playerHoldsPreviousMedia = true
            userChosePosition = false

            // 清空旧视频状态，防止新视频加载失败时残留旧数据
            playData = null
            stopSeekerUpdater()
            stopDebugInfoUpdater()

            _uiState.update {
                it.copy(
                    aid = newVideo.aid,
                    cid = newVideo.cid,
                    epid = newVideo.epid,
                    seasonId = newVideo.seasonId ?: 0,
                    subType = newVideo.subType ?: 0,
                    title = newVideo.title,
                    // 作者信息立即取列表项携带值（相关视频卡片已有），详情加载完成后以详情为准覆盖；
                    // 缺失时置空而不是沿用，避免 UP 主页仍指向上一个视频的 UP 主
                    authorMid = newVideo.authorMid ?: 0L,
                    authorName = newVideo.authorName.orEmpty(),
                    lastPlayed = 0,
                    isBuffering = true,
                    playRequested = true,
                    playerState = PlayerState.Ready,
                    videoShot = null,
                    danmakuMask = null,
                    subtitleList = emptyList(),
                    subtitleData = emptyList(),
                    subtitleId = -1L,
                    availableQuality = emptyMap(),
                    availableVideoCodec = emptyList(),
                    availableAudio = emptyList(),
                    onlineWatching = "",
                    showPreviewTip = false,
                    showSkipToNextEp = false,
                    showBackToStart = false,
                    shortcutTipText = null,
                    mediaProfileState =
                        MediaProfileState(
                            qualityId = Prefs.defaultQuality.code,
                            videoCodec = Prefs.defaultVideoCodec ?: VideoCodec.AVC,
                            audio = Prefs.defaultAudio,
                        ),
                )
            }
            resetFallbackState()
            codecChosenByUser = false

            // 通知 UI 层重载弹幕/字幕（非阻塞，避免卡住 playNewVideo）
            viewModelScope.launch { _videoSwitchEvent.emit(VideoSwitchEvent(newVideo.aid, newVideo.cid)) }

            // 异步加载详情 + 历史进度（不阻塞 playVideoWithResources）
            if (shouldUpdateDetail) {
                viewModelScope.launch {
                    videoInfoRepository.loadVideoDetail(newVideo.aid, getApiType())
                    val detail = videoInfoRepository.videoDetail.value?.takeIf { it.aid == newVideo.aid }
                    // 仅当历史 cid 与当前播放 cid 一致时才应用断点续播
                    val sharedState = videoInfoRepository.videoSharedState.value
                    val historyCid = sharedState?.lastPlayedCid ?: 0L
                    val historyTime = sharedState?.lastPlayedTime ?: 0
                    _uiState.update { state ->
                        // 快速连续切换时，过期视频的详情不得覆盖当前视频的状态
                        if (state.aid != newVideo.aid) return@update state
                        state.copy(
                            // 详情中的作者信息最权威，覆盖列表项携带的初值
                            authorMid = detail?.author?.mid ?: state.authorMid,
                            authorName = detail?.author?.name ?: state.authorName,
                        )
                    }
                    val resumeAt =
                        resumeSeconds(
                            isPgc = (newVideo.epid ?: 0) != 0,
                            cid = newVideo.cid,
                            archiveTime = historyTime.takeIf { historyCid == newVideo.cid },
                        )
                    if (resumeAt > 0) applyHistoryProgress(newVideo, resumeAt)
                }
            }
            if (shouldUpdateList) {
                videoInfoRepository.updateVideoList(listOf(newVideo))
            }

            loadVideoWithResources()
        }

        /**
         * 套用切换视频后才异步拿到的历史进度。
         *
         * - 还没起播：记入 [PlayerUiState.lastPlayed]，由 onPlay 跳转；
         * - 刚起播不久：立即跳转，等同于正常的断点续播；
         * - 已经看了一阵，或用户自己选过位置：放弃。若留着不用，之后任何一次暂停 / 拖动 / 缓冲
         *   触发的 onPlay 都会突然跳回旧进度。
         *
         * @param video 历史进度所属的视频
         * @param seconds 历史进度（秒）
         */
        private fun applyHistoryProgress(
            video: VideoListItem,
            seconds: Int,
        ) {
            val state = _uiState.value
            if (state.aid != video.aid || state.cid != video.cid || userChosePosition) return
            if (!currentVideoPlayed) {
                _uiState.update { it.copy(lastPlayed = seconds) }
                return
            }
            val position = videoPlayer?.currentPosition ?: return
            if (position > LATE_HISTORY_MAX_POSITION_MS) return
            _uiState.update { it.copy(lastPlayed = seconds) }
            seekToLastPlayed()
            _uiState.update { it.copy(lastPlayed = 0) }
        }

        /** 发送心跳（进度上报）。 */
        fun trySendHeartbeat() {
            syncProgress(scope = viewModelScope, updateLocal = false)
        }

        /**
         * 加载视频资源并开始播放。
         *
         * 并行加载：播放地址 + 弹幕 + 字幕 + 蒙版 + 缩略图 + 分 P。
         */
        fun loadVideoWithResources() {
            val state = _uiState.value
            val aid = state.aid
            val cid = state.cid
            val epid = state.epid

            loadVideoJob?.cancel()
            loadVideoJob =
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        resolveUrlsAndPlay(aid, cid, epid ?: 0)
                        launch { updateVideoShot() }
                        launch { updateVideoPages() }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logger.error(e) { "Loading video data error: $e" }
                        failPlayback(e.toPlaybackLoadErrorMessage())
                    }
                }
        }

        /** 更新播放速度。 */
        fun updatePlaySpeed(
            speed: Float? = null,
            forceUpdate: Boolean = false,
        ) {
            val currentSpeed = _uiState.value.playSpeed
            val targetSpeed = speed ?: currentSpeed
            if (!forceUpdate && currentSpeed == targetSpeed) return
            _uiState.update { it.copy(playSpeed = targetSpeed) }
            videoPlayer?.speed = targetSpeed
        }

        /** 更新宽高比。 */
        fun updateVideoAspectRatio(ratio: VideoAspectRatio) {
            _uiState.update { it.copy(aspectRatio = ratio) }
        }

        /** 切换循环播放。 */
        fun toggleLoop() {
            _uiState.update { it.copy(isLooping = !it.isLooping) }
        }

        /**
         * 更新媒体格式（画质/编码/音轨）。
         *
         * 如果当前正在播放，会暂停、重新解析 URL、恢复进度后继续播放。
         */
        fun updateMediaProfile(action: MediaProfileSettingAction) {
            val old = _uiState.value.mediaProfileState
            val new =
                when (action) {
                    is MediaProfileSettingAction.SetQuality ->
                        old.copy(
                            qualityId = action.qualityId,
                            videoCodec = autoCodecFor(action.qualityId) ?: old.videoCodec,
                        )
                    is MediaProfileSettingAction.SetVideoCodec -> {
                        codecChosenByUser = true
                        old.copy(videoCodec = action.codec)
                    }
                    is MediaProfileSettingAction.SetAudio -> old.copy(audio = action.audio)
                }
            if (old == new) return

            // 用户手动切换，取消旧自救任务并重置回退状态，避免误判为「已尝试」
            recoveryJob?.cancel()
            recoveryJob = null
            resetFallbackState()

            // 同步刷新该画质下的可用编码列表（编码菜单随画质联动）
            _uiState.update {
                it.copy(
                    mediaProfileState = new,
                    availableVideoCodec = codecsFor(new.qualityId),
                )
            }

            videoPlayer?.let { player ->
                // resolveMediaUrls 在开启自动选源时会做测速（挂起），需放入协程；
                // 再次换档、换视频或离开时一并取消，否则较慢的旧结果会盖掉新的选择
                recoveryJob = viewModelScope.launch {
                    // 先解析地址（可能测速）再切换：解析期间旧流照常播放，不出现暂停空档
                    val mediaUrls = resolveMediaUrls(new.qualityId, new.videoCodec, new.audio)
                    if (mediaUrls == null) {
                        player.pause()
                        failPlayback(str(R.string.player_view_model_4))
                        return@launch
                    }
                    replayMedia(mediaUrls, resumePositionOf(player))
                }
            }
        }

        // ── 解码回退 ──────────────────────────────────────────────

        /**
         * 清除回退状态（切集 / 手动切换媒体格式时调用）。
         *
         * 视频编码回退与音轨回退都按「一次播放意图」计数，换片或换档后应重新获得机会。
         */
        private fun resetFallbackState() {
            attemptedDecodeProfiles.clear()
            attemptedAudioFallbacks.clear()
        }

        /** 换源后应回到的位置；播放器里还是上一个视频时返回 0，避免把旧视频的位置带进新视频。 */
        private fun resumePositionOf(player: AbstractVideoPlayer): Long =
            if (playerHoldsPreviousMedia) 0L else player.currentPosition

        /** 装载媒体后按播放意图起播或保持暂停（用户可能在加载期间已暂停或离开）。 */
        private fun startIfRequested(player: AbstractVideoPlayer) {
            if (_uiState.value.playRequested) player.start() else player.pause()
        }

        /**
         * 用新的媒体地址在指定位置续播。
         *
         * 手动换档、编码/音轨回退、CDN 回退都走这里：进入缓冲态、清掉旧错误态都在此处完成，
         * 调用方不必再自己维护 `isBuffering`。
         *
         * @param urls 重新解析出的视频 / 音频地址
         * @param position 续播位置（毫秒），0 表示从头播放
         */
        private fun replayMedia(
            urls: MediaUrls,
            position: Long,
        ) {
            val player = videoPlayer ?: return
            _uiState.update { it.copy(playerState = PlayerState.Ready, isBuffering = true) }
            player.pause()
            player.playUrl(urls.videoUrl, urls.audioUrl)
            player.prepare()
            playerHoldsPreviousMedia = false
            if (position > 0) player.seekTo(position)
            startIfRequested(player)
        }

        /**
         * 处理「当前编码本机解码不了」：按候选顺序回退到下一个未尝试的组合并重播。
         *
         * 每次回退 toast 提示用户；候选组合（画质 × 编码）被穷尽后上报播放错误。
         * 由于每个组合只会被尝试一次（[attemptedDecodeProfiles] 去重），
         * 而候选空间有限，循环必然终止，无需额外次数上限。
         */
        private suspend fun handleDecodeUnsupported() {
            val state = _uiState.value
            val current = state.mediaProfileState
            attemptedDecodeProfiles.add(profileKey(current.qualityId, current.videoCodec))

            val next = nextDecodeCandidate(current)
            if (next == null) {
                failPlayback(str(R.string.player_view_model_5))
                return
            }

            val qualityName = Resolution.fromCode(next.quality).displayName
            val codecName = next.codec.displayName
            _uiEffect.emit(PlayerUiEffect.ShowToast(str(R.string.player_view_model_6, qualityName, codecName)))

            val urls = resolveMediaUrls(next.quality, next.codec, current.audio)
            val player =
                videoPlayer ?: run {
                    failPlayback(str(R.string.player_view_model_7))
                    return
                }
            if (urls == null) {
                failPlayback(str(R.string.player_view_model_8))
                return
            }

            val position = resumePositionOf(player)
            _uiState.update {
                it.copy(
                    mediaProfileState =
                        it.mediaProfileState.copy(
                            qualityId = next.quality,
                            videoCodec = next.codec,
                        ),
                    availableVideoCodec = codecsFor(next.quality),
                )
            }
            replayMedia(urls, position)
        }

        /**
         * 处理「当前音轨本机解码不了」：回退到下一档未尝试的 AAC 音轨并从原位置续播。
         *
         * 触发来源是 [VideoPlayerListener.onAudioDecodeUnsupported]，典型场景是
         * Dolby Atmos / Hi-Res 的压缩帧超出设备解码器输入缓冲。每个音轨只会被尝试一次
         * （[attemptedAudioFallbacks] 去重），候选穷尽后上报播放错误。
         */
        private suspend fun handleAudioUnsupported() {
            val current = _uiState.value.mediaProfileState
            attemptedAudioFallbacks.add(current.audio)

            val next =
                nextAudioCandidate(current.audio) ?: run {
                    failPlayback(str(R.string.player_view_model_9))
                    return
                }
            val player =
                videoPlayer ?: run {
                    failPlayback(str(R.string.player_view_model_7))
                    return
                }
            val urls = resolveMediaUrls(current.qualityId, current.videoCodec, next)
            if (urls == null) {
                failPlayback(str(R.string.player_view_model_8))
                return
            }

            _uiEffect.emit(PlayerUiEffect.ShowToast(str(R.string.player_view_model_10, next.displayName)))
            val position = resumePositionOf(player)
            _uiState.update {
                it.copy(
                    mediaProfileState = it.mediaProfileState.copy(audio = next),
                )
            }
            replayMedia(urls, position)
        }

        /**
         * 计算下一个可回退的音轨。
         *
         * 按 [AUDIO_FALLBACK_ORDER] 取第一个「未尝试过且服务端确实提供」的音轨；
         * `availableAudio` 尚未填充时（早期状态）退化为按编码顺序尝试。
         */
        private fun nextAudioCandidate(current: Audio): Audio? {
            val available = _uiState.value.availableAudio
            return AUDIO_FALLBACK_ORDER.firstOrNull { candidate ->
                candidate != current &&
                    candidate !in attemptedAudioFallbacks &&
                    (available.isEmpty() || candidate in available)
            }
        }

        /**
         * 计算下一个可回退的「画质 + 编码」组合。
         *
         * 优先返回本机判定可解码且未尝试过的组合；若能力判定认为全部不可解码，
         * 则退而求其次返回任意未尝试过的组合（能力判定可能因厂商实现而偏差）。
         */
        private fun nextDecodeCandidate(current: MediaProfileState): PlaybackCandidate? {
            val data = playData ?: return null
            val qualities = orderQualities(data.dashVideos.map { it.quality }, Prefs.defaultQuality.code)

            // 按画质序 × 编码序生成候选，排除当前项与已尝试项；
            // requireDecodable=true 时再排除本机判定不可解码的项
            fun filteredCandidates(requireDecodable: Boolean): List<PlaybackCandidate> =
                qualities.flatMap { quality ->
                    orderCodecs(data, quality, Prefs.defaultVideoCodec, videoCapabilityProvider)
                        .mapNotNull { codec ->
                            if (quality == current.qualityId && codec == current.videoCodec) return@mapNotNull null
                            if (profileKey(quality, codec) in attemptedDecodeProfiles) return@mapNotNull null
                            if (requireDecodable) {
                                val track = trackFor(quality, codec) ?: return@mapNotNull null
                                if (!videoCapabilityProvider.isDecodable(track.toDecodeProfile(codec))) {
                                    return@mapNotNull null
                                }
                            }
                            PlaybackCandidate(quality, codec)
                        }
                }

            return filteredCandidates(requireDecodable = true).firstOrNull()
                ?: filteredCandidates(requireDecodable = false).firstOrNull()
        }

        /** 置播放错误状态。 */
        private fun failPlayback(message: String) {
            _uiState.update {
                it.copy(
                    playerState = PlayerState.Error(message),
                    isBuffering = false,
                )
            }
        }

        /** 「画质|编码」组合键。 */
        private fun profileKey(
            quality: Int,
            codec: VideoCodec,
        ): String = "$quality|${codec.name}"

        // ── 私有方法 ──────────────────────────────────────────────

        private suspend fun resolveUrlsAndPlay(
            aid: Long,
            cid: Long,
            epid: Int = 0,
        ) {
            try {
                val mediaUrls = fetchMediaUrls(aid, cid, epid)
                withContext(Dispatchers.Main) { executePlayback(mediaUrls) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(e) { "Failed to load media: ${e.message}" }
                throw IllegalStateException(e.message, e)
            }
        }

        private suspend fun fetchMediaUrls(
            aid: Long,
            cid: Long,
            epid: Int,
        ): MediaUrls {
            val config = loadPlaybackConfig(aid, cid, epid)
            return resolveMediaUrls(config.qn, config.codec, config.audio)
                ?: throw IllegalStateException(str(R.string.player_view_model_8))
        }

        private suspend fun loadPlaybackConfig(
            aid: Long,
            cid: Long,
            epid: Int = 0,
        ): PlaybackConfig {
            val apiType = getApiType()
            val playData = fetchPlayData(aid, cid, epid, apiType)
            this.playData = playData
            playUrlFetchedAtMs = System.currentTimeMillis()
            playUrlRefreshed = false
            sameLineRetried = false

            val resolutionMap =
                playData.dashVideos.associate { video ->
                    video.quality to Resolution.fromCode(video.quality).name
                }

            val availableAudioList =
                buildList {
                    addAll(playData.dashAudios.map { Audio.fromCode(it.codecId) })
                    playData.dolby?.let { add(Audio.fromCode(it.codecId)) }
                    playData.flac?.let { add(Audio.fromCode(it.codecId)) }
                }.distinct()

            val requestedQualityId = calculateTargetQuality(resolutionMap.keys, Prefs.defaultQuality.code)
            // 能力感知选流：目标画质优先、逐档降级；同档按编码偏好，取第一个本机可解码的组合
            val candidate = pickProfile(requestedQualityId)
            val targetQualityId = candidate?.quality ?: requestedQualityId
            val availableCodecs = codecsFor(targetQualityId)
            val targetCodec =
                candidate?.codec
                    ?: Prefs.defaultVideoCodec?.takeIf { it in availableCodecs }
                    ?: availableCodecs.minByOrNull { it.ordinal }
            val targetAudio = calculateTargetAudio(availableAudioList, Prefs.defaultAudio)

            // 因设备解码能力而降档时提示用户实际使用的组合（服务端缺档不提示）
            decodeFallbackNotice(
                requestedQualityId = requestedQualityId,
                selected = candidate,
                preferredCodec = Prefs.defaultVideoCodec,
                targetQualityCodecs = availableCodecs,
            )?.let { message ->
                viewModelScope.launch { _uiEffect.emit(PlayerUiEffect.ShowToast(message)) }
            }

            _uiState.update {
                it.copy(
                    availableQuality = resolutionMap,
                    availableVideoCodec = availableCodecs,
                    availableAudio = availableAudioList,
                    mediaProfileState =
                        it.mediaProfileState.copy(
                            qualityId = targetQualityId,
                            videoCodec = targetCodec ?: VideoCodec.AVC,
                            audio = targetAudio,
                        ),
                )
            }

            if (playData.needPay) startShowPreviewTipCountdown()

            return PlaybackConfig(qn = targetQualityId, codec = targetCodec, audio = targetAudio)
        }

        private suspend fun fetchPlayData(
            aid: Long,
            cid: Long,
            epid: Int,
            apiType: ApiType,
        ): PlayData =
            if (_uiState.value.fromSeason) {
                fetchPgcPlayData(aid, cid, epid, apiType)
            } else {
                try {
                    videoPlayRepository.getPlayData(aid = aid, cid = cid, preferApiType = apiType)
                } catch (refused: BiliApiException) {
                    // 大会员专享等节目，普通视频接口只会回「啥都木有」，番剧接口才认得；
                    // 免费节目两边都能播，因此只在被拒绝后才改问番剧接口
                    if (epid <= 0) throw refused
                    logger.info { "Play url refused (${refused.code}), trying the season api: epid=$epid" }
                    try {
                        fetchPgcPlayData(aid, cid, epid, apiType)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: BiliApiException) {
                        throw e // 这里的原因才准确，例如地区限制
                    } catch (e: Exception) {
                        refused.addSuppressed(e)
                        throw refused
                    }
                }
            }

        private suspend fun fetchPgcPlayData(
            aid: Long,
            cid: Long,
            epid: Int,
            apiType: ApiType,
        ): PlayData =
            videoPlayRepository.getPgcPlayData(
                aid = aid,
                cid = cid,
                epid = epid,
                preferCodec =
                    when (Prefs.defaultVideoCodec) {
                        VideoCodec.AVC -> dev.frost819.newbv.biliapi.entity.CodeType.Code264
                        VideoCodec.HEVC -> dev.frost819.newbv.biliapi.entity.CodeType.Code265
                        VideoCodec.AV1 -> dev.frost819.newbv.biliapi.entity.CodeType.CodeAv1
                        else -> dev.frost819.newbv.biliapi.entity.CodeType.NoCode
                    },
                preferApiType = apiType,
            )

        private fun calculateTargetQuality(
            available: Set<Int>,
            default: Int,
        ): Int {
            if (available.contains(default)) return default
            val sorted = available.sorted()
            return sorted.findLast { it <= default } ?: sorted.firstOrNull() ?: 0
        }

        private fun calculateTargetAudio(
            available: List<Audio>,
            default: Audio,
        ): Audio {
            if (available.contains(default)) return default
            return when {
                default == Audio.ADolbyAtoms && available.contains(Audio.AHiRes) -> Audio.AHiRes
                default == Audio.AHiRes && available.contains(Audio.ADolbyAtoms) -> Audio.ADolbyAtoms
                available.contains(Audio.A192K) -> Audio.A192K
                available.contains(Audio.A132K) -> Audio.A132K
                available.contains(Audio.A64K) -> Audio.A64K
                else -> available.firstOrNull() ?: Audio.A132K
            }
        }

        /** 指定画质下的可用编码（对当前 [playData] 取，空播放数据返回空）。 */
        private fun codecsFor(qualityId: Int): List<VideoCodec> =
            playData?.let { collectCodecs(it, qualityId) } ?: emptyList()

        /** 自动模式下该画质最合适的编码；用户指定了编码（设置或播放器菜单）时返回 null。 */
        private fun autoCodecFor(qualityId: Int): VideoCodec? {
            if (codecChosenByUser || Prefs.defaultVideoCodec != null) return null
            return playData?.let { orderCodecs(it, qualityId, null, videoCapabilityProvider).firstOrNull() }
        }

        /** 查找指定画质 + 编码的 DASH 流（对当前 [playData] 取）。 */
        private fun trackFor(
            quality: Int,
            codec: VideoCodec,
        ): DashVideo? = playData?.let { findTrack(it, quality, codec) }

        /** 能力感知选流（对当前 [playData] 取）。 */
        private fun pickProfile(requestedQualityId: Int): PlaybackCandidate? =
            playData?.let {
                pickDecodableProfile(
                    data = it,
                    requestedQualityId = requestedQualityId,
                    preferredCodec = Prefs.defaultVideoCodec,
                    capabilityProvider = videoCapabilityProvider,
                )
            }

        private suspend fun resolveMediaUrls(
            qn: Int? = null,
            codec: VideoCodec? = null,
            audio: Audio? = null,
        ): MediaUrls? {
            val data = playData ?: return null
            val state = _uiState.value
            val targetQn = qn ?: state.mediaProfileState.qualityId
            val targetCodec = codec ?: state.mediaProfileState.videoCodec
            val targetAudio = audio ?: state.mediaProfileState.audio

            // 优先按目标画质 + 目标编码匹配（Web 用 codecs 串，App 退用 codecId），
            // 再退到同画质任意流，最后才全局兜底。
            val foundVideo =
                data.dashVideos.firstOrNull { it.quality == targetQn && trackMatchesCodec(it, targetCodec) }
                    ?: data.dashVideos.firstOrNull { it.quality == targetQn }
                    ?: data.dashVideos.firstOrNull()
                    ?: return null

            val videoUrls = mutableListOf<String?>()
            videoUrls.add(foundVideo.baseUrl)
            videoUrls.addAll(foundVideo.backUrl)

            val audioItem =
                data.dashAudios.find { it.codecId == targetAudio.code }
                    ?: data.dolby.takeIf { it?.codecId == targetAudio.code }
                    ?: data.flac.takeIf { it?.codecId == targetAudio.code }
                    ?: data.dashAudios.minByOrNull { it.codecId }

            val audioUrls = mutableListOf<String>()
            audioItem?.baseUrl?.let { audioUrls.add(it) }
            audioUrls.addAll(audioItem?.backUrl ?: emptyList())

            val videoCandidates = officialCdnCandidates(videoUrls.filterNotNull())
            val audioCandidates = officialCdnCandidates(audioUrls)

            // 开启自动选源时对候选测速排序（结果按 host 缓存），否则沿用原有顺序
            videoCdnCandidates =
                if (Prefs.autoSelectCdn) cdnSelector.rank(videoCandidates) else videoCandidates
            audioCdnCandidates =
                if (Prefs.autoSelectCdn && audioCandidates.isNotEmpty()) {
                    cdnSelector.rank(audioCandidates)
                } else {
                    audioCandidates
                }
            cdnFallbackIndex = 0

            val videoUrl = videoCdnCandidates.firstOrNull() ?: return null
            val audioUrl = audioCdnCandidates.firstOrNull()

            _uiState.update { it.copy(videoHeight = foundVideo.height, videoWidth = foundVideo.width) }
            return MediaUrls(videoUrl, audioUrl)
        }

        private fun executePlayback(mediaUrls: MediaUrls) {
            val player =
                videoPlayer ?: run {
                    logger.error { "VideoPlayer is not initialized!" }
                    return
                }
            player.playUrl(mediaUrls.videoUrl, mediaUrls.audioUrl)
            player.prepare()
            playerHoldsPreviousMedia = false
            startIfRequested(player)
        }

        private suspend fun updateVideoShot() {
            val state = _uiState.value
            runCatching {
                val shot =
                    videoPlayRepository.getVideoShot(
                        aid = state.aid,
                        cid = state.cid,
                        preferApiType = getApiType(),
                    )
                // 加载期间可能已切到别的视频
                _uiState.update { if (it.aid == state.aid && it.cid == state.cid) it.copy(videoShot = shot) else it }
            }.onFailure { logger.warn { "Load video shot failed: $it" } }
        }

        private suspend fun updateVideoPages() {
            videoInfoRepository.updateUgcPages(getApiType(), _uiState.value.aid)
        }

        private fun syncProgress(
            scope: CoroutineScope,
            updateLocal: Boolean = true,
            isDetaching: Boolean = false,
        ) {
            val player = videoPlayer ?: return
            // 还没真正播放过：播放器位置是 0 或属于上一个视频，上报只会毁掉原有进度
            if (!currentVideoPlayed) return
            val state = _uiState.value
            val currentTime = (player.currentPosition.coerceAtLeast(0) / 1000).toInt()
            val totalTime = (player.duration.coerceAtLeast(0) / 1000).toInt()
            val reportTime =
                if (totalTime > 0 && currentTime >= totalTime) {
                    -1
                } else {
                    currentTime
                }

            if (updateLocal) {
                videoInfoRepository.updateHistory(state.aid, reportTime, state.cid)
            }
            if (state.isPgc) videoInfoRepository.rememberEpisodeProgress(state.cid, reportTime)

            if (!Prefs.incognitoMode) {
                heartbeatJob?.cancel()
                heartbeatJob =
                    scope.launch(Dispatchers.IO) {
                        try {
                            if (isDetaching) {
                                withTimeout(PlayerConstants.HEARTBEAT_DETACH_TIMEOUT_MS) {
                                    uploadHistory(state, reportTime)
                                }
                            } else {
                                uploadHistory(state, reportTime)
                            }
                        } catch (e: Exception) {
                            logger.warn { "Failed to upload history: $e" }
                        }
                    }
            }
        }

        private suspend fun uploadHistory(
            state: PlayerUiState,
            time: Int,
        ) {
            try {
                val apiType = getApiType()
                // 番剧须按番剧上报，否则只会记成看过某个投稿视频，番剧页不知道看到第几集
                if (!state.isPgc || state.seasonId == 0) {
                    videoPlayRepository.sendHeartbeat(
                        aid = state.aid,
                        cid = state.cid,
                        time = time,
                        preferApiType = apiType,
                    )
                } else {
                    videoPlayRepository.sendHeartbeat(
                        aid = state.aid,
                        cid = state.cid,
                        time = time,
                        type = HeartbeatVideoType.Season,
                        subType = state.subType,
                        epid = state.epid,
                        seasonId = state.seasonId,
                        preferApiType = apiType,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.warn { "Send heartbeat failed: $e" }
            }
        }

        private fun seekToLastPlayed() {
            // 历史接口和 UiState 以秒保存进度，播放器 seek API 使用毫秒。
            val time = _uiState.value.lastPlayed.toLong() * 1000L
            videoPlayer?.seekTo(time)
            // 用户自选的位置不提示「回到开头」：提示期间按 OK 会跳回开头，而不是暂停
            if (userChosePosition) return
            _uiState.update { it.copy(showBackToStart = true) }
            backToStartCountdownJob?.cancel()
            backToStartCountdownJob =
                viewModelScope.launch {
                    delay(PlayerConstants.COUNTDOWN_DURATION_MS)
                    _uiState.update { it.copy(showBackToStart = false) }
                }
        }

        private fun startSeekerUpdater() {
            if (seekerUpdateJob?.isActive == true) return
            seekerUpdateJob =
                viewModelScope.launch(Dispatchers.Main) {
                    while (isActive) {
                        updateSeekerState()
                        delay(PlayerConstants.SEEKER_UPDATE_INTERVAL_MS)
                    }
                }
        }

        private fun stopSeekerUpdater() {
            seekerUpdateJob?.cancel()
            seekerUpdateJob = null
        }

        /**
         * 启动调试信息轮询（仅 [Prefs.showPlayerDebugInfo] 开启时）。
         *
         * 独立于 seekerUpdater，以 500ms 间隔运行，避免无谓开销。
         */
        private fun startDebugInfoUpdater() {
            if (!Prefs.showPlayerDebugInfo) return
            if (debugInfoUpdateJob?.isActive == true) return
            debugInfoUpdateJob =
                viewModelScope.launch(Dispatchers.Main) {
                    while (isActive) {
                        val player = videoPlayer ?: break
                        _seekerState.update { it.copy(debugInfo = player.debugInfo) }
                        delay(500)
                    }
                }
        }

        private fun stopDebugInfoUpdater() {
            debugInfoUpdateJob?.cancel()
            debugInfoUpdateJob = null
        }

        private fun updateSeekerState() {
            val player = videoPlayer ?: return
            _seekerState.update {
                it.copy(
                    totalDuration = player.duration.coerceAtLeast(0L),
                    currentTime = player.currentPosition.coerceAtLeast(0L),
                    bufferedPercentage = player.bufferedPercentage,
                )
            }
        }

        private fun startClockUpdater() {
            clockUpdateJob?.cancel()
            clockUpdateJob =
                viewModelScope.launch(Dispatchers.Main) {
                    while (isActive) {
                        val cal = Calendar.getInstance()
                        _uiState.update {
                            it.copy(
                                clock = Pair(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)),
                            )
                        }
                        delay(PlayerConstants.CLOCK_UPDATE_INTERVAL_MS)
                    }
                }
        }

        /**
         * 过滤出官方 CDN 候选地址。
         *
         * 过滤掉 mcdn/szbdyd/IP 地址的 URL，优先使用官方 CDN；若全部被过滤则回退原列表。
         */
        private fun officialCdnCandidates(urls: List<String>): List<String> {
            val filtered =
                urls
                    .filter { !it.contains(".mcdn.bilivideo.") }
                    .filter { !it.contains(".szbdyd.com") }
                    .filter { !ipUrlRegex.matches(it) }
            return filtered.ifEmpty { urls }
        }

        /**
         * 播放器报网络错误时按代价从低到高自救，任何一步接手就返回 `true`：
         *
         * 1. 地址已拿了很久、服务器又拒绝（403 / 404 / 410）：签名多半过期，各线路都会拒绝，
         *    直接重新获取地址，免得逐条换线白等。
         * 2. 一时网络不顺（超时、连接失败）：原线路稍等重试一次。
         * 3. 换到下一条备用线路（不受「自动选源」开关限制，开关只决定起播前是否测速排序）。
         * 4. 所有线路都失败：重新获取一次播放地址。
         *
         * 都不行才返回 `false`，由调用方显示错误。
         */
        private fun recoverFromNetworkError(error: Exception): Boolean {
            val urlAgeMs = System.currentTimeMillis() - playUrlFetchedAtMs
            if (error.looksLikeExpiredUrl() && playUrlFetchedAtMs > 0 && urlAgeMs > PLAY_URL_STALE_MS) {
                if (refreshPlayUrl(error)) return true
            }
            if (error.isTransientNetworkError() && retrySameLine()) return true
            if (tryNextCdnFallback()) return true
            return refreshPlayUrl(error)
        }

        /** 当前线路对应的音频地址：与视频同序号的候选，没有则用第一个。 */
        private fun audioUrlForLine(index: Int): String? = audioCdnCandidates.getOrNull(index) ?: audioCdnCandidates.firstOrNull()

        /**
         * 原线路稍等 [SAME_LINE_RETRY_DELAY_MS] 后重试一次（不提示用户）。
         *
         * 每条线路只重试一次；已重试过或没有当前地址时返回 `false`。
         */
        private fun retrySameLine(): Boolean {
            if (sameLineRetried) return false
            val player = videoPlayer ?: return false
            val videoUrl = videoCdnCandidates.getOrNull(cdnFallbackIndex) ?: return false
            sameLineRetried = true
            val urls = MediaUrls(videoUrl = videoUrl, audioUrl = audioUrlForLine(cdnFallbackIndex))
            val position = resumePositionOf(player)
            logger.info { "Retry same line #$cdnFallbackIndex after ${SAME_LINE_RETRY_DELAY_MS}ms" }
            _uiState.update { it.copy(playerState = PlayerState.Ready, isBuffering = true) }
            recoveryJob?.cancel()
            recoveryJob =
                viewModelScope.launch {
                    delay(SAME_LINE_RETRY_DELAY_MS)
                    replayMedia(urls, position)
                }
            return true
        }

        /**
         * 尝试切换到下一个候选 CDN 地址重播。
         *
         * 仍有未尝试的视频候选时生效（与「自动选源」开关无关）。音频同步换到同序号的
         * 候选（没有则沿用第一个），以防出错的是音频节点。保留当前播放位置，
         * 切换成功返回 `true`，无候选可用返回 `false`。
         */
        private fun tryNextCdnFallback(): Boolean {
            val player = videoPlayer ?: return false
            val nextIndex = cdnFallbackIndex + 1
            val videoUrl = videoCdnCandidates.getOrNull(nextIndex) ?: return false
            cdnFallbackIndex = nextIndex
            sameLineRetried = false
            val audioUrl = audioUrlForLine(nextIndex)
            val position = resumePositionOf(player)
            logger.info { "CDN fallback #$nextIndex -> $videoUrl" }
            viewModelScope.launch {
                _uiEffect.emit(PlayerUiEffect.ShowToast(str(R.string.player_view_model_11)))
            }
            replayMedia(MediaUrls(videoUrl = videoUrl, audioUrl = audioUrl), position)
            return true
        }

        /**
         * 用户在错误画面按 OK：清掉自救计数，重新获取播放地址并在原位置续播。
         *
         * 例如 B 站暂时限流时，等一会儿再按就能恢复，不必退出重进。
         */
        fun retryAfterError() {
            logger.info { "Manual retry after error" }
            _uiState.update { it.copy(playRequested = true) }
            recoveryJob?.cancel()
            recoveryJob = null
            playUrlRefreshed = false
            sameLineRetried = false
            cdnFallbackIndex = 0
            if (playData == null) {
                // 首次加载就失败：画质、编码、音轨列表都还没有，需完整重新加载
                _uiState.update { it.copy(playerState = PlayerState.Ready, isBuffering = true) }
                viewModelScope.launch { _uiEffect.emit(PlayerUiEffect.ShowToast(str(R.string.player_view_model_12))) }
                loadVideoWithResources()
                return
            }
            refreshPlayUrl(java.io.IOException("manual retry"), notice = str(R.string.player_view_model_12))
        }

        /**
         * 重新向 B 站获取播放地址，按当前画质 / 编码 / 音轨在原位置续播。
         *
         * 每次起播成功前只做一次（[playUrlRefreshed]），已做过返回 `false`。
         * 重新获取失败时显示对应的错误文案。
         */
        private fun refreshPlayUrl(
            error: Exception,
            notice: String = str(R.string.player_view_model_13),
        ): Boolean {
            if (playUrlRefreshed) return false
            val player = videoPlayer ?: return false
            val state = _uiState.value
            if (state.aid == 0L || state.cid == 0L) return false
            playUrlRefreshed = true
            val position = resumePositionOf(player)
            val profile = state.mediaProfileState
            logger.info { "Refreshing play url for aid=${state.aid} cid=${state.cid}" }
            _uiState.update { it.copy(playerState = PlayerState.Ready, isBuffering = true) }
            recoveryJob?.cancel()
            recoveryJob =
                viewModelScope.launch {
                    _uiEffect.emit(PlayerUiEffect.ShowToast(notice))
                    try {
                        val fresh = fetchPlayData(state.aid, state.cid, state.epid ?: 0, getApiType())
                        playData = fresh
                        playUrlFetchedAtMs = System.currentTimeMillis()
                        sameLineRetried = false
                        val urls = resolveMediaUrls(profile.qualityId, profile.videoCodec, profile.audio)
                        if (urls == null) {
                            failPlayback(error.toPlaybackErrorMessage())
                        } else {
                            replayMedia(urls, position)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logger.warn { "Refresh play url failed: $e" }
                        failPlayback(e.toPlaybackLoadErrorMessage())
                    }
                }
            return true
        }

        private fun findNextPlayTarget(): NextPlayTarget? {
            val state = _uiState.value
            val videoList = videoInfoRepository.videoList.value
            val index = videoList.indexOfFirst { it.aid == state.aid }
            if (index == -1) return null

            val current = videoList.getOrNull(index)
            if (current?.ugcPages?.isNotEmpty() == true) {
                val innerIndex = current.ugcPages.indexOfFirst { it.cid == state.cid }
                if (innerIndex != -1 && innerIndex + 1 < current.ugcPages.size) {
                    return NextPlayTarget.UgcPage(current, current.ugcPages[innerIndex + 1])
                }
            }
            if (index + 1 < videoList.size) return NextPlayTarget.VideoItem(videoList[index + 1])
            return null
        }

        private fun findPreviousPlayTarget(): NextPlayTarget? {
            val state = _uiState.value
            val videoList = videoInfoRepository.videoList.value
            val index = videoList.indexOfFirst { it.aid == state.aid }
            if (index == -1) return null

            val current = videoList.getOrNull(index)
            if (current?.ugcPages?.isNotEmpty() == true) {
                val innerIndex = current.ugcPages.indexOfFirst { it.cid == state.cid }
                if (innerIndex > 0) return NextPlayTarget.UgcPage(current, current.ugcPages[innerIndex - 1])
            }
            if (index > 0) {
                val prev = videoList[index - 1]
                val prevLastPage = prev.ugcPages?.lastOrNull()
                return if (prevLastPage != null) {
                    NextPlayTarget.UgcPage(prev, prevLastPage)
                } else {
                    NextPlayTarget.VideoItem(prev)
                }
            }
            return null
        }

        private fun startNextEpisodeCountdown(target: NextPlayTarget) {
            playNextCountdownJob?.cancel()
            playNextCountdownJob =
                viewModelScope.launch {
                    _uiState.update { it.copy(showSkipToNextEp = true) }
                    delay(PlayerConstants.COUNTDOWN_DURATION_MS)
                    // 倒计时已走完：先解除引用，playNewVideo 取消倒计时时不会连本协程一起取消
                    playNextCountdownJob = null
                    _uiState.update { it.copy(showSkipToNextEp = false) }
                    playNextTarget(target)
                }
        }

        private fun startShowPreviewTipCountdown() {
            previewTipCountdownJob?.cancel()
            previewTipCountdownJob =
                viewModelScope.launch {
                    _uiState.update { it.copy(showPreviewTip = true) }
                    delay(PlayerConstants.COUNTDOWN_DURATION_MS)
                    _uiState.update { it.copy(showPreviewTip = false) }
                }
        }

        private fun playNextTarget(target: NextPlayTarget) {
            when (target) {
                is NextPlayTarget.UgcPage ->
                    playNewVideo(
                        VideoListItem(aid = target.parentVideo.aid, cid = target.page.cid, title = target.title),
                    )
                is NextPlayTarget.VideoItem ->
                    playNewVideo(
                        VideoListItem(
                            aid = target.video.aid,
                            cid = target.video.cid,
                            title = target.title,
                            epid = target.video.epid,
                            seasonId = target.video.seasonId,
                            subType = target.video.subType,
                        ),
                    )
            }
        }

        /** 将 DataApiType 映射为 bili-api 的 ApiType。 */
        private fun getApiType(): ApiType = if (Prefs.apiType == DataApiType.App) ApiType.App else ApiType.Web

        private sealed interface NextPlayTarget {
            val title: String

            data class UgcPage(
                val parentVideo: VideoListItem,
                val page: VideoPage,
            ) : NextPlayTarget {
                override val title: String = page.title
            }

            data class VideoItem(
                val video: VideoListItem,
            ) : NextPlayTarget {
                override val title: String = video.title
            }
        }

        private data class PlaybackConfig(
            val qn: Int,
            val codec: VideoCodec?,
            val audio: Audio,
        )

        private data class MediaUrls(
            val videoUrl: String,
            val audioUrl: String?,
        )

        override fun onCleared() {
            // 退出页面时才真正释放播放器（进入详情等覆盖页面不会走到这里）
            detachPlayer()
            super.onCleared()
            // 不取消 detachedWorkScope：退出前的最后一次进度上报需要在 VM 清理后继续完成，由超时兜底
        }
    }

/**
 * 生成起播自动选流因设备解码能力受限而降档时的提示文案。
 *
 * 只在「服务端提供、但本机解不了」时提示：
 * - 画质：[requestedQualityId] 取自服务端可用画质，选中画质低于它说明目标画质因能力被放弃；
 * - 编码：偏好编码在选中画质下可选却未被选中，说明是能力限制而非服务端缺档。
 *
 * 服务端本身不提供的画质 / 编码不提示，避免把资源缺失误报成设备限制。
 *
 * @param requestedQualityId 服务端可用且最接近用户偏好的画质（qn）
 * @param selected 能力感知选流选中的组合；null 表示能力判定无可用组合（交由运行时回退提示）
 * @param preferredCodec 用户偏好的编码；null 表示自动，此时不提示编码
 * @param targetQualityCodecs 选中画质下服务端提供的编码
 * @return 提示文案；无需提示时返回 null
 */
internal fun decodeFallbackNotice(
    requestedQualityId: Int,
    selected: PlaybackCandidate?,
    preferredCodec: VideoCodec?,
    targetQualityCodecs: List<VideoCodec>,
): String? {
    if (selected == null) return null
    val qualityDowngraded = selected.quality < requestedQualityId
    val missedCodec = preferredCodec?.takeIf { it != selected.codec && it in targetQualityCodecs }
    val codecDowngraded = missedCodec != null
    if (!qualityDowngraded && !codecDowngraded) return null

    val unsupported =
        buildList {
            if (qualityDowngraded) add(Resolution.fromCode(requestedQualityId).displayName)
            if (missedCodec != null) add(missedCodec.displayName)
        }
    val actual =
        buildList {
            if (qualityDowngraded) add(Resolution.fromCode(selected.quality).displayName)
            if (codecDowngraded) add(selected.codec.displayName)
        }
    return str(R.string.player_view_model_14, unsupported.joinToString(" · "), actual.joinToString(" · "))
}
