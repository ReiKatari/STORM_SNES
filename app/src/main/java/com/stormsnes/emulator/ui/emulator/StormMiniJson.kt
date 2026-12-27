package com.stormsnes.emulator.ui.emulator

/**
 * Minimal pure-Kotlin RFC-8259 JSON parser/writer (zero org.json dependency, runs identically
 * on Android runtime and pure JVM JUnit tests).
 */
internal object StormMiniJson {
    fun parse(input: String): Any? = Parser(input).parseRoot()

    private class Parser(private val s: String) {
        private var i = 0
        private val n = s.length

        private fun skipWs() {
            while (i < n && (s[i] == ' ' || s[i] == '\t' || s[i] == '\r' || s[i] == '\n')) i++
        }

        fun parseRoot(): Any? {
            skipWs()
            if (i >= n) throw IllegalArgumentException("Empty JSON")
            val v = parseValue()
            skipWs()
            if (i != n) throw IllegalArgumentException("Trailing content at index $i")
            return v
        }

        private fun parseValue(): Any? {
            skipWs()
            if (i >= n) throw IllegalArgumentException("Unexpected end of JSON")
            return when (s[i]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> expectLiteral("true", true)
                'f' -> expectLiteral("false", false)
                'n' -> expectLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char '${s[i]}' at index $i")
            }
        }

        private fun expectLiteral(lit: String, value: Any?): Any? {
            if (!s.startsWith(lit, i)) throw IllegalArgumentException("Expected $lit at index $i")
            i += lit.length
            return value
        }

        private fun parseObject(): MutableMap<String, Any?> {
            i++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (i < n && s[i] == '}') { i++; return map }
            while (i < n) {
                skipWs()
                if (i >= n || s[i] != '"') throw IllegalArgumentException("Expected key string at $i")
                val key = parseString()
                skipWs()
                if (i >= n || s[i] != ':') throw IllegalArgumentException("Expected ':' at $i")
                i++
                map[key] = parseValue()
                skipWs()
                if (i >= n) throw IllegalArgumentException("Unterminated object")
                if (s[i] == '}') { i++; return map }
                if (s[i] != ',') throw IllegalArgumentException("Expected ',' at $i")
                i++
            }
            throw IllegalArgumentException("Unterminated object")
        }

        private fun parseArray(): MutableList<Any?> {
            i++ // '['
            val list = ArrayList<Any?>()
            skipWs()
            if (i < n && s[i] == ']') { i++; return list }
            while (i < n) {
                list.add(parseValue())
                skipWs()
                if (i >= n) throw IllegalArgumentException("Unterminated array")
                if (s[i] == ']') { i++; return list }
                if (s[i] != ',') throw IllegalArgumentException("Expected ',' at $i")
                i++
            }
            throw IllegalArgumentException("Unterminated array")
        }

        private fun parseString(): String {
            i++ // '"'
            val sb = StringBuilder()
            while (i < n) {
                val c = s[i++]
                if (c == '"') return sb.toString()
                if (c == '\\') {
                    if (i >= n) throw IllegalArgumentException("Unterminated escape")
                    when (val e = s[i++]) {
                        '"', '\\', '/' -> sb.append(e)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 4 > n) throw IllegalArgumentException("Bad unicode escape")
                            val code = s.substring(i, i + 4).toInt(16)
                            sb.append(code.toChar())
                            i += 4
                        }
                        else -> sb.append(e)
                    }
                } else {
                    sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Double {
            val start = i
            if (s[i] == '-') i++
            while (i < n && (s[i] in '0'..'9' || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) {
                if ((s[i] == '+' || s[i] == '-') && s[i - 1] != 'e' && s[i - 1] != 'E') break
                i++
            }
            return s.substring(start, i).toDouble()
        }
    }

    fun stringify(value: Any?): String {
        val sb = StringBuilder()
        write(value, sb)
        return sb.toString()
    }

    private fun write(v: Any?, sb: StringBuilder) {
        when (v) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (v) "true" else "false")
            is Number -> {
                val d = v.toDouble()
                if (d == d.toLong().toDouble()) sb.append(d.toLong()) else sb.append(v)
            }
            is String -> {
                sb.append('"')
                for (c in v) {
                    when (c) {
                        '"' -> sb.append("\\\"")
                        '\\' -> sb.append("\\\\")
                        '\b' -> sb.append("\\b")
                        '\u000C' -> sb.append("\\f")
                        '\n' -> sb.append("\\n")
                        '\r' -> sb.append("\\r")
                        '\t' -> sb.append("\\t")
                        else -> if (c.code < 0x20) sb.append("\\u%04x".format(c.code)) else sb.append(c)
                    }
                }
                sb.append('"')
            }
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, item) in v) {
                    if (!first) sb.append(',')
                    first = false
                    write(k.toString(), sb)
                    sb.append(':')
                    write(item, sb)
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                for (idx in v.indices) {
                    if (idx > 0) sb.append(',')
                    write(v[idx], sb)
                }
                sb.append(']')
            }
            else -> write(v.toString(), sb)
        }
    }
}
