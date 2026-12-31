package cn.hometown.ride.data

import java.nio.charset.Charset
import java.text.Collator
import java.util.Locale

private val gbk: Charset = Charset.forName("GBK")

// GBK section-position boundaries for pinyin initials A B C D E F G H J K L M
// N O P Q R S T W X Y Z. Characters below the first boundary start with A.
private val pinyinBounds = intArrayOf(
    1601, 1637, 1833, 2078, 2274, 2302, 2433, 2594, 2787, 3106, 3212, 3472,
    3635, 3642, 3722, 3730, 3858, 4027, 4390, 4558, 4684, 4925, 5249
)
private const val pinyinInitials = "ABCDEFGHJKLMNOPQRSTWXYZ"

// Fallback for rare CJK characters outside GBK; Collator uses zh_CN pinyin order.
private val collatorBounds = listOf(
    "阿", "八", "擦", "搭", "蛾", "发", "噶", "哈", "击", "喀", "垃", "妈",
    "拿", "哦", "啪", "期", "然", "撒", "塌", "挖", "昔", "压", "匝"
)

/** Alphabet initial of a nickname's first character; '#' marks digits, symbols and other specials. */
fun nameInitialLetter(name: String): Char {
    val ch = name.trim().firstOrNull() ?: return '#'
    if (ch in 'A'..'Z' || ch in 'a'..'z') return ch.uppercaseChar()
    if (ch.code !in 0x4E00..0x9FFF) return '#'
    val bytes = ch.toString().toByteArray(gbk)
    if (bytes.size == 2) {
        val area = (bytes[0].toInt() and 0xff) - 160
        val pos = (bytes[1].toInt() and 0xff) - 160
        if (area in 16..55 && pos in 1..94) {
            val section = area * 100 + pos
            var index = -1
            for (i in pinyinBounds.indices) {
                if (section >= pinyinBounds[i]) index = i else break
            }
            return if (index >= 0) pinyinInitials[index] else 'A'
        }
    }
    if (ch.code in 0x3400..0x4DBF || ch.code in 0x20000..0x2FFFF) {
        val collator = Collator.getInstance(Locale.CHINA)
        var index = 0
        for (i in collatorBounds.indices) {
            if (collator.compare(ch.toString(), collatorBounds[i]) >= 0) index = i else break
        }
        return pinyinInitials[index]
    }
    return '#'
}

private fun initialRank(name: String): Int {
    val letter = nameInitialLetter(name)
    return if (letter == '#') pinyinInitials.length else pinyinInitials.indexOf(letter).coerceAtLeast(0)
}

/** Alphabetical by nickname's initial letter; specials last; newer accounts first within a letter. */
fun sortMembers(members: List<User>): List<User> =
    members.sortedWith(compareBy<User> { initialRank(it.name) }.thenByDescending { it.id })

fun memberMatchesQuery(member: User, query: String): Boolean {
    val keyword = query.trim()
    return keyword.isEmpty() || member.name.contains(keyword, ignoreCase = true)
}

/** Drivers shown in member management; administrators and plain passengers are excluded. */
fun memberManagementDrivers(users: List<User>): List<User> =
    sortMembers(users.filter { it.role == "driver" && !it.isAdmin })

fun pendingDriverApplications(users: List<User>): List<User> =
    users.filter { it.role == "passenger" && it.driver_status == "pending" }.sortedByDescending { it.id }
