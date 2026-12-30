package cn.hometown.ride
import cn.hometown.ride.ui.agreementHistoryText
import org.junit.Assert.*
import org.junit.Test
class AgreementHistoryTextTest {
    @Test fun internalSeedMarkersNeverShowRawEnglish() {
        assertNull(agreementHistoryText("seed_order_contact:v1"))
        assertNull(agreementHistoryText("seed_order_contact:cloud_v1"))
        assertNull(agreementHistoryText("seed_discovery:v1"))
        assertNull(agreementHistoryText("other_fixture_flag:v2"))
        assertNull(agreementHistoryText("   "))
    }
    @Test fun historyUsesEverydayWordingAndLegacyLabels() {
        assertEquals("车主接单", agreementHistoryText("车主接单"))
        assertEquals("车主转移订单给新车主", agreementHistoryText("车主转移订单给新车主"))
        assertEquals("车主取消订单", agreementHistoryText("车主取消订单"))
        assertEquals("乘客取消订单", agreementHistoryText("乘客取消订单"))
        assertEquals("本次乘车已完成", agreementHistoryText("本次乘车已完成"))
        assertEquals("车主接单", agreementHistoryText("确认乘车，计入座位"))
        assertEquals("取消订单", agreementHistoryText("取消乘车约定"))
        assertEquals("车主取消订单", agreementHistoryText("车主取消行程"))
        assertEquals("乘客取消订单", agreementHistoryText("乘客取消本次需求"))
        assertEquals("乘客取消订单", agreementHistoryText("乘客删除出行需求"))
        assertEquals("车主转移订单给新车主", agreementHistoryText("接替车主，原行程 3，新行程 8"))
        assertEquals("【车主甲】接单", agreementHistoryText("【车主甲】接单"))
        assertEquals("【车主甲】转移订单给【车主乙】", agreementHistoryText("【车主甲】转移订单给【车主乙】"))
    }
}
