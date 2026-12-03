package com.harun.universite_degerlendirme

import android.content.Intent
import android.os.Bundle
import android.graphics.Typeface
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.auth.FirebaseAuth

class CourseListActivity : AppCompatActivity() {
    private var verificationStatus: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_course_list)
        findViewById<android.view.View>(R.id.rootCourseList).applySystemBarPadding()
        findViewById<TextView>(R.id.tvBackFromCourseList).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        val classYear = intent.getIntExtra(EXTRA_CLASS_YEAR, 1)
        val university = intent.getStringExtra(EXTRA_UNIVERSITY) ?: CourseCatalog.PILOT_UNIVERSITY
        val department = intent.getStringExtra(EXTRA_DEPARTMENT) ?: CourseCatalog.PILOT_DEPARTMENT
        findViewById<TextView>(R.id.tvCourseListTitle).text =
            getString(R.string.course_list_title_dynamic, classYear)
        findViewById<TextView>(R.id.tvCourseListMeta).text = "$university\n$department"

        val catalog = UniversityCatalog(this)
        val isPilot = CourseCatalog.isPilot(university, department, catalog::normalize)
        findViewById<TextView>(R.id.tvCourseSource).text = if (isPilot) {
            getString(R.string.official_course_source)
        } else {
            getString(R.string.firestore_course_source)
        }

        findViewById<MaterialButton>(R.id.btnRequestCourseAddition).setOnClickListener {
            StudentScope.check(university, department) { allowed ->
                if (!allowed) {
                    Toast.makeText(this, R.string.student_scope_mismatch, Toast.LENGTH_LONG).show()
                    return@check
                }
                StudentVerificationGate.proceed(this, verificationStatus) {
                    openCorrectionRequest(university, department, classYear)
                }
            }
        }

        if (isPilot) {
            renderCourses(findViewById(R.id.fallCoursesContainer), CourseCatalog.fallCoursesFor(classYear), university, department, classYear)
            renderCourses(findViewById(R.id.springCoursesContainer), CourseCatalog.springCoursesFor(classYear), university, department, classYear)
        } else {
            loadVerifiedCourses(university, department, classYear, catalog)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStudentAction()
    }

    private fun refreshStudentAction() {
        val user = FirebaseAuth.getInstance().currentUser
        val email = user?.email.orEmpty()
        val button = findViewById<MaterialButton>(R.id.btnRequestCourseAddition)
        if (email.isBlank()) {
            verificationStatus = null
            button.setText(R.string.verify_to_request)
            return
        }
        FirebaseFirestore.getInstance().collection("studentVerificationDocuments")
            .document(ReviewKeys.emailHash(email))
            .get()
            .addOnSuccessListener {
                verificationStatus = StudentVerificationGate.statusOf(it, user!!.uid)
                button.setText(
                    when (verificationStatus) {
                        "approved" -> R.string.request_course_addition
                        "pending" -> R.string.student_verification_pending
                        else -> R.string.verify_to_request
                    }
                )
            }
            .addOnFailureListener {
                verificationStatus = null
                button.setText(R.string.verify_to_request)
            }
    }

    private fun loadVerifiedCourses(
        university: String,
        department: String,
        classYear: Int,
        catalog: UniversityCatalog
    ) {
        val officialCatalog = OfficialCourseCatalogService(
            catalog = catalog,
            instructorNotVerified = getString(R.string.instructor_not_verified)
        )
        val localCatalog = LocalCourseCatalogService(
            context = this,
            catalog = catalog,
            instructorNotVerified = getString(R.string.instructor_not_verified)
        )
        val loadFallback = {
            val local = localCatalog.find(university, department, classYear)
            if (local != null) {
                renderCatalogCourses(local.courses, university, department, classYear)
                findViewById<TextView>(R.id.tvCourseSource).text =
                    getString(R.string.local_course_source, local.sourceName)
            } else {
                loadOfficialCourses(officialCatalog, localCatalog, university, department, classYear)
            }
        }
        FirebaseFirestore.getInstance().collection("courseCatalog")
            .whereEqualTo("normalizedUniversity", catalog.normalize(university))
            .whereEqualTo("normalizedDepartment", catalog.normalize(department))
            .whereEqualTo("classYear", classYear)
            .get()
            .addOnSuccessListener { snapshot ->
                val courses = snapshot.documents.mapNotNull { doc ->
                    val title = doc.getString("title") ?: return@mapNotNull null
                    CourseInfo(
                        code = doc.getString("code").orEmpty(),
                        title = title,
                        instructor = doc.getString("instructor") ?: getString(R.string.instructor_not_verified),
                        term = doc.getString("term") ?: CourseCatalog.TERM_FALL
                    )
                }
                val fall = courses.filter { it.term.contains("Güz", ignoreCase = true) }
                val spring = courses.filter { it.term.contains("Bahar", ignoreCase = true) }
                if (courses.isNotEmpty()) {
                    renderCourses(findViewById(R.id.fallCoursesContainer), fall, university, department, classYear)
                    renderCourses(findViewById(R.id.springCoursesContainer), spring, university, department, classYear)
                    findViewById<TextView>(R.id.tvNoVerifiedCourses).visibility = android.view.View.GONE
                } else {
                    loadFallback()
                }
            }
            .addOnFailureListener {
                loadFallback()
            }
    }

    private fun loadOfficialCourses(
        service: OfficialCourseCatalogService,
        localCatalog: LocalCourseCatalogService,
        university: String,
        department: String,
        classYear: Int
    ) {
        if (!service.supports(university)) {
            findViewById<TextView>(R.id.tvNoVerifiedCourses).visibility = android.view.View.VISIBLE
            return
        }
        findViewById<TextView>(R.id.tvCourseSource).setText(R.string.official_catalog_loading)
        service.load(
            university = university,
            department = department,
            classYear = classYear,
            onSuccess = { result ->
                renderCatalogCourses(result.courses, university, department, classYear)
                localCatalog.save(university, department, classYear, result)
                findViewById<TextView>(R.id.tvCourseSource).text =
                    getString(R.string.official_external_course_source, result.sourceName)
                findViewById<TextView>(R.id.tvNoVerifiedCourses).visibility =
                    if (result.courses.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
            },
            onError = {
                findViewById<TextView>(R.id.tvNoVerifiedCourses).visibility = android.view.View.VISIBLE
                findViewById<TextView>(R.id.tvCourseSource)
                    .setText(R.string.course_catalog_load_failed)
                Toast.makeText(this, R.string.course_catalog_load_failed, Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun renderCatalogCourses(
        courses: List<CourseInfo>,
        university: String,
        department: String,
        classYear: Int
    ) {
        val fall = courses.filter { it.term.contains("Güz", ignoreCase = true) }
        val spring = courses.filter { it.term.contains("Bahar", ignoreCase = true) }
        renderCourses(findViewById(R.id.fallCoursesContainer), fall, university, department, classYear)
        renderCourses(findViewById(R.id.springCoursesContainer), spring, university, department, classYear)
        findViewById<TextView>(R.id.tvNoVerifiedCourses).visibility =
            if (courses.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
    }

    private fun renderCourses(
        container: LinearLayout,
        courses: List<CourseInfo>,
        university: String,
        department: String,
        classYear: Int
    ) {
        courses.forEach { course ->
            val courseView = TextView(this).apply {
                text = buildString {
                    if (course.code.isNotBlank()) append("${course.code}  ")
                    append("${course.title}\n${course.instructor}  ›")
                }
                setTextColor(getColor(R.color.register_title))
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                setBackgroundResource(R.drawable.bg_card)
                setOnClickListener {
                    startActivity(
                        Intent(this@CourseListActivity, CourseDetailActivity::class.java)
                            .putExtra(CourseDetailActivity.EXTRA_COURSE_CODE, course.code)
                            .putExtra(CourseDetailActivity.EXTRA_COURSE_TITLE, course.title)
                            .putExtra(CourseDetailActivity.EXTRA_INSTRUCTOR, course.instructor)
                            .putExtra(CourseDetailActivity.EXTRA_TERM, course.term)
                            .putExtra(CourseDetailActivity.EXTRA_UNIVERSITY, university)
                            .putExtra(CourseDetailActivity.EXTRA_DEPARTMENT, department)
                            .putExtra(CourseDetailActivity.EXTRA_CLASS_YEAR, classYear)
                    )
                }
            }
            container.addView(
                courseView,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            )
        }
    }

    private fun openCorrectionRequest(university: String, department: String, classYear: Int) {
        startActivity(
            Intent(this, CorrectionRequestActivity::class.java)
                .putExtra(CorrectionRequestActivity.EXTRA_UNIVERSITY, university)
                .putExtra(CorrectionRequestActivity.EXTRA_DEPARTMENT, department)
                .putExtra(CorrectionRequestActivity.EXTRA_CLASS_YEAR, classYear)
        )
    }

    companion object {
        const val EXTRA_CLASS_YEAR = "class_year"
        const val EXTRA_UNIVERSITY = "university"
        const val EXTRA_DEPARTMENT = "department"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
