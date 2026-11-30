package com.harun.universite_degerlendirme

import android.content.Context
import java.util.Locale

class UniversityCatalog(context: Context) {
    private val universities = context.assets.open("universities_tr.txt")
        .bufferedReader()
        .useLines { lines -> lines.filter { it.isNotBlank() }.toList() }

    fun exactMatch(input: String): String? {
        val normalizedInput = normalize(input)
        return universities.firstOrNull { university ->
            aliases(university).any { it == normalizedInput }
        }
    }

    fun suggestion(input: String): String? {
        val normalizedInput = normalize(input)
        if (normalizedInput.length < 4) return null
        val candidate = universities.minByOrNull { university ->
            aliases(university).minOf { levenshtein(normalizedInput, it) }
        }
            ?: return null
        val distance = aliases(candidate).minOf { levenshtein(normalizedInput, it) }
        val allowedDistance = maxOf(2, normalizedInput.length / 4)
        return candidate.takeIf { distance <= allowedDistance }
    }

    private fun aliases(university: String): List<String> {
        val fullName = normalize(university)
        return listOf(
            fullName,
            fullName.removeSuffix(" universitesi"),
            fullName.removeSuffix(" meslek yuksekokulu")
        ).distinct()
    }

    fun normalize(value: String): String = value
        .lowercase(Locale.forLanguageTag("tr-TR"))
        .replace('ç', 'c')
        .replace('ğ', 'g')
        .replace('ı', 'i')
        .replace('ö', 'o')
        .replace('ş', 's')
        .replace('ü', 'u')
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

    private fun levenshtein(first: String, second: String): Int {
        var previous = IntArray(second.length + 1) { it }
        for (i in first.indices) {
            val current = IntArray(second.length + 1)
            current[0] = i + 1
            for (j in second.indices) {
                val substitution = previous[j] + if (first[i] == second[j]) 0 else 1
                current[j + 1] = minOf(current[j] + 1, previous[j + 1] + 1, substitution)
            }
            previous = current
        }
        return previous[second.length]
    }
}
