package cn.hometown.ride
import cn.hometown.ride.ui.agreementHistoryText
import org.junit.Assert.*
import org.junit.Test
class AgreementHistoryTextTest {
    @Test fun internalSeedMarkersNeverShowRawEnglish() {
        assertEquals("演示订单已创建", agreementHistoryText("seed_order_contact:v1"))
        assertEquals("演示订单已创建", agreementHistoryText("seed_order_contact:cloud_v1"))
        assertNull(agreementHistoryText("seed_discovery:v1"))
        assertNull(agreementHistoryText("other_fixture_flag:v2"))
        assertNull(agreementHistoryText("   "))
    }
    @Test fun normalChineseHistoryStaysUnchanged() {
        assertEquals("本次乘车已完成", agreementHistoryText("本次乘车已完成"))
        assertEquals("乘客确认约定", agreementHistoryText("乘客确认约定"))
        assertEquals("订单已取消", agreementHistoryText("订单已取消"))
    }
}
