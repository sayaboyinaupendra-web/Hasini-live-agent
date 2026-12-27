package com.example.service

import com.example.data.AgentNameStore
import java.util.Locale

object WakeWordMatcher {
    private val GREETING_PREFIXES = listOf(
        "hey", "hi", "ok", "okay", "hello", "yo",
        "హే", "హాయ్", "ఓకే", "హలో"
    )

    private val DEFAULT_HASINI_VARIATIONS = listOf(
        // English & phonetic variations
        "hasini", "hassini", "hasinee", "hasiny", "hasni", "asini", "assini", "ashini",
        "aasini", "hashini", "hashni", "hazini", "hasin", "haasini", "haasni",
        // Telugu & phonetic variations
        "హాసిని", "హసిని", "హాసినీ", "హసినీ", "హాసిన్నీ", "హాశినీ", "హాశిని",
        "హాశ్ని", "హాస్ని", "ఆసిని", "అసిని", "ఆసినీ", "హాసీని", "హసీని", "హాసిణి"
    )

    data class WakeMatchResult(
        val matched: Boolean,
        val trailingCommand: String = ""
    )

    fun detect(
        rawTranscript: String,
        customWakeWord: String = AgentNameStore.DEFAULT_NAME
    ): WakeMatchResult {
        val cleaned = rawTranscript.trim()
        if (cleaned.isBlank()) return WakeMatchResult(false)

        val lower = normalize(cleaned)
        if (lower.isBlank()) return WakeMatchResult(false)

        val wakeName = normalize(AgentNameStore.sanitize(customWakeWord))
        val candidates = buildVariants(wakeName)

        // 1. Greeting + exact/phonetic variant (e.g., "hey jarvis", "హే రాజు", "ok friday")
        for (variant in candidates) {
            for (prefix in GREETING_PREFIXES) {
                val phrase = "$prefix $variant"
                matchBoundedPhrase(lower, phrase)?.let { return it }
            }
        }

        // 2. Bare exact/phonetic variant (e.g., "jarvis open youtube", "friday what time is it")
        for (variant in candidates) {
            matchBoundedPhrase(lower, variant)?.let { return it }
        }

        // 2b. Relaxed case-insensitive .contains() match (catches glued STT tokens like "హేజర్విస్" or "okjarvis")
        for (variant in candidates) {
            if (variant.length >= 3 && lower.contains(variant)) {
                val idx = lower.indexOf(variant)
                val trailing = lower.substring(idx + variant.length).trim()
                return WakeMatchResult(matched = true, trailingCommand = trailing)
            }
        }

        // 3. Forgiving fuzzy match for Indian-accent / SpeechRecognizer phonetic slips
        if (wakeName.length >= 4 && !wakeName.contains(' ')) {
            val tokens = lower.split(' ')
            val maxDist = if (wakeName.length >= 7) 2 else 1
            for (i in tokens.indices) {
                val token = tokens[i]
                if (token.length < 3 || token in GREETING_PREFIXES) continue
                val lenDiff = kotlin.math.abs(token.length - wakeName.length)
                if (lenDiff <= maxDist && levenshtein(token, wakeName) <= maxDist) {
                    val trailing = tokens.drop(i + 1).joinToString(" ").trim()
                    return WakeMatchResult(matched = true, trailingCommand = trailing)
                }
                // Check two consecutive short tokens merged (e.g. "jar vis" -> "jarvis")
                if (i + 1 < tokens.size) {
                    val merged = token + tokens[i + 1]
                    val mergedDiff = kotlin.math.abs(merged.length - wakeName.length)
                    if (mergedDiff <= maxDist && levenshtein(merged, wakeName) <= maxDist) {
                        val trailing = tokens.drop(i + 2).joinToString(" ").trim()
                        return WakeMatchResult(matched = true, trailingCommand = trailing)
                    }
                }
            }
        }

        return WakeMatchResult(false)
    }

    private fun buildVariants(normalizedName: String): List<String> {
        val set = LinkedHashSet<String>()
        set.add(normalizedName)

        if (normalizedName == "hasini" ||
            normalizedName == "hassini" ||
            normalizedName == "haasini" ||
            normalizedName == "hasni" ||
            normalizedName == "asini" ||
            normalizedName == "ashini" ||
            normalizedName == "హాసిని" ||
            normalizedName == "హసిని" ||
            normalizedName == "ఆసిని" ||
            normalizedName == "హాస్ని"
        ) {
            set.addAll(DEFAULT_HASINI_VARIATIONS)
            return set.sortedByDescending { it.length }
        }

        // Generate lightweight phonetic variations for any custom English/transliterated name
        val isAscii = normalizedName.all { it.code < 128 }
        if (isAscii) {
            if (normalizedName.contains('v')) set.add(normalizedName.replace('v', 'w'))
            if (normalizedName.contains('w')) set.add(normalizedName.replace('w', 'v'))
            if (normalizedName.startsWith('h') && normalizedName.length >= 4) {
                set.add(normalizedName.drop(1))
            }
            if (normalizedName.contains("sh")) {
                set.add(normalizedName.replace("sh", "s"))
            } else if (normalizedName.contains('s')) {
                set.add(normalizedName.replace('s', 'z'))
            }
            if (normalizedName.endsWith("s")) {
                set.add(normalizedName + "h")
                set.add(normalizedName.dropLast(1) + "z")
            }
            if (normalizedName.endsWith("sh")) {
                set.add(normalizedName.dropLast(1))
            }
            if (normalizedName.contains("ph")) set.add(normalizedName.replace("ph", "f"))
            if (normalizedName.contains("f")) set.add(normalizedName.replace("f", "ph"))
            if (normalizedName.contains("ee")) set.add(normalizedName.replace("ee", "i"))
            if (normalizedName.contains("oo")) set.add(normalizedName.replace("oo", "u"))
            if (normalizedName.endsWith("ini")) set.add(normalizedName.dropLast(1) + "ee")
            if (normalizedName.endsWith("y")) set.add(normalizedName.dropLast(1) + "i")
            if (normalizedName.endsWith("i")) set.add(normalizedName.dropLast(1) + "y")
            if (normalizedName.contains("z")) set.add(normalizedName.replace("z", "j"))
            if (normalizedName.contains("j")) set.add(normalizedName.replace("j", "z"))
            // Collapsed double letters (e.g. "buddy" -> "budy", "bella" -> "bela")
            val collapsed = normalizedName.replace(Regex("([a-z])\\1+"), "$1")
            if (collapsed.length >= 2) set.add(collapsed)
            // Dropped silent/weak 'r' before consonant (common in en-IN STT)
            val softR = normalizedName.replace(Regex("([aeiou])r([bcdfghjklmnpqstvwxyz])"), "$1$2")
            if (softR.length >= 3) set.add(softR)
        } else {
            // For Telugu custom names, also add sibilant normalized variant
            set.add(normalizedName.replace("ష్", "స్"))
        }

        // Longest phrases first so trailing command strips cleanly
        return set.sortedByDescending { it.length }
    }

    private fun matchBoundedPhrase(lower: String, phrase: String): WakeMatchResult? {
        if (lower == phrase) return WakeMatchResult(matched = true, trailingCommand = "")
        val idx = lower.indexOf(phrase)
        if (idx >= 0) {
            val beforeOk = idx == 0 || lower[idx - 1] == ' '
            val afterIdx = idx + phrase.length
            val afterOk = afterIdx == lower.length || lower[afterIdx] == ' '
            if (beforeOk && afterOk) {
                val trailing = lower.substring(afterIdx).trim()
                return WakeMatchResult(matched = true, trailingCommand = trailing)
            }
        }
        return null
    }

    private fun normalize(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
            .replace(Regex("[,.;:!?।\"'`()\\[\\]]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }
}
