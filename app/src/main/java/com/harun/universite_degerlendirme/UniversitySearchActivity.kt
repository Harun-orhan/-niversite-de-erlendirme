package com.harun.universite_degerlendirme

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class UniversitySearchActivity : AppCompatActivity() {
    private lateinit var universityCatalog: UniversityCatalog
    private var selectedUniversity: String? = null
    private var selectedDepartment: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_university_search)
        universityCatalog = UniversityCatalog(this)

        val universityInput = findViewById<TextInputEditText>(R.id.etUniversitySearch)
        val query = intent.getStringExtra(EXTRA_UNIVERSITY_QUERY).orEmpty()
        universityInput.setText(query)
        universityInput.setSelection(query.length)
        universityInput.requestFocus()
        universityInput.postDelayed({
            getSystemService(InputMethodManager::class.java)
                .showSoftInput(universityInput, 0)
        }, 250)

        val departmentInput = findViewById<TextInputEditText>(R.id.etDepartmentSearch)
        findViewById<MaterialButton>(R.id.btnShowResults).setOnClickListener {
            showUniversityResult(universityInput, departmentInput)
        }
        departmentInput.setOnEditorActionListener { _, _, _ ->
            showUniversityResult(universityInput, departmentInput)
            true
        }

        mapOf(
            R.id.tvSearchClass1 to 1,
            R.id.tvSearchClass2 to 2,
            R.id.tvSearchClass3 to 3,
            R.id.tvSearchClass4 to 4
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

    override fun onResume() {
        super.onResume()
        selectedUniversity?.let(::loadUniversityReviews)
    }

    private fun openUniversityEvaluation() {
        val university = selectedUniversity ?: return
        val user = FirebaseAuth.getInstance().currentUser
        val email = user?.email.orEmpty()
        if (user == null || email.isBlank()) {
            Toast.makeText(this, R.string.login_required_for_review, Toast.LENGTH_LONG).show()
            return
        }
        FirebaseFirestore.getInstance().collection("studentVerificationDocuments")
            .document(ReviewKeys.emailHash(email))
            .get()
            .addOnSuccessListener { verification ->
                val destination = if (verification.exists()) {
                    Intent(this, UniversityEvaluationActivity::class.java)
                        .putExtra(UniversityEvaluationActivity.EXTRA_UNIVERSITY, university)
                } else {
                    Intent(this, StudentVerificationActivity::class.java)
                }
                startActivity(destination)
            }
            .addOnFailureListener {
                Toast.makeText(this, R.string.university_review_load_failed, Toast.LENGTH_LONG).show()
            }
    }

    private fun showUniversityResult(
        universityInput: TextInputEditText,
        departmentInput: TextInputEditText
    ) {
        val universityQuery = universityInput.text?.toString()?.trim().orEmpty()
        val department = departmentInput.text?.toString()?.trim().orEmpty()
        if (universityQuery.isBlank() || department.isBlank()) {
            Toast.makeText(this, R.string.search_fields_required, Toast.LENGTH_SHORT).show()
            return
        }

        val university = universityCatalog.exactMatch(universityQuery)
        if (university == null) {
            findViewById<TextInputLayout>(R.id.tilUniversitySearch).error =
                getString(R.string.invalid_university)
            val suggestionView = findViewById<TextView>(R.id.tvUniversitySuggestion)
            val suggestion = universityCatalog.suggestion(universityQuery)
            if (suggestion != null) {
                suggestionView.text = getString(R.string.did_you_mean_university, suggestion)
                suggestionView.visibility = View.VISIBLE
                suggestionView.setOnClickListener {
                    universityInput.setText(suggestion)
                    universityInput.setSelection(suggestion.length)
                    findViewById<TextInputLayout>(R.id.tilUniversitySearch).error = null
                    suggestionView.visibility = View.GONE
                }
            } else {
                suggestionView.visibility = View.GONE
            }
            return
        }

        findViewById<TextInputLayout>(R.id.tilUniversitySearch).error = null
        findViewById<TextView>(R.id.tvUniversitySuggestion).visibility = View.GONE
        findViewById<TextInputLayout>(R.id.tilDepartmentSearch).error = null
        selectedUniversity = university
        selectedDepartment = department

        findViewById<TextView>(R.id.tvSelectedUniversity).text = university
        findViewById<TextView>(R.id.tvSelectedDepartment).text = department
        findViewById<LinearLayout>(R.id.selectedUniversityCard).visibility = View.VISIBLE
        findViewById<LinearLayout>(R.id.classesContainer).visibility = View.VISIBLE
        findViewById<LinearLayout>(R.id.universitiesListContainer).visibility = View.GONE
        loadUniversityReviews(university)
        setResult(
            RESULT_OK,
            Intent().putExtra(RESULT_UNIVERSITY_NAME, university)
        )
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(departmentInput.windowToken, 0)
        findViewById<View>(R.id.selectedUniversityCard).requestFocus()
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
                    document.getString("comment")?.takeIf(String::isNotBlank)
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
