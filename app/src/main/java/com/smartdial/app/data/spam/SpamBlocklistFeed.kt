package com.smartdial.app.data.spam

/**
 * Pure-Kotlin representation, parser, and matcher for the self-hosted
 * open blocklist feed (`spam_list.json`).
 *
 * All matching runs 100% locally on-device — phone numbers never leave the phone.
 */
data class SpamFeedEntry(
    val number: String,
    val normalizedNumber: String,
    val reason: String,
    val block: Boolean
)

data class SpamFeedPrefix(
    val prefix: String,
    val reason: String,
    val block: Boolean
)

data class SpamBlocklistFeed(
    val version: Int,
    val updatedAt: String,
    val entries: List<SpamFeedEntry>,
    val prefixes: List<SpamFeedPrefix>
) {
    fun matchPrefix(rawPhoneNumber: String): SpamFeedPrefix? {
        val candidates = candidatePrefixes(rawPhoneNumber)
        if (candidates.isEmpty()) return null
        return prefixes.firstOrNull { rule ->
            candidates.any { candidate -> candidate.startsWith(rule.prefix) }
        }
    }

    companion object {
        const val DEFAULT_FEED_URL =
            "https://raw.githubusercontent.com/sakhanamit/SmartDial/main/spam_list.json"
        const val MAX_FEED_BYTES = 2 * 1024 * 1024 // 2 MB safety cap

        const val SOURCE_USER = "USER"
        const val SOURCE_REMOTE_FEED = "REMOTE_FEED"
        const val SOURCE_USER_ALLOWED = "USER_ALLOWED"

        fun normalizeDigits(raw: String): String = raw.filter { it.isDigit() }

        /**
         * Returns normalized forms for prefix matching (e.g., strips leading `91`
         * country code or trunk `0` so `+91 140 1234567` and `01401234567` both match `140`).
         */
        fun candidatePrefixes(raw: String): List<String> {
            val digits = normalizeDigits(raw)
            if (digits.isEmpty()) return emptyList()
            return buildList {
                add(digits)
                if (digits.startsWith("91") && digits.length > 10) {
                    add(digits.removePrefix("91"))
                }
                if (digits.startsWith("0") && digits.length > 3) {
                    add(digits.trimStart('0'))
                }
            }.distinct()
        }

        /**
         * Decides whether a remote feed sync may insert/update an entry given the
         * existing row's source in Room.
         *
         * Preserves both manual user blocks/reports (`USER`) and explicit user
         * overrides from Unblock / Not Spam (`USER_ALLOWED`).
         */
        fun canOverwriteSource(existingSource: String?): Boolean {
            return existingSource == null || existingSource == SOURCE_REMOTE_FEED
        }

        /**
         * Lightweight, dependency-free JSON parser for `spam_list.json`.
         * Returns `null` if the payload exceeds [MAX_FEED_BYTES] or is malformed.
         */
        fun parseOrNull(rawJson: String): SpamBlocklistFeed? {
            if (rawJson.length > MAX_FEED_BYTES) return null
            val trimmed = rawJson.trim()
            if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null

            return runCatching {
                val root = SimpleJsonObjectReader(trimmed).readObject()
                val version = (root["version"] as? Number)?.toInt() ?: 1
                val updatedAt = (root["updatedAt"] as? String).orEmpty()

                @Suppress("UNCHECKED_CAST")
                val rawEntries = (root["entries"] as? List<Map<String, Any?>>).orEmpty()
                val entries = rawEntries.mapNotNull { obj ->
                    val number = (obj["number"] as? String)?.trim().orEmpty()
                    val normalized = normalizeDigits(number)
                    if (normalized.length < 7) return@mapNotNull null
                    val reason = (obj["reason"] as? String)?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?: "Reported spam number"
                    val action = (obj["action"] as? String)?.trim()?.lowercase()
                    SpamFeedEntry(
                        number = number,
                        normalizedNumber = normalized,
                        reason = reason,
                        block = action == "block"
                    )
                }.distinctBy { it.normalizedNumber }

                @Suppress("UNCHECKED_CAST")
                val rawPrefixes = (root["prefixes"] as? List<Map<String, Any?>>).orEmpty()
                val prefixes = rawPrefixes.mapNotNull { obj ->
                    val prefix = normalizeDigits((obj["prefix"] as? String).orEmpty())
                    if (prefix.length < 3) return@mapNotNull null
                    val reason = (obj["reason"] as? String)?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?: "Known spam number series"
                    val action = (obj["action"] as? String)?.trim()?.lowercase()
                    SpamFeedPrefix(
                        prefix = prefix,
                        reason = reason,
                        block = action == "block"
                    )
                }.distinctBy { it.prefix }

                SpamBlocklistFeed(
                    version = version,
                    updatedAt = updatedAt,
                    entries = entries,
                    prefixes = prefixes
                )
            }.getOrNull()
        }

        /** Serializes prefix rules to a compact newline-delimited string for SharedPreferences. */
        fun encodePrefixes(prefixes: List<SpamFeedPrefix>): String {
            return prefixes.joinToString("\n") { rule ->
                val cleanReason = rule.reason.replace("\t", " ").replace("\n", " ")
                "${rule.prefix}\t${if (rule.block) "block" else "warn"}\t$cleanReason"
            }
        }

        /** Decodes prefix rules previously saved with [encodePrefixes]. */
        fun decodePrefixes(encoded: String?): List<SpamFeedPrefix> {
            if (encoded.isNullOrBlank()) return emptyList()
            return encoded.lineSequence().mapNotNull { line ->
                val parts = line.split("\t", limit = 3)
                if (parts.size < 3) return@mapNotNull null
                val prefix = normalizeDigits(parts[0])
                if (prefix.length < 3) return@mapNotNull null
                SpamFeedPrefix(
                    prefix = prefix,
                    block = parts[1] == "block",
                    reason = parts[2].ifBlank { "Known spam number series" }
                )
            }.toList()
        }
    }
}

/**
 * Minimal recursive-descent JSON reader scoped to the `spam_list.json` schema.
 * Keeps parsing 100% pure Kotlin so unit tests run on the JVM without Robolectric.
 */
private class SimpleJsonObjectReader(private val input: String) {
    private var index = 0

    fun readObject(): Map<String, Any?> {
        skipWhitespace()
        expect('{')
        val result = linkedMapOf<String, Any?>()
        skipWhitespace()
        if (peek() == '}') {
            index++
            return result
        }
        while (true) {
            skipWhitespace()
            val key = readString()
            skipWhitespace()
            expect(':')
            skipWhitespace()
            result[key] = readValue()
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                '}' -> {
                    index++
                    return result
                }
                else -> error("Expected ',' or '}' at $index")
            }
        }
    }

    private fun readArray(): List<Any?> {
        expect('[')
        val items = mutableListOf<Any?>()
        skipWhitespace()
        if (peek() == ']') {
            index++
            return items
        }
        while (true) {
            skipWhitespace()
            items.add(readValue())
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                ']' -> {
                    index++
                    return items
                }
                else -> error("Expected ',' or ']' at $index")
            }
        }
    }

    private fun readValue(): Any? {
        return when (peek()) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't' -> readLiteral("true", true)
            'f' -> readLiteral("false", false)
            'n' -> readLiteral("null", null)
            '-', in '0'..'9' -> readNumber()
            else -> error("Unexpected character '${peek()}' at $index")
        }
    }

    private fun readString(): String {
        expect('"')
        val sb = StringBuilder()
        while (index < input.length) {
            val ch = input[index++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (index >= input.length) error("Unterminated escape")
                    val esc = input[index++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = input.substring(index, index + 4)
                            sb.append(hex.toInt(16).toChar())
                            index += 4
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        error("Unterminated string")
    }

    private fun readNumber(): Number {
        val start = index
        if (peek() == '-') index++
        while (index < input.length && input[index].isDigit()) index++
        var isDouble = false
        if (index < input.length && input[index] == '.') {
            isDouble = true
            index++
            while (index < input.length && input[index].isDigit()) index++
        }
        if (index < input.length && (input[index] == 'e' || input[index] == 'E')) {
            isDouble = true
            index++
            if (index < input.length && (input[index] == '+' || input[index] == '-')) index++
            while (index < input.length && input[index].isDigit()) index++
        }
        val token = input.substring(start, index)
        return if (isDouble) token.toDouble() else token.toLong()
    }

    private fun readLiteral(literal: String, value: Any?): Any? {
        if (!input.startsWith(literal, index)) {
            error("Expected '$literal' at $index")
        }
        index += literal.length
        return value
    }

    private fun skipWhitespace() {
        while (index < input.length && input[index].isWhitespace()) index++
    }

    private fun expect(expected: Char) {
        if (index >= input.length || input[index] != expected) {
            error("Expected '$expected' at $index")
        }
        index++
    }

    private fun peek(): Char {
        if (index >= input.length) error("Unexpected end of JSON")
        return input[index]
    }
}
