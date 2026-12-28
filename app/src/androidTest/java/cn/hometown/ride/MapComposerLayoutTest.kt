package cn.hometown.ride

import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapComposerLayoutTest : MapUiHarness() {
    @Test fun mapComposerNarrowLargeFontNoteAndReturnDraft() {
        assumeTrue(shell("getprop ro.kernel.qemu")=="1")
        startApp();Thread.sleep(1000)
        if(roots().flatMap(::nodes).none {it.text?.toString()=="欢迎回来"})logout()
        login("13800000001",configure=true)
        val font=shell("settings get system font_scale")
        val size=shell("wm size").lineSequence().firstOrNull {it.startsWith("Override size:")}?.substringAfter(": ")
        val density=shell("wm density").lineSequence().firstOrNull {it.startsWith("Override density:")}?.substringAfter(": ")
        try {
            shell("wm size 900x1800");shell("wm density 400");shell("settings put system font_scale 1.5");Thread.sleep(1200)
            nav("找车");find("先看车主计划");screenshot("10-narrow-map-home")
            place("上车地点","LayoutVillage");place("下车地点","LayoutSchool")
            note("字".repeat(100));find("80/80",scroll=true)
            val rect=Rect().also {find("发布需求 · 找车").getBoundsInScreen(it)}
            check(rect.left>=0 && rect.right<=900 && rect.bottom<=1800);screenshot("11-note-limit-large-font")
            note("行李\n".repeat(30));find("80/80",scroll=true)
            nav("行程");click("需求");click("多趟出行");click("第一趟带行李",partial=true)
            click("填写回程");find("由",partial=true);find("BatchSchool",partial=true);find("BatchVillage",partial=true);find("选择出行时间",scroll=true)
            val button=find("发布需求 · 找车");check(!button.isEnabled || button.parent?.isEnabled==false);screenshot("12-return-new-date-required")
        } finally {
            shell("settings put system font_scale $font");shell(if(size==null)"wm size reset" else "wm size $size");shell(if(density==null)"wm density reset" else "wm density $density")
        }
        status("360dp, 1.5x font, 80-character note, bounded field and return date reset verified")
    }
}
