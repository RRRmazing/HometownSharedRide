package cn.hometown.ride

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.hometown.ride.data.User
import cn.hometown.ride.ui.*
import org.junit.Rule
import org.junit.Test

class DriverAdmissionTest {
    @get:Rule val compose=createComposeRule()
    @Test fun entryToApplicationRequiresNotePhotosAndAcknowledgement() {
        compose.setContent {RideTheme {DriverAdmissionPage(User(),false,{}) {_,_->error("submission needs photos")}}}
        compose.onNodeWithText("立即申请成为车主").performClick()
        compose.onNodeWithText("提交车主申请").assertIsNotEnabled()
        compose.onNodeWithText("身份证").assertIsDisplayed()
        compose.onNodeWithText("驾驶证").assertIsDisplayed()
        compose.onNodeWithText("备注").performTextInput("白色轿车 粤A尾号123，周末往返河源广州。")
        compose.onNodeWithText("提交车主申请").assertIsNotEnabled()
        compose.onNodeWithText("行驶证").assertExists()
        compose.onNodeWithText("车辆照片").assertExists()
    }
    @Test fun pendingApplicationShowsRealProgressAndPreventsResubmission() {
        compose.setContent {RideTheme {DriverAdmissionPage(User(driver_status="pending",vehicle_evidence="白色轿车，周末往返河源广州。",vouch_count=1),false,{}) {_,_->error("duplicate submission")}}}
        compose.onNodeWithText("你的车主申请已提交").assertIsDisplayed()
        compose.onNodeWithText("申请审核中").assertIsNotEnabled()
        compose.onNodeWithText("申请资料由管理员核查，准入由管理员决定").performScrollTo().assertIsDisplayed()
    }
}
