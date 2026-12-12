package com.harun.universite_degerlendirme

import java.security.MessageDigest

object ReviewKeys {
    fun courseKey(
        university: String,
        department: String,
        courseCode: String,
        courseTitle: String,
        instructor: String,
        term: String
    ): String = sha256(
        listOf(university, department, courseCode, courseTitle, instructor, term).joinToString("|")
    )

    fun reviewId(uid: String, courseKey: String): String = sha256("$uid|$courseKey")

    fun universityKey(university: String): String = sha256(university)

    fun universityReviewId(uid: String, universityKey: String): String =
        sha256("$uid|$universityKey")

    fun emailHash(email: String): String = sha256(email)

    fun searchPopularityKey(type: String, identityKey: String): String =
        sha256("$type|$identityKey")

    fun correctionCourseKey(
        university: String,
        department: String,
        courseCode: String,
        courseTitle: String,
        instructor: String,
        academicYear: String,
        semester: String
    ): String = sha256(
        listOf(
            university, department, courseCode, courseTitle,
            instructor, academicYear, semester
        ).joinToString("|")
    )

    fun baseCourseKey(
        university: String,
        department: String,
        courseCode: String,
        courseTitle: String
    ): String = sha256(listOf(university, department, courseCode, courseTitle).joinToString("|"))

    fun correctionRequestId(email: String, courseKey: String): String =
        sha256("$email|$courseKey")

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}
