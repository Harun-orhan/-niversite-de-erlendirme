package com.harun.universite_degerlendirme

import java.text.Normalizer
import java.util.Locale

object CommentModeration {
    enum class Violation {
        PROHIBITED_LANGUAGE,
        SPAM,
    }

    private val exactBlockedTokens = setOf(
        "amk", "aq", "oc", "pic", "bok",
    )

    private val blockedRoots = setOf(
        "aminakoy", "ananisik", "bacinasik",
        "siktir", "sikik", "sikeyim", "sikerim", "sikicem", "sikmis",
        "orospu", "pezevenk", "yarrak", "yarak", "gotveren", "gotlek",
        "ibne", "kaltak", "kahpe", "pust", "serefsiz", "gerizekali",
        "dangalak", "lavuk",
        "motherfucker", "sonofabitch", "asshole", "dickhead",
        "bitch", "bastard", "fuck", "shit", "cunt",
    )

    fun containsProhibitedLanguage(comment: String): Boolean {
        if (comment.isBlank()) return false
        val normalized = normalize(comment)
        val tokens = normalized.split(Regex("[^a-z0-9]+"))
            .filter(String::isNotBlank)
        if (tokens.any(exactBlockedTokens::contains)) return true

        val compact = tokens.joinToString("")
        return blockedRoots.any { root ->
            tokens.any { token -> token.startsWith(root) } || compact.contains(root)
        }
    }

    fun findViolation(comment: String): Violation? {
        if (containsProhibitedLanguage(comment)) return Violation.PROHIBITED_LANGUAGE
        if (looksLikeSpam(comment)) return Violation.SPAM
        return null
    }

    fun looksLikeSpam(comment: String): Boolean {
        if (comment.isBlank()) return false
        val normalized = normalize(comment)
        val tokens = normalized.split(Regex("[^a-z0-9]+"))
            .filter(String::isNotBlank)
        if (tokens.isEmpty()) return false

        val linkCount = Regex("(?i)(https?://|www\\.|\\b[a-z0-9-]+\\.(com|net|org|xyz|top)\\b)")
            .findAll(comment)
            .count()
        if (linkCount >= 2) return true

        val promotionalWords = setOf(
            "whatsapp", "telegram", "indirim", "kampanya", "kazanc",
            "takipci", "reklam", "satilik", "ucretsiz", "dm",
        )
        if (linkCount == 1 && tokens.any(promotionalWords::contains)) return true

        val repeatedTokenCount = tokens.groupingBy { it }.eachCount().values.maxOrNull() ?: 0
        if (tokens.size >= 6 && repeatedTokenCount >= 5) return true

        if (tokens.size >= 12) {
            val uniqueRatio = tokens.toSet().size.toDouble() / tokens.size
            if (uniqueRatio < 0.25) return true
        }

        return Regex("(?i)(.)\\1{9,}").containsMatchIn(comment)
    }

    private fun normalize(value: String): String {
        val lower = value.lowercase(Locale.forLanguageTag("tr-TR"))
            .replace('ı', 'i')
            .replace('ç', 'c')
            .replace('ğ', 'g')
            .replace('ö', 'o')
            .replace('ş', 's')
            .replace('ü', 'u')
            .replace('0', 'o')
            .replace('1', 'i')
            .replace('3', 'e')
            .replace('4', 'a')
            .replace('5', 's')
            .replace('7', 't')
            .replace('@', 'a')
        return Normalizer.normalize(lower, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("([a-z0-9])\\1+"), "$1")
    }
}
