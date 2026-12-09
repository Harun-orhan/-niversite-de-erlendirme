package com.harun.universite_degerlendirme

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.text.DateFormat

class AdminVerificationActivity : AppCompatActivity() {
    private val database by lazy { FirebaseFirestore.getInstance() }
    private lateinit var list: LinearLayout
    private lateinit var emptyState: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(R.layout.activity_admin_verification)
        findViewById<View>(R.id.rootAdminVerification).applySystemBarPadding()
        list = findViewById(R.id.adminVerificationList)
        emptyState = findViewById(R.id.tvAdminVerificationEmpty)
        findViewById<TextView>(R.id.tvBackFromAdminVerification).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        AdminAccess.ensureAndCheck { allowed ->
            if (allowed) loadPendingDocuments() else {
                Toast.makeText(this, R.string.admin_access_denied, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    private fun loadPendingDocuments() {
        list.removeAllViews()
        emptyState.setText(R.string.admin_loading)
        emptyState.visibility = View.VISIBLE
        database.collection("studentVerificationDocuments")
            .whereEqualTo("status", "pending")
            .limit(25)
            .get()
            .addOnSuccessListener { result ->
                emptyState.visibility = if (result.isEmpty) View.VISIBLE else View.GONE
                if (result.isEmpty) emptyState.setText(R.string.admin_no_pending_documents)
                result.documents.forEach(::addDocumentCard)
            }
            .addOnFailureListener {
                emptyState.setText(R.string.admin_documents_load_failed)
            }
    }

    private fun addDocumentCard(document: DocumentSnapshot) {
        val card = MaterialCardView(this).apply {
            radius = dp(12).toFloat()
            strokeWidth = dp(1)
            setStrokeColor(getColor(R.color.accent_mint))
            useCompatPadding = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val details = TextView(this).apply {
            setTextColor(getColor(R.color.register_title))
            textSize = 15f
            text = getString(
                R.string.admin_document_summary,
                document.id.take(12),
                document.getLong("transcriptSizeBytes") ?: 0L,
                document.getTimestamp("createdAt")?.toDate()?.let {
                    DateFormat.getDateTimeInstance().format(it)
                } ?: "-"
            )
        }
        content.addView(details)
        loadStudentProfile(document.getString("authorUid"), details, document)

        val viewStudentDocumentButton = actionButton(R.string.admin_view_student_document).apply {
            isEnabled = !document.getString("studentDocumentBase64").isNullOrBlank()
            setOnClickListener {
                openDocument(
                    document,
                    "studentDocumentBase64",
                    "studentDocumentContentType",
                    "student_document",
                )
            }
        }
        val viewTranscriptButton = actionButton(R.string.admin_view_transcript).apply {
            setOnClickListener {
                openDocument(
                    document,
                    "transcriptBase64",
                    "transcriptContentType",
                    "transcript",
                )
            }
        }
        val approveButton = actionButton(R.string.admin_approve).apply {
            setOnClickListener { review(document, "approved", card) }
        }
        val rejectButton = actionButton(R.string.admin_reject).apply {
            setOnClickListener { review(document, "rejected", card) }
        }
        content.addView(viewStudentDocumentButton)
        content.addView(viewTranscriptButton)
        content.addView(approveButton)
        content.addView(rejectButton)
        card.addView(content)
        list.addView(card)
    }

    private fun loadStudentProfile(uid: String?, target: TextView, document: DocumentSnapshot) {
        if (uid.isNullOrBlank()) return
        database.collection("users").document(uid).get().addOnSuccessListener { profile ->
            val name = listOfNotNull(profile.getString("name"), profile.getString("surname"))
                .joinToString(" ").ifBlank { getString(R.string.admin_unknown_student) }
            target.text = getString(
                R.string.admin_document_profile_summary,
                name,
                profile.getString("email") ?: "-",
                profile.getString("university") ?: "-",
                profile.getString("department") ?: "-",
                document.getLong("transcriptSizeBytes") ?: 0L
            )
        }
    }

    private fun openDocument(
        document: DocumentSnapshot,
        contentField: String,
        typeField: String,
        filePrefix: String,
    ) {
        val encoded = document.getString(contentField) ?: return
        val mimeType = document.getString(typeField) ?: return
        runCatching {
            val extension = when (mimeType) {
                "application/pdf" -> "pdf"
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                else -> "bin"
            }
            val directory = File(cacheDir, "admin_documents").apply { mkdirs() }
            val file = File(directory, "${filePrefix}_${document.id.take(12)}.$extension")
            file.writeBytes(Base64.decode(encoded, Base64.DEFAULT))
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mimeType)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        }.onFailure {
            val message = if (it is ActivityNotFoundException) {
                R.string.admin_document_viewer_missing
            } else {
                R.string.admin_document_open_failed
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun review(document: DocumentSnapshot, status: String, card: View) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        card.isEnabled = false
        document.reference.update(
            mapOf(
                "status" to status,
                "reviewedBy" to uid,
                "reviewedAt" to FieldValue.serverTimestamp()
            )
        ).addOnSuccessListener {
            list.removeView(card)
            if (list.childCount == 0) {
                emptyState.setText(R.string.admin_no_pending_documents)
                emptyState.visibility = View.VISIBLE
            }
            Toast.makeText(
                this,
                if (status == "approved") R.string.admin_approved_success else R.string.admin_rejected_success,
                Toast.LENGTH_LONG
            ).show()
        }.addOnFailureListener {
            card.isEnabled = true
            Toast.makeText(this, R.string.admin_review_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun actionButton(text: Int) = MaterialButton(this).apply {
        setText(text)
        isAllCaps = false
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
