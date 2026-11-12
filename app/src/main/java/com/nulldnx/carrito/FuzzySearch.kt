package com.nulldnx.carrito

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

object FuzzySearch {

    /**
     * Normalizes text by removing accents/diacritics and converting to lowercase.
     * e.g., "Café Molido" -> "cafe molido", "Plátano" -> "platano".
     */
    fun normalize(text: String): String {
        if (text.isEmpty()) return ""
        val nfd = Normalizer.normalize(text, Normalizer.Form.NFD)
        return nfd.replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .lowercase(Locale.ROOT)
            .trim()
    }

    /**
     * Standard Levenshtein distance between two strings.
     */
    fun levenshtein(s1: String, s2: String): Int {
        if (s1 == s2) return 0
        if (s1.isEmpty()) return s2.length
        if (s2.isEmpty()) return s1.length

        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }
        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j

        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
            }
        }
        return dp[s1.length][s2.length]
    }

    /**
     * Checks if a single target word matches a query token based on word-boundary
     * prefix matching and typo tolerance.
     */
    fun wordMatches(targetWord: String, queryToken: String): Boolean {
        if (targetWord.isEmpty() || queryToken.isEmpty()) return false

        // 1. Exact prefix match (e.g. "pan" matches "pan", "panaderia", "panquecas")
        if (targetWord.startsWith(queryToken)) return true

        // 2. Typo tolerance (Fuzzy):
        // Requirements:
        // - Query must be at least 4 characters long (short words <= 3 chars like "pan", "te", "sal" must match strictly as prefix).
        // - The first character MUST match identically (typos occur in the middle/end, preventing "pan" from matching "man").
        if (queryToken.length >= 4 && targetWord.first() == queryToken.first()) {
            val checkLen = min(targetWord.length, queryToken.length)
            val targetPrefix = targetWord.substring(0, checkLen)
            if (levenshtein(targetPrefix, queryToken) <= 1) {
                return true
            }

            // Also check length +- 1 if targetWord is longer
            if (targetWord.length >= queryToken.length + 1) {
                val targetPrefixPlus1 = targetWord.substring(0, queryToken.length + 1)
                if (levenshtein(targetPrefixPlus1, queryToken) <= 1) {
                    return true
                }
            }
        }

        return false
    }

    /**
     * Checks if targetText matches rawQuery.
     * Every token in the query must match at least one word boundary in targetText.
     */
    fun matches(targetText: String, rawQuery: String): Boolean {
        val cleanQuery = normalize(rawQuery)
        if (cleanQuery.isEmpty()) return true

        val queryTokens = cleanQuery.split("\\s+".toRegex()).filter { it.isNotEmpty() }
        if (queryTokens.isEmpty()) return true

        val cleanTarget = normalize(targetText)
        val targetWords = cleanTarget.split("[\\s,.-]+".toRegex()).filter { it.isNotEmpty() }
        if (targetWords.isEmpty()) return false

        // Every query token must match at least one target word
        return queryTokens.all { qToken ->
            targetWords.any { tWord -> wordMatches(tWord, qToken) }
        }
    }
}
