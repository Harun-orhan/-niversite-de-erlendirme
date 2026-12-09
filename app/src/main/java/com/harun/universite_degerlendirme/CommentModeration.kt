package com.harun.universite_degerlendirme

import java.text.Normalizer
import java.util.Locale

object CommentModeration {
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
