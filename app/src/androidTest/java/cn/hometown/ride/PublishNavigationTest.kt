package cn.hometown.ride

import org.json.JSONArray
import org.junit.Test

/** Run only against the isolated emulator/backend created by Test-RideFlow.ps1. */
class PublishNavigationTest : MapUiHarness() {
    private fun choosePlace(label: String, query: String, result: String) {
        var target = roots().flatMap(::nodes).first { it.isVisibleToUser && it.contentDescription?.toString() == label }
        while (!target.isClickable && target.parent != null) target = target.parent
        check(target.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
        Thread.sleep(400)
        val field = roots().flatMap(::nodes).first { it.isVisibleToUser && it.isEditable }
        check(field.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT,
            android.os.Bundle().apply {
                putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, query)
            }))
        click(result, scroll = false)
    }

    @Test fun publishThenReturnHomeAndPublishAgain() {
        startApp()
        login("13800000001", configure = true)
        val before = JSONArray(request("demands?mine=true", token())).length()
        repeat(2) { index ->
            choosePlace("上车地点", "餐厅", "榕树下餐厅（中心店）")
            choosePlace("下车地点", "小区", "云溪花园东门")
            find("什么时候出发？")
            click(if (index == 0) "明天" else "后天", scroll = false)
            click("确定本趟时间", scroll = true)
            click("发布需求找车", scroll = true)
            find("我的出行")
            check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.contentDescription?.toString()?.startsWith("导航：")==true})
            // Publishing opens a child results page, not a second bottom-tab root.
            back()
            find("想要去哪儿？")
            check(JSONArray(request("demands?mine=true", token())).length() == before + index + 1)
            nav("找车")
            find("想要去哪儿？")
            find("选择出行时间")
            // Switching away once used to associate my-demands with home's saved stack.
            listOf("行程", "消息", "我的").forEach { tab ->
                nav(tab)
                nav("找车")
                find("想要去哪儿？")
            }
        }
        screenshot("publish-navigation-home")
        status("Two publications succeeded; home returned to an empty composer after publication and after all other tabs")
    }
}
