package com.harun.universite_degerlendirme

import android.os.Bundle
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class EvaluationActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_evaluation)
        findViewById<android.view.View>(R.id.rootEvaluation).applySystemBarPadding()

        val university = intent.getStringExtra(EXTRA_UNIVERSITY).orEmpty()
        val department = intent.getStringExtra(EXTRA_DEPARTMENT).orEmpty()
        val courseCode = intent.getStringExtra(EXTRA_COURSE_CODE).orEmpty()
        val courseTitle = intent.getStringExtra(EXTRA_COURSE_TITLE).orEmpty()
        val instructor = intent.getStringExtra(EXTRA_INSTRUCTOR).orEmpty()
        val term = intent.getStringExtra(EXTRA_TERM).orEmpty()

        findViewById<TextView>(R.id.tvBackFromEvaluation).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        findViewById<TextView>(R.id.tvEvaluationCourse).text = courseTitle
        findViewById<TextView>(R.id.tvEvaluationInstructor).text = instructor
        findViewById<MaterialButton>(R.id.btnSubmitEvaluation).setOnClickListener {
            submitEvaluation(university, department, courseCode, courseTitle, instructor, term)
        }
    }

    private fun submitEvaluation(
        university: String,
        department: String,
        courseCode: String,
        courseTitle: String,
        instructor: String,
        term: String
    ) {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Toast.makeText(this, R.string.login_required_for_review, Toast.LENGTH_LONG).show()
            return
        }
        val instructorRating = findViewById<RatingBar>(R.id.ratingInstructor).rating.toInt()
        val courseRating = findViewById<RatingBar>(R.id.ratingCourse).rating.toInt()
        val comment = findViewById<TextInputEditText>(R.id.etEvaluationComment)
            .text?.toString()?.trim().orEmpty()
        val commentLayout = findViewById<TextInputLayout>(R.id.tilEvaluationComment)
        commentLayout.error = null
        if (instructorRating !in 1..5 || courseRating !in 1..5) {
            Toast.makeText(this, R.string.review_scores_required, Toast.LENGTH_LONG).show()
            return
        }
        if (comment.length > 500) {
            Toast.makeText(this, R.string.review_comment_too_long, Toast.LENGTH_LONG).show()
            return
        }
        if (SecurityValidators.hasUnsafeControls(comment)) {
            Toast.makeText(this, R.string.error_invalid_text, Toast.LENGTH_LONG).show()
            return
        }
        val moderationViolation = CommentModeration.findViolation(comment)
        if (moderationViolation != null) {
            val message = when (moderationViolation) {
                CommentModeration.Violation.PROHIBITED_LANGUAGE -> R.string.comment_prohibited_language
                CommentModeration.Violation.SPAM -> R.string.comment_spam_detected
            }
            commentLayout.error = getString(message)
            findViewById<TextInputEditText>(R.id.etEvaluationComment).requestFocus()
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            return
        }

        val courseKey = ReviewKeys.courseKey(
            university, department, courseCode, courseTitle, instructor, term
        )
        val reviewId = ReviewKeys.reviewId(user.uid, courseKey)
        val review = hashMapOf(
            "authorUid" to user.uid,
            "courseKey" to courseKey,
            "university" to university,
            "department" to department,
            "courseCode" to courseCode,
            "courseTitle" to courseTitle,
            "instructor" to instructor,
            "term" to term,
            "instructorRating" to instructorRating,
            "courseRating" to courseRating,
            "comment" to comment,
            "createdAt" to FieldValue.serverTimestamp()
        )

        val button = findViewById<MaterialButton>(R.id.btnSubmitEvaluation)
        button.isEnabled = false
        button.setText(R.string.review_saving)
        user.reload().addOnSuccessListener {
            if (!user.isEmailVerified) {
                user.sendEmailVerification()
                restoreButton(button)
                Toast.makeText(this, R.string.review_email_verification_required, Toast.LENGTH_LONG).show()
                return@addOnSuccessListener
            }
            val db = FirebaseFirestore.getInstance()
            val verificationId = ReviewKeys.emailHash(user.email.orEmpty())
            db.collection("studentVerificationDocuments").document(verificationId)
                .get()
                .addOnSuccessListener { verification ->
                    val verificationStatus = StudentVerificationGate.statusOf(verification, user.uid)
                    if (verificationStatus != "approved") {
                        restoreButton(button)
                        StudentVerificationGate.proceed(this, verificationStatus) {}
                        return@addOnSuccessListener
                    }
                    val reviewRef = db.collection("reviews").document(reviewId)
                    reviewRef.get().addOnSuccessListener { existingReview ->
                        if (existingReview.exists()) {
                            restoreButton(button)
                            Toast.makeText(this, R.string.review_already_exists, Toast.LENGTH_LONG).show()
                            return@addOnSuccessListener
                        }
                        user.getIdToken(true).addOnSuccessListener {
                            reviewRef.set(review)
                                .addOnSuccessListener {
                                    Toast.makeText(this, R.string.review_saved, Toast.LENGTH_LONG).show()
                                    finish()
                                }
                                .addOnFailureListener { error ->
                                    SafeLog.error("EvaluationActivity", "Review write failed", error)
                                    restoreButton(button)
                                    Toast.makeText(this, R.string.review_save_failed, Toast.LENGTH_LONG).show()
                                }
                        }.addOnFailureListener { error ->
                            SafeLog.error("EvaluationActivity", "Token refresh failed", error)
                            restoreButton(button)
                            Toast.makeText(this, R.string.review_save_failed, Toast.LENGTH_LONG).show()
                        }
                    }.addOnFailureListener { error ->
                        SafeLog.error("EvaluationActivity", "Existing review check failed", error)
                        restoreButton(button)
                        Toast.makeText(this, R.string.review_save_failed, Toast.LENGTH_LONG).show()
                    }
                }
                .addOnFailureListener { error ->
                    SafeLog.error("EvaluationActivity", "Student verification check failed", error)
                    restoreButton(button)
                    Toast.makeText(this, R.string.review_save_failed, Toast.LENGTH_LONG).show()
                }
        }.addOnFailureListener { error ->
            SafeLog.error("EvaluationActivity", "User reload failed", error)
            restoreButton(button)
            Toast.makeText(this, R.string.email_verification_check_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun restoreButton(button: MaterialButton) {
        button.isEnabled = true
        button.setText(R.string.submit_review)
    }

    companion object {
        const val EXTRA_UNIVERSITY = "university"
        const val EXTRA_DEPARTMENT = "department"
        const val EXTRA_COURSE_CODE = "course_code"
        const val EXTRA_COURSE_TITLE = "course_title"
        const val EXTRA_INSTRUCTOR = "instructor"
        const val EXTRA_TERM = "term"
    }
}
