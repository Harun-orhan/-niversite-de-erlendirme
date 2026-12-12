package com.harun.universite_degerlendirme

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class UniversitySearchActivity : AppCompatActivity() {
    private lateinit var universityCatalog: UniversityCatalog
    private lateinit var catalogService: YokAtlasCatalogService
    private lateinit var localCourseCatalog: LocalCourseCatalogService
    private lateinit var universityInput: MaterialAutoCompleteTextView
    private lateinit var departmentInput: MaterialAutoCompleteTextView
    private lateinit var universityLayout: TextInputLayout
    private lateinit var departmentLayout: TextInputLayout

    private var selectedEntry: UniversityCatalog.Entry? = null
    private var availableDepartments: List<YokAtlasCatalogService.Department> = emptyList()
    private var selectedDepartmentInfo: YokAtlasCatalogService.Department? = null
    private var selectedUniversity: String? = null
    private var selectedDepartment: String? = null
    private var departmentLoadRequest = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_university_search)

        universityCatalog = UniversityCatalog(this)
        catalogService = YokAtlasCatalogService(this)
        localCourseCatalog = LocalCourseCatalogService(
            context = this,
            catalog = universityCatalog,
            instructorNotVerified = getString(R.string.instructor_not_verified)
        )
        universityInput = findViewById(R.id.etUniversitySearch)
        departmentInput = findViewById(R.id.etDepartmentSearch)
        universityLayout = findViewById(R.id.tilUniversitySearch)
        departmentLayout = findViewById(R.id.tilDepartmentSearch)

        setupUniversitySelector()
        renderAllUniversities()
        setupActions()

        val query = intent.getStringExtra(EXTRA_UNIVERSITY_QUERY).orEmpty().trim()
        if (query.isNotBlank()) {
            universityInput.setText(query, false)
            universityCatalog.exactEntry(query)?.let(::selectUniversity)
                ?: showUniversitySuggestion(query)
        } else {
            universityInput.requestFocus()
            universityInput.postDelayed({ universityInput.showDropDown() }, 250)
        }
    }

    override fun onResume() {
        super.onResume()
        selectedUniversity?.let(::loadUniversityReviews)
    }

    private fun setupUniversitySelector() {
        val entries = universityCatalog.all()
        universityInput.setAdapter(
            ArrayAdapter(
                this,
                android.R.layout.simple_dropdown_item_1line,
                entries.map(UniversityCatalog.Entry::name)
            )
        )
        universityInput.threshold = 0
        universityInput.setOnClickListener { universityInput.showDropDown() }
        universityInput.setOnItemClickListener { _, _, position, _ ->
            val chosenName = universityInput.adapter.getItem(position).toString()
            universityCatalog.exactEntry(chosenName)?.let(::selectUniversity)
        }
    }

    private fun setupActions() {
        findViewById<MaterialButton>(R.id.btnShowResults).setOnClickListener {
            showUniversityResult()
        }
        departmentInput.setOnClickListener {
            if (departmentInput.isEnabled) departmentInput.showDropDown()
        }
        departmentInput.setOnItemClickListener { parent, _, position, _ ->
            val chosenLabel = parent.getItemAtPosition(position).toString()
            selectedDepartmentInfo = availableDepartments.firstOrNull {
                departmentLabel(it) == chosenLabel
            }
        }
        departmentInput.setOnEditorActionListener { _, _, _ ->
            showUniversityResult()
            true
        }

        mapOf(
            R.id.tvSearchClass1 to 1,
            R.id.tvSearchClass2 to 2,
            R.id.tvSearchClass3 to 3,
            R.id.tvSearchClass4 to 4,
            R.id.tvSearchClass5 to 5,
            R.id.tvSearchClass6 to 6
        ).forEach { (viewId, classYear) ->
            findViewById<TextView>(viewId).setOnClickListener {
                val university = selectedUniversity ?: return@setOnClickListener
                val department = selectedDepartment ?: return@setOnClickListener
                startActivity(
                    Intent(this, CourseListActivity::class.java)
                        .putExtra(CourseListActivity.EXTRA_CLASS_YEAR, classYear)
                        .putExtra(CourseListActivity.EXTRA_UNIVERSITY, university)
                        .putExtra(CourseListActivity.EXTRA_DEPARTMENT, department)
                )
            }
        }
        findViewById<TextView>(R.id.tvReviewUniversity).setOnClickListener {
            openUniversityEvaluation()
        }
    }

    private fun selectUniversity(entry: UniversityCatalog.Entry) {
        selectedEntry = entry
        selectedUniversity = null
        selectedDepartment = null
        selectedDepartmentInfo = null
        availableDepartments = emptyList()
        universityInput.setText(entry.name, false)
        universityLayout.error = null
        findViewById<TextView>(R.id.tvUniversitySuggestion).visibility = View.GONE
        departmentInput.setText("", false)
        departmentInput.isEnabled = false
        departmentLayout.error = null
        departmentLayout.helperText = getString(R.string.departments_loading)
        findViewById<LinearLayout>(R.id.selectedUniversityCard).visibility = View.GONE
        findViewById<LinearLayout>(R.id.classesContainer).visibility = View.GONE
        findViewById<LinearLayout>(R.id.universitiesListContainer).visibility = View.VISIBLE

        val request = ++departmentLoadRequest
        catalogService.loadDepartments(
            universityId = entry.yokId,
            onSuccess = { departments ->
                if (request != departmentLoadRequest) return@loadDepartments
                availableDepartments = departments
                departmentInput.setAdapter(
                    ArrayAdapter(
                        this,
                        android.R.layout.simple_dropdown_item_1line,
                        departments.map(::departmentLabel)
                    )
                )
                departmentInput.threshold = 0
                departmentInput.isEnabled = departments.isNotEmpty()
                departmentLayout.helperText = if (departments.isEmpty()) {
                    getString(R.string.no_departments_found)
                } else {
                    getString(R.string.departments_loaded, departments.size)
                }
                if (departments.isNotEmpty()) {
                    departmentInput.post {
                        if (departmentInput.isAttachedToWindow && departmentInput.windowToken != null) {
                            departmentInput.showDropDown()
                        }
                    }
                }
            },
            onError = {
                if (request != departmentLoadRequest) return@loadDepartments
                departmentInput.isEnabled = false
                departmentLayout.helperText = getString(R.string.departments_load_failed)
            }
        )
    }

    private fun showUniversityResult() {
        val universityQuery = universityInput.text?.toString()?.trim().orEmpty()
        val entry = universityCatalog.exactEntry(universityQuery)
        if (entry == null) {
            universityLayout.error = getString(R.string.invalid_university)
            showUniversitySuggestion(universityQuery)
            return
        }
        if (selectedEntry?.yokId != entry.yokId) {
            selectUniversity(entry)
            Toast.makeText(this, R.string.select_university_first, Toast.LENGTH_SHORT).show()
            return
        }

        val departmentQuery = departmentInput.text?.toString()?.trim().orEmpty()
        val department = selectedDepartmentInfo?.takeIf {
            universityCatalog.normalize(departmentLabel(it)) == universityCatalog.normalize(departmentQuery)
        } ?: availableDepartments.firstOrNull {
            universityCatalog.normalize(it.name) == universityCatalog.normalize(departmentQuery) ||
                universityCatalog.normalize(departmentLabel(it)) == universityCatalog.normalize(departmentQuery)
        }
        if (department == null) {
            departmentLayout.error = getString(R.string.invalid_department)
            if (departmentInput.isEnabled) departmentInput.showDropDown()
            return
        }

        selectedDepartmentInfo = department
        selectedUniversity = entry.name
        selectedDepartment = department.name
        SearchPopularityTracker.recordUniversity(entry.name)
        universityLayout.error = null
        departmentLayout.error = null
        findViewById<TextView>(R.id.tvSelectedUniversity).text = entry.name
        findViewById<TextView>(R.id.tvSelectedDepartment).text = departmentLabel(department)
        findViewById<LinearLayout>(R.id.selectedUniversityCard).visibility = View.VISIBLE
        findViewById<LinearLayout>(R.id.classesContainer).visibility = View.VISIBLE
        findViewById<LinearLayout>(R.id.universitiesListContainer).visibility = View.GONE

        val isAssociateDegree = universityCatalog.normalize(department.degreeType).contains("onlisans")
        findViewById<TextView>(R.id.tvSearchClass3).visibility = if (isAssociateDegree) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.tvSearchClass4).visibility = if (isAssociateDegree) View.GONE else View.VISIBLE
        val availableClassYears = localCourseCatalog.availableClassYears(entry.name, department.name)
        findViewById<TextView>(R.id.tvSearchClass5).visibility =
            if (5 in availableClassYears) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.tvSearchClass6).visibility =
            if (6 in availableClassYears) View.VISIBLE else View.GONE
        loadUniversityReviews(entry.name)
        setResult(RESULT_OK, Intent().putExtra(RESULT_UNIVERSITY_NAME, entry.name))
        getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(departmentInput.windowToken, 0)
        findViewById<ScrollView>(R.id.searchScrollView).smoothScrollTo(0, 0)
    }

    private fun showUniversitySuggestion(query: String) {
        val suggestionView = findViewById<TextView>(R.id.tvUniversitySuggestion)
        val suggestion = universityCatalog.suggestion(query)
        if (suggestion == null) {
            suggestionView.visibility = View.GONE
            return
        }
        suggestionView.text = getString(R.string.did_you_mean_university, suggestion)
        suggestionView.visibility = View.VISIBLE
        suggestionView.setOnClickListener {
            universityCatalog.exactEntry(suggestion)?.let(::selectUniversity)
        }
    }

    private fun renderAllUniversities() {
        val container = findViewById<LinearLayout>(R.id.allUniversitiesContainer)
        container.removeAllViews()
        universityCatalog.all().forEachIndexed { index, entry ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                setBackgroundResource(R.drawable.bg_card)
                isClickable = true
                isFocusable = true
                addView(TextView(context).apply {
                    text = entry.name
                    setTextColor(getColor(R.color.register_title))
                    textSize = 16f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                })
                addView(TextView(context).apply {
                    setText(R.string.select_departments_hint)
                    setTextColor(getColor(R.color.primary_green))
                    textSize = 14f
                    setPadding(0, dp(5), 0, 0)
                })
                setOnClickListener {
                    selectUniversity(entry)
                    this@UniversitySearchActivity
                        .findViewById<ScrollView>(R.id.searchScrollView)
                        .smoothScrollTo(0, 0)
                }
            }
            container.addView(
                card,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = if (index == 0) dp(12) else dp(9) }
            )
        }
    }

    private fun departmentLabel(department: YokAtlasCatalogService.Department): String =
        if (department.degreeType.isBlank()) department.name
        else "${department.name} • ${department.degreeType}"

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun openUniversityEvaluation() {
        val university = selectedUniversity ?: return
        val user = FirebaseAuth.getInstance().currentUser
        val email = user?.email.orEmpty()
        if (user == null || email.isBlank()) {
            Toast.makeText(this, R.string.login_required_for_review, Toast.LENGTH_LONG).show()
            return
        }
        StudentScope.check(university) { allowed ->
            if (!allowed) {
                Toast.makeText(this, R.string.student_scope_mismatch, Toast.LENGTH_LONG).show()
                return@check
            }
            FirebaseFirestore.getInstance().collection("studentVerificationDocuments")
                .document(ReviewKeys.emailHash(email))
                .get()
                .addOnSuccessListener { verification ->
                    val status = StudentVerificationGate.statusOf(verification, user.uid)
                    StudentVerificationGate.proceed(this, status) {
                        startActivity(
                            Intent(this, UniversityEvaluationActivity::class.java)
                                .putExtra(UniversityEvaluationActivity.EXTRA_UNIVERSITY, university)
                        )
                    }
                }
                .addOnFailureListener {
                    Toast.makeText(this, R.string.university_review_load_failed, Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun loadUniversityReviews(university: String) {
        val summary = findViewById<TextView>(R.id.tvUniversityReviewSummary)
        val comments = findViewById<TextView>(R.id.tvUniversityReviewComments)
        FirebaseFirestore.getInstance().collection("universityReviews")
            .whereEqualTo("universityKey", ReviewKeys.universityKey(university))
            .get()
            .addOnSuccessListener { snapshot ->
                val reviews = snapshot.documents
                if (reviews.isEmpty()) {
                    summary.setText(R.string.no_university_reviews)
                    comments.visibility = View.GONE
                    return@addOnSuccessListener
                }
                val average = reviews.mapNotNull { it.getLong("rating") }.average()
                summary.text = getString(
                    R.string.university_review_average,
                    String.format(Locale.forLanguageTag("tr-TR"), "%.1f", average),
                    reviews.size
                )
                val latestComments = reviews.mapNotNull { document ->
                    document.getString("comment")?.takeIf { value ->
                        value.isNotBlank() && !CommentModeration.containsProhibitedLanguage(value)
                    }
                }.take(3)
                comments.text = latestComments.joinToString("\n\n") {
                    "“$it”\n— Doğrulanmış öğrenci"
                }
                comments.visibility = if (latestComments.isEmpty()) View.GONE else View.VISIBLE
            }
            .addOnFailureListener {
                summary.setText(R.string.university_review_load_failed)
                comments.visibility = View.GONE
            }
    }

    companion object {
        const val EXTRA_UNIVERSITY_QUERY = "university_query"
        const val RESULT_UNIVERSITY_NAME = "result_university_name"
    }
}
