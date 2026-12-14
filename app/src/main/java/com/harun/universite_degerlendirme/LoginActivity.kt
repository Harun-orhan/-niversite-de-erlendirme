package com.harun.universite_degerlendirme

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

class LoginActivity : AppCompatActivity() {
    private val attemptLimiter by lazy { LoginAttemptLimiter(this) }
    private lateinit var inAppUpdateCoordinator: InAppUpdateCoordinator
    private val updateFlowLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) {
            Toast.makeText(this, R.string.update_not_completed, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)
        inAppUpdateCoordinator = InAppUpdateCoordinator(this, updateFlowLauncher)
        inAppUpdateCoordinator.checkForUpdate()

        intent.getStringExtra("registered_email")?.let {
            findViewById<TextInputEditText>(R.id.etLoginEmail).setText(it)
        }

        findViewById<TextInputEditText>(R.id.etLoginPassword).setOnEditorActionListener { _, _, _ ->
            login()
            true
        }

        findViewById<TextView>(R.id.tvGoRegister).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
        }
        findViewById<TextView>(R.id.tvForgotPassword).setOnClickListener {
            sendPasswordResetEmail()
        }
        findViewById<TextView>(R.id.tvPrivacyPolicy).setOnClickListener {
            AppLinks.openPrivacyPolicy(this)
        }
        findViewById<MaterialButton>(R.id.btnLogin).setOnClickListener { login() }
    }

    override fun onResume() {
        super.onResume()
        if (::inAppUpdateCoordinator.isInitialized) {
            inAppUpdateCoordinator.resumeInterruptedUpdate()
        }
    }

    private fun login() {
        val emailLayout = findViewById<TextInputLayout>(R.id.tilLoginEmail)
        val passwordLayout = findViewById<TextInputLayout>(R.id.tilLoginPassword)
        val email = findViewById<TextInputEditText>(R.id.etLoginEmail).text?.toString()?.trim().orEmpty()
        val password = findViewById<TextInputEditText>(R.id.etLoginPassword).text?.toString().orEmpty()

        emailLayout.error = when {
            email.isBlank() -> getString(R.string.error_required, getString(R.string.login_email))
            !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> getString(R.string.error_email)
            else -> null
        }
        passwordLayout.error = if (password.isBlank()) getString(R.string.error_required, getString(R.string.login_password)) else null
        if (emailLayout.error != null || passwordLayout.error != null) return

        val remainingSeconds = attemptLimiter.remainingLockSeconds()
        if (remainingSeconds > 0) {
            Toast.makeText(
                this,
                getString(R.string.login_temporarily_locked, remainingSeconds),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        if (!isFirebaseConfigured()) return

        val loginButton = findViewById<MaterialButton>(R.id.btnLogin)
        loginButton.isEnabled = false
        loginButton.setText(R.string.login_loading)
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->
                loginButton.isEnabled = true
                loginButton.setText(R.string.login_button)
                if (task.isSuccessful) {
                    attemptLimiter.clear()
                    val user = FirebaseAuth.getInstance().currentUser
                    if (user != null && !user.isEmailVerified) {
                        user.sendEmailVerification().addOnSuccessListener {
                            Toast.makeText(this, R.string.verification_email_resent, Toast.LENGTH_LONG).show()
                        }
                        openDiscover()
                    } else {
                        StudentVerificationLinker.relinkIfNeeded { result ->
                            if (result == StudentVerificationLinker.Result.FAILED) {
                                Toast.makeText(this, R.string.verification_relink_failed, Toast.LENGTH_LONG).show()
                            }
                            openDiscover()
                        }
                    }
                } else {
                    attemptLimiter.recordFailure()
                    passwordLayout.error = getString(R.string.login_failed)
                }
            }
    }

    private fun openDiscover() {
        startActivity(Intent(this, DiscoverActivity::class.java))
        finish()
    }

    private fun sendPasswordResetEmail() {
        val emailLayout = findViewById<TextInputLayout>(R.id.tilLoginEmail)
        val email = findViewById<TextInputEditText>(R.id.etLoginEmail).text?.toString()?.trim().orEmpty()
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailLayout.error = getString(R.string.error_email_reset)
            return
        }
        if (!isFirebaseConfigured()) return

        FirebaseAuth.getInstance().sendPasswordResetEmail(email)
            .addOnCompleteListener {
                // Hesabın var olup olmadığını açıklamayarak e-posta enumeration'ını azaltır.
                Toast.makeText(this, R.string.password_reset_requested, Toast.LENGTH_LONG).show()
            }
    }

    private fun isFirebaseConfigured(): Boolean {
        if (FirebaseApp.getApps(this).isNotEmpty()) return true
        Toast.makeText(this, R.string.firebase_not_configured, Toast.LENGTH_LONG).show()
        return false
    }
}
