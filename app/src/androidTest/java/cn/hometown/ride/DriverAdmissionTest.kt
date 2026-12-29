package cn.hometown.ride

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.hometown.ride.data.User
import cn.hometown.ride.ui.*
import org.junit.Rule
import org.junit.Test

class DriverAdmissionTest {
    @get:Rule val compose=createComposeRule()
    @Test fun entryToApplicationRequiresInformationAndAcknowledgement() {
        var submitted=false
        compose.setContent {RideTheme {DriverAdmissionPage(User(),false,{}) {_,_->submitted=true}}}
        compose.onNodeWithText("立即申请成为车主").performClick()
        compose.onNodeWithText("提交车主申请").assertIsNotEnabled()
        compose.onNodeWithText("车型、颜色、车牌部分信息").performTextInput("白色轿车 粤A尾号123")
        compose.onNodeWithText("如何向管理员出示人车关系资料").performTextInput("联系管理员当面出示车辆资料")
        compose.onNodeWithText("提交车主申请").assertIsNotEnabled()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("提交车主申请").assertIsEnabled().performClick()
        compose.runOnIdle {check(submitted)}
    }
    @Test fun pendingApplicationShowsRealProgressAndPreventsResubmission() {
        compose.setContent {RideTheme {DriverAdmissionPage(User(driver_status="pending",vehicle="白色轿车",vouch_count=1),false,{}) {_,_->error("duplicate submission")}}}
        compose.onNodeWithText("你的车主申请已提交").assertIsDisplayed()
        compose.onNodeWithText("申请审核中").assertIsNotEnabled()
        compose.onNodeWithText("认识依据与车辆资料由管理员核查").performScrollTo().assertIsDisplayed()
    }
}
