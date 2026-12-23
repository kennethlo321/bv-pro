/*
 * The MIT License (MIT)
 *
 * Copyright 2021 Kwai, Inc. All rights reserved.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of
 * this software and associated documentation files (the "Software"), to deal in
 * the Software without restriction, including without limitation the rights to
 * use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of
 * the Software, and to permit persons to whom the Software is furnished to do so,
 * subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS
 * FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
 * COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER
 * IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
 * CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

package com.kuaishou.akdanmaku.ui

import android.graphics.Canvas
import android.graphics.Point
import android.graphics.RectF
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Message
import android.util.Log
import android.view.Choreographer
import android.view.View
import com.kuaishou.akdanmaku.DanmakuConfig
import com.kuaishou.akdanmaku.data.DanmakuItem
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.data.DataSource
import com.kuaishou.akdanmaku.ecs.DanmakuEngine
import com.kuaishou.akdanmaku.ecs.system.DataSystem
import com.kuaishou.akdanmaku.ecs.system.RenderSystem
import com.kuaishou.akdanmaku.ext.endTrace
import com.kuaishou.akdanmaku.ext.startTrace
import com.kuaishou.akdanmaku.render.DanmakuRenderer
import com.kuaishou.akdanmaku.utils.Fraction
import com.kuaishou.akdanmaku.utils.ObjectPool
import java.lang.ref.WeakReference
import java.util.concurrent.Semaphore
import kotlin.math.max

/**
 *
 * 弹幕播放器，与 [DanmakuView] 形成类似于视频播放器的弹幕播放结构
 * 此类应当在共享同一个弹幕播放的场景间进行共享，它持有着
 * - 播放上下文（计时器，渲染器，缓存管理等）
 * - 渲染引擎
 * 在与一个 [DanmakuView] 绑定后会通过 [Choreographer] 进行帧同步，通过信号量在绘制和后台计算之间进行同步
 *
 * 内部具有一个用于执行计算的线程，几乎所有对外 API 均为同步返回，具体操作在此线程中进行
 *
 * @param renderer 业务端自定义的弹幕渲染器
 */
@Suppress("unused")
class DanmakuPlayer(
    renderer: DanmakuRenderer,
    dataSource: DataSource? = null,
) {
    companion object {
        internal const val MSG_FRAME_UPDATE = 2101
        internal const val NOTIFY_DISPLAYER_SIZE_CHANGE = 2201

        private const val PLAYER_WIDTH = 682

        /** 暂停且画面没有变化时，隔多久检查一次设置、数据有没有变。 */
        private const val PAUSED_CHECK_INTERVAL_MS = 100L
        const val MIN_DANMAKU_DURATION: Long = 4000
        const val MAX_DANMAKU_DURATION_HIGH_DENSITY: Long = 9000

        /**
         * 是否手动控制 Step 流程
         */
        var isManualStep = false
    }

    private var danmakuView: WeakReference<DanmakuView>? = null
    internal val engine = DanmakuEngine.get(renderer)
    private val actionThread by lazy { HandlerThread("ActionThread").apply { start() } }
    private val actionHandler by lazy { ActionHandler(actionThread.looper) }
    private val frameCallback by lazy { FrameCallback(actionHandler) }

    private var currentDisplayerWidth = 0
    private var currentDisplayerHeight = 0
    private var currentDisplayerSizeFactor = 1f
    private var config: DanmakuConfig? = null

    private val drawSemaphore = Semaphore(0)

    @Volatile
    private var started = false

    /** 上一帧已请求重画、需要等绘制开始才能计算下一帧；只在引擎线程读写。 */
    private var awaitingDraw = true

    private val dataSystem: DataSystem?
        get() = engine.getSystem(DataSystem::class.java)

    /**
     * 弹幕埋点所需的接口
     */
    var listener: DanmakuListener? = null
        set(value) {
            if (field != value) {
                field = value
                engine.getSystem(RenderSystem::class.java)?.listener = value
            }
        }

    @Volatile
    var isReleased: Boolean = false
        private set

    val cacheHit: Fraction?
        get() = engine.getSystem(RenderSystem::class.java)?.cacheHit

    init {
        dataSource?.setListener(dataSystem)
    }

    /**
     * 运行在[actionHandler] [actionThread] 线程中
     */
    private fun postFrameCallback() {
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun updateFrame(deltaTimeSeconds: Float? = null) {
        if (!started || isReleased) {
            return
        }

        if (isManualStep) {
            // Time goes one step for manual debug.
            engine.step(deltaTimeSeconds)
        } else {
            // Prepare next frameCallback.
            if (awaitingDraw || !engine.isPaused) {
                postFrameCallback()
            } else {
                actionHandler.sendEmptyMessageDelayed(MSG_FRAME_UPDATE, PAUSED_CHECK_INTERVAL_MS)
            }
            // update entities before system update
            engine.preAct()
            if (awaitingDraw) {
                // Wait for acquiring a permit.
                drawSemaphore.acquire()
            } else {
                // 画面空着、没有绘制来推进时钟，由这里推进
                engine.step()
            }
        }
        if (!started || isReleased) {
            return
        }
        startTrace("updateFrame")
        // Do work in actionThread.
        engine.act()
        // Post invalidate view to force onDraw's call on next frame.
        // 画面没有变化时不重画：否则暂停或没有弹幕时，整个播放页仍会每秒重画 60 次。
        // 页面不可见时照旧请求绘制并等待，引擎线程就此休眠，直到页面再次显示。
        val view = danmakuView?.get()
        val draw = isManualStep || engine.needsDraw || view == null || view.windowVisibility != View.VISIBLE
        if (draw) {
            startTrace("postInvalidate")
            if (!awaitingDraw) drawSemaphore.drainPermits()
            view?.postInvalidateOnAnimation()
            endTrace()
        }
        awaitingDraw = draw
        endTrace()
    }

    internal fun draw(canvas: Canvas) {
        if (isReleased) {
            return
        }
        if (!isManualStep) {
            // Time goes one step.
            engine.step()
        }
        drawSemaphore.tryAcquire()
        if (!started) {
            releaseSemaphore()
            return
        }
        engine.draw(canvas) {
            releaseSemaphore()
        }
    }

    private fun releaseSemaphore() {
        // Acquired or on the first draw(with init permit: 0).
        if (drawSemaphore.availablePermits() == 0) {
            drawSemaphore.release()
        }
    }

    /**
     * For debug use, step manually.
     */
    fun step(deltaTimeMs: Int) {
        if (isManualStep) {
            actionHandler.obtainMessage(MSG_FRAME_UPDATE, deltaTimeMs, 0).sendToTarget()
        }
    }

    /**
     * 将播放器与一个 DanmakuView 绑定，前一个被绑定的会自动解锁。
     * 绑定后弹幕的绘制将在此 View 上进行
     */
    fun bindView(danmakuView: DanmakuView) {
        this.danmakuView?.get()?.danmakuPlayer = null
        this.danmakuView = WeakReference(danmakuView)
        danmakuView.danmakuPlayer = this
        engine.context.displayer = danmakuView.displayer
        notifyDisplayerSizeChanged(danmakuView.displayer.width, danmakuView.displayer.height)
        danmakuView.postInvalidate()
    }

    /**
     * 播放弹幕
     *
     * @param danmakuConfig 弹幕配置
     */
    fun start(danmakuConfig: DanmakuConfig? = null) {
        danmakuConfig?.let {
            updateConfig(it)
        }
        engine.start()
        if (!isManualStep) {
            // 已启动时也立即安排一帧：暂停期间引擎线程隔一段时间才检查一次
            started = true
            actionHandler.post { postFrameCallback() }
        } else {
            started = true
        }
    }

    fun pause() {
        engine.pause()
    }

    fun stop() {
        engine.pause()
        seekTo(0)
    }

    /**
     * 释放弹幕播放器，释放后弹幕播放器将不再可用。
     */
    fun release() {
        if (isReleased) {
            return
        }
        danmakuView = null
        isReleased = true
        actionHandler.removeCallbacksAndMessages(null)
//    Choreographer.getInstance().removeFrameCallback(frameCallback)
        started = false
        // 放行信号量，解除 ActionThread 在 drawSemaphore.acquire() 上的阻塞，
        // 否则 quitSafely() 无法终止线程，导致线程及整个引擎对象图泄漏。
        drawSemaphore.release()
        actionThread.quitSafely()
        // 等待 ActionThread 完整结束（含正在执行的 act()）后再释放引擎，避免并发修改 systems；
        // 引擎释放仍在调用线程（主线程）执行，与 draw() 保持串行。
        actionThread.join()
        engine.release()
    }

    fun seekTo(positionMs: Long) {
        Log.d(DanmakuEngine.TAG, "[Player] SeekTo($positionMs)")
        getConfig()?.updateFirstShown()
        engine.seekTo(max(positionMs, 0L))
    }

    fun getCurrentTimeMs(): Long = engine.getCurrentTimeMs()

    fun updatePlaySpeed(speed: Float) {
        engine.updateTimerFactor(speed)
    }

    fun updateData(dataList: List<DanmakuItemData>): List<DanmakuItem> {
        val items = dataList.map { obtainItem(it) }
        dataSystem?.addItems(items)
        return items
    }

    /** 直播时设为 true：播完的弹幕随即丢弃，长时间观看不会一直占用内存。 */
    var dropsPassed: Boolean
        get() = dataSystem?.dropsPassed ?: false
        set(value) {
            dataSystem?.dropsPassed = value
        }

    /**
     * 清空所有已加载与待处理的弹幕数据，引擎保持可用。
     *
     * 用于切换视频时丢弃旧视频的弹幕。注意 [updateData] 是增量追加而非
     * 整体替换，传入空列表不会清空数据，必须调用本方法。
     */
    fun clearData() {
        dataSystem?.clearData()
    }

    /**
     * 弹幕目前统一的数据结构就是 DanmakuItem，他是 DanmakuItemData 的超集，也是被定义为
     * 可以进行扩展的
     */
    fun updateItems(items: List<DanmakuItem>) {
        dataSystem?.addItems(items)
    }

    fun send(danmaku: DanmakuItemData): DanmakuItem {
        val item = obtainItem(danmaku)
        dataSystem?.addItem(item)
        return item
    }

    fun send(item: DanmakuItem) {
        dataSystem?.addItem(item)
    }

    /**
     * 更新一个弹幕
     */
    fun updateItem(item: DanmakuItem) {
        dataSystem?.updateItem(item)
    }

    fun updateConfig(danmakuConfig: DanmakuConfig?) {
        val oldConfig = config
        config = danmakuConfig
        if (danmakuConfig == null) return

        if (oldConfig != null && danmakuConfig.rollingSpeedFactor != oldConfig.rollingSpeedFactor) {
            danmakuConfig.rollingSpeedFactor = oldConfig.rollingSpeedFactor
        }

        engine.updateConfig(danmakuConfig)

        if (currentDisplayerWidth > 0) {
            updateViewportState(currentDisplayerWidth, currentDisplayerHeight, currentDisplayerSizeFactor, true)
        }
    }

    fun getConfig(): DanmakuConfig? = engine.getConfig()

    fun getDanmakusAtPoint(point: Point): List<DanmakuItem>? =
        engine.getSystem(RenderSystem::class.java)?.getDanmakus(point)

    fun getDanmakusInRect(hitRect: RectF): List<DanmakuItem>? =
        engine.getSystem(RenderSystem::class.java)?.getDanmakus(hitRect)

    fun hold(item: DanmakuItem?) {
        dataSystem?.hold(item)
    }

    fun obtainItem(danmaku: DanmakuItemData): DanmakuItem = ObjectPool.obtainItem(danmaku, this)

    fun releaseItem(item: DanmakuItem) {
        ObjectPool.releaseItem(item)
    }

    /**
     * 设置滚动弹幕的速度系数
     * @param factor 速度系数。
     */
    fun setDanmakuRollingSpeed(factor: Float) {
        if (factor <= 0) return

        if (factor != config?.rollingSpeedFactor) {
            config?.rollingSpeedFactor = factor
        }

        // 使用当前保存的尺寸重新计算时长
        updateViewportState(currentDisplayerWidth, currentDisplayerHeight, currentDisplayerSizeFactor, true)
    }

    internal fun notifyDisplayerSizeChanged(
        width: Int,
        height: Int,
    ) {
        val displayer = engine.context.displayer
        updateViewportState(width, height, displayer.getViewportSizeFactor())
        updateMaxDanmakuDuration()
        if (displayer.width != width || displayer.height != height) {
            Log.d(DanmakuEngine.TAG, "notifyDisplayerSizeChanged($width, $height)")
            displayer.width = width
            displayer.height = height
            actionHandler.obtainMessage(NOTIFY_DISPLAYER_SIZE_CHANGE).sendToTarget()
        }
    }

    private fun updateViewportState(
        width: Int,
        height: Int,
        viewportSizeFactor: Float,
        forceUpdate: Boolean = false,
    ) {
        val config = this.config ?: return
        if (currentDisplayerWidth != width ||
            currentDisplayerHeight != height ||
            currentDisplayerSizeFactor != viewportSizeFactor ||
            forceUpdate
        ) {
            val duration =
                (DanmakuConfig.DEFAULT_DURATION * (viewportSizeFactor * width / PLAYER_WIDTH)).toLong()

            if (config.rollingDurationMs != duration) {
                config.rollingDurationMs = duration
                config.updateRetainer()
                config.updateLayout()
                config.updateVisibility()
            }
            Log.d("XanaDanmaku", "[Factor] update rolling duration to $duration")
            currentDisplayerWidth = width
            currentDisplayerHeight = height
            currentDisplayerSizeFactor = viewportSizeFactor
        }
    }

    private fun updateMaxDanmakuDuration() {
        // FIXME distinguish differ danmaku type duration
    }

    private inner class ActionHandler(
        looper: Looper,
    ) : Handler(looper) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                MSG_FRAME_UPDATE -> {
                    val deltaTimeSeconds =
                        if (msg.arg1 > 0) {
                            msg.arg1 / 1000.0f
                        } else {
                            null
                        }
                    updateFrame(deltaTimeSeconds)
                }
                NOTIFY_DISPLAYER_SIZE_CHANGE -> {
                    val newConfig = engine.context.config
                    newConfig.updateLayout()
                    newConfig.updateMeasure()
                    newConfig.updateCache()
                    newConfig.updateRetainer()
                }
            }
        }
    }

    private class FrameCallback(
        handler: Handler,
    ) : Choreographer.FrameCallback {
        private val handlerWeakReference = WeakReference(handler)

        override fun doFrame(frameTimeNanos: Long) {
            val handler = handlerWeakReference.get() ?: return
            handler.removeMessages(MSG_FRAME_UPDATE)
            handler.sendEmptyMessage(MSG_FRAME_UPDATE)
        }
    }
}
