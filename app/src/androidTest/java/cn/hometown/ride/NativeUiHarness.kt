package cn.hometown.ride

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cn.hometown.ride.ui.DebugServerBridge
import org.junit.Test
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

/** Platform actions used by isolated native UI acceptance. */
open class NativeUiHarness {
    protected val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    protected val automation get() = instrumentation.uiAutomation
    protected val packageName get() = instrumentation.targetContext.packageName
    protected val arguments get() = InstrumentationRegistry.getArguments()
    protected val backendUrl get() = arguments.getString("backendUrl", "http://127.0.0.1:18001/")
    protected var assertionToken: String? = null

    protected fun request(path: String, token: String? = null, body: JSONObject? = null): String {
        val connection = URL(backendUrl + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            check(connection.responseCode in 200..299) { "Assertion API failed: $path (${connection.responseCode})" }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally { connection.disconnect() }
    }

    protected fun token(): String = assertionToken ?: JSONObject(request("auth/login", body = JSONObject()
        .put("phone", "13800000001").put("password", "hometown123"))).getString("token").also { assertionToken = it }

    protected fun seats(vararg expected: Pair<Int, Int>) {
        val trips = JSONArray(request("trips", token()))
        val actual = (0 until trips.length()).map { trips.getJSONObject(it) }.associate { it.getInt("id") to it.getInt("reserved") }
        check(expected.all { actual[it.first] == it.second }) { "Seat ledger mismatch: $actual" }
        status("Server seat ledger verified: ${expected.toMap()}")
    }

    protected fun nodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> = buildList {
        add(root)
        for (index in 0 until root.childCount) root.getChild(index)?.let { addAll(nodes(it)) }
    }

    protected fun roots(): List<AccessibilityNodeInfo> {
        if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
        val info = automation.serviceInfo
        val windowFlag = android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        if (info.flags and windowFlag == 0) {
            info.flags = info.flags or windowFlag
            automation.serviceInfo = info
        }
        return listOfNotNull(automation.rootInActiveWindow).filter { it.packageName?.toString() == packageName }
            .ifEmpty { automation.windows.mapNotNull { it.root }.filter { it.packageName?.toString() == packageName } }
    }

    protected fun find(text: String, partial: Boolean = false, scroll: Boolean = false): AccessibilityNodeInfo {
        val deadline = System.currentTimeMillis() + 30000
        var attempt = 0
        while (System.currentTimeMillis() < deadline) {
            val roots = roots()
            for (root in roots) {
                nodes(root).firstOrNull {
                    it.isVisibleToUser && if (partial) it.text?.toString()?.contains(text) == true else it.text?.toString() == text
                }?.let { return it }
            }
            if (scroll && attempt < 8) {
                val candidates = roots.flatMap(::nodes).filter { it.isScrollable && !it.isEditable }
                val scrollable = candidates.filter {n->n.actionList.any {it.id==AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN.id}}.ifEmpty {candidates}
                scrollable.lastOrNull()?.performAction(if (attempt < 4) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
            }
            Thread.sleep(300)
            attempt++
        }
        screenshot("failure")
        error("Visible control not found: $text")
    }

    protected fun click(text: String, partial: Boolean = false, scroll: Boolean = true) {
        val deadline = System.currentTimeMillis() + 15000
        while (System.currentTimeMillis() < deadline) {
            var node = find(text, partial, scroll)
            while (!node.isClickable && node.parent != null) node = node.parent
            if (node.isClickable && node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                Thread.sleep(300)
                return
            }
            Thread.sleep(250)
        }
        screenshot("failure")
        error("Click failed: $text")
    }

    protected fun fill(label: String, value: String) {
        val deadline = System.currentTimeMillis() + 30000
        var attempt = 0
        while (System.currentTimeMillis() < deadline) {
            val all = roots().flatMap(::nodes)
            val field = all.filter { it.isVisibleToUser && (it.text?.toString() == label || it.contentDescription?.toString() == label) }.firstNotNullOfOrNull { match ->
                var node = match
                while (!node.isEditable && node.parent != null) node = node.parent
                node.takeIf { it.isEditable }
            }
            if (field != null && field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
            })) { Thread.sleep(150); return }
            if (attempt < 8) all.lastOrNull { it.isScrollable }?.performAction(if (attempt < 4) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
            Thread.sleep(300); attempt++
        }
        screenshot("failure-field")
        error("Editable field not found: $label")
    }

    protected fun screenshot(name: String) {
        check(roots().isNotEmpty()) { "Acceptance app is not visible; screenshot skipped" }
        Thread.sleep(200)
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png")
        val bitmap = checkNotNull(automation.takeScreenshot())
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    protected fun status(message: String) {
        instrumentation.sendStatus(0, Bundle().apply { putString("stream", "\n$message\n") })
    }

    protected fun onLoginPage() = roots().flatMap(::nodes).any {it.isVisibleToUser && it.contentDescription?.toString()=="登录身份"}
    protected fun loginRoleFor(phone: String) = if (phone == "13800000009") "管理员" else "乘客/车主"
    protected fun waitForLoginPage() {
        val deadline = System.currentTimeMillis() + 30000
        while (!onLoginPage() && System.currentTimeMillis() < deadline) Thread.sleep(250)
        check(onLoginPage()) {"Login screen not ready"}
    }

    protected fun configureBackend(url: String) {
        val target = url.trim().trimEnd('/')
        val deadline = System.currentTimeMillis() + 20000
        while (DebugServerBridge.change == null && System.currentTimeMillis() < deadline) Thread.sleep(100)
        instrumentation.runOnMainSync { DebugServerBridge.change?.invoke(url) }
        while (System.currentTimeMillis() < deadline && DebugServerBridge.current?.invoke()?.trimEnd('/') != target) Thread.sleep(100)
        check(DebugServerBridge.current?.invoke()?.trimEnd('/') == target) {"Test backend override unavailable"}
        Thread.sleep(200)
    }

    protected fun login(phone: String, configure: Boolean = false) {
        waitForLoginPage()
        if (configure) configureBackend(backendUrl)
        click(loginRoleFor(phone), scroll = false)
        fill("手机号", phone)
        fill("密码（至少 8 位）", "hometown123")
        click("登录")
        // A freshly restored test account may show the map privacy prompt on
        // keyed physical builds. Decline it; this journey does not need maps.
        val ready = System.currentTimeMillis() + 15000
        while (System.currentTimeMillis() < ready) {
            val current=roots().flatMap(::nodes)
            if(current.any {it.isVisibleToUser && it.text?.toString()=="暂不开启"}) {
                click("暂不开启",scroll=false)
                break
            }
            if(current.any {it.contentDescription?.toString()?.startsWith("导航：")==true}) {
                Thread.sleep(400)
                if(roots().flatMap(::nodes).any {it.isVisibleToUser && it.text?.toString()=="暂不开启"})click("暂不开启",scroll=false)
                break
            }
            Thread.sleep(150)
        }
        find(if (phone == "13800000009") "社区留言" else if (phone in listOf("13800000002", "13800000003", "13900000111")) "找乘客" else "查看车主",scroll=true)
        status("UI login passed: $phone")
    }

    protected fun back() {
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("input keyevent 4")).use { it.readBytes() }
        Thread.sleep(800)
    }
    protected fun rootPage() {
        repeat(6) { attempt ->
            val all = roots().flatMap(::nodes)

            if (all.any { n -> n.contentDescription?.toString()?.contains("导航：") == true }) return
            var arrow = all.firstOrNull { it.contentDescription?.toString() in listOf("返回", "返回上一页") }
            if (arrow != null) {
                while (!arrow!!.isClickable && arrow!!.parent != null) arrow = arrow!!.parent
                arrow!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                Thread.sleep(1000)
            } else {
                Thread.sleep(1000)
            }
        }
        status("Active packages: " + automation.windows.mapNotNull { it.root?.packageName }.joinToString())
        error("Root navigation did not return")
    }
    protected fun nav(label: String) {
        rootPage()
        val node = roots().flatMap(::nodes).first { it.contentDescription?.toString()?.contains("导航：$label") == true }
        val bounds = Rect().also { node.getBoundsInScreen(it) }
        check(bounds.width() > 0 && bounds.height() > 0)
        // Material's selected navigation item may omit ACTION_CLICK. Tap its observed bounds.
        val time = android.os.SystemClock.uptimeMillis()
        val down = android.view.MotionEvent.obtain(time, time, android.view.MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY(), 0)
        val up = android.view.MotionEvent.obtain(time, time + 70, android.view.MotionEvent.ACTION_UP, bounds.exactCenterX(), bounds.exactCenterY(), 0)
        try { check(automation.injectInputEvent(down, true)); check(automation.injectInputEvent(up, true)) }
        finally { down.recycle(); up.recycle() }
        Thread.sleep(400)
    }
    protected fun logout(admin: Boolean = false) {
        nav(if (admin) "管理" else "我的")
        click("账号")
        click("退出登录")
        click("确认", scroll = false)
        waitForLoginPage()
        assertionToken = null
    }
    protected fun consent() {
        val label = find("车主接受后，我就确定乘坐；申请尚未确认时不占座。", scroll = true)
        val bounds = Rect().also { label.getBoundsInScreen(it) }
        val checkbox = roots().flatMap(::nodes).filter { it.isCheckable && it.isVisibleToUser }.minByOrNull {
            val r = Rect().also { rect -> it.getBoundsInScreen(rect) }; kotlin.math.abs(r.centerY() - bounds.centerY())
        }
        check(checkNotNull(checkbox).performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

}
