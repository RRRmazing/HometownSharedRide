package cn.hometown.ride
import cn.hometown.ride.ui.limitedCharacters
import org.junit.Assert.*
import org.junit.Test
class IntentLimitsTest {
 @Test fun eightyUnicodeCharactersKeepCompleteEmoji() {
  val text="你好😀".repeat(40)
  val limited=limitedCharacters(text,80)
  assertEquals(80,limited.codePointCount(0,limited.length))
  assertFalse(Character.isHighSurrogate(limited.last()))
  assertEquals("少量备注",limitedCharacters("少量备注",80))
 }
}
