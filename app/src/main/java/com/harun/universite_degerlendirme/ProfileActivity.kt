package com.harun.universite_degerlendirme

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class ProfileActivity : AppCompatActivity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)
        findViewById<View>(R.id.rootProfile).applySystemBarPadding()

        findViewById<TextView>(R.id.tvBackFromProfile).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        findViewById<MaterialButton>(R.id.btnSaveProfileName).setOnClickListener { saveName() }
        findViewById<MaterialButton>(R.id.btnAcademicChangeRequest).setOnClickListener {
            startActivity(Intent(this, AcademicProfileChangeActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btnProfileVerification).setOnClickListener {
            startActivity(Intent(this, StudentVerificationActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btnProfileEmailVerification).setOnClickListener {
            sendEmailVerification()
        }
        findViewById<MaterialButton>(R.id.btnProfilePasswordReset).setOnClickListener {
            sendPasswordReset()
        }
        findViewById<MaterialButton>(R.id.btnPrivacyPolicy).setOnClickListener {
            AppLinks.openPrivacyPolicy(this)
        }
        findViewById<MaterialButton>(R.id.btnLogout).setOnClickListener { logout() }
        setupSettings()
        loadProfile()
    }

    override fun onResume() {
        super.onResume()
        refreshEmailVerification()
        loadVerificationStatus()
    }

    private fun setupSettings() {
        when (AppPreferences.language(this)) {
            AppPreferences.LANGUAGE_EN -> findViewById<RadioButton>(R.id.rbLanguageEnglish).isChecked = true
            else -> findViewById<RadioButton>(R.id.rbLanguageTurkish).isChecked = true
        }
        when (AppPreferences.theme(this)) {
            AppPreferences.THEME_LIGHT -> findViewById<RadioButton>(R.id.rbThemeLight).isChecked = true
            AppPreferences.THEME_DARK -> findViewById<RadioButton>(R.id.rbThemeDark).isChecked = true
            else -> findViewById<RadioButton>(R.id.rbThemeSystem).isChecked = true
        }

        findViewById<RadioButton>(R.id.rbLanguageTurkish).setOnClickListener {
            if (AppPreferences.language(this) != AppPreferences.LANGUAGE_TR) {
                AppPreferences.setLanguage(this, AppPreferences.LANGUAGE_TR)
            }
        }
        findViewById<RadioButton>(R.id.rbLanguageEnglish).setOnClickListener {
            if (AppPreferences.language(this) != AppPreferences.LANGUAGE_EN) {
                AppPreferences.setLanguage(this, AppPreferences.LANGUAGE_EN)
            }
        }
        findViewById<RadioButton>(R.id.rbThemeSystem).setOnClickListener {
            AppPreferences.setTheme(this, AppPreferences.THEME_SYSTEM)
        }
        findViewById<RadioButton>(R.id.rbThemeLight).setOnClickListener {
            AppPreferences.setTheme(this, AppPreferences.THEME_LIGHT)
        }
        findViewById<RadioButton>(R.id.rbThemeDark).setOnClickListener {
            AppPreferences.setTheme(this, AppPreferences.THEME_DARK)
        }
    }

    private fun loadProfile() {
        val user = auth.currentUser ?: run {
            logout()
            return
        }
        findViewById<TextView>(R.id.tvProfileEmail).text = user.email.orEmpty()
        findViewById<TextView>(R.id.tvProfileEmailStatus).setText(
            if (user.isEmailVerified) R.string.profile_email_verified
            else R.string.profile_email_not_verified
        )
        updateEmailVerificationViews(user.isEmailVerified)
        findViewById<TextView>(R.id.tvProfileVersion).text = BuildConfig.VERSION_NAME

        db.collection("users").document(user.uid).get()
            .addOnSuccessListener { document ->
                val name = document.getString("name").orEmpty()
                val surname = document.getString("surname").orEmpty()
                findViewById<TextInputEditText>(R.id.etProfileName).setText(name)
                findViewById<TextInputEditText>(R.id.etProfileSurname).setText(surname)
                findViewById<TextView>(R.id.tvProfileUniversity).text =
                    document.getString("university").orEmpty().ifBlank {
                        getString(R.string.profile_not_specified)
                    }
                findViewById<TextView>(R.id.tvProfileDepartment).text =
                    document.getString("department").orEmpty().ifBlank {
                        getString(R.string.profile_not_specified)
                    }
                findViewById<TextView>(R.id.tvProfileInitials).text = initials(name, surname)
            }
            .addOnFailureListener {
                Toast.makeText(this, R.string.profile_load_failed, Toast.LENGTH_LONG).show()
            }
    }

    private fun loadVerificationStatus() {
        val user = auth.currentUser ?: return
        val email = user.email.orEmpty()
        if (email.isBlank()) return
        db.collection("studentVerificationDocuments")
            .document(ReviewKeys.emailHash(email))
            .get()
            .addOnSuccessListener { document ->
                val status = document.getString("status").takeIf {
                    document.getString("authorUid") == user.uid
                }
                findViewById<TextView>(R.id.tvProfileVerificationStatus).setText(
                    when (status) {
                        "approved" -> R.string.profile_verification_approved
                        "pending" -> R.string.profile_verification_pending
                        "rejected", "resubmission_required" -> R.string.profile_verification_rejected
                        else -> R.string.profile_verification_missing
                    }
                )
                val hasStudentDocument = !document.getString("studentDocumentBase64").isNullOrBlank()
                val hasTranscript = !document.getString("transcriptBase64").isNullOrBlank()
                findViewById<TextView>(R.id.tvProfileStudentDocumentStatus).setText(
                    evidenceStatusText(status, hasStudentDocument)
                )
                findViewById<TextView>(R.id.tvProfileTranscriptStatus).setText(
                    evidenceStatusText(status, hasTranscript)
                )
                findViewById<MaterialButton>(R.id.btnProfileVerification).visibility =
                    if (status == "approved" || status == "pending") View.GONE else View.VISIBLE
            }
            .addOnFailureListener {
                findViewById<TextView>(R.id.tvProfileVerificationStatus)
                    .setText(R.string.profile_verification_status_failed)
            }
    }

    private fun evidenceStatusText(status: String?, present: Boolean): Int {
        if (!present) return R.string.profile_evidence_missing
        return when (status) {
            "approved" -> R.string.profile_evidence_approved
            "pending" -> R.string.profile_evidence_pending
            "rejected", "resubmission_required" -> R.string.profile_evidence_rejected
            else -> R.string.profile_evidence_missing
        }
    }

    private fun refreshEmailVerification() {
        val user = auth.currentUser ?: return
        user.reload().addOnCompleteListener {
            val refreshed = auth.currentUser ?: return@addOnCompleteListener
            findViewById<TextView>(R.id.tvProfileEmailStatus).setText(
                if (refreshed.isEmailVerified) R.string.profile_email_verified
                else R.string.profile_email_not_verified
            )
            updateEmailVerificationViews(refreshed.isEmailVerified)
        }
    }

    private fun updateEmailVerificationViews(verified: Boolean) {
        findViewById<TextView>(R.id.tvProfileCardEmailStatus).setText(
            if (verified) R.string.profile_email_verified else R.string.profile_email_not_verified
        )
        findViewById<MaterialButton>(R.id.btnProfileEmailVerification).visibility =
            if (verified) View.GONE else View.VISIBLE
    }

    private fun sendEmailVerification() {
        val user = auth.currentUser ?: return
        val button = findViewById<MaterialButton>(R.id.btnProfileEmailVerification)
        button.isEnabled = false
        user.sendEmailVerification().addOnCompleteListener { task ->
            button.isEnabled = true
            Toast.makeText(
                this,
                if (task.isSuccessful) R.string.verification_email_resent
                else R.string.profile_email_verification_failed,
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun saveName() {
        val user = auth.currentUser ?: return
        val nameLayout = findViewById<TextInputLayout>(R.id.tilProfileName)
        val surnameLayout = findViewById<TextInputLayout>(R.id.tilProfileSurname)
        val name = findViewById<TextInputEditText>(R.id.etProfileName).text?.toString()?.trim().orEmpty()
        val surname = findViewById<TextInputEditText>(R.id.etProfileSurname).text?.toString()?.trim().orEmpty()
        nameLayout.error = if (SecurityValidators.isSafeSingleLine(name, SecurityValidators.MAX_PERSON_NAME)) null
        else getString(R.string.error_invalid_text)
        surnameLayout.error = if (SecurityValidators.isSafeSingleLine(surname, SecurityValidators.MAX_PERSON_NAME)) null
        else getString(R.string.error_invalid_text)
        if (nameLayout.error != null || surnameLayout.error != null) return

        val button = findViewById<MaterialButton>(R.id.btnSaveProfileName)
        button.isEnabled = false
        db.collection("users").document(user.uid)
            .update(mapOf("name" to name, "surname" to surname))
            .addOnSuccessListener {
                button.isEnabled = true
                findViewById<TextView>(R.id.tvProfileInitials).text = initials(name, surname)
                Toast.makeText(this, R.string.profile_name_saved, Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                button.isEnabled = true
                Toast.makeText(this, R.string.profile_name_save_failed, Toast.LENGTH_LONG).show()
            }
    }

    private fun sendPasswordReset() {
        val email = auth.currentUser?.email.orEmpty()
        if (email.isBlank()) return
        auth.sendPasswordResetEmail(email).addOnCompleteListener {
            Toast.makeText(this, R.string.password_reset_requested, Toast.LENGTH_LONG).show()
        }
    }

    private fun logout() {
        NotificationRegistrar.unregisterCurrentToken {
            auth.signOut()
            startActivity(
                Intent(this, LoginActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            finish()
        }
    }

    private fun initials(name: String, surname: String): String = listOf(name, surname)
        .mapNotNull { it.trim().firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { "?" }
        .uppercase(Locale.getDefault())
}
