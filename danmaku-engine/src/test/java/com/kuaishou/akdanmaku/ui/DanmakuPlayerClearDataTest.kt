package com.kuaishou.akdanmaku.ui

import android.graphics.Color
import com.google.common.truth.Truth.assertThat
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.render.SimpleRenderer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [DanmakuPlayer.clearData] 的 Robolectric 测试。
 *
 * 验证切视频场景下旧弹幕数据的完整清理：实体移除、id 去重集合复位。
 * 注意 [DanmakuPlayer.updateData] 是增量追加语义，这是 clearData 存在的原因。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DanmakuPlayerClearDataTest {
    /** 构造一条滚动弹幕数据。 */
    private fun item(
        id: Long,
        positionMs: Long,
    ) = DanmakuItemData(
        danmakuId = id,
        position = positionMs,
        content = "danmaku-$id",
        mode = DanmakuItemData.DANMAKU_MODE_ROLLING,
        textSize = 25,
        textColor = Color.WHITE,
    )

    @Test
    fun `clearData removes entities and allows re-adding same danmakuId`() {
        val player = DanmakuPlayer(SimpleRenderer())
        player.updateData(listOf(item(1, 1_000)))
        // preAct 驱动 DataSystem：处理待加入数据 → 切片 → 创建实体
        player.engine.preAct()
        assertThat(player.engine.entities.size()).isEqualTo(1)

        // 清空后实体全部移除
        player.clearData()
        player.engine.preAct()
        assertThat(player.engine.entities.size()).isEqualTo(0)

        // 同 id 弹幕可重新加入并创建实体（idSet 已随 clearData 复位）
        player.updateData(listOf(item(1, 2_000)))
        player.engine.preAct()
        assertThat(player.engine.entities.size()).isEqualTo(1)

        player.release()
    }

    @Test
    fun `clearData on fresh player keeps engine usable`() {
        val player = DanmakuPlayer(SimpleRenderer())
        player.clearData()
        player.engine.preAct()

        player.updateData(listOf(item(2, 500)))
        player.engine.preAct()
        assertThat(player.engine.entities.size()).isEqualTo(1)

        player.release()
    }

    @Test
    fun `data added right after clearData is kept`() {
        val player = DanmakuPlayer(SimpleRenderer())
        player.updateData(listOf(item(1, 500)))
        player.engine.preAct()

        // 切换视频：清空后立刻灌入新视频的弹幕，引擎线程稍后才处理
        player.clearData()
        player.updateData(listOf(item(2, 600), item(3, 700)))
        player.engine.preAct()

        assertThat(player.engine.entities.size()).isEqualTo(2)
        player.release()
    }

    @Test
    fun `screen is redrawn only while something changes`() {
        val player = DanmakuPlayer(SimpleRenderer())
        val engine = player.engine
        engine.start()

        // 没有任何弹幕：首帧之后不再需要重画，时钟由引擎自行推进
        engine.act()
        engine.act()
        assertThat(engine.needsDraw).isFalse()
        val before = engine.getCurrentTimeMs()
        Thread.sleep(30)
        engine.step()
        assertThat(engine.getCurrentTimeMs() - before).isAtLeast(20)

        // 暂停后时钟停住；设置改变时重画一次
        engine.pause()
        val pausedAt = engine.getCurrentTimeMs()
        Thread.sleep(20)
        engine.step()
        engine.act()
        assertThat(engine.getCurrentTimeMs()).isEqualTo(pausedAt)
        assertThat(engine.needsDraw).isFalse()
        player.release()
    }

    @Test
    fun `pausing and changing speed keep the time that has already passed`() {
        val player = DanmakuPlayer(SimpleRenderer())
        player.engine.start()
        Thread.sleep(40)
        player.engine.updateTimerFactor(10f)
        assertThat(player.engine.getCurrentTimeMs()).isIn(com.google.common.collect.Range.closed(30L, 250L))
        player.engine.pause()
        player.release()
    }

    @Test
    fun `live mode drops comments that have passed`() {
        val player = DanmakuPlayer(SimpleRenderer())
        val data = player.engine.getSystem(com.kuaishou.akdanmaku.ecs.system.DataSystem::class.java)!!
        player.dropsPassed = true
        player.engine.seekTo(3_600_000)
        player.updateData((1L..2_000L).map { item(it, it) } + item(9_999, 3_600_000))
        player.engine.preAct()
        assertThat(data.itemCount).isEqualTo(1)

        player.dropsPassed = false
        player.updateData((1L..2_000L).map { item(it, it) })
        player.engine.preAct()
        assertThat(data.itemCount).isEqualTo(2_001)
        player.release()
    }
}
