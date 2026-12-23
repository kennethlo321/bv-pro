package dev.frost819.newbv.biliapi.websocket

import dev.frost819.newbv.biliapi.http.entity.live.DanmakuEvent
import dev.frost819.newbv.biliapi.http.entity.live.LiveEvent
import dev.frost819.newbv.biliapi.http.entity.live.OnlineRankCountEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 直播弹幕数据包解析。 */
class LiveDataWebSocketTest {
    private fun parse(vararg json: String): List<LiveEvent> =
        LiveDataWebSocket.handlePacketBytes(
            json
                .map { LiveDataWebSocket.buildPacket(op = 5, body = it.toByteArray()) }
                .reduce { all, next -> all + next },
        )

    private fun danmaku(
        cmd: String,
        text: String,
    ) = """{"cmd":"$cmd","info":[[0,5,25,255,1],"$text",[7,"user"],[]]}"""

    @Test
    fun `danmaku keeps its text sender mode and colour`() {
        val event = parse(danmaku("DANMU_MSG", "hello")).single() as DanmakuEvent
        assertEquals("hello", event.content)
        assertEquals(7L, event.mid)
        assertEquals(5, event.mode)
        assertEquals(255, event.color)
    }

    @Test
    fun `danmaku command with a suffix is still recognised`() {
        assertEquals("hi", (parse(danmaku("DANMU_MSG:4:0:2:2:2:0", "hi")).single() as DanmakuEvent).content)
    }

    @Test
    fun `commands that are not used are skipped and the rest of the frame still counts`() {
        val events =
            parse(
                """{"cmd":"INTERACT_WORD_V2","data":{"pb":"x"}}""",
                """{"cmd":"SEND_GIFT_V2","data":{}}""",
                """{"cmd":"ONLINE_RANK_COUNT","data":{"count":42}}""",
                danmaku("DANMU_MSG", "last"),
            )
        assertEquals(2, events.size)
        assertEquals(42, (events[0] as OnlineRankCountEvent).count)
        assertEquals("last", (events[1] as DanmakuEvent).content)
    }

    @Test
    fun `a heartbeat reply and broken data produce nothing`() {
        assertTrue(LiveDataWebSocket.handlePacketBytes(LiveDataWebSocket.buildPacket(op = 3, body = byteArrayOf(0, 0, 0, 1))).isEmpty())
        assertTrue(parse("not json DANMU_MSG").isEmpty())
        assertTrue(LiveDataWebSocket.handlePacketBytes(byteArrayOf(1, 2, 3)).isEmpty())
    }
}
