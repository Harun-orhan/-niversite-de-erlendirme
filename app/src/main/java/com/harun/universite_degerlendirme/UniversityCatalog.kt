package com.harun.universite_degerlendirme

import android.content.Context
import org.json.JSONArray
import java.util.Locale

class UniversityCatalog(context: Context) {
    data class Entry(val yokId: Long, val name: String)

    private val universities: List<Entry> = context.assets.open("yok_universities.json")
        .bufferedReader()
        .use { reader ->
            val array = JSONArray(reader.readText())
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(Entry(item.optLong("yokId"), item.getString("name")))
                }
            }
        }

    fun all(): List<Entry> = universities

    fun exactEntry(input: String): Entry? {
        val normalizedInput = normalize(input)
        return universities.firstOrNull { university ->
            aliases(university.name).any { it == normalizedInput }
        }
    }

    fun exactMatch(input: String): String? = exactEntry(input)?.name

    fun suggestion(input: String): String? {
        val normalizedInput = normalize(input)
        if (normalizedInput.length < 4) return null
        val candidate = universities.minByOrNull { university ->
            aliases(university.name).minOf { levenshtein(normalizedInput, it) }
        }
            ?: return null
        val distance = aliases(candidate.name).minOf { levenshtein(normalizedInput, it) }
        val allowedDistance = maxOf(2, normalizedInput.length / 4)
        return candidate.name.takeIf { distance <= allowedDistance }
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
