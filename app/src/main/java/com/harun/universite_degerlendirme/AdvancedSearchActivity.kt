package com.harun.universite_degerlendirme

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class AdvancedSearchActivity : AppCompatActivity() {
    private var reviewRecords: List<ReviewInsight> = emptyList()
    private var allResults: List<ReviewSearchResult> = emptyList()
    private lateinit var departmentOptions: List<String>
    private lateinit var termOptions: List<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_advanced_search)
        findViewById<View>(R.id.rootAdvancedSearch).applySystemBarPadding()
        findViewById<TextView>(R.id.tvBackAdvancedSearch).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        findViewById<MaterialButton>(R.id.btnApplyFilters).setOnClickListener { renderResults() }
        findViewById<TextInputEditText>(R.id.etAdvancedQuery).setOnEditorActionListener { _, _, _ ->
            renderResults()
            true
        }
        findViewById<TextInputEditText>(R.id.etAdvancedQuery).setText(
            intent.getStringExtra(EXTRA_QUERY).orEmpty()
        )
        loadSearchData()
    }

    private fun loadSearchData() {
        val db = FirebaseFirestore.getInstance()
        db.collection("reviews").get()
            .addOnSuccessListener { snapshot ->
                reviewRecords = snapshot.documents.mapNotNull { document ->
                    val title = document.getString("courseTitle") ?: return@mapNotNull null
                    ReviewInsight(
                        id = document.id,
                        university = document.getString("university").orEmpty(),
                        department = document.getString("department").orEmpty(),
                        courseCode = document.getString("courseCode").orEmpty(),
                        courseTitle = title,
                        instructor = document.getString("instructor").orEmpty(),
                        term = document.getString("term").orEmpty(),
                        courseRating = document.getLong("courseRating")?.toInt() ?: return@mapNotNull null,
                        instructorRating = document.getLong("instructorRating")?.toInt() ?: return@mapNotNull null,
                        createdAtMillis = document.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                    )
                }
                db.collection("universityReviews").get()
                    .addOnSuccessListener { universities ->
                        val universityResults = universities.documents.groupBy { it.getString("university").orEmpty() }
                            .filterKeys { it.isNotBlank() }
                            .map { (university, rows) ->
                                ReviewSearchResult(
                                    type = ReviewSearchResult.Type.UNIVERSITY,
                                    key = university,
                                    title = university,
                                    subtitle = getString(R.string.result_type_university),
                                    university = university,
                                    department = "",
                                    term = "",
                                    average = rows.mapNotNull { it.getLong("rating") }.average(),
                                    votes = rows.size,
                                    newestAtMillis = rows.maxOfOrNull { it.getTimestamp("createdAt")?.toDate()?.time ?: 0L } ?: 0L
                                )
                            }
                        allResults = ReviewInsights.courseResults(reviewRecords) +
                            ReviewInsights.instructorResults(reviewRecords) + universityResults
                        setupFilters()
                        renderResults()
                    }
                    .addOnFailureListener { showLoadFailed() }
            }
            .addOnFailureListener { showLoadFailed() }
    }

    private fun setupFilters() {
        val all = getString(R.string.all_filter)
        departmentOptions = listOf(all) + reviewRecords.map { it.department }.filter { it.isNotBlank() }.distinct().sorted()
        termOptions = listOf(all) + reviewRecords.map { it.term }.filter { it.isNotBlank() }.distinct().sorted()
        setupDropdown(R.id.etDepartmentFilter, departmentOptions)
        setupDropdown(R.id.etTermFilter, termOptions)
        setupDropdown(
            R.id.etSortFilter,
            listOf(getString(R.string.sort_rating), getString(R.string.sort_votes), getString(R.string.sort_date))
        )
    }

    private fun setupDropdown(id: Int, options: List<String>) {
        val input = findViewById<MaterialAutoCompleteTextView>(id)
        input.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, options))
        input.setText(options.first(), false)
        input.setOnClickListener { input.showDropDown() }
        input.setOnItemClickListener { _, _, _, _ -> renderResults() }
    }

    private fun renderResults() {
        if (allResults.isEmpty() && reviewRecords.isEmpty()) return
        val all = getString(R.string.all_filter)
        val department = findViewById<MaterialAutoCompleteTextView>(R.id.etDepartmentFilter).text.toString().takeUnless { it == all }
        val term = findViewById<MaterialAutoCompleteTextView>(R.id.etTermFilter).text.toString().takeUnless { it == all }
        val sortValue = findViewById<MaterialAutoCompleteTextView>(R.id.etSortFilter).text.toString()
        val sort = when (sortValue) {
            getString(R.string.sort_votes) -> ReviewInsights.Sort.VOTES
            getString(R.string.sort_date) -> ReviewInsights.Sort.NEWEST
            else -> ReviewInsights.Sort.RATING
        }
        val query = findViewById<TextInputEditText>(R.id.etAdvancedQuery).text?.toString().orEmpty()
        val results = ReviewInsights.filterAndSort(allResults, query, department, term, sort)
        val container = findViewById<LinearLayout>(R.id.advancedResultsContainer)
        container.removeAllViews()
        findViewById<TextView>(R.id.tvAdvancedSearchStatus).text = if (results.isEmpty()) {
            getString(R.string.search_no_results)
        } else {
            getString(R.string.search_result_count, results.size)
        }
        results.take(100).forEach { result -> addResultCard(container, result) }
    }

    private fun addResultCard(container: LinearLayout, result: ReviewSearchResult) {
        val typeLabel = when (result.type) {
            ReviewSearchResult.Type.COURSE -> getString(R.string.result_type_course)
            ReviewSearchResult.Type.INSTRUCTOR -> getString(R.string.result_type_instructor)
            ReviewSearchResult.Type.UNIVERSITY -> getString(R.string.result_type_university)
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setBackgroundResource(R.drawable.bg_card)
            isClickable = true
            isFocusable = true
            addView(TextView(context).apply {
                text = getString(R.string.search_result_title, typeLabel, result.title)
                setTextColor(getColor(R.color.register_title))
                textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
            })
            addView(TextView(context).apply {
                text = listOf(result.subtitle, result.university, result.department, result.term)
                    .filter { it.isNotBlank() }.distinct().joinToString("\n")
                setTextColor(getColor(R.color.register_muted))
                textSize = 13f
                setPadding(0, dp(5), 0, 0)
            })
            addView(TextView(context).apply {
                text = getString(
                    R.string.search_result_rating,
                    String.format(Locale.getDefault(), "%.1f", result.average),
                    result.votes
                )
                setTextColor(getColor(R.color.primary_green))
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(7), 0, 0)
            })
            setOnClickListener { openResult(result) }
        }
        container.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })
    }

    private fun openResult(result: ReviewSearchResult) {
        SearchPopularityTracker.recordResult(result)
        if (result.type == ReviewSearchResult.Type.COURSE) {
            startActivity(Intent(this, CourseDetailActivity::class.java)
                .putExtra(CourseDetailActivity.EXTRA_COURSE_CODE, result.courseCode)
                .putExtra(CourseDetailActivity.EXTRA_COURSE_TITLE, result.title.removePrefix(result.courseCode).trim())
                .putExtra(CourseDetailActivity.EXTRA_INSTRUCTOR, result.instructor)
                .putExtra(CourseDetailActivity.EXTRA_TERM, result.term)
                .putExtra(CourseDetailActivity.EXTRA_UNIVERSITY, result.university)
                .putExtra(CourseDetailActivity.EXTRA_DEPARTMENT, result.department))
        } else {
            startActivity(Intent(this, UniversitySearchActivity::class.java)
                .putExtra(UniversitySearchActivity.EXTRA_UNIVERSITY_QUERY, result.university))
        }
    }

    private fun showLoadFailed() {
        findViewById<TextView>(R.id.tvAdvancedSearchStatus).setText(R.string.search_load_failed)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_QUERY = "advanced_search_query"
    }
}
