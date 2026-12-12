package com.harun.universite_degerlendirme

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

data class PopularSearchItem(
    val type: Type,
    val title: String,
    val university: String,
    val department: String,
    val courseCode: String,
    val courseTitle: String,
    val instructor: String,
    val term: String,
    val count: Long
) {
    enum class Type(val value: String) {
        UNIVERSITY("university"),
        COURSE("course"),
        INSTRUCTOR("instructor");

        companion object {
            fun from(value: String?): Type? = entries.firstOrNull { it.value == value }
        }
    }
}

object SearchPopularityTracker {
    private const val COLLECTION = "searchPopularity"

    fun recordUniversity(university: String) {
        val value = university.trim()
        if (value.isBlank()) return
        record(
            type = PopularSearchItem.Type.UNIVERSITY,
            identityKey = value,
            title = value,
            university = value
        )
    }

    fun recordResult(result: ReviewSearchResult) {
        val type = when (result.type) {
            ReviewSearchResult.Type.UNIVERSITY -> PopularSearchItem.Type.UNIVERSITY
            ReviewSearchResult.Type.COURSE -> PopularSearchItem.Type.COURSE
            ReviewSearchResult.Type.INSTRUCTOR -> PopularSearchItem.Type.INSTRUCTOR
        }
        record(
            type = type,
            identityKey = result.key,
            title = result.title,
            university = result.university,
            department = result.department,
            courseCode = result.courseCode,
            courseTitle = if (type == PopularSearchItem.Type.COURSE) {
                result.title.removePrefix(result.courseCode).trim()
            } else "",
            instructor = result.instructor,
            term = result.term
        )
    }

    private fun record(
        type: PopularSearchItem.Type,
        identityKey: String,
        title: String,
        university: String,
        department: String = "",
        courseCode: String = "",
        courseTitle: String = "",
        instructor: String = "",
        term: String = ""
    ) {
        val cleanKey = identityKey.trim()
        if (cleanKey.isBlank() || title.isBlank()) return
        val db = FirebaseFirestore.getInstance()
        val reference = db.collection(COLLECTION)
            .document(ReviewKeys.searchPopularityKey(type.value, cleanKey))
        db.runTransaction { transaction ->
            val snapshot = transaction.get(reference)
            if (snapshot.exists()) {
                transaction.update(
                    reference,
                    mapOf(
                        "count" to ((snapshot.getLong("count") ?: 0L) + 1L),
                        "lastSearchedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                transaction.set(
                    reference,
                    mapOf(
                        "type" to type.value,
                        "identityKey" to cleanKey,
                        "title" to title.trim(),
                        "university" to university.trim(),
                        "department" to department.trim(),
                        "courseCode" to courseCode.trim(),
                        "courseTitle" to courseTitle.trim(),
                        "instructor" to instructor.trim(),
                        "term" to term.trim(),
                        "count" to 1L,
                        "lastSearchedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.addOnFailureListener { error ->
            SafeLog.error("SearchPopularity", "Search count could not be updated", error)
        }
    }

    fun loadTop(limit: Long = 3L, onResult: (List<PopularSearchItem>) -> Unit) {
        FirebaseFirestore.getInstance().collection(COLLECTION)
            .orderBy("count", Query.Direction.DESCENDING)
            .limit(limit)
            .get()
            .addOnSuccessListener { snapshot ->
                onResult(snapshot.documents.mapNotNull { document ->
                    val type = PopularSearchItem.Type.from(document.getString("type"))
                        ?: return@mapNotNull null
                    val title = document.getString("title").orEmpty()
                    if (title.isBlank()) return@mapNotNull null
                    PopularSearchItem(
                        type = type,
                        title = title,
                        university = document.getString("university").orEmpty(),
                        department = document.getString("department").orEmpty(),
                        courseCode = document.getString("courseCode").orEmpty(),
                        courseTitle = document.getString("courseTitle").orEmpty(),
                        instructor = document.getString("instructor").orEmpty(),
                        term = document.getString("term").orEmpty(),
                        count = document.getLong("count") ?: 0L
                    )
                })
            }
            .addOnFailureListener { error ->
                SafeLog.error("SearchPopularity", "Popular searches could not be loaded", error)
                onResult(emptyList())
            }
    }
}
