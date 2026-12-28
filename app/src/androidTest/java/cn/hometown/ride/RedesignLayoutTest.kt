package cn.hometown.ride

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs after the role journey against the same dedicated emulator and database. */
@org.junit.Ignore("Historical 1.2 UI; replaced by MapComposerLayoutTest for the current navigation")
@RunWith(AndroidJUnit4::class)
class RedesignLayoutTest : NativeUiHarness() {
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).bufferedReader().use { it.readText().trim() }
    private fun imeShown(): Boolean = shell("dumpsys input_method").contains("mInputShown=true")

    @Test fun narrowScreenLargeTextKeyboardAndIcon() {
        assumeTrue("Only the dedicated emulator may change display settings", shell("getprop ro.kernel.qemu") == "1")
        shell("am start -W -n $packageName/cn.hometown.ride.MainActivity")
        if (roots().flatMap(::nodes).none { it.text?.toString() == "欢迎回来" }) {
            val admin = roots().flatMap(::nodes).any { it.contentDescription?.toString()?.contains("导航：管理") == true }
            logout(admin)
        }
        login("13800000001", configure = true)
        val oldFont = shell("settings get system font_scale")
        val oldSize = shell("wm size").lineSequence().firstOrNull { it.startsWith("Override size:") }?.substringAfter(": ")
        val oldDensity = shell("wm density").lineSequence().firstOrNull { it.startsWith("Override density:") }?.substringAfter(": ")
        val oldShowIme = shell("settings get secure show_ime_with_hard_keyboard")
        try {
            shell("wm size 900x1800")
            shell("wm density 400")
            shell("settings put system font_scale 1.5")
            // The headless emulator normally suppresses the soft keyboard; force it so the keyboard-occlusion check is real.
            shell("settings put secure show_ime_with_hard_keyboard 1")
            Thread.sleep(1500)
            find("这次，去哪里？")
            screenshot("17-narrow-large-home")
            val homeHeaderTop = Rect().also { find("家乡顺风车").getBoundsInScreen(it) }.top
            nav("行程")
            val journeyHeaderTop = Rect().also { find("我的出行").getBoundsInScreen(it) }.top
            check(kotlin.math.abs(homeHeaderTop - journeyHeaderTop) <= 2) { "Home header top ($homeHeaderTop) must match 行程 header top ($journeyHeaderTop)" }
            nav("找车"); find("这次，去哪里？")
            click("查看候选行程")
            find("候选行程")
            screenshot("18-narrow-large-results")
            click("下午 14:00—16:00")
            find("这趟顺风车")
            val action = find("申请同行")
            val bounds = Rect().also { action.getBoundsInScreen(it) }
            check(bounds.left >= 0 && bounds.right <= 900 && bounds.top >= 0 && bounds.bottom <= 1800) { "Primary action is clipped: $bounds" }
            screenshot("19-narrow-large-detail")
            // Verify the phone's normal Back key, in addition to the toolbar arrows.
            back(); find("候选行程")
            // Returning to the home page keeps its previous scroll position, so the headline may be above the viewport.
            back(); find("这次，去哪里？", scroll = true)
            click("发布乘车需求")
            fill("上车地点", "LayoutTown")
            fill("下车地点", "LayoutCity")
            click("上车地点")
            val imeDeadline = System.currentTimeMillis() + 5000
            while (!imeShown() && System.currentTimeMillis() < imeDeadline) Thread.sleep(200)
            check(imeShown()) { "Software keyboard did not open for the publish field" }
            Thread.sleep(300)
            screenshot("20-narrow-keyboard")
            back()
            find("路线与时间")
            click("下一步")
            find("往返安排", scroll = true)
            screenshot("21-narrow-publish")
            rootPage()
            nav("行程"); click("需求"); click("定期往返日历")
            find("定期往返")
            screenshot("22-narrow-calendar")
            val icon = instrumentation.targetContext.packageManager.getApplicationIcon(packageName)
            check(icon is AdaptiveIconDrawable) { "Launcher icon must be adaptive" }
            if (android.os.Build.VERSION.SDK_INT >= 33) checkNotNull(icon.monochrome)
            val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
            icon.setBounds(0, 0, 192, 192)
            icon.draw(Canvas(bitmap))
            File(instrumentation.targetContext.getExternalFilesDir(null), "23-adaptive-icon.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            status("360dp width, 1.5x font, keyboard, system Back and adaptive/monochrome icon verified")
        } finally {
            shell("wm size ${oldSize ?: "reset"}")
            shell("wm density ${oldDensity ?: "reset"}")
            shell("settings put system font_scale ${oldFont.ifBlank { "1.0" }}")
            shell("settings put secure show_ime_with_hard_keyboard ${oldShowIme.ifBlank { "0" }}")
        }
    }
}
