package com.harun.universite_degerlendirme

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale
import kotlin.math.roundToInt

class AnalyticsActivity : AppCompatActivity() {
    private var reviews: List<ReviewInsight> = emptyList()
    private var options: List<AnalyticsOption> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_analytics)
        findViewById<View>(R.id.rootAnalytics).applySystemBarPadding()
        findViewById<TextView>(R.id.tvBackAnalytics).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        loadReviews()
    }

    private fun loadReviews() {
        FirebaseFirestore.getInstance().collection("reviews").get()
            .addOnSuccessListener { snapshot ->
                reviews = snapshot.documents.mapNotNull { document ->
                    val courseTitle = document.getString("courseTitle") ?: return@mapNotNull null
                    ReviewInsight(
                        id = document.id,
                        university = document.getString("university").orEmpty(),
                        department = document.getString("department").orEmpty(),
                        courseCode = document.getString("courseCode").orEmpty(),
                        courseTitle = courseTitle,
                        instructor = document.getString("instructor").orEmpty(),
                        term = document.getString("term").orEmpty(),
                        courseRating = document.getLong("courseRating")?.toInt() ?: return@mapNotNull null,
                        instructorRating = document.getLong("instructorRating")?.toInt() ?: return@mapNotNull null,
                        createdAtMillis = document.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                    )
                }
                if (reviews.isEmpty()) {
                    findViewById<TextView>(R.id.tvAnalyticsSummary).setText(R.string.analytics_empty)
                    return@addOnSuccessListener
                }
                setupSelector()
                render(0)
            }
            .addOnFailureListener {
                findViewById<TextView>(R.id.tvAnalyticsSummary).setText(R.string.analytics_load_failed)
            }
    }

    private fun setupSelector() {
        val all = AnalyticsOption(getString(R.string.analytics_all), Kind.ALL, "")
        val courseOptions = reviews.groupBy {
            listOf(it.university, it.department, it.courseCode, it.courseTitle).joinToString("|")
        }.map { (key, rows) ->
            val first = rows.first()
            AnalyticsOption(
                getString(R.string.analytics_course_prefix, first.courseTitle, first.university),
                Kind.COURSE,
                key
            )
        }
        val instructorOptions = reviews.groupBy {
            listOf(it.university, it.department, it.instructor).joinToString("|")
        }.map { (key, rows) ->
            val first = rows.first()
            AnalyticsOption(
                getString(R.string.analytics_instructor_prefix, first.instructor, first.university),
                Kind.INSTRUCTOR,
                key
            )
        }
        options = listOf(all) + (courseOptions + instructorOptions).sortedBy { ReviewInsights.normalize(it.label) }
        val input = findViewById<MaterialAutoCompleteTextView>(R.id.etAnalyticsEntity)
        input.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, options.map { it.label }))
        input.setText(options.first().label, false)
        input.setOnItemClickListener { _, _, position, _ -> render(position) }
        input.setOnClickListener { input.showDropDown() }
    }

    private fun render(position: Int) {
        val option = options.getOrElse(position) { options.first() }
        val selected = when (option.kind) {
            Kind.ALL -> reviews
            Kind.COURSE -> reviews.filter {
                listOf(it.university, it.department, it.courseCode, it.courseTitle).joinToString("|") == option.key
            }
            Kind.INSTRUCTOR -> reviews.filter {
                listOf(it.university, it.department, it.instructor).joinToString("|") == option.key
            }
        }
        val ratings = when (option.kind) {
            Kind.INSTRUCTOR -> selected.map { it.instructorRating }
            Kind.COURSE -> selected.map { it.courseRating }
            Kind.ALL -> selected.map { ((it.courseRating + it.instructorRating) / 2.0).roundToInt() }
        }
        val average = ratings.average()
        findViewById<TextView>(R.id.tvAnalyticsSummary).text = getString(
            R.string.analytics_summary,
            String.format(Locale.getDefault(), "%.1f", average),
            selected.size
        )
        findViewById<RatingDistributionView>(R.id.ratingDistribution)
            .submit(ReviewInsights.distribution(ratings))
        val ratingSelector: (ReviewInsight) -> Int = when (option.kind) {
            Kind.INSTRUCTOR -> ({ it.instructorRating })
            Kind.COURSE -> ({ it.courseRating })
            Kind.ALL -> ({ ((it.courseRating + it.instructorRating) / 2.0).roundToInt() })
        }
        findViewById<RatingTrendView>(R.id.ratingTrend)
            .submit(ReviewInsights.termTrend(selected, ratingSelector))
        renderRankings()
    }

    private fun renderRankings() {
        val courses = ReviewInsights.courseResults(reviews)
        findViewById<TextView>(R.id.tvTopReviewed).text = courses
            .sortedWith(compareByDescending<ReviewSearchResult> { it.votes }.thenByDescending { it.average })
            .take(5)
            .mapIndexed { index, item ->
                getString(R.string.analytics_rank_votes, index + 1, item.title, item.votes)
            }
            .joinToString("\n\n")
        findViewById<TextView>(R.id.tvTopRated).text = courses
            .sortedWith(compareByDescending<ReviewSearchResult> { it.average }.thenByDescending { it.votes })
            .take(5)
            .mapIndexed { index, item ->
                getString(
                    R.string.analytics_rank_rating,
                    index + 1,
                    item.title,
                    String.format(Locale.getDefault(), "%.1f", item.average)
                )
            }
            .joinToString("\n\n")
    }

    private data class AnalyticsOption(val label: String, val kind: Kind, val key: String)
    private enum class Kind { ALL, COURSE, INSTRUCTOR }
}
