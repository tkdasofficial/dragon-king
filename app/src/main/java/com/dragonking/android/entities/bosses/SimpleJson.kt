package com.dragonking.android.entities.bosses

/**
 * Lightweight pure-Kotlin JSON parser with zero Android framework dependencies so boss configs
 * load identically in Android runtime and bare JVM unit tests.
 */
object SimpleJson {
    class JsonObj(private val map: Map<String, Any?>) {
        fun str(key: String, default: String = ""): String =
            map[key] as? String ?: default

        fun int(key: String, default: Int = 0): Int =
            (map[key] as? Number)?.toInt() ?: default

        fun float(key: String, default: Float = 0f): Float =
            (map[key] as? Number)?.toFloat() ?: default

        fun bool(key: String, default: Boolean = false): Boolean =
            map[key] as? Boolean ?: default

        fun obj(key: String): JsonObj? =
            (map[key] as? Map<*, *>)?.let { raw ->
                @Suppress("UNCHECKED_CAST")
                JsonObj(raw as Map<String, Any?>)
            }

        fun arr(key: String): List<Any?> =
            (map[key] as? List<*>) ?: emptyList()

        fun objArr(key: String): List<JsonObj> =
            arr(key).mapNotNull { elem ->
                @Suppress("UNCHECKED_CAST")
                (elem as? Map<String, Any?>)?.let { JsonObj(it) }
            }

        fun strArr(key: String): List<String> =
            arr(key).mapNotNull { it as? String }
    }

    fun parseObject(json: String): JsonObj {
        val parser = Parser(json)
        val root = parser.parseValue()
        @Suppress("UNCHECKED_CAST")
        return JsonObj(root as? Map<String, Any?> ?: error("Expected JSON object root"))
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) error("Unexpected EOF at $pos")
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                requireChar(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < src.length && src[pos] == '}') {
                    pos++
                    return map
                }
                error("Expected ',' or '}' in JSON object at $pos")
            }
            error("Unterminated JSON object")
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < src.length && src[pos] == ']') {
                    pos++
                    return list
                }
                error("Expected ',' or ']' in JSON array at $pos")
            }
            error("Unterminated JSON array")
        }

        private fun parseString(): String {
            requireChar('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) error("Unterminated escape at $pos")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = src.substring(pos, pos + 4)
                                pos += 4
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            error("Unterminated JSON string")
        }

        private fun parseBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                error("Invalid boolean at $pos")
            }
        }

        private fun parseNull(): Any? {
            if (src.startsWith("null", pos)) {
                pos += 4
                return null
            }
            error("Invalid null at $pos")
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < src.length) {
                val c = src[pos]
                if (c in '0'..'9' || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
                    pos++
                } else {
                    break
                }
            }
            val token = src.substring(start, pos)
            return if (token.contains('.') || token.contains('e') || token.contains('E')) {
                token.toDouble()
            } else {
                token.toLong()
            }
        }

        private fun requireChar(expected: Char) {
            if (pos >= src.length || src[pos] != expected) {
                error("Expected '$expected' at $pos")
            }
            pos++
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }
    }
}
