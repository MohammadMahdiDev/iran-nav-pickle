package ir.mahdi.irannav.core

/**
 * پارسر و نویسندهٔ JSON بسیار سبک و بدون وابستگی (بدون org.json که در تست JVM استاب است).
 * انواع خروجی: Map<String, Any?>, List<Any?>, String, Double, Boolean, null
 */
object Json {

    class ParseException(message: String) : IllegalArgumentException(message)

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.skipWs()
        val v = p.value()
        p.skipWs()
        if (!p.atEnd()) throw ParseException("کاراکتر اضافه در JSON در جایگاه ${p.pos}")
        return v
    }

    private class Parser(private val s: String) {
        var pos = 0
        fun atEnd() = pos >= s.length
        fun skipWs() {
            while (pos < s.length && s[pos] in " \t\r\n\uFEFF") pos++
        }
        private fun peek(): Char {
            if (pos >= s.length) throw ParseException("پایان غیرمنتظرهٔ JSON")
            return s[pos]
        }
        private fun expect(c: Char) {
            if (pos >= s.length || s[pos] != c) throw ParseException("انتظار '${c}' در جایگاه $pos")
            pos++
        }
        fun value(): Any? {
            skipWs()
            return when (val c = peek()) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't', 'f' -> bool()
                'n' -> nullValue()
                else -> if (c == '-' || c in '0'..'9') num() else throw ParseException("مقدار نامعتبر در جایگاه $pos")
            }
        }
        private fun obj(): Map<String, Any?> {
            expect('{')
            val m = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek() == '}') { pos++; return m }
            while (true) {
                skipWs()
                val k = str()
                skipWs()
                expect(':')
                val v = value()
                m[k] = v
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> { pos++; return m }
                    else -> throw ParseException("انتظار ',' یا '}' در جایگاه $pos")
                }
            }
        }
        private fun arr(): List<Any?> {
            expect('[')
            val a = ArrayList<Any?>()
            skipWs()
            if (peek() == ']') { pos++; return a }
            while (true) {
                a.add(value())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> { pos++; return a }
                    else -> throw ParseException("انتظار ',' یا ']' در جایگاه $pos")
                }
            }
        }
        private fun str(): String {
            expect('"')
            val sb = StringBuilder()
            while (true) {
                if (pos >= s.length) throw ParseException("رشتهٔ بسته‌نشده")
                val c = s[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= s.length) throw ParseException("فرار ناتمام")
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) throw ParseException("یونیکد ناتمام")
                                val hex = s.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16) ?: throw ParseException("یونیکد نامعتبر")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw ParseException("فرار نامعتبر \\$e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }
        private fun bool(): Boolean {
            return when {
                s.startsWith("true", pos) -> { pos += 4; true }
                s.startsWith("false", pos) -> { pos += 5; false }
                else -> throw ParseException("بولین نامعتبر در جایگاه $pos")
            }
        }
        private fun nullValue(): Any? {
            if (s.startsWith("null", pos)) { pos += 4; return null }
            throw ParseException("مقدار نامعتبر در جایگاه $pos")
        }
        private fun num(): Double {
            val start = pos
            if (pos < s.length && s[pos] == '-') pos++
            while (pos < s.length && s[pos] in '0'..'9') pos++
            if (pos < s.length && s[pos] == '.') {
                pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            return s.substring(start, pos).toDoubleOrNull() ?: throw ParseException("عدد نامعتبر در جایگاه $start")
        }
    }

    /** فرار دادن یک رشته برای نوشتن در JSON (بدون گیومه‌های اطراف) */
    fun escape(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c < ' ') sb.append("\\u").append(String.format("%04x", c.code)) else sb.append(c)
            }
        }
        return sb.toString()
    }

    fun stringify(v: Any?): String = when (v) {
        null -> "null"
        is String -> "\"" + escape(v) + "\""
        is Boolean -> v.toString()
        is Int, is Long -> v.toString()
        is Double -> if (v.isFinite()) v.toString() else "null"
        is Float -> if (v.isFinite()) v.toString() else "null"
        is Map<*, *> -> v.entries.joinToString(",", "{", "}") { (k, x) -> "\"" + escape(k.toString()) + "\":" + stringify(x) }
        is Iterable<*> -> v.joinToString(",", "[", "]") { stringify(it) }
        else -> "\"" + escape(v.toString()) + "\""
    }
}

@Suppress("UNCHECKED_CAST")
fun Any?.jsonObject(): Map<String, Any?> = this as? Map<String, Any?> ?: emptyMap()

fun Any?.jsonArray(): List<Any?> = this as? List<Any?> ?: emptyList()

fun Map<String, Any?>.str(key: String): String = (this[key] as? String) ?: ""

fun Map<String, Any?>.num(key: String): Double = (this[key] as? Number)?.toDouble() ?: 0.0

fun Map<String, Any?>.long(key: String): Long = (this[key] as? Number)?.toLong() ?: 0L

fun Map<String, Any?>.int(key: String): Int = (this[key] as? Number)?.toInt() ?: 0

fun Map<String, Any?>.bool(key: String): Boolean = (this[key] as? Boolean) ?: false
