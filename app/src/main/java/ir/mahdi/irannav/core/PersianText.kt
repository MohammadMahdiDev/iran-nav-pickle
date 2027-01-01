package ir.mahdi.irannav.core

/**
 * نرمال‌سازی متن برای جستجوی آفلاین — باید دقیقاً با `normalize` در tools/build_search.py یکی باشد.
 * ي/ى/ئ→ی، ك→ک، ة/ۀ→ه، أ/إ/آ/ٱ→ا، ؤ→و، حذف اعراب و کشیده، ZWNJ→فاصله، ارقام فارسی/عربی→لاتین.
 */
object PersianText {
    private val MAP: Map<Char, String> = buildMap {
        put('ي', "ی"); put('ى', "ی"); put('ئ', "ی"); put('ك', "ک"); put('ة', "ه"); put('ۀ', "ه")
        put('أ', "ا"); put('إ', "ا"); put('آ', "ا"); put('ٱ', "ا"); put('ؤ', "و")
        put('،', " "); put('؛', " "); put('؟', " "); put('«', " "); put('»', " ")
        put('\u200c', " "); put('\u200d', ""); put('\u200f', ""); put('\u200e', ""); put('ـ', "")
        for (i in 0..9) { put((0x06F0 + i).toChar(), i.toString()); put((0x0660 + i).toChar(), i.toString()) }
    }

    private fun isDiacritic(c: Char) = c.code in 0x064B..0x065F || c.code == 0x0670 || c.code == 0x0640

    fun normalize(input: String): String {
        val sb = StringBuilder(input.length)
        for (raw in input.lowercase()) {
            if (isDiacritic(raw)) continue
            val mapped = MAP[raw] ?: raw.toString()
            for (ch in mapped) {
                if (ch.isLetterOrDigit() || (ch.code > 0x7F && !ch.isWhitespace())) sb.append(ch) else sb.append(' ')
            }
        }
        return sb.toString().split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** عبارت MATCH برای FTS4: هر کلمه با پیشوند (`word*`)؛ null اگر چیزی برای جستجو نماند. */
    fun ftsQuery(input: String): String? {
        val toks = normalize(input).split(' ').filter { it.isNotEmpty() }.take(6)
        if (toks.isEmpty()) return null
        return toks.joinToString(" ") { "$it*" }
    }
}
