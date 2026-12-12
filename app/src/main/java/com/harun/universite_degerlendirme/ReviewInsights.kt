package com.harun.universite_degerlendirme

import java.text.Normalizer
import java.util.Locale

data class ReviewInsight(
    val id: String,
    val university: String,
    val department: String,
    val courseCode: String,
    val courseTitle: String,
    val instructor: String,
    val term: String,
    val courseRating: Int,
    val instructorRating: Int,
    val createdAtMillis: Long
)

data class ReviewSearchResult(
    val type: Type,
    val key: String,
    val title: String,
    val subtitle: String,
    val university: String,
    val department: String,
    val term: String,
    val courseCode: String = "",
    val instructor: String = "",
    val average: Double,
    val votes: Int,
    val newestAtMillis: Long
) {
    enum class Type { COURSE, INSTRUCTOR, UNIVERSITY }
}

object ReviewInsights {
    fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace("\\p{M}+".toRegex(), "")
        .lowercase(Locale.ROOT)
        .replace('ı', 'i')
        .replace("[^a-z0-9]+".toRegex(), " ")
        .trim()

    fun distribution(values: List<Int>): IntArray = IntArray(5).also { result ->
        values.filter { it in 1..5 }.forEach { result[it - 1]++ }
    }

    fun termTrend(records: List<ReviewInsight>, rating: (ReviewInsight) -> Int): List<Pair<String, Float>> =
        records.groupBy { it.term.ifBlank { "-" } }
            .mapValues { (_, rows) -> rows.map(rating).filter { it in 1..5 }.average().toFloat() }
            .filterValues { !it.isNaN() }
            .toList()
            .sortedBy { normalize(it.first) }

    fun courseResults(records: List<ReviewInsight>): List<ReviewSearchResult> = records
        .groupBy { listOf(it.university, it.department, it.courseCode, it.courseTitle, it.term).joinToString("|") }
        .map { (key, rows) ->
            val first = rows.first()
            ReviewSearchResult(
                type = ReviewSearchResult.Type.COURSE,
                key = key,
                title = listOf(first.courseCode, first.courseTitle).filter { it.isNotBlank() }.joinToString(" "),
                subtitle = first.instructor,
                university = first.university,
                department = first.department,
                term = first.term,
                courseCode = first.courseCode,
                instructor = first.instructor,
                average = rows.map { it.courseRating }.average(),
                votes = rows.size,
                newestAtMillis = rows.maxOf { it.createdAtMillis }
            )
        }

    fun instructorResults(records: List<ReviewInsight>): List<ReviewSearchResult> = records
        .groupBy { listOf(it.university, it.department, it.instructor).joinToString("|") }
        .map { (key, rows) ->
            val first = rows.first()
            ReviewSearchResult(
                type = ReviewSearchResult.Type.INSTRUCTOR,
                key = key,
                title = first.instructor,
                subtitle = first.department,
                university = first.university,
                department = first.department,
                term = "",
                instructor = first.instructor,
                average = rows.map { it.instructorRating }.average(),
                votes = rows.size,
                newestAtMillis = rows.maxOf { it.createdAtMillis }
            )
        }

    fun filterAndSort(
        results: List<ReviewSearchResult>,
        query: String,
        department: String?,
        term: String?,
        sort: Sort
    ): List<ReviewSearchResult> {
        val normalizedQuery = normalize(query)
        return results.asSequence()
            .filter { normalizedQuery.isBlank() || normalize("${it.title} ${it.subtitle} ${it.university} ${it.department}").contains(normalizedQuery) }
            .filter { department.isNullOrBlank() || it.department == department }
            .filter { term.isNullOrBlank() || it.term.isBlank() || it.term == term }
            .let { sequence ->
                when (sort) {
                    Sort.RATING -> sequence.sortedWith(compareByDescending<ReviewSearchResult> { it.average }.thenByDescending { it.votes })
                    Sort.VOTES -> sequence.sortedWith(compareByDescending<ReviewSearchResult> { it.votes }.thenByDescending { it.average })
                    Sort.NEWEST -> sequence.sortedByDescending { it.newestAtMillis }
                }
            }
            .toList()
    }

    enum class Sort { RATING, VOTES, NEWEST }
}
