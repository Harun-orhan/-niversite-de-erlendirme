package com.harun.universite_degerlendirme

import android.os.Bundle
import android.widget.TextView
import android.content.Intent
import android.graphics.Typeface
import android.widget.LinearLayout
import android.widget.Toast
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.auth.FirebaseAuth
import java.util.Locale

class CourseDetailActivity : AppCompatActivity() {
    private var courseKey: String = ""
    private var verificationStatus: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_course_detail)
        findViewById<android.view.View>(R.id.rootCourseDetail).applySystemBarPadding()
        findViewById<TextView>(R.id.tvBackFromCourseDetail).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        val code = intent.getStringExtra(EXTRA_COURSE_CODE).orEmpty()
        val title = intent.getStringExtra(EXTRA_COURSE_TITLE).orEmpty()
        val instructor = intent.getStringExtra(EXTRA_INSTRUCTOR).orEmpty()
        val term = intent.getStringExtra(EXTRA_TERM) ?: CourseCatalog.TERM_SPRING
        val university = intent.getStringExtra(EXTRA_UNIVERSITY).orEmpty()
        val department = intent.getStringExtra(EXTRA_DEPARTMENT).orEmpty()
        val classYear = intent.getIntExtra(EXTRA_CLASS_YEAR, 1)
        courseKey = ReviewKeys.courseKey(university, department, code, title, instructor, term)
        findViewById<TextView>(R.id.tvBackFromCourseDetail).text =
            if (code.isBlank()) "‹ $term" else "‹ $code"
        findViewById<TextView>(R.id.tvCourseDetailTitle).text = title
        findViewById<TextView>(R.id.tvCourseDetailMeta).text = "$university\n$department"
        findViewById<TextView>(R.id.tvCourseInstructor).text = instructor
        findViewById<TextView>(R.id.tvCourseTerm).text = term
        findViewById<MaterialButton>(R.id.btnEvaluate).setOnClickListener {
            StudentScope.check(university, department) { allowed ->
                if (!allowed) {
                    Toast.makeText(this, R.string.student_scope_mismatch, Toast.LENGTH_LONG).show()
                    return@check
                }
                StudentVerificationGate.proceed(this, verificationStatus) {
                    startActivity(
                        Intent(this, EvaluationActivity::class.java)
                            .putExtra(EvaluationActivity.EXTRA_UNIVERSITY, university)
                            .putExtra(EvaluationActivity.EXTRA_DEPARTMENT, department)
                            .putExtra(EvaluationActivity.EXTRA_COURSE_CODE, code)
                            .putExtra(EvaluationActivity.EXTRA_COURSE_TITLE, title)
                            .putExtra(EvaluationActivity.EXTRA_INSTRUCTOR, instructor)
                            .putExtra(EvaluationActivity.EXTRA_TERM, term)
                    )
                }
            }
        }
        findViewById<MaterialButton>(R.id.btnRequestCorrection).setOnClickListener {
            StudentScope.check(university, department) { allowed ->
                if (!allowed) {
                    Toast.makeText(this, R.string.student_scope_mismatch, Toast.LENGTH_LONG).show()
                    return@check
                }
                StudentVerificationGate.proceed(this, verificationStatus) {
                    startActivity(
                        Intent(this, CorrectionRequestActivity::class.java)
                            .putExtra(CorrectionRequestActivity.EXTRA_UNIVERSITY, university)
                            .putExtra(CorrectionRequestActivity.EXTRA_DEPARTMENT, department)
                            .putExtra(CorrectionRequestActivity.EXTRA_CLASS_YEAR, classYear)
                            .putExtra(CorrectionRequestActivity.EXTRA_COURSE_CODE, code)
                            .putExtra(CorrectionRequestActivity.EXTRA_COURSE_TITLE, title)
                            .putExtra(CorrectionRequestActivity.EXTRA_LISTED_INSTRUCTOR, instructor)
                            .putExtra(CorrectionRequestActivity.EXTRA_TERM, term)
                    )
                }
            }
        }
        loadHistoricalOfferings(university, department, code, title, classYear)
        loadReviews()
    }

    override fun onResume() {
        super.onResume()
        if (courseKey.isNotBlank()) loadReviews()
        refreshStudentActions()
    }

    private fun refreshStudentActions() {
        val user = FirebaseAuth.getInstance().currentUser
        val email = user?.email.orEmpty()
        if (email.isBlank()) {
            updateStudentActionButtons(null)
            return
        }
        FirebaseFirestore.getInstance().collection("studentVerificationDocuments")
            .document(ReviewKeys.emailHash(email))
            .get()
            .addOnSuccessListener {
                updateStudentActionButtons(StudentVerificationGate.statusOf(it, user!!.uid))
            }
            .addOnFailureListener { updateStudentActionButtons(null) }
    }

    private fun updateStudentActionButtons(status: String?) {
        verificationStatus = status
        findViewById<MaterialButton>(R.id.btnEvaluate).setText(
            when (status) {
                "approved" -> R.string.evaluate_button
                "pending" -> R.string.student_verification_pending
                else -> R.string.verify_to_evaluate
            }
        )
        findViewById<MaterialButton>(R.id.btnRequestCorrection).setText(
            when (status) {
                "approved" -> R.string.request_instructor_correction
                "pending" -> R.string.student_verification_pending
                else -> R.string.verify_to_request
            }
        )
    }

    private fun loadReviews() {
        FirebaseFirestore.getInstance().collection("reviews")
            .whereEqualTo("courseKey", courseKey)
            .get()
            .addOnSuccessListener { snapshot ->
                val reviews = snapshot.documents
                val summary = findViewById<TextView>(R.id.tvReviewSummary)
                val comment = findViewById<TextView>(R.id.tvReviewComment)
                if (reviews.isEmpty()) {
                    summary.setText(R.string.no_reviews_yet)
                    comment.visibility = android.view.View.GONE
                    return@addOnSuccessListener
                }
                val instructorAverage = reviews.mapNotNull { it.getLong("instructorRating") }
                    .average()
                val courseAverage = reviews.mapNotNull { it.getLong("courseRating") }
                    .average()
                summary.text = getString(
                    R.string.review_average_format,
                    String.format(Locale("tr", "TR"), "%.1f", instructorAverage),
                    String.format(Locale("tr", "TR"), "%.1f", courseAverage),
                    reviews.size
                )
                val latestComment = reviews.firstNotNullOfOrNull {
                    it.getString("comment")?.takeIf { value ->
                        value.isNotBlank() && !CommentModeration.containsProhibitedLanguage(value)
                    }
                }
                comment.text = latestComment?.let { "“$it”\n\n— Doğrulanmış öğrenci" }.orEmpty()
                comment.visibility = if (latestComment == null) {
                    android.view.View.GONE
                } else {
                    android.view.View.VISIBLE
                }
            }
    }

    private fun loadHistoricalOfferings(
        university: String,
        department: String,
        code: String,
        title: String,
        classYear: Int
    ) {
        val baseCourseKey = ReviewKeys.baseCourseKey(university, department, code, title)
        FirebaseFirestore.getInstance().collection("courseInstructorOfferings")
            .whereEqualTo("baseCourseKey", baseCourseKey)
            .whereEqualTo("status", "approved")
            .get()
            .addOnSuccessListener { snapshot ->
                val section = findViewById<LinearLayout>(R.id.historicalOfferingsSection)
                val container = findViewById<LinearLayout>(R.id.historicalOfferingsContainer)
                container.removeAllViews()
                val offerings = snapshot.documents.mapNotNull { document ->
                    val historicalInstructor = document.getString("instructor")
                        ?: return@mapNotNull null
                    val academicYear = document.getString("academicYear") ?: return@mapNotNull null
                    val semester = document.getString("semester") ?: return@mapNotNull null
                    Triple(historicalInstructor, academicYear, semester)
                }.distinct().sortedByDescending { it.second }

                section.visibility = if (offerings.isEmpty()) View.GONE else View.VISIBLE
                offerings.forEach { (historicalInstructor, academicYear, semester) ->
                    val historicalTerm = "$academicYear $semester dönemi"
                    val item = TextView(this).apply {
                        text = "$academicYear $semester\n$historicalInstructor  ›"
                        setTextColor(getColor(R.color.register_title))
                        textSize = 15f
                        setTypeface(typeface, Typeface.BOLD)
                        setPadding(dp(16), dp(14), dp(16), dp(14))
                        setBackgroundResource(R.drawable.bg_card)
                        setOnClickListener {
                            startActivity(
                                Intent(this@CourseDetailActivity, CourseDetailActivity::class.java)
                                    .putExtra(EXTRA_COURSE_CODE, code)
                                    .putExtra(EXTRA_COURSE_TITLE, title)
                                    .putExtra(EXTRA_INSTRUCTOR, historicalInstructor)
                                    .putExtra(EXTRA_TERM, historicalTerm)
                                    .putExtra(EXTRA_UNIVERSITY, university)
                                    .putExtra(EXTRA_DEPARTMENT, department)
                                    .putExtra(EXTRA_CLASS_YEAR, classYear)
                            )
                        }
                    }
                    container.addView(
                        item,
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(10) }
                    )
                }
            }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_COURSE_CODE = "course_code"
        const val EXTRA_COURSE_TITLE = "course_title"
        const val EXTRA_INSTRUCTOR = "instructor"
        const val EXTRA_TERM = "term"
        const val EXTRA_UNIVERSITY = "university"
        const val EXTRA_DEPARTMENT = "department"
        const val EXTRA_CLASS_YEAR = "class_year"
    }
}
