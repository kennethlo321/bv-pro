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

package com.kuaishou.akdanmaku.ecs.system

import android.util.Log
import androidx.annotation.WorkerThread
import com.badlogic.ashley.core.Engine
import com.badlogic.ashley.core.Entity
import com.kuaishou.akdanmaku.collection.TreeList
import com.kuaishou.akdanmaku.data.DanmakuItem
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.data.DataSource
import com.kuaishou.akdanmaku.ecs.DanmakuContext
import com.kuaishou.akdanmaku.ecs.DanmakuEngine
import com.kuaishou.akdanmaku.ecs.base.DanmakuSortedSystem
import com.kuaishou.akdanmaku.ecs.component.FilterResultComponent
import com.kuaishou.akdanmaku.ecs.component.ItemDataComponent
import com.kuaishou.akdanmaku.ecs.component.LayoutComponent
import com.kuaishou.akdanmaku.ecs.component.action.ActionComponent
import com.kuaishou.akdanmaku.ecs.component.mode.fixed.BottomComponent
import com.kuaishou.akdanmaku.ecs.component.mode.fixed.TopComponent
import com.kuaishou.akdanmaku.ecs.component.mode.rolling.RollingComponent
import com.kuaishou.akdanmaku.ext.*
import com.kuaishou.akdanmaku.utils.Families
import java.util.*
import kotlin.math.max

/**
 * 持有所有弹幕数据，并根据当前时间确定当前使用切片数据的系统
 * 生成具有 [ItemDataComponent] 的 Entity
 *
 * @author Xana
 * @since 2021-06-16
 */
internal class DataSystem(
    context: DanmakuContext,
) : DanmakuSortedSystem(context, Families.dataFamily),
    DataSource.DataChangeListener {
    /**
     * 有序的弹幕数据合集
     */
    private val sortedData = Collections.synchronizedList(mutableListOf<DanmakuItem>())
    private var currentData = Danmakus(Collections.synchronizedList(TreeList()), 0L, 0L, -1, -1)
    private val comparator = DanmakuItemComparator()
    private val pendingAddItems = mutableListOf<DanmakuItem>()
    private val pendingCreateItems = mutableListOf<DanmakuItem>()
    private val pendingUpdateItems = mutableListOf<DanmakuItem>()
    private var shouldSort = false
    private var startTimeMills = 0L
    private var endTimeMills = 0L
    private var entityEntryTime = 0L

    private var forceUpdate = false

    private var holdingItem: DanmakuItem? = null

    private val idSet = hashSetOf<Long>()

    /**
     * 直播模式：时间只会向前走，已播完的弹幕不会再用到，定期丢弃。
     * 否则热门直播间每秒几十条，看几个小时就会累积几十万条，且每来一条都要把整个列表重新排序。
     */
    @Volatile
    var dropsPassed = false

    /** [clearData] 已被调用，等引擎线程在下一帧开始时执行。 */
    private var clearRequested = false

    /** 当前持有的弹幕数量（测试用）。 */
    internal val itemCount: Int get() = sortedData.size

    override fun removedFromEngine(engine: Engine) {
        super.removedFromEngine(engine)
        sortedData.clear()
    }

    override fun update(deltaTime: Float) {
        withTrace("DataSystem_update") {
            withTrace("DataSystem_processEntity") {
                val config = danmakuContext.config
                for (entity in getEntities()) {
                    val item = entity.dataComponent?.item ?: continue
                    val data = item.data
                    item.duration =
                        if (data.mode == DanmakuItemData.DANMAKU_MODE_ROLLING) {
                            config.rollingDurationMs
                        } else {
                            config.durationMs
                        }
                    if (entity.isTimeout(currentTimeMs)) {
                        if (currentData.data.isNotEmpty()) {
                            currentData.data.remove(item)
                        }
                        idSet.remove(data.danmakuId)
                        engine.removeEntity(entity)
                        currentData.startIndex++
                    } else {
                        if (entity.isLate(endTimeMills)) {
                            idSet.remove(data.danmakuId)
                            engine.removeEntity(entity)
                        }
                    }
                }
                super.update(deltaTime)
            }
        }
    }

    override fun processEntity(
        entity: Entity,
        deltaTime: Float,
    ) {
        val timer = danmakuTimer
        val item = entity.dataComponent?.item ?: return
        val filter = entity.filter ?: createComponent(FilterResultComponent::class.java, entity, item) ?: return

        val config = danmakuContext.config
        if (filter.filterGeneration != config.filterGeneration) {
            val filtered =
                danmakuContext.filter.filterData(item, timer, config)
            filter.update(config.filterGeneration, filtered.filtered)
        }
    }

    fun updateEntities() {
        val config = danmakuContext.config
        val durationMs = config.durationMs
        val rollingDurationMs = config.rollingDurationMs
        val maxDuration = max(durationMs, rollingDurationMs)
        val startTime = currentTimeMs - maxDuration
        val endTime = currentTimeMs + maxDuration
        entityEntryTime = currentTimeMs + PRE_ENTRY_ENTITY_TIME_MS
        clearIfRequested()
        addPendingItems()
        withTrace("DataSystem_sort") {
            sort()
        }
        if (dropsPassed && sortedData.size > MAX_PASSED_ITEMS) dropPassedItems(startTime)
        // 当 目前的数据切片不能覆盖以当桥时间为起始点的屏幕时，需要重新切片
        if (forceUpdate ||
            startTime < startTimeMills ||
            currentTimeMs > endTimeMills - danmakuContext.config.preCacheTimeMs
        ) {
            startTimeMills = startTime
            endTimeMills = endTime
            updateCurrentSlice()
            forceUpdate = false
        }
        createPendingItems()
    }

    /** 丢弃 [before] 之前的弹幕；列表已按时间排序，只需截掉开头。 */
    private fun dropPassedItems(before: Long) {
        synchronized(this) {
            val firstKept = sortedData.indexOfFirst { it.timePosition >= before }
            sortedData.subList(0, if (firstKept == -1) sortedData.size else firstKept).clear()
        }
    }

    private fun updateCurrentSlice() {
        if (sortedData.isEmpty()) return
        withTrace("DataSystem_updateCurrentSlice") {
            startTrace("DataSystem_createNewSlice")
            val startIndex: Int
            val endIndex: Int
            val newData: MutableList<DanmakuItem>
            synchronized(this) {
                startIndex = sortedData.binarySearchAtLeast(startTimeMills) { it.timePosition }
                endIndex = sortedData.binarySearchAtMost(endTimeMills) { it.timePosition }
                if (startIndex == -1 || endIndex == -1 || endIndex < startIndex) {
                    Log.w(
                        DanmakuEngine.TAG,
                        "[Data] update current slice failed: invalid start or end index.",
                    )
                    endTrace()
                    return@withTrace
                }
                Log.w(
                    DanmakuEngine.TAG,
                    "[Data] update current slice [$startIndex, $endIndex] in time ($startTimeMills, $endTimeMills)",
                )
                newData = sortedData.subList(startIndex, endIndex + 1)
                endTrace()
            }

            startTrace("DataSystem_getCurrentEntity_${newData.size}")
            val oldData = currentData
            currentData =
                Danmakus(
                    Collections.synchronizedList(newData.toTreeList()),
                    startTimeMills,
                    endTimeMills,
                    startIndex,
                    endIndex,
                )
            endTrace()

            startTrace("DataSystem_diffAndCreateEntity")
            var addCount = 0
            // 不重叠时直接添加所有 newData 至 entity
            if (startIndex > oldData.endIndex || endIndex <= oldData.startIndex) {
                addCount += newData.size
                createEntityBeforeEntry(newData)
                Log.d(DanmakuEngine.TAG, "[Data] Add all new data [$startIndex, $endIndex]")
            } else {
                createEntityBeforeEntry(newData)
            }
            endTrace()

            Log.d(DanmakuEngine.TAG, "[Data] Add $addCount in [$startTimeMills, $endTimeMills]")
        }
    }

    private fun createEntityBeforeEntry(data: List<DanmakuItem>): Int {
        pendingCreateItems.addAll(data)
        return data.size
    }

    private fun createItemEntity(item: DanmakuItem) {
        if (idSet.contains(item.data.danmakuId)) {
            return
        }

        val entity = engine.createEntity()
        entity.apply {
            createComponent(ItemDataComponent::class.java, entity, item) ?: return
            if (item.data.mode > 0) {
                createComponent(LayoutComponent::class.java, entity, item) ?: return
                when (item.data.mode) {
                    DanmakuItemData.DANMAKU_MODE_ROLLING -> add(RollingComponent())
                    DanmakuItemData.DANMAKU_MODE_CENTER_TOP -> add(TopComponent())
                    DanmakuItemData.DANMAKU_MODE_CENTER_BOTTOM -> add(BottomComponent())
                }
            }
            if (!item.actions.isEmpty) {
                createComponent(ActionComponent::class.java, entity, item)?.also { component ->
                    item.actions.forEach { component.addAction(it) }
                }
            }
        }
        engine.addEntity(entity)
        idSet.add(item.data.danmakuId)
    }

    @WorkerThread
    private fun addPendingItems() {
        // 每帧都会执行：没有新数据时直接返回，否则下面的 removeAll 会逐帧扫描整部视频的弹幕
        synchronized(this) {
            if (pendingAddItems.isEmpty() && pendingUpdateItems.isEmpty()) return
        }
        val pendingItems =
            synchronized(this) {
                val items = pendingAddItems.toList()
                pendingAddItems.clear()
                items
            }
        val updateItems =
            synchronized(this) {
                val items = pendingUpdateItems.toList()
                pendingUpdateItems.clear()
                items
            }

        if (updateItems.isNotEmpty()) {
            sortedData.removeAll(updateItems.toSet())
            sortedData.addAll(updateItems)
        }
        sortedData.addAll(pendingItems)
        val beforeStartCount = pendingItems.count { it.data.position < startTimeMills }
        val currentItems = pendingItems.filter { it.data.position in startTimeMills until endTimeMills }
        currentData.startIndex += beforeStartCount
        currentData.endIndex += (beforeStartCount + currentItems.size)
        val currentUpdateItems = updateItems.filter { it.data.position in startTimeMills until endTimeMills }
        if (currentUpdateItems.isNotEmpty()) {
            currentData.data.removeAll(currentUpdateItems)
            currentData.data.addAll(currentUpdateItems)
        }
        currentData.data.addAll(currentItems)
        pendingCreateItems.addAll(currentItems)

        if (pendingItems.isNotEmpty() || updateItems.isNotEmpty()) {
            shouldSort = true
        }
        currentData.shouldSort = currentData.shouldSort || currentItems.isNotEmpty() || currentUpdateItems.isNotEmpty()
    }

    private fun createPendingItems() {
        val pendingItems =
            synchronized(this) {
                if (pendingCreateItems.isEmpty()) return
                val items = pendingCreateItems.toList()
                pendingCreateItems.clear()
                items
            }
        pendingItems.forEach(::createItemEntity)
    }

    fun addItems(items: Collection<DanmakuItem>) {
        synchronized(this) {
            pendingAddItems.addAll(items)
        }
    }

    /**
     * 清空所有弹幕数据与活动实体，引擎回到空数据状态。
     *
     * 用于切换视频时丢弃旧数据：数据列表、待处理队列、实体 id 去重集合、
     * 当前时间切片窗口全部复位，并移除本系统创建的所有实体。
     * 调用后可直接通过 [addItems] 重新灌入新视频的数据。
     *
     * 注意：[updateData] 等价于增量追加而非整体替换，旧数据必须通过本方法清除。
     *
     * 本方法在主线程调用，而实体与数据列表由引擎线程逐帧读写，因此这里只丢弃排队中的旧数据并留下标记，
     * 真正的清空由引擎线程在下一帧开始时执行（[clearIfRequested]）；之后灌入的新数据不受影响。
     */
    fun clearData() {
        synchronized(this) {
            pendingAddItems.clear()
            pendingUpdateItems.clear()
            clearRequested = true
        }
    }

    private fun clearIfRequested() {
        synchronized(this) {
            if (!clearRequested) return
            clearRequested = false
        }
        // 先移除实体，避免 update 回调访问已被复位的数据结构
        for (entity in getEntities().toList()) {
            engine.removeEntity(entity)
        }
        synchronized(this) {
            pendingCreateItems.clear()
            sortedData.clear()
            idSet.clear()
            holdingItem?.unhold()
            holdingItem = null
            currentData = Danmakus(Collections.synchronizedList(TreeList()), 0L, 0L, -1, -1)
            startTimeMills = 0L
            endTimeMills = 0L
            entityEntryTime = 0L
            shouldSort = false
            // 强制下一次 updateEntities 重新切片，避免沿用旧窗口索引
            forceUpdate = true
        }
    }

    fun addItem(item: DanmakuItem) {
        synchronized(this) {
            pendingAddItems.add(item)
        }
    }

    fun updateItem(item: DanmakuItem) {
        synchronized(this) {
            pendingUpdateItems.add(item)
        }
    }

    /**
     * 持有一个弹幕，使其悬停在当前位置，也不会因为超时而被从屏幕移除
     * 之前持有的弹幕会被恢复正常的流程
     *
     * @param item 持有的弹幕，如果为空，则不持有悬停任何弹幕
     */
    fun hold(item: DanmakuItem?) {
        if (isPaused && item != holdingItem) {
            danmakuContext.config.updateRender()
        }
        if (item == null || (item != holdingItem && holdingItem != null)) {
            holdingItem?.let {
                it.unhold()
                synchronized(this) {
                    sortedData.add(it)
                }
                currentData.data.add(it)
                currentData.endIndex++
                currentData.shouldSort = true
                shouldSort = true
            }
            holdingItem = null
        }
        if (item == null) return
        synchronized(this) {
            sortedData.remove(item)
        }
        shouldSort = true
        currentData.data.remove(item)
        currentData.endIndex--
        currentData.shouldSort = true
        item.hold()
        holdingItem = item
    }

    private fun sort() {
        if (shouldSort) {
            synchronized(this) {
                sortedData.sortWith(comparator)
            }
            shouldSort = false
        }
        if (currentData.shouldSort) {
            synchronized(this) {
                currentData.data.sortWith(comparator)
            }
            currentData.shouldSort = false
        }
    }

    companion object {
        const val PRE_ENTRY_ENTITY_TIME_MS = 100L

        /** 直播模式下累积超过这么多条才清理一次，避免每帧都截断列表。 */
        const val MAX_PASSED_ITEMS = 500
    }

    override fun onDataAdded(additionalItems: List<DanmakuItem>) {
        addItems(additionalItems)
    }

    override fun onDataRemoved(removalItems: List<DanmakuItem>) {
    }
}

internal class DanmakuItemComparator : Comparator<DanmakuItem> {
    override fun compare(
        o1: DanmakuItem,
        o2: DanmakuItem,
    ): Int = o1.compareTo(o2)
}

private class Danmakus(
    val data: MutableList<DanmakuItem>,
    val startTimeMills: Long,
    val endTimeMills: Long,
    var startIndex: Int,
    var endIndex: Int,
    var shouldSort: Boolean = false,
)
