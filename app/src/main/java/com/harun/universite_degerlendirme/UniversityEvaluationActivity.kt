package com.harun.universite_degerlendirme

import android.content.Intent
import android.os.Bundle
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class UniversityEvaluationActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_university_evaluation)
        findViewById<android.view.View>(R.id.rootUniversityEvaluation).applySystemBarPadding()

        val university = intent.getStringExtra(EXTRA_UNIVERSITY).orEmpty()
        findViewById<TextView>(R.id.tvUniversityEvaluationName).text = university
        findViewById<TextView>(R.id.tvBackFromUniversityEvaluation).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        findViewById<MaterialButton>(R.id.btnSubmitUniversityEvaluation).setOnClickListener {
            submitEvaluation(university)
        }
    }

    private fun submitEvaluation(university: String) {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Toast.makeText(this, R.string.login_required_for_review, Toast.LENGTH_LONG).show()
            return
        }
        val rating = findViewById<RatingBar>(R.id.ratingUniversity).rating.toInt()
        val comment = findViewById<TextInputEditText>(R.id.etUniversityComment)
            .text?.toString()?.trim().orEmpty()
        val commentLayout = findViewById<TextInputLayout>(R.id.tilUniversityComment)
        commentLayout.error = null
        if (rating !in 1..5) {
            Toast.makeText(this, R.string.university_rating_required, Toast.LENGTH_LONG).show()
            return
        }
        if (comment.length > 1000) {
            Toast.makeText(this, R.string.university_comment_too_long, Toast.LENGTH_LONG).show()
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
            findViewById<TextInputEditText>(R.id.etUniversityComment).requestFocus()
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            return
        }

        val button = findViewById<MaterialButton>(R.id.btnSubmitUniversityEvaluation)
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
            db.collection("studentVerificationDocuments").document(verificationId).get()
                .addOnSuccessListener { verification ->
                    val verificationStatus = StudentVerificationGate.statusOf(verification, user.uid)
                    if (verificationStatus != "approved") {
                        restoreButton(button)
                        StudentVerificationGate.proceed(this, verificationStatus) {}
                        return@addOnSuccessListener
                    }
                    val universityKey = ReviewKeys.universityKey(university)
                    val reviewId = ReviewKeys.universityReviewId(user.uid, universityKey)
                    val reviewRef = db.collection("universityReviews").document(reviewId)
                    reviewRef.get().addOnSuccessListener { existing ->
                        if (existing.exists()) {
                            restoreButton(button)
                            Toast.makeText(this, R.string.university_review_already_exists, Toast.LENGTH_LONG).show()
                            return@addOnSuccessListener
                        }
                        val review = hashMapOf(
                            "authorUid" to user.uid,
                            "universityKey" to universityKey,
                            "university" to university,
                            "rating" to rating,
                            "comment" to comment,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        user.getIdToken(true).addOnSuccessListener {
                            reviewRef.set(review)
                                .addOnSuccessListener {
                                    Toast.makeText(this, R.string.university_review_saved, Toast.LENGTH_LONG).show()
                                    finish()
                                }
                                .addOnFailureListener { error ->
                                    SafeLog.error(TAG, "University review write failed", error)
                                    restoreButton(button)
                                    Toast.makeText(this, R.string.university_review_save_failed, Toast.LENGTH_LONG).show()
                                }
                        }.addOnFailureListener {
                            restoreButton(button)
                            Toast.makeText(this, R.string.university_review_save_failed, Toast.LENGTH_LONG).show()
                        }
                    }.addOnFailureListener {
                        restoreButton(button)
                        Toast.makeText(this, R.string.university_review_save_failed, Toast.LENGTH_LONG).show()
                    }
                }
                .addOnFailureListener {
                    restoreButton(button)
                    Toast.makeText(this, R.string.university_review_save_failed, Toast.LENGTH_LONG).show()
                }
        }.addOnFailureListener {
            restoreButton(button)
            Toast.makeText(this, R.string.email_verification_check_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun restoreButton(button: MaterialButton) {
        button.isEnabled = true
        button.setText(R.string.submit_university_review)
    }

    companion object {
        const val EXTRA_UNIVERSITY = "university"
        private const val TAG = "UniversityEvaluation"
    }
}
