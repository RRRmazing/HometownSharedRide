package cn.hometown.ride

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.Notice
import cn.hometown.ride.ui.NoticeCard
import cn.hometown.ride.ui.RideTheme
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

/** Exercise the release frame and interrupted settling, rather than only final state. */
class NoticeMotionTest {
    @get:Rule val compose=createComposeRule()
    @Test fun releaseAndReverseContinueFromTheFingerPosition() {
        var deleted=false
        compose.setContent {RideTheme {Box(Modifier.padding(20.dp)) {
            NoticeCard(Notice(991,"明天出发前电话联系，行李放后备箱就好。",false,"2026-12-29T10:00:00"),false) {deleted=true}
        }}}
        val card=compose.onNodeWithTag("notice-991")
        val start=card.fetchSemanticsNode().positionInRoot.x
        compose.mainClock.autoAdvance=false
        val travel=with(compose.density) {55.dp.toPx()}
        card.performTouchInput {down(center);moveBy(Offset(-travel,0f));advanceEventTime(60);moveBy(Offset(-travel*.15f,0f))}
        compose.mainClock.advanceTimeByFrame()
        val held=card.fetchSemanticsNode().positionInRoot.x
        check(held<start-travel*.3f)
        card.performTouchInput {up()}
        compose.mainClock.advanceTimeByFrame()
        val released=card.fetchSemanticsNode().positionInRoot.x
        check(abs(released-held)<travel*.25f) {"Release jumped away from the finger: $held -> $released"}
        compose.mainClock.advanceTimeBy(240)
        val opened=card.fetchSemanticsNode().positionInRoot.x
        check(opened<held)
        // Begin closing, release, then interrupt the settle with a new drag.
        card.performTouchInput {down(center);moveBy(Offset(travel*.6f,0f));advanceEventTime(60);up()}
        compose.mainClock.advanceTimeBy(48)
        val interrupted=card.fetchSemanticsNode().positionInRoot.x
        card.performTouchInput {down(center);moveBy(Offset(-travel*.2f,0f))}
        compose.mainClock.advanceTimeByFrame()
        val resumed=card.fetchSemanticsNode().positionInRoot.x
        check(abs(resumed-interrupted)<travel*.4f) {"New drag reset the current animation offset"}
        card.performTouchInput {up()}
        compose.mainClock.advanceTimeBy(240)
        check(!deleted) {"Swiping must never delete a message"}
        compose.mainClock.autoAdvance=true
    }
}
