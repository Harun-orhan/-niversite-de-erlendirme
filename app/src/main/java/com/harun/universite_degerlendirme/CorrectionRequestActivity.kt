package com.harun.universite_degerlendirme

import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import android.widget.RadioGroup
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class CorrectionRequestActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_correction_request)
        findViewById<android.view.View>(R.id.rootCorrectionRequest).applySystemBarPadding()

        val university = intent.getStringExtra(EXTRA_UNIVERSITY).orEmpty()
        val department = intent.getStringExtra(EXTRA_DEPARTMENT).orEmpty()
        val initialTitle = intent.getStringExtra(EXTRA_COURSE_TITLE).orEmpty()
        val listedInstructor = intent.getStringExtra(EXTRA_LISTED_INSTRUCTOR).orEmpty()
        val isHistoricalOffering = initialTitle.isNotBlank()

        findViewById<TextView>(R.id.tvCorrectionTitle).setText(
            if (isHistoricalOffering) R.string.instructor_correction_title
            else R.string.course_addition_title
        )
        findViewById<TextView>(R.id.tvCorrectionMeta).text = "$university\n$department"
        findViewById<TextInputEditText>(R.id.etCorrectionCourseCode)
            .setText(intent.getStringExtra(EXTRA_COURSE_CODE).orEmpty())
        findViewById<TextInputEditText>(R.id.etCorrectionCourseTitle).apply {
            setText(initialTitle)
            isEnabled = !isHistoricalOffering
        }
        findViewById<TextInputEditText>(R.id.etListedInstructor).apply {
            setText(listedInstructor)
            isEnabled = false
        }
        findViewById<View>(R.id.tilListedInstructor).visibility =
            if (isHistoricalOffering) View.VISIBLE else View.GONE

        findViewById<TextView>(R.id.tvBackFromCorrection).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        findViewById<MaterialButton>(R.id.btnSubmitCorrection).setOnClickListener {
            submitRequest(university, department, isHistoricalOffering)
        }
    }

    private fun submitRequest(
        university: String,
        department: String,
        isHistoricalOffering: Boolean
    ) {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Toast.makeText(this, R.string.login_required_for_request, Toast.LENGTH_LONG).show()
            return
        }
        val courseCode = valueOf(R.id.etCorrectionCourseCode)
        val courseTitle = valueOf(R.id.etCorrectionCourseTitle)
        val listedInstructor = valueOf(R.id.etListedInstructor)
        val actualInstructor = valueOf(R.id.etActualInstructor)
        val academicYear = valueOf(R.id.etAcademicYear)
        val semester = when (findViewById<RadioGroup>(R.id.rgSemester).checkedRadioButtonId) {
            R.id.rbFall -> getString(R.string.semester_fall)
            R.id.rbSpring -> getString(R.string.semester_spring)
            else -> ""
        }
        if (courseTitle.isBlank() || actualInstructor.isBlank() ||
            academicYear.isBlank() || semester.isBlank()
        ) {
            Toast.makeText(this, R.string.correction_fields_required, Toast.LENGTH_LONG).show()
            return
        }
        if (!ACADEMIC_YEAR_REGEX.matches(academicYear)) {
            Toast.makeText(this, R.string.invalid_academic_year, Toast.LENGTH_LONG).show()
            return
        }
        val fieldsAreSafe =
            SecurityValidators.isSafeSingleLine(
                courseCode,
                SecurityValidators.MAX_COURSE_CODE,
                required = false
            ) &&
            SecurityValidators.isSafeSingleLine(courseTitle, SecurityValidators.MAX_COURSE_TEXT) &&
            SecurityValidators.isSafeSingleLine(
                listedInstructor,
                SecurityValidators.MAX_COURSE_TEXT,
                required = false
            ) &&
            SecurityValidators.isSafeSingleLine(actualInstructor, SecurityValidators.MAX_COURSE_TEXT)
        if (!fieldsAreSafe) {
            Toast.makeText(this, R.string.error_invalid_text, Toast.LENGTH_LONG).show()
            return
        }

        val button = findViewById<MaterialButton>(R.id.btnSubmitCorrection)
        button.isEnabled = false
        button.setText(R.string.correction_uploading)
        user.reload().addOnSuccessListener {
            if (!user.isEmailVerified) {
                restoreButton(button)
                Toast.makeText(this, R.string.email_verification_required, Toast.LENGTH_LONG).show()
                return@addOnSuccessListener
            }
            user.getIdToken(true).addOnSuccessListener {
                saveRequest(
                    user.uid, user.email.orEmpty(), university, department,
                    courseCode, courseTitle, listedInstructor, actualInstructor,
                    academicYear, semester,
                    if (isHistoricalOffering) "historical_offering_addition" else "course_addition",
                    button
                )
            }.addOnFailureListener {
                restoreButton(button)
                Toast.makeText(this, R.string.email_verification_check_failed, Toast.LENGTH_LONG).show()
            }
        }.addOnFailureListener {
            restoreButton(button)
            Toast.makeText(this, R.string.email_verification_check_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun saveRequest(
        uid: String,
        email: String,
        university: String,
        department: String,
        courseCode: String,
        courseTitle: String,
        listedInstructor: String,
        actualInstructor: String,
        academicYear: String,
        semester: String,
        requestType: String,
        button: MaterialButton
    ) {
        if (email.isBlank()) {
            restoreButton(button)
            Toast.makeText(this, R.string.student_evidence_required, Toast.LENGTH_LONG).show()
            return
        }
        val emailHash = ReviewKeys.emailHash(email)
        val courseKey = ReviewKeys.correctionCourseKey(
            university, department, courseCode, courseTitle,
            actualInstructor, academicYear, semester
        )
        val baseCourseKey = ReviewKeys.baseCourseKey(
            university, department, courseCode, courseTitle
        )
        val requestId = ReviewKeys.correctionRequestId(email, courseKey)
        val db = FirebaseFirestore.getInstance()
        val requestRef = db.collection("courseCorrectionRequests").document(requestId)
        val guardRef = db.collection("courseCorrectionGuards").document(requestId)
        val verificationRef = db.collection("studentVerificationDocuments").document(emailHash)

        db.runTransaction { transaction ->
            val verification = transaction.get(verificationRef)
            val guard = transaction.get(guardRef)
            if (!verification.exists() || verification.getString("status") != "approved") {
                throw IllegalStateException(ERROR_EVIDENCE_REQUIRED)
            }
            val lastRequestAt = guard.getTimestamp("lastRequestAt")
            if (lastRequestAt != null &&
                System.currentTimeMillis() - lastRequestAt.toDate().time < COOLDOWN_MILLIS
            ) {
                throw IllegalStateException(ERROR_WAIT_30_DAYS)
            }

            val request = hashMapOf(
                "authorUid" to uid,
                "evidenceDocumentId" to emailHash,
                "requestType" to requestType,
                "courseKey" to courseKey,
                "baseCourseKey" to baseCourseKey,
                "university" to university,
                "department" to department,
                "courseCode" to courseCode,
                "courseTitle" to courseTitle,
                "listedInstructor" to listedInstructor,
                "actualInstructor" to actualInstructor,
                "academicYear" to academicYear,
                "semester" to semester,
                "term" to "$academicYear $semester dönemi",
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp()
            )
            val guardData = hashMapOf<String, Any>(
                "ownerUid" to uid,
                "courseKey" to courseKey,
                "lastRequestAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!guard.exists()) guardData["createdAt"] = FieldValue.serverTimestamp()

            transaction.set(requestRef, request)
            transaction.set(guardRef, guardData, SetOptions.merge())
            null
        }.addOnSuccessListener {
            Toast.makeText(this, R.string.correction_submitted, Toast.LENGTH_LONG).show()
            finish()
        }.addOnFailureListener { error ->
            restoreButton(button)
            val message = when {
                error.message?.contains(ERROR_WAIT_30_DAYS) == true -> R.string.correction_wait_30_days
                error.message?.contains(ERROR_EVIDENCE_REQUIRED) == true -> R.string.student_evidence_required
                else -> R.string.correction_submit_failed
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun valueOf(id: Int): String =
        findViewById<TextInputEditText>(id).text?.toString()?.trim().orEmpty()

    private fun restoreButton(button: MaterialButton) {
        button.isEnabled = true
        button.setText(R.string.submit_correction)
    }

    companion object {
        const val EXTRA_UNIVERSITY = "university"
        const val EXTRA_DEPARTMENT = "department"
        const val EXTRA_CLASS_YEAR = "class_year"
        const val EXTRA_COURSE_CODE = "course_code"
        const val EXTRA_COURSE_TITLE = "course_title"
        const val EXTRA_LISTED_INSTRUCTOR = "listed_instructor"
        const val EXTRA_TERM = "term"

        private const val COOLDOWN_MILLIS = 30L * 24L * 60L * 60L * 1000L
        private const val ERROR_WAIT_30_DAYS = "WAIT_30_DAYS"
        private const val ERROR_EVIDENCE_REQUIRED = "EVIDENCE_REQUIRED"
        private val ACADEMIC_YEAR_REGEX = Regex("^20\\d{2}-20\\d{2}$")
    }
}
