package dev.frost819.newbv.app.viewmodel.player

import androidx.compose.runtime.MutableState
import androidx.lifecycle.viewModelScope
import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.app.data.VideoInfoRepository
import dev.frost819.newbv.app.data.VideoSharedState
import dev.frost819.newbv.app.entity.player.VideoListItem
import dev.frost819.newbv.app.ui.state.player.PlayerState
import dev.frost819.newbv.app.ui.state.player.PlayerUiState
import dev.frost819.newbv.app.util.VideoCapabilityProvider
import dev.frost819.newbv.biliapi.entity.video.VideoDetail
import dev.frost819.newbv.biliapi.http.entity.BiliApiException
import dev.frost819.newbv.biliapi.repositories.VideoPlayRepository
import dev.frost819.newbv.data.datastore.ActionAfterPlay
import dev.frost819.newbv.data.datastore.Audio
import dev.frost819.newbv.data.datastore.PlaySpeed
import dev.frost819.newbv.data.datastore.Prefs
import dev.frost819.newbv.data.datastore.Resolution
import dev.frost819.newbv.data.datastore.VideoCodec
import dev.frost819.newbv.player.AbstractVideoPlayer
import dev.frost819.newbv.player.VideoPlayerListener
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import dev.frost819.newbv.data.datastore.ApiType as DataApiType

/**
 * [PlayerViewModel] 播放意图、进度上报与自动连播的单元测试。
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PlayerViewModelPlaybackTest {
    private val d = StandardTestDispatcher()
    private lateinit var info: VideoInfoRepository
    private lateinit var play: VideoPlayRepository
    private lateinit var vm: PlayerViewModel
    private lateinit var player: AbstractVideoPlayer
    private val history = mutableListOf<Pair<Int, Long>>()
    private val shared = MutableStateFlow<VideoSharedState?>(null)
    private val list = MutableStateFlow<List<VideoListItem>>(emptyList())

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(d)
        play = mockk(relaxed = true)
        coEvery { play.getPlayData(any(), any(), any()) } coAnswers { awaitCancellation() }
        info = mockk(relaxed = true)
        every { info.videoList } returns list
        every { info.relatedVideos } returns MutableStateFlow(emptyList())
        every { info.videoDetail } returns MutableStateFlow<VideoDetail?>(null)
        every { info.videoSharedState } returns shared
        every { info.updateHistory(any(), any(), any()) } answers { history.add(secondArg<Int>() to thirdArg<Long>()) }
        val cap = mockk<VideoCapabilityProvider>()
        every { cap.isDecodable(any()) } returns true
        mockkObject(Prefs)
        every { Prefs.apiType } returns DataApiType.Web
        every { Prefs.defaultQuality } returns Resolution.R1080P
        every { Prefs.defaultVideoCodec } returns VideoCodec.AVC
        every { Prefs.defaultAudio } returns Audio.A192K
        every { Prefs.incognitoMode } returns true
        every { Prefs.actionAfterPlay } returns ActionAfterPlay.PlayNext
        every { Prefs.defaultPlaySpeed } returns PlaySpeed.X1
        every { Prefs.enableSoftwareVideoDecoder } returns false
        every { Prefs.autoSelectCdn } returns false
        player = mockk(relaxed = true)
        vm =
            PlayerViewModel(
                videoPlayRepository = play,
                videoInfoRepository = info,
                authRepository = mockk(relaxed = true),
                exoPlayerFactory = mockk(),
                videoCapabilityProvider = cap,
                likeRepository = mockk(relaxed = true),
                coinRepository = mockk(relaxed = true),
                favoriteRepository = mockk(relaxed = true),
                oneClickTripleActionRepository = mockk(relaxed = true),
                cdnSelector = mockk(relaxed = true),
            )
        val f = PlayerViewModel::class.java.getDeclaredField("videoPlayer${'$'}delegate")
        f.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        (f.get(vm) as MutableState<AbstractVideoPlayer?>).value = player
    }

    @AfterEach
    fun tearDown() {
        runCatching { vm.viewModelScope.cancel() }
        unmockkObject(Prefs)
        Dispatchers.resetMain()
    }

    private fun ui(t: (PlayerUiState) -> PlayerUiState) {
        val f = PlayerViewModel::class.java.getDeclaredField("_uiState")
        f.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val s = f.get(vm) as MutableStateFlow<PlayerUiState>
        s.value = t(s.value)
    }

    private fun listener(): VideoPlayerListener {
        val f = PlayerViewModel::class.java.getDeclaredField("videoPlayerListener")
        f.isAccessible = true
        return f.get(vm) as VideoPlayerListener
    }

    private fun videos(vararg ids: Long) = ids.map { VideoListItem(aid = it, cid = it * 11, title = "v$it") }

    private fun setPlayingFirst() {
        list.value = videos(1, 2, 3)
        ui { it.copy(aid = 1, cid = 11) }
    }

    // ── 番剧：普通接口拒绝后改用番剧接口 ─────────────────

    /** 普通接口拒绝时加载视频，返回最后显示的错误（加载在 IO 线程进行，需等待真实时间）。 */
    private fun loadRefusedByVideoApi(epid: Int?): String {
        coEvery { play.getPlayData(any(), any(), any()) } throws BiliApiException(-404, "啥都木有")
        ui { it.copy(aid = 1, cid = 11, epid = epid) }
        vm.loadVideoWithResources()
        repeat(500) {
            (vm.uiState.value.playerState as? PlayerState.Error)?.let { return it.message }
            Thread.sleep(10)
        }
        error("no error shown")
    }

    @Test
    fun `episode refused by the video api is asked again from the season api`() =
        runTest(d) {
            coEvery { play.getPgcPlayData(any(), any(), any(), any(), any()) } throws
                BiliApiException(-10403, "抱歉您所在地区不可观看！")

            // 显示的是番剧接口给出的真正原因
            assertThat(loadRefusedByVideoApi(epid = 77)).isEqualTo("抱歉您所在地区不可观看！")
            coVerify { play.getPgcPlayData(aid = 1, cid = 11, epid = 77, preferCodec = any(), preferApiType = any()) }
        }

    @Test
    fun `season api breaking down keeps the first refusal`() =
        runTest(d) {
            coEvery { play.getPgcPlayData(any(), any(), any(), any(), any()) } throws IllegalArgumentException("bad json")

            assertThat(loadRefusedByVideoApi(epid = 77)).isEqualTo("影片源載入失敗，請稍後重試")
        }

    @Test
    fun `ordinary video never asks the season api`() =
        runTest(d) {
            loadRefusedByVideoApi(epid = null)

            coVerify(exactly = 0) { play.getPgcPlayData(any(), any(), any(), any(), any()) }
        }

    // ── 播放意图：缓冲 / 加载期间的暂停必须生效 ─────────────────

    @Test
    fun `pausePlayback pauses even while buffering`() =
        runTest(d) {
            every { player.isPlaying } returns false

            vm.pausePlayback()

            verify { player.pause() }
            assertThat(vm.uiState.value.playRequested).isFalse()
        }

    @Test
    fun `OK while buffering pauses, OK again resumes`() =
        runTest(d) {
            every { player.isPlaying } returns false
            ui { it.copy(isBuffering = true) }

            vm.togglePlayPause()
            verify(exactly = 1) { player.pause() }
            verify(exactly = 0) { player.start() }

            vm.togglePlayPause()
            verify(exactly = 1) { player.start() }
            assertThat(vm.uiState.value.playRequested).isTrue()
        }

    @Test
    fun `play never pauses, so seeking while buffering keeps playing`() =
        runTest(d) {
            every { player.isPlaying } returns false

            vm.play()

            verify { player.start() }
            verify(exactly = 0) { player.pause() }
        }

    @Test
    fun `video that finishes loading after leaving stays paused`() =
        runTest(d) {
            setPlayingFirst()
            vm.playNewVideo(videos(2).first())
            vm.pausePlayback() // 主页键：媒体还没装载完

            execute(vm)

            verify { player.prepare() }
            verify(exactly = 0) { player.start() }
        }

    @Test
    fun `video that finishes loading normally starts`() =
        runTest(d) {
            setPlayingFirst()
            vm.playNewVideo(videos(2).first())

            execute(vm)

            verify { player.start() }
        }

    @Test
    fun `OK twice while the next video loads does not restart the old one`() =
        runTest(d) {
            setPlayingFirst()
            vm.playNewVideo(videos(2).first())

            vm.togglePlayPause()
            vm.togglePlayPause()
            verify(exactly = 0) { player.start() }

            execute(vm)
            verify(exactly = 1) { player.start() }
        }

    // onReady 会启动进度轮询（无限循环），不可用 runTest，否则收尾时排空调度器会卡死
    @Test
    fun `buffering flag is cleared when loading completes while paused`() {
        ui { it.copy(isBuffering = true) }
        vm.pausePlayback()

        listener().onReady()

        assertThat(vm.uiState.value.isBuffering).isFalse()
    }

    // ── 观看进度 ─────────────────────────────────────────────

    @Test
    fun `leaving before playback starts keeps the saved position`() =
        runTest(d) {
            ui { it.copy(aid = 1, cid = 11, lastPlayed = 1200) }

            vm.detachPlayer()

            assertThat(history).isEmpty()
        }

    @Test
    fun `leaving after playback reports the position`() =
        runTest(d) {
            ui { it.copy(aid = 1, cid = 11) }
            every { player.currentPosition } returns 90_000L
            every { player.duration } returns 600_000L
            listener().onPlay()

            vm.detachPlayer()

            assertThat(history).containsExactly(90 to 11L)
        }

    @Test
    fun `skipping a video that never played does not give it the previous position`() =
        runTest(d) {
            setPlayingFirst()
            every { player.currentPosition } returns 1_500_000L
            every { player.duration } returns 3_000_000L
            listener().onPlay()

            vm.playNextNow()
            runCurrent()
            vm.playNextNow()
            runCurrent()

            assertThat(vm.uiState.value.aid).isEqualTo(3L)
            assertThat(history).containsExactly(1500 to 11L)
        }

    // ── 迟到的历史进度 ───────────────────────────────────────

    private fun switchWithLateHistory(seconds: Int = 600): MutableList<Long> {
        val seeks = mutableListOf<Long>()
        every { player.seekTo(any()) } answers { seeks.add(firstArg()) }
        coEvery { info.loadVideoDetail(any(), any(), any()) } coAnswers {
            delay(3_000)
            shared.value = VideoSharedState(aid = 2, lastPlayedCid = 22, lastPlayedTime = seconds)
        }
        setPlayingFirst()
        vm.playNewVideo(videos(2).first())
        execute(vm)
        return seeks
    }

    @Test
    fun `history arriving before playback starts is applied once playing`() =
        runTest(d) {
            val seeks = switchWithLateHistory()
            advanceTimeBy(4_000)

            listener().onPlay()

            assertThat(seeks).containsExactly(600_000L)
        }

    @Test
    fun `history arriving just after start resumes at once and never again`() =
        runTest(d) {
            val seeks = switchWithLateHistory()
            every { player.currentPosition } returns 2_500L
            listener().onPlay()
            advanceTimeBy(4_000)
            assertThat(seeks).containsExactly(600_000L)

            listener().onPause()
            listener().onPlay()

            assertThat(seeks).containsExactly(600_000L)
            assertThat(vm.uiState.value.lastPlayed).isEqualTo(0)
        }

    @Test
    fun `history arriving after watching a while is dropped`() =
        runTest(d) {
            val seeks = switchWithLateHistory()
            every { player.currentPosition } returns 25_000L
            listener().onPlay()
            advanceTimeBy(4_000)

            listener().onPause()
            listener().onPlay()

            assertThat(seeks).isEmpty()
        }

    @Test
    fun `late history never overrides a position the user chose`() =
        runTest(d) {
            val seeks = switchWithLateHistory()
            listener().onPlay()
            vm.seekToTime(30_000)
            advanceTimeBy(4_000)

            listener().onPause()
            listener().onPlay()

            assertThat(seeks).containsExactly(30_000L)
        }

    // ── 下一集倒计时 ─────────────────────────────────────────

    @Test
    fun `picking another video during the countdown wins`() =
        runTest(d) {
            setPlayingFirst()
            vm.onPlaybackEnded()
            advanceTimeBy(2_000)

            vm.playNewVideo(videos(3).first())
            advanceTimeBy(6_000)

            assertThat(vm.uiState.value.aid).isEqualTo(3L)
        }

    @Test
    fun `countdown still plays the next video when nothing is picked`() =
        runTest(d) {
            setPlayingFirst()
            vm.onPlaybackEnded()
            runCurrent()
            assertThat(vm.uiState.value.showSkipToNextEp).isTrue()

            advanceTimeBy(6_000)

            assertThat(vm.uiState.value.aid).isEqualTo(2L)
            assertThat(vm.uiState.value.showSkipToNextEp).isFalse()
        }

    @Test
    fun `leaving during the countdown cancels it`() =
        runTest(d) {
            setPlayingFirst()
            vm.onPlaybackEnded()
            advanceTimeBy(2_000)

            vm.pausePlayback()
            advanceTimeBy(6_000)

            assertThat(vm.uiState.value.aid).isEqualTo(1L)
            assertThat(vm.uiState.value.showSkipToNextEp).isFalse()
        }

    /** 直接触发「媒体地址已就绪 → 装载」这一步，避免依赖 IO 线程上的真实加载流程。 */
    private fun execute(vm: PlayerViewModel) {
        val urls =
            PlayerViewModel::class.java.declaredClasses
                .first { it.simpleName == "MediaUrls" }
                .declaredConstructors
                .first { it.parameterCount == 2 }
                .apply { isAccessible = true }
                .newInstance("https://example.com/v.m4s", null)
        PlayerViewModel::class.java.declaredMethods
            .first { it.name == "executePlayback" }
            .apply { isAccessible = true }
            .invoke(vm, urls)
    }
}
