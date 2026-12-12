package com.harun.universite_degerlendirme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewInsightsTest {
    private val reviews = listOf(
        ReviewInsight("1", "Muş Alparslan Üniversitesi", "Bilişim", "BST101", "Programlama", "Dr. A", "2025 Güz", 5, 4, 20),
        ReviewInsight("2", "Muş Alparslan Üniversitesi", "Bilişim", "BST101", "Programlama", "Dr. A", "2025 Güz", 3, 5, 30),
        ReviewInsight("3", "Akdeniz Üniversitesi", "Tıp", "TIP101", "Anatomi", "Dr. B", "2024 Bahar", 4, 4, 10)
    )

    @Test
    fun distribution_countsEveryStar() {
        assertArrayEquals(intArrayOf(1, 0, 1, 0, 2), ReviewInsights.distribution(listOf(5, 3, 5, 1)))
    }

    @Test
    fun search_isTurkishCharacterInsensitive() {
        val results = ReviewInsights.courseResults(reviews)
        val filtered = ReviewInsights.filterAndSort(results, "mus", null, null, ReviewInsights.Sort.RATING)
        assertEquals(1, filtered.size)
        assertEquals("Programlama", filtered.single().title.removePrefix("BST101 "))
    }

    @Test
    fun voteSortPlacesMostReviewedFirst() {
        val results = ReviewInsights.filterAndSort(
            ReviewInsights.courseResults(reviews), "", null, null, ReviewInsights.Sort.VOTES
        )
        assertEquals(2, results.first().votes)
    }

    @Test
    fun departmentAndTermFiltersAreAppliedTogether() {
        val results = ReviewInsights.filterAndSort(
            ReviewInsights.courseResults(reviews), "", "Tıp", "2024 Bahar", ReviewInsights.Sort.RATING
        )
        assertEquals("Anatomi", results.single().title.removePrefix("TIP101 "))
    }
}
