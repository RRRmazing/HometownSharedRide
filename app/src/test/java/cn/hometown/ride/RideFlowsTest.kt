package cn.hometown.ride

import cn.hometown.ride.data.*
import cn.hometown.ride.ui.*
import org.junit.Assert.*
import org.junit.Test

class RideFlowsTest {
    private val demand=Demand().copy(id=11,owner_id=1,status="open",pickup="村口东门",dropoff="学校南门")
    private val quote=Interest(id=7,driver_id=3,occurrence_id=11,status="open",source="driver_interest",total_price_cents=15000)
    private val order=Agreement().copy(id=20,trip_id=2,driver_id=3,passenger_id=1,occurrence_id=11,status="pending",source="driver_offer",total_price_cents=15000)
    private val driver=RideState(user=User(id=3,role="driver",driver_status="approved"),demands=listOf(demand))
    private val chat=Conversation(id=1,other_id=1,occurrence_id=11,interest_id=7)
    @Test fun sendingAnIntentMovesOnlyThisDriversDemandOutOfFinding() {
        val sent=driver.copy(interests=listOf(quote))
        assertTrue(findingPassengerDemands(sent).isEmpty())
        assertEquals(1,sentIntentEntries(sent).size)
        assertEquals("我的意向",conversationKind(chat,sent))
        assertEquals(1,findingPassengerDemands(driver.copy(interests=listOf(quote.copy(driver_id=4)))).size)
        assertEquals(1,findingPassengerDemands(driver).size)
    }
    @Test fun confirmationMovesQuoteToActiveOrderAndCancellationRestoresFinding() {
        val confirmed=driver.copy(interests=listOf(quote.copy(status="matched")),agreements=listOf(order.copy(status="confirmed")))
        assertTrue(sentIntentEntries(confirmed).isEmpty())
        assertTrue(findingPassengerDemands(confirmed).isEmpty())
        assertEquals("有效订单",conversationKind(chat,confirmed))
        val cancelled=driver.copy(agreements=listOf(order.copy(status="cancelled")))
        assertEquals(1,findingPassengerDemands(cancelled).size)
        assertNotEquals("有效订单",conversationKind(chat,cancelled))
        assertEquals("历史对话",conversationKind(chat,cancelled))
    }
    @Test fun pendingOfferReplacesRawQuoteInsteadOfDuplicatingIt() {
        val state=driver.copy(interests=listOf(quote),agreements=listOf(order))
        val entries=sentIntentEntries(state)
        assertEquals(1,entries.size)
        assertEquals(order,entries.single().agreement)
        assertEquals("offer/20",entries.single().route)
        assertEquals("我的意向",conversationKind(chat,state))
    }
    @Test fun invitationsAndQuotesHaveOppositeRoleSpecificKinds() {
        val inquiry=quote.copy(source="passenger_inquiry",total_price_cents=null)
        assertEquals("乘客意向",conversationKind(chat,driver.copy(interests=listOf(inquiry))))
        val passenger=RideState(user=User(id=1),interests=listOf(inquiry))
        assertEquals("我的邀请",conversationKind(chat.copy(other_id=3),passenger))
        assertEquals("车主意向",conversationKind(chat.copy(other_id=3),passenger.copy(interests=listOf(quote))))
        assertEquals("有效订单",conversationKind(chat.copy(other_id=3),passenger.copy(interests=listOf(quote),agreements=listOf(order.copy(status="confirmed")))))
    }
    @Test fun incomingPassengerRequestMovesToMyIntentsOnlyAfterQuotation() {
        val incoming=driver.copy(agreements=listOf(order.copy(source="app",total_price_cents=null)))
        assertEquals("乘客意向",conversationKind(chat,incoming))
        assertTrue(sentIntentEntries(incoming).isEmpty())
        assertTrue(findingPassengerDemands(incoming).isEmpty())
        val replied=incoming.copy(agreements=listOf(order))
        assertEquals("我的意向",conversationKind(chat,replied))
        assertEquals(1,sentIntentEntries(replied).size)
    }
    @Test fun handoverLeavesOldDialogueHistoricalAndNewDialogueActive() {
        val passenger=RideState(user=User(id=1),agreements=listOf(order.copy(driver_id=4,status="confirmed")))
        assertEquals("历史对话",conversationKind(chat.copy(other_id=3),passenger))
        assertEquals("有效订单",conversationKind(chat.copy(other_id=4),passenger))
    }
    @Test fun completedOrdersStayOutOfNegotiationAndKeepHistoricalKind() {
        val state=driver.copy(interests=listOf(quote),agreements=listOf(order.copy(status="completed")))
        assertTrue(sentIntentEntries(state).isEmpty())
        assertEquals("历史订单",conversationKind(chat,state))
    }
    @Test fun typeFiltersAreDifferentForEachRoleAndNamesAreBracketedOnce() {
        assertEquals(listOf("全部","指定行程","有效订单","乘客意向","我的意向","熟人认证"),conversationKinds(true))
        assertEquals(listOf("全部","有效订单","车主意向","我的邀请"),conversationKinds(false))
        assertEquals("【小谢】",bracketedName("小谢"))
        assertEquals("【小谢】",bracketedName("【小谢】"))
    }
    @Test fun loginTabsListPassengerDriverAndAdminInOrder() {
        assertEquals(listOf("passenger_driver" to "乘客/车主","admin" to "管理员"),loginRoles())
    }
    @Test fun conversationEntryChangesLabelOnlyForThisRelationshipsOrder() {
        val passenger=RideState(user=User(id=1),agreements=listOf(order.copy(status="confirmed")))
        assertTrue(hasConversationOrder(chat.copy(other_id=3),passenger))
        assertTrue(hasConversationOrder(chat,driver.copy(agreements=passenger.agreements)))
        assertFalse(hasConversationOrder(chat.copy(other_id=4),passenger))
        assertFalse(hasConversationOrder(chat.copy(other_id=3),passenger.copy(agreements=listOf(order))))
        assertFalse(hasConversationOrder(chat.copy(other_id=3),passenger.copy(agreements=listOf(order.copy(status="cancelled")))))
    }
    @Test fun pinsPrecedeMessagesAndNewMessagesPrecedeOlderThreads() {
        val older=chat.copy(id=1,last_id=10,pinned=true)
        val newer=chat.copy(id=2,last_id=20)
        assertEquals(listOf(1,2),sortedConversations(listOf(newer,older)).map {it.id})
        assertEquals(listOf(2,1),sortedConversations(listOf(older.copy(pinned=false),newer)).map {it.id})
    }
    @Test fun tripFilterGroupsPendingAndConfirmedPassengersOnlyForOwnedTrip() {
        val trip=Trip(2,3,"车主","2027-02-01","下午","起点","终点",3,0,3,"open","","")
        val state=driver.copy(myTrips=listOf(trip),agreements=listOf(order,order.copy(id=21,passenger_id=2,occurrence_id=12,status="confirmed")))
        assertEquals(2,conversationTripId(chat,state))
        assertEquals(2,conversationTripId(chat.copy(id=2,other_id=2,occurrence_id=12),state))
        assertNull(conversationTripId(chat.copy(other_id=4),state))
        assertNull(conversationTripId(chat.copy(trip_id=99),state))
    }
}
