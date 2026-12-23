package dev.frost819.newbv.biliapi.http.util

import dev.frost819.newbv.biliapi.http.entity.RiskControlException
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows

class RiskControlTest {
    @Test
    fun `a voucher in place of data means risk control`() {
        assertThrows<RiskControlException> {
            throwIfRiskControlled(Json, """{"code":0,"message":"OK","data":{"v_voucher":"voucher_1"}}""")
        }
    }

    @Test
    fun `normal data and text that merely mentions the word pass`() {
        assertDoesNotThrow {
            throwIfRiskControlled(Json, """{"code":0,"data":{"result":[]}}""")
            throwIfRiskControlled(Json, """{"code":0,"data":{"result":[{"title":"v_voucher"}]}}""")
            throwIfRiskControlled(Json, """{"code":-404,"message":"v_voucher","data":null}""")
        }
    }
}
