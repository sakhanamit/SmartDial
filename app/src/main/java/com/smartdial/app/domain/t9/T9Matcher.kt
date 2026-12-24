package com.smartdial.app.domain.t9

import com.smartdial.app.domain.model.Contact
import com.smartdial.app.domain.model.T9MatchResult

/**
 * Fast, pure-Kotlin T9 smart search matcher supporting both:
 * 1) Name-to-T9 digit sequence matching with word-boundary priority & highlighted ranges.
 * 2) Direct phone number digit substring matching with highlighted ranges.
 */
object T9Matcher {

    fun charToDigit(ch: Char): Char? = when (ch.lowercaseChar()) {
        'a', 'b', 'c' -> '2'
        'd', 'e', 'f' -> '3'
        'g', 'h', 'i' -> '4'
        'j', 'k', 'l' -> '5'
        'm', 'n', 'o' -> '6'
        'p', 'q', 'r', 's' -> '7'
        't', 'u', 'v' -> '8'
        'w', 'x', 'y', 'z' -> '9'
        in '0'..'9' -> ch
        else -> null
    }

    /**
     * Converts a contact name into its compact T9 digit representation plus a mapping array
     * from each digit index back to the original character index inside [name].
     */
    fun toT9Indexed(name: String): Pair<String, IntArray> {
        val sb = StringBuilder(name.length)
        val map = ArrayList<Int>(name.length)
        for (i in name.indices) {
            val digit = charToDigit(name[i])
            if (digit != null) {
                sb.append(digit)
                map.add(i)
            }
        }
        return sb.toString() to map.toIntArray()
    }

    fun digitsOnly(input: String): String = buildString(input.length) {
        for (ch in input) {
            if (ch in '0'..'9' || ch == '+' || ch == '*' || ch == '#') append(ch)
        }
    }

    fun numericDigitsOnly(input: String): String = input.filter { it in '0'..'9' }

    fun search(query: String, contacts: List<Contact>): List<T9MatchResult> {
        val cleanQuery = numericDigitsOnly(query)
        if (cleanQuery.isEmpty()) {
            return contacts.sortedByDescending { it.isFavorite }.map {
                T9MatchResult(contact = it, score = if (it.isFavorite) 10 else 0)
            }
        }

        val results = mutableListOf<T9MatchResult>()
        for (contact in contacts) {
            val nameResult = matchName(contact.name, cleanQuery)
            val primaryNumberResult = matchPhoneNumber(contact.phoneNumber, cleanQuery)
            val bestExtraNumberScore = contact.additionalNumbers
                .mapNotNull { matchPhoneNumber(it, cleanQuery)?.second }
                .maxOrNull()
            val bestNumberScore = maxOf(primaryNumberResult?.second ?: -1, bestExtraNumberScore ?: -1)
            if (nameResult != null || bestNumberScore >= 0) {
                val score = maxOf(nameResult?.second ?: 0, bestNumberScore.coerceAtLeast(0)) +
                    (if (contact.isFavorite) 15 else 0)
                results += T9MatchResult(
                    contact = contact,
                    matchedNameRanges = nameResult?.first ?: emptyList(),
                    matchedNumberRanges = primaryNumberResult?.first ?: emptyList(),
                    score = score
                )
            }
        }
        return results.sortedWith(compareByDescending<T9MatchResult> { it.score }.thenBy { it.contact.name })
    }

    private fun matchName(name: String, queryDigits: String): Pair<List<IntRange>, Int>? {
        // 1) Try word-start matches first (highest relevance, e.g. "736" -> "Sarah" / "Rod"riguez)
        val wordStarts = mutableListOf<Int>()
        for (i in name.indices) {
            if (i == 0 || !name[i - 1].isLetterOrDigit()) {
                if (charToDigit(name[i]) != null) wordStarts += i
            }
        }

        for ((wordOrder, startCharIdx) in wordStarts.withIndex()) {
            val (t9, charMap) = toT9Indexed(name.substring(startCharIdx))
            if (t9.startsWith(queryDigits)) {
                val ranges = collapseIndices(
                    (0 until queryDigits.length).map { startCharIdx + (charMap[it]) }
                )
                val score = if (wordOrder == 0) 100 else 85
                return ranges to score
            }
        }

        // 2) Try initials match (e.g. "75" -> Sarah Jenkins)
        if (queryDigits.length >= 2 && queryDigits.length <= wordStarts.size) {
            val initials = wordStarts.mapNotNull { charToDigit(name[it]) }.joinToString("")
            val idx = initials.indexOf(queryDigits)
            if (idx >= 0) {
                val matchedChars = (idx until idx + queryDigits.length).map { wordStarts[it] }
                return collapseIndices(matchedChars) to 80
            }
        }

        // 3) Substring match anywhere across the T9 name string
        val (fullT9, fullMap) = toT9Indexed(name)
        val subIdx = fullT9.indexOf(queryDigits)
        if (subIdx >= 0) {
            val matchedChars = (subIdx until subIdx + queryDigits.length).map { fullMap[it] }
            return collapseIndices(matchedChars) to (70 - subIdx.coerceAtMost(20))
        }

        return null
    }

    private fun matchPhoneNumber(phone: String, queryDigits: String): Pair<List<IntRange>, Int>? {
        val digitIndices = mutableListOf<Int>()
        val digits = StringBuilder()
        for (i in phone.indices) {
            if (phone[i] in '0'..'9') {
                digits.append(phone[i])
                digitIndices += i
            }
        }
        val storedDigits = digits.toString()
        if (storedDigits.isEmpty()) return null

        // Direct substring match across digit-only representation (ignores hyphens, spaces, parens, +)
        val idx = storedDigits.indexOf(queryDigits)
        if (idx >= 0) {
            val matched = (idx until idx + queryDigits.length).map { digitIndices[it] }
            val score = if (idx == 0) 75 else 65
            return collapseIndices(matched) to score
        }

        // Also match if user typed a leading '0' (e.g. 09760363...) against a '+919760363...' stored contact
        val trimmedQuery = queryDigits.trimStart('0')
        if (trimmedQuery.length >= 3 && trimmedQuery != queryDigits) {
            val altIdx = storedDigits.indexOf(trimmedQuery)
            if (altIdx >= 0) {
                val matched = (altIdx until altIdx + trimmedQuery.length).map { digitIndices[it] }
                return collapseIndices(matched) to 62
            }
        }

        return null
    }

    private fun collapseIndices(indices: List<Int>): List<IntRange> {
        if (indices.isEmpty()) return emptyList()
        val sorted = indices.distinct().sorted()
        val ranges = mutableListOf<IntRange>()
        var start = sorted.first()
        var end = start
        for (i in 1 until sorted.size) {
            if (sorted[i] == end + 1) {
                end = sorted[i]
            } else {
                ranges += start..end
                start = sorted[i]
                end = start
            }
        }
        ranges += start..end
        return ranges
    }
}
